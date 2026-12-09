"""Generate short, wood-like ticks for the classic metronome sound."""

import sys

sys.dont_write_bytecode = True

from generate_clave_sounds import generate


if __name__ == "__main__":
    generate("classic_tick.wav", [(1100, 0.55, 0.012), (1800, 0.25, 0.006), (2600, 0.10, 0.004)], 0.85)
    generate("classic_accent.wav", [(1450, 0.55, 0.015), (2300, 0.25, 0.007), (3200, 0.10, 0.004)], 0.95)
