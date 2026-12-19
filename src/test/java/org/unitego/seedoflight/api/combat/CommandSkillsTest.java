package org.unitego.seedoflight.api.combat;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.mockito.MockMakers;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.combat.CommandSkills.Offer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CommandSkillsTest {
	@Test void legacyProvidersNeverReceiveAPositionAsAnEntityOrder() {
		var attack = new Offer(Identifier.parse("example:attack"), true, 0);
		var provider = new CommandSkills() {
			@Override public List<Offer> commandSkills() { return List.of(attack); }
			@Override public boolean commandSkill(Identifier id, Mob target) { return fail("Unexpected entity cast"); }
		};
		assertEquals(0, provider.commandPositionRange(attack.id()));
		assertFalse(provider.commandSkillAt(attack.id(), Vec3.ZERO));
	}


	@Test void onlyFreshCastsScaleAndRoundUpTheirCooldown() {
		var unit = mock(Mob.class, withSettings().mockMaker(MockMakers.INLINE));
		var values = new AtomicReference<Map<Identifier, Long>>(Map.of());
		when(unit.getExistingDataOrNull(CombatAttachments.SKILL_COOLDOWNS)).thenAnswer(call -> values.get());
		doAnswer(call -> values.getAndSet(call.getArgument(1))).when(unit).setData(eq(CombatAttachments.SKILL_COOLDOWNS), anyMap());
		var group = Identifier.parse("example:shared");
		EntitySkillCooldownClock.start(unit, group, 5);
		assertEquals(5, EntitySkillCooldownClock.remaining(unit, group));
		var multiplier = new AttributeInstance(CombatAttributes.SKILL_COOLDOWN_MULTIPLIER, ignored -> {});
		when(unit.getAttribute(CombatAttributes.SKILL_COOLDOWN_MULTIPLIER)).thenReturn(multiplier);
		multiplier.setBaseValue(0.5);
		EntitySkillCooldownClock.start(unit, group, 5);
		assertEquals(3, EntitySkillCooldownClock.remaining(unit, group));
		multiplier.setBaseValue(0);
		assertEquals(3, EntitySkillCooldownClock.remaining(unit, group));
		EntitySkillCooldownClock.set(unit, group, 5);
		assertEquals(5, EntitySkillCooldownClock.remaining(unit, group));
		EntitySkillCooldownClock.start(unit, group, 5);
		assertEquals(0, EntitySkillCooldownClock.remaining(unit, group));
	}


	@Test void onlyLoadedTicksAdvanceCooldownsAndResetDropsOnlyOneFraction() {
		var unit = mock(Mob.class, withSettings().mockMaker(MockMakers.INLINE));
		var level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		var speed = new AttributeInstance(CombatAttributes.SKILL_COOLDOWN_SPEED, ignored -> {});
		var clock = new EntitySkillCooldownClock();
		var values = new AtomicReference<Map<Identifier, Long>>(Map.of());
		when(unit.level()).thenReturn(level);
		when(unit.getAttribute(CombatAttributes.SKILL_COOLDOWN_SPEED)).thenReturn(speed);
		when(unit.getData(CombatAttachments.SKILL_CLOCK)).thenReturn(clock);
		when(unit.getExistingDataOrNull(CombatAttachments.SKILL_CLOCK)).thenReturn(clock);
		when(unit.getExistingDataOrNull(CombatAttachments.SKILL_COOLDOWNS)).thenAnswer(call -> values.get());
		doAnswer(call -> values.getAndSet(call.getArgument(1))).when(unit).setData(eq(CombatAttachments.SKILL_COOLDOWNS), anyMap());
		var first = Identifier.parse("example:first");
		var second = Identifier.parse("example:second");
		EntitySkillCooldownClock.set(unit, first, 3);
		EntitySkillCooldownClock.set(unit, second, 3);
		speed.setBaseValue(0.5);
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(unit));
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(unit));
		assertEquals(3, EntitySkillCooldownClock.remaining(unit, first));
		EntitySkillCooldownClock.set(unit, first, 3);
		unit.tickCount += 1000;
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(unit));
		assertEquals(3, EntitySkillCooldownClock.remaining(unit, first));
		assertEquals(2, EntitySkillCooldownClock.remaining(unit, second));
		speed.setBaseValue(0);
		unit.tickCount++;
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(unit));
		assertEquals(2, EntitySkillCooldownClock.remaining(unit, second));
		speed.setBaseValue(3);
		unit.tickCount++;
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(unit));
		assertTrue(values.get().isEmpty());
	}

	@Test void snapshotIsBoundedAndUnambiguous() {
		var id = Identifier.parse("example:heal");
		var heal = new Offer(id, false, 0);
		var source = new ArrayList<>(List.of(heal));
		var snapshot = CommandSkills.validate(source);
		source.clear();
		assertEquals(List.of(heal), snapshot);
		assertThrows(UnsupportedOperationException.class, snapshot::clear);
		assertThrows(IllegalArgumentException.class, () -> new Offer(id, false, -1));
		assertThrows(IllegalArgumentException.class, () -> CommandSkills.validate(List.of(heal, new Offer(id, true, 1))));
		assertThrows(IllegalArgumentException.class, () -> CommandSkills.validate(Collections.nCopies(33, heal)));
	}
}
