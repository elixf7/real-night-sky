package io.github.elixf7.realnightsky.hud;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import io.github.elixf7.realnightsky.Journal;
import io.github.elixf7.realnightsky.SkyData;
import io.github.elixf7.realnightsky.SkyFinder;
import io.github.elixf7.realnightsky.SkyModel;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.Spyglass;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.data.DeepStarCatalog;
import io.github.elixf7.realnightsky.learn.SkyAchievement;
import io.github.elixf7.realnightsky.data.StarCatalog;
import io.github.elixf7.realnightsky.learn.SkyIds;
import io.github.elixf7.realnightsky.learn.Sketch;
import io.github.elixf7.realnightsky.render.StarStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * The sky device (Phase 10, D-022 "sky device"; playtest 2026-11-25: deepslate & copper): a pocket observatory with tabs
 * for Tonight, the four collections, the log and achievements.
 *
 * Plain idea about pixels: the text uses Minecraft's font at one size, and all art (planets, plates, icons, the sky dome)
 * is drawn at twice that pixel size, so pictures stay big while the text stays small. The device scales as a unit
 * with the window and keeps a margin around its frame.
 */
public final class DeviceScreen extends Screen {
	static final int W = 480;
	static final int H = 300;
	private static final int ART = 2;

	// Deepslate & copper.
	static final int FRAME = 0xFF2E2D35, HI = 0xFF4D4C58, LO = 0xFF16161B, TRIM = 0xFFA85E34, TRIM_HI = 0xFFE0915A;
	static final int SCREEN = 0xFF0B1024, EDGE = 0xFF273056, TEXT = 0xFFECE6D6, DIM = 0xFF9B97AB, ACCENT = 0xFFC9A8FF;
	static final int TAB = 0xFF3A3944, TAB_SEL = 0xFF55536A, CARD = 0xFF151A33, CARD_SEL = 0xFF262D52, SILHOUETTE = 0xFF3A3360;
	static final int GOOD = 0xFF7FD36B, WARN = 0xFFF2C14E, HARD = 0xFFEF6A5A, STAR = 0xFFF0B840, STAR_EMPTY = 0xFF5C5244;

	private static final Identifier XP_BACK = Identifier.withDefaultNamespace("hud/experience_bar_background");
	private static final Identifier XP_FILL = Identifier.withDefaultNamespace("hud/experience_bar_progress");
	private static final Identifier BUTTON = Identifier.withDefaultNamespace("widget/button");
	private static final Identifier BUTTON_HOVER = Identifier.withDefaultNamespace("widget/button_highlighted");
	private static final Identifier BUTTON_OFF = Identifier.withDefaultNamespace("widget/button_disabled");

	private enum View { TONIGHT, CATEGORY, DETAIL, LOG, ACHIEVEMENTS }

	/** An object page's views: the overview with its Story underneath, and every fact (playtest, 2026-11-26). */
	private enum Pane { INFO, FACTS }

	private static View rememberedView = View.TONIGHT;
	private static DeviceModel.@Nullable Category rememberedCategory;

	private final @Nullable Object initialTarget;
	private DeviceModel model;
	private View view = View.TONIGHT;
	private DeviceModel.Category category = DeviceModel.Category.CONSTELLATIONS;
	private DeviceModel.@Nullable Detail detail;
	private View backView = View.TONIGHT;
	private int backScroll;
	private Pane pane = Pane.INFO;
	private int selectedTarget = -1;
	private int scroll;
	private @Nullable List<DeviceModel.Tile> galleryCache;
	private @Nullable List<DeviceModel.LogNight> logCache;
	private @Nullable Sketch dome;

	private float factor = 1.0F;
	private float originX;
	private float originY;
	private int mx = -1;
	private int my = -1;
	private final List<Link> links = new ArrayList<>();
	private @Nullable Component tooltip;
	/** A wrapped, multi-line tooltip (Phase 16: what the Messier and Caldwell lists are). */
	private @Nullable List<net.minecraft.util.FormattedCharSequence> tooltipLines;

	record Link(int x0, int y0, int x1, int y1, Runnable action) {}

	public DeviceScreen() {
		this(null);
	}

	private DeviceScreen(@Nullable Object initialTarget) {
		super(Component.translatable("realnightsky.journal.title"));
		this.initialTarget = initialTarget;
	}

	public static void open(Minecraft minecraft) {
		minecraft.gui.setScreen(new DeviceScreen());
	}

	public static void openFromSpyglass(Minecraft minecraft) {
		Object selection = minecraft.player != null && minecraft.player.isScoping() ? Spyglass.currentTarget() : null;
		minecraft.gui.setScreen(new DeviceScreen(selection));
	}

	@Override
	protected void init() {
		if (model == null) {
			initView();
		}
		Window window = minecraft.getWindow();
		float scale = atlasScale(window.getWidth(), window.getHeight());
		int guiScale = Math.max(1, window.getGuiScale());
		factor = scale / guiScale;
		originX = (float) Math.floor((window.getWidth() - W * scale) / 2) / guiScale;
		originY = (float) Math.floor((window.getHeight() - H * scale) / 2) / guiScale;
	}

	static float atlasScale(int width, int height) {
		double oldScale = Math.max(1, Math.floor(Math.min(width * 0.92 / W, height * 0.72 / H)));
		double fit = Math.min(width * 0.92 / W, height * 0.92 / H);
		return (float) Math.min(oldScale * 1.15, fit);
	}

	private void initView() {
		model = new DeviceModel(minecraft);
		Journal.progress().markAllRead();
		Journal.save();
		view = rememberedView == View.ACHIEVEMENTS && !RealNightSkyConfig.get().achievementsEnabled ? View.TONIGHT : rememberedView;
		if (rememberedCategory != null) {
			category = rememberedCategory;
		}
		dome = buildDome();
		if (initialTarget != null) {
			focusSelection(initialTarget);
		}
	}

	private void focusSelection(Object selection) {
		String id = Journal.idOf(selection);
		SkyIds.Kind kind = id != null ? SkyIds.kind(id)
			: selection instanceof Integer || selection instanceof DeepStarCatalog.Ref ? SkyIds.Kind.STAR : null;
		if (kind == null) {
			return;
		}
		DeviceModel.Category selectedCategory = switch (kind) {
			case CONSTELLATION -> DeviceModel.Category.CONSTELLATIONS;
			case STAR -> DeviceModel.Category.STARS;
			case DEEP_SKY -> DeviceModel.Category.DEEP_SKY;
			case PLANET, MOON, ASTEROID, COMET, CRAFT -> DeviceModel.Category.PLANETS;
		};
		DeviceModel.Filter filter = switch (kind) {
			case PLANET, MOON -> DeviceModel.Filter.PLANETS_AND_MOONS;
			case ASTEROID, COMET -> DeviceModel.Filter.SMALL_BODIES;
			case CRAFT -> DeviceModel.Filter.SPACECRAFT;
			default -> null;
		};
		if (filter != null) {
			FILTERS.put(selectedCategory, filter);
		}
		openCategory(selectedCategory);
		if (id != null && model.canRead(id)) {
			openDetail(id);
		}
	}

	// ---------------------------------------------------------------- navigation

	private void show(View v) {
		view = v;
		rememberedView = v;
		scroll = 0;
		pane = Pane.INFO;
		galleryCache = null;
	}

	private void openCategory(DeviceModel.Category c) {
		category = c;
		rememberedCategory = c;
		show(View.CATEGORY);
	}

	private void openDetail(String id) {
		if (!model.canRead(id)) {
			return;
		}
		if (view != View.DETAIL) {
			backView = view;
			backScroll = scroll; // the gallery's place, restored on Back
		}
		detail = model.detail(id);
		view = View.DETAIL;
		pane = Pane.INFO;
		scroll = 0; // the Story box starts at the top
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
	}

	private void back() {
		if (view == View.DETAIL) {
			view = backView;
			scroll = backScroll;
			detail = null;
		} else {
			onClose();
		}
	}

	/**
	 * Closes the device and points the locator bar at it. Only for things above the horizon right now; otherwise the
	 * card or page already says when it's next up (playtest, 2026-11-26: no pop-up text).
	 */
	private void find(String id) {
		if (model.when(id).altitude() <= 0) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.6F));
			return;
		}
		click();
		onClose();
		SkyFinder.findId(id, model.canRead(id) ? null : Component.literal("???"));
	}

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	// ---------------------------------------------------------------- frame

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
		mx = (int) Math.floor((mouseX - originX) / factor);
		my = (int) Math.floor((mouseY - originY) / factor);
		links.clear();
		tooltip = null;
		tooltipLines = null;
		g.pose().pushMatrix();
		g.pose().translate(originX, originY);
		g.pose().scale(factor, factor);
		frame(g, W, H);
		tabs(g);
		switch (view) {
			case TONIGHT -> tonight(g);
			case CATEGORY -> category(g);
			case DETAIL -> detailView(g);
			case LOG -> log(g);
			case ACHIEVEMENTS -> achievements(g);
		}
		g.pose().popMatrix();
		if (tooltipLines != null) {
			g.setTooltipForNextFrame(tooltipLines, mouseX, mouseY);
		} else if (tooltip != null) {
			g.setTooltipForNextFrame(tooltip, mouseX, mouseY);
		}
	}

	private static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int c) {
		g.fill(x, y, x + w, y + h, c);
	}

	private static void bevel(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int hi, int lo) {
		rect(g, x, y, w, h, fill);
		rect(g, x, y, w, 1, hi);
		rect(g, x, y, 1, h, hi);
		rect(g, x, y + h - 1, w, 1, lo);
		rect(g, x + w - 1, y, 1, h, lo);
	}

	/** The device: deepslate body with clipped corners, a copper trim line and rivets. */
	public static void settingsBackdrop(GuiGraphicsExtractor g, int width, int height) {
		frame(g, width, height);
		screenBox(g, 7, 7, width - 14, height - 14);
	}

	private static void frame(GuiGraphicsExtractor g, int w, int h) {
		rect(g, 2, 0, w - 4, h, 0xFF000000);
		rect(g, 0, 2, w, h - 4, 0xFF000000);
		rect(g, 1, 1, w - 2, h - 2, 0xFF000000);
		rect(g, 2, 1, w - 4, h - 2, FRAME);
		rect(g, 1, 2, w - 2, h - 4, FRAME);
		rect(g, 2, 1, w - 4, 1, HI);
		rect(g, 1, 2, 1, h - 4, HI);
		rect(g, 2, h - 2, w - 4, 1, LO);
		rect(g, w - 2, 2, 1, h - 4, LO);
		rect(g, 4, 3, w - 8, 1, TRIM);
		rect(g, 4, h - 4, w - 8, 1, TRIM);
		rect(g, 3, 4, 1, h - 8, TRIM);
		rect(g, w - 4, 4, 1, h - 8, TRIM);
		for (int[] r : new int[][] {{5, 5}, {w - 7, 5}, {5, h - 7}, {w - 7, h - 7}}) {
			rect(g, r[0], r[1], 2, 2, TRIM_HI);
		}
	}

	/** A dark sky screen with a sprinkle of faint stars. */
	private static void screenBox(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		rect(g, x - 1, y - 1, w + 2, h + 2, LO);
		rect(g, x, y, w, h, SCREEN);
		rect(g, x, y, w, 1, EDGE);
		rect(g, x, y, 1, h, EDGE);
		Random r = new Random(w * 31L + h);
		for (int i = 0; i < w * h / 260; i++) {
			rect(g, x + 1 + r.nextInt(w - 2), y + 1 + r.nextInt(h - 2), 1, 1, 0x30C8D2FF);
		}
	}

	private void tabs(GuiGraphicsExtractor g) {
		String[] names = {"realnightsky.device.tonight", "realnightsky.journal.constellations", "realnightsky.journal.stars", "realnightsky.journal.planets",
			"realnightsky.journal.deep_sky", "realnightsky.journal.log", "realnightsky.journal.achievements"};
		int current = switch (view) {
			case TONIGHT -> 0;
			case LOG -> 5;
			case ACHIEVEMENTS -> 6;
			case CATEGORY -> 1 + category.ordinal();
			case DETAIL -> backView == View.TONIGHT ? 0 : backView == View.LOG ? 5 : 1 + category.ordinal();
		};
		int tabCount = RealNightSkyConfig.get().achievementsEnabled ? names.length : names.length - 1;
		for (int i = 0; i < tabCount; i++) {
			int x = 10 + i * 42, y = 8;
			boolean on = i == current, hover = hover(x, y, x + 38, y + 36);
			bevel(g, x, y, 38, 36, on ? TAB_SEL : hover ? 0xFF44434F : TAB, on ? TRIM_HI : HI, LO);
			if (i == 0) {
				item(g, new ItemStack(Items.CLOCK), x + 3, y + 2);
			} else if (i == 5) {
				item(g, new ItemStack(Items.WRITABLE_BOOK), x + 3, y + 2);
			} else if (i == 6) {
				sprite(g, "achievement_tab", x + 3, y + 2, false);
			} else {
				sprite(g, DeviceModel.Category.values()[i - 1].icon, x + 3, y + 2, false);
			}
			int tab = i;
			links.add(new Link(x, y, x + 38, y + 36, () -> {
				click();
				if (tab == 0) {
					show(View.TONIGHT);
				} else if (tab == 5) {
					show(View.LOG);
				} else if (tab == 6) {
					show(View.ACHIEVEMENTS);
				} else {
					openCategory(DeviceModel.Category.values()[tab - 1]);
				}
			}));
			if (hover) {
				tooltip = Component.translatable(names[i]);
			}
		}
		Component title = Component.translatable("realnightsky.journal.title");
		g.text(font, title, W - 12 - font.width(title), 12, TRIM_HI, true);
		Component sub = model.tonightLabel();
		if (sub != null) {
			g.text(font, sub, W - 12 - font.width(sub), 24, DIM, true);
		}
	}

	private void achievements(GuiGraphicsExtractor g) {
		List<SkyAchievement> badges = SkyAchievement.displayed(model.progress);
		long earned = badges.stream().filter(badge -> model.progress.unlocked(badge.id)).count();
		screenBox(g, 12, 51, 456, 240);
		Component header = Component.translatable("realnightsky.journal.achievements");
		g.text(font, header, 20, 62, TEXT, true);
		g.text(font, Component.translatable("realnightsky.journal.n_of_m", earned, badges.size()),
			28 + font.width(header), 62, DIM, true);
		if (minecraft.getConnection() != null) {
			button(g, 350, 56, 110, Component.translatable("realnightsky.achievement.show_tree"),
				() -> SkyAdvancements.open(minecraft, this));
		}
		int columns = 4, rows = 4;
		scroll = Math.clamp(scroll, 0, Math.max(0, Math.ceilDiv(badges.size(), columns) - rows));
		for (int index = scroll * columns; index < Math.min((scroll + rows) * columns, badges.size()); index++) {
			SkyAchievement badge = badges.get(index);
			int x = 20 + index % columns * 111, y = 82 + (index / columns - scroll) * 51;
			boolean unlocked = model.progress.unlocked(badge.id);
			boolean hovered = hover(x, y, x + 107, y + 47);
			bevel(g, x, y, 107, 47, hovered ? CARD_SEL : CARD, badge.tier.color, badge.tier.color);
			Identifier icon = RealNightSkyClient.id(badge.sprite(unlocked));
			g.blitSprite(RenderPipelines.GUI_TEXTURED, icon, x + 41, y + 3, 24, 24);
			Component title = Component.translatable(unlocked ? badge.titleKey() : SkyAchievement.SECRET);
			label(g, title, x + 53, y + 32, 101, unlocked ? badge.tier.color : DIM);
			if (hovered && unlocked) {
				Component description = Component.translatable(badge.descriptionKey());
				tooltipLines = font.split(title.copy().withColor(badge.tier.color & 0xFFFFFF).append("\n")
					.append(description.copy().withColor(0xFFFFFF)), 200);
			}
		}
	}

	// ---------------------------------------------------------------- art helpers

	/** A 16×16 object icon at art size (32 text pixels), or dark when not found yet. */
	private static void sprite(GuiGraphicsExtractor g, String name, int x, int y, boolean silhouette) {
		Identifier id = RealNightSkyClient.id(name.startsWith("object/") ? name : "object/" + name);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, 16 * ART, 16 * ART, silhouette ? SILHOUETTE : -1);
	}

	private static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(ART, ART);
		g.fakeItem(stack, 0, 0);
		g.pose().popMatrix();
	}

	/** A pixel picture at art size, row by row in runs; silhouettes are drawn in one dark color. */
	private static void sketch(GuiGraphicsExtractor g, Sketch s, int x, int y, boolean silhouette) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(ART, ART);
		for (int py = 0; py < s.height; py++) {
			int run = 0, runColor = 0;
			for (int px = 0; px <= s.width; px++) {
				int c = px < s.width ? s.pixels[py * s.width + px] : 0;
				if (c != 0 && silhouette) {
					c = SILHOUETTE;
				}
				if (c != runColor) {
					if (runColor != 0) {
						g.fill(px - run, py, px, py + 1, runColor);
					}
					runColor = c;
					run = 0;
				}
				run++;
			}
		}
		g.pose().popMatrix();
	}

	private void tileArt(GuiGraphicsExtractor g, DeviceModel.Tile t, int cx, int cy) {
		boolean dark = !t.found();
		if (t.picture() != null) {
			sketch(g, t.picture(), cx - t.picture().width * ART / 2, cy - t.picture().height * ART / 2, dark);
		} else if (t.sprite() != null) {
			sprite(g, t.sprite(), cx - 16, cy - 16, dark);
		}
	}

	private void label(GuiGraphicsExtractor g, Component text, int cx, int y, int maxWidth, int color) {
		String s = text.getString();
		while (font.width(s) > maxWidth && s.length() > 2) {
			s = s.substring(0, s.length() - 2) + ".";
		}
		g.text(font, s, cx - font.width(s) / 2, y, color, true);
	}

	private static void pips(GuiGraphicsExtractor g, int x, int y, int n) {
		int col = n == 1 ? GOOD : n == 2 ? WARN : HARD;
		for (int i = 0; i < 3; i++) {
			rect(g, x + i * 4, y, 3, 3, i < n ? col : 0xFF3A3F55);
		}
	}

	private static void eye(GuiGraphicsExtractor g, int x, int y, int c) {
		rect(g, x + 1, y, 5, 1, c);
		rect(g, x, y + 1, 1, 1, c);
		rect(g, x + 6, y + 1, 1, 1, c);
		rect(g, x + 1, y + 2, 5, 1, c);
		rect(g, x + 3, y + 1, 1, 1, c);
	}

	private static void scopeGlyph(GuiGraphicsExtractor g, int x, int y, int c) {
		rect(g, x, y + 2, 2, 1, c);
		rect(g, x + 2, y + 1, 3, 3, c);
		rect(g, x + 5, y, 2, 5, c);
	}

	private static void famStars(GuiGraphicsExtractor g, int x, int y, int n) {
		for (int i = 0; i < 3; i++) {
			int c = i < n ? STAR : STAR_EMPTY;
			rect(g, x + i * 6 + 2, y, 1, 5, c);
			rect(g, x + i * 6, y + 2, 5, 1, c);
		}
	}

	private int chip(GuiGraphicsExtractor g, int x, int y, Component label, int fg, int bg) {
		int w = font.width(label) + 6;
		rect(g, x, y, w, 10, bg);
		g.text(font, label, x + 3, y + 1, fg, false);
		return w;
	}

	private static void xpBar(GuiGraphicsExtractor g, int x, int y, int w, double fraction) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, XP_BACK, 182, 5, 0, 0, x, y, Math.min(182, w), 5);
		int f = (int) Math.round(Math.min(182, w) * Math.max(0, Math.min(1, fraction)));
		if (f > 0) {
			g.blitSprite(RenderPipelines.GUI_TEXTURED, XP_FILL, 182, 5, 0, 0, x, y, f, 5);
		}
	}

	/** The dusk-to-dawn bar: dark night, twilight ends, green where it's up, a white "now" tick. */
	private void nightBar(GuiGraphicsExtractor g, int x, int y, int w, List<double[]> segments, int upColor) {
		rect(g, x - 1, y - 1, w + 2, 8, 0xFF000000);
		rect(g, x, y, w, 6, 0xFF151A3A);
		rect(g, x, y, Math.max(1, w / 12), 6, 0xFF3B3F78);
		rect(g, x + w - Math.max(1, w / 12), y, Math.max(1, w / 12), 6, 0xFF3B3F78);
		for (double[] s : segments) {
			rect(g, x + (int) Math.round(s[0] * w), y + 1, Math.max(1, (int) Math.round((s[1] - s[0]) * w)), 4, upColor);
		}
		if (model.now >= 0 && model.now <= 1) {
			rect(g, x + (int) Math.round(model.now * w), y - 2, 1, 10, 0xFFFFFFFF);
		}
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, Component label, Runnable action) {
		boolean hover = hover(x, y, x + w, y + 20);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, hover ? BUTTON_HOVER : BUTTON, x, y, w, 20);
		g.text(font, label, x + (w - font.width(label)) / 2, y + 6, 0xFFFFFFFF, true);
		links.add(new Link(x, y, x + w, y + 20, () -> {
			click();
			action.run();
		}));
	}

	private boolean hover(int x0, int y0, int x1, int y1) {
		return mx >= x0 && mx < x1 && my >= y0 && my < y1;
	}

	// ---------------------------------------------------------------- Tonight

	/** The sky right now as a dome (north up, east left, as when lying on your back), with tonight's targets. */
	private @Nullable Sketch buildDome() {
		SkyModel.Sky sky = SkyModel.last();
		StarCatalog stars = SkyData.catalog();
		int size = 80, r = 36, c = 40;
		Sketch s = new Sketch(size, size);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				double d = Math.hypot(x + 0.5 - c, y + 0.5 - c);
				if (d > r + 0.5) {
					continue;
				}
				double t = d / r;
				int col = t > 0.93 ? 0xFF2C3466 : lerp(0xFF0A0F26, 0xFF1B2350, t * t);
				s.set(x, y, col);
			}
		}
		if (sky == null || stars == null) {
			return s;
		}
		for (int i = 0; i < stars.nakedEyeCount && stars.mag[i] < 3.6F; i++) {
			double[] w = sky.equatorialToWorld().apply(stars.x[i], stars.y[i], stars.z[i]);
			int[] p = domePoint(w, r, c);
			if (p != null) {
				int rgb = StarStyle.colorForBv(stars.bv[i]);
				double alpha = stars.mag[i] < 1.5 ? 1.0 : stars.mag[i] < 2.5 ? 0.7 : 0.35;
				AtlasPlates.blend(s, p[0], p[1], rgb, alpha);
				if (stars.mag[i] < 1.0) {
					AtlasPlates.blend(s, p[0] + 1, p[1], rgb, 0.6);
					AtlasPlates.blend(s, p[0], p[1] + 1, rgb, 0.6);
				}
			}
		}
		return s;
	}

	private static int @Nullable [] domePoint(double[] world, int r, int c) {
		double alt = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, world[1]))));
		if (alt < 0) {
			return null;
		}
		double az = Math.atan2(world[0], -world[2]);
		double d = r * (1 - alt / 90.0);
		return new int[] {(int) Math.round(c - d * Math.sin(az)), (int) Math.round(c - d * Math.cos(az))};
	}

	private static int[] domePoint(double altitude, double azimuthDegrees, int r, int c) {
		double d = r * (1 - Math.max(0, altitude) / 90.0), az = Math.toRadians(azimuthDegrees);
		return new int[] {(int) Math.round(c - d * Math.sin(az)), (int) Math.round(c - d * Math.cos(az))};
	}

	private static int lerp(int a, int b, double t) {
		int r = (int) Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
		int gg = (int) Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
		int bb = (int) Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return 0xFF000000 | (r << 16) | (gg << 8) | bb;
	}

	private void tonight(GuiGraphicsExtractor g) {
		int dx = 12, dy = 52;
		screenBox(g, dx, dy, 168, 194);
		g.text(font, Component.translatable("realnightsky.device.sky_now"), dx + 5, dy + 4, DIM, true);
		if (dome != null) {
			sketch(g, dome, dx + 4, dy + 14, false);
		}
		// Target markers on the dome (art pixels), the selected one bracketed.
		for (int i = 0; i < model.targets.size(); i++) {
			DeviceModel.Target t = model.targets.get(i);
			if (t.when().altitude() < 0) {
				continue;
			}
			int[] p = domePoint(t.when().altitude(), t.when().azimuth(), 36, 40);
			int x = dx + 4 + p[0] * ART, y = dy + 14 + p[1] * ART;
			int col = t.found() ? STAR : ACCENT;
			rect(g, x - 3, y - 3, 6, 6, 0xFF000000);
			rect(g, x - 2, y - 2, 4, 4, col);
			if (i == selectedTarget) {
				for (int[] k : new int[][] {{-6, -6}, {4, -6}, {-6, 4}, {4, 4}}) {
					rect(g, x + k[0], y + k[1], 3, 1, 0xFFFFFFFF);
					rect(g, x + k[0] + (k[0] < 0 ? 0 : 2), y + k[1] + (k[1] < 0 ? 0 : -2), 1, 3, 0xFFFFFFFF);
				}
			}
		}
		g.text(font, "N", dx + 82, dy + 12, DIM, true);
		g.text(font, "S", dx + 82, dy + 166, DIM, true);
		g.text(font, "E", dx + 6, dy + 90, DIM, true);
		g.text(font, "W", dx + 158, dy + 90, DIM, true);
		g.text(font, Component.translatable("realnightsky.device.dusk"), dx + 4, dy + 182, DIM, true);
		Component dawn = Component.translatable("realnightsky.device.dawn");
		g.text(font, dawn, dx + 164 - font.width(dawn), dy + 182, DIM, true);
		nightBar(g, dx + 34, dy + 183, 100, List.of(), GOOD);

		// Target cards.
		int tx = 190, ty = 52;
		Component header = Component.translatable("realnightsky.device.targets");
		g.text(font, header, tx, ty + 2, TEXT, true);
		int newCount = (int) model.targets.stream().filter(t -> !t.found()).count(), backCount = model.targets.size() - newCount;
		int lx = tx + font.width(header) + 8;
		if (newCount > 0) {
			lx += chip(g, lx, ty + 1, Component.translatable("realnightsky.device.n_new", newCount), SCREEN, ACCENT) + 3;
		}
		if (backCount > 0) {
			chip(g, lx, ty + 1, Component.translatable("realnightsky.device.n_back", backCount), SCREEN, STAR);
		}
		if (model.targets.isEmpty()) {
			for (FormattedCharSequence line : font.split(Component.translatable("realnightsky.device.no_targets"), 270)) {
				g.text(font, line, tx, ty + 20, DIM, true);
				ty += 10;
			}
		}
		for (int i = 0; i < model.targets.size(); i++) {
			DeviceModel.Target t = model.targets.get(i);
			int cx = tx + (i % 2) * 142, cy = 68 + (i / 2) * 44;
			boolean sel = i == selectedTarget, hov = hover(cx, cy, cx + 138, cy + 40);
			bevel(g, cx, cy, 138, 40, sel ? CARD_SEL : hov ? 0xFF1C2244 : CARD, sel ? ACCENT : EDGE, 0xFF05070F);
			sprite(g, t.icon(), cx + 4, cy + 4, !t.found());
			if (!t.found()) {
				rect(g, cx + 30, cy + 3, 6, 6, 0xFF000000);
				rect(g, cx + 31, cy + 4, 4, 4, ACCENT);
			}
			g.text(font, t.name(), cx + 42, cy + 5, t.found() ? TEXT : ACCENT, true);
			if (t.revisit()) {
				famStars(g, cx + 138 - 22, cy + 6, t.familiarity());
			}
			String hint = t.hint().getString();
			while (font.width(hint) > 92 && hint.length() > 3) {
				hint = hint.substring(0, hint.length() - 2) + ".";
			}
			g.text(font, hint, cx + 42, cy + 16, DIM, true);
			pips(g, cx + 42, cy + 30, t.difficulty());
			if (t.spyglass()) {
				scopeGlyph(g, cx + 56, cy + 29, 0xFFE0A06A);
			} else {
				eye(g, cx + 56, cy + 29, 0xFFCFD6EE);
			}
			boolean findable = t.when().altitude() > 0;
			Component where = sel && findable ? Component.translatable("realnightsky.device.find_now") : model.whenText(t.when());
			int wc = sel && findable ? ACCENT : t.when().upNow(model.now) ? TEXT : DIM;
			g.text(font, where, cx + 134 - font.width(where), cy + 28, wc, true);
			int index = i;
			links.add(new Link(cx, cy, cx + 138, cy + 40, () -> {
				if (selectedTarget == index) {
					find(t.id());
				} else {
					click();
					selectedTarget = index;
				}
			}));
		}
		// Progress per category, as XP bars.
		int sy = 252;
		rect(g, 12, sy - 2, 456, 1, LO);
		DeviceModel.Category[] cats = DeviceModel.Category.values();
		for (int i = 0; i < cats.length; i++) {
			int x = 14 + i * 92;
			sprite(g, cats[i].icon, x, sy + 4, false);
			int found = model.foundCount(cats[i]), total = model.total(cats[i]);
			g.text(font, found + "/" + total, x + 36, sy + 8, TEXT, true);
			xpBar(g, x + 36, sy + 22, 50, total == 0 ? 0 : (double) found / total);
			DeviceModel.Category c = cats[i];
			links.add(new Link(x, sy, x + 90, sy + 40, () -> {
				click();
				openCategory(c);
			}));
		}
		int x = 14 + 4 * 92;
		item(g, new ItemStack(Items.WRITABLE_BOOK), x, sy + 4);
		g.text(font, Component.translatable("realnightsky.journal.n_nights", Journal.progress().log().size()), x + 36, sy + 8, TEXT, true);
		g.text(font, Component.translatable("realnightsky.device.logged"), x + 36, sy + 20, DIM, true);
		links.add(new Link(x, sy, x + 90, sy + 40, () -> {
			click();
			show(View.LOG);
		}));
	}

	// ---------------------------------------------------------------- a category

	private void category(GuiGraphicsExtractor g) {
		screenBox(g, 12, 52, 456, 96);
		g.text(font, Component.translatable("realnightsky.device.up_tonight"), 18, 56, DIM, true);
		List<DeviceModel.Tile> up = model.upTonight(category, 4);
		if (up.isEmpty()) {
			g.text(font, Component.translatable("realnightsky.device.none_found"), 18, 90, DIM, true);
		}
		for (int i = 0; i < up.size(); i++) {
			DeviceModel.Tile t = up.get(i);
			int x = 20 + i * 112, y = 66;
			DeviceModel.When w = model.when(t.id());
			tileArt(g, t, x + 50, y + 20);
			label(g, t.name(), x + 50, y + 46, 104, TEXT);
			nightBar(g, x + 14, y + 60, 72, w.segments(), GOOD);
			Component when = model.whenText(w);
			label(g, when, x + 50, y + 70, 104, w.upNow(model.now) ? GOOD : DIM);
			String id = t.id();
			links.add(new Link(x, y - 8, x + 100, y + 80, () -> openDetail(id)));
		}
		screenBox(g, 12, 154, 456, 138);
		Component name = Component.translatable(category.nameKey);
		g.text(font, name, 18, 158, TEXT, true);
		List<DeviceModel.Filter> tabs = DeviceModel.Filter.of(category);
		DeviceModel.Filter filter = tabs.isEmpty() ? null : FILTERS.getOrDefault(category, tabs.get(0));
		boolean solarSystem = category == DeviceModel.Category.PLANETS;
		int found = solarSystem ? model.foundCount(category) : model.foundCount(category, filter);
		int total = solarSystem ? model.total(category) : model.total(category, filter);
		Component count = Component.translatable("realnightsky.journal.n_of_m", found, total);
		g.text(font, count, 24 + font.width(name), 158, DIM, true);
		boolean separateRow = false;
		if (tabs.isEmpty()) {
			xpBar(g, 368, 160, 94, total == 0 ? 0 : (double) found / total);
		} else {
			separateRow = filterTabs(g, tabs, filter, 30 + font.width(name) + font.width(count), solarSystem);
		}
		int gridTop = separateRow ? 185 : 172;
		int rowPitch = separateRow ? 53 : 58;
		int tileHeight = separateRow ? 51 : 54;
		if (galleryCache == null) {
			galleryCache = model.gallery(category, filter);
		}
		List<DeviceModel.Tile> all = galleryCache;
		int perRow = 9, rows = (all.size() + perRow - 1) / perRow, visibleRows = 2;
		scroll = Math.max(0, Math.min(scroll, Math.max(0, rows - visibleRows)));
		for (int k = 0; k < visibleRows * perRow; k++) {
			int i = scroll * perRow + k;
			if (i >= all.size()) {
				break;
			}
			DeviceModel.Tile t = all.get(i);
			int x = 18 + (k % perRow) * 50, y = gridTop + (k / perRow) * rowPitch;
			boolean hov = hover(x, y, x + 46, y + tileHeight);
			bevel(g, x, y, 46, tileHeight, hov && t.found() ? 0xFF1C2244 : 0xFF121731, EDGE, 0xFF05070F);
			tileArt(g, t, x + 23, y + 21);
			label(g, t.name(), x + 23, y + 43, 44, t.found() ? TEXT : ACCENT);
			String id = t.id();
			if (t.found()) {
				links.add(new Link(x, y, x + 46, y + tileHeight, () -> openDetail(id)));
			}
		}
		if (rows > visibleRows) {
			int barH = rowPitch * visibleRows, knob = Math.max(10, barH * visibleRows / rows);
			int ky = gridTop + (barH - knob) * scroll / Math.max(1, rows - visibleRows);
			rect(g, 464, gridTop, 2, barH, 0xFF1C2244);
			rect(g, 464, ky, 2, knob, DIM);
		}
	}

	/** Each gallery's chosen tab, kept while the game runs (Phase 16). */
	private static final java.util.Map<DeviceModel.Category, DeviceModel.Filter> FILTERS = new java.util.EnumMap<>(DeviceModel.Category.class);

	/** Solar system tabs show each collection's own discovery count. */
	private Component filterLabel(DeviceModel.Filter filter) {
		MutableComponent name = Component.translatable(filter.nameKey());
		if (filter.category == DeviceModel.Category.PLANETS) {
			name.append(" ").append(Component.translatable("realnightsky.journal.tab_count",
				model.foundCount(filter.category, filter), model.total(filter.category, filter)));
		}
		return name;
	}

	/** Keep the full tab row inside the gallery, with a second line when it needs the width. */
	private boolean filterTabs(GuiGraphicsExtractor g, List<DeviceModel.Filter> tabs, DeviceModel.@Nullable Filter selected,
			int minX, boolean separateRow) {
		int gap = 3, pad = 4, left = 18, right = 462;
		List<Component> labels = tabs.stream().map(this::filterLabel).toList();
		int[] widths = labels.stream().mapToInt(label -> font.width(label) + 2 * pad).toArray();
		int span = java.util.Arrays.stream(widths).sum() + gap * (widths.length - 1);
		separateRow |= span > right - minX;
		int y = separateRow ? 169 : 155;
		int x = separateRow ? left : right - span;
		fitTabWidths(widths, right - x - gap * (widths.length - 1));
		for (int i = 0; i < tabs.size(); i++) {
			DeviceModel.Filter f = tabs.get(i);
			Component text = labels.get(i);
			int w = widths[i], color = f == selected ? STAR : DIM;
			boolean sel = f == selected, hov = hover(x, y, x + w, y + 12);
			rect(g, x, y, w, 12, sel ? CARD_SEL : hov ? 0xFF1C2244 : CARD);
			int border = sel ? TRIM_HI : EDGE;
			rect(g, x, y, w, 1, border);
			rect(g, x, y + 11, w, 1, border);
			rect(g, x, y, 1, 12, border);
			rect(g, x + w - 1, y, 1, 12, border);
			boolean shortened = font.width(text) + 2 * pad > w;
			label(g, text, x + w / 2, y + 2, w - 2 * pad, hov && !sel ? TEXT : color);
			if (hov && shortened) {
				tooltip = text;
			}
			String about = f.nameKey() + ".about";
			if (hov && net.minecraft.locale.Language.getInstance().has(about)) {
				tooltipLines = font.split(Component.translatable(about), 220); // what the Messier and Caldwell lists are
			}
			DeviceModel.Category c = category;
			links.add(new Link(x, y, x + w, y + 12, () -> {
				FILTERS.put(c, f);
				galleryCache = null;
				scroll = 0;
			}));
			x += w + gap;
		}
		return separateRow;
	}

	/** Shrink long translations proportionally while reserving a usable minimum for each tab. */
	static void fitTabWidths(int[] widths, int available) {
		int total = java.util.Arrays.stream(widths).sum();
		if (total <= available) {
			return;
		}
		int minimum = 18;
		int extra = available - minimum * widths.length;
		int used = 0, naturalUsed = 0;
		for (int i = 0; i < widths.length; i++) {
			naturalUsed += widths[i];
			int scaled = (int) Math.round((double) naturalUsed * extra / total);
			widths[i] = minimum + scaled - used;
			used = scaled;
		}
	}

	// ---------------------------------------------------------------- an object

	private void detailView(GuiGraphicsExtractor g) {
		DeviceModel.Detail d = detail;
		if (d == null) {
			return;
		}
		int plateRight = 12 + d.plate().width * ART;
		int plateBottom = 52 + d.plate().height * ART;
		screenBox(g, 12, 52, plateRight - 12, plateBottom - 52);
		sketch(g, d.plate(), 12, 52, false);
		for (Sketch.Label l : d.plate().labels) {
			int lx = 12 + l.x() * ART, ly = 52 + l.y() * ART;
			int w = font.width(l.text());
			if (l.beside()) {
				lx = lx + 14 + w > plateRight - 2 ? lx - 14 - w : lx + 14;
				ly -= 4;
			} else {
				lx -= w / 2;
			}
			g.text(font, l.text(), Math.max(16, Math.min(plateRight - 4 - w, lx)), Math.max(56, Math.min(plateBottom - 10, ly)), l.color(), true);
		}
		drawCompanions(g, d, plateRight, plateBottom);
		int x = plateRight + 10, y = 54, right = 468;
		g.text(font, d.title().copy().withStyle(net.minecraft.ChatFormatting.BOLD), x, y, TEXT, true);
		if (d.familiarity() > 0) {
			famStars(g, right - 18, y + 1, d.familiarity());
		}
		y += 11;
		if (d.subtitle() != null) {
			g.text(font, d.subtitle(), x, y, DIM, true);
			y += 12;
		}
		// The Story sits right under the overview (playtest, 2026-11-26); objects without one show their facts there instead.
		Component boxText = d.about() != null ? d.about() : d.facts();
		boolean factsButton = d.about() != null && d.facts() != null;
		if (pane == Pane.FACTS && factsButton) {
			// Every story and fact (they rotate one per night elsewhere), scrolled with the wheel.
			textBox(g, d.facts(), x, y, right, 262);
		} else {
			for (Component[] row : d.rows()) {
				g.text(font, row[0], x, y, DIM, true);
				g.text(font, row[1], x + 46, y, TEXT, true);
				y += 10;
			}
			y += 3;
			g.text(font, Component.translatable("realnightsky.device.tonight"), x, y, DIM, true);
			nightBar(g, x + 46, y + 1, 160, d.when().segments(), GOOD);
			y += 14;
			if (boxText != null) {
				textBox(g, boxText, x, y + 2, right, 262);
			}
		}
		String id = d.id();
		int bw = factsButton ? 90 : 104, tw = 50;
		if (d.when().altitude() > 0) {
			button(g, x, 268, bw, Component.translatable("realnightsky.journal.find"), () -> find(id));
		} else {
			// Below the horizon: the button says when it's next up instead.
			g.blitSprite(RenderPipelines.GUI_TEXTURED, BUTTON_OFF, x, 268, bw, 20);
			Component next = model.whenText(d.when());
			label(g, next, x + bw / 2, 274, bw - 6, 0xFFA0A0A0);
		}
		if (factsButton) {
			paneButton(g, x + bw + 2, tw, Pane.FACTS, "realnightsky.journal.facts");
		}
		button(g, right - 60, 268, 60, Component.translatable("realnightsky.device.back"), this::back);
	}

	private void drawCompanions(GuiGraphicsExtractor g, DeviceModel.Detail detail, int right, int top) {
		if (detail.companions().isEmpty()) {
			return;
		}
		boolean moons = SkyIds.kind(detail.id()) == SkyIds.Kind.PLANET;
		String heading = moons ? "realnightsky.journal.row_moons"
			: RealNightSkyConfig.get().atlasRevealAll ? "realnightsky.device.nearby_objects" : "realnightsky.device.still_to_find";
		g.text(font, Component.translatable(heading), 14, top + 5, DIM, true);
		for (int i = 0; i < detail.companions().size(); i++) {
			DeviceModel.Tile tile = detail.companions().get(i);
			int x = 14 + i * (right - 14) / 6, y = top + 16;
			Identifier sprite = RealNightSkyClient.id("object/" + tile.sprite());
			g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x + 3, y, 24, 24, tile.found() ? -1 : SILHOUETTE);
			label(g, tile.name(), x + 15, y + 24, 29, tile.found() ? TEXT : DIM);
			if (hover(x, y, x + 29, y + 34)) {
				tooltip = tile.name();
			}
		}
	}

	/**
	 * A scrolling text box from {@code top} to {@code bottom}: paragraphs split by blank lines, a faint inset behind,
	 * and a scroll bar on the right when it doesn't fit. The mouse wheel moves it.
	 */
	private void textBox(GuiGraphicsExtractor g, Component text, int x, int top, int right, int bottom) {
		rect(g, x - 3, top - 2, right - x + 9, bottom - top + 3, 0x30000000);
		List<FormattedCharSequence> lines = new ArrayList<>();
		for (String paragraph : text.getString().split("\n\n")) {
			if (!lines.isEmpty()) {
				lines.add(FormattedCharSequence.EMPTY);
			}
			lines.addAll(font.split(Component.literal(paragraph), right - x));
		}
		int visible = Math.max(1, (bottom - top) / 9);
		storyScrollMax = Math.max(0, lines.size() - visible);
		scroll = Math.max(0, Math.min(scroll, storyScrollMax));
		int y = top;
		for (int i = scroll; i < lines.size() && i < scroll + visible; i++) {
			g.text(font, lines.get(i), x, y, TEXT, true);
			y += 9;
		}
		if (storyScrollMax > 0) {
			int barH = bottom - top, knob = Math.max(8, barH * visible / lines.size());
			int ky = top + (barH - knob) * scroll / storyScrollMax;
			rect(g, right + 2, top, 2, barH, 0xFF1C2244);
			rect(g, right + 2, ky, 2, knob, DIM);
		}
	}

	/** The Facts toggle: lit while open; clicking it again goes back to the overview. */
	private void paneButton(GuiGraphicsExtractor g, int x, int w, Pane target, String key) {
		boolean on = pane == target;
		Component label = Component.translatable(key);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, on || hover(x, 268, x + w, 288) ? BUTTON_HOVER : BUTTON, x, 268, w, 20);
		g.text(font, label, x + (w - font.width(label)) / 2, 274, on ? 0xFFFFFFA0 : 0xFFFFFFFF, true);
		links.add(new Link(x, 268, x + w, 288, () -> {
			click();
			pane = on ? Pane.INFO : target;
			scroll = 0;
		}));
	}

	// ---------------------------------------------------------------- the log

	private void log(GuiGraphicsExtractor g) {
		screenBox(g, 12, 52, 456, 240);
		g.text(font, Component.translatable("realnightsky.journal.log"), 18, 56, TEXT, true);
		if (logCache == null) {
			logCache = model.log();
		}
		if (logCache.isEmpty()) {
			g.text(font, Component.translatable("realnightsky.journal.log_empty"), 18, 76, DIM, true);
			return;
		}
		// Lay out every night (header line, then rows of tiles), then show the part that fits, scrolled.
		int y = 70 - scroll * 20, perRow = 9;
		int contentBottom = 0;
		for (DeviceModel.LogNight night : logCache) {
			if (y >= 66 && y < 284) {
				g.text(font, night.header(), 18, y, DIM, true);
				g.text(font, night.right(), 462 - font.width(night.right()), y, 0xFF6F7690, true);
			}
			y += 12;
			for (int i = 0; i < night.finds().size(); i++) {
				int x = 18 + (i % perRow) * 50, ty = y + (i / perRow) * 52;
				if (ty >= 64 && ty + 50 <= 292) {
					DeviceModel.Tile t = night.finds().get(i);
					tileArt(g, t, x + 23, ty + 18);
					label(g, t.name(), x + 23, ty + 38, 48, TEXT);
					String id = t.id();
					links.add(new Link(x, ty, x + 46, ty + 50, () -> openDetail(id)));
				}
			}
			y += ((night.finds().size() + perRow - 1) / perRow) * 52 + 4;
			contentBottom = y + scroll * 20;
		}
		maxLogScroll = Math.max(0, (contentBottom - 280) / 20 + 1);
	}

	private int maxLogScroll;
	private int storyScrollMax;

	// ---------------------------------------------------------------- input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) { // 1 in 26.3 (SDL numbering), not 0
			double ax = (event.x() - originX) / factor, ay = (event.y() - originY) / factor;
			for (Link link : List.copyOf(links)) {
				if (ax >= link.x0() && ax < link.x1() && ay >= link.y0() && ay < link.y1()) {
					link.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (view == View.DETAIL) {
			scroll = Math.max(0, Math.min(storyScrollMax, scroll - (int) Math.signum(scrollY) * 2));
			return true;
		}
		if (view == View.CATEGORY || view == View.LOG || view == View.ACHIEVEMENTS) {
			scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
			if (view == View.LOG) {
				scroll = Math.min(scroll, maxLogScroll);
			}
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (RealNightSkyClient.journalKey().matches(event)) {
			onClose();
			return true;
		}
		if (event.key() == InputConstants.KEY_ESCAPE && view == View.DETAIL) {
			back();
			return true;
		}
		return super.keyPressed(event);
	}

	/** Dev screenshots: which views to show in turn. */
	public int devPages() {
		return 6 + DEV_DETAILS.length + DEV_FILTERS.length;
	}

	/** Dev screenshots of gallery tabs (Phase 16). */
	private static final DeviceModel.Filter[] DEV_FILTERS = {DeviceModel.Filter.CALDWELL, DeviceModel.Filter.GALAXIES, DeviceModel.Filter.MAJOR};

	/** Dev screenshots of object pages: which object, and which view (overview, Story, Facts). */
	private static final String[] DEV_DETAILS = {"planet:jupiter", "con:Lyr", "star:hip91262", "dso:m31", "dso:c46", "dso:c46", "dso:c99", "dso:ngc4762"};
	private static final Pane[] DEV_PANES = {Pane.INFO, Pane.INFO, Pane.INFO, Pane.INFO, Pane.INFO, Pane.FACTS, Pane.INFO, Pane.FACTS};

	public void devShow(int page) {
		switch (page) {
			case 0 -> show(View.TONIGHT);
			case 1, 2, 3, 4 -> openCategory(DeviceModel.Category.values()[page - 1]);
			case 5 -> show(View.LOG);
			default -> {
				int k = page - 6;
				if (k >= DEV_DETAILS.length) {
					DeviceModel.Filter f = DEV_FILTERS[k - DEV_DETAILS.length];
					FILTERS.put(f.category, f);
					openCategory(f.category);
					galleryCache = null;
				} else if (model.progress.has(DEV_DETAILS[k])) {
					backView = View.TONIGHT;
					detail = model.detail(DEV_DETAILS[k]);
					view = View.DETAIL;
					pane = DEV_PANES[k];
					scroll = 0;
				}
			}
		}
		if (page == 0 && !model.targets.isEmpty()) {
			selectedTarget = 0;
		}
	}
}
