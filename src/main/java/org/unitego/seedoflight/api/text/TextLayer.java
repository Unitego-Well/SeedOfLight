package org.unitego.seedoflight.api.text;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

import java.util.Objects;

public sealed interface TextLayer permits TextEffect, TextLayer.Outline, TextLayer.Shader {
	Codec<Outline> OUTLINE = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, 0xffffff).fieldOf("outline").forGetter(Outline::rgb),
			Codec.BOOL.optionalFieldOf("font_offset", false).forGetter(Outline::fontOffset)
	).apply(instance, Outline::new));
	Codec<Shader> SHADER = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("shader").forGetter(Shader::id),
			Codec.intRange(0, 15).optionalFieldOf("level", 0).forGetter(Shader::level),
			StringRepresentable.fromEnum(TextBlend::values).optionalFieldOf("blend", TextBlend.REPLACE).forGetter(Shader::blend),
			Codec.floatRange(0, 1).optionalFieldOf("strength", 1F).forGetter(Shader::strength)
	).apply(instance, Shader::new));
	Codec<TextLayer> CODEC = Codec.either(TextEffect.CODEC, Codec.either(OUTLINE, SHADER)).xmap(
			value -> value.map(effect -> effect, material -> material.map(outline -> outline, shader -> shader)),
			layer -> switch (layer) {
				case TextEffect effect -> Either.left(effect);
				case Outline outline -> Either.right(Either.left(outline));
				case Shader shader -> Either.right(Either.right(shader));
			});

	record Outline(int rgb, boolean fontOffset) implements TextLayer {
		public Outline(int rgb) { this(rgb, false); }
		public Outline { if (rgb < 0 || rgb > 0xffffff) throw new IllegalArgumentException("RGB 超出范围"); }
	}
	record Shader(Identifier id, int level, TextBlend blend, float strength) implements TextLayer {
		public Shader(Identifier id, int level) { this(id, level, TextBlend.REPLACE, 1F); }
		public Shader {
			Objects.requireNonNull(id);
			Objects.requireNonNull(blend);
			if (!(strength >= 0 && strength <= 1)) throw new IllegalArgumentException("强度范围为 0 至 1");
			if (level < 0 || level > 15) throw new IllegalArgumentException("材质等级超出范围");
		}
	}
}

