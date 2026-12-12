package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;
import java.util.Map;

public record WorkRisk(int counter, boolean escapable, Map<Channel, Float> retaliation, int rating) {
	public WorkRisk(int counter, boolean escapable, Map<Channel, Float> retaliation) {
		this(counter, escapable, retaliation, 1);
	}

	public enum Channel implements StringRepresentable {
		PHYSICS, SPIRIT, EROSION, THE_SOUL;

		@Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
	}

	public static final WorkRisk NONE = new WorkRisk(0, false, Map.of());
	public static final Codec<WorkRisk> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.INT.optionalFieldOf("counter", 0).forGetter(WorkRisk::counter),
			Codec.BOOL.optionalFieldOf("escapable", false).forGetter(WorkRisk::escapable),
			Codec.unboundedMap(StringRepresentable.fromEnum(Channel::values), Codec.FLOAT)
					.optionalFieldOf("retaliation", Map.of()).forGetter(WorkRisk::retaliation),
			Codec.intRange(1, 5).optionalFieldOf("rating", 1).forGetter(WorkRisk::rating)
	).apply(fields, WorkRisk::new));

	public WorkRisk {
		retaliation = Map.copyOf(retaliation);
		if (rating < 1 || rating > 5 || counter < 0 || retaliation.values().stream().anyMatch(value -> !Float.isFinite(value) || value < 0)) {
			throw new IllegalArgumentException("Invalid work risk");
		}
	}
}
