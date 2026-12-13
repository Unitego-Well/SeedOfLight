package org.unitego.seedoflight.api.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import static org.junit.jupiter.api.Assertions.*;

class CombatResourcesTest {
	@Test void legacyShieldPoolsAreIsolatedAndKeepUnknownData() {
		var data = new CompoundTag();
		data.putString("extension", "kept");
		CombatShields.write(data, Channel.PHYSICS, 6, 10);
		CombatShields.write(data, Channel.THE_SOUL, 8, 5);
		assertEquals(6, CombatShields.amount(data, Channel.PHYSICS));
		assertEquals(5, CombatShields.amount(data, Channel.THE_SOUL));
		assertTrue(data.contains("soul"));
		assertFalse(data.contains("the_soul"));
		assertEquals("kept", data.getStringOr("extension", ""));
		data.getCompoundOrEmpty("physics").putFloat("amount", Float.NaN);
		assertEquals(0, CombatShields.amount(data, Channel.PHYSICS));
		assertEquals(0, CombatShields.amount(data, Channel.SPIRIT));
	}

	@Test void negativeRationalityKeepsItsRatioAndBreaksOnlyAtTheFloor() {
		var source = new CombatAttachments.Balances(-10, 0, 20, 20);
		var codec = CombatAttachments.Balances.CODEC;
		var restored = codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, source).getOrThrow()).getOrThrow();
		assertEquals(-20, restored.current(Resource.SPIRIT, 40));
		assertFalse(CombatResources.broken(Resource.SPIRIT, false, -19, 20));
		assertTrue(CombatResources.broken(Resource.SPIRIT, false, -20, 20));
		assertTrue(CombatResources.broken(Resource.SPIRIT, true, -1, 20));
		assertFalse(CombatResources.broken(Resource.SPIRIT, true, 0, 20));
	}

	@Test void soulCompensationUsesHealthRatioAndFullRecoveryClearsBreak() {
		assertEquals(25, CombatResources.compensation(5, 20, 100));
		assertEquals(0, CombatResources.compensation(5, 0, 100));
		assertEquals(0, CombatResources.compensation(Float.NaN, 4, 10));
		assertTrue(CombatResources.broken(Resource.SOUL, false, 0, 20));
		assertTrue(CombatResources.broken(Resource.SOUL, true, 19, 20));
		assertFalse(CombatResources.broken(Resource.SOUL, true, 20, 20));
	}
}
