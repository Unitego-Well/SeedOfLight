package org.unitego.seedoflight.api.hitbox;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.hitbox.HitboxGeometry.Pose;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ServerHitboxTest {
	private static final Pose AREA = new Pose(new SphereSize(3), Vec3.ZERO, Vec3.ZERO);
	private static final BlockHitResult CLEAR = BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO);
	private final ServerLevel level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
	private final LivingEntity source = mob(Vec3.ZERO);
	private final List<LivingEntity> candidates = new ArrayList<>();

	@BeforeEach void setup() {
		when(source.getMainHandItem()).thenReturn(ItemStack.EMPTY);
		when(level.clip(any(ClipContext.class))).thenReturn(CLEAR);
		when(level.getEntitiesOfClass(eq(LivingEntity.class), any(), any())).thenAnswer(call -> {
			AABB bounds = call.getArgument(1);
			Predicate<LivingEntity> filter = call.getArgument(2);
			return candidates.stream().filter(mob -> bounds.intersects(mob.getBoundingBox())).filter(filter).toList();
		});
	}

	private LivingEntity mob(Vec3 center) {
		var mob = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		when(mob.getUUID()).thenReturn(UUID.randomUUID());
		when(mob.level()).thenReturn(level);
		when(mob.isAlive()).thenReturn(true);
		when(mob.getBoundingBox()).thenReturn(AABB.ofSize(center, 0.2, 0.2, 0.2));
		return mob;
	}

	@Test void sweepsBetweenPosesAndRejectsTheEmptyCornerOfTheCombinedBounds() {
		var crossing = mob(new Vec3(2, 0, 2));
		var corner = mob(new Vec3(0, 0, 4));
		candidates.addAll(List.of(corner, crossing));
		var size = new BoxSize(0.5, 1, 0.5);
		var start = new Pose(size, Vec3.ZERO, Vec3.ZERO);
		var end = new Pose(size, new Vec3(4, 0, 4), Vec3.ZERO);
		var hits = new ArrayList<LivingEntity>();
		try (var box = new ServerHitbox(level, source, _ -> true)) {
			box.sweep(start, (target, _) -> hits.add(target));
			assertTrue(hits.isEmpty());
			box.sweep(end, (target, point) -> {
				assertTrue(target.getBoundingBox().contains(point));
				return hits.add(target);
			});
			assertEquals(List.of(crossing), hits);
		}
	}

	@Test void blockedAndFailedAttemptsCanRetryUntilFirstSuccessForTheUuid() {
		var victim = mob(new Vec3(1, 0, 0));
		candidates.add(victim);
		var wall = new BlockHitResult(Vec3.ZERO, Direction.NORTH, BlockPos.ZERO, false);
		when(level.clip(any(ClipContext.class))).thenReturn(wall);
		var attempts = new ArrayList<LivingEntity>();
		try (var box = new ServerHitbox(level, source, _ -> true)) {
			box.sweep(AREA, (target, _) -> attempts.add(target));
			assertTrue(attempts.isEmpty());
			when(level.clip(any(ClipContext.class))).thenReturn(wall, CLEAR);
			box.sweep(AREA, (target, _) -> {
				attempts.add(target);
				return false;
			});
			box.sweep(AREA, (target, _) -> attempts.add(target));
			var replacement = mob(Vec3.ZERO);
			var id = victim.getUUID();
			when(replacement.getUUID()).thenReturn(id);
			candidates.set(0, replacement);
			box.sweep(AREA, (target, _) -> attempts.add(target));
			assertEquals(List.of(victim, victim), attempts);
		}
	}

	@Test void nearestEffectCanInvalidateLaterCandidatesBeforeTheyAreProcessed() {
		var near = mob(new Vec3(1, 0, 0));
		var invalidated = mob(new Vec3(1.5, 0, 0));
		var far = mob(new Vec3(2, 0, 0));
		var dead = mob(Vec3.ZERO);
		var removed = mob(Vec3.ZERO);
		var spectator = mob(Vec3.ZERO);
		var other = mob(Vec3.ZERO);
		when(dead.isAlive()).thenReturn(false);
		when(removed.isRemoved()).thenReturn(true);
		when(spectator.isSpectator()).thenReturn(true);
		when(other.level()).thenReturn(mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE)));
		candidates.addAll(List.of(far, invalidated, near, source, dead, removed, spectator, other));
		var hits = new ArrayList<LivingEntity>();
		try (var box = new ServerHitbox(level, source, target -> target != invalidated || !hits.contains(near))) {
			box.sweep(AREA, (target, _) -> hits.add(target));
			assertEquals(List.of(near, far), hits);
		}
	}

	@Test void sourceRemovalDuringCandidateRecheckStopsTheCurrentContact() {
		var near = mob(Vec3.ZERO);
		var far = mob(new Vec3(1, 0, 0));
		candidates.addAll(List.of(far, near));
		var hits = new ArrayList<LivingEntity>();
		try (var box = new ServerHitbox(level, source, target -> {
			if (target == far && hits.contains(near)) when(source.isRemoved()).thenReturn(true);
			return true;
		})) {
			box.sweep(AREA, (target, _) -> hits.add(target));
			assertEquals(List.of(near), hits);
			assertFalse(box.active());
		}
	}

	@Test void leavingDuringTheLastFailedEffectCannotResumeTheWindowOnReturn() {
		candidates.add(mob(Vec3.ZERO));
		var other = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		try (var box = new ServerHitbox(level, source, _ -> true)) {
			box.sweep(AREA, (_, _) -> {
				when(source.level()).thenReturn(other);
				return false;
			});
			when(source.level()).thenReturn(level);
			assertFalse(box.active());
		}
	}

	@Test void closingDuringAnEffectOrChangingWorldEndsTheWindowPermanently() {
		var near = mob(Vec3.ZERO);
		var far = mob(new Vec3(1, 0, 0));
		candidates.addAll(List.of(near, far));
		var hits = new ArrayList<LivingEntity>();
		var box = new ServerHitbox(level, source, _ -> true);
		box.sweep(AREA, (target, _) -> {
			box.close();
			return hits.add(target);
		});
		box.close();
		box.sweep(AREA, (target, _) -> hits.add(target));
		assertFalse(box.active());
		assertEquals(List.of(near), hits);
		try (var next = new ServerHitbox(level, source, _ -> true)) {
			when(source.level()).thenReturn(mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE)));
			next.sweep(AREA, (target, _) -> hits.add(target));
			when(source.level()).thenReturn(level);
			next.sweep(AREA, (target, _) -> hits.add(target));
			assertFalse(next.active());
			assertEquals(List.of(near), hits);
		}
	}
}
