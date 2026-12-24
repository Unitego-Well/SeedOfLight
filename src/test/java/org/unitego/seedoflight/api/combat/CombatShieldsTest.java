package org.unitego.seedoflight.api.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CombatShieldsTest {
	private final ServerLevel level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
	private final LivingEntity target = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
	private final DamageSource source = mock(DamageSource.class, withSettings().mockMaker(MockMakers.INLINE));
	private CompoundTag pools = new CompoundTag();

	@BeforeEach void setup() {
		CombatShields.write(pools, Channel.PHYSICS, 3, 10);
		CombatShields.write(pools, Channel.SPIRIT, 5, 10);
		when(target.level()).thenReturn(level);
		when(target.hasData(CombatAttachments.SHIELDS)).thenReturn(true);
		when(target.getExistingDataOrNull(CombatAttachments.SHIELDS)).thenAnswer(call -> pools);
		when(target.getData(CombatAttachments.SHIELDS)).thenAnswer(call -> pools);
		when(target.hasEffect(CombatShields.effect(Channel.PHYSICS))).thenReturn(true);
		when(target.hasEffect(CombatShields.effect(Channel.SPIRIT))).thenReturn(true);
		doAnswer(call -> {
			var previous = pools;
			pools = call.getArgument(1);
			return previous;
		}).when(target).setData(eq(CombatAttachments.SHIELDS), any(CompoundTag.class));
	}

	private float apply(DamageContainer container) {
		return NeoForge.EVENT_BUS.post(new LivingDamageEvent.Pre(target, container)).getNewDamage();
	}

	private void damageTaken(double value) {
		var taken = new AttributeInstance(CombatAttributes.DAMAGE_TAKEN, ignored -> {});
		taken.setBaseValue(value);
		when(target.getAttribute(CombatAttributes.DAMAGE_TAKEN)).thenReturn(taken);
		when(target.getAttributeValue(CombatAttributes.DAMAGE_TAKEN)).thenAnswer(call -> taken.getValue());
	}

	private float incoming(float amount) {
		var container = new DamageContainer(source, amount);
		var event = NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(target, container));
		assertFalse(event.isCanceled());
		return apply(container);
	}

	@Test void allChannelsApplyTheSameMultiplierBeforeTheirOwnDefenseAndShield() {
		damageTaken(0.5);
		when(target.getPersistentData()).thenReturn(new CompoundTag());
		var maximum = mock(AttributeInstance.class, withSettings().mockMaker(MockMakers.INLINE));
		when(target.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(maximum);
		when(target.getAttribute(CombatAttributes.MAX_SOUL)).thenReturn(maximum);
		when(target.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(20D);
		when(target.getAttributeValue(CombatAttributes.MAX_SOUL)).thenReturn(20D);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(2D);
		when(target.getAttributeValue(CombatAttributes.EROSION)).thenReturn(1.5D);
		when(target.getAttributeValue(CombatAttributes.SPIRIT)).thenReturn(2D);
		when(target.getAttributeValue(CombatAttributes.SOUL)).thenReturn(2D);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL_DEFENSE)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.EROSION_DEFENSE)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.SPIRIT_DEFENSE)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.SOUL_DEFENSE)).thenReturn(2D);
		for (var channel : new Channel[]{Channel.EROSION, Channel.THE_SOUL}) {
			CombatShields.write(pools, channel, 2, 10);
			when(target.hasEffect(CombatShields.effect(channel))).thenReturn(true);
		}
		var hit = Map.of(Channel.PHYSICS, 8F, Channel.EROSION, 8F, Channel.SPIRIT, 8F, Channel.THE_SOUL, 8F);
		assertEquals(7, CombatResources.resolve(target, hit));
		assertEquals(15, CombatResources.balance(target, Resource.SPIRIT));
		assertEquals(16, CombatResources.balance(target, Resource.SOUL));
		for (var channel : Channel.values()) assertEquals(0, CombatShields.remaining(target, channel));
	}

	@Test void legacyBalanceAndShieldUseTheEffectiveMultiplierBeforeTheFirstRefresh() {
		damageTaken(0.5);
		CombatShields.write(pools, Channel.PHYSICS, 10, 10);
		CombatShields.write(pools, Channel.SPIRIT, 0, 0);
		var saved = new CombatAttachments.Balances(5, 4, 10, 10);
		when(target.getExistingDataOrNull(CombatAttachments.RESOURCES)).thenReturn(saved);
		when(target.getPersistentData()).thenReturn(new CompoundTag());
		when(target.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.SPIRIT)).thenReturn(1D);
		when(target.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(new AttributeInstance(CombatAttributes.MAX_RATIONALITY, ignored -> {}));
		when(target.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(20D);
		assertEquals(0, CombatResources.resolve(target, Map.of(Channel.PHYSICS, 4F)));
		assertEquals(8, CombatShields.remaining(target, Channel.PHYSICS));
		assertEquals(0, CombatResources.resolve(target, Map.of(Channel.SPIRIT, 3F)));
		verify(target).setData(CombatAttachments.RESOURCES, new CombatAttachments.Balances(8.5F, 4, 20, 10));
	}

	@Test void resolvedRemainderSkipsBothMultipliersAndShieldsOnlyForItsOwnContainer() {
		damageTaken(0.5);
		var actor = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		var state = new CompoundTag();
		state.putString("panic_type", "lobecorp:atrophied");
		when(actor.getExistingDataOrNull(CombatAttachments.BREAK)).thenReturn(state);
		when(actor.getExistingDataOrNull(CombatAttachments.RESOURCES)).thenReturn(new CombatAttachments.Balances(-1, 20, 20, 20));
		when(actor.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(new AttributeInstance(CombatAttributes.MAX_RATIONALITY, ignored -> {}));
		when(actor.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(20D);
		when(source.getEntity()).thenReturn(actor);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(2D);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL_DEFENSE)).thenReturn(1D);
		float remainder = CombatResources.resolve(target, actor, Map.of(Channel.PHYSICS, 10F));
		assertEquals(4, remainder);
		when(target.hurtServer(level, source, 4)).thenAnswer(call -> {
			assertEquals(4, incoming(4));
			assertEquals(5, CombatShields.remaining(target, Channel.SPIRIT));
			assertEquals(0, incoming(5));
			assertEquals(3, CombatShields.remaining(target, Channel.SPIRIT));
			return true;
		});
		assertTrue(CombatShields.hurtResolved(level, target, source, remainder));
		assertEquals(1, incoming(10));
	}

	@Test void blockedAttackerCannotSpendShieldsOrResourcesBeforeIncomingCancellation() {
		var actor = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		var state = new CompoundTag();
		state.putString("panic_type", "lobecorp:panic");
		state.putBoolean("panic_broken", true);
		when(actor.getExistingDataOrNull(CombatAttachments.BREAK)).thenReturn(state);
		when(source.getEntity()).thenReturn(actor);
		when(target.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.SPIRIT)).thenReturn(1D);
		assertEquals(0, CombatResources.resolve(target, actor, Map.of(Channel.PHYSICS, 8F, Channel.SPIRIT, 8F)));
		assertEquals(3, CombatShields.remaining(target, Channel.PHYSICS));
		assertEquals(5, CombatShields.remaining(target, Channel.SPIRIT));
		assertTrue(NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(target, new DamageContainer(source, 8))).isCanceled());
	}

	@Test void untypedDamageUsesActivePoolsInOrderAndReturnsOverflow() {
		assertEquals(0, apply(new DamageContainer(source, 4)));
		verify(target).removeEffect(CombatShields.effect(Channel.PHYSICS));
		assertEquals(4, CombatShields.remaining(target, Channel.SPIRIT));
		assertEquals(2, apply(new DamageContainer(source, 6)));
		verify(target).removeEffect(CombatShields.effect(Channel.SPIRIT));
	}

	@Test void cancelledIncomingPreservesBothPoolsAndTheNextResourceOnlyHitCommitsOnce() {
		var data = new CompoundTag();
		when(target.getPersistentData()).thenReturn(data);
		when(target.getMainHandItem()).thenReturn(ItemStack.EMPTY);
		when(target.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(mock(AttributeInstance.class));
		when(target.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(20D);
		when(target.getAttributeValue(CombatAttributes.SPIRIT)).thenReturn(1D);
		var channels = Map.of(Channel.SPIRIT, 8F);
		var canceled = new LivingIncomingDamageEvent(target, new DamageContainer(source, 8));
		var first = CombatResources.prepare(target, null, channels);
		first.applyTo(canceled);
		canceled.setCanceled(true);
		assertEquals(0, canceled.getAmount());
		assertEquals(5, CombatShields.remaining(target, Channel.SPIRIT));
		assertFalse(first.lostResource());
		assertFalse(data.contains("containment:rationality"));

		var second = CombatResources.prepare(target, null, channels);
		assertFalse(second.hurt(level, source));
		verify(target, never()).hurtServer(eq(level), eq(source), anyFloat());
		assertTrue(second.lostResource());
		assertEquals(17, data.getFloatOr("containment:rationality", -1));
		assertEquals(0, CombatShields.remaining(target, Channel.SPIRIT));
		assertEquals(3, CombatShields.remaining(target, Channel.PHYSICS));
		assertThrows(IllegalStateException.class, () -> second.hurt(level, source));
	}

	@Test void sameSourceNestedDamageCannotCommitAnOuterHitRejectedBeforePre() {
		when(target.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(1D);
		damageTaken(1);
		var outer = CombatResources.prepare(target, null, Map.of(Channel.PHYSICS, 7F));
		when(target.hurtServer(level, source, 4)).thenAnswer(call -> {
			var event = NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(target, new DamageContainer(source, 4)));
			assertEquals(0, incoming(1));
			event.setCanceled(true);
			return false;
		});
		assertFalse(outer.hurt(level, source));
		assertEquals(2, CombatShields.remaining(target, Channel.PHYSICS));
	}

	@Test void meleeMarkerAppliesOnlyToItsContainer() {
		var container = new DamageContainer(source, 9);
		CombatShields.setResolved(new LivingIncomingDamageEvent(target, container), 5);
		assertEquals(5, apply(container));
		assertEquals(3, CombatShields.remaining(target, Channel.PHYSICS));
		assertEquals(1, apply(new DamageContainer(source, 9)));
	}

	@Test void resolvedHitKeepsNestedAndSubsequentDamageIndependent() {
		var other = mock(DamageSource.class, withSettings().mockMaker(MockMakers.INLINE));
		when(target.hurtServer(level, source, 6)).thenAnswer(call -> {
			assertEquals(6, apply(new DamageContainer(source, 6)));
			assertEquals(0, apply(new DamageContainer(other, 2)));
			return true;
		});
		assertTrue(CombatShields.hurtResolved(level, target, source, 6));
		assertEquals(1, CombatShields.remaining(target, Channel.PHYSICS));
		assertEquals(1, apply(new DamageContainer(source, 7)));
	}
}
