#!/usr/bin/env python3
# SPDX-License-Identifier: EUPL-1.2
"""Lets the players say voices/lines.json for app/src/main/assets/voices.

    art/voices.py invent RAW WHO...   makes people up from their description: RAW/<who>/person-<n>.wav
    art/voices.py sample RAW WHO...   RAW/<who>/person.wav, the one you like, reads the sample
    art/voices.py say RAW WHO...      says like voices/<who>.flac, the best sample, whatever is new or not in RAW
    art/voices.py listen RAW WHO...   writes down what is heard in all takes
    art/voices.py pick RAW WHO...     chooses; for a line with "?" delete the takes and start again with `say`
    art/voices.py cut RAW WHO...      trims the chosen takes, evens them out and writes the assets

WHO: gerda hinnerk woman man. They are nobody: never let them imitate a real person.
The voice takes its accent from the sample, not from the description: an English one in the sample is in
every line. Hence `sample` takes over the timbre only; "tongue" is the language whose r is heard in it.
Needs numpy, scipy, soundfile, qwen-tts ($QWEN_DESIGN, $QWEN_BASE: folders of the models in docs/third-party.md),
for `listen` transformers and $PHONES, a copy of facebook/wav2vec2-xlsr-53-espeak-cv-ft, for `pick` espeak-ng, for
`cut` an FFmpeg with Rubber Band. Only `pick` and `cut` do without a graphics card.
"""
import hashlib
import json
import os
import pathlib
import re
import subprocess
import sys
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE.parent / "app/src/main/assets/voices"
VOICES = json.loads((HERE / "voices/lines.json").read_text())
RATE = 24000
LOUDNESS = -20  # dB while somebody speaks
TAKES = 6
BATCH = 64

BIDS = sorted({suit * n for suit in range(9, 13) for n in range(2, 19)} | {24 * n for n in range(2, 12)} | {23, 35, 46, 59})
ONES = ["", "ein", "zwo", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf",
        "dreizehn", "vierzehn", "fünfzehn", "sechzehn", "siebzehn", "achtzehn", "neunzehn"]
TENS = ["", "", "zwanzig", "dreißig", "vierzig", "fünfzig", "sechzig", "siebzig", "achtzig", "neunzig"]
SPELT_OUT = 80  # Below, nobody at the table says the tens, for the next bid is never far away.


def number(n):
    if n >= 100:
        return ("" if n < 200 else ONES[n // 100]) + "hundert" + number(n % 100)
    if n < 20:
        return ONES[n]
    return (ONES[n % 10] + "und" if n % 10 else "") + TENS[n // 10]


def lines(voice):
    """Key, words to show and words for the model of everything that `voice` says."""
    me = VOICES[VOICES[voice].get("like", voice)]
    me = me | {"lines": me["lines"] | VOICES[voice].get("lines", {})}
    for bid in BIDS:
        words = "null" if bid == 23 else number(bid % 10 if 20 < bid < SPELT_OUT and bid % 10 else bid)
        for standard, own in me["numbers"]:
            words = words.replace(standard, own)
        yield f"bid-{bid}", [words.strip().capitalize() + "!"]
    for game, calls in me["games"].items():
        yield game, calls
        # Ouvert includes the other stages, except that Null is also played ouvert with the Skat.
        for said in (["hand"], ["ouvert"], ["hand", "ouvert"]) if game == "null" else \
                (["hand"], ["ouvert"], ["hand", "schneider"], ["hand", "schwarz"]):
            key = [game, "hand", "ouvert"] if said == ["ouvert"] and game != "null" else [game, *said]
            yield "-".join(key), [calls[0].rstrip("!") + "".join(me["stages"][s] for s in said) + "!"]
    yield from me["lines"].items()
    for topic, remarks in me.get("remarks", {}).items():
        yield topic, [german for german, _ in remarks]


def spoken(voice):
    for key, calls in lines(voice):
        for i, call in enumerate(calls):
            yield f"{key}-{i}", call.split("|")[-1]


def qwen(model):
    import torch
    from qwen_tts import Qwen3TTSModel
    torch.seed()
    return Qwen3TTSModel.from_pretrained(os.environ[model], device_map="cuda" if torch.cuda.is_available() else "cpu")


def write(folder, names, result):
    import soundfile as sf
    sounds, rate = result
    for name, sound in zip(names, sounds):
        sf.write(folder / f"{name}.wav", sound, rate)


def invent(folder, n=6):
    me = VOICES[folder.name]
    write(folder, [f"person-{i}" for i in range(n)], qwen("QWEN_DESIGN").generate_voice_design(
        text=[me["sample"]] * n, instruct=[me["person"]] * n, language=["German"] * n, max_new_tokens=230))


def sample(folder, n=6):
    me = VOICES[folder.name]
    model = qwen("QWEN_BASE")
    timbre = model.create_voice_clone_prompt(ref_audio=str(folder / "person.wav"), x_vector_only_mode=True)
    write(folder, [f"sample-{i}" for i in range(n)], model.generate_voice_clone(
        text=[me["sample"]] * n, language=[me["tongue"]] * n, voice_clone_prompt=timbre * n, max_new_tokens=230))


def say(folder):
    """What RAW/<who>/said.json does not have yet, or had in other words or after another sample."""
    sample = HERE / f"voices/{folder.name}.flac"
    version = hashlib.sha1(sample.read_bytes()).hexdigest()[:8]
    log = folder / "said.json"
    said = json.loads(log.read_text()) if log.exists() else {}
    work = [(f"{name}-{take}", words) for take in range(TAKES) for name, words in spoken(folder.name)]
    work = [(name, words) for name, words in work
            if said.get(name) != [words, version] or not (folder / f"{name}.wav").exists()]
    if not work:
        return
    model = qwen("QWEN_BASE")
    voice = model.create_voice_clone_prompt(ref_audio=str(sample), ref_text=VOICES[folder.name]["sample"])
    for start in range(0, len(work), BATCH):
        names, words = zip(*work[start:start + BATCH])
        write(folder, names, model.generate_voice_clone(
            text=list(words), language=["German"] * len(words), voice_clone_prompt=voice * len(words), max_new_tokens=60))
        said |= {name: [text, version] for name, text in zip(names, words)}
        log.write_text(json.dumps(said, ensure_ascii=False, indent=0))


# Sounds that no German makes.
FOREIGN = {"ɹ", "ɻ", "æ", "ɚ", "ɝ", "ʌ", "oʊ", "eɪ", "dʒ", "ʒ", "θ", "ð", "w"}


def phones(files):
    """What is heard in each file, in IPA."""
    import numpy as np
    import soundfile as sf
    import torch
    from scipy.signal import resample_poly
    from transformers import Wav2Vec2ForCTC
    path = pathlib.Path(os.environ["PHONES"])
    symbols = {i: symbol for symbol, i in json.loads((path / "vocab.json").read_text()).items()}
    device = "cuda" if torch.cuda.is_available() else "cpu"
    model = Wav2Vec2ForCTC.from_pretrained(path).to(device).eval()
    for file in files:
        sound, rate = sf.read(file, dtype="float32")
        sound = np.pad(resample_poly(sound, 16000, rate), 5000)
        with torch.inference_mode():
            heard = model(torch.tensor((sound - sound.mean()) / (sound.std() + 1e-7))[None].to(device)).logits[0].argmax(-1).tolist()
        yield [symbols[a] for a, b in zip(heard, [None] + heard) if a != b and not symbols[a].startswith("<")]


def plain(sounds):
    """IPA without the differences that neither the listener nor a dialect takes seriously."""
    return re.sub("o[øy]", "oi", re.sub("[ˈˌː\\s]", "", "".join(sounds)).translate(str.maketrans("ɾʁʀɐɜɪʊɛəœɔɑʏɡ", "rrrrriueeøoayg")))


def expected(words):
    return plain(subprocess.run(["espeak-ng", "-v", "de", "--ipa", "-q", words], check=True, capture_output=True, text=True).stdout)


def distance(a, b):
    """From 0, the same, to 1."""
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        before, row[0] = row[0], i
        for j, y in enumerate(b, 1):
            before, row[j] = row[j], min(row[j] + 1, row[j - 1] + 1, before + (x != y))
    return row[-1] / max(len(a), len(b), 1)


def likeness(name):
    """A function: how much more a sound resembles this voice than any of the others. The voice sometimes slips."""
    import numpy as np
    import soundfile as sf
    encoder = qwen("QWEN_BASE").model

    def person(sound, rate):
        sound = np.tile(sound, int(np.ceil(2 * rate / len(sound)))).astype("float32")
        return encoder.extract_speaker_embedding(audio=sound, sr=rate).float().flatten().cpu().numpy()
    known = {voice: person(*sf.read(HERE / f"voices/{voice}.flac")) for voice in VOICES}

    def like(sound, rate):
        heard = person(sound, rate)
        near = {voice: heard @ other / np.linalg.norm(heard) / np.linalg.norm(other) for voice, other in known.items()}
        return near.pop(name) - max(near.values())
    return like


def pause(sound, rate):
    """Seconds of the longest silence inside: behind a noise before the word, or where the voice got stuck."""
    import numpy as np
    step = rate // 100
    level = np.sqrt(np.mean(sound[:len(sound) // step * step].reshape(-1, step) ** 2, axis=1))
    return max(map(len, "".join("x" if x > level.max() / 40 else " " for x in level).strip().split("x"))) / 100


def syllables(words):
    return len(re.findall("o-u|aa|ee|oo|ei|ie|au|eu|äu|[aeiouäöüy]", words.lower()))


def listen(folder):
    import numpy as np
    import soundfile as sf
    like = likeness(folder.name)
    files = [file for name, _ in spoken(folder.name) for file in sorted(folder.glob(f"{name}-?.wav"))]
    takes = {}
    for file, heard in zip(files, phones(files)):
        sound, rate = sf.read(file)
        if heard and sound.any():
            cut_off = np.abs(sound[-rate // 50:]).max() > 0.25 * np.abs(sound).max()
            sound = trim(sound, rate)
            takes[file.name] = {"heard": heard, "seconds": len(sound) / rate, "cut_off": bool(cut_off),
                                "likeness": float(like(sound, rate)), "pause": pause(sound, rate)}
    (folder / "heard.json").write_text(json.dumps(takes, ensure_ascii=False))


def pick(folder):
    """For each line the take that is closest to the words and to the other takes, and has no other flaw."""
    from math import log
    from statistics import mean, median
    script = list(spoken(folder.name))
    tempo = VOICES[folder.name].get("tempo", 1)
    takes = defaultdict(dict)
    for file, take in json.loads((folder / "heard.json").read_text()).items():
        takes[file.rpartition("-")[0]][file] = take | {"plain": plain(take["heard"])}
    lengths = defaultdict(list)
    for name, words in script:
        lengths[syllables(words)] += [take["seconds"] for take in takes[name].values()]
    best = {}
    for name, words in script:
        options, target = takes[name], expected(words)
        if not options:
            print("?", folder.name, name, words, "nothing")
            continue
        usual = median(lengths[syllables(words)])

        def flaws(file):
            take = options[file]
            late = log(take["seconds"] / usual)
            return distance(take["plain"], target) \
                + mean([distance(take["plain"], other["plain"]) for key, other in options.items() if key != file] or [1]) \
                + 0.5 * sum(x in FOREIGN for x in take["heard"]) \
                + 0.3 * take["cut_off"] \
                + max(0, 2 * abs(late) - 0.5) + 0.3 * max(0, late) \
                + 50 * max(0, 0.01 - take["likeness"]) \
                + (take["pause"] / tempo > (0.5 if re.search("[.!?] ", words) else 0.3 if "," in words else 0.12)) \
                + ("zwo" in words.lower() and "tsva" in take["plain"])  # It likes to read "zwei".
        best[name] = min(options, key=flaws)
        take = options[best[name]]
        wrong = distance(take["plain"], target)
        print("?" if wrong > 0.45 or flaws(best[name]) - wrong > 0.7 else " ", f"{folder.name} {name:26} {words:36}",
              "".join(take["heard"]), "%.2f s, likeness %.2f, wrong %.2f, flaws %.2f" % (take["seconds"], take["likeness"], wrong, flaws(best[name])))
    (folder / "best.json").write_text(json.dumps(best, indent=0))


def trim(sound, rate):
    """Without the silence around it."""
    import numpy as np
    step = rate // 100
    level = np.sqrt(np.mean(sound[:len(sound) // step * step].reshape(-1, step) ** 2, axis=1))
    heard = np.flatnonzero(level > level.max() * 10 ** (-38 / 20))
    return sound[max(0, heard[0] - 2) * step:(heard[-1] + 5) * step]


def finish(sound, rate):
    """Trimmed, without rumble, as loud as the others, with soft ends."""
    import numpy as np
    from scipy import signal
    sound = signal.sosfiltfilt(signal.butter(2, 90, "hp", fs=rate, output="sos"), sound)
    sound = trim(sound, rate)
    step = rate // 50
    power = np.mean(sound[:len(sound) // step * step].reshape(-1, step) ** 2, axis=1)
    sound = sound * 10 ** (LOUDNESS / 20) / np.sqrt(np.mean(power[power > power.max() * 10 ** (-20 / 10)]))
    sound = 0.8 * np.tanh(sound / 0.8)
    fade = rate // 100
    sound[:fade // 2] *= np.linspace(0, 1, fade // 2)
    sound[-3 * fade:] *= np.linspace(1, 0, 3 * fade)
    return sound


def export(source, target, tempo):
    """Writes the finished line and returns its milliseconds. Opus, for it has next to no header."""
    import numpy as np
    import soundfile as sf
    sound, rate = sf.read(source)
    raw = ["-f", "f32le", "-ar", str(rate), "-ac", "1"]
    if tempo != 1:
        sound = np.frombuffer(subprocess.run(
            ["ffmpeg", "-v", "error", *raw, "-i", "-", "-af", f"rubberband=tempo={tempo}:window=short", *raw, "-"],
            check=True, capture_output=True, input=sound.astype("<f4").tobytes()).stdout, "<f4").astype(float)
    sound = finish(sound, rate)
    target.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(
        ["ffmpeg", "-v", "error", "-y", *raw, "-i", "-", "-ar", str(RATE), "-c:a", "libopus", "-b:a", "32k",
         "-application", "voip", "-map_metadata", "-1", "-bitexact", target],
        check=True, input=sound.astype("<f4").tobytes())
    return round(1000 * len(sound) / rate)


def cut(folder):
    """Replaces the recordings of one voice, once all of them are chosen."""
    voice = folder.name
    best = json.loads((folder / "best.json").read_text())
    missing = [name for name, _ in spoken(voice) if name not in best]
    if missing:
        sys.exit(f"{voice}: no good take of {missing}; delete their files, then say and pick again")
    with ThreadPoolExecutor(8) as workers:
        jobs = {name: workers.submit(export, folder / best[name], OUT / voice / f"{name}.ogg", VOICES[voice].get("tempo", 1))
                for name, _ in spoken(voice)}
        mine = {key: [{"text": call.split("|")[0], "millis": jobs[f"{key}-{i}"].result()} for i, call in enumerate(calls)]
                for key, calls in lines(voice)}
    for topic, remarks in VOICES[voice].get("remarks", {}).items():
        for line, (_, english) in zip(mine[topic], remarks):
            line["english"] = english
    index = json.loads((OUT / "lines.json").read_text()) if (OUT / "lines.json").exists() else {}
    (OUT / "lines.json").write_text(json.dumps(index | {voice: mine}, ensure_ascii=False, separators=(",", ":")) + "\n")
    for old in (OUT / voice).glob("*.ogg"):
        if old.stem not in jobs:
            old.unlink()


if __name__ == "__main__":
    what, raw = sys.argv[1], pathlib.Path(sys.argv[2])
    for name in sys.argv[3:]:
        (raw / name).mkdir(parents=True, exist_ok=True)
        {"invent": invent, "sample": sample, "say": say, "listen": listen, "pick": pick, "cut": cut}[what](raw / name)
