#!/usr/bin/env python3
# SPDX-License-Identifier: EUPL-1.2
"""Draws the three decks and the card backs into app/src/main/assets/cards.

Usage: art/cards.py CHROMIUM [OUT]   (needs Pillow; CHROMIUM renders the SVG)
Court figures: courts/*.webp. Suit symbols and the two special backs come from
Grand-Coach (tools/cardgen). Card index = suit * 8 + rank.
"""
import base64
import io
import pathlib
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor

from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
FONT = HERE.parent / "app/src/main/res/font/bitter.ttf"
W, H, SCALE = 200, 300, 2
RANKS = ["7", "8", "9", "10", "B", "D", "K", "A"]
GERMAN = ["7", "8", "9", "10", "U", "O", "K", "A"]
BLACK, GREEN, RED, AMBER = ("#151515", "#151515"), ("#12833a", "#0b5c27"), ("#d3141c", "#8f0a10"), ("#ef9500", "#9a5a00")

CLUB = ('<circle cy="-24" r="19"/><circle cx="-22" cy="6" r="19"/><circle cx="22" cy="6" r="19"/><circle r="10"/>'
        '<path d="M-5,4 C-4,24 -10,38 -20,46 H20 C10,38 4,24 5,4 Z"/>')
SPADE = ('<path d="M0,-46 C10,-30 46,-12 46,10 C46,30 22,36 6,22 C8,34 12,42 20,46 H-20 C-12,42 -8,34 -6,22 '
         'C-22,36 -46,30 -46,10 C-46,-12 -10,-30 0,-46 Z"/>')
HEART = ('<path d="M0,42 C-8,32 -46,8 -46,-16 C-46,-38 -18,-46 0,-24 C18,-46 46,-38 46,-16 C46,8 8,32 0,42 Z"/>')
DIAMOND = '<path d="M0,-48 C10,-30 22,-14 34,0 C22,14 10,30 0,48 C-10,30 -22,14 -34,0 C-22,-14 -10,-30 0,-48 Z"/>'
ACORN = ('<rect x="-4" y="-50" width="8" height="14" fill="#3e2608"/>'
         '<path d="M-20,-14 C-24,16 -10,44 0,47 C10,44 24,16 20,-14 Z" fill="#d09a44" stroke="#3e2608" stroke-width="3"/>'
         '<path d="M-28,-12 C-28,-42 28,-42 28,-12 Z" fill="#7a4e1c" stroke="#3e2608" stroke-width="3"/>'
         '<path d="M-18,-30 L-8,-14 M-4,-36 L6,-14 M10,-34 L18,-16" stroke="#d09a44" stroke-width="2.5" fill="none"/>')
LEAF = ('<path d="M0,-48 C26,-34 42,-6 32,18 C24,34 10,40 0,44 C-10,40 -24,34 -32,18 C-42,-6 -26,-34 0,-48 Z" '
        'fill="#1e8a32" stroke="#145c22" stroke-width="3"/>'
        '<path d="M0,-36 V48 M0,-10 L-16,-22 M0,-10 L16,-22 M0,10 L-20,-2 M0,10 L20,-2" stroke="#145c22" '
        'stroke-width="3" fill="none"/>')
BELL = ('<circle cy="-40" r="7" fill="none" stroke="#8a5a00" stroke-width="4"/>'
        '<circle cy="4" r="38" fill="#f5ae00" stroke="#8a5a00" stroke-width="3"/>'
        '<path d="M-37,-6 H37" stroke="#c01818" stroke-width="6"/><path d="M-16,24 H16" stroke="#8a5a00" stroke-width="4"/>'
        '<circle cy="31" r="5" fill="#8a5a00"/>')

# folder: index letters, suits as (symbol, (fill, outline) or None, letter colour), prefixes of the court files
FRENCH = ["k", "p", "h", "r"]
DECKS = {
    "french4": (RANKS, [(CLUB, BLACK, "#151515"), (SPADE, GREEN, "#12833a"), (HEART, RED, "#d3141c"),
                        (DIAMOND, AMBER, "#d97b00")], FRENCH),
    "french2": (RANKS, [(CLUB, BLACK, "#151515"), (SPADE, BLACK, "#151515"), (HEART, RED, "#d3141c"),
                        (DIAMOND, RED, "#d3141c")], FRENCH),
    "german": (GERMAN, [(ACORN, None, "#6a400e"), (LEAF, None, "#12833a"), (HEART, RED, "#d3141c"),
                        (BELL, None, "#a86a00")], ["e", "g", "h", "s"]),
}

L, M, R = 66, 100, 134
T, B = 52, 248
ROWS = {
    7: [(L, T), (R, T), (L, 150), (R, 150), (L, B), (R, B), (M, 101)],
    8: [(L, T), (R, T), (L, 150), (R, 150), (L, B), (R, B), (M, 101), (M, 199)],
    9: [(x, y) for x in (L, R) for y in (T, 117, 183, B)] + [(M, 150)],
    10: [(x, y) for x in (L, R) for y in (T, 117, 183, B)] + [(M, 84), (M, 216)],
}


def data(path: pathlib.Path, mime: str) -> str:
    return f"data:{mime};base64,{base64.b64encode(path.read_bytes()).decode()}"


def bust(path: pathlib.Path) -> str:
    """Head and shoulders of a court figure in the proportions of half a frame."""
    image = Image.open(path).convert("RGB").crop((232, 6, 792, 626)).resize((336, 372), Image.LANCZOS)
    buffer = io.BytesIO()
    image.save(buffer, "PNG")
    return f"data:image/png;base64,{base64.b64encode(buffer.getvalue()).decode()}"


def symbol(shape, colours, x, y, size, turned=False):
    paint = f'fill="{colours[0]}" stroke="{colours[1]}" stroke-width="2"' if colours else ""
    turn = " rotate(180)" if turned else ""
    return f'<g transform="translate({x},{y}) scale({size / 96}){turn}" {paint} stroke-linejoin="round">{shape}</g>'


def face(deck, suit, rank):
    letters, suits, prefixes = DECKS[deck]
    shape, colours, ink = suits[suit]
    letter = letters[rank]
    narrow = ' textLength="33" lengthAdjust="spacingAndGlyphs"' if letter == "10" else ""
    corner = (f'<text x="25" y="47" font-size="44" text-anchor="middle" fill="{ink}"{narrow}>{letter}</text>'
              + symbol(shape, colours, 25, 68, 29))
    out = [corner, f'<g transform="rotate(180 100 150)">{corner}</g>']
    if rank < 4:
        out += [symbol(shape, colours, x, y, 45, y > 150) for x, y in ROWS[7 + rank]]
    elif rank == 7:
        out.append(symbol(shape, colours, M, 150, 112))
    else:
        file = HERE / f"courts/{prefixes[suit]}{letter}.webp"
        if not file.exists():
            file = HERE / f"courts/{FRENCH[suit]}{letter}.webp"
        # The upper part of the figure, turned round for the lower half.
        half = f'<image href="{bust(file)}" x="44" y="26" width="112" height="124"/>'
        out += ['<rect x="44" y="26" width="112" height="248" fill="#fff2d8"/>',
                f'<g style="mix-blend-mode:multiply">{half}<g transform="rotate(180 100 150)">{half}</g></g>',
                '<path d="M44,150 H156" stroke="#1a1a1a" stroke-width="5"/>'
                '<path d="M44,150 H156" stroke="#f0b92c" stroke-width="2.6"/>',
                '<rect x="44" y="26" width="112" height="248" rx="4" fill="none" stroke="#1a1a1a" stroke-width="1.6"/>']
    return "".join(out)


PAPER = f'<rect x="1" y="1" width="198" height="298" rx="13" fill="#fffefa" stroke="#8d8578" stroke-width="1.4"/>'


def svg(content: str, paper: str = PAPER) -> str:
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">'
            f'{paper}{content}</svg>')


def back() -> str:
    """Blue ornament, the same both ways up."""
    rosette = "".join(
        f'<path transform="rotate({a})" d="M0,0 C10,-14 9,-30 0,-38 C-9,-30 -10,-14 0,0 Z" fill="none" '
        'stroke="#dfe8ff" stroke-width="2"/>' for a in range(0, 360, 45))
    return svg(
        '<defs><pattern id="lattice" width="14" height="14" patternUnits="userSpaceOnUse" patternTransform="translate(2 3)">'
        '<rect width="14" height="14" fill="#1f4690"/><path d="M0,7 L7,0 L14,7 L7,14 Z" fill="none" stroke="#a9bfec" '
        'stroke-width="1.3"/><circle cx="7" cy="7" r="1.6" fill="#dfe8ff"/></pattern></defs>'
        '<rect x="11" y="11" width="178" height="278" rx="7" fill="url(#lattice)" stroke="#1f4690" stroke-width="2"/>'
        '<rect x="17" y="17" width="166" height="266" rx="4" fill="none" stroke="#dfe8ff" stroke-width="1.6"/>'
        '<circle cx="100" cy="150" r="52" fill="#1f4690" stroke="#dfe8ff" stroke-width="2.4"/>'
        f'<circle cx="100" cy="150" r="46" fill="none" stroke="#a9bfec" stroke-width="1.2"/>'
        f'<g transform="translate(100,150)">{rosette}<circle r="6" fill="#dfe8ff"/></g>')


def main() -> None:
    chromium = sys.argv[1]
    out = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else HERE.parent / "app/src/main/assets/cards"
    sheets = {deck: [svg(face(deck, c // 8, c % 8)) for c in range(32)] for deck in DECKS}
    sheets["back"] = [back()] + [(HERE / f"backs/{n}.svg").read_text() for n in ("mephisto", "god")]
    with tempfile.TemporaryDirectory() as tmp, ThreadPoolExecutor(4) as pool:
        for job in [pool.submit(draw, name, cards, pathlib.Path(tmp), chromium, out) for name, cards in sheets.items()]:
            job.result()


def draw(name, cards, tmp, chromium, out) -> None:
    """Photographs a page with all cards of a deck and cuts it up."""
    page, shot = tmp / f"{name}.html", tmp / f"{name}.png"
    page.write_text(
        f"<style>@font-face{{font-family:B;src:url({data(FONT, 'font/ttf')});font-weight:100 900}}"
        "body{margin:0;width:1600px;display:flex;flex-wrap:wrap;background:transparent}"
        "div{width:200px;height:300px}text{font-family:B;font-weight:700}svg{display:block}</style>"
        + "".join(f"<div>{card}</div>" for card in cards))
    subprocess.run(
        [chromium, "--headless", "--no-sandbox", "--hide-scrollbars", "--default-background-color=00000000",
         f"--user-data-dir={tmp / name}", f"--force-device-scale-factor={SCALE}", "--window-size=1600,1200",
         f"--screenshot={shot}", page.as_uri()], check=True, capture_output=True)
    sheet = Image.open(shot).convert("RGBA")
    names = ["classic", "mephisto", "god"] if name == "back" else [str(c) for c in range(32)]
    (out / name).mkdir(parents=True, exist_ok=True)
    w, h = W * SCALE, H * SCALE
    for i, n in enumerate(names):
        x, y = i % 8 * w, i // 8 * h
        sheet.crop((x, y, x + w, y + h)).save(out / name / f"{n}.webp", quality=88, method=4)


if __name__ == "__main__":
    main()
