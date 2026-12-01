package io.github.elixf7.realnightsky.mixin;

import io.github.elixf7.realnightsky.hud.SkyAdvancements;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.multiplayer.ClientAdvancements;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AdvancementsScreen.class)
public class AdvancementsScreenMixin {
	@Shadow @Final private ClientAdvancements advancements;

	@Inject(method = "onAdvancementsUpdated", at = @At("HEAD"))
	private void realnightsky$includeLocalTree(CallbackInfo ci) {
		SkyAdvancements.sync(advancements);
	}
}
