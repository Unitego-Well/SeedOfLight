package org.unitego.seedoflight.api.combat;

public record SoulType(double healthLossMultiplier, int weaknessAmplifier, double depletedDamageBonus) {
	public SoulType {
		if (!Double.isFinite(healthLossMultiplier) || healthLossMultiplier < 0
				|| weaknessAmplifier < -1 || !Double.isFinite(depletedDamageBonus) || depletedDamageBonus < 0) {
			throw new IllegalArgumentException("生命上限削减和耗尽易伤比例须为有限非负数，虚弱等级不得小于 -1");
		}
	}

	public SoulType(double healthLossMultiplier, int weaknessAmplifier) {
		this(healthLossMultiplier, weaknessAmplifier, 0.0);
	}

	public double healthPenaltyRatio(float current, float maximum) {
		if (!Float.isFinite(current) || !Float.isFinite(maximum) || maximum <= 0) return 0;
		double remaining = Math.clamp((double) current / maximum, 0, 1);
		return Math.clamp((1 - remaining) * healthLossMultiplier, 0, 1);
	}
}
