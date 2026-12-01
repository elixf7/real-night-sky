package io.github.elixf7.realnightsky.astro;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The Phase 15 moons against JPL Horizons on dates not used for fitting (moon relative to planet, ICRF, km, TDB). */
class MoonOrbitsTest {
	/** Fetched 2026-11-26 from the Horizons API ({moon}_check.txt in third_party_downloads/horizons). */
	private static final double[][] ENCELADUS = {{2461395.5, 1.606674295570288E+05, -1.753123923023695E+05, -9.003150785787763E+02},
		{2462855.5, -1.855349329009274E+05, 1.473425789654853E+05, 5.138599788506745E+03},
		{2464315.5, 2.067499059049510E+05, -1.156669627932175E+05, -9.264959648388398E+03}};
	private static final double[][] TETHYS = {{2461395.5, 1.930193979155101E+05, -2.225914836600741E+05, 5.073385206565285E+03},
		{2462855.5, 1.718834059539889E+03, 2.940849940274126E+05, -1.795148424322398E+04},
		{2464315.5, -1.957369907942831E+05, -2.181811779877001E+05, 3.060094424756429E+04}};
	private static final double[][] DIONE = {{2461395.5, 3.727865335932578E+05, -5.280722626043761E+04, -2.808642071183572E+04},
		{2462855.5, -3.356400508110406E+05, 1.711257651821070E+05, 1.619204328853607E+04},
		{2464315.5, 2.625083749903979E+05, -2.700825077748479E+05, -2.883989748170239E+03}};
	private static final double[][] RHEA = {{2461395.5, 5.171382655319856E+05, 8.617717902329561E+04, -4.977856400306129E+04},
		{2462855.5, 1.148315756560083E+05, 5.118697067673482E+05, -5.039280768153232E+04},
		{2464315.5, -4.291550314309662E+05, 3.064909704461845E+05, 1.541050399296112E+04}};
	private static final double[][] IAPETUS = {{2461395.5, 3.922380149741746E+05, -3.473043066785993E+06, -7.215953168147622E+05},
		{2462855.5, 1.303200288702511E+06, 3.229189497415971E+06, 3.452205889091630E+05},
		{2464315.5, -3.122408467412497E+06, -1.883251474869558E+06, 2.735049690298013E+05}};
	private static final double[][] TITANIA = {{2461395.5, 1.309014572349327E+03, -1.169512910045386E+05, 4.207719325412964E+05},
		{2462855.5, -4.090567843446914E+05, 1.185355567355935E+05, -9.555046026628271E+04},
		{2464315.5, 2.363028541304203E+05, 4.766699396175172E+04, -3.633975033019141E+05}};
	private static final double[][] OBERON = {{2461395.5, 3.922180041720274E+05, 3.029371928450629E+04, -4.299736444850424E+05},
		{2462855.5, -5.125713142418343E+05, 3.844606392592839E+04, 2.779694829178193E+05},
		{2464315.5, 5.663303581017375E+05, -1.026935529103243E+05, -8.807885067650193E+04}};
	private static final double[][] TRITON = {{2461395.5, 7.553671276174155E+04, 1.854685171099647E+05, 2.927810198731967E+05},
		{2462855.5, 5.148326066520952E+04, -1.175511607770823E+05, -3.307822887792336E+05},
		{2464315.5, -1.673239877971704E+05, 2.587346946427022E+04, 3.117029321320867E+05}};

	@Test
	void moonsAreCloseToHorizons() {
		check("Enceladus", MoonOrbits.ENCELADUS, ENCELADUS, 0.03);
		check("Tethys", MoonOrbits.TETHYS, TETHYS, 0.04);
		check("Dione", MoonOrbits.DIONE, DIONE, 0.03);
		check("Rhea", MoonOrbits.RHEA, RHEA, 0.03);
		check("Iapetus", MoonOrbits.IAPETUS, IAPETUS, 0.04);
		check("Titania", MoonOrbits.TITANIA, TITANIA, 0.03);
		check("Oberon", MoonOrbits.OBERON, OBERON, 0.03);
		check("Triton", MoonOrbits.TRITON, TRITON, 0.03);
	}

	private static void check(String name, MoonOrbits.Orbit orbit, double[][] rows, double tolerance) {
		for (double[] row : rows) {
			double[] ours = MoonOrbits.position(orbit, row[0] - 2451545.0);
			double dx = ours[0] * Planets.KM_PER_AU - row[1], dy = ours[1] * Planets.KM_PER_AU - row[2], dz = ours[2] * Planets.KM_PER_AU - row[3];
			double off = Math.sqrt(dx * dx + dy * dy + dz * dz);
			System.out.printf("%s at JD %.1f: %.1f%% of its orbit%n", name, row[0], 100 * off / orbit.aKm());
			assertTrue(off < tolerance * orbit.aKm(), name + " " + off + " km off at JD " + row[0]);
		}
	}
}
