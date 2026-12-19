package org.unitego.seedoflight.client.particle.text;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Style;
import org.unitego.seedoflight.api.text.ITextEffectStyle;
import org.unitego.seedoflight.api.text.TextLayer;

public final class ParticleTextStyle {
	private ParticleTextStyle() {}
	public static Style outline(Style style, int argb) {
		if (argb == 0) return style;
		var access = ITextEffectStyle.of(style);
		var layers = access.lobecorp$effects();
		if (layers != null && (layers.isEmpty() || layers.stream().anyMatch(TextLayer.Outline.class::isInstance))) return style;
		var edge = new TextLayer.Outline(argb & 0xffffff);
		if (layers == null) return access.lobecorp$withEffects(List.of(edge));
		var combined = new ArrayList<>(layers);
		combined.add(edge);
		return access.lobecorp$withEffects(combined);
	}
	public static boolean animated(Style style) {
		return style.isObfuscated();
	}
}

