package org.unitego.seedoflight.api.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResourceBreaksTest {
	private final LivingEntity target = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
	private final ServerLevel level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
	private final CompoundTag data = new CompoundTag();
	private CompoundTag state = new CompoundTag();
	private long until;

	@BeforeEach void setup() {
		var maximum = mock(AttributeInstance.class, withSettings().mockMaker(MockMakers.INLINE));
		when(target.level()).thenReturn(level);
		when(target.isAlive()).thenReturn(true);
		doReturn(EntityType.COW).when(target).getType();
		when(target.getPersistentData()).thenReturn(data);
		when(target.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(maximum);
		when(target.getAttribute(CombatAttributes.MAX_SOUL)).thenReturn(maximum);
		when(target.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(20D);
		when(target.getAttributeValue(CombatAttributes.MAX_SOUL)).thenReturn(20D);
		when(target.getAttributeValue(CombatAttributes.SPIRIT)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.SOUL)).thenReturn(1D);
		when(target.getExistingDataOrNull(CombatAttachments.BREAK)).thenAnswer(call -> state);
		when(target.getExistingDataOrNull(CombatAttachments.RECOVERY)).thenAnswer(call -> until);
		doAnswer(call -> {
			var old = state;
			state = call.getArgument(1);
			return old;
		}).when(target).setData(eq(CombatAttachments.BREAK), any(CompoundTag.class));
		doAnswer(call -> {
			long old = until;
			until = call.getArgument(1);
			return old;
		}).when(target).setData(eq(CombatAttachments.RECOVERY), anyLong());
	}

	@Test void panicLocksUntilZeroAndKeepsOtherFields() {
		state.putString("extension", "kept");
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 40F));
		assertTrue(ResourceBreaks.preventsCombat(target));
		CombatResources.restore(target, Resource.SPIRIT, 19);
		assertTrue(ResourceBreaks.preventsCombat(target));
		CombatResources.restore(target, Resource.SPIRIT, 1);
		assertFalse(ResourceBreaks.preventsCombat(target));
		assertEquals("kept", state.getStringOr("extension", ""));
	}

	@Test void explicitPanicTypesRetainTheirOwnLowAndBrokenMultipliers() {
		state.putString("panic_type", "lobecorp:atrophied");
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 21F));
		assertEquals(0.8, ResourceBreaks.outgoing(target));
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 19F));
		assertEquals(0.6, ResourceBreaks.outgoing(target));
		assertFalse(ResourceBreaks.preventsCombat(target));
		state.putString("panic_type", "lobecorp:agitated");
		assertEquals(1.3, ResourceBreaks.outgoing(target));
		CombatResources.restore(target, Resource.SPIRIT, 20);
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 1F));
		assertEquals(1.15, ResourceBreaks.outgoing(target));
	}

	@Test void soulPenaltyTracksCurrentRatioAndRecoveryDeadline() {
		var health = new AttributeInstance(Attributes.MAX_HEALTH, ignored -> {});
		health.setBaseValue(100);
		when(target.getAttribute(Attributes.MAX_HEALTH)).thenReturn(health);
		when(target.getMaxHealth()).thenAnswer(call -> (float) health.getValue());
		when(target.getHealth()).thenReturn(100F);
		assertEquals(22.5F, CombatResources.resolve(target, Map.of(Channel.THE_SOUL, 25F)));
		assertEquals(1200L, until);
		verify(target).setHealth(90F);
		when(level.getGameTime()).thenReturn(1199L);
		assertEquals(0, CombatResources.balance(target, Resource.SOUL));
		CombatResources.restore(target, Resource.SOUL, 10);
		assertEquals(95, health.getValue(), 1e-6);
		assertTrue(state.getBooleanOr("soul_broken", false));
		CombatResources.restore(target, Resource.SOUL, 10);
		assertEquals(100, health.getValue());
		assertEquals(0, until);
		assertFalse(state.getBooleanOr("soul_broken", true));
		assertEquals(0.25, ResourceBreaks.penalty("lobecorp:fractured_echo", 10, 20));
		assertEquals(0, ResourceBreaks.penalty("extra:unknown", 0, 20));
	}
}
