package org.unitego.seedoflight.api.virtue;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.CombatAttributes;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VirtueCloneTest {
	private final ServerPlayer original = mock(ServerPlayer.class, withSettings().mockMaker(MockMakers.INLINE));
	private final ServerPlayer replacement = mock(ServerPlayer.class, withSettings().mockMaker(MockMakers.INLINE));

	private static AttributeInstance attribute(ServerPlayer player, Holder<Attribute> key) {
		var instance = new AttributeInstance(key, ignored -> {});
		when(player.getAttribute(key)).thenReturn(instance);
		return instance;
	}

	private void assertDerived(Holder<Attribute> key, VirtueType type, double amount) {
		var instance = replacement.getAttribute(key);
		var modifier = instance.getModifier(type.modifierId());
		assertNotNull(modifier);
		assertEquals(AttributeModifier.Operation.ADD_VALUE, modifier.operation());
		assertEquals(amount, modifier.amount(), 1e-9);
		assertTrue(instance.getPermanentModifiers().isEmpty());
	}

	@Test void deathWithoutFacilitiesCopiesOnlyPermanentBonusesAndRebuildsDerivedAttributes() {
		var level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		var server = mock(MinecraftServer.class, withSettings().mockMaker(MockMakers.INLINE));
		when(replacement.level()).thenReturn(level);
		when(level.getServer()).thenReturn(server);
		when(server.isSameThread()).thenReturn(true);
		var fortitude = attribute(original, CombatAttributes.FORTITUDE);
		fortitude.setBaseValue(10);
		var permanent = new AttributeModifier(Identifier.parse("test:training"), 5,
				AttributeModifier.Operation.ADD_VALUE);
		var gear = new AttributeModifier(Identifier.parse("test:gear"), 7, AttributeModifier.Operation.ADD_VALUE);
		fortitude.addPermanentModifier(permanent);
		fortitude.addOrUpdateTransientModifier(gear);
		attribute(original, CombatAttributes.PRUDENCE).setBaseValue(20);
		attribute(original, CombatAttributes.TEMPERANCE).setBaseValue(30);
		attribute(original, CombatAttributes.JUSTICE).setBaseValue(40);
		for (var type : VirtueType.values()) attribute(replacement, type.attribute());
		var copied = replacement.getAttribute(CombatAttributes.FORTITUDE);
		copied.addPermanentModifier(new AttributeModifier(permanent.id(), 1, permanent.operation()));
		for (var key : Set.of(Attributes.MAX_HEALTH, CombatAttributes.MAX_RATIONALITY, Attributes.BLOCK_BREAK_SPEED,
				Attributes.ATTACK_KNOCKBACK, CombatAttributes.WORK_SUCCESS, CombatAttributes.WORK_SPEED,
				Attributes.MOVEMENT_SPEED, Attributes.ATTACK_SPEED, NeoForgeMod.SWIM_SPEED)) {
			attribute(replacement, key);
		}

		NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(replacement, original, true));

		assertEquals(10, copied.getBaseValue());
		assertEquals(Set.of(permanent), copied.getPermanentModifiers());
		assertNull(copied.getModifier(gear.id()));
		assertEquals(22, fortitude.getValue());
		assertDerived(Attributes.MAX_HEALTH, VirtueType.FORTITUDE, 15);
		assertDerived(CombatAttributes.MAX_RATIONALITY, VirtueType.PRUDENCE, 20);
		assertDerived(Attributes.BLOCK_BREAK_SPEED, VirtueType.TEMPERANCE, 0.6);
		assertDerived(Attributes.ATTACK_KNOCKBACK, VirtueType.TEMPERANCE, 0.45);
		assertDerived(CombatAttributes.WORK_SUCCESS, VirtueType.TEMPERANCE, 15);
		assertDerived(CombatAttributes.WORK_SPEED, VirtueType.TEMPERANCE, 30);
		assertDerived(Attributes.MOVEMENT_SPEED, VirtueType.JUSTICE, 0.04);
		assertDerived(Attributes.ATTACK_SPEED, VirtueType.JUSTICE, 0.4);
		assertDerived(NeoForgeMod.SWIM_SPEED, VirtueType.JUSTICE, 0.4);
	}
}
