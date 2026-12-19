package org.unitego.seedoflight.api.combat;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentSync;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;
import org.unitego.seedoflight.events.ResourceBreakTestTypes;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CombatResourceSyncTest {
	private final ServerLevel level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
	private final LivingEntity target = entity(level);

	static LivingEntity entity(Level level) {
		// Exercise NeoForge's real attachment storage while intercepting the server's syncData calls.
		var entity = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE).defaultAnswer(call -> {
			var owner = call.getMethod().getDeclaringClass();
			if (owner == IAttachmentHolder.class || owner == AttachmentHolder.class) return call.callRealMethod();
			return RETURNS_DEFAULTS.answer(call);
		}));
		doCallRealMethod().when(entity).setData(ArgumentMatchers.<AttachmentType<Object>>any(), any());
		var maximum = mock(AttributeInstance.class, withSettings().mockMaker(MockMakers.INLINE));
		when(entity.level()).thenReturn(level);
		when(entity.isAlive()).thenReturn(true);
		doReturn(EntityType.COW).when(entity).getType();
		when(entity.getPersistentData()).thenReturn(new CompoundTag());
		when(entity.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(maximum);
		when(entity.getAttribute(CombatAttributes.MAX_SOUL)).thenReturn(maximum);
		when(entity.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(20D);
		when(entity.getAttributeValue(CombatAttributes.MAX_SOUL)).thenReturn(20D);
		when(entity.getAttributeValue(CombatAttributes.SPIRIT)).thenReturn(1D);
		when(entity.getAttributeValue(CombatAttributes.SOUL)).thenReturn(1D);
		return entity;
	}

	private LivingEntity startTracking(AttachmentType<?> balances) {
		return receive(Set.of(balances, CombatAttachments.BREAK.get()));
	}

	private LivingEntity receive(Set<AttachmentType<?>> expected) {
		var observer = mock(ServerPlayer.class, withSettings().mockMaker(MockMakers.INLINE));
		observer.connection = mock(ServerGamePacketListenerImpl.class, withSettings().mockMaker(MockMakers.INLINE));
		when(observer.connection.hasChannel(SyncAttachmentsPayload.TYPE)).thenReturn(true);
		when(observer.registryAccess()).thenReturn(RegistryAccess.EMPTY);
		var packets = new ArrayList<SyncAttachmentsPayload>();
		AttachmentSync.syncInitialEntityAttachments(target, observer, packet -> {
			var custom = assertInstanceOf(ClientboundCustomPayloadPacket.class, packet);
			packets.add(assertInstanceOf(SyncAttachmentsPayload.class, custom.payload()));
		});
		assertEquals(1, packets.size());
		var payload = packets.getFirst();
		assertEquals(expected, Set.copyOf(payload.types()));
		var clientLevel = mock(Level.class, withSettings().mockMaker(MockMakers.INLINE));
		when(clientLevel.isClientSide()).thenReturn(true);
		var client = entity(clientLevel);
		AttachmentSync.receiveSyncedDataAttachments(client, RegistryAccess.EMPTY, payload.types(), payload.syncPayload());
		return client;
	}

	@Test void shieldsPublishOnlyPoolValuesAndRetainTheCapacityAfterAbsorption() {
		var state = new CompoundTag();
		state.putString("extension", "server");
		CombatShields.write(state, Channel.EROSION, 18, 25);
		CombatShields.write(state, Channel.SPIRIT, 4, 12);
		state.getCompoundOrEmpty("spirit").putString("extension", "server");
		target.setData(CombatAttachments.SHIELDS, state);
		when(target.hasEffect(CombatShields.effect(Channel.EROSION))).thenReturn(true);
		assertEquals(0, CombatShields.absorb(target, Channel.EROSION, 3));
		var client = receive(Set.of(CombatAttachments.SHIELDS.get()));
		when(client.hasEffect(CombatShields.effect(Channel.EROSION))).thenReturn(true);
		assertEquals(15, CombatShields.remaining(client, Channel.EROSION));
		assertEquals(25, CombatShields.capacity(client, Channel.EROSION));
		assertEquals(0, CombatShields.capacity(client, Channel.SPIRIT));
		when(client.hasEffect(CombatShields.effect(Channel.SPIRIT))).thenReturn(true);
		assertEquals(4, CombatShields.remaining(client, Channel.SPIRIT));
		assertEquals(12, CombatShields.capacity(client, Channel.SPIRIT));
		var snapshot = client.getExistingDataOrNull(CombatAttachments.SHIELDS);
		assertFalse(snapshot.contains("extension"));
		assertFalse(snapshot.getCompoundOrEmpty("spirit").contains("extension"));
		assertTrue(target.getData(CombatAttachments.SHIELDS).getCompoundOrEmpty("spirit").contains("extension"));
	}

	@Test void damageAndRecoveryUpdateOnlyChangedAttachmentsAndLateObserversReceiveCurrentState() {
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 40F));
		verify(target).syncData(CombatAttachments.CURRENT_VALUES.get());
		verify(target).syncData(CombatAttachments.BREAK.get());
		var first = startTracking(CombatAttachments.CURRENT_VALUES.get());
		assertEquals(-20, CombatResources.balance(first, Resource.SPIRIT));
		assertTrue(ResourceBreaks.preventsCombat(first));
		when(first.getAttributeValue(CombatAttributes.MAX_SOUL)).thenReturn(40D);
		assertEquals(40, CombatResources.balance(first, Resource.SOUL));

		clearInvocations(target);
		CombatResources.restore(target, Resource.SPIRIT, 5);
		verify(target).syncData(CombatAttachments.CURRENT_VALUES.get());
		verify(target, never()).syncData(CombatAttachments.BREAK.get());
		CombatResources.resolve(target, Map.of(Channel.THE_SOUL, 20F));
		assertEquals(-15, target.getPersistentData().getFloatOr("containment:rationality", 0));
		assertEquals(0, target.getPersistentData().getFloatOr("containment:soul", -1));
		assertFalse(target.hasData(CombatAttachments.RESOURCES));
		assertTrue(target.hasData(CombatAttachments.RECOVERY));
		var late = startTracking(CombatAttachments.CURRENT_VALUES.get());
		assertEquals(-15, CombatResources.balance(late, Resource.SPIRIT));
		assertEquals(0, CombatResources.balance(late, Resource.SOUL));
		assertTrue(ResourceBreaks.preventsCombat(late));
		var state = late.getExistingDataOrNull(CombatAttachments.BREAK);
		assertTrue(state.getBooleanOr("soul_broken", false));
		assertEquals(0.1, state.getDoubleOr("soul_health_penalty_ratio", 0));

		clearInvocations(target);
		CombatResources.resolve(target, Map.of(Channel.THE_SOUL, 1F));
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(target));
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(target));
		verify(target, never()).syncData(CombatAttachments.CURRENT_VALUES.get());
		verify(target, never()).syncData(CombatAttachments.BREAK.get());
	}

	@Test void registeredTypesReachLateObserversWhoCannotChangeEitherAssignment() {
		ResourceBreaks.setPanicType(target, ResourceBreakTestTypes.PANIC);
		ResourceBreaks.setSoulType(target, ResourceBreakTestTypes.SOUL);
		CombatResources.resolve(target, Map.of(Channel.SPIRIT, 21F, Channel.THE_SOUL, 20F));
		var client = startTracking(CombatAttachments.CURRENT_VALUES.get());
		var received = ResourceBreaks.snapshot(client);
		assertSame(ResourceBreakTestTypes.PANIC.get(), received.panicType().orElseThrow().value());
		assertSame(ResourceBreakTestTypes.SOUL.get(), received.soulType().orElseThrow().value());
		assertFalse(received.panicBroken());
		assertTrue(received.soulBroken());
		assertEquals(0.25, received.soulHealthPenaltyRatio());
		assertTrue(ResourceBreaks.preventsCombat(client));
		ResourceBreaks.setPanicType(client, PanicTypes.PANIC);
		ResourceBreaks.setSoulType(client, SoulTypes.FINAL_CURTAIN);
		NeoForge.EVENT_BUS.post(new EntityTickEvent.Post(client));
		assertEquals(received, ResourceBreaks.snapshot(client));
		assertTrue(client.getPersistentData().isEmpty());
	}

	@Test void diskJoinPublishesAbsoluteValuesWithoutCopyingPrivateDataOrChangingServerReads() {
		var data = target.getPersistentData();
		data.putFloat("containment:rationality", -7);
		data.putFloat("containment:soul", 6);
		data.putString("private", "server");
		var state = new CompoundTag();
		state.putString("panic_type", "example:custom");
		state.putString("soul_type", "lobecorp:fractured_echo");
		state.putBoolean("panic_broken", true);
		state.putString("extension", "private");
		target.setData(CombatAttachments.BREAK, state);
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(target, level, true));
		var client = startTracking(CombatAttachments.CURRENT_VALUES.get());
		when(client.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(40D);
		assertEquals(-7, CombatResources.balance(client, Resource.SPIRIT));
		assertEquals(0.3F, CombatResources.fraction(client, Resource.SOUL));
		assertTrue(client.getPersistentData().isEmpty());
		var received = client.getExistingDataOrNull(CombatAttachments.BREAK);
		assertEquals("example:custom", received.getStringOr("panic_type", ""));
		assertEquals("lobecorp:fractured_echo", received.getStringOr("soul_type", ""));
		assertFalse(received.contains("extension"));
		assertEquals("private", state.getStringOr("extension", ""));
		data.putFloat("containment:rationality", -3);
		assertEquals(-3, CombatResources.balance(target, Resource.SPIRIT));
	}

	@Test void legacyBalancesRetainTheirRatioAndOverrideIndependentKeysOnBothSides() {
		target.getPersistentData().putFloat("containment:rationality", 9);
		target.setData(CombatAttachments.RESOURCES, new CombatAttachments.Balances(-5, 2, 10, 10));
		NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(target, level, true));
		assertEquals(-10, CombatResources.balance(target, Resource.SPIRIT));
		assertFalse(target.hasData(CombatAttachments.CURRENT_VALUES));
		var initial = startTracking(CombatAttachments.RESOURCES.get());
		assertEquals(-10, CombatResources.balance(initial, Resource.SPIRIT));
		assertEquals(4, CombatResources.balance(initial, Resource.SOUL));
		clearInvocations(target);
		CombatResources.restore(target, Resource.SOUL, 2);
		verify(target).syncData(CombatAttachments.RESOURCES.get());
		var client = startTracking(CombatAttachments.RESOURCES.get());
		when(client.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(40D);
		assertEquals(-20, CombatResources.balance(client, Resource.SPIRIT));
		assertEquals(6, CombatResources.balance(client, Resource.SOUL));
		assertEquals(9, target.getPersistentData().getFloatOr("containment:rationality", 0));
	}
}
