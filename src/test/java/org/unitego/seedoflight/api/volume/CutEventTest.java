package org.unitego.seedoflight.api.volume;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.volume.util.SdfGpuPackingUtil;
import org.unitego.seedoflight.api.volume.util.SdfQueryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class CutEventTest {
	@Test void outlineClipsSamplesOnceAndRejectsUnboundedArcRequests() {
		var sphere = new SdfSphere(Vec3.ZERO, 1).compile();
		var arc = SdfOutline.arc(sphere, 0.9, Math.PI / 2, 48);
		assertEquals(49, arc.samples().size());
		assertEquals(new Vec3(0, 0, 0.9), arc.samples().get(24));
		assertThrows(UnsupportedOperationException.class, () -> arc.samples().clear());
		assertTrue(SdfOutline.arc(sphere, 2, 1, 20).samples().isEmpty());
		assertThrows(IllegalArgumentException.class, () -> SdfOutline.arc(sphere, Double.NaN, 1, 20));
		assertThrows(IllegalArgumentException.class, () -> SdfOutline.arc(sphere, 1, 1, Integer.MAX_VALUE));
	}

	@Test void subtractionPlacementAndBackendSelectionAreIndependentOfTheGameRenderer() {
		var shell = new SdfSphere(Vec3.ZERO, 1).subtract(new SdfSphere(Vec3.ZERO, 0.8)).compile();
		assertFalse(SdfQueryUtil.contains(shell, Vec3.ZERO, 0));
		assertTrue(SdfQueryUtil.contains(shell, new Vec3(0, 0, 0.9), 0));
		var anchor = new Vec3(500000, 90, -200000);
		var placement = new SdfPlacement(anchor, new Quaternionf().rotationY(0.75F), 2);
		var local = new Vec3(0, 0, 0.9);
		assertEquals(0, local.distanceTo(placement.worldToLocal(placement.localToWorld(local))), 1e-5);
		var event = new CutEvent(shell, placement);
		var output = ByteBuffer.allocate(SdfGpuPackingUtil.UNIFORM_BYTES).order(ByteOrder.nativeOrder());
		assertTrue(event.submit((program, pose) -> SdfGpuPackingUtil.write(program, pose, anchor, output)));
		assertFalse(event.submit((program, pose) -> fail()));
		assertFalse(output.hasRemaining());
	}
}
