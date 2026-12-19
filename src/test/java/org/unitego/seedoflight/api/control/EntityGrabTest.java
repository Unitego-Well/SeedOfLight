package org.unitego.seedoflight.api.control;

import io.netty.buffer.Unpooled;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.CombatAttachments;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EntityGrabTest {
	private final ServerLevel level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));

	private LivingEntity mob() {
		var entity = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		var state = new EntityGrabState();
		when(entity.level()).thenReturn(level);
		when(entity.getUUID()).thenReturn(UUID.randomUUID());
		when(entity.isAlive()).thenReturn(true);
		when(entity.position()).thenReturn(Vec3.ZERO);
		when(entity.getExistingDataOrNull(CombatAttachments.ENTITY_GRAB)).thenReturn(state);
		when(entity.getData(CombatAttachments.ENTITY_GRAB)).thenReturn(state);
		when(level.getEntity(entity.getUUID())).thenReturn(entity);
		return entity;
	}

	@Test void locksOnlyMovementAndReleasesAtPreviousAnchorThreshold() {
		var owner = mob();
		var victim = mob();
		var other = mob();
		var input = new Vec3(0, 1, 0);
		assertTrue(EntityGrabUtil.grab(owner, victim, 3));
		assertFalse(EntityGrabUtil.grab(other, victim, 3));
		assertFalse(EntityGrabUtil.grab(victim, owner, 3));
		EntityGrabUtil.release(other, victim);
		assertEquals(Vec3.ZERO, EntityGrabUtil.restrictMovement(victim, input));
		when(owner.position()).thenReturn(new Vec3(5, 0, 0));
		EntityGrabUtil.tick(owner);
		verify(victim).setPos(new Vec3(5, 0, 0));
		when(victim.position()).thenReturn(new Vec3(8, 0, 0));
		assertEquals(input, EntityGrabUtil.restrictMovement(victim, input));
		assertTrue(owner.getData(CombatAttachments.ENTITY_GRAB).heldTargets().isEmpty());
	}

	@Test void onlyGrabberAndOffsetReachClientAndCleanupReleasesAll() {
		var owner = mob();
		var first = mob();
		var second = mob();
		var offset = new Vec3(0, 1, 0);
		assertTrue(EntityGrabUtil.grab(owner, first, offset, 3));
		assertTrue(EntityGrabUtil.grab(owner, second, 3));
		var buffer = Unpooled.buffer();
		try {
			EntityGrabState.STREAM_CODEC.encode(buffer, first.getData(CombatAttachments.ENTITY_GRAB));
			var copy = EntityGrabState.STREAM_CODEC.decode(buffer);
			assertEquals(owner.getUUID(), copy.relation().grabberId());
			assertEquals(offset, copy.relation().offset());
			assertEquals(0, copy.relation().escapeDistanceSquared());
			assertTrue(copy.heldTargets().isEmpty());
		} finally {
			buffer.release();
		}
		EntityGrabUtil.clear(owner);
		EntityGrabUtil.clear(owner);
		assertNull(first.getData(CombatAttachments.ENTITY_GRAB).relation());
		assertNull(second.getData(CombatAttachments.ENTITY_GRAB).relation());
	}
}
