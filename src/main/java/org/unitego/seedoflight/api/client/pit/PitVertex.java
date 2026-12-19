package org.unitego.seedoflight.api.client.pit;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

record PitVertex(Vec3 position, int color, float u, float v, int overlay, int light, Vec3 normal) {
	public static PitVertex interpolate(PitVertex before, PitVertex after, double amount) {
		float mix = (float) amount;
		int light = Mth.lerpInt(mix, before.light & 65535, after.light & 65535)
				| Mth.lerpInt(mix, before.light >>> 16, after.light >>> 16) << 16;
		return new PitVertex(before.position.lerp(after.position, amount), ARGB.srgbLerp(mix, before.color, after.color),
				Mth.lerp(mix, before.u, after.u), Mth.lerp(mix, before.v, after.v), before.overlay, light,
				before.normal.lerp(after.normal, amount));
	}

	public void write(VertexConsumer output) {
		output.addVertex((float) position.x, (float) position.y, (float) position.z,
				color, u, v, overlay, light, (float) normal.x, (float) normal.y, (float) normal.z);
	}
}
