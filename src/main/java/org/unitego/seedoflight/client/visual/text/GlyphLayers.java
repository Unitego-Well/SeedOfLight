package org.unitego.seedoflight.client.visual.text;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.Style;
import org.unitego.seedoflight.api.text.TextEffect;
import org.unitego.seedoflight.api.text.TextLayer;

public final class GlyphLayers {
	private GlyphLayers() {}
	@FunctionalInterface public interface Ink { TextRenderable.Styled create(float left, float top, int color, int shadow); }
	public static TextRenderable.Styled prepare(List<TextLayer> layers, Style style, BakedGlyph glyph, float left, float top, int color, int shadow,
			int position, boolean nativeOutline, boolean outlinePass, Ink ink, Supplier<EffectGlyph> white) {
		var body = ink.create(left, top, color, shadow);
		if (body == null) return null;
		TextRenderable surface = body;
		if (layers.contains(TextEffect.MASK)) {
			float width = glyph.info().getAdvance(style.isBold());
			surface = white.get().createEffect(left, top, left + width, top + 8, 0, color, 0, 0);
		}
		var program = GlyphProgram.of(layers, !nativeOutline, outlinePass);
		float radius = 1;
		for (var layer : layers) if (layer instanceof TextLayer.Outline edge) radius = edge.fontOffset() ? glyph.info().getShadowOffset() : 1;
		return new MaterialGlyph(surface, style, program, position, program.outline() < 0 ? 0 : radius);
	}
	public static TextRenderable decoration(TextRenderable line, Style style, List<TextLayer> layers, int position) {
		return new MaterialGlyph(line, style, GlyphProgram.of(layers, false, false), position, 0);
	}
}

