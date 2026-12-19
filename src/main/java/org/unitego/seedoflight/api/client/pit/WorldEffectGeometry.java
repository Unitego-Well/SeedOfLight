package org.unitego.seedoflight.api.client.pit;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

final class WorldEffectGeometry {
	private static final RenderType SOLID = type("pit_wall", CompareOp.LESS_THAN_OR_EQUAL);
	private static final RenderType SOLID_REVERSE = type("pit_wall_reverse", CompareOp.GREATER_THAN_OR_EQUAL);

	private WorldEffectGeometry() {}

	private static RenderType type(String name, CompareOp depth) {
		var pipeline = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
				.withLocation(Identifier.parse("seed_of_light:pipeline/" + name))
				.withVertexShader("core/position_color").withFragmentShader("core/position_color")
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
				.withDepthStencilState(new DepthStencilState(depth, true))
				.withCull(false).build();
		return RenderType.create("seed_of_light_" + name, RenderSetup.builder(pipeline).createRenderSetup());
	}

	static void draw(@Nullable Matrix4fc view, boolean reverse, Consumer<VertexConsumer> geometry) {
		PitIris.nativeDraw(() -> {
			var stack = RenderSystem.getModelViewStack();
			stack.pushMatrix();
			try {
				if (view != null) stack.mul(view);
				var builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
				geometry.accept(builder);
				var mesh = builder.build();
				if (mesh != null) (reverse ? SOLID_REVERSE : SOLID).draw(mesh);
			} finally {
				stack.popMatrix();
			}
		});
	}

	static void vertex(VertexConsumer output, Vec3 point, int color) {
		output.addVertex((float) point.x, (float) point.y, (float) point.z).setColor(color);
	}
}
