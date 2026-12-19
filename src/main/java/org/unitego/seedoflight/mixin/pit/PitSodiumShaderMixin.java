package org.unitego.seedoflight.mixin.pit;

import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.unitego.seedoflight.api.client.pit.PitTerrainShaders;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
abstract class PitSodiumShaderMixin {
	@Inject(method = "getShaderSource", at = @At("RETURN"), cancellable = true)
	private static void seedOfLight$patchTerrain(Identifier id, CallbackInfoReturnable<String> callback) {
		if (!id.getNamespace().equals("sodium")) {
			return;
		}
		String source = callback.getReturnValue();
		switch (id.getPath()) {
			case "blocks/block_layer_opaque.vsh" -> callback.setReturnValue(PitTerrainShaders.vertex(source,
					"_vert_position + u_RegionOffset + _get_draw_translation(_draw_id)"));
			case "blocks/block_layer_opaque.fsh" -> callback.setReturnValue(PitTerrainShaders.fragment(source));
			default -> { }
		}
	}
}
