"""Phase 11 performance pass: turn a run's perf.txt into a table.
   python tools/perf/table.py <run name> [<run name to compare>]"""
import re, sys

def load(name):
    rows = {}
    extra = []
    for line in open(f'scratch/perf/{name}/perf.txt', encoding='utf-8', errors='replace'):
        m = re.match(r'(.+) (skywatch|vanilla): frames (\d+) fps ([\d.]+) frame_ms avg ([\d.]+) p50 ([\d.]+) p99 ([\d.]+) max ([\d.]+) \| '
                     r'prepare avg ([\d.]+) p99 ([\d.]+) max ([\d.]+) \| draw avg ([\d.]+) p99 ([\d.]+) max ([\d.]+) \| hud avg ([\d.]+).*?'
                     r'alloc_bytes/frame prepare (\d+) draw (\d+) hud (\d+) \| draws/frame ([\d.]+) \| tick avg ([\d.]+)', line)
        if m:
            g = m.groups()
            rows.setdefault(g[0], {})[g[1]] = dict(fps=float(g[3]), ms=float(g[4]), p50=float(g[5]), p99=float(g[6]), prep=float(g[8]),
                prep99=float(g[9]), prepmax=float(g[10]), draw=float(g[11]), hud=float(g[14]), alloc=int(g[15]) + int(g[16]) + int(g[17]),
                draws=float(g[18]), tick=float(g[19]))
        elif line.startswith(('start', 'done', 'journal', 'settings', 'no YACL')):
            extra.append(line.strip())
    return rows, extra

def show(name):
    rows, extra = load(name)
    print(f'== {name}')
    for e in extra:
        print('  ', e[:230])
    print(f'{"view":22} {"fps van":>8} {"fps sky":>8} {"+ms":>6} {"+ms p50":>8} {"prep":>6} {"p99":>6} {"max":>7} {"draw":>6} {"hud":>5} {"draws":>6} {"KB/fr":>6}')
    for view, r in rows.items():
        s, v = r.get('skywatch'), r.get('vanilla')
        if not s or not v:
            continue
        print(f'{view:22} {v["fps"]:8.1f} {s["fps"]:8.1f} {s["ms"] - v["ms"]:6.2f} {s["p50"] - v["p50"]:8.2f} {s["prep"]:6.0f} {s["prep99"]:6.0f} '
              f'{s["prepmax"]:7.0f} {s["draw"]:6.0f} {s["hud"]:5.1f} {s["draws"]:6.1f} {s["alloc"] / 1024:6.1f}')
    return rows

a = show(sys.argv[1])
if len(sys.argv) > 2:
    b = show(sys.argv[2])
    print(f'== added ms per frame (average): {sys.argv[1]} -> {sys.argv[2]}')
    for view in a:
        if view in b and 'vanilla' in a[view] and 'vanilla' in b[view]:
            da = a[view]['skywatch']['ms'] - a[view]['vanilla']['ms']
            db = b[view]['skywatch']['ms'] - b[view]['vanilla']['ms']
            print(f'{view:22} {da:6.2f} -> {db:6.2f}   cpu {a[view]["skywatch"]["prep"] + a[view]["skywatch"]["draw"]:5.0f} -> '
                  f'{b[view]["skywatch"]["prep"] + b[view]["skywatch"]["draw"]:5.0f} us   draws {a[view]["skywatch"]["draws"]:5.1f} -> {b[view]["skywatch"]["draws"]:5.1f}')
