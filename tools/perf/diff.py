"""Phase 11 performance pass: compare two runs' perf-*.png screenshots.
   python tools/perf/diff.py <run a> <run b> [view ...]
For each view: the share of pixels that differ at all, by more than 2/255 and by more than 8/255, the largest
difference, and the mean brightness of each picture. The twinkle is held still for the pictures, so with no shader
pack the same view should match almost exactly; under a pack, temporal anti-aliasing leaves small differences."""
import sys, os
import numpy as np
from PIL import Image

a, b = sys.argv[1], sys.argv[2]
views = sys.argv[3:]
da, db = f'scratch/perf/{a}', f'scratch/perf/{b}'
names = sorted(f for f in os.listdir(da) if f.endswith('.png') and os.path.exists(f'{db}/{f}'))
print(f'{"view":30} {"differ%":>8} {">2 %":>7} {">8 %":>7} {"max":>4} {"mean a":>7} {"mean b":>7}')
for f in names:
    view = f[5:-4]
    if views and view not in views:
        continue
    x = np.asarray(Image.open(f'{da}/{f}').convert('RGB'), dtype=np.int16)
    y = np.asarray(Image.open(f'{db}/{f}').convert('RGB'), dtype=np.int16)
    if x.shape != y.shape:
        print(f'{view:30} sizes differ {x.shape} {y.shape}')
        continue
    d = np.abs(x - y).max(axis=2)
    n = d.size
    print(f'{view:30} {100 * (d > 0).sum() / n:8.3f} {100 * (d > 2).sum() / n:7.3f} {100 * (d > 8).sum() / n:7.3f} {d.max():4d} {x.mean():7.3f} {y.mean():7.3f}')
