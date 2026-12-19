package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.bus.api.Event;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public record ChallengeRules(boolean enabled, int duration, int width, int quota, int multiplier,
                             int reinforceTicks, int meltdownThreshold, int echoShards, Optional<ResourceKey<LootTable>> lootTable) {
	public enum Mode {
		MEMORY("special_archive/memory", new ChallengeRules(true, 900, 16, 1, 10, 100, 3, 0)),
		TRACE("special_archive/trace", new ChallengeRules(true, 1200, 20, 2, 10, 100, 3, 0)),
		MIRROR("special_archive/mirror", new ChallengeRules(true, 1800, 24, 4, 5, 100, 3, 0)),
		ORDEAL("midnight_cleanup", new ChallengeRules(false, 6000, 128, 1, 10, 100, 3, 0));

		public static final Codec<Mode> CODEC = Codec.STRING.xmap(name -> valueOf(name.toUpperCase(Locale.ROOT)),
				mode -> mode.name().toLowerCase(Locale.ROOT));
		public final Identifier id;
		public final ChallengeRules defaults;

		Mode(String path, ChallengeRules defaults) {
			this.id = Identifier.fromNamespaceAndPath("lobecorp", path);
			this.defaults = defaults;
		}
	}

	public static final Codec<ChallengeRules> CODEC = RecordCodecBuilder.create(fields -> fields.group(
			Codec.BOOL.fieldOf("enabled").forGetter(ChallengeRules::enabled),
			Codec.intRange(20, 1728000).fieldOf("duration").forGetter(ChallengeRules::duration),
			Codec.intRange(1, 512).fieldOf("width").forGetter(ChallengeRules::width),
			Codec.intRange(1, 10).fieldOf("quota").forGetter(ChallengeRules::quota),
			Codec.intRange(1, 10).optionalFieldOf("multiplier", 10).forGetter(ChallengeRules::multiplier),
			Codec.intRange(20, 72000).optionalFieldOf("reinforce_ticks", 100).forGetter(ChallengeRules::reinforceTicks),
			Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("meltdown_threshold", 3).forGetter(ChallengeRules::meltdownThreshold),
			Codec.intRange(0, 64).optionalFieldOf("echo_shards", 0).forGetter(ChallengeRules::echoShards),
			ResourceKey.codec(Registries.LOOT_TABLE).optionalFieldOf("loot_table").forGetter(ChallengeRules::lootTable)
	).apply(fields, ChallengeRules::new));
	public ChallengeRules(boolean enabled, int duration, int width, int quota, int multiplier,
	                      int reinforceTicks, int meltdownThreshold, int echoShards) {
		this(enabled, duration, width, quota, multiplier, reinforceTicks, meltdownThreshold, echoShards, Optional.empty());
	}

	public ChallengeRules withLootTable(ResourceKey<LootTable> table) {
		return new ChallengeRules(enabled, duration, width, quota, multiplier, reinforceTicks, meltdownThreshold,
				echoShards, Optional.of(table));
	}

	public ChallengeRules {
		Objects.requireNonNull(lootTable);
		if (duration < 20 || duration > 1728000 || width < 1 || width > 512 || quota < 1 || quota > 10
				|| multiplier < 1 || multiplier > 10 || reinforceTicks < 20 || reinforceTicks > 72000
				|| meltdownThreshold < 1 || echoShards < 0 || echoShards > 64) throw new IllegalArgumentException("Invalid challenge rules");
	}

	public static final class Configure extends Event {
		private final EnumMap<Mode, ChallengeRules> overrides = new EnumMap<>(Mode.class);
		public ChallengeRules get(Mode mode) { return overrides.getOrDefault(mode, mode.defaults); }
		public boolean hasOverride(Mode mode) { return overrides.containsKey(mode); }
		public void set(Mode mode, ChallengeRules rules) { overrides.put(mode, Objects.requireNonNull(rules)); }
	}
}
