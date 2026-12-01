"""Builds Real Night Sky's Milky Way (Phase 9) from NASA SVS "Deep Star Maps 2020" (public domain).

Input (git-ignored; the sources are credited in NOTICE):
  third_party_downloads/milkyway/milkyway_2020_4k.exr   4096x2048 plate carree, celestial J2000, RA 0h at the
                                                        center increasing to the left; bright (Hipparcos/Tycho)
                                                        stars already removed, faint Gaia stars still in.
Output:
  src/main/resources/assets/realnightsky/textures/sky/milky_way.png   2048x1024 RGB glow, same layout as the input
  src/main/resources/assets/realnightsky/data/milky_way_dust.bin      "star dust" points sampled from the glow
  build/milky_way_preview.png                                     a tone-mapped look at the result

Run from the repo root (needs numpy, pillow, OpenEXR):  py -3.12 -E -P tools/build_milky_way.py

Plain idea: shrink the map to half size, wipe out the remaining pinpoint stars with a median filter (our own star
catalog draws the real stars), calm the colors toward our palette (warm core, cool arms), and stretch the brightness
so faint structure and dark dust lanes both read. Then pick ~60,000 random points, more where the glow is bright,
for the faint "star dust" squares that make the band look built from the mod's own stars.
"""
import os
import struct

import numpy as np
import OpenEXR
from PIL import Image

SRC = "third_party_downloads/milkyway/milkyway_2020_4k.exr"
OUT_PNG = "src/main/resources/assets/realnightsky/textures/sky/milky_way.png"
OUT_DUST = "src/main/resources/assets/realnightsky/data/milky_way_dust.bin"
PREVIEW = "build/milky_way_preview.png"
DUST_COUNT = 60000
SEED = 9


def median3(a):
    """3x3 median per channel (edges wrap horizontally, clamp vertically)."""
    padded = np.pad(a, ((1, 1), (0, 0), (0, 0)), mode="edge")
    stack = []
    for dy in (0, 1, 2):
        row = padded[dy:dy + a.shape[0]]
        for dx in (-1, 0, 1):
            stack.append(np.roll(row, dx, axis=1))
    return np.median(np.stack(stack), axis=0)


def blur(a, passes=1):
    """Cheap separable [1 2 1] blur."""
    for _ in range(passes):
        a = (np.roll(a, 1, 1) + 2 * a + np.roll(a, -1, 1)) / 4
        p = np.pad(a, ((1, 1), (0, 0), (0, 0)), mode="edge")
        a = (p[:-2] + 2 * p[1:-1] + p[2:]) / 4
    return a


def main():
    rgb = OpenEXR.File(SRC).parts[0].channels["RGB"].pixels.astype(np.float32)
    h, w, _ = rgb.shape
    # Half size: the median of each 2x2 block's four values is the mean of the middle two (drops a lone star).
    blocks = rgb.reshape(h // 2, 2, w // 2, 2, 3).transpose(0, 2, 4, 1, 3).reshape(h // 2, w // 2, 3, 4)
    blocks = np.sort(blocks, axis=-1)
    small = (blocks[..., 1] + blocks[..., 2]) / 2
    small = median3(median3(small))
    small = blur(small, 1)

    lum = small.mean(-1)
    floor = np.percentile(lum, 30.0)
    top = np.percentile(lum, 99.85)
    v = np.clip((lum - floor) / (top - floor), 0, None)
    # Gentle stretch: lift faint arms, keep the core from saturating; dust lanes stay dark.
    shaped = np.clip(v, 0, 1.6) ** 1.15
    shaped = shaped / (1 + 0.35 * shaped) * 1.35
    shaped = np.clip(shaped, 0, 1)

    # Color: half way to grey, then a slight warm/cool grade so it sits with the mod's star colors.
    chroma = small / np.maximum(lum[..., None], 1e-6)
    chroma = 0.5 * chroma + 0.5
    warm = np.array([1.06, 0.98, 0.90], np.float32)
    cool = np.array([0.92, 0.96, 1.08], np.float32)
    t = np.clip(v / 0.8, 0, 1)[..., None]
    tint = cool + (warm - cool) * t
    color = np.clip(shaped[..., None] * chroma * tint, 0, 1)

    os.makedirs(os.path.dirname(OUT_PNG), exist_ok=True)
    Image.fromarray((color * 255 + 0.5).astype(np.uint8), "RGB").save(OUT_PNG, optimize=True)
    os.makedirs("build", exist_ok=True)
    Image.fromarray((np.clip(color * 1.6, 0, 1) ** 0.8 * 255).astype(np.uint8), "RGB").resize((1024, 512)).save(PREVIEW)

    # Star dust: points drawn in proportion to brightness^1.4 (thicker in the bright star clouds, none in dark lanes).
    hh, ww = shaped.shape
    weight = (shaped ** 1.4).ravel()
    # Pixels near the poles cover less sky: weight by cos(dec).
    dec = 90.0 - (np.arange(hh) + 0.5) / hh * 180.0
    weight = (weight.reshape(hh, ww) * np.cos(np.radians(dec))[:, None]).ravel()
    rng = np.random.default_rng(SEED)
    picks = rng.choice(weight.size, size=DUST_COUNT, p=weight / weight.sum())
    ys, xs = np.divmod(picks, ww)
    x = xs + rng.random(DUST_COUNT)
    y = ys + rng.random(DUST_COUNT)
    ra = (180.0 - x / ww * 360.0) % 360.0
    de = 90.0 - y / hh * 180.0
    level = np.clip(shaped[ys, xs] * (0.6 + 0.8 * rng.random(DUST_COUNT)), 0.05, 1.0)
    col = color[ys, xs]
    warmth = np.clip((col[:, 0] - col[:, 2]) / np.maximum(col.max(-1), 1e-3) * 4 + 0.5, 0, 1)
    with open(OUT_DUST, "wb") as f:
        f.write(b"SKWD")
        f.write(struct.pack("<I", DUST_COUNT))
        for i in range(DUST_COUNT):
            f.write(struct.pack("<HhBB", int(ra[i] / 360.0 * 65535) & 0xFFFF, int(round(de[i] / 90.0 * 32767)),
                                int(level[i] * 255), int(warmth[i] * 255)))
    print("wrote", OUT_PNG, os.path.getsize(OUT_PNG), "bytes;", OUT_DUST, os.path.getsize(OUT_DUST), "bytes")


if __name__ == "__main__":
    main()
