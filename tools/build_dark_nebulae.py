"""Builds Real Night Sky's dark nebula outlines (Phase 16) from our own Milky Way map.

Input:  src/main/resources/assets/realnightsky/textures/sky/milky_way.png (ours, from NASA SVS Deep Star Maps 2020,
        public domain; 2048x1024 plate carree, RA 0h at the center increasing to the left, Dec +90 at the top).
Output: src/main/resources/assets/realnightsky/data/dark_nebulae.tsv   id, then the outline as "ra,dec" pairs (degrees)
        build/dark_nebulae/<id>.png                                  a check image: the map with the outline on it

Plain idea: a dark nebula is a hole in the Milky Way's glow. For each cloud we know roughly where it is (a seed point
and a search box, typed from Barnard 1927 / Wikipedia positions).
Inside the box we smooth the glow, compare each pixel with the glow around it, and call it "dark" when it's much
dimmer than its surroundings. The dark patch touching the seed is the cloud; we walk around its edge and simplify that
path to a few dozen points. Because the outline comes from the same map the player sees, it hugs the gap they see.

Run from the repo root (needs numpy, pillow):  py -3.12 -E -P tools/build_dark_nebulae.py
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw

MAP = "src/main/resources/assets/realnightsky/textures/sky/milky_way.png"
OUT = "src/main/resources/assets/realnightsky/data/dark_nebulae.tsv"
CHECK = "build/dark_nebulae"

# id -> seeds (ra, dec in degrees; one or more points known to be inside), search box (ra0, ra1, dec0, dec1),
# darkness threshold (pixel / surroundings), smoothing radius and surroundings radius (pixels), points to keep, and
# how far apart (pixels) fragments may be and still count as one cloud.
# Seeds: Coalsack centre 12h31m -63.7 (OpenNGC C099); Pipe stem B59 17h11m -27.5, bowl B78 17h33m -26.0;
# Great Rift seeds along the lane in Aquila, Serpens/Ophiuchus and Cygnus.
CLOUDS = {
    "c99": ([(187.8, -63.7), (184.0, -63.0), (191.0, -64.5)], (175.0, 200.0, -70.0, -57.0), 0.86, 1, 24, 28, 0),
    "pipe": ([(257.8, -27.5), (263.3, -26.0)], (250.0, 270.0, -31.0, -22.0), 0.80, 1, 10, 30, 0),
    "great_rift": ([(284.0, 2.0), (278.0, -6.0), (296.0, 18.0), (304.0, 33.0), (289.0, 8.0)],
                   (265.0, 315.0, -15.0, 45.0), 0.72, 2, 26, 60, 3),
}


def ra_to_x(ra, w):
    return (w / 2 - ra / 360.0 * w) % w


def x_to_ra(x, w):
    return ((w / 2 - x) / w * 360.0) % 360.0


def dec_to_y(dec, h):
    return (90.0 - dec) / 180.0 * h


def y_to_dec(y, h):
    return 90.0 - y / h * 180.0


def box_blur(a, r):
    if r <= 0:
        return a
    k = 2 * r + 1
    p = np.pad(a, r, mode="edge")
    c = np.cumsum(np.cumsum(p, 0), 1)
    c = np.pad(c, ((1, 0), (1, 0)))
    return (c[k:, k:] - c[:-k, k:] - c[k:, :-k] + c[:-k, :-k]) / (k * k)


def trace(mask):
    """Moore-neighbour boundary walk of the region touching mask's True pixels; returns (x, y) points."""
    ys, xs = np.nonzero(mask)
    start = min(zip(ys, xs))  # top-most, then left-most pixel
    y0, x0 = start
    dirs = [(-1, 0), (-1, 1), (0, 1), (1, 1), (1, 0), (1, -1), (0, -1), (-1, -1)]
    path = [(x0, y0)]
    cur, back = (y0, x0), 6  # came from the left
    for _ in range(100000):
        for k in range(8):
            d = (back + 1 + k) % 8
            ny, nx = cur[0] + dirs[d][0], cur[1] + dirs[d][1]
            if 0 <= ny < mask.shape[0] and 0 <= nx < mask.shape[1] and mask[ny, nx]:
                back = (d + 4) % 8
                cur = (ny, nx)
                break
        else:
            break
        if cur == (y0, x0):
            break
        path.append((cur[1], cur[0]))
    return path


def simplify(points, keep):
    """Douglas-Peucker on a closed path, loosening the tolerance until at most `keep` points remain."""
    def dp(pts, tol):
        if len(pts) < 3:
            return pts
        (x0, y0), (x1, y1) = pts[0], pts[-1]
        dx, dy = x1 - x0, y1 - y0
        n = math.hypot(dx, dy) or 1e-9
        dists = [abs(dy * (x - x0) - dx * (y - y0)) / n for x, y in pts[1:-1]]
        i = int(np.argmax(dists)) + 1
        if dists[i - 1] > tol:
            return dp(pts[:i + 1], tol)[:-1] + dp(pts[i:], tol)
        return [pts[0], pts[-1]]
    tol = 0.5
    half = len(points) // 2
    while True:
        out = dp(points[:half + 1], tol)[:-1] + dp(points[half:] + [points[0]], tol)[:-1]
        if len(out) <= keep:
            return out
        tol *= 1.25


def region(lum, seeds, box, threshold, smooth, around, h, w, shift, merge):
    """The dark pixels connected to the seeds, inside the box (array coordinates of the crop, plus its origin)."""
    ra0, ra1, dec0, dec1 = box
    xa, xb = sorted((int(ra_to_x(ra1, w) + shift) % w, int(ra_to_x(ra0, w) + shift) % w))
    ya, yb = int(dec_to_y(dec1, h)), int(dec_to_y(dec0, h))
    pad = around + 2
    crop = lum[max(0, ya - pad):yb + pad, max(0, xa - pad):xb + pad]
    oy, ox = max(0, ya - pad), max(0, xa - pad)
    smooth_lum = box_blur(crop, smooth)
    surround = box_blur(crop, around)
    dark = smooth_lum < threshold * surround
    inside = np.zeros_like(dark)
    inside[ya - oy:yb - oy, xa - ox:xb - ox] = True
    dark &= inside
    # Flood fill from the seeds.
    filled = np.zeros_like(dark)
    stack = []
    for ra, dec in seeds:
        sx, sy = int(ra_to_x(ra, w) + shift) % w - ox, int(dec_to_y(dec, h)) - oy
        # A seed typed from a catalog position may sit a pixel or two off the dark patch: use the nearest dark pixel.
        near = [(abs(dy) + abs(dx), sy + dy, sx + dx) for dy in range(-6, 7) for dx in range(-6, 7)
                if 0 <= sy + dy < dark.shape[0] and 0 <= sx + dx < dark.shape[1] and dark[sy + dy, sx + dx]]
        if near:
            _, ny, nx = min(near)
            stack.append((ny, nx))
        else:
            print(f"  seed {ra},{dec} isn't near anything dark at this threshold")
    while stack:
        y, x = stack.pop()
        if filled[y, x] or not dark[y, x]:
            continue
        filled[y, x] = True
        for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            ny, nx = y + dy, x + dx
            if 0 <= ny < dark.shape[0] and 0 <= nx < dark.shape[1] and not filled[ny, nx]:
                stack.append((ny, nx))
    # Join fragments a few pixels apart (the Great Rift is a chain of clouds), then keep the biggest connected piece.
    if merge > 0:
        filled = box_blur(filled.astype(np.float32), merge) > 0.3
        filled = largest(filled)
    return filled, ox, oy, crop


def largest(mask):
    labels = np.zeros(mask.shape, np.int32)
    best, best_size, n = 0, 0, 0
    for y0, x0 in zip(*np.nonzero(mask)):
        if labels[y0, x0]:
            continue
        n += 1
        size, stack = 0, [(y0, x0)]
        labels[y0, x0] = n
        while stack:
            y, x = stack.pop()
            size += 1
            for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                ny, nx = y + dy, x + dx
                if 0 <= ny < mask.shape[0] and 0 <= nx < mask.shape[1] and mask[ny, nx] and not labels[ny, nx]:
                    labels[ny, nx] = n
                    stack.append((ny, nx))
        if size > best_size:
            best, best_size = n, size
    return labels == best


def main():
    img = np.asarray(Image.open(MAP).convert("RGB"), dtype=np.float32) / 255.0
    h, w, _ = img.shape
    lum = img.mean(-1)
    os.makedirs(CHECK, exist_ok=True)
    lines = ["# Real Night Sky dark nebula outlines, traced by tools/build_dark_nebulae.py from our Milky Way map (NASA SVS "
             "Deep Star Maps 2020, public domain).", "# id\tra,dec;ra,dec;... (degrees, J2000)"]
    for oid, (seeds, box, threshold, smooth, around, keep, merge) in CLOUDS.items():
        # Roll the map so the box sits in the middle (the Coalsack straddles RA 180, the map's seam).
        shift = int(round(w / 2 - ra_to_x((box[0] + box[1]) / 2, w)))
        rolled = np.roll(lum, shift, axis=1)
        filled, ox, oy, crop = region(rolled, seeds, box, threshold, smooth, around, h, w, shift, merge)
        ox -= shift
        area = int(filled.sum())
        path = simplify(trace(filled), keep)
        pts = [(x_to_ra(x + ox + 0.5, w), y_to_dec(y + oy + 0.5, h)) for x, y in path]
        lines.append(oid + "\t" + ";".join(f"{ra:.2f},{dec:.2f}" for ra, dec in pts))
        size = (abs(max(p[0] for p in pts) - min(p[0] for p in pts)) * math.cos(math.radians(seeds[0][1])),
                max(p[1] for p in pts) - min(p[1] for p in pts))
        print(f"{oid}: {area} px, {len(pts)} points, about {size[0]:.1f}° x {size[1]:.1f}°")
        # Check image: the crop, brightened, with the outline.
        view = Image.fromarray((np.clip(crop * 2.2, 0, 1) ** 0.8 * 255).astype(np.uint8)).convert("RGB")
        scale = max(1, 480 // max(view.size))
        view = view.resize((view.size[0] * scale, view.size[1] * scale), Image.NEAREST)
        draw = ImageDraw.Draw(view)
        draw.line([(x * scale + scale / 2, y * scale + scale / 2) for x, y in path + path[:1]], fill=(255, 210, 90), width=2)
        view.save(f"{CHECK}/{oid}.png")
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print("wrote", OUT)


if __name__ == "__main__":
    main()
