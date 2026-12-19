package org.unitego.seedoflight.api.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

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

	@Test void untypedDamageUsesActivePoolsInOrderAndReturnsOverflow() {
		assertEquals(0, apply(new DamageContainer(source, 4)));
		verify(target).removeEffect(CombatShields.effect(Channel.PHYSICS));
		assertEquals(4, CombatShields.remaining(target, Channel.SPIRIT));
		assertEquals(2, apply(new DamageContainer(source, 6)));
		verify(target).removeEffect(CombatShields.effect(Channel.SPIRIT));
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
