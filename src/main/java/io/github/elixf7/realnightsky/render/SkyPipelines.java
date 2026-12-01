package io.github.elixf7.realnightsky.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import io.github.elixf7.realnightsky.RealNightSkyClient;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * The render pipelines Real Night Sky draws with.
 * Plain idea: a pipeline is a recipe telling the GPU how to draw something (which shader, what each vertex holds,
 * how colors blend). We register ours once at startup.
 */
public final class SkyPipelines {
	/**
	 * Soft textured sprites on the sky sphere (stars, markers). Each vertex has position, texture coordinate, and color.
	 * Additive blending, like vanilla stars and the sun. Textured on purpose: Complementary's "custom sky" path
	 * (gbuffers_skytextured) samples a texture times the vertex color.
	 */
	public static final RenderPipeline SKY_SPRITES = RenderPipelines.register(
		RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
			.withLocation(RealNightSkyClient.id("pipeline/sky_sprites"))
			.withVertexShader("core/position_tex_color")
			.withFragmentShader("core/position_tex_color")
			.withColorTargetState(new ColorTargetState(BlendFunction.OVERLAY))
			.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withCull(false)
			.build()
	);

	private SkyPipelines() {}

	/** Forces class loading, so the pipeline is registered during client init. */
	public static void init() {}
}
