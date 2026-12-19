package org.unitego.seedoflight.client.visual.text;

import net.minecraft.world.phys.Vec3;

public record GlyphFrame(Vec3 rotation, Vec3 scale, float ageTicks, float entranceTicks, float opacity, float highlight, boolean damageFlash, float progress) {
	public static final Vec3 UNIT = new Vec3(1, 1, 1);
	public static final GlyphFrame STILL = new GlyphFrame(Vec3.ZERO, UNIT, 0, 0, 1, 0);
	public GlyphFrame(Vec3 rotation, Vec3 scale, float ageTicks, float entranceTicks, float opacity, float highlight) {
		this(rotation, scale, ageTicks, entranceTicks, opacity, highlight, false, 0);
	}
	public static GlyphFrame damage(float age, float opacity) { return new GlyphFrame(Vec3.ZERO, UNIT, age, 0, opacity, 0, true, 0); }
	public static GlyphFrame progress(float progress, float opacity) { return new GlyphFrame(Vec3.ZERO, UNIT, 0, 0, opacity, 0, false, progress); }
}

