package io.github.elixf7.realnightsky.render;

import java.util.Arrays;
import java.util.Locale;

/**
 * Development aid only (Phase 11 performance pass): with {@code SKYWATCH_DEV_PERF=1}, times Real Night Sky's share of each
 * frame. Plain idea: a stopwatch around the two sky hooks (prepare and draw), a count of the memory they allocate
 * and the draw calls they issue, and a timestamp per frame so the frame rate with and without Real Night Sky's sky can be
 * compared. The driver is {@code DevPerf}. Every call is behind {@link #ENABLED}, a constant, so normal play pays nothing.
 */
public final class SkyPerf {
	public static final boolean ENABLED = "1".equals(System.getenv("SKYWATCH_DEV_PERF"));
	private static final int MAX_FRAMES = 1 << 17;
	private static final long[] FRAME_AT = new long[ENABLED ? MAX_FRAMES : 0];
	private static final long[] PREPARE_NANOS = new long[ENABLED ? MAX_FRAMES : 0];
	private static final long[] DRAW_NANOS = new long[ENABLED ? MAX_FRAMES : 0];
	private static final long[] HUD_NANOS = new long[ENABLED ? MAX_FRAMES : 0];
	private static int frames;
	private static long prepareBytes;
	private static long drawBytes;
	private static long hudBytes;
	private static long draws;
	private static long tickNanos;
	private static long tickMaxNanos;
	private static long tickBytes;
	private static int ticks;
	private static long startNanos;
	private static long startBytes;

	/** Parts of the sky a measuring run can leave out of the draw, to see what each one costs. */
	public static final int GLOW = 1, DUST = 2, DEEP_SKY = 4, CONSTELLATIONS = 8, FAINT_STARS = 16, BRIGHT_STARS = 32, PLANETS = 64,
		SCOPE_STARS = 128;
	public static final String[] PART_NAMES = {"glow", "dust", "deep-sky", "constellations", "faint-stars", "bright-stars", "planets", "scope-stars"};
	public static int skip;
	/** Hold every animation clock at zero (twinkle, glints), so screenshots from two runs can be compared. */
	public static boolean still;
	/** The slowest prepare since launch (first-time texture loads and builds land here), in nanoseconds, and its frame. */
	private static long worstPrepareNanos;
	private static long prepareCalls;
	private static long worstPrepareCall;

	public static String worstPrepare() {
		return String.format(Locale.ROOT, "%.1f ms (sky frame %d of %d)", worstPrepareNanos / 1.0e6, worstPrepareCall, prepareCalls);
	}

	/** The steps of the renderer's prepare, timed one by one. */
	private static final String[] SECTIONS = {"clock+planet-positions", "visibility+constellation-pick", "static-stars", "scope-stars",
		"bright-stars", "constellation-lines", "planets", "milky-way", "deep-sky", "rest"};
	private static final long[] SECTION_NANOS = new long[SECTIONS.length];
	private static final long[] SECTION_MAX = new long[SECTIONS.length];
	/** Frames in which the step took over a tenth of a millisecond. */
	private static final int[] SECTION_SLOW = new int[SECTIONS.length];
	private static long sectionStart;

	private SkyPerf() {}

	/** End of prepare step {@code index}: the time since the last mark is that step's. */
	static void section(int index) {
		long now = System.nanoTime();
		long nanos = now - sectionStart;
		sectionStart = now;
		SECTION_NANOS[index] += nanos;
		SECTION_MAX[index] = Math.max(SECTION_MAX[index], nanos);
		if (nanos > 100_000L) {
			SECTION_SLOW[index]++;
		}
	}

	/** The prepare steps since the last {@link #reset}: average per frame, worst, and the share of frames over 0.1 ms. */
	public static String sections() {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < SECTIONS.length; i++) {
			text.append(String.format(Locale.ROOT, "%s avg %.1f max %.1f slow %.1f%%; ", SECTIONS[i], SECTION_NANOS[i] / 1000.0 / Math.max(1, frames),
				SECTION_MAX[i] / 1000.0, 100.0 * SECTION_SLOW[i] / Math.max(1, frames)));
		}
		return text.toString();
	}

	/** Whether this run is leaving {@code part} out. Always false in normal play. */
	static boolean skips(int part) {
		return ENABLED && (skip & part) != 0;
	}

	/** Loaded only when measuring, so a JVM without this management bean never notices. */
	private static final class Alloc {
		private static final com.sun.management.ThreadMXBean THREADS =
			(com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();

		static long bytes() {
			return THREADS.getCurrentThreadAllocatedBytes();
		}
	}

	/** Start of a frame's sky rendering (called whichever sky is drawn). */
	public static void frame() {
		if (frames < MAX_FRAMES) {
			FRAME_AT[frames++] = System.nanoTime();
		}
	}

	public static void begin() {
		startBytes = Alloc.bytes();
		startNanos = System.nanoTime();
		sectionStart = startNanos;
	}

	public static void endPrepare() {
		long nanos = System.nanoTime() - startNanos;
		prepareCalls++;
		if (nanos > worstPrepareNanos) {
			worstPrepareNanos = nanos;
			worstPrepareCall = prepareCalls;
		}
		prepareBytes += Alloc.bytes() - startBytes;
		if (frames > 0) {
			PREPARE_NANOS[frames - 1] += nanos;
		}
	}

	public static void endDraw() {
		long nanos = System.nanoTime() - startNanos;
		drawBytes += Alloc.bytes() - startBytes;
		if (frames > 0) {
			DRAW_NANOS[frames - 1] += nanos;
		}
	}

	public static void endHud() {
		long nanos = System.nanoTime() - startNanos;
		hudBytes += Alloc.bytes() - startBytes;
		if (frames > 0) {
			HUD_NANOS[frames - 1] += nanos;
		}
	}

	public static void endTick() {
		long nanos = System.nanoTime() - startNanos;
		tickBytes += Alloc.bytes() - startBytes;
		tickNanos += nanos;
		tickMaxNanos = Math.max(tickMaxNanos, nanos);
		ticks++;
	}

	public static void drawCall() {
		draws++;
	}

	public static void reset() {
		Arrays.fill(PREPARE_NANOS, 0, frames, 0L);
		Arrays.fill(DRAW_NANOS, 0, frames, 0L);
		Arrays.fill(HUD_NANOS, 0, frames, 0L);
		frames = 0;
		Arrays.fill(SECTION_NANOS, 0L);
		Arrays.fill(SECTION_MAX, 0L);
		Arrays.fill(SECTION_SLOW, 0);
		prepareBytes = 0;
		drawBytes = 0;
		hudBytes = 0;
		draws = 0;
		tickNanos = 0;
		tickMaxNanos = 0;
		tickBytes = 0;
		ticks = 0;
	}

	/** One line of numbers for the frames since the last {@link #reset}. Times in microseconds unless marked. */
	public static String report() {
		int n = frames;
		if (n < 3) {
			return "no frames";
		}
		long[] gaps = new long[n - 1];
		for (int i = 1; i < n; i++) {
			gaps[i - 1] = FRAME_AT[i] - FRAME_AT[i - 1];
		}
		double seconds = (FRAME_AT[n - 1] - FRAME_AT[0]) / 1.0e9;
		Arrays.sort(gaps);
		return String.format(Locale.ROOT,
			"frames %d fps %.1f frame_ms avg %.3f p50 %.3f p99 %.3f max %.3f | prepare %s | draw %s | hud %s"
				+ " | alloc_bytes/frame prepare %d draw %d hud %d | draws/frame %.1f | tick avg %.1f max %.1f alloc_bytes/tick %d",
			n, (n - 1) / seconds, seconds * 1000.0 / (n - 1), gaps[gaps.length / 2] / 1.0e6, gaps[(int) (gaps.length * 0.99)] / 1.0e6,
			gaps[gaps.length - 1] / 1.0e6, stats(PREPARE_NANOS, n), stats(DRAW_NANOS, n), stats(HUD_NANOS, n),
			prepareBytes / n, drawBytes / n, hudBytes / n, draws / (double) n,
			ticks == 0 ? 0.0 : tickNanos / 1000.0 / ticks, tickMaxNanos / 1000.0, ticks == 0 ? 0 : tickBytes / ticks);
	}

	private static String stats(long[] nanos, int n) {
		long[] sorted = Arrays.copyOf(nanos, n);
		Arrays.sort(sorted);
		long sum = 0;
		for (long v : sorted) {
			sum += v;
		}
		return String.format(Locale.ROOT, "avg %.1f p99 %.1f max %.1f", sum / 1000.0 / n, sorted[(int) (n * 0.99)] / 1000.0, sorted[n - 1] / 1000.0);
	}
}
