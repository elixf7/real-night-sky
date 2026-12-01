"""Builds small_bodies.bin (Phase 17) from the Horizons replies fetched by fetch_small_bodies.py.

Plain idea: each asteroid, comet and spacecraft gets a list of "snapshots" (position and velocity around the Sun every
10 or 30 days, every day near Encke's perihelia). The game draws a smooth curve between neighboring snapshots (cubic
Hermite interpolation), so a ~180 KB file gives positions good to arcseconds for 2025-2045.

Run from the repo root (after fetch_small_bodies.py):
    py -3.12 -I tools/build_small_bodies.py

It also:
  - fits JWST's estimate (a loop around the point opposite the Sun) to its Horizons track and prints the constants
    for astro/SmallBodies.java (JWST is not in the table: playtest, 2026-11-27);
  - prints the check rows as Java literals for SmallBodiesTest.

small_bodies.bin format v1 (little-endian), read by data/SmallBodyTable.java:
  header : magic b"SKSB", int32 version (1), int32 body count
  body   : uint8 n, n ASCII bytes (id, e.g. "ceres")
           int32 p, then p float64 perihelion times (JD TDB; comets only, else 0)
           int32 s segments, each:
             float64 start (JD TDB), float32 step (days), int32 rows,
             rows x float32 (x, y, z in AU; vx, vy, vz in AU/day), Sun-centered, ICRF/equatorial J2000
  Neighboring segments share their end row, so the curve is continuous.
"""
import datetime
import math
import os
import struct

SRC = "third_party_downloads/horizons/small_bodies"
OUT = "src/main/resources/assets/realnightsky/data/small_bodies.bin"
BODIES = ["ceres", "pallas", "juno", "vesta", "encke", "tempel_tuttle", "halley",
          "voyager1", "voyager2", "pioneer10", "pioneer11", "new_horizons"]
COMETS = {"encke", "tempel_tuttle", "halley"}


def table(path):
    text = open(path, encoding="utf-8").read()
    body = text.split("$$SOE", 1)[1].split("$$EOE", 1)[0]
    out = []
    for line in body.strip().splitlines():
        p = [c.strip() for c in line.split(",")]
        out.append((float(p[0]), *(float(v) for v in p[2:8])))
    return out


def check_rows(path):
    text = open(path, encoding="utf-8").read()
    body = text.split("$$SOE", 1)[1].split("$$EOE", 1)[0]
    out = []
    for line in body.strip().splitlines():
        p = [c.strip() for c in line.split(",")]
        when = datetime.datetime.strptime(p[0], "%Y-%b-%d %H:%M:%S.%f")
        jd = 2440587.5 + (when - datetime.datetime(1970, 1, 1)).total_seconds() / 86400.0
        mag = float(p[5]) if p[5] not in ("n.a.", "") else float("nan")
        out.append((jd, float(p[3]), float(p[4]), mag))
    return out


def segments(rows):
    """Splits sorted rows into runs of constant step."""
    segs = []
    cur = [rows[0], rows[1]]
    step = rows[1][0] - rows[0][0]
    for r in rows[2:]:
        if abs((r[0] - cur[-1][0]) - step) < 1e-6:
            cur.append(r)
        else:
            segs.append((step, cur))
            cur = [cur[-1], r]
            step = r[0] - cur[0][0]
    segs.append((step, cur))
    return segs


def perihelia(rows):
    """Closest approaches to the Sun: the minimum of r on the Hermite curve, found by bisection on r·v = 0."""
    found = []
    for a, b in zip(rows, rows[1:]):
        rv_a = a[1] * a[4] + a[2] * a[5] + a[3] * a[6]
        rv_b = b[1] * b[4] + b[2] * b[5] + b[3] * b[6]
        if rv_a < 0 <= rv_b:
            # r·v changes sign: interpolate linearly (dense rows near perihelion make this ~minutes accurate)
            found.append(a[0] + (b[0] - a[0]) * (-rv_a) / (rv_b - rv_a))
    return found


def solve(m, v):
    """Gaussian elimination for a small dense system."""
    n = len(v)
    a = [row[:] + [v[i]] for i, row in enumerate(m)]
    for c in range(n):
        p = max(range(c, n), key=lambda r: abs(a[r][c]))
        a[c], a[p] = a[p], a[c]
        for r in range(n):
            if r != c:
                f = a[r][c] / a[c][c]
                for k in range(c, n + 1):
                    a[r][k] -= f * a[c][k]
    return [a[i][n] / a[i][i] for i in range(n)]


def least_squares(basis_rows, y):
    n = len(basis_rows[0])
    m = [[sum(b[i] * b[j] for b in basis_rows) for j in range(n)] for i in range(n)]
    v = [sum(b[i] * yy for b, yy in zip(basis_rows, y)) for i in range(n)]
    return solve(m, v)


EPS = math.radians(23.4392911)


def sun_longitude(jd):
    """Low-precision solar longitude (degrees; ~0.01°), only for the JWST fit."""
    n = jd - 2451545.0
    g = math.radians(357.528 + 0.9856003 * n)
    return (280.460 + 0.9856474 * n + 1.915 * math.sin(g) + 0.020 * math.sin(2 * g)) % 360.0


def ecliptic(x, y, z):
    ye = y * math.cos(EPS) + z * math.sin(EPS)
    ze = -y * math.sin(EPS) + z * math.cos(EPS)
    r = math.sqrt(x * x + y * y + z * z)
    return math.degrees(math.atan2(ye, x)), math.degrees(math.asin(ze / r)), r


def jwst_basis(t, omega):
    a = omega * t
    return [1.0, math.cos(a), math.sin(a), math.cos(2 * a), math.sin(2 * a)]


def fit_jwst():
    rows = table(os.path.join(SRC, "jwst_track.txt"))
    pts = []
    for jd, x, y, z, *_ in rows:
        lam, beta, r = ecliptic(x, y, z)
        dl = (lam - sun_longitude(jd) - 180.0 + 180.0) % 360.0 - 180.0
        pts.append((jd - 2451545.0, dl, beta, r))
    best = None
    for k in range(1700, 1900):
        period = k / 10.0
        omega = 2 * math.pi / period
        basis = [jwst_basis(t, omega) for t, *_ in pts]
        cl = least_squares(basis, [p[1] for p in pts])
        cb = least_squares(basis, [p[2] for p in pts])
        err = 0.0
        for b, p in zip(basis, pts):
            el = sum(c * v for c, v in zip(cl, b)) - p[1]
            eb = sum(c * v for c, v in zip(cb, b)) - p[2]
            err += el * el + eb * eb
        if best is None or err < best[0]:
            best = (err, period, cl, cb)
    err, period, cl, cb = best
    mean_r = sum(p[3] for p in pts) / len(pts)
    print(f"JWST fit: period {period:.1f} d, rms {math.sqrt(err / len(pts)):.2f} deg over {len(pts)} rows; "
          f"mean distance {mean_r:.5f} AU = {mean_r * 1.495978707e8 / 1e6:.2f} million km")
    print("  JWST_PERIOD = " + f"{period:.1f};")
    print("  JWST_LON = {" + ", ".join(f"{c:.4f}" for c in cl) + "};")
    print("  JWST_LAT = {" + ", ".join(f"{c:.4f}" for c in cb) + "};")


def java_rows(name, rows):
    body = ",\n\t\t".join("{" + f"{jd:.5f}, {ra:.6f}, {dec:.6f}, " + ("Double.NaN" if math.isnan(m) else f"{m:.3f}") + "}"
                          for jd, ra, dec, m in rows)
    return f"\tstatic final double[][] {name.upper()} = {{\n\t\t{body}}};"


def main():
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    out = bytearray(b"SKSB" + struct.pack("<ii", 1, len(BODIES)))
    total_rows = 0
    for name in BODIES:
        rows = table(os.path.join(SRC, f"{name}_vectors.txt"))
        if name == "encke":
            k = 0
            while os.path.exists(os.path.join(SRC, f"encke_dense_{k}.txt")):
                rows += table(os.path.join(SRC, f"encke_dense_{k}.txt"))
                k += 1
            by_time = {round(r[0], 6): r for r in rows}
            rows = [by_time[t] for t in sorted(by_time)]
        peris = perihelia(rows) if name in COMETS else []
        segs = segments(rows)
        out += struct.pack("<B", len(name)) + name.encode("ascii")
        out += struct.pack("<i", len(peris)) + b"".join(struct.pack("<d", p) for p in peris)
        out += struct.pack("<i", len(segs))
        for step, seg in segs:
            out += struct.pack("<dfi", seg[0][0], step, len(seg))
            for r in seg:
                out += struct.pack("<6f", *r[1:7])
            total_rows += len(seg)
        print(f"{name}: {len(rows)} rows in {len(segs)} segments, "
              f"{rows[0][0]:.1f}..{rows[-1][0]:.1f}" + (f", perihelia {[round(p, 3) for p in peris]}" if peris else ""))
    with open(OUT, "wb") as f:
        f.write(out)
    print(f"wrote {OUT}: {len(out) / 1024:.1f} KB ({total_rows} rows)")
    fit_jwst()

    print("\n// ---- check rows for SmallBodiesTest (jd TT, RA deg, Dec deg, APmag) ----")
    for name in BODIES + ["jwst"]:
        print(java_rows(name, check_rows(os.path.join(SRC, f"{name}_check.txt"))))


if __name__ == "__main__":
    main()
