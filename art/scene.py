#!/usr/bin/env python3
# SPDX-License-Identifier: EUPL-1.2
"""Cuts the painted opponents out of scene/*.webp into app/src/main/assets/scenes.

Usage: art/scene.py [OUT]   (needs Pillow, numpy, opencv-python-headless)
Writes for each scene room.webp, left.webp and right.webp (down to the elbows,
`Stage.BOTTOM`) and hands-*.webp (`Stage.FINGERS`), which lie over the cards.
"""
import pathlib
import sys

import cv2
import numpy as np
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
SIZE = 1024
BOTTOM = round(0.9 * SIZE)
FINGERS = (320, 630, 720, 880)
OUT_SIZE = 888  # height of a figure on a screen 1200 pixels high

# Skin of the hands: hue range, least saturation and value, columns searched.
SKIN = {
    "left": (0, 16, 45, 120), "left-hell": (0, 14, 110, 70), "left-heaven": (0, 16, 26, 120),
    "right": (0, 17, 60, 110), "right-hell": (0, 10, 120, 70), "right-heaven": (4, 18, 50, 120),
}
# Painted halos are replaced: new ring (x, y, rx, ry), top of the hair, head ellipse.
HALO = {
    "left-heaven": ((512, 104, 132, 44), 118, (508, 285, 172, 172)),
    "right-heaven": ((512, 112, 136, 46), 150, (487, 300, 138, 152)),
}


def parts(mask, least):
    """The connected parts of a mask with at least `least` pixels."""
    count, labels, stats, _ = cv2.connectedComponentsWithStats(mask.astype(np.uint8))
    return np.isin(labels, [i for i in range(1, count) if stats[i, 4] >= least]).astype(np.uint8)


def disc(size):
    return cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (size, size))


def rgba(colour, mask, blur=1.0):
    alpha = cv2.GaussianBlur(mask.astype(np.float32), (0, 0), blur) * 255
    return Image.fromarray(np.dstack([colour, alpha]).clip(0, 255).astype(np.uint8), "RGBA")


def ring(x, y, rx, ry):
    line = np.zeros((SIZE, SIZE), np.float32)
    cv2.ellipse(line, (x, y), (rx, ry), 0, 0, 360, 1, 9, cv2.LINE_AA)
    core = cv2.GaussianBlur(line, (0, 0), 1.2)
    glow = np.clip(cv2.GaussianBlur(line, (0, 0), 9) * 1.7, 0, 1)
    colour = np.array([255, 206, 96]) * (1 - core[..., None]) + np.array([255, 247, 214]) * core[..., None]
    alpha = np.clip(np.maximum(core, glow * 0.75), 0, 1) * 255
    return Image.fromarray(np.dstack([colour, alpha]).clip(0, 255).astype(np.uint8), "RGBA")


def cut(name):
    picture = np.asarray(Image.open(HERE / f"scene/{name}.webp").convert("RGB"))
    hue, sat, val = cv2.split(cv2.cvtColor(picture, cv2.COLOR_RGB2HSV))
    hue, sat, val = hue.astype(int), sat.astype(int), val.astype(int)
    colour = picture.astype(np.float32)
    corners = np.concatenate([colour[:40, :40].reshape(-1, 3), colour[:40, -40:].reshape(-1, 3)])
    distance = np.abs(colour - np.median(corners, axis=0)).max(axis=2)

    # Background: its colour, connected with the upper left corner.
    near = cv2.morphologyEx((distance < (15 if name in HALO else 22)).astype(np.uint8), cv2.MORPH_CLOSE, np.ones((3, 3)))
    framed = cv2.copyMakeBorder(near, 1, 1, 1, 1, cv2.BORDER_CONSTANT, value=1)
    framed[-1, :] = 0
    _, labels = cv2.connectedComponents(framed, connectivity=4)
    figure = parts(labels[1:-1, 1:-1] != labels[0, 0], 3000)
    if name in HALO:
        _, hair, (hx, hy, hw, hh) = HALO[name]
        figure[:hair] = 0
        yy, xx = np.mgrid[0:SIZE, 0:SIZE]
        outside = ((xx - hx) / hw) ** 2 + ((yy - hy) / hh) ** 2 > 1
        glow = (yy < hair + 70) & (abs(xx - SIZE // 2) < 190) & outside & (val > 205) & (distance < 75)
        figure[cv2.morphologyEx(glow.astype(np.uint8), cv2.MORPH_OPEN, np.ones((3, 3))) > 0] = 0
        figure = parts(figure, 3000)
    elif name.startswith("left"):  # background seen through curls at the edge of the hair
        edge = (figure > 0) & (cv2.erode(figure, disc(51)) == 0)
        edge[430:] = False
        figure[edge & (distance < 62) & (val > 140) & (sat < 60)] = 0
        figure = parts(figure, 3000)
    body = rgba(colour, cv2.erode(figure, disc(5)))
    if name in HALO:
        base = ring(*HALO[name][0])
        base.alpha_composite(body)
        body = base

    low, high, least_sat, least_val = SKIN[name]
    skin = (((hue >= low) & (hue <= high)) | (hue >= 165)) & (sat >= least_sat) & (val >= least_val)
    region = np.zeros_like(skin)
    region[650:FINGERS[3], slice(380, 668) if name.startswith("left") else slice(322, 700)] = True
    if name != "right-hell":
        region &= ~((hue >= 17) & (hue <= 32) & (sat > 120))  # golden cuffs
    hands = parts(cv2.morphologyEx((skin & region).astype(np.uint8), cv2.MORPH_OPEN, np.ones((5, 5))), 700)
    hands = cv2.morphologyEx(hands, cv2.MORPH_CLOSE, disc(9))
    hands = 1 - parts(1 - hands, 6000 if name == "left-heaven" else 420)
    return body, rgba(colour, cv2.dilate(hands, disc(7)))


def save(image, path, scale):
    size = (round(image.width * scale), round(image.height * scale))
    path.parent.mkdir(parents=True, exist_ok=True)
    image.resize(size, Image.LANCZOS).save(path, quality=86, method=6)


def main():
    out = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else HERE.parent / "app/src/main/assets/scenes"
    for scene in ("pub", "hell", "heaven"):
        room = Image.open(HERE / f"scene/room-{scene}.webp").convert("RGB")
        save(room, out / scene / "room.webp", 1.25)
        for side in ("left", "right"):
            body, hands = cut(side if scene == "pub" else f"{side}-{scene}")
            save(body.crop((0, 0, SIZE, BOTTOM)), out / scene / f"{side}.webp", OUT_SIZE / SIZE)
            save(hands.crop(FINGERS), out / scene / f"hands-{side}.webp", OUT_SIZE / SIZE)


if __name__ == "__main__":
    main()
