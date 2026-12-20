#!/usr/bin/env python3
"""Synthesizes the app's sound effects into app/src/main/res/raw. Run from the repository root.

The sounds are short and soft on purpose: a wrong answer gets a gentle low "bonk", not a harsh
buzz. Everything is generated here, so there are no third-party audio licences to track.
"""
import math
import struct
import wave
from pathlib import Path

RATE = 22050
OUT = Path("app/src/main/res/raw")


def tone(freq, seconds, volume=0.5, attack=0.005, decay=6.0, harmonics=((1, 1.0),), bend=0.0):
    samples = []
    n = int(RATE * seconds)
    phase = [0.0] * len(harmonics)
    for i in range(n):
        t = i / RATE
        env = min(1.0, t / attack) * math.exp(-decay * t)
        f = freq * (1 + bend * t / seconds)
        value = 0.0
        for k, (mult, amp) in enumerate(harmonics):
            phase[k] += 2 * math.pi * f * mult / RATE
            value += amp * math.sin(phase[k])
        samples.append(volume * env * value / sum(a for _, a in harmonics))
    return samples


def silence(seconds):
    return [0.0] * int(RATE * seconds)


def mix(*tracks):
    length = max(len(t) for t in tracks)
    return [sum(t[i] for t in tracks if i < len(t)) for i in range(length)]


def offset(samples, seconds):
    return silence(seconds) + samples


def write(name, samples):
    peak = max(1e-9, max(abs(s) for s in samples))
    scale = min(1.0, 0.9 / peak)
    fade = int(RATE * 0.01)
    data = bytearray()
    for i, s in enumerate(samples):
        if i > len(samples) - fade:
            s *= (len(samples) - i) / fade
        data += struct.pack("<h", int(max(-1.0, min(1.0, s * scale)) * 32767))
    with wave.open(str(OUT / f"{name}.wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(bytes(data))


BELL = ((1, 1.0), (2, 0.4), (3, 0.15))
SOFT = ((1, 1.0), (2, 0.2))

OUT.mkdir(parents=True, exist_ok=True)
# Correct: two rising bell notes, C6 then E6.
write("sfx_correct", mix(tone(1046.5, 0.35, 0.5, decay=9, harmonics=BELL), offset(tone(1318.5, 0.4, 0.5, decay=8, harmonics=BELL), 0.08)))
# Wrong: a soft low "bonk" that falls a little.
write("sfx_wrong", tone(196.0, 0.32, 0.6, attack=0.01, decay=9, harmonics=SOFT, bend=-0.25))
# Diamond: a quick sparkle up an arpeggio.
write("sfx_diamond", mix(*[offset(tone(f, 0.25, 0.35, decay=14, harmonics=BELL), i * 0.045)
                         for i, f in enumerate((1567.98, 2093.0, 2637.0, 3136.0))]))
# Level up: a short fanfare, C5 E5 G5 and a held C6.
notes = [(523.25, 0.0, 0.18), (659.25, 0.15, 0.18), (783.99, 0.30, 0.18), (1046.5, 0.45, 0.7)]
write("sfx_level_up", mix(*[offset(tone(f, d, 0.45, decay=3.5, harmonics=BELL), at) for f, at, d in notes],
                          offset(tone(523.25, 0.7, 0.2, decay=3, harmonics=SOFT), 0.45)))
# Pop: a bubble.
write("sfx_pop", tone(900.0, 0.08, 0.5, attack=0.002, decay=40, harmonics=SOFT, bend=0.8))
# Countdown tick and the "GO!".
write("sfx_tick", tone(880.0, 0.12, 0.4, decay=25, harmonics=SOFT))
write("sfx_go", mix(tone(1318.5, 0.4, 0.45, decay=6, harmonics=BELL), tone(659.25, 0.4, 0.3, decay=6, harmonics=SOFT)))
print("written to", OUT)
