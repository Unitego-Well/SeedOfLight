package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record ResearchBlueprint(Identifier species, Identifier output, long energy, List<Material> ingredients,
                                Optional<Identifier> stage, boolean enabled) {
	public record Material(Identifier item, int count) {
		public static final Codec<Material> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Identifier.CODEC.fieldOf("item").forGetter(Material::item),
				Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(Material::count)
		).apply(fields, Material::new));

		public Material {
			Objects.requireNonNull(item);
			if (count < 1) throw new IllegalArgumentException("Invalid material count: " + count);
		}
	}

	public static final Codec<ResearchBlueprint> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Identifier.CODEC.fieldOf("abnormality").forGetter(ResearchBlueprint::species),
			Identifier.CODEC.fieldOf("output").forGetter(ResearchBlueprint::output),
			Codec.LONG.fieldOf("energy").forGetter(ResearchBlueprint::energy),
			Material.CODEC.listOf().fieldOf("ingredients").forGetter(ResearchBlueprint::ingredients),
			Identifier.CODEC.optionalFieldOf("stage").forGetter(ResearchBlueprint::stage),
			Codec.BOOL.optionalFieldOf("enabled", true).forGetter(ResearchBlueprint::enabled)
	).apply(fields, ResearchBlueprint::new));

	public ResearchBlueprint {
		Objects.requireNonNull(species);
		Objects.requireNonNull(output);
		Objects.requireNonNull(stage);
		ingredients = List.copyOf(ingredients);
		if (energy <= 0) throw new IllegalArgumentException("Invalid research cost for " + output);
	}
}
