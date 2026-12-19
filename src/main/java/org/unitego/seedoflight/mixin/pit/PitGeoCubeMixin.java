package org.unitego.seedoflight.mixin.pit;

import com.geckolib.cache.model.cuboid.GeoCube;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unitego.seedoflight.api.client.pit.PitModelBuffer;

import java.util.ArrayList;

@Pseudo
@Mixin(GeoCube.class)
abstract class PitGeoCubeMixin {
	@Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
			target = "Lcom/geckolib/cache/model/cuboid/GeoCube;translateAwayFromPivotPoint(Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
	private void seedOfLight$buildBoreWalls(PoseStack poses, VertexConsumer output, int light, int overlay,
	                                     int color, CallbackInfo callback) {
		if (!(output instanceof PitModelBuffer clipped)) {
			return;
		}
		var quads = ((GeoCube) (Object) this).quads();
		if (quads == null || quads.length != 6) {
			return;
		}
		var corners = new ArrayList<Vec3>(24);
		for (var quad : quads) {
			if (quad == null || quad.vertices().length != 4) {
				return;
			}
			for (var vertex : quad.vertices()) {
				corners.add(new Vec3(poses.last().pose().transformPosition(vertex.posX(), vertex.posY(), vertex.posZ(), new Vector3f())));
			}
		}
		clipped.closedCube(corners);
	}
}
