package io.github.elixf7.realnightsky.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import io.github.elixf7.realnightsky.compat.iris.IrisCompat;
import io.github.elixf7.realnightsky.render.SkyPerf;
import io.github.elixf7.realnightsky.render.SkySpriteRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks into Minecraft's sky drawing.
 * Plain idea: right when Minecraft is about to draw its random stars, we draw our sky instead (or as well).
 * We turn the stars ourselves (astro.SkyOrientation), locked to Minecraft's sun angle.
 */
@Mixin(SkyRenderer.class)
public class SkyRendererMixin {
	/** Before vanilla opens the sky render pass: the only safe moment to upload anything to the GPU. */
	@Inject(method = "render", at = @At("HEAD"))
	private void realnightsky$prepare(GpuBufferSlice skyFog, SkyRenderState state, CallbackInfo ci) {
		if (SkyPerf.ENABLED) {
			SkyPerf.frame();
			SkyPerf.begin();
		}
		// Only where vanilla draws a sun, moon and stars. The End has its own sky (vanilla returns before the stars, and
		// leaves the sun angle and star brightness in the state stale), so there is nothing to get ready there.
		if (RealNightSkyClient.skyMode.drawSkywatch() && state.skybox == DimensionType.Skybox.OVERWORLD) {
			SkySpriteRenderer.prepare(state.sunAngle, state.starBrightness, state.moonPhase.index());
		}
		if (SkyPerf.ENABLED) {
			SkyPerf.endPrepare();
		}
	}

	@Inject(method = "renderStars", at = @At("HEAD"), cancellable = true)
	private void realnightsky$renderStars(RenderPass renderPass, float starBrightness, PoseStack poseStack, CallbackInfo ci) {
		RealNightSkyClient.SkyMode mode = RealNightSkyClient.skyMode;
		if (SkyPerf.ENABLED) {
			SkyPerf.begin();
		}
		if (mode.drawSkywatch()) {
			IrisCompat.runWithPhase(() -> SkySpriteRenderer.draw(renderPass, poseStack, starBrightness, mode.debug()));
		}
		if (SkyPerf.ENABLED) {
			SkyPerf.endDraw();
		}
		if (!mode.drawVanilla()) {
			ci.cancel();
		}
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void realnightsky$close(CallbackInfo ci) {
		SkySpriteRenderer.close();
	}
}
