package org.unitego.seedoflight.mixin.pit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.client.pit.PitTerrainMask;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.GlProgram", remap = false)
abstract class PitSodiumProgramMixin {
	@SuppressWarnings("UnresolvedMixinReference")
	@WrapOperation(method = "bind", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL20C;glUseProgram(I)V"))
	private void seedOfLight$bindMask(int program, Operation<Void> original) {
		original.call(program);
		PitTerrainMask.bind(program);
	}
}
