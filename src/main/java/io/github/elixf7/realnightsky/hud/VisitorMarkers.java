package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.SkyFinder;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.Spyglass;
import io.github.elixf7.realnightsky.astro.SmallBodies;
import io.github.elixf7.realnightsky.astro.SmallBody;
import io.github.elixf7.realnightsky.astro.StarPicker;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.render.PlanetRenderer;
import io.github.elixf7.realnightsky.render.SkySpriteRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/** Spacecraft icons in the spyglass lens, and markers for asteroids or comets too faint to draw. */
public final class VisitorMarkers {
	private static final int FAINT_COLOR = 0xB0C8D2E6;
	private static final int ICON_HALF = 8;
	private static final float MIN_NIGHT = 0.2F;

	record Marker(SmallBody body, double[] worldDir, float x, float y) {}

	private VisitorMarkers() {}

	static boolean isCraft(@Nullable Object body) {
		return body instanceof SmallBody visitor && visitor.kind == SmallBody.Kind.CRAFT;
	}

	static List<Marker> showing(Minecraft minecraft) {
		List<Marker> out = new ArrayList<>();
		SmallBodies.Snapshot visitors = Planetarium.visitors();
		SkyModel.Sky sky = SkyModel.last();
		if (minecraft.player == null || !minecraft.player.isScoping() || !minecraft.options.getCameraType().isFirstPerson()
			|| visitors == null || sky == null) {
			return out;
		}
		var camera = minecraft.gameRenderer.mainCamera();
		Matrix4f projection = camera.getViewRotationProjectionMatrix(new Matrix4f());
		Vector3fc look = camera.forwardVector();
		double near = Math.toRadians(camera.getFov()) * StarPicker.RADIUS_OF_VIEW;
		int width = minecraft.getWindow().getGuiScaledWidth();
		int height = minecraft.getWindow().getGuiScaledHeight();
		boolean faint = RealNightSkyConfig.get().faintVisitorMarkers && SkySpriteRenderer.nightLevel() >= MIN_NIGHT;
		for (SmallBodies.View view : visitors.views().values()) {
			SmallBody body = view.body();
			boolean craft = isCraft(body);
			if (!Planetarium.shows(body) || (!craft && (!faint || body == Spyglass.selectedVisitor()
				|| body == SkyFinder.target() || PlanetRenderer.shown(body) != null))) {
				continue;
			}
			double[] d = view.direction();
			double[] world = sky.equatorialToWorld().apply(d[0], d[1], d[2]);
			double[] now = SkyModel.toThisFrame(minecraft, world);
			if (now[1] < (craft ? 0 : -0.035)) {
				continue;
			}
			Vector4f clip = projection.transform(new Vector4f((float) now[0], (float) now[1], (float) now[2], 1));
			if (clip.w <= 0) {
				continue;
			}
			float x = (clip.x / clip.w + 1) * .5F * width;
			float y = (1 - clip.y / clip.w) * .5F * height;
			double angle = angle(look, now);
			// Keep full icons inside the lens, including at ultrawide aspect ratios.
			if (craft ? ScopeOverlay.contains(width, height, x, y, ICON_HALF) : angle <= near) {
				out.add(new Marker(body, world, x, y));
			}
		}
		return out;
	}

	public static @Nullable SmallBody pickCraft(Minecraft minecraft, Vector3fc look, PlanetRenderer.@Nullable Shown other) {
		double halfFov = Math.toRadians(minecraft.gameRenderer.mainCamera().getFov()) / 2;
		double reach = Math.atan(Math.tan(halfFov) * 2 * (ICON_HALF + 2) / minecraft.getWindow().getGuiScaledHeight());
		if (other != null) {
			double[] otherDirection = SkyModel.toThisFrame(minecraft, other.worldDir());
			reach = Math.min(reach, angle(look, otherDirection));
		}
		return pick(minecraft, look, true, reach);
	}

	public static @Nullable SmallBody pickFaint(Minecraft minecraft, Vector3fc look) {
		double reach = Math.toRadians(minecraft.gameRenderer.mainCamera().getFov()) * StarPicker.RADIUS_OF_VIEW;
		return pick(minecraft, look, false, reach);
	}

	private static @Nullable SmallBody pick(Minecraft minecraft, Vector3fc look, boolean craft, double reach) {
		SmallBody best = null;
		for (Marker marker : showing(minecraft)) {
			if (isCraft(marker.body()) != craft) {
				continue;
			}
			double separation = angle(look, SkyModel.toThisFrame(minecraft, marker.worldDir()));
			if (separation <= reach) {
				reach = separation;
				best = marker.body();
			}
		}
		return best;
	}

	private static double angle(Vector3fc look, double[] w) {
		return Math.acos(Math.max(-1.0, Math.min(1.0, look.x() * w[0] + look.y() * w[1] + look.z() * w[2])));
	}

	static void extract(GuiGraphicsExtractor graphics, Minecraft minecraft) {
		for (Marker marker : showing(minecraft)) {
			SmallBody body = marker.body();
			if (isCraft(body)) {
				int x = (int) Math.floor(marker.x());
				int y = (int) Math.floor(marker.y());
				graphics.pose().pushMatrix();
				graphics.pose().translate(marker.x() - x, marker.y() - y);
				CardDrawing.icon(graphics, body.icon, x - ICON_HALF, y - ICON_HALF);
				graphics.pose().popMatrix();
			} else {
				StarCard.brackets(graphics, minecraft, marker.worldDir(), 0.0,
					Component.translatable("realnightsky.body." + body.id), FAINT_COLOR);
			}
		}
	}
}
