#!/usr/bin/env python3
"""Synthesises Parlo's two message sounds, both original, from plain sine waves.

    message_sent.wav      a soft rising swoosh, about 0.35 s
    message_received.wav  a light two-tone pop, about 0.3 s

Standard library only. Run from the repository root:

    python3 -I tools/sounds/make_sounds.py
"""

import math
import random
import struct
import wave
from pathlib import Path

RATE = 22050
OUT = Path("core/messaging/src/main/res/raw")


def write(name: str, samples: list[float]) -> None:
    peak = max(abs(s) for s in samples) or 1.0
    # A few milliseconds of fade at the end, so the sound never ends in a click.
    tail = int(0.008 * RATE)
    for i in range(tail):
        samples[-1 - i] *= i / tail
    data = b"".join(struct.pack("<h", int(s / peak * 0.8 * 32767)) for s in samples)
    OUT.mkdir(parents=True, exist_ok=True)
    with wave.open(str(OUT / name), "wb") as f:
        f.setnchannels(1)
        f.setsampwidth(2)
        f.setframerate(RATE)
        f.writeframes(data)
    print(f"{name}: {len(samples) / RATE:.2f} s, {len(data) / 1024:.1f} KB")


def sent() -> list[float]:
    """A tone sliding up from 420 Hz to 1500 Hz under a soft bell-shaped envelope, with a breath of noise."""
    n = int(0.35 * RATE)
    rng = random.Random(7)
    phase, out, noise = 0.0, [], 0.0
    for i in range(n):
        t = i / n
        freq = 420 + (1500 - 420) * t * t
        phase += 2 * math.pi * freq / RATE
        envelope = math.sin(math.pi * t) ** 2 * (1 - 0.3 * t)
        # Low-passed noise gives the air in the swoosh.
        noise += 0.15 * (rng.uniform(-1, 1) - noise)
        out.append(envelope * (math.sin(phase) + 0.25 * math.sin(2 * phase) + 0.5 * noise))
    return out


def received() -> list[float]:
    """Two short rounded notes, a fifth apart, each fading out quickly."""
    out = [0.0] * int(0.3 * RATE)
    for start, freq in ((0.0, 880.0), (0.11, 1318.5)):
        first = int(start * RATE)
        for i in range(first, len(out)):
            t = (i - first) / RATE
            attack = min(1.0, t / 0.006)
            decay = math.exp(-t * 16)
            out[i] += attack * decay * (math.sin(2 * math.pi * freq * t) + 0.2 * math.sin(4 * math.pi * freq * t))
    return out


if __name__ == "__main__":
    write("message_sent.wav", sent())
    write("message_received.wav", received())
