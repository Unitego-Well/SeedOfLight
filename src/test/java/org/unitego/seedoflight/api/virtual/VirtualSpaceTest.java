package org.unitego.seedoflight.api.virtual;

import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.Identifier;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.transform.LcTransform;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class VirtualSpaceTest {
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
		assertTrue(view.needsUpdate(dimension, 55, velocity.scale(5), velocity));
		assertTrue(view.needsUpdate(dimension, 51, velocity, Vec3.ZERO));
		assertTrue(view.needsUpdate(Identifier.withDefaultNamespace("the_end"), 51, velocity, velocity));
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
