package org.unitego.seedoflight.api.text;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum TextEffect implements StringRepresentable, TextLayer {
	GRADIENT("gradient"), SHINE("shine"), WAVE("wave"), MASK("mask");

	public static final Codec<TextEffect> CODEC = StringRepresentable.fromEnum(TextEffect::values);
	private final String key;

	TextEffect(String key) {
		this.key = key;
	}

	@Override
	public String getSerializedName() {
		return key;
	}

	@Deprecated(forRemoval = false)
	public float offset(int position, double seconds) {
		return this == WAVE ? (float) Math.sin(position * 0.65 - seconds * 5) * 1.5F : 0;
	}

	@Deprecated(forRemoval = false)
	public int color(int base, int position, double seconds) {
		if (this != GRADIENT && this != SHINE) return base;
		double phase = this == SHINE ? Math.pow(Math.max(0, Math.cos(position * 0.36 - seconds * 4)), 8)
				: (1 + Math.sin(position * 0.35)) * 0.35;
		int target = this == SHINE ? 0xffffff : 0x82baff;
		int result = base & 0xff000000;
		for (int shift = 0; shift <= 16; shift += 8) {
			int from = base >>> shift & 255;
			result |= Math.round((float) (from + ((target >>> shift & 255) - from) * phase)) << shift;
		}
		return result;
	}
}

