package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;
import org.unitego.seedoflight.events.ResourceBreakTestTypes;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.unitego.seedoflight.api.combat.CombatResourceSyncTest.entity;

class ResourceBreakTypesTest {
	private final ServerLevel level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
	private final LivingEntity actor = entity(level);

	private static String events(LivingEntity entity) {
		return entity.getPersistentData().getStringOr("example:events", "").trim();
	}

	@Test void syncedRegistriesExposeBuiltinsAndExternalEntriesAtOriginalKeys() {
		assertSame(PanicTypes.registry(), BuiltInRegistries.REGISTRY.getValue(Identifier.parse("lobecorp:panic_type")));
		assertSame(SoulTypes.registry(), BuiltInRegistries.REGISTRY.getValue(Identifier.parse("lobecorp:soul_type")));
		assertTrue(PanicTypes.registry().doesSync());
		assertTrue(SoulTypes.registry().doesSync());
		assertSame(ResourceBreakTestTypes.PANIC.get(), PanicTypes.registry().getValue(Identifier.parse("example:panic")));
		assertSame(ResourceBreakTestTypes.SOUL.get(), SoulTypes.registry().getValue(Identifier.parse("example:soul")));
		assertEquals(new SoulType(0.1, -1, 0.1), SoulTypes.FINAL_CURTAIN.get());
		assertEquals(new SoulType(0.5, 0, 0.05), SoulTypes.FRACTURED_ECHO.get());
		assertThrows(IllegalArgumentException.class, () -> new SoulType(Double.NaN, -1));
		assertThrows(IllegalArgumentException.class, () -> new SoulType(0, -2));
		assertThrows(IllegalArgumentException.class, () -> new SoulType(0, -1, Double.POSITIVE_INFINITY));
		assertEquals(1, new SoulType(2, -1).healthPenaltyRatio(0, 20));
	}

	@Test void joinChoosesDefaultsOnceWithBossBeforeMonster() {
		var monster = entity(level);
		doReturn(EntityType.ZOMBIE).when(monster).getType();
		var boss = entity(level);
		doReturn(EntityType.ZOMBIE).when(boss).getType();
		when(boss.is(Tags.EntityTypes.BOSSES)).thenReturn(true);
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(actor, level, true));
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(monster, level, true));
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(boss, level, true));
		assertEquals(PanicTypes.PANIC, ResourceBreaks.snapshot(actor).panicType().orElseThrow());
		assertEquals(PanicTypes.ATROPHIED, ResourceBreaks.snapshot(monster).panicType().orElseThrow());
		assertEquals(SoulTypes.FINAL_CURTAIN, ResourceBreaks.snapshot(monster).soulType().orElseThrow());
		assertEquals(PanicTypes.AGITATED, ResourceBreaks.snapshot(boss).panicType().orElseThrow());
		assertEquals(SoulTypes.FRACTURED_ECHO, ResourceBreaks.snapshot(boss).soulType().orElseThrow());
		when(boss.is(Tags.EntityTypes.BOSSES)).thenReturn(false);
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(boss, level, false));
		assertEquals(PanicTypes.AGITATED, ResourceBreaks.snapshot(boss).panicType().orElseThrow());
		verify(boss, times(1)).syncData(CombatAttachments.BREAK.get());
	}

	@Test void panicCallbacksFollowCommittedChangesAndRefuseReplacementUntilZero() {
		ResourceBreaks.setPanicType(actor, ResourceBreakTestTypes.PANIC);
		ResourceBreaks.setPanicType(actor, Holder.direct(ResourceBreakTestTypes.PANIC.get()));
		assertEquals("tick", events(actor));
		verify(actor).syncData(CombatAttachments.BREAK.get());
		CombatResources.resolve(actor, Map.of(Channel.SPIRIT, 40F));
		CombatResources.resolve(actor, Map.of(Channel.SPIRIT, 1F));
		assertEquals("tick depleted changed", events(actor));
		CombatResources.restore(actor, Resource.SPIRIT, 19);
		ResourceBreaks.setPanicType(actor, PanicTypes.PANIC);
		assertEquals(ResourceBreakTestTypes.PANIC, ResourceBreaks.snapshot(actor).panicType().orElseThrow());
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(actor));
		CombatResources.restore(actor, Resource.SPIRIT, 1);
		assertEquals("tick depleted changed changed tick recovered changed", events(actor));
		ResourceBreaks.setPanicType(actor, PanicTypes.PANIC);
		assertEquals(PanicTypes.PANIC, ResourceBreaks.snapshot(actor).panicType().orElseThrow());
	}

	@Test void customQueriesDriveBothDamagePathsEvenBeforePanic() {
		var victim = entity(level);
		when(victim.getAttributeValue(CombatAttributes.PHYSICAL)).thenReturn(1D);
		when(victim.getAttributeValue(CombatAttributes.DAMAGE_TAKEN)).thenReturn(1D);
		var source = mock(DamageSource.class, withSettings().mockMaker(MockMakers.INLINE));
		when(source.getEntity()).thenReturn(actor);
		ResourceBreaks.setPanicType(actor, ResourceBreakTestTypes.PANIC);
		assertEquals(12, CombatResources.resolve(victim, actor, Map.of(Channel.PHYSICS, 8F)));
		var normal = NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(victim, new DamageContainer(source, 8)));
		assertEquals(12, normal.getAmount());
		CombatResources.resolve(actor, Map.of(Channel.SPIRIT, 21F));
		assertFalse(ResourceBreaks.snapshot(actor).panicBroken());
		assertTrue(ResourceBreaks.preventsCombat(actor));
		assertEquals(0, CombatResources.resolve(victim, actor, Map.of(Channel.PHYSICS, 8F, Channel.SPIRIT, 6F)));
		assertEquals(20, CombatResources.balance(victim, Resource.SPIRIT));
		assertTrue(NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(victim, new DamageContainer(source, 8))).isCanceled());
	}

	@Test void builtinPanicStopsAProjectileOnceAndRestoresMovementAtZero() {
		var speed = new AttributeInstance(Attributes.MOVEMENT_SPEED, ignored -> {});
		speed.setBaseValue(1);
		when(actor.getAttribute(Attributes.MOVEMENT_SPEED)).thenReturn(speed);
		when(actor.isUsingItem()).thenReturn(true);
		when(actor.getUseItem()).thenReturn(new ItemStack(Holder.direct(Items.BOW, DataComponentMap.EMPTY)));
		CombatResources.resolve(actor, Map.of(Channel.SPIRIT, 40F));
		assertEquals(0.5, speed.getValue());
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(actor));
		CombatResources.restore(actor, Resource.SPIRIT, 19);
		assertEquals(0.5, speed.getValue());
		verify(actor).stopUsingItem();
		CombatResources.restore(actor, Resource.SPIRIT, 1);
		assertEquals(1, speed.getValue());
	}

	@Test void changingLowPanicTypeClearsOnlyThePreviousBuiltinModifier() {
		var taken = new AttributeInstance(CombatAttributes.DAMAGE_TAKEN, ignored -> {});
		when(actor.getAttribute(CombatAttributes.DAMAGE_TAKEN)).thenReturn(taken);
		ResourceBreaks.setPanicType(actor, PanicTypes.AGITATED);
		CombatResources.resolve(actor, Map.of(Channel.SPIRIT, 21F));
		assertEquals(1.15, taken.getValue(), 1e-6);
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(actor));
		assertEquals(1.15, taken.getValue(), 1e-6);
		ResourceBreaks.setPanicType(actor, ResourceBreakTestTypes.PANIC);
		assertEquals(1, taken.getValue());
		assertEquals(1.5F, ResourceBreaks.outgoing(actor));
	}

	@Test void soulUsesOneRegisteredPenaltyAndLocksUntilFullRecovery() {
		var health = new AttributeInstance(Attributes.MAX_HEALTH, ignored -> {});
		health.setBaseValue(100);
		var taken = new AttributeInstance(CombatAttributes.DAMAGE_TAKEN, ignored -> {});
		when(actor.getAttribute(Attributes.MAX_HEALTH)).thenReturn(health);
		when(actor.getMaxHealth()).thenAnswer(call -> (float) health.getValue());
		when(actor.getHealth()).thenReturn(100F);
		when(actor.getAttribute(CombatAttributes.DAMAGE_TAKEN)).thenReturn(taken);
		ResourceBreaks.setSoulType(actor, ResourceBreakTestTypes.SOUL);
		CombatResources.resolve(actor, Map.of(Channel.THE_SOUL, 10F));
		assertEquals(87.5, health.getValue());
		assertFalse(ResourceBreaks.snapshot(actor).soulBroken());
		ResourceBreaks.setSoulType(actor, SoulTypes.FINAL_CURTAIN);
		assertEquals(ResourceBreakTestTypes.SOUL, ResourceBreaks.snapshot(actor).soulType().orElseThrow());
		assertEquals(18.75F, CombatResources.resolve(actor, Map.of(Channel.THE_SOUL, 15F)));
		verify(actor).setHealth(75F);
		assertEquals(1.4, taken.getValue(), 1e-6);
		verify(actor).addEffect(argThat(effect -> effect.getEffect().equals(MobEffects.WEAKNESS)
				&& effect.getAmplifier() == 2 && effect.getDuration() == 2));
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(actor));
		assertEquals(75, health.getValue());
		assertEquals(1.4, taken.getValue(), 1e-6);
		CombatResources.restore(actor, Resource.SOUL, 10);
		assertEquals(87.5, health.getValue());
		assertTrue(ResourceBreaks.snapshot(actor).soulBroken());
		assertEquals(1.4, taken.getValue(), 1e-6);
		ResourceBreaks.setSoulType(actor, SoulTypes.FRACTURED_ECHO);
		assertEquals(ResourceBreakTestTypes.SOUL, ResourceBreaks.snapshot(actor).soulType().orElseThrow());
		CombatResources.restore(actor, Resource.SOUL, 10);
		assertEquals(100, health.getValue());
		assertEquals(1, taken.getValue());
		assertEquals(0L, actor.getData(CombatAttachments.RECOVERY).longValue());
		ResourceBreaks.setSoulType(actor, SoulTypes.FRACTURED_ECHO);
		assertEquals(SoulTypes.FRACTURED_ECHO, ResourceBreaks.snapshot(actor).soulType().orElseThrow());
	}

	@Test void firstAssignmentWhileBrokenSurvivesAttachmentReloadWithoutReplayingDepletion() {
		var state = new CompoundTag();
		state.putString("extension", "retained");
		state.putBoolean("panic_broken", true);
		state.putBoolean("soul_broken", true);
		actor.setData(CombatAttachments.BREAK, state);
		actor.setData(CombatAttachments.RESOURCES, new CombatAttachments.Balances(-5, 0, 10, 10));
		actor.setData(CombatAttachments.RECOVERY, 900L);
		ResourceBreaks.setPanicType(actor, ResourceBreakTestTypes.PANIC);
		assertTrue(ResourceBreaks.snapshot(actor).soulType().isEmpty());
		ResourceBreaks.setSoulType(actor, ResourceBreakTestTypes.SOUL);
		assertEquals("depleted tick tick", events(actor));
		assertEquals(0.25, ResourceBreaks.snapshot(actor).soulHealthPenaltyRatio());
		assertFalse(state.contains("panic_type"));

		var problems = new ProblemReporter.Collector();
		var output = TagValueOutput.createWithContext(problems, RegistryAccess.EMPTY);
		actor.serializeAttachments(output);
		var loaded = entity(level);
		var saved = new AttachmentHolder.AsField(loaded);
		saved.deserializeInternal(RegistryAccess.EMPTY, TagValueInput.create(problems, RegistryAccess.EMPTY, output.buildResult()));
		assertTrue(problems.isEmpty());
		loaded.setData(CombatAttachments.BREAK, saved.getExistingDataOrNull(CombatAttachments.BREAK));
		loaded.setData(CombatAttachments.RESOURCES, saved.getExistingDataOrNull(CombatAttachments.RESOURCES));
		loaded.setData(CombatAttachments.RECOVERY, saved.getExistingDataOrNull(CombatAttachments.RECOVERY));
		clearInvocations(loaded);
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(loaded, level, true));
		assertEquals("tick", events(loaded));
		assertEquals(-10, CombatResources.balance(loaded, Resource.SPIRIT));
		assertEquals(ResourceBreaks.snapshot(actor), ResourceBreaks.snapshot(loaded));
		assertEquals(900L, loaded.getData(CombatAttachments.RECOVERY).longValue());
		verify(loaded, never()).syncData(CombatAttachments.BREAK.get());
		CombatResources.restore(loaded, Resource.SPIRIT, 10);
		assertEquals("tick recovered changed", events(loaded));
		assertEquals("retained", loaded.getData(CombatAttachments.BREAK).getStringOr("extension", ""));
	}

	@Test void missingProvidersKeepTheirIdsAcrossJoinExplicitAssignmentAndRecovery() {
		var state = new CompoundTag();
		state.putString("panic_type", "lobecorp:retired");
		state.putString("soul_type", "missing:echo");
		state.putString("extension", "private");
		actor.setData(CombatAttachments.BREAK, state);
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(actor, level, true));
		ResourceBreaks.setPanicType(actor, PanicTypes.AGITATED);
		ResourceBreaks.setSoulType(actor, SoulTypes.FRACTURED_ECHO);
		CombatResources.resolve(actor, Map.of(Channel.SPIRIT, 40F, Channel.THE_SOUL, 20F));
		var snapshot = ResourceBreaks.snapshot(actor);
		assertTrue(snapshot.panicBroken());
		assertTrue(snapshot.soulBroken());
		assertFalse(snapshot.panicType().orElseThrow().isBound());
		assertFalse(snapshot.soulType().orElseThrow().isBound());
		assertFalse(ResourceBreaks.preventsCombat(actor));
		assertEquals(1, ResourceBreaks.outgoing(actor));
		assertEquals(0, snapshot.soulHealthPenaltyRatio());
		CombatResources.restore(actor, Resource.SPIRIT, 20);
		CombatResources.restore(actor, Resource.SOUL, 20);
		var restored = actor.getData(CombatAttachments.BREAK);
		assertEquals("lobecorp:retired", restored.getStringOr("panic_type", ""));
		assertEquals("missing:echo", restored.getStringOr("soul_type", ""));
		assertEquals("private", restored.getStringOr("extension", ""));
	}
}
