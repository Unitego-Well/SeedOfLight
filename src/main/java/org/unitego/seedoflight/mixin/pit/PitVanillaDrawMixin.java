package org.unitego.seedoflight.mixin.pit;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unitego.seedoflight.api.client.pit.PitTerrainMask;

import java.util.Collection;

@Mixin(targets = "com.mojang.blaze3d.opengl.GlCommandEncoder")
abstract class PitVanillaDrawMixin {
	@Inject(method = "trySetup", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/opengl/GlCommandEncoder;applyPipelineState(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V",
			shift = At.Shift.AFTER))
	private void seedOfLight$bindTerrainMask(@Coerce Object renderPass, Collection<String> dynamicUniforms,
	                                     CallbackInfoReturnable<Boolean> callback, @Local RenderPipeline pipeline,
	                                     @Local GlProgram program) {
		var shader = pipeline.getFragmentShader();
		if (shader.getNamespace().equals("minecraft") && shader.getPath().equals("core/terrain")) {
			PitTerrainMask.bind(program.getProgramId());
		}
	}
}
