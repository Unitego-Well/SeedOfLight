package org.unitego.seedoflight.api.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CombatResourcesTest {
	@Test void markAndGuardStackOnceAndZeroIncomingCannotTriggerNegativeDefense() {
		var target = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		var taken = new AttributeInstance(CombatAttributes.DAMAGE_TAKEN, ignored -> {});
		when(target.getAttribute(CombatAttributes.DAMAGE_TAKEN)).thenReturn(taken);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL_DEFENSE)).thenReturn(-2D);
		var hit = Map.of(Channel.PHYSICS, 8F);
		taken.addTransientModifier(new AttributeModifier(Identifier.parse("lobecorp:effect.hatred_mark_damage_taken"),
				0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		assertEquals(14, CombatResources.resolve(target, hit));
		taken.addTransientModifier(new AttributeModifier(Identifier.parse("lobecorp:effect.queen_damage_reduction"),
				-0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		assertEquals(8, CombatResources.resolve(target, hit));
		taken.setBaseValue(0);
		assertEquals(0, CombatResources.resolve(target, hit));
		taken.setBaseValue(1);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(-0.5D);
		assertEquals(0, CombatResources.resolve(target, hit));
		verify(target).heal(3F);
	}

	@Test void defenseIsAppliedAfterPositiveScalingOnly() {
		var target = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		when(target.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(2D, 0D, -0.5D, 1D);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL_DEFENSE)).thenReturn(3D, -5D);
		var hit = Map.of(Channel.PHYSICS, 6F);
		assertEquals(9, CombatResources.resolve(target, hit));
		assertEquals(0, CombatResources.resolve(target, hit));
		assertEquals(0, CombatResources.resolve(target, hit));
		verify(target).heal(3F);
		assertEquals(11, CombatResources.resolve(target, hit));
		assertEquals(0, CombatResources.resolve(target, Map.of(Channel.PHYSICS, 0F)));
	}

	@Test void missingResourcesConvertButZeroMaximumDoesNot() {
		var target = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		when(target.getAttributeValue(CombatAttributes.SPIRIT)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.SOUL)).thenReturn(1D);
		var hit = Map.of(Channel.SPIRIT, 4F, Channel.THE_SOUL, 6F);
		assertEquals(11, CombatResources.resolve(target, hit));
		var maximum = mock(AttributeInstance.class, withSettings().mockMaker(MockMakers.INLINE));
		var level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		when(target.level()).thenReturn(level);
		when(target.getPersistentData()).thenReturn(new CompoundTag());
		when(target.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(maximum);
		when(target.getAttribute(CombatAttributes.MAX_SOUL)).thenReturn(maximum);
		assertEquals(0, CombatResources.resolve(target, hit));
	}

	@Test void negativeCoefficientsRestoreOnlyTheirOwnResources() {
		var target = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		var maximum = mock(AttributeInstance.class, withSettings().mockMaker(MockMakers.INLINE));
		var level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		var data = new CompoundTag();
		data.putFloat("containment:rationality", 1);
		data.putFloat("containment:soul", 2);
		when(target.level()).thenReturn(level);
		when(target.getPersistentData()).thenReturn(data);
		when(target.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(maximum);
		when(target.getAttribute(CombatAttributes.MAX_SOUL)).thenReturn(maximum);
		when(target.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(20D);
		when(target.getAttributeValue(CombatAttributes.MAX_SOUL)).thenReturn(20D);
		when(target.getAttributeValue(CombatAttributes.SPIRIT)).thenReturn(-1D);
		when(target.getAttributeValue(CombatAttributes.SOUL)).thenReturn(-2D);
		when(target.getAttributeValue(CombatAttributes.EROSION)).thenReturn(-1D);
		assertEquals(0, CombatResources.resolve(target, Map.of(Channel.SPIRIT, 4F, Channel.THE_SOUL, 6F, Channel.EROSION, 2F)));
		assertEquals(5, CombatResources.balance(target, Resource.SPIRIT));
		assertEquals(14, CombatResources.balance(target, Resource.SOUL));
		verify(target).heal(2F);
	}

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
