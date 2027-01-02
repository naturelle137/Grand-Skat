#!/usr/bin/env python3
# SPDX-License-Identifier: EUPL-1.2
"""Cuts the recordings in sounds/ into app/src/main/assets/sounds; composes heaven and the roar of hell.

Usage: art/sounds.py [OUT]   (needs numpy and FFmpeg)
Samples: Ogg Vorbis, 48 kHz, which Android mixes without delay. Rooms: loops without a seam as
WAV with IMA ADPCM for `Adpcm.kt`. Origin of the recordings: docs/third-party.md.
"""
import pathlib
import subprocess
import sys

import numpy as np

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE.parent / "app/src/main/assets/sounds"
RATE, ROOM_RATE = 48000, 24000
BLOCK = 1024  # bytes of ADPCM
LENGTH = 705 * (2 * (BLOCK - 4) + 1)  # samples of a room: whole blocks, just under a minute
SEAM = 4 * ROOM_RATE
KNOCK_GAP = 0.17  # seconds, as in Haptics.kt


def read(name, rate, start=0.0, length=None, channel=None):
    """In mono: both channels, or only `channel` where the two would cancel each other out."""
    mono = ["-ac", "1"] if channel is None else ["-af", f"pan=mono|c0=c{channel}"]
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", HERE / "sounds" / name, *mono, "-ar", str(rate), "-f", "f32le", "-"],
        check=True, stdout=subprocess.PIPE).stdout
    sound = np.frombuffer(raw, "<f4").astype(float)
    return sound[round(start * rate):][:round(length * rate) if length else None]


def write(path, sound, rate, *codec):
    subprocess.run(
        ["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(rate), "-ac", "1", "-i", "-", *codec,
         "-map_metadata", "-1", "-bitexact", path],
        check=True, input=sound.astype("<f4").tobytes())


def band(sound, rate, low, high=None):
    """Soft cuts below `low` and above `high`, without a shift in time."""
    f = np.fft.rfftfreq(len(sound), 1 / rate)
    gain = 1 / (1 + (low / np.maximum(f, 1e-3)) ** 4)
    if high:
        gain /= 1 + (f / high) ** 4
    return np.fft.irfft(np.fft.rfft(sound) * gain, len(sound))


def cut(sound, low, high=None, fade=0.05):
    """A sample with a clean start and end, at full volume."""
    sound = band(sound, RATE, low, high)
    sound[:48] *= np.linspace(0, 1, 48)
    tail = round(fade * RATE)
    sound[-tail:] *= np.cos(np.linspace(0, np.pi / 2, tail)) ** 2
    return sound / np.abs(sound).max()


def slap(click, start, wood, channel=None):
    """The snap of a card with the thud of the table below it."""
    sound = cut(read(click, RATE, start, 0.16, channel), 150)
    body = 0.35 * cut(read(wood, RATE, 0, 0.155), 90)
    sound[72:][:len(body)] += body[:len(sound) - 72]
    return sound


def knock(pitch):
    """Knuckles on the table, twice."""
    sound = read("knock-369710.flac", round(RATE / pitch), 0.0095, 0.19)
    sound = cut(sound, 60, fade=0.03)
    gap = round(KNOCK_GAP * RATE)
    both = np.zeros(gap + len(sound))
    both[:len(sound)] += 0.8 * sound
    both[gap:] += sound
    return both


def loud(sound, level):
    """To `level` dB in the loudest 50 ms; the peaks above that are rounded off."""
    power = np.convolve(sound ** 2, np.ones(2400) / 2400)
    return 0.9 * np.tanh(sound * 10 ** (level / 20) / np.sqrt(power.max()) / 0.9)


# Each a little different. Samples: start in the recording, in seconds; loudness in dB.
SAMPLES = {
    "slap": (-15, [lambda: slap("cardPlace2.ogg", 0.196, "impactWood_light_002.ogg"),
                   lambda: slap("cardPlace4.ogg", 0.334, "impactWood_light_004.ogg"),
                   lambda: slap("cardSlide6.ogg", 0.167, "impactWood_light_003.ogg", channel=0),
                   lambda: slap("cardSlide8.ogg", 0.269, "impactWood_light_000.ogg")]),
    "slide": (-24, [lambda: cut(read("cardSlide7.ogg", RATE, 0.15, 0.27), 120),
                    lambda: cut(read("cardSlide3.ogg", RATE, 0.05, 0.25), 120)]),
    "sweep": (-21, [lambda: cut(read("cardShove1.ogg", RATE, 0.09, 0.46), 120),
                    lambda: cut(read("cardShove2.ogg", RATE, 0.18, 0.44), 120)]),
    # Shorter than the pause before the first call (`Table.CALL`).
    "shuffle": (-22, [lambda: cut(read("shuffle-256508.flac", RATE, 0.64, 0.82), 120, 9000),
                      lambda: cut(read("shuffle-423767.flac", RATE, 0.08, 0.8), 120, 12000)]),
    "knock": (-15, [lambda: knock(1), lambda: knock(0.94)]),
}


def loop(sound):
    """Blends the end into the beginning; both must be longer than LENGTH together."""
    sound = sound[:LENGTH + SEAM]
    assert len(sound) == LENGTH + SEAM, "recording too short"
    fade = np.sin(np.linspace(0, np.pi / 2, SEAM))
    result = sound[:LENGTH].copy()
    result[:SEAM] = sound[:SEAM] * fade + sound[LENGTH:] * fade[::-1]
    return result


def steady(sound, strength=0.6, window=1.5):
    """Evens out the loudness of a loop over some seconds."""
    n = int(window * ROOM_RATE)
    power = np.fft.irfft(np.fft.rfft(sound ** 2) * np.fft.rfft(np.hanning(n) / np.hanning(n).sum(), len(sound)), len(sound))
    level = np.sqrt(np.maximum(np.roll(power, -n // 2), 1e-9))
    return sound * (np.median(level) / level) ** strength


def quiet(sound, level):
    """To a mean `level` in dB above 300 Hz, where small speakers begin; single peaks are rounded off."""
    heard = band(sound, ROOM_RATE, 300)
    sound = sound * 10 ** (level / 20) / np.sqrt(np.mean(heard ** 2))
    return 0.4 * np.tanh(sound / 0.4)


def circle_noise(random, shape):
    """Noise with a spectrum, as a loop."""
    f = np.fft.rfftfreq(LENGTH, 1 / ROOM_RATE)
    sound = np.fft.irfft((random.normal(size=f.size) + 1j * random.normal(size=f.size)) * shape(f), LENGTH)
    return sound / np.sqrt(np.mean(sound ** 2))


def pub():
    """A full tavern, a few tables away."""
    return steady(loop(band(read("pub-aporee-70581.ogg", ROOM_RATE), ROOM_RATE, 110, 4500)))


def hell():
    """A fire, and a deep roar that swells and falls."""
    random = np.random.default_rng(13)
    fire = steady(loop(band(read("fire-aporee-58876.ogg", ROOM_RATE), ROOM_RATE, 140, 7000)))
    fire /= np.sqrt(np.mean(fire ** 2))
    roar = circle_noise(random, lambda f: np.exp(-np.log2(np.maximum(f, 1) / 130) ** 2 / 1.2))
    turn = np.arange(LENGTH) / LENGTH * 2 * np.pi
    swell = sum(np.sin(times * turn + random.uniform(0, 7)) for times in (3, 5, 8)) / 3
    return fire + 0.9 * roar * (1 + 0.6 * swell)


def heaven():
    """A slow chord in the distance, air and a few bells. Everything turns a whole number of times."""
    random = np.random.default_rng(7)
    seconds = LENGTH / ROOM_RATE
    turn = np.arange(LENGTH) / LENGTH * 2 * np.pi
    breath = lambda times: 0.5 - 0.5 * np.cos(times * turn + random.uniform(0, 7))
    chord = np.zeros(LENGTH)
    for i, (tone, loud) in enumerate([(146.83, 1), (220, .8), (293.66, .7), (369.99, .35), (440, .4), (587.33, .22), (659.26, .12)]):
        swell = 0.35 + 0.65 * breath(2 + i % 4)
        for detune in (-0.35, 0, 0.4):
            chord += loud * swell * np.sin(round((tone + detune) * seconds) * turn + random.uniform(0, 7))
    chord /= np.sqrt(np.mean(chord ** 2))
    air = circle_noise(random, lambda f: np.exp(-np.log2(np.maximum(f, 1) / 700) ** 2 / 1.6)) * (0.5 + 0.5 * breath(5))
    bells = np.zeros(LENGTH)
    at = 2.0
    while at < seconds - 1:
        k = np.arange(5 * ROOM_RATE) / ROOM_RATE
        tone = random.choice([1174.66, 1318.51, 1479.98, 1760, 1975.53, 2349.32])
        bell = sum(loud * np.sin(2 * np.pi * tone * ratio * k) * np.exp(-k * decay)
                   for ratio, loud, decay in ((1, 1, 1.1), (2.01, .35, 2), (2.99, .15, 3.2)))
        bell *= np.minimum(1, k / 0.012) * random.uniform(0.3, 1)
        bells[(int(at * ROOM_RATE) + np.arange(k.size)) % LENGTH] += bell
        at += random.uniform(3.5, 8)
    return chord + 0.22 * air + 0.28 * bells


def main(out):
    out.mkdir(parents=True, exist_ok=True)
    for name, (level, takes) in SAMPLES.items():
        for i, take in enumerate(takes):
            write(out / f"{name}-{i}.ogg", loud(take(), level), RATE, "-c:a", "libvorbis", "-q:a", "4")
    for room in (pub, heaven, hell):
        write(out / f"room-{room.__name__}.wav", quiet(room(), -30), ROOM_RATE,
              "-c:a", "adpcm_ima_wav", "-block_size", str(BLOCK))


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else OUT)
