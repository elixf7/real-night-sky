# Real Night Sky performance report

*Measured 2026-11-29.*

## The headline

On the test machine, Real Night Sky adds **about 0.1 to 0.2 milliseconds per frame at night**, and **nothing measurable during the day**.

What that means in frames per second (calculated from the 0.2 ms figure, not measured separately):

| Your frame rate without Real Night Sky | With Real Night Sky, at night |
|---|---|
| 60 fps | about 59 fps |
| 144 fps | about 140 fps |
| 240 fps | about 229 fps |

## What was measured

Extra time per frame, compared with vanilla's own stars in the same view:

| What you're doing | No shader pack | Complementary Reimagined |
|---|---|---|
| Looking at the night sky | 0.08–0.14 ms | 0.08–0.21 ms |
| Holding a spyglass (constellations drawing) | 0.12 ms | 0.11 ms |
| Looking through the spyglass, 10× to 80× | 0.09–0.15 ms | 0.10–0.19 ms |
| Scrolling the zoom in and out | 0.37 ms | 0.41 ms |
| From a mountaintop (Y 230) | 0.11 ms | 0.13–0.18 ms |
| Daytime | 0.03 ms | 0 ms |

Other facts:

- **Sky size:** 83,479 stars in the main catalog (8,920 visible to the naked eye) plus 502,000 fainter stars for the spyglass, 88 constellations, 727 deep-sky objects.
- **Loading:** the star catalogs load in about 140 ms on a background thread at startup, so they don't hold up the game.
- **Draw calls:** 27–30 per frame for the naked-eye sky, 39–62 through the spyglass.
- **One-time pause:** the first frame after you join a world takes 0.14–0.24 seconds to build the sky. It happens once, as the world appears.
- **File size:** the jar is about 13 MB, almost all of it star data.

## How it was tested

- **Machine:** NVIDIA RTX 5070, 1920×1080 window, render distance 16, frame cap and vsync off.
- **Mods loaded:** Fabric API, Sodium 0.9.2, Iris 1.11.7, Mod Menu, YACL.
- **Method:** the game walked through 18 fixed views on a clear new-moon night (the Milky Way at its brightest). Each view ran 5 seconds with Real Night Sky's sky and 5 seconds with vanilla's stars. The numbers above are the difference in average frame time.
- **Two setups:** no shader pack, and Complementary Reimagined r5.9.3.

## What else was checked

- The sky survives a resource reload (F3+T).
- The sky survives switching the shader pack off and on mid-game, and the look follows.
- The journal and the settings screen open.
- No Real Night Sky errors in the log in any run.
- 213 unit tests pass, including ones that guard the star brightness numbers.

## What was not tested

- Weaker graphics cards, laptops, 1440p or 4K.
- Complementary Unbound, BSL or other shader packs.
- Running without Sodium or Iris, or without Mod Menu and YACL.
- Distant Horizons, Voxy, other sky mods, zoom mods.
- A multiplayer server.
