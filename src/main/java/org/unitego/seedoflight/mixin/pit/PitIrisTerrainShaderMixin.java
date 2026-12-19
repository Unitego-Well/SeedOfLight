package org.unitego.seedoflight.mixin.pit;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.client.pit.IPitTerrainMaskSupport;
import org.unitego.seedoflight.api.client.pit.PitTerrainShaders;

import java.util.Map;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.programs.SodiumPrograms", remap = false)
abstract class PitIrisTerrainShaderMixin implements IPitTerrainMaskSupport {
	@Unique
	private boolean seedOfLight$missingColorMask;

	@Override
	public boolean seedOfLight$supportsTerrainMask() {
		return !seedOfLight$missingColorMask;
	}

	@ModifyReturnValue(method = "transformShaders(Lnet/irisshaders/iris/shaderpack/programs/ProgramSource;"
			+ "Lnet/irisshaders/iris/gl/blending/AlphaTest;"
			+ "Lnet/irisshaders/iris/shaderpack/programs/ProgramSet;Z)Ljava/util/Map;",
			at = @At("RETURN"), require = 0)
	private <S extends Enum<S>> Map<S, String> seedOfLight$patchTerrain(Map<S, String> shaders,
			@Local(argsOnly = true) boolean shadow) {
		var patched = PitTerrainShaders.iris(shaders);
		if (!shadow && patched == shaders) seedOfLight$missingColorMask = true;
		return patched;
	}
}
