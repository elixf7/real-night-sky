package io.github.elixf7.realnightsky.mixin;

import io.github.elixf7.realnightsky.Spyglass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Scroll zoom (Phase 7, D2): while looking through the spyglass, the mouse wheel zooms instead of switching hotbar
 * slots, and the mouse turns slower as you zoom in, so aiming feels the same at every step.
 */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void realnightsky$scrollZoom(long handle, double xoffset, double yoffset, CallbackInfo ci) {
		if (handle != 0L && handle == minecraft.getWindow().handle() && minecraft.gui.screen() == null && minecraft.gui.overlay() == null) {
			double amount = minecraft.options.discreteMouseScroll().get() ? Math.signum(yoffset) : yoffset;
			if (amount != 0.0 && Spyglass.onScroll(minecraft, amount * minecraft.options.mouseWheelSensitivity().get())) {
				ci.cancel();
			}
		}
	}

	/**
	 * Slower turning at higher zoom; and while the view swings onto a newly locked object, tiny jitter is held back
	 * until the mouse really moves (turn() takes degrees / 0.15).
	 */
	@ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 0)
	private double realnightsky$slowerTurnX(double x) {
		return Spyglass.mouseTurn(minecraft, x / Spyglass.currentExtraZoom() * 0.15) / 0.15;
	}

	@ModifyArg(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), index = 1)
	private double realnightsky$slowerTurnY(double y) {
		return Spyglass.mouseTurn(minecraft, y / Spyglass.currentExtraZoom() * 0.15) / 0.15;
	}

	/** Lock-on: after the mouse has turned the view each frame, turn it along with the sky. */
	@Inject(method = "turnPlayer", at = @At("TAIL"))
	private void realnightsky$follow(double mousea, CallbackInfo ci) {
		Spyglass.applyFollow(minecraft);
	}
}
