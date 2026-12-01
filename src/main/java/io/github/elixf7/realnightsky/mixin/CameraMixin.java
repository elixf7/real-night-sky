package io.github.elixf7.realnightsky.mixin;

import io.github.elixf7.realnightsky.Spyglass;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Scroll zoom (Phase 7, D2). Plain idea: vanilla's spyglass narrows the field of view to 1/10; we narrow it further
 * by the scroll-zoom factor. Vanilla clamps its own zoom modifier at 0.1, so the extra zoom is applied to the final
 * field of view instead.
 */
@Mixin(Camera.class)
public class CameraMixin {
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void realnightsky$scrollZoom(float partialTicks, CallbackInfoReturnable<Float> cir) {
		float extra = Spyglass.extraZoom(Minecraft.getInstance());
		if (extra != 1.0F) {
			cir.setReturnValue(cir.getReturnValue() / extra);
		}
	}
}
