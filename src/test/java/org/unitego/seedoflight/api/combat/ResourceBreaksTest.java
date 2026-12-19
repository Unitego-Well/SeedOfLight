package org.unitego.seedoflight.api.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.unitego.seedoflight.api.control.Stun;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResourceBreaksTest {
	@Test void thirdStunLevelInterruptsAnActionWithoutChangingTheSavedAiFlag() {
		var actor = mock(net.minecraft.world.entity.Mob.class, withSettings().extraInterfaces(Stun.Interruptible.class));
		when(actor.level()).thenReturn(level);
		Stun.EFFECT.get().onEffectStarted(actor, 1);
		verify((Stun.Interruptible) actor, never()).interruptForStun();
		Stun.EFFECT.get().onEffectStarted(actor, 2);
		verify((Stun.Interruptible) actor).interruptForStun();
		verify(actor).stopUsingItem();
		verify(actor, never()).setNoAi(anyBoolean());
	}

	@Test void thirdStunLevelStopsOrdinaryUseAndAllowsMiningAbort() {
		var player = mock(ServerPlayer.class, withSettings().mockMaker(MockMakers.INLINE));
		when(player.level()).thenReturn(level);
		when(player.blockPosition()).thenReturn(BlockPos.ZERO);
		when(player.getItemInHand(InteractionHand.MAIN_HAND)).thenReturn(ItemStack.EMPTY);
		var second = new MobEffectInstance(Stun.EFFECT, 10, 1);
		var third = new MobEffectInstance(Stun.EFFECT, 10, 2);
		when(player.getEffect(Stun.EFFECT)).thenReturn(second);
		assertFalse(NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Start(player, ItemStack.EMPTY, InteractionHand.MAIN_HAND, 20)).isCanceled());
		when(player.getEffect(Stun.EFFECT)).thenReturn(third);
		assertTrue(NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Start(player, ItemStack.EMPTY, InteractionHand.MAIN_HAND, 20)).isCanceled());
		assertTrue(NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Tick(player, ItemStack.EMPTY, 15)).isCanceled());
		verify(player).stopUsingItem();
		assertTrue(NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Stop(player, ItemStack.EMPTY, 15)).isCanceled());
		var click = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
		assertTrue(click.isCanceled());
		assertSame(InteractionResult.FAIL, click.getCancellationResult());
		assertTrue(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.LeftClickBlock(player, BlockPos.ZERO,
				Direction.UP, PlayerInteractEvent.LeftClickBlock.Action.START)).isCanceled());
		assertFalse(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.LeftClickBlock(player, BlockPos.ZERO,
				Direction.UP, PlayerInteractEvent.LeftClickBlock.Action.ABORT)).isCanceled());
	}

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

	@Test void firstJoinSetsBothPoolsOnceBeforeVirtuesAndKeepsFullBalancesLazy() {
		var mind = new AttributeInstance(CombatAttributes.MAX_RATIONALITY, ignored -> {});
		var soul = new AttributeInstance(CombatAttributes.MAX_SOUL, ignored -> {});
		when(target.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(mind);
		when(target.getAttribute(CombatAttributes.MAX_SOUL)).thenReturn(soul);
		when(target.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenAnswer(call -> mind.getValue());
		when(target.getAttributeValue(CombatAttributes.MAX_SOUL)).thenAnswer(call -> soul.getValue());
		when(target.getMaxHealth()).thenReturn(75F);
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(target, level, false));
		assertEquals(37.5, CombatResources.balance(target, Resource.SPIRIT));
		assertEquals(37.5, CombatResources.balance(target, Resource.SOUL));
		assertFalse(data.contains("containment:rationality"));
		when(target.getMaxHealth()).thenReturn(100F);
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(target, level, false));
		assertEquals(37.5, mind.getBaseValue());
		assertEquals(37.5, soul.getBaseValue());
	}

	@Test void diskLoadFollowedByTransferKeepsEarlierMaxima() {
		var maximum = target.getAttribute(CombatAttributes.MAX_RATIONALITY);
		when(target.getMaxHealth()).thenReturn(75F);
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(target, level, true));
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(target, level, false));
		verify(maximum, never()).setBaseValue(anyDouble());
	}

	private void enableRecovery() {
		var clock = new ResourceRecovery();
		when(target.hasData(CombatAttachments.BREAK)).thenReturn(true);
		when(target.getExistingDataOrNull(CombatAttachments.RECOVERY_CLOCK)).thenReturn(clock);
		when(target.getAttributeValue(CombatAttributes.RATIONALITY_RECOVERY_AMOUNT)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.SOUL_RECOVERY_AMOUNT)).thenReturn(1D);
		when(target.getAttributeValue(CombatAttributes.RATIONALITY_RECOVERY_INTERVAL)).thenReturn(0.5D);
		when(target.getAttributeValue(CombatAttributes.SOUL_RECOVERY_INTERVAL)).thenReturn(0.5D);
		when(target.getAttributeValue(CombatAttributes.RATIONALITY_RECOVERY_DELAY)).thenReturn(10D);
		when(target.getAttributeValue(CombatAttributes.SOUL_RECOVERY_DELAY)).thenReturn(10D);
	}

	private void tick(long now) {
		when(level.getGameTime()).thenReturn(now);
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(target));
	}

	@Test void oldBalancesWithoutTimestampRecoverOnlyOnScheduledServerTicks() {
		enableRecovery();
		var saved = new CombatAttachments.Balances(5, 4, 10, 10);
		when(target.getExistingDataOrNull(CombatAttachments.RESOURCES)).thenReturn(saved);
		when(target.getAttributeValue(CombatAttributes.RATIONALITY_RECOVERY_INTERVAL)).thenReturn(0.51D);
		when(target.getAttributeValue(CombatAttributes.RATIONALITY_RECOVERY_AMOUNT)).thenReturn(2D);
		until = 900;
		state.putBoolean("soul_broken", true);
		tick(100);
		tick(110);
		verify(target, never()).setData(eq(CombatAttachments.RESOURCES), any(CombatAttachments.Balances.class));
		tick(111);
		verify(target).setData(CombatAttachments.RESOURCES, new CombatAttachments.Balances(12.2F, 4, 20, 10));
		assertEquals(900, until);
	}

	@Test void damageExtendsBothDelaysAndReadingAloneNeverRecovers() {
		enableRecovery();
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 10F));
		tick(150);
		CombatResources.resolve(target, Map.of(Channel.THE_SOUL, 10F));
		tick(349);
		assertEquals(10, CombatResources.balance(target, Resource.SPIRIT));
		tick(350);
		assertEquals(11.2F, CombatResources.balance(target, Resource.SPIRIT), 1e-5F);
		assertEquals(11.2F, CombatResources.balance(target, Resource.SOUL), 1e-5F);
		tick(359);
		assertEquals(11.2F, CombatResources.balance(target, Resource.SOUL), 1e-5F);
		tick(360);
		when(level.getGameTime()).thenReturn(6000L);
		assertEquals(12.4F, CombatResources.balance(target, Resource.SPIRIT), 1e-5F);
	}

	@Test void bossIgnoresOrdinaryDelayButWaitsForDepletionAndCannotAutoHealNegativeMind() {
		enableRecovery();
		when(target.is(Tags.EntityTypes.BOSSES)).thenReturn(true);
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 10F, Channel.THE_SOUL, 20F));
		tick(1);
		tick(10);
		assertEquals(10, CombatResources.balance(target, Resource.SPIRIT));
		tick(11);
		assertEquals(12, CombatResources.balance(target, Resource.SPIRIT));
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 13F));
		tick(599);
		assertEquals(0, CombatResources.balance(target, Resource.SOUL));
		tick(600);
		assertEquals(2, CombatResources.balance(target, Resource.SOUL));
		assertEquals(-1, CombatResources.balance(target, Resource.SPIRIT));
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
		assertEquals(0.8F, ResourceBreaks.outgoing(target));
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 19F));
		assertEquals(0.6F, ResourceBreaks.outgoing(target));
		assertFalse(ResourceBreaks.preventsCombat(target));
		state.putString("panic_type", "lobecorp:agitated");
		assertEquals(1.3F, ResourceBreaks.outgoing(target));
		CombatResources.restore(target, Resource.SPIRIT, 20);
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 1F));
		assertEquals(1.15F, ResourceBreaks.outgoing(target));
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
		ResourceBreaks.setSoulType(target, SoulTypes.FRACTURED_ECHO);
		CombatResources.resolve(target, Map.of(Channel.THE_SOUL, 10F));
		assertEquals(0.25, ResourceBreaks.snapshot(target).soulHealthPenaltyRatio());
		assertEquals(75, health.getValue());
		state.putString("soul_type", "extra:unknown");
		CombatResources.resolve(target, Map.of(Channel.THE_SOUL, 10F));
		assertEquals(0, ResourceBreaks.snapshot(target).soulHealthPenaltyRatio());
		assertEquals(100, health.getValue());
	}
}
