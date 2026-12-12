package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record WorkReward(Identifier species, Optional<Identifier> workType, double minimumPositiveRatio,
                         double chance, List<Entry> rewards) {
	public record Entry(Identifier item, int count, int weight) {
		public static final Codec<Entry> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Identifier.CODEC.fieldOf("item").forGetter(Entry::item),
				Codec.intRange(1, 99).optionalFieldOf("count", 1).forGetter(Entry::count),
				Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("weight", 1).forGetter(Entry::weight)
		).apply(fields, Entry::new));

		public Entry {
			Objects.requireNonNull(item);
			if (count < 1 || count > 99 || weight < 1) throw new IllegalArgumentException("Invalid reward: " + item);
		}
	}

	public static final Codec<WorkReward> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Identifier.CODEC.fieldOf("abnormality").forGetter(WorkReward::species),
			Identifier.CODEC.optionalFieldOf("work_type").forGetter(WorkReward::workType),
			Codec.doubleRange(0, 1).optionalFieldOf("minimum_positive_ratio", 0.0).forGetter(WorkReward::minimumPositiveRatio),
			Codec.doubleRange(0, 1).fieldOf("chance").forGetter(WorkReward::chance),
			Entry.CODEC.listOf().fieldOf("rewards").forGetter(WorkReward::rewards)
	).apply(fields, WorkReward::new));

	public WorkReward {
		Objects.requireNonNull(species);
		Objects.requireNonNull(workType);
		rewards = List.copyOf(rewards);
		if (!(chance >= 0 && chance <= 1 && minimumPositiveRatio >= 0 && minimumPositiveRatio <= 1)) {
			throw new IllegalArgumentException("Invalid probability or positive ratio for " + species);
		}
		if (rewards.isEmpty() || rewards.stream().mapToLong(Entry::weight).sum() > Integer.MAX_VALUE) {
			throw new IllegalArgumentException("Empty or overflowing reward pool for " + species);
		}
	}
}
