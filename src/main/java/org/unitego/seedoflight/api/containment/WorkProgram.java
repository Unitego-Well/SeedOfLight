package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record WorkProgram(int boxes, Map<Identifier, Double> preferences, List<Stage> stages,
                          int energyPerBox, int pointsPerBox, boolean enabled, WorkRisk risk) {
	public WorkProgram(int boxes, Map<Identifier, Double> preferences, List<Stage> stages,
	                   int energyPerBox, int pointsPerBox, boolean enabled) {
		this(boxes, preferences, stages, energyPerBox, pointsPerBox, enabled, WorkRisk.NONE);
	}
	public record Stage(Identifier id, long points, List<Identifier> blueprints) {
		public static final Codec<Stage> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Identifier.CODEC.fieldOf("id").forGetter(Stage::id),
				Codec.LONG.fieldOf("points").forGetter(Stage::points),
				Identifier.CODEC.listOf().optionalFieldOf("blueprints", List.of()).forGetter(Stage::blueprints)
		).apply(fields, Stage::new));

		public Stage {
			if (id == null || points < 0) throw new IllegalArgumentException("Invalid research stage: " + id);
			blueprints = List.copyOf(blueprints);
		}
	}

	public static final Codec<WorkProgram> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.INT.fieldOf("boxes").forGetter(WorkProgram::boxes),
			Codec.unboundedMap(Identifier.CODEC, Codec.DOUBLE).fieldOf("preferences").forGetter(WorkProgram::preferences),
			Stage.CODEC.listOf().optionalFieldOf("research_stages", List.of()).forGetter(WorkProgram::stages),
			Codec.INT.optionalFieldOf("energy_per_box", 1).forGetter(WorkProgram::energyPerBox),
			Codec.INT.optionalFieldOf("points_per_box", 1).forGetter(WorkProgram::pointsPerBox),
			Codec.BOOL.optionalFieldOf("enabled", true).forGetter(WorkProgram::enabled),
			WorkRisk.CODEC.optionalFieldOf("risk", WorkRisk.NONE).forGetter(WorkProgram::risk)
	).apply(fields, WorkProgram::new));

	public WorkProgram {
		Objects.requireNonNull(risk);
		preferences = Map.copyOf(preferences);
		stages = List.copyOf(stages);
		if (boxes < 1 || boxes > 4096 || energyPerBox < 0 || pointsPerBox < 0) {
			throw new IllegalArgumentException("Invalid work yield");
		}
		if (preferences.isEmpty() || preferences.values().stream().anyMatch(value -> !(value >= 0 && value <= 1))) {
			throw new IllegalArgumentException("Expected work probabilities between zero and one");
		}
		var ids = new HashSet<Identifier>();
		for (var stage : stages) {
			if (!ids.add(stage.id())) throw new IllegalArgumentException("Duplicate research stage: " + stage.id());
		}
	}
}
