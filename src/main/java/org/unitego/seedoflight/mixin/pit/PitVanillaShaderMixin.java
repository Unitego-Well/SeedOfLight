package org.unitego.seedoflight.mixin.pit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.shaders.ShaderSource;
import com.mojang.blaze3d.shaders.ShaderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.client.pit.PitTerrainShaders;

@Mixin(targets = "com.mojang.blaze3d.opengl.GlDevice")
abstract class PitVanillaShaderMixin {
	@WrapOperation(method = "compileShader", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/shaders/ShaderSource;get(Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/shaders/ShaderType;)Ljava/lang/String;"))
	private String seedOfLight$patchTerrain(ShaderSource source, Identifier id, ShaderType type, Operation<String> original) {
		String shader = original.call(source, id, type);
		if (id.getNamespace().equals("minecraft") && id.getPath().equals("core/terrain") && PitTerrainShaders.supports(shader)) {
			return type == ShaderType.VERTEX ? PitTerrainShaders.vertex(shader, "Position + (ChunkPosition - CameraBlockPos) + CameraOffset")
					: PitTerrainShaders.fragment(shader);
		}
		return shader;
	}
}
