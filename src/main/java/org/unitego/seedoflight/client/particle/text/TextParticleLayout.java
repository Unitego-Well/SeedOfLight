package org.unitego.seedoflight.client.particle.text;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.unitego.seedoflight.client.visual.text.MaterialGlyph;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.List;

/// 排版保留每个可视码点的固定位置，空格计入逐字索引，换行只改变行位置。
@NullMarked
public record TextParticleLayout(List<Glyph> glyphs, int lineHeight, List<Integer> animatedGlyphs) {

	private static final int DEFAULT_TEXT_COLOR = -1;

	public static TextParticleLayout create(Font font, Component text, int outlineColor) {
		var characters = new ArrayList<CharacterData>();
		var widths = new ArrayList<Float>();
		widths.add(0F);
		text.getVisualOrderText().accept((index, style, codepoint) -> {
			if (codepoint == '\n') {
				widths.add(0F);
				return true;
			}

			int line = widths.size() - 1;
			FormattedCharSequence sequence = sink -> sink.accept(index, style, codepoint);
			float advance = font.getSplitter().stringWidth(sequence);
			characters.add(new CharacterData(index, ParticleTextStyle.outline(style, outlineColor), codepoint, line, widths.get(line), advance));
			widths.set(line, widths.get(line) + advance);
			return true;
		});
		var glyphs = new ArrayList<Glyph>();
		var animatedGlyphs = new ArrayList<Integer>();

		for (var character : characters) {
			float centerX = character.advance() / 2;
			float centerY = font.lineHeight / 2F;
			var meshes = createMeshes(font, character, centerX, centerY);
			float x = character.x() + centerX - widths.get(character.line()) / 2;
			float y = character.line() * font.lineHeight + centerY - widths.size() * font.lineHeight / 2F;
			double radius = meshes.stream().mapToDouble(Surface::radius).max().orElse(0);
			if (ParticleTextStyle.animated(character.style())) {
				animatedGlyphs.add(glyphs.size());
			}

			glyphs.add(new Glyph(x, y, radius, meshes, character.index(), character.style(),
					character.codepoint(), character.advance()));
		}

		return new TextParticleLayout(List.copyOf(glyphs), font.lineHeight, List.copyOf(animatedGlyphs));
	}

	private static List<Surface> createMeshes(Font font, CharacterData character, float centerX,
	                                                float centerY) {
		var meshes = new ArrayList<Surface>();
		FormattedCharSequence sequence = sink -> sink.accept(character.index(), character.style(), character.codepoint());
		var prepared = font.prepareText(sequence, 0, 0, DEFAULT_TEXT_COLOR, false, false, 0);
		prepared.visit(new Font.GlyphVisitor() {
			@Override
			public void acceptGlyph(TextRenderable.Styled glyph) {
				meshes.add(capture(glyph));
			}

			@Override
			public void acceptEffect(TextRenderable effect) {
				meshes.add(capture(effect));
			}

			private Surface capture(TextRenderable renderable) {
				return new Surface(MaterialGlyph.from(renderable), centerX, centerY);
			}
		});
		return List.copyOf(meshes);
	}

	public TextParticleLayout refreshAnimated(Font font) {
		if (animatedGlyphs.isEmpty()) {
			return this;
		}

		var refreshed = new ArrayList<>(glyphs);
		for (var index : animatedGlyphs) {
			var glyph = glyphs.get(index);
			var character = new CharacterData(glyph.sourceIndex(), glyph.style(), glyph.codepoint(), 0, 0, glyph.advance());
			var meshes = createMeshes(font, character, glyph.advance() / 2, lineHeight / 2F);
			double radius = meshes.stream().mapToDouble(Surface::radius).max().orElse(0);
			refreshed.set(index, new Glyph(glyph.x(), glyph.y(), radius, meshes, glyph.sourceIndex(),
					glyph.style(), glyph.codepoint(), glyph.advance()));
		}

		return new TextParticleLayout(List.copyOf(refreshed), lineHeight, animatedGlyphs);
	}

	public record Surface(MaterialGlyph glyph, float centerX, float centerY) {
		public double radius() {
			return Math.hypot(Math.max(Math.abs(glyph.left() - centerX), Math.abs(glyph.right() - centerX)),
					Math.max(Math.abs(glyph.top() - centerY), Math.abs(glyph.bottom() - centerY)));
		}
		public RenderType renderType() { return glyph.renderType(Font.DisplayMode.NORMAL, false); }
	}
	public record Glyph(float x, float y, double radius, List<Surface> meshes, int sourceIndex,
	                    Style style, int codepoint, float advance) {
	}

	private record CharacterData(int index, Style style, int codepoint, int line, float x, float advance) {
	}
}

