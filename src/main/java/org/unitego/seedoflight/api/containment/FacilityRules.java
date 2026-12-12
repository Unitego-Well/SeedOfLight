package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.bus.api.Event;

import java.util.Objects;

public record FacilityRules(int hireEmeralds, int exchangeEmeralds, int extractEnergy, int echoShards,
                            int meltdownInterval, int meltdownDuration, int suppressorCooldown, int relocationCooldown,
                            int conversionEnergy) {
	public static final FacilityRules DEFAULT = new FacilityRules(8, 16, 30, 1, 2400, 1200, 200, 1200, 4);
	public static final Codec<FacilityRules> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.INT.optionalFieldOf("hire_emeralds", DEFAULT.hireEmeralds).forGetter(FacilityRules::hireEmeralds),
			Codec.INT.optionalFieldOf("exchange_emeralds", DEFAULT.exchangeEmeralds).forGetter(FacilityRules::exchangeEmeralds),
			Codec.INT.optionalFieldOf("extract_energy", DEFAULT.extractEnergy).forGetter(FacilityRules::extractEnergy),
			Codec.INT.optionalFieldOf("echo_shards", DEFAULT.echoShards).forGetter(FacilityRules::echoShards),
			Codec.INT.optionalFieldOf("meltdown_interval", DEFAULT.meltdownInterval).forGetter(FacilityRules::meltdownInterval),
			Codec.INT.optionalFieldOf("meltdown_duration", DEFAULT.meltdownDuration).forGetter(FacilityRules::meltdownDuration),
			Codec.INT.optionalFieldOf("suppressor_cooldown", DEFAULT.suppressorCooldown).forGetter(FacilityRules::suppressorCooldown),
			Codec.INT.optionalFieldOf("relocation_cooldown", DEFAULT.relocationCooldown).forGetter(FacilityRules::relocationCooldown),
			Codec.INT.optionalFieldOf("conversion_energy", DEFAULT.conversionEnergy).forGetter(FacilityRules::conversionEnergy)
	).apply(fields, FacilityRules::new));

	public FacilityRules {
		if (hireEmeralds < 1 || exchangeEmeralds < 1 || extractEnergy < 0 || echoShards < 0 || echoShards > 64
				|| meltdownInterval < 20 || meltdownDuration < 20 || suppressorCooldown < 0 || relocationCooldown < 0 || conversionEnergy < 0) {
			throw new IllegalArgumentException("Invalid facility cost, reward or cooldown");
		}
	}

	public static final class Configure extends Event {
		private FacilityRules rules = DEFAULT;
		public FacilityRules rules() { return rules; }
		public void set(FacilityRules rules) { this.rules = Objects.requireNonNull(rules); }
	}
}
