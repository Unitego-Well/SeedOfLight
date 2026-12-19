package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record ToolProgram(Mode mode, int duration, float heal, Optional<Identifier> effect,
                          List<WorkProgram.Stage> stages, boolean enabled, WorkRisk risk) {
	public ToolProgram(Mode mode, int duration, float heal, Optional<Identifier> effect,
	                   List<WorkProgram.Stage> stages, boolean enabled) {
		this(mode, duration, heal, effect, stages, enabled, WorkRisk.NONE);
	}

	public enum Mode implements StringRepresentable {
		INSTANT, CHANNELLED, BORROWED;
		@Override public String getSerializedName() { return name(); }
	}

	public static final Codec<ToolProgram> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			StringRepresentable.fromEnum(Mode::values).fieldOf("mode").forGetter(ToolProgram::mode),
			Codec.INT.fieldOf("duration_ticks").forGetter(ToolProgram::duration),
			Codec.FLOAT.optionalFieldOf("heal", 0F).forGetter(ToolProgram::heal),
			Identifier.CODEC.optionalFieldOf("effect").forGetter(ToolProgram::effect),
			WorkProgram.Stage.CODEC.listOf().optionalFieldOf("research_stages", List.of()).forGetter(ToolProgram::stages),
			Codec.BOOL.optionalFieldOf("enabled", true).forGetter(ToolProgram::enabled),
			WorkRisk.CODEC.optionalFieldOf("risk", WorkRisk.NONE).forGetter(ToolProgram::risk)
	).apply(fields, ToolProgram::new));

	public ToolProgram {
		Objects.requireNonNull(mode);
		Objects.requireNonNull(effect);
		Objects.requireNonNull(risk);
		stages = List.copyOf(stages);
		if (duration < 0 || (mode == Mode.INSTANT) != (duration == 0) || heal < 0 || !Float.isFinite(heal)
				|| stages.stream().map(WorkProgram.Stage::id).distinct().count() != stages.size()) {
			throw new IllegalArgumentException("Invalid tool mode, duration, healing or research stages");
		}
	}
}
