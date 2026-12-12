package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.bus.api.Event;

import java.util.Objects;

public record FacilityRules(int hireEmeralds, int exchangeEmeralds, int extractEnergy, int echoShards,
                            int meltdownInterval, int meltdownDuration, int suppressorCooldown, int relocationCooldown,
                            int conversionEnergy, Incidents incidents) {
	public record Incidents(int birdResearch, int blessingLimit, int swanCooldown, float swanDamage, int meltdownPenalty) {
		public static final Incidents DEFAULT = new Incidents(30, 12, 40, 3F, 10);
		public static final Codec<Incidents> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.INT.optionalFieldOf("bird_research", DEFAULT.birdResearch).forGetter(Incidents::birdResearch),
				Codec.INT.optionalFieldOf("blessing_limit", DEFAULT.blessingLimit).forGetter(Incidents::blessingLimit),
				Codec.INT.optionalFieldOf("swan_cooldown", DEFAULT.swanCooldown).forGetter(Incidents::swanCooldown),
				Codec.FLOAT.optionalFieldOf("swan_damage", DEFAULT.swanDamage).forGetter(Incidents::swanDamage),
				Codec.INT.optionalFieldOf("meltdown_penalty", DEFAULT.meltdownPenalty).forGetter(Incidents::meltdownPenalty)
		).apply(fields, Incidents::new));

		public Incidents {
			if (birdResearch < 0 || blessingLimit < 1 || blessingLimit > 256 || swanCooldown < 1 || swanDamage < 0
					|| !Float.isFinite(swanDamage) || meltdownPenalty < 0) throw new IllegalArgumentException("Invalid facility incident rules");
		}
	}

	public FacilityRules(int hire, int exchange, int extract, int shards, int interval, int duration, int suppressor, int relocation, int conversion) {
		this(hire, exchange, extract, shards, interval, duration, suppressor, relocation, conversion, Incidents.DEFAULT);
	}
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
			Codec.INT.optionalFieldOf("conversion_energy", DEFAULT.conversionEnergy).forGetter(FacilityRules::conversionEnergy),
			Incidents.CODEC.optionalFieldOf("incidents", Incidents.DEFAULT).forGetter(FacilityRules::incidents)
	).apply(fields, FacilityRules::new));

	public FacilityRules {
		Objects.requireNonNull(incidents);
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
