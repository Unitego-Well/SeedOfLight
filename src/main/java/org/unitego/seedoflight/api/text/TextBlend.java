package org.unitego.seedoflight.api.text;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

public enum TextBlend implements StringRepresentable {
	NORMAL, REPLACE, ADD, MULTIPLY, SCREEN, OVERLAY;

	@Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
}

