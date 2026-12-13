package org.unitego.seedoflight.api.volume;

import java.util.Objects;

public record SdfCombination(ISdfVolume left, Operation operation, ISdfVolume right) implements ISdfVolume {
	public SdfCombination {
		Objects.requireNonNull(left);
		Objects.requireNonNull(operation);
		Objects.requireNonNull(right);
	}

	public enum Operation {
		UNION, INTERSECTION, SUBTRACT
	}
}