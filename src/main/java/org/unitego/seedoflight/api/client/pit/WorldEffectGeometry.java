package org.unitego.seedoflight.api.client.pit;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

final class WorldEffectGeometry {
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(Identifier.parse("seed_of_light:pipeline/pit_wall"))
			.withVertexShader("core/position_color").withFragmentShader("core/position_color")
			.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
			.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true))
			.withCull(false).build();
	private static final RenderType SOLID = RenderType.create("seed_of_light_pit_wall",
			RenderSetup.builder(PIPELINE).createRenderSetup());

	private WorldEffectGeometry() {}

	static void draw(Consumer<VertexConsumer> geometry) {
		var builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
		geometry.accept(builder);
		var mesh = builder.build();
		if (mesh != null) SOLID.draw(mesh);
	}

	static void vertex(VertexConsumer output, Vec3 point, int color) {
		output.addVertex((float) point.x, (float) point.y, (float) point.z).setColor(color);
	}
}
