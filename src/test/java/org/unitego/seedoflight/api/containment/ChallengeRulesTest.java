package org.unitego.seedoflight.api.containment;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.containment.ChallengeRules.Mode;

import static org.junit.jupiter.api.Assertions.*;

class ChallengeRulesTest {
	@Test void entityLootTablesOverrideShardsWithoutChangingOtherDefaults() {
		var table = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("example:entities/bonus"));
		var facility = FacilityRules.CODEC.parse(JsonOps.INSTANCE,
				JsonParser.parseString("{\"loot_table\":\"example:entities/bonus\"}")).getOrThrow();
		assertEquals(FacilityRules.DEFAULT.withLootTable(table), facility);
		assertTrue(FacilityRules.DEFAULT.lootTable().isEmpty());
		var challenge = Mode.MIRROR.defaults.withLootTable(table);
		var saved = ChallengeRules.CODEC.encodeStart(JsonOps.INSTANCE, challenge).getOrThrow();
		assertEquals(challenge, ChallengeRules.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
		assertTrue(Mode.MIRROR.defaults.lootTable().isEmpty());
	}

	@Test void presetsRoundTripAndOverridesAreLocalToOneReload() {
		var config = new ChallengeRules.Configure();
		for (var mode : Mode.values()) {
			var encoded = ChallengeRules.CODEC.encodeStart(JsonOps.INSTANCE, mode.defaults).getOrThrow();
			assertEquals(mode.defaults, ChallengeRules.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
		}
		config.set(Mode.ORDEAL, Mode.MIRROR.defaults);
		assertTrue(config.get(Mode.ORDEAL).enabled());
		assertFalse(new ChallengeRules.Configure().get(Mode.ORDEAL).enabled());
		assertThrows(IllegalArgumentException.class, () -> new ChallengeRules(true, 20, 16, 11, 1, 20, 1, 0));
	}
}
