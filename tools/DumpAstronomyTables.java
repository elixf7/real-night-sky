import io.github.cosinekitty.astronomy.Astronomy;
import io.github.cosinekitty.astronomy.JupiterMoon;
import io.github.cosinekitty.astronomy.VsopFormula;
import io.github.cosinekitty.astronomy.VsopModel;
import io.github.cosinekitty.astronomy.VsopSeries;
import io.github.cosinekitty.astronomy.VsopTerm;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Copies Astronomy Engine's planet tables (truncated VSOP87) and Jupiter-moon series (L1.2) into
 * src/main/resources/assets/realnightsky/data/astronomy_tables.tsv, so Real Night Sky can compute planet positions in plain
 * Java at runtime without the Kotlin library (Phase 8, research §1). Astronomy Engine is MIT (Don Cross); see NOTICE.
 *
 * Run from the repo root (Astronomy Engine 2.1.19 and kotlin-stdlib 1.6.10 from the Gradle cache, Windows ';'):
 *   java -cp "astronomy-2.1.19.jar;kotlin-stdlib-1.6.10.jar" tools/DumpAstronomyTables.java
 *
 * Output rows (tab-separated; numbers in full double precision):
 *   vsop  body  coordinate(0 lon, 1 lat, 2 rad)  power  amplitude  phase  frequency
 *   jmoon index mu  al0  al1
 *   jterm index series(a, l, z, zeta)  amplitude  phase  frequency
 */
public class DumpAstronomyTables {
	private static final String[] BODIES = {"Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune"};
	private static final String OUT = "src/main/resources/assets/realnightsky/data/astronomy_tables.tsv";

	public static void main(String[] args) throws Exception {
		int vsopTerms = 0;
		int moonTerms = 0;
		try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of(OUT), StandardCharsets.UTF_8))) {
			out.print("# Derived from Astronomy Engine 2.1.19 (MIT License, Copyright (c) 2019-2025 Don Cross): truncated VSOP87\n");
			out.print("# planet series and the L1.2 Galilean moon series, copied by tools/DumpAstronomyTables.java. See NOTICE.\n");
			for (int b = 0; b < BODIES.length; b++) {
				VsopModel model = (VsopModel) Astronomy.class.getMethod("getVsopModel" + BODIES[b]).invoke(null);
				VsopFormula[] formulas = {model.getLon(), model.getLat(), model.getRad()};
				for (int c = 0; c < 3; c++) {
					VsopSeries[] series = formulas[c].getSeries();
					for (int p = 0; p < series.length; p++) {
						for (VsopTerm t : series[p].getTerm()) {
							out.print("vsop\t" + b + "\t" + c + "\t" + p + "\t" + t.getAmplitude() + "\t" + t.getPhase() + "\t" + t.getFrequency() + "\n");
							vsopTerms++;
						}
					}
				}
			}
			JupiterMoon[] moons = jupiterMoonModel();
			for (int m = 0; m < moons.length; m++) {
				JupiterMoon moon = moons[m];
				out.print("jmoon\t" + m + "\t" + moon.getMu() + "\t" + moon.getAl0() + "\t" + moon.getAl1() + "\n");
				String[] names = {"a", "l", "z", "zeta"};
				VsopTerm[][] lists = {moon.getA(), moon.getL(), moon.getZ(), moon.getZeta()};
				for (int s = 0; s < 4; s++) {
					for (VsopTerm t : lists[s]) {
						out.print("jterm\t" + m + "\t" + names[s] + "\t" + t.getAmplitude() + "\t" + t.getPhase() + "\t" + t.getFrequency() + "\n");
						moonTerms++;
					}
				}
			}
		}
		System.out.println("wrote " + OUT + ": " + vsopTerms + " planet terms, " + moonTerms + " Jupiter-moon terms");
	}

	/** The library keeps the moon series in a private top-level value; find it wherever Kotlin put it. */
	private static JupiterMoon[] jupiterMoonModel() throws Exception {
		for (String owner : new String[] {"io.github.cosinekitty.astronomy.Astronomy", "io.github.cosinekitty.astronomy.AstronomyKt"}) {
			try {
				Class<?> c = Class.forName(owner);
				for (Field f : c.getDeclaredFields()) {
					if (f.getType() == JupiterMoon[].class) {
						f.setAccessible(true);
						return (JupiterMoon[]) f.get(null);
					}
				}
			} catch (ClassNotFoundException ignored) {
				// try the next place
			}
		}
		throw new IllegalStateException("Jupiter moon model not found");
	}
}
