"""Fetches the Phase 17 small-body tables from JPL Horizons (asteroids, comets, spacecraft).

Plain idea: ask NASA/JPL's Horizons service where each body is (position and velocity around the Sun) every few
days from 2025 to 2046, and save the replies. build_small_bodies.py turns them into small_bodies.bin. We also ask
for a handful of "check rows" (where each body appears from the Earth's center on dates between the table's steps)
that the unit tests compare our interpolation against.

Run from the repo root (needs internet; takes a minute or two, one query at a time):
    py -3.12 -I tools/fetch_small_bodies.py

Output: third_party_downloads/horizons/small_bodies/*.txt  (git-ignored; never commit)
Credit: Giorgini, JD and JPL Solar System Dynamics Group, NASA/JPL Horizons On-Line Ephemeris System,
https://ssd.jpl.nasa.gov/horizons/.
"""
import math
import os
import sys
import time
import urllib.parse
import urllib.request

API = "https://ssd.jpl.nasa.gov/api/horizons.api"
OUT = "third_party_downloads/horizons/small_bodies"
START, STOP = "2025-01-01", "2046-01-01"
JD_2026 = 2461041.5  # 2026-01-01 00:00 TT

# (id, Horizons command, step) for the Sun-centered tables
TABLE = [
    ("ceres", "1;", "10 d"),
    ("pallas", "2;", "10 d"),
    ("juno", "3;", "10 d"),
    ("vesta", "4;", "10 d"),
    ("encke", "DES=2P;CAP<2030;", "10 d"),
    ("tempel_tuttle", "DES=55P;CAP;", "10 d"),
    ("halley", "DES=1P;CAP;", "10 d"),
    ("voyager1", "-31", "30 d"),
    ("voyager2", "-32", "30 d"),
    ("pioneer10", "-23", "30 d"),
    ("pioneer11", "-24", "30 d"),
    ("new_horizons", "-98", "30 d"),
]
JWST = "-170"
JWST_STOP = "2031-11-15"
ENCKE_WINDOW_DAYS = 40


def query(params):
    url = API + "?" + urllib.parse.urlencode(params)
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=120) as reply:
                text = reply.read().decode("utf-8")
            if "$$SOE" not in text:
                raise SystemExit("Horizons gave no table:\n" + text[:3000])
            return text
        except OSError as e:
            print(f"  retrying after {e}", file=sys.stderr)
            time.sleep(5 * (attempt + 1))
    raise SystemExit("Horizons didn't answer")


def vectors(command, center, start, stop, step):
    return query({
        "format": "text", "COMMAND": f"'{command}'", "OBJ_DATA": "YES", "MAKE_EPHEM": "YES",
        "EPHEM_TYPE": "VECTORS", "CENTER": f"'{center}'", "START_TIME": f"'{start}'", "STOP_TIME": f"'{stop}'",
        "STEP_SIZE": f"'{step}'", "VEC_TABLE": "2", "OUT_UNITS": "AU-D", "REF_SYSTEM": "ICRF", "REF_PLANE": "FRAME",
        "VEC_CORR": "NONE", "CSV_FORMAT": "YES", "VEC_LABELS": "NO", "TIME_TYPE": "TDB"})


def observer(command, jds):
    """Astrometric RA/Dec (and APmag) from the Earth's center at the given TT Julian days."""
    return query({
        "format": "text", "COMMAND": f"'{command}'", "OBJ_DATA": "NO", "MAKE_EPHEM": "YES",
        "EPHEM_TYPE": "OBSERVER", "CENTER": "'500@399'", "TLIST": " ".join(f"'{jd:.5f}'" for jd in jds),
        "TLIST_TYPE": "JD", "TIME_TYPE": "TT", "QUANTITIES": "'1,9,19,20'", "ANG_FORMAT": "DEG", "CSV_FORMAT": "YES",
        "EXTRA_PREC": "YES"})


def rows(text):
    body = text.split("$$SOE", 1)[1].split("$$EOE", 1)[0]
    out = []
    for line in body.strip().splitlines():
        p = [c.strip() for c in line.split(",")]
        out.append((float(p[0]), *(float(v) for v in p[2:8])))
    return out


def perihelia(table):
    """Times of closest approach to the Sun inside a coarse table (parabola through the three nearest rows)."""
    r = [math.sqrt(x * x + y * y + z * z) for _, x, y, z, *_ in table]
    found = []
    for i in range(1, len(r) - 1):
        if r[i] <= r[i - 1] and r[i] < r[i + 1]:
            denom = r[i - 1] - 2 * r[i] + r[i + 1]
            shift = 0.5 * (r[i - 1] - r[i + 1]) / denom if denom else 0.0
            found.append(table[i][0] + shift * (table[i + 1][0] - table[i][0]))
    return found


def check_dates(first, last, count, seed):
    """Off-grid dates spread across [first, last]: never on a whole table step."""
    span = last - first
    return [first + span * ((k + 0.5) / count) + 0.37 + 0.113 * ((k * seed) % 7) for k in range(count)]


def save(name, text):
    with open(os.path.join(OUT, name), "w", encoding="utf-8") as f:
        f.write(text)


def main():
    os.makedirs(OUT, exist_ok=True)
    jd_2035 = JD_2026 + 3652.0
    for i, (name, command, step) in enumerate(TABLE):
        print(f"{name}: table ({step})")
        text = vectors(command, "500@10", START, STOP, step)
        save(f"{name}_vectors.txt", text)
        time.sleep(1.0)
        if name == "encke":
            for k, peri in enumerate(t for t in perihelia(rows(text)) if t < 2467797.5):
                # A dense window on the coarse grid: whole 10-day rows on both ends, so segments join cleanly.
                grid0 = rows(text)[0][0]
                start = grid0 + 10.0 * math.floor((peri - ENCKE_WINDOW_DAYS - grid0) / 10.0)
                stop = grid0 + 10.0 * math.ceil((peri + ENCKE_WINDOW_DAYS - grid0) / 10.0)
                print(f"  perihelion JD {peri:.2f}: dense window {start:.1f}..{stop:.1f}")
                dense = vectors(command, "500@10", f"JD{start:.1f}", f"JD{stop:.1f}", "1 d")
                save(f"encke_dense_{k}.txt", dense)
                time.sleep(1.0)
        print(f"{name}: check rows")
        dates = check_dates(JD_2026, jd_2035, 15, i + 3)
        if name == "encke":
            dates += [2461420.5 + 3.37 * k + 0.21 for k in range(14)]  # 2027-01-15 to 2027-03-01, near perihelion
        save(f"{name}_check.txt", observer(command, dates))
        time.sleep(1.0)

    print("jwst: Earth-centered track (5 d) for the fit")
    save("jwst_track.txt", vectors(JWST, "500@399", START, JWST_STOP, "5 d"))
    time.sleep(1.0)
    print("jwst: check rows")
    save("jwst_check.txt", observer(JWST, check_dates(JD_2026, 2462820.5, 15, 11)))
    print("done; next: py -3.12 -I tools/build_small_bodies.py")


if __name__ == "__main__":
    main()
