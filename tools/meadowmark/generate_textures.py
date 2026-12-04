#!/usr/bin/env python3
"""Generate seamless, palette-neutral Meadowmark grain tiles as lossless WebP.

Uses Pillow for deterministic encoding; source fields are tiled value noise, so
opposite edges wrap without visible seams. Install tools/meadowmark/requirements.txt.
"""
from __future__ import annotations

import math
import random
from functools import lru_cache
from pathlib import Path

from PIL import Image

SIZE = 128
OUT = Path(__file__).resolve().parents[2] / "app/src/main/res/drawable-nodpi"


def smooth(t: float) -> float:
    return t * t * (3.0 - 2.0 * t)


@lru_cache(maxsize=None)
def lattice_for(cells: int, seed: int) -> tuple[tuple[float, ...], ...]:
    rng = random.Random(seed)
    return tuple(tuple(rng.random() for _ in range(cells)) for _ in range(cells))


def value_noise(x: float, y: float, cells: int, seed: int) -> float:
    """Bilinear value noise on a cells×cells torus (periodic in x and y)."""
    gx = x * cells / SIZE
    gy = y * cells / SIZE
    ix, iy = math.floor(gx), math.floor(gy)
    fx, fy = smooth(gx - ix), smooth(gy - iy)
    # A small lattice is materialized once per octave, then wrapped at its edges.
    lattice = lattice_for(cells, seed)
    a = lattice[iy % cells][ix % cells]
    b = lattice[iy % cells][(ix + 1) % cells]
    c = lattice[(iy + 1) % cells][ix % cells]
    d = lattice[(iy + 1) % cells][(ix + 1) % cells]
    top = a + (b - a) * fx
    bot = c + (d - c) * fx
    return top + (bot - top) * fy


def fractal(x: int, y: int, seed: int) -> float:
    total = 0.0
    weight = 0.0
    for octave, (cells, amplitude) in enumerate(((2, 0.48), (4, 0.27), (8, 0.16), (16, 0.09))):
        total += value_noise(x, y, cells, seed + octave * 97) * amplitude
        weight += amplitude
    return total / weight


def webp(path: Path, pixels: list[tuple[int, int, int, int]]) -> None:
    """Store a lossless RGBA WebP tile, matching the blueprint's asset format."""
    image = Image.new("RGBA", (SIZE, SIZE))
    image.putdata(pixels)
    image.save(path, "WEBP", lossless=True, quality=100, method=6, exact=True)


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    cloud: list[tuple[int, int, int, int]] = []
    stone: list[tuple[int, int, int, int]] = []
    for y in range(SIZE):
        for x in range(SIZE):
            n = fractal(x, y, 0x4D454144)
            detail = value_noise(x, y, 32, 0x434C4F55)
            cloud_alpha = max(0, min(26, int((n - 0.30) * 42 + (detail - 0.5) * 8)))
            cloud.append((228, 239, 249, cloud_alpha))

            s = fractal(x, y, 0x53544F4E)
            grain = value_noise(x, y, 64, 0x47524149)
            vein = 0.5 + 0.5 * math.sin((x + 0.34 * y) * (2.0 * math.pi / SIZE) * 8.0)
            tonal = int(max(0, min(255, 220 + (s - 0.5) * 42 + (grain - 0.5) * 18 + (vein - 0.5) * 7)))
            stone_alpha = max(0, min(35, int(14 + abs(s - 0.5) * 46 + (grain - 0.5) * 10)))
            stone.append((tonal, tonal, tonal, stone_alpha))

    webp(OUT / "meadowmark_cloud_grain.webp", cloud)
    webp(OUT / "meadowmark_stone_grain.webp", stone)
    print(f"wrote {OUT / 'meadowmark_cloud_grain.webp'}")
    print(f"wrote {OUT / 'meadowmark_stone_grain.webp'}")


if __name__ == "__main__":
    main()
