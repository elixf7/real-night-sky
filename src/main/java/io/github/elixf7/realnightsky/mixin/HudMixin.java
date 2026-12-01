package io.github.elixf7.realnightsky.mixin;

import io.github.elixf7.realnightsky.config.RealNightSkyConfig;
import io.github.elixf7.realnightsky.hud.JournalHint;
import io.github.elixf7.realnightsky.hud.ScopeOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two small additions to vanilla's HUD:
 * <ul>
 *   <li>Swaps vanilla's spyglass overlay for Real Night Sky's clear one (Phase 7), unless the "Scope look" setting is
 *       Vanilla. Right when Minecraft is about to draw the spyglass frame, we draw the Real Night Sky frame.</li>
 *   <li>The Sky Journal hint (Phase 10): when you switch to a spyglass, vanilla shows its name above the hotbar for
 *       about two seconds; a gray "J Sky Journal" line rides just above it and fades with it. Nothing else is ever
 *       on screen (playtest, 2026-11-25).</li>
 * </ul>
 */
@Mixin(Hud.class)
public class HudMixin {
	@Shadow
	private int toolHighlightTimer;
	@Shadow
	private ItemStack lastToolHighlight;
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "extractSpyglassOverlay", at = @At("HEAD"), cancellable = true)
	private void realnightsky$clearScope(GuiGraphicsExtractor graphics, float scale, CallbackInfo ci) {
		ScopeOverlay.rememberScale(scale);
		if (RealNightSkyConfig.get().observatoryScope) {
			ScopeOverlay.extract(graphics, minecraft.font);
			ci.cancel();
		}
	}

	@Inject(method = "extractSelectedItemName", at = @At("TAIL"))
	private void realnightsky$journalHint(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		JournalHint.extract(graphics, minecraft, lastToolHighlight, toolHighlightTimer);
	}
}
