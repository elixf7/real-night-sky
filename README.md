# Real Night Sky

![The Milky Way rising over dark hills in Minecraft](docs/images/hero-milky-way.jpg)

**The real night sky in Minecraft.** Real Night Sky replaces Minecraft's random stars with the stars, planets and constellations you would see outside, and lets you learn them through the spyglass.

As an astronomy and astrophysics nerd I've always wanted to be able to explore the real night sky in Minecraft. There are some excellent mods out there, but nothing that had the depth of content, realism, and compatibility with Complementary that I was looking for. So, I finally decided to make my own! This is my first mod, so please be kind and let me know of anything I can improve.

**Video:** [watch it on YouTube](https://www.youtube.com/watch?v=9cqvePdEG4k)

It is a client-side Fabric mod for Minecraft Java 26.3. It has its own tuned look for vanilla Minecraft and for the Complementary shader packs (Reimagined and Unbound, through Iris), and almost everything in it can be changed in the settings.

## What it does

### Real stars and the Milky Way

Over 585,000 real stars from real star catalogues, each in its real place with its real brightness and color. About 8,900 show to the naked eye. The rest appear as you zoom in with the spyglass. The Milky Way crosses the sky where it really is.

The sky turns with Minecraft's clock, and the calendar moves on too. By default a year of sky passes in 96 Minecraft days, so the constellations change with the seasons. Climb a mountain and more stars appear: the bonus starts above Y 80 and reaches up to three times as many stars at Y 150.

### All 88 constellations

Hold a spyglass and the constellations draw themselves: the lines first, then a pixel-art figure. Click once to see its name, and double click to see its story and facts.

![Orion with its lines, figure and name](docs/images/constellation-orion.jpg)

### A spyglass that works like a telescope

Raise the spyglass and scroll to zoom from 10× to 80×. Click a star, planet or nebula to get a card that says what it is, how far away it is, and something worth knowing about it. Fainter stars appear as you zoom in, and you can lock on to an object so the view follows it.

There are 727 nebulae, star clusters and galaxies to find, each drawn as pixel art. They include every Messier and Caldwell object.

![The Orion Nebula at 40× with its info card](docs/images/spyglass-orion-nebula.jpg)

![The Andromeda Galaxy at 15×, with the achievement for finding it](docs/images/spyglass-andromeda.jpg)

### Planets, moons and comets

The planets from Mercury to Neptune, and Pluto, are where they really are on the date of your sky. Jupiter's moons cast shadows on it. Saturn's rings open and close over the years. Venus shows phases, and the planets turn. Select a planet to see its path across the stars, backward loops included.

There are 13 moons: Jupiter's four big ones, six of Saturn's (Titan and Enceladus among them), Titania and Oberon at Uranus, and Triton at Neptune.

Smaller visitors are in the sky too: the asteroids Ceres, Vesta, Pallas and Juno, the comets Encke, Tempel-Tuttle and Halley, and six spacecraft (Voyager 1 and 2, Pioneer 10 and 11, New Horizons and the James Webb Space Telescope).

![Jupiter with the shadows of two moons](docs/images/jupiter-moon-shadows.png)

*Jupiter on 19 January 2027. Cropped from an 80× view and enlarged.*

### Facts and stories

The mod comes with thousands of facts, myths and stories written for it. Each star, planet, constellation and nebula shows a different fact each night, so the same object has something new to say the next time you look. Almost 400 objects also have a full story in the Star Atlas.

### The Star Atlas

Press **J** to open the Star Atlas. It is a journal that fills in as you find things. It shows a map of tonight's sky, what is worth looking for, a page of facts and stories for each object, and your achievements. **Find in sky** puts a marker on your screen that leads you to an object.

![The Star Atlas, open on tonight's sky](docs/images/star-atlas-tonight.png)

The Atlas has seven tabs: Tonight, Constellations, Stars, Solar system, Deep sky, the Observer's Log and Achievements.

**Solar system.** Every planet and moon you have seen, each with its own pixel-art sprite, plus asteroids, comets and spacecraft. The strip at the top shows what is up tonight and which way to look.

![The Solar system tab, with the planets and moons found so far](docs/images/star-atlas-planets.png)

**A page for everything you find.** Each page has the object's picture, the night you found it, how long it stays up tonight, and its story. Jupiter's page also lists its moons.

![Jupiter's page in the Star Atlas](docs/images/star-atlas-page-jupiter.png)

**Achievements.** The rarer sights earn achievements, such as the shadows of two moons on Jupiter at once. The ones you have not earned yet stay hidden as "???".

![The Achievements tab](docs/images/star-atlas-achievements.png)

### The sky depends on where and when you are

Your latitude follows your position. By default Z 0 is the equator, and the sky shifts as you travel north or south (about 56 blocks per degree). Go far enough south and the Southern Cross rises. By default it is 10,000 blocks from pole to pole, and you can change that. You can also set the sky to any real date, past or future.

![The southern Milky Way with the Southern Cross](docs/images/southern-sky.jpg)

## Full feature list

**Stars**

- Over 585,000 real stars from the HYG and AT-HYG catalogues, each at its real position in the sky
- Real brightness and real color for every star, from its measured magnitude and color
- About 8,900 stars to the naked eye. The rest fade in as you zoom, down to magnitude 10.5
- Names for over 400 stars
- The brightest stars come out first at dusk
- More stars, and brighter ones, from high ground: the bonus starts above Y 80 and is full at Y 150
- The Milky Way, from NASA's all-sky map, where it really is

**A sky that moves**

- The sky turns with Minecraft's clock, so the stars rise and set
- The seasons pass: a year of sky takes 96 Minecraft days by default, and 365 gives real-time pace
- Set the sky to any real date, past or future. The planets, moons and comets move to match
- Your latitude follows your position: Z 0 is the equator, about 56 blocks is one degree, and it is 10,000 blocks from pole to pole by default
- Or set a fixed latitude anywhere from pole to pole

**Constellations**

- All 88, with lines that draw themselves and pixel-art figures
- Click once to see its name, double click to see the story and facts
- Show them as lines, pixel art, both or off, one at a time or all at once

**Planets, moons and visitors**

- Mercury to Neptune, and Pluto, calculated for the date of your sky
- 13 moons: Io, Europa, Ganymede and Callisto at Jupiter; Titan, Rhea, Tethys, Dione, Iapetus and Enceladus at Saturn; Titania and Oberon at Uranus; Triton at Neptune
- The shadows of Jupiter's moons cross its face, Saturn's rings open and close over the years, Venus shows phases, and the planets turn
- A planet's path across the stars, backward (retrograde) loops included
- A card for conjunctions, when two planets come close together
- The asteroids Ceres, Vesta, Pallas and Juno
- The comets Encke, Tempel-Tuttle and Halley, with tails
- Six spacecraft: Voyager 1 and 2, Pioneer 10 and 11, New Horizons and the James Webb Space Telescope

**Deep sky**

- 727 nebulae, star clusters and galaxies, each drawn as pixel art
- Every Messier object and every Caldwell object
- Dark nebulae: the Coalsack, the Pipe and the Great Rift
- Faint from the ground and brighter from high ground, like the stars

**The spyglass**

- Scroll to zoom from 10× to 80×
- Click anything for a card: what it is, its constellation, how bright it is and how far away
- A copper scope with date, latitude and zoom readouts, or the vanilla view
- Lock on to an object and the view follows it as the sky turns
- Hold to look, or click once to keep the spyglass up
- A soft chime when you pick a named star

**Facts and stories**

- Thousands of facts, myths and stories written for the mod
- A different fact about each object every night
- Facts worked out for any star you click: how hot and bright it is next to the Sun, how long its light has been traveling, how the Sun would look from there
- A full story for almost 400 objects

**The Star Atlas**

- Press **J** to open it. Seven tabs: Tonight, Constellations, Stars, Solar system, Deep sky, the Observer's Log and Achievements
- A map of tonight's sky and a list of what is worth looking for
- A page for everything you find, with its picture, the night you found it and how long it is up tonight
- **Find in sky** puts a marker on your screen that leads you to an object
- Achievements for the rarer sights, hidden until you earn them

**Shaders and looks**

- A tuned look for vanilla and one for Complementary Reimagined and Unbound, picked automatically
- A neutral look for other shader packs
- Brightness sliders for the stars, the Milky Way and the deep-sky pictures
- A page of shader tips in the settings

**Settings and commands**

- A settings screen with five tabs and a search box, with a switch or slider for almost every feature
- `/nightsky` commands for the date, the latitude, the length of the year and finding objects

**Under the hood**

- Client-side only. Nothing to install on a server
- No new blocks or items. It uses the vanilla spyglass
- Adds about 0.1–0.2 ms per frame at night and nothing by day

## Requirements

- Minecraft Java Edition **26.3**
- [Fabric Loader](https://fabricmc.net/) 0.20.1 or newer
- [Fabric API](https://modrinth.com/mod/fabric-api)
- Optional, for the settings screen: [Mod Menu](https://modrinth.com/mod/modmenu) and [YACL](https://modrinth.com/mod/yacl)

The mod is **client-side only**. Nothing is installed on the server, and it adds no blocks or items. It is built to work when you join any server, vanilla ones included.

## Shader support

Real Night Sky does more than run next to shaders. It has a **sky look** for each setup: a profile with its own brightness numbers, tuned so the sky looks right there.

![The same sky with no shader pack, with Complementary Reimagined and with Complementary Unbound](docs/images/shader-looks.jpg)

*The same place and the same moment in all three setups.*

| Your setup | Sky look | What it does |
|---|---|---|
| No shader pack | **Vanilla** | Vanilla's night sky is pure black and nothing softens the stars. So this look turns the stars down a little, turns the Milky Way and the nebulae up, and adds its own fade toward the horizon. |
| Iris + Complementary Reimagined | **Complementary** | The look the mod was designed under. |
| Iris + Complementary Unbound | **Complementary** | The same look. Unbound's night sky is brighter, so the Milky Way stands out a little less. |
| Any other shader pack | **Other shaders** | A neutral look. No other pack has been tested yet. |

The **Sky look** setting is on **Auto** by default: the mod sees which shader pack is running and picks the look for it. You can also pick a look by hand, and fine-tune any look with the brightness sliders.

One tip for Complementary: turn off the pack's own stars (Shader Pack Settings › Atmosphere › Night Star Amount › Off). Otherwise its random stars sit on top of the real ones. The settings screen has a **Shader tips** tab with this and a few more.

## Settings

Almost everything in the mod can be switched off or adjusted, so you can make it your own night sky. With Mod Menu and YACL installed you get a settings screen with five tabs and a search box.

![The settings screen](docs/images/settings.png)

- **Sky:** the sky look. Switches for the planets, the Milky Way, the nebulae and galaxies, asteroids, comets and spacecraft. Brightness sliders for the stars, the Milky Way and the deep-sky pictures. Constellations as lines, pixel art, both or off; one at a time or all at once; shown while you hold a spyglass, while zoomed, or always. The mountaintop bonus and the way stars come out at dusk.
- **Spyglass:** the maximum zoom (40×, 60× or 80×), scroll to zoom, click once or hold to look through, the copper scope and its readouts (or the vanilla view), the size of stars and planets, faint stars, moons, a planet's path, following an object at high zoom, and the chime volume.
- **Atlas:** the Star Atlas itself, its hint, achievement pop-ups, reading every entry before you find it, and a reset.
- **Calendar:** your latitude, whether travel changes the sky, how many blocks it is from pole to pole (10,000 by default), how long a year of sky takes (96 Minecraft days by default; 365 is real-time pace), and the starting date.
- **Shader tips:** short guides to the shader pack and video settings that change how the night looks.

## Commands

All commands are client-side.

| Command | What it does |
|---|---|
| `/nightsky` | Shows the sky's current date, time and latitude |
| `/nightsky date 2027-01-19` | Makes tonight that real date (year-month-day) |
| `/nightsky date +48` | Jumps the calendar ahead by that many Minecraft days |
| `/nightsky latitude 40` | Sets the latitude where you stand, from -90 (south pole) to 90 (north pole) |
| `/nightsky year 96` | Sets how many Minecraft days a year of sky takes (default 96) |
| `/nightsky find jupiter` | Tells you where something is and puts a marker above the hotbar. Press Tab for a list of names |
| `/nightsky find` | Clears the marker |
| `/nightsky journal` | Opens the Star Atlas (same as pressing J) |

## Performance

- Adds about 0.1–0.2 ms per frame at night and nothing by day (measured on an RTX 5070 at 1080p, with and without Complementary Reimagined).
- Over 585,000 real stars, loaded in the background in a fraction of a second.
- Client-side only. Tested with Sodium, Iris, Complementary Reimagined and Complementary Unbound.

The timings were measured with no shader pack and with Complementary Reimagined. Complementary Unbound, slower graphics cards, laptops and higher resolutions have not been measured yet. The method and the numbers are in [docs/performance-report.md](docs/performance-report.md).

## Building from source

You need a Java 25 JDK.

```
git clone https://github.com/elixf7/real-night-sky.git
cd real-night-sky
./gradlew build
```

On Windows use `.\gradlew build`. The mod's jar appears in `build/libs/`.

The scripts in `tools/` rebuild the bundled star, constellation and deep-sky data from the original catalogues. You only need them if you want to change that data.

## Bugs and ideas

Found a bug, or want something added? Open an issue on this repository. It helps to say which Minecraft version, shader pack and other mods you use.

## Credits and data sources

The sky is built from real, open data. Thank you to the people who made it:

- **Stars:** the [HYG Database](https://www.astronexus.com/hyg) v4.1 and [AT-HYG](https://codeberg.org/astronexus/athyg) v4.0 by David Nash (CC BY-SA 4.0). They build on the Tycho-2 Catalogue and ESA's Hipparcos and Gaia missions.
- **Constellation lines, names and figures:** [Stellarium](https://github.com/Stellarium/stellarium)'s "modern" sky culture (data CC BY-SA 4.0, illustrations under the Free Art License). The pixel-art figures are shrunk from Stellarium's illustrations.
- **Nebulae, clusters and galaxies:** [OpenNGC](https://github.com/mattiaverga/OpenNGC) by Mattia Verga (CC BY-SA 4.0), and William E. Harris's catalog of Milky Way globular clusters.
- **Planet and moon positions:** [Astronomy Engine](https://github.com/cosinekitty/astronomy) by Don Cross (MIT), and orbital elements from NASA's JPL.
- **The Milky Way:** NASA/Goddard Space Flight Center Scientific Visualization Studio, [Deep Star Maps 2020](https://svs.gsfc.nasa.gov/4851/) (public domain). Gaia DR2: ESA/Gaia/DPAC.

The full list, with licenses and what was changed, is in [NOTICE](NOTICE).

## License

The code is under the [MIT License](LICENSE). The bundled star, constellation and deep-sky data keep their own licenses, listed in [NOTICE](NOTICE).

## Made with AI assistance

The code, pixel art scripts, and most in-game facts were written with Claude. The star, constellation and deep-sky data come from real catalogues, credited in the code repo. Due to the number of objects facts are largely AI gathered, but I tried to pull them directly from reputable sources and manually checked the quality for many. Please report any issues if you find them.
