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
	@Test void settingThePresetExplicitlyOverridesOnlyTheSelectedRules() {
		var facility = new FacilityRules.Configure();
		assertSame(FacilityRules.DEFAULT, facility.rules());
		assertFalse(facility.hasOverride());
		facility.set(FacilityRules.DEFAULT);
		assertTrue(facility.hasOverride());
		assertFalse(new FacilityRules.Configure().hasOverride());
		var challenges = new ChallengeRules.Configure();
		assertFalse(challenges.hasOverride(Mode.ORDEAL));
		challenges.set(Mode.ORDEAL, Mode.ORDEAL.defaults);
		assertTrue(challenges.hasOverride(Mode.ORDEAL));
		assertFalse(challenges.hasOverride(Mode.TRACE));
		assertFalse(new ChallengeRules.Configure().hasOverride(Mode.ORDEAL));
	}

	@Test void serverConfigDoesNotRelaxJavaOrDataPackLimits() {
		assertThrows(IllegalArgumentException.class, () -> new FacilityRules(8, 16, 30, 1, 19, 20, 200, 1200, 4));
		assertThrows(IllegalArgumentException.class, () -> new FacilityRules(8, 16, 30, 1, 20, 19, 200, 1200, 4));
		assertThrows(IllegalArgumentException.class, () -> new ChallengeRules(true, 20, 1, 1, 1, 20, 0, 0));
		var invalid = JsonParser.parseString("""
				{"enabled":true,"duration":20,"width":1,"quota":1,"meltdown_threshold":0}
				""");
		assertTrue(ChallengeRules.CODEC.parse(JsonOps.INSTANCE, invalid).error().isPresent());
	}

	@Test void legacyReinforcementIntervalAllowsOneTickButRejectsZero() {
		var config = JsonParser.parseString("""
				{"enabled":true,"duration":20,"width":1,"quota":1,"reinforce_ticks":1}
				""").getAsJsonObject();
		assertEquals(1, ChallengeRules.CODEC.parse(JsonOps.INSTANCE, config).getOrThrow().reinforceTicks());
		config.addProperty("reinforce_ticks", 0);
		assertTrue(ChallengeRules.CODEC.parse(JsonOps.INSTANCE, config).error().isPresent());
		assertThrows(IllegalArgumentException.class, () -> new ChallengeRules(true, 20, 1, 1, 1, 0, 3, 0));
	}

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
