package org.unitego.seedoflight.api.client.pit;

final class VisualShrink {
	private static final int DEFAULT_TICKS = 10;

	private VisualShrink() {}

	static double scale(double remainingTicks) {
		double progress = Math.clamp(remainingTicks / DEFAULT_TICKS, 0, 1);
		return progress * progress * (3 - 2 * progress);
	}
}
