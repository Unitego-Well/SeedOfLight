package org.unitego.seedoflight.mixin.pit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.client.pit.PitRendering;

@Mixin(EntityRenderDispatcher.class)
abstract class PitEntityDispatcherMixin {
	@WrapOperation(method = "submit", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
	private void seedOfLight$prepareBores(EntityRenderer<?, ?> renderer, EntityRenderState state, PoseStack poses,
	                                   SubmitNodeCollector collector, CameraRenderState camera, Operation<Void> original) {
		if (state.getRenderData(PitRendering.ENTITY_BORES) != null) {
			PitRendering.prepareEntity(state, new Vec3(poses.last().pose().getTranslation(new Vector3f())));
		}
		original.call(renderer, state, poses, collector, camera);
	}
}
