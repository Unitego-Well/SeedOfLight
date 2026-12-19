package org.unitego.seedoflight.mixin.pit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.client.pit.PitModelBuffer;
import org.unitego.seedoflight.api.client.pit.PitRendering;

@Mixin(ModelFeatureRenderer.class)
abstract class PitModelFeatureMixin {
	@WrapOperation(method = "renderModel", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
	private void seedOfLight$cutModel(Model<?> model, PoseStack poses, VertexConsumer output, int light, int overlay,
	                               int color, Operation<Void> original, @Local(argsOnly = true) SubmitNodeStorage.ModelSubmit<?> submit) {
		original.call(model, poses, seedOfLight$cutBuffer(output, submit, true), light, overlay, color);
	}

	@WrapOperation(method = "renderModel", at = {
			@At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
			@At(value = "INVOKE", ordinal = 2, target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V")})
	private void seedOfLight$cutOverlay(Model<?> model, PoseStack poses, VertexConsumer output, int light, int overlay,
	                                 int color, Operation<Void> original, @Local(argsOnly = true) SubmitNodeStorage.ModelSubmit<?> submit) {
		original.call(model, poses, seedOfLight$cutBuffer(output, submit, false), light, overlay, color);
	}

	@Unique
	private static VertexConsumer seedOfLight$cutBuffer(VertexConsumer output, SubmitNodeStorage.ModelSubmit<?> submit, boolean walls) {
		if (submit.state() instanceof EntityRenderState state) {
			var cuts = state.getRenderData(PitRendering.ENTITY_BORES);
			if (cuts != null && cuts.hasBores()) {
				return new PitModelBuffer(output, cuts, walls);
			}
		}
		return output;
	}
}
