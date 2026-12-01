package io.github.elixf7.realnightsky.astro;

/**
 * Lock-on tracking, like a telescope's motor drive.
 *
 * Plain idea: while you're locked onto something, the view turns along with the sky, so whatever you're looking at
 * stays put on screen even though the sky keeps turning. You can still look around with the mouse; the tracking just
 * cancels the sky's motion. Two parts each frame: turn the view with the sky (exact for stars), then nudge it by the
 * locked object's own small drift against the stars (planets and moons wander a little).
 */
public final class SkyTracking {
	private SkyTracking() {}

	/**
	 * Where the view should point this frame.
	 *
	 * @param view      the view direction now (world axes, unit), after this frame's mouse movement
	 * @param prevSky   equatorial → world matrix last frame
	 * @param sky       equatorial → world matrix this frame
	 * @param prevTarget the locked object's world direction last frame (unit)
	 * @param target    the locked object's world direction this frame (unit)
	 * @return the new view direction (unit)
	 */
	public static double[] track(double[] view, Mat3 prevSky, Mat3 sky, double[] prevTarget, double[] target) {
		Mat3 skyTurn = sky.times(prevSky.transpose());
		double[] turned = skyTurn.apply(view[0], view[1], view[2]);
		double[] targetTurned = skyTurn.apply(prevTarget[0], prevTarget[1], prevTarget[2]);
		return unit(rotateOnto(unit(targetTurned), unit(target), turned));
	}

	/** Rotates {@code v} by the smallest rotation that takes unit {@code a} onto unit {@code b}. */
	static double[] rotateOnto(double[] a, double[] b, double[] v) {
		double kx = a[1] * b[2] - a[2] * b[1];
		double ky = a[2] * b[0] - a[0] * b[2];
		double kz = a[0] * b[1] - a[1] * b[0];
		double s = Math.sqrt(kx * kx + ky * ky + kz * kz);
		double c = a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
		if (s < 1e-12) {
			return v.clone();
		}
		kx /= s;
		ky /= s;
		kz /= s;
		double dot = kx * v[0] + ky * v[1] + kz * v[2];
		double cx = ky * v[2] - kz * v[1];
		double cy = kz * v[0] - kx * v[2];
		double cz = kx * v[1] - ky * v[0];
		return new double[] {
			v[0] * c + cx * s + kx * dot * (1.0 - c),
			v[1] * c + cy * s + ky * dot * (1.0 - c),
			v[2] * c + cz * s + kz * dot * (1.0 - c),
		};
	}

	static double[] unit(double[] v) {
		double length = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
		return new double[] {v[0] / length, v[1] / length, v[2] / length};
	}
}
