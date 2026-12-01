package io.github.elixf7.realnightsky.hud;

import io.github.elixf7.realnightsky.Journal;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.learn.SkyAchievement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/** Supplies locally earned observations to Minecraft's native Advancements screen. */
public final class SkyAdvancements {
	private static final Identifier ROOT = RealNightSkyClient.id("observing/root");
	private static final String CRITERION = "observed";
	private static final AdvancementRequirements REQUIREMENTS = AdvancementRequirements.allOf(List.of(CRITERION));

	private SkyAdvancements() {}

	static void open(Minecraft minecraft, Screen from) {
		var connection = minecraft.getConnection();
		if (connection != null) {
			var advancements = connection.getAdvancements();
			minecraft.gui.setScreen(new AdvancementsScreen(advancements, from));
			advancements.setSelectedTab(advancements.get(ROOT), false);
		}
	}

	public static boolean isLocal(AdvancementHolder holder) {
		return holder.id().getNamespace().equals(ROOT.getNamespace()) && holder.id().getPath().startsWith("observing/");
	}

	public static void sync(ClientAdvancements advancements) {
		var progress = Journal.progress();
		if (!RealNightSkyConfig.get().achievementsEnabled) {
			removeTree(advancements);
			return;
		}
		var badges = SkyAchievement.displayed(progress);
		boolean changed = advancements.get(ROOT) == null;
		for (var badge : SkyAchievement.values()) {
			var holder = advancements.get(id(badge));
			boolean complete = progress.unlocked(badge.id);
			if (holder == null) {
				changed |= badge.active() || complete;
			} else {
				var current = advancements.progress().get(holder);
				changed |= !badge.active() && !complete || current == null || current.isDone() != complete;
			}
		}
		if (changed) {
			removeTree(advancements);
			addTree(advancements, badges);
		}
	}

	private static void removeTree(ClientAdvancements advancements) {
		if (advancements.get(ROOT) != null) {
			advancements.tree().remove(Set.of(ROOT));
		}
		advancements.progress().keySet().removeIf(SkyAdvancements::isLocal);
	}

	private static void addTree(ClientAdvancements advancements, List<SkyAchievement> badges) {
		var progress = Journal.progress();
		var root = new DisplayInfo(new ItemStackTemplate(Items.SPYGLASS), Component.translatable("realnightsky.achievement.root.title"),
			Component.translatable("realnightsky.achievement.root.description"),
			Optional.of(new ClientAsset.ResourceTexture(Identifier.withDefaultNamespace("block/deepslate"))),
			AdvancementType.TASK, false, false, false);
		List<AdvancementHolder> nodes = new ArrayList<>();
		nodes.add(holder(ROOT, null, root));
		Identifier parent = ROOT;
		Identifier fork = ROOT;
		int legacy = 0;
		for (SkyAchievement achievement : badges) {
			if (achievement.active() ? achievement.step == 1 : legacy++ % 4 == 0) {
				parent = ROOT;
			}
			boolean unlocked = progress.unlocked(achievement.id);
			var model = DataComponentPatch.builder()
				.set(DataComponents.ITEM_MODEL, RealNightSkyClient.id(achievement.sprite(unlocked))).build();
			var icon = new ItemStackTemplate(Items.PAPER, model);
			var title = unlocked ? Component.translatable(achievement.titleKey()).withColor(achievement.tier.color & 0xFFFFFF)
				: Component.translatable(SkyAchievement.SECRET);
			var description = unlocked ? Component.translatable(achievement.descriptionKey()).withColor(0xD9D5C9) : Component.empty();
			var type = !unlocked ? AdvancementType.TASK : switch (achievement.tier) {
				case RARE -> AdvancementType.TASK;
				case EPIC -> AdvancementType.GOAL;
				case LEGENDARY -> AdvancementType.CHALLENGE;
			};
			var display = new DisplayInfo(icon, title, description, Optional.empty(), type, false, false, false);
			if (achievement.active() && achievement.step == 4) parent = fork;
			nodes.add(holder(id(achievement), parent, display));
			if (achievement.active() && achievement.step == 2) fork = id(achievement);
			parent = id(achievement);
		}
		var tree = advancements.tree();
		tree.addAll(nodes);
		tree.get(ROOT).setLocation(0, 4.5F);
		updateProgress(advancements, ROOT, true);
		legacy = 0;
		for (SkyAchievement achievement : badges) {
			var id = id(achievement);
			if (achievement.active()) {
				float x = Math.min(achievement.step, 3) * 1.75F;
				float offset = achievement.step == 3 ? -0.7F : achievement.step == 4 ? 0.7F : 0;
				tree.get(id).setLocation(x, achievement.branch * 3F + offset);
			} else {
				tree.get(id).setLocation((legacy % 4 + 1) * 1.75F, legacy / 4 * 1.5F + 12F);
				legacy++;
			}
			updateProgress(advancements, id, progress.unlocked(achievement.id));
		}
	}

	private static AdvancementHolder holder(Identifier id, @Nullable Identifier parent, DisplayInfo display) {
		return new AdvancementHolder(id, new Advancement(Optional.ofNullable(parent), Optional.of(display),
			AdvancementRewards.EMPTY, Map.of(), REQUIREMENTS, false));
	}

	private static Identifier id(SkyAchievement achievement) {
		return RealNightSkyClient.id("observing/" + achievement.id);
	}

	private static void updateProgress(ClientAdvancements advancements, Identifier id, boolean complete) {
		var progress = new AdvancementProgress();
		progress.update(REQUIREMENTS);
		if (complete) {
			progress.grantProgress(CRITERION);
		}
		advancements.progress().put(advancements.get(id), progress);
	}
}
