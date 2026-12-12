package org.unitego.seedoflight.api.containment;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import java.util.Objects;
import java.util.UUID;

public record WorkContext(ServerLevel level, LivingEntity worker, UUID supervisor, Identifier species,
                          Identifier workType, int positiveBoxes, int totalBoxes) {
	public WorkContext {
		Objects.requireNonNull(level);
		Objects.requireNonNull(worker);
		Objects.requireNonNull(supervisor);
		Objects.requireNonNull(species);
		Objects.requireNonNull(workType);
		if (positiveBoxes < 0 || totalBoxes < 1 || positiveBoxes > totalBoxes) {
			throw new IllegalArgumentException("Invalid work yield: " + positiveBoxes + "/" + totalBoxes);
		}
	}

	public double positiveRatio() {
		return (double) positiveBoxes / totalBoxes;
	}
}
