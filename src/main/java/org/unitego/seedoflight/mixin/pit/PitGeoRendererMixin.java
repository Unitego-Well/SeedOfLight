package org.unitego.seedoflight.mixin.pit;

import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.client.pit.PitModelBuffer;
import org.unitego.seedoflight.api.client.pit.PitRendering;

@Pseudo
@Mixin(GeoRenderer.class)
public interface PitGeoRendererMixin {
	@WrapOperation(method = "submitRenderTasks", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/SubmitNodeCollector$CustomGeometryRenderer;)V"))
	private void seedOfLight$clipGeoModel(OrderedSubmitNodeCollector collector, PoseStack poses, RenderType renderType,
	                                   SubmitNodeCollector.CustomGeometryRenderer geometry, Operation<Void> original,
	                                   @Local(argsOnly = true) RenderPassInfo<?> pass) {
		if (pass.renderState() instanceof EntityRenderState state) {
			var cuts = state.getRenderData(PitRendering.ENTITY_BORES);
			if (cuts != null && cuts.hasBores()) {
				SubmitNodeCollector.CustomGeometryRenderer clipped =
						(pose, output) -> geometry.render(pose, new PitModelBuffer(output, cuts, true));
				original.call(collector, poses, renderType, clipped);
				return;
			}
		}
		original.call(collector, poses, renderType, geometry);
	}
}
