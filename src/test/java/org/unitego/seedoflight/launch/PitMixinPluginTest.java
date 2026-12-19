package org.unitego.seedoflight.launch;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PitMixinPluginTest {
	private static final String PREFIX = "org.unitego.seedoflight.mixin.pit.";

	@Test void onlyStandaloneEquipmentEnablesTheMatchingBackends() {
		var equipment = Set.of("ego_equipment");
		var all = Set.of("ego_equipment", "sodium", "geckolib");
		for (var name : new String[]{"PitVanillaShaderMixin", "PitVanillaDrawMixin", "PitModelCubeMixin",
				"PitModelFeatureMixin", "PitEntityDispatcherMixin", "PitGeoCubeMixin", "PitGeoRendererMixin",
				"PitSodiumProgramMixin", "PitSodiumShaderMixin"}) {
			var mixin = PREFIX + name;
			assertFalse(PitMixinPlugin.applies(mixin, Set.of("geckolib", "sodium")::contains));
			assertFalse(PitMixinPlugin.applies(mixin, Set.of("ego_equipment", "lobecorp", "sodium", "geckolib")::contains));
			assertFalse(PitMixinPlugin.applies(mixin, Set.of("ego_equipment", "iris", "sodium", "geckolib")::contains));
			assertTrue(PitMixinPlugin.applies(mixin, all::contains));
		}
		assertTrue(PitMixinPlugin.applies(PREFIX + "PitVanillaShaderMixin", equipment::contains));
		assertFalse(PitMixinPlugin.applies(PREFIX + "PitGeoCubeMixin", equipment::contains));
		assertFalse(PitMixinPlugin.applies(PREFIX + "PitSodiumShaderMixin", equipment::contains));
		assertTrue(new PitMixinPlugin().shouldApplyMixin("", "org.unitego.seedoflight.mixin.PlayerModelMixin"));
	}
}
