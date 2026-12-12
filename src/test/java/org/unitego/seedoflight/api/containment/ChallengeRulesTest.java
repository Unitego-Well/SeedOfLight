package org.unitego.seedoflight.api.containment;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.containment.ChallengeRules.Mode;

import static org.junit.jupiter.api.Assertions.*;

class ChallengeRulesTest {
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
