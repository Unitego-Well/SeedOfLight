package org.unitego.seedoflight.api.virtual;

import io.netty.buffer.Unpooled;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.transform.LcTransform;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VirtualSpaceTest {
	private static final DeferredHolder<AttachmentType<?>, AttachmentType<VirtualSpace>> SPACE =
			DeferredHolder.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Identifier.parse("seed_of_light:virtual_space"));
	private static final DeferredHolder<AttachmentType<?>, AttachmentType<List<VirtualView>>> VIEWS =
			DeferredHolder.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Identifier.parse("seed_of_light:virtual_views"));
	private static final Identifier TRACE = Identifier.parse("example:trace");
	private static final ChunkTrackingView TRACKED = ChunkTrackingView.of(ChunkPos.ZERO, 4);

	@Test void viewsBoundPredictionAndRefreshOnMotionOrDimensionChanges() {
		var dimension = Identifier.withDefaultNamespace("overworld");
		var velocity = new Vec3(2, 0, 0);
		var view = new VirtualView(1, Identifier.parse("example:star"), dimension, 50, 80, Vec3.ZERO, velocity);
		var buffer = Unpooled.buffer();
		try {
			VirtualView.CODEC.encode(buffer, view);
			assertEquals(view, VirtualView.CODEC.decode(buffer));
		} finally {
			buffer.release();
		}
		assertEquals(Vec3.ZERO, view.sample(49, 0));
		assertEquals(new Vec3(10, 0, 0), view.sample(60, 0));
		assertFalse(view.needsUpdate(dimension, 54, velocity.scale(4), velocity));
		assertTrue(view.needsUpdate(dimension, 54, velocity.scale(4).add(0, 1, 0), velocity));
		assertTrue(view.needsUpdate(dimension, 55, velocity.scale(5), velocity));
		assertTrue(view.needsUpdate(dimension, 51, velocity, Vec3.ZERO));
		assertTrue(view.needsUpdate(Identifier.withDefaultNamespace("the_end"), 51, velocity, velocity));
	}

	@Test void lateTrackingAndChunkReentryStartAtTheCurrentFlightWithoutResettingOtherPlayers() {
		var level = serverLevel();
		var first = observer(level, TRACKED);
		var second = observer(level, ChunkTrackingView.EMPTY);
		when(level.players()).thenReturn(List.of(first, second));

		try (var space = VirtualSpace.of(level)) {
			space.spawn(LcTransform.identity(), 20, () -> true, node -> {
				node.moveTo(new Vec3(node.age() * 3, 0, 0));
				return true;
			}).track(TRACE, 64);
			tick(level, 100);
			var original = VirtualSpace.views(first);
			assertEquals(100, original.getFirst().tick());
			assertTrue(VirtualSpace.views(second).isEmpty());

			when(second.getChunkTrackingView()).thenReturn(TRACKED);
			tick(level, 101);
			var joined = VirtualSpace.views(second).getFirst();
			assertEquals(101, joined.tick());
			assertEquals(new Vec3(6, 0, 0), joined.position());
			assertEquals(119, joined.expires());
			assertSame(original, VirtualSpace.views(first));

			when(second.getChunkTrackingView()).thenReturn(ChunkTrackingView.EMPTY);
			tick(level, 102);
			assertTrue(VirtualSpace.views(second).isEmpty());
			when(second.getChunkTrackingView()).thenReturn(TRACKED);
			tick(level, 103);
			var restored = VirtualSpace.views(second);
			assertEquals(103, restored.getFirst().tick());
			assertEquals(new Vec3(12, 0, 0), restored.getFirst().position());
			assertEquals(new Vec3(24, 0, 0), restored.getFirst().sample(107, 0));

			tick(level, 104);
			assertSame(original, VirtualSpace.views(first));
			tick(level, 105);
			assertEquals(105, VirtualSpace.views(first).getFirst().tick());
			assertSame(restored, VirtualSpace.views(second));
			NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(second, Level.OVERWORLD, Level.NETHER));
			assertTrue(VirtualSpace.views(second).isEmpty());
			assertFalse(VirtualSpace.views(first).isEmpty());
		}
	}

	@Test void stationaryRelocationRangeAndReplacementArePublishedWithoutWaitingForCorrection() {
		var level = serverLevel();
		var player = observer(level, TRACKED);
		when(level.players()).thenReturn(List.of(player));

		try (var space = VirtualSpace.of(level)) {
			var node = space.spawn(LcTransform.identity(), 20, () -> true, _ -> true).track(TRACE, 16);
			tick(level, 10);
			node.moveTo(new Vec3(16, 0, 0));
			tick(level, 11);
			var moved = VirtualSpace.views(player);
			assertEquals(new Vec3(16, 0, 0), moved.getFirst().sample(13, 0));
			assertEquals(Vec3.ZERO, moved.getFirst().velocity());
			tick(level, 12);
			assertSame(moved, VirtualSpace.views(player));

			node.moveTo(new Vec3(17, 0, 0));
			tick(level, 13);
			assertTrue(VirtualSpace.views(player).isEmpty());
			node.moveTo(Vec3.ZERO);
			tick(level, 14);
			assertEquals(node.id(), VirtualSpace.views(player).getFirst().id());
			node.close();
			var replacement = space.spawn(LcTransform.identity(), 15, () -> true, _ -> true).track(TRACE, 16);
			tick(level, 15);
			assertEquals(replacement.id(), VirtualSpace.views(player).getFirst().id());
			assertEquals(29, VirtualSpace.views(player).getFirst().expires());

			var changed = Identifier.parse("example:changed");
			replacement.track(changed, 16);
			tick(level, 16);
			assertEquals(changed, VirtualSpace.views(player).getFirst().type());
			tick(level, 40);
			assertEquals(52, VirtualSpace.views(player).getFirst().expires());
			replacement.close();
			tick(level, 41);
			assertTrue(VirtualSpace.views(player).isEmpty());
		}
	}

	private static ServerLevel serverLevel() {
		var server = mock(MinecraftServer.class);
		var level = mock(ServerLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		var space = new VirtualSpace();
		doReturn(true).when(server).isSameThread();
		when(level.getServer()).thenReturn(server);
		when(level.dimension()).thenReturn(Level.OVERWORLD);
		when(level.getData(SPACE)).thenReturn(space);
		when(level.getExistingDataOrNull(SPACE)).thenReturn(space);
		return level;
	}

	private static ServerPlayer observer(ServerLevel level, ChunkTrackingView chunks) {
		var player = mock(ServerPlayer.class, withSettings().mockMaker(MockMakers.INLINE));
		var views = new AtomicReference<List<VirtualView>>();
		when(player.level()).thenReturn(level);
		when(player.getChunkTrackingView()).thenReturn(chunks);
		when(player.distanceToSqr(any(Vec3.class))).thenAnswer(call -> call.<Vec3>getArgument(0).lengthSqr());
		when(player.getExistingDataOrNull(VIEWS)).thenAnswer(call -> views.get());
		doAnswer(call -> views.getAndSet(call.getArgument(1))).when(player).setData(eq(VIEWS), anyList());
		doAnswer(call -> views.getAndSet(null)).when(player).removeData(VIEWS);
		return player;
	}

	private static void tick(ServerLevel level, long now) {
		when(level.getGameTime()).thenReturn(now);
		NeoForge.EVENT_BUS.post(new LevelTickEvent.Post(() -> true, level));
	}

	@Test void childrenFollowAndVanishWithUnavailableHost() {
		var present = new AtomicBoolean(true);
		try (var space = new VirtualSpace()) {
			var root = space.spawn(LcTransform.identity(), 20, present::get, node -> {
				node.moveTo(new Vec3(node.age(), 0, 0));
				return true;
			});
			var child = root.attach(LcTransform.identity(), 20, node -> true);
			var nested = child.attach(LcTransform.identity(), 20, node -> true);
			space.tick();
			space.tick();
			assertEquals(new Vec3(1, 0, 0), nested.previous().position());
			assertEquals(new Vec3(2, 0, 0), nested.world().position());
			assertSame(child, space.find(child.id()));
			present.set(false);
			space.tick();
			assertTrue(nested.removed());
			assertEquals(0, space.size());
			assertThrows(IllegalStateException.class, () -> root.attach(LcTransform.identity(), 5, node -> true));
		}
	}

	@Test void childAttachedInsideCallbackAlwaysSeesCurrentParentPose() {
		try (var space = new VirtualSpace()) {
			var attached = new AtomicReference<VirtualSpace.Node>();
			space.spawn(LcTransform.identity(), 4, () -> true, parent -> {
				parent.moveTo(new Vec3(parent.age(), 0, 0));
				if (parent.age() == 1) attached.set(parent.attach(LcTransform.identity(), 10, child -> true));
				return true;
			});
			space.tick();
			var child = attached.get();
			assertEquals(0, child.age());
			space.tick();
			assertEquals(new Vec3(2, 0, 0), child.world().position());
			space.tick();
			assertEquals(new Vec3(3, 0, 0), child.world().position());
			space.tick();
			assertTrue(child.removed());
			assertEquals(2, child.age());
		}
	}

	@Test void staticDescendantsReusePosesUntilAnAncestorOrLocalOffsetChanges() {
		try (var space = new VirtualSpace()) {
			var root = space.spawn(LcTransform.identity(), 10, () -> true, node -> true);
			var child = root.attach(LcTransform.identity(), 10, node -> true);
			var leaf = child.attach(LcTransform.identity(), 10, node -> true);
			var initial = leaf.world();
			space.tick();
			assertSame(initial, leaf.world());
			child.moveTo(new Vec3(0, 2, 0));
			space.tick();
			assertSame(initial, leaf.previous());
			assertEquals(new Vec3(0, 2, 0), leaf.world().position());
			root.moveTo(new Vec3(3, 0, 0));
			space.tick();
			assertEquals(new Vec3(3, 2, 0), leaf.world().position());
			space.tick();
			assertSame(leaf.previous(), leaf.world());
			assertEquals(4, leaf.age());
		}
	}

	@Test void additionsWaitForNextTickAndLastTickStillRuns() {
		try (var space = new VirtualSpace()) {
			var created = new AtomicBoolean();
			var first = space.spawn(LcTransform.identity(), 1, () -> true, node -> {
				node.attach(LcTransform.identity(), 5, child -> fail("Orphan advanced"));
				space.spawn(LcTransform.identity(), 1, () -> true, other -> created.compareAndSet(false, true));
				return true;
			});
			space.tick();
			assertTrue(first.removed());
			assertFalse(created.get());
			assertEquals(1, space.size());
			space.tick();
			assertTrue(created.get());
			assertEquals(0, space.size());
		}
	}

	@Test void failureAndWorldClosureCannotLeaveLiveChildren() {
		var space = new VirtualSpace();
		var root = space.spawn(LcTransform.identity(), 5, () -> true, node -> { throw new IllegalArgumentException(); });
		var child = root.attach(LcTransform.identity(), 2, node -> true);
		assertThrows(IllegalArgumentException.class, space::tick);
		assertTrue(child.removed());
		var other = space.spawn(LcTransform.identity(), 1, () -> true, node -> false);
		space.close();
		assertTrue(other.removed());
		assertThrows(IllegalStateException.class, () -> space.spawn(LcTransform.identity(), 1, () -> true, node -> true));
	}
}
