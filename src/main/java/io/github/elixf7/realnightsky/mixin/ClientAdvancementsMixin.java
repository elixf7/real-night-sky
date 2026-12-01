package io.github.elixf7.realnightsky.mixin;

import io.github.elixf7.realnightsky.hud.SkyAdvancements;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.multiplayer.ClientAdvancements;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientAdvancements.class)
public class ClientAdvancementsMixin {
	@Inject(method = "setSelectedTab", at = @At("HEAD"), cancellable = true)
	private void realnightsky$keepLocalTabOnClient(@Nullable AdvancementHolder tab, boolean tellServer, CallbackInfo ci) {
		if (tellServer && tab != null && SkyAdvancements.isLocal(tab)) {
			((ClientAdvancements) (Object) this).setSelectedTab(tab, false);
			ci.cancel();
		}
	}
}
