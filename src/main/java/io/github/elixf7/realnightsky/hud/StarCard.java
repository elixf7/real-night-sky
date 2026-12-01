package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.Planetarium;
import io.github.elixf7.realnightsky.SkyFinder;
import io.github.elixf7.realnightsky.Spyglass;
import io.github.elixf7.realnightsky.astro.SolarSystem;
import io.github.elixf7.realnightsky.astro.StarDescriber;
import io.github.elixf7.realnightsky.astro.StarDescriber.Text;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.render.PlanetRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.locale.Language;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/**
 * The selection's marker on the sky and its info card: stars (Phase 7), planets and moons (Phase 8).
 *
 * Plain idea: four small corner brackets sit around the selected object (and its name beside it), recomputed every
 * frame from where it is on screen, so they follow it as the sky turns. The card is vanilla's tooltip box against the
 * right edge of the screen. Stars and moons show only through the spyglass; a planet's card shows while you hold the
 * spyglass too, with its holding facts, and switches to its zoomed facts when you look through it.
 */
public final class StarCard {
	/** Text width inside the card (GUI pixels): about 18 characters, so it fits beside the scope at 16:9. */
	private static final int WIDTH = 104;
	private static final int EDGE = 8;
	private static final int MARKER = 0xFFFFE79A;
	private static final int BRACKET_GAP = 6;
	private static final int BRACKET_ARM = 3;

	/** What a card shows. */
	record Content(String icon, Component name, int nameColor, @Nullable Component subtitle, List<Component> rows, Component fact) {}

	private StarCard() {}

	public static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null) {
			return;
		}
		boolean scoping = player.isScoping();
		graphics.nextStratum();
		VisitorMarkers.extract(graphics, minecraft);
		finder(graphics, minecraft);
		Content content = content(scoping);
		if (content == null) {
			return;
		}
		if (Spyglass.planetMode()) {
			planetMarkers(graphics, minecraft);
		} else {
			marker(graphics, minecraft, content.name());
		}
		card(graphics, minecraft.font, content);
	}

	/** The card for the current selection, or null if nothing should show now. */
	private static @Nullable Content content(boolean scoping) {
		SolarSystem.Snapshot snapshot = Planetarium.snapshot();
		SolarSystem.Planet planet = Spyglass.selectedPlanet();
		if (planet != null && snapshot != null) {
			SolarSystem.Planet partner = scoping ? null : Spyglass.conjunctionPartner();
			if (partner != null) {
				return PlanetCards.conjunction(snapshot, planet, partner);
			}
			SolarSystem.PlanetView view = PlanetCards.view(snapshot, planet);
			return view == null ? null : PlanetCards.planet(view, snapshot, scoping);
		}
		io.github.elixf7.realnightsky.data.DeepSkyCatalog.Entry deepSky = Spyglass.selectedDeepSky();
		if (deepSky != null && (scoping || deepSky.nakedEye())) {
			return DeepSkyCards.card(deepSky, scoping);
		}
		io.github.elixf7.realnightsky.astro.SmallBody visitor = Spyglass.selectedVisitor();
		if (visitor != null && scoping) {
			io.github.elixf7.realnightsky.astro.SmallBodies.View view = Planetarium.visitor(visitor);
			return view == null ? null : VisitorCards.card(view);
		}
		SolarSystem.Moon moon = Spyglass.selectedMoon();
		if (moon != null && snapshot != null && scoping) {
			SolarSystem.MoonView view = PlanetCards.view(snapshot, moon);
			return view == null ? null : PlanetCards.moon(view, snapshot);
		}
		StarDescriber.Card card = Spyglass.card();
		return card == null || !scoping ? null : star(card);
	}

	private static Content star(StarDescriber.Card card) {
		List<Component> rows = new ArrayList<>();
		if (card.constellation() != null) {
			Component constellation = Component.translatable("realnightsky.constellation." + card.constellation()).withColor(CardDrawing.AQUA);
			rows.add(Component.translatable("realnightsky.card.in", constellation).withColor(CardDrawing.GRAY));
		}
		rows.add(CardDrawing.component(card.type()).withColor(CardDrawing.PLAIN));
		MutableComponent magnitude = CardDrawing.component(card.magnitude()).withColor(CardDrawing.PLAIN);
		if (card.magnitudeHint() != null) {
			magnitude = magnitude.append(CardDrawing.component(card.magnitudeHint()).withColor(CardDrawing.GRAY));
		}
		rows.add(magnitude);
		if (card.distance() != null) {
			rows.add(CardDrawing.component(card.distance()).withColor(CardDrawing.PLAIN));
		}
		int nameColor = card.fame() == StarDescriber.Fame.NAMED ? CardDrawing.NAMED : CardDrawing.PLAIN;
		Component subtitle = card.subtitle() == null ? null : CardDrawing.component(card.subtitle());
		return new Content(card.icon(), CardDrawing.component(card.name()), nameColor, subtitle, rows, starFact(card));
	}

	/** The hand-written fact if this star has one, else the computed sentences. */
	private static Component starFact(StarDescriber.Card card) {
		String hand = card.handFactKey() == null ? null : Nightly.pick(card.handFactKey(), card.handFactKey().hashCode());
		if (hand != null) {
			return Component.translatable(hand); // a different hand-written fact each night when there are several
		}
		MutableComponent text = Component.empty();
		boolean first = true;
		for (Text sentence : card.computedFact()) {
			if (!first) {
				text.append(" ");
			}
			text.append(CardDrawing.component(sentence));
			first = false;
		}
		return text;
	}

	/** Minecraft's own locator-bar sprites (the bar that shows other players' directions). */
	private static final Identifier LOCATOR_BAR = Identifier.withDefaultNamespace("hud/locator_bar_background");
	private static final Identifier LOCATOR_UP = Identifier.withDefaultNamespace("hud/locator_bar_arrow_up");
	private static final Identifier LOCATOR_DOWN = Identifier.withDefaultNamespace("hud/locator_bar_arrow_down");
	private static final Identifier LOCATOR_DOT = Identifier.withDefaultNamespace("hud/locator_bar_dot/default_0");
	/** The Find marker's amethyst (the mod's "selected" color, like the chime). */
	private static final int FIND_COLOR = 0xFFC9A8FF;

	/**
	 * Find in sky (D-022, playtest 2026-11-25: "the locator bar is the best idea"): Minecraft's locator bar above the hotbar,
	 * with an amethyst marker that slides toward the target and vanilla's up/down arrows when it's above or below your
	 * view. Turn until the marker is in the middle; once the target is on screen it also gets brackets.
	 */
	private static void finder(GuiGraphicsExtractor graphics, Minecraft minecraft) {
		double[] world = SkyFinder.worldDirection();
		Component name = SkyFinder.name();
		if (world == null || name == null) {
			return;
		}
		double[] drawnWorld = world; // brackets() carries it onto this frame itself
		world = io.github.elixf7.realnightsky.SkyModel.toThisFrame(minecraft, world);
		Matrix4f viewProjection = minecraft.gameRenderer.mainCamera().getViewRotationProjectionMatrix(new Matrix4f());
		Vector4f clip = viewProjection.transform(new Vector4f((float) world[0], (float) world[1], (float) world[2], 1.0F));
		if (clip.w > 0.0F && Math.abs(clip.x / clip.w) < 0.95F && Math.abs(clip.y / clip.w) < 0.95F) {
			brackets(graphics, minecraft, drawnWorld, 0.0, name, FIND_COLOR, VisitorMarkers.isCraft(SkyFinder.target()) ? 11 : BRACKET_GAP);
		}
		org.joml.Vector3fc forward = minecraft.gameRenderer.mainCamera().forwardVector();
		// Turning angle to the target, like vanilla's (±60° spans the bar); further off it waits at the bar's end.
		double targetAzimuth = Math.atan2(world[0], -world[2]);
		double viewAzimuth = Math.atan2(forward.x(), -forward.z());
		double turn = Math.toDegrees(Math.IEEEremainder(targetAzimuth - viewAzimuth, 2 * Math.PI));
		int left = (graphics.guiWidth() - 182) / 2;
		int top = graphics.guiHeight() - 24 - 5;
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, LOCATOR_BAR, left, top, 182, 5);
		int middle = (int) Math.ceil((graphics.guiWidth() - 9) / 2.0F);
		int dot = (int) Math.floor(Math.max(-60.0, Math.min(60.0, turn)) * 173.0 / 2.0 / 60.0);
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, LOCATOR_DOT, middle + dot, top - 2, 9, 9, FIND_COLOR);
		double pitch = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, world[1])))) - Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, forward.y()))));
		int labelY = top - 12;
		if (Math.abs(pitch) > 12.0) {
			boolean up = pitch > 0;
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, up ? LOCATOR_UP : LOCATOR_DOWN, middle + dot + 1, top + (up ? -6 : 6), 7, 5);
			if (up) {
				labelY -= 6;
			}
		}
		int labelX = Math.max(left, Math.min(left + 182 - minecraft.font.width(name), middle + dot + 4 - minecraft.font.width(name) / 2));
		graphics.text(minecraft.font, name, labelX, labelY, 0xFFE8DCF8, true);
	}

	/** Planet mode: brackets and names on every planet in view; the focused one in gold, the others softer. */
	private static void planetMarkers(GuiGraphicsExtractor graphics, Minecraft minecraft) {
		for (SolarSystem.Planet planet : SolarSystem.Planet.values()) {
			PlanetRenderer.Shown shown = PlanetRenderer.shown(planet);
			if (shown != null) {
				int color = planet == Spyglass.selectedPlanet() ? MARKER : 0xB0C8D2E6;
				brackets(graphics, minecraft, shown.worldDir(), shown.radiusRadians(), Component.translatable("realnightsky.planet." + planet.id), color);
			}
		}
	}

	/** Brackets (and the name) around the selection, if it's in front of the camera. */
	private static void marker(GuiGraphicsExtractor graphics, Minecraft minecraft, Component name) {
		double[] world = Spyglass.selectedWorldDirection();
		if (world == null) {
			return;
		}
		brackets(graphics, minecraft, world, Spyglass.selectedRadius(), name, MARKER,
			VisitorMarkers.isCraft(Spyglass.selectedVisitor()) ? 11 : BRACKET_GAP);
	}

	static void brackets(GuiGraphicsExtractor graphics, Minecraft minecraft, double[] world, double radiusRadians,
			Component name, int color) {
		brackets(graphics, minecraft, world, radiusRadians, name, color, BRACKET_GAP);
	}

	private static void brackets(GuiGraphicsExtractor graphics, Minecraft minecraft, double[] world, double radiusRadians,
			Component name, int color, int minGap) {
		// Where the selection is drawn this frame (the HUD is built before the sky is drawn; see SkyModel.toThisFrame).
		world = io.github.elixf7.realnightsky.SkyModel.toThisFrame(minecraft, world);
		Matrix4f viewProjection = minecraft.gameRenderer.mainCamera().getViewRotationProjectionMatrix(new Matrix4f());
		Vector4f clip = viewProjection.transform(new Vector4f((float) world[0], (float) world[1], (float) world[2], 1.0F));
		if (clip.w <= 0.0F) {
			return;
		}
		// Placed to a fraction of a GUI pixel (via the pose), so the brackets move with the object smoothly instead of
		// hopping 2–4 screen pixels at a time.
		float fx = (clip.x / clip.w + 1.0F) * 0.5F * graphics.guiWidth();
		float fy = (1.0F - clip.y / clip.w) * 0.5F * graphics.guiHeight();
		int x = (int) Math.floor(fx);
		int y = (int) Math.floor(fy);
		graphics.pose().pushMatrix();
		graphics.pose().translate(fx - x, fy - y);
		// Bigger brackets around a planet's picture: its drawn radius in GUI pixels, plus a little room.
		double fov = Math.toRadians(minecraft.gameRenderer.mainCamera().getFov());
		int radiusGui = (int) Math.ceil(radiusRadians / fov * graphics.guiHeight());
		int gap = Math.max(minGap, radiusGui + 3);
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sy = -1; sy <= 1; sy += 2) {
				int cx = x + sx * gap;
				int cy = y + sy * gap;
				int hx = sx < 0 ? cx : cx - BRACKET_ARM + 1;
				int vy = sy < 0 ? cy : cy - BRACKET_ARM + 1;
				graphics.fill(hx, cy, hx + BRACKET_ARM, cy + 1, color);
				graphics.fill(cx, vy, cx + 1, vy + BRACKET_ARM, color);
			}
		}
		if (RealNightSkyConfig.get().selectionLabel) {
			graphics.text(minecraft.font, name, x + gap + 4, y - 4, color, true);
		}
		graphics.pose().popMatrix();
	}

	/** The card's text wrapped to one width, and the height that takes. */
	private record Layout(int width, List<List<FormattedCharSequence>> rows, List<FormattedCharSequence> fact, int height) {}

	private static Layout layout(Font font, Content content, int width) {
		List<List<FormattedCharSequence>> rows = new ArrayList<>();
		for (Component row : content.rows()) {
			rows.add(font.split(row, width));
		}
		List<FormattedCharSequence> fact = font.split(content.fact(), width);
		int rowLines = rows.stream().mapToInt(List::size).sum();
		int height = 22 + 3 + rowLines * CardDrawing.LINE + 5 + fact.size() * CardDrawing.LINE - 1;
		return new Layout(width, rows, fact, height);
	}

	private static void card(GuiGraphicsExtractor graphics, Font font, Content content) {
		// Narrow by default (it fits beside the scope); wider when the text wouldn't fit the screen's height,
		// but never past the middle, where the selection is.
		int maxWidth = Math.max(WIDTH, graphics.guiWidth() / 2 - 2 * EDGE - 12);
		Layout layout = layout(font, content, WIDTH);
		while (layout.height() > graphics.guiHeight() - 2 * EDGE && layout.width() < maxWidth) {
			layout = layout(font, content, Math.min(maxWidth, layout.width() + 16));
		}
		int width = layout.width();
		int x = graphics.guiWidth() - width - EDGE;
		int y = Math.max(EDGE, (graphics.guiHeight() - layout.height()) / 2);

		CardDrawing.box(graphics, x, y, width, layout.height());
		CardDrawing.icon(graphics, content.icon(), x, y + 1);
		graphics.text(font, font.split(content.name(), width - 20).getFirst(), x + 20, y, content.nameColor(), true);
		if (content.subtitle() != null) {
			graphics.text(font, font.split(content.subtitle(), width - 20).getFirst(), x + 20, y + CardDrawing.LINE, CardDrawing.GRAY, true);
		}
		int yy = y + 22;
		CardDrawing.divider(graphics, x, yy, width);
		yy += 3;
		for (List<FormattedCharSequence> row : layout.rows()) {
			yy = CardDrawing.lines(graphics, font, row, x, yy, CardDrawing.PLAIN);
		}
		yy += 2;
		CardDrawing.divider(graphics, x, yy - 1, width);
		yy += 3;
		CardDrawing.lines(graphics, font, layout.fact(), x, yy, CardDrawing.FACT);
	}
}
