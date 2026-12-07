"""Generate the app's two synthesized clave-style metronome samples."""

import math
import random
import struct
import wave
from pathlib import Path

RATE = 44100
DURATION = 0.075
OUTPUT = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "res" / "raw"


def generate(filename, frequencies, gain):
    rng = random.Random(42)
    samples = []
    for index in range(round(RATE * DURATION)):
        t = index / RATE
        attack = min(1.0, t / 0.0007)
        body = sum(
            weight * math.sin(2 * math.pi * frequency * t) * math.exp(-t / decay)
            for frequency, weight, decay in frequencies
        )
        strike = 0.16 * rng.uniform(-1, 1) * math.exp(-t / 0.0015)
        tail = min(1.0, (DURATION - t) / 0.003)
        value = max(-1.0, min(1.0, gain * attack * tail * (body + strike)))
        samples.append(round(value * 32767))
    with wave.open(str(OUTPUT / filename), "wb") as output:
        output.setnchannels(1)
        output.setsampwidth(2)
        output.setframerate(RATE)
        output.writeframes(struct.pack(f"<{len(samples)}h", *samples))


if __name__ == "__main__":
    generate("metronome_tick.wav", [(1750, 0.48, 0.025), (2640, 0.25, 0.014), (3500, 0.12, 0.008)], 0.75)
    generate("metronome_accent.wav", [(2050, 0.50, 0.029), (3020, 0.26, 0.016), (3900, 0.12, 0.009)], 0.95)
