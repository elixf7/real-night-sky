package io.github.elixf7.realnightsky.mixin;

import io.github.elixf7.realnightsky.Constellations;
import io.github.elixf7.realnightsky.Spyglass;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Left-clicks for the sky.
 * <ul>
 *   <li>Phase 6: whenever Minecraft starts an attack (a left-click), we first check whether the player is pointing a
 *   spyglass at open sky; if so we name the nearest constellation (and a double-click opens its card, Phase 7).
 *   Vanilla then carries on exactly as usual.</li>
 *   <li>Phase 7: while looking through a spyglass, vanilla throws left-clicks away (it drains them in
 *   {@code handleKeybinds} without attacking). We take them first and use them to pick a star.</li>
 * </ul>
 */
@Mixin(Minecraft.class)
public class MinecraftMixin {
	@Inject(method = "startAttack", at = @At("HEAD"))
	private void realnightsky$nameConstellation(CallbackInfoReturnable<Boolean> cir) {
		Constellations.onAttack((Minecraft) (Object) this);
	}

	/** Toggle zoom: while toggled, vanilla sees the use key as held, so the spyglass stays up (Phase 8). */
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
	private boolean realnightsky$toggleZoom(KeyMapping key, Operation<Boolean> original) {
		Minecraft minecraft = (Minecraft) (Object) this;
		if (key == minecraft.options.keyUse && Spyglass.holdUseKey(minecraft)) {
			return true;
		}
		if (key == minecraft.options.keyUse && Spyglass.suppressUseKey()) {
			return false;
		}
		return original.call(key);
	}

	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void realnightsky$scopedClicks(CallbackInfo ci) {
		Minecraft minecraft = (Minecraft) (Object) this;
		Spyglass.onKeybinds(minecraft);
		LocalPlayer player = minecraft.player;
		if (player != null && player.isScoping() && minecraft.gui.screen() == null) {
			while (minecraft.options.keyAttack.consumeClick()) {
				Spyglass.onScopedClick(minecraft);
			}
		}
	}
}
