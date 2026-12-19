package org.unitego.seedoflight.api.horde;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HordeWaveTest {
	@Test void visibilityFollowsBothFiniteLegsIncludingTheStraightRoute() {
		var world = Identifier.withDefaultNamespace("overworld");
		var bend = new BlockPos(64, 0, 0);
		var wave = new HordeWave(UUID.randomUUID(), world, BlockPos.ZERO, bend, bend.south(64), 8, 40, 900);
		var first = Vec3.atCenterOf(wave.start()).add(32, 0, -100);
		var second = Vec3.atCenterOf(bend).add(100, 0, 32);
		assertEquals(0, wave.distanceToSqr(Vec3.atCenterOf(wave.start())));
		assertEquals(0, wave.distanceToSqr(Vec3.atCenterOf(wave.end())));
		assertEquals(10000, wave.distanceToSqr(first));
		assertEquals(10000, wave.distanceToSqr(second));
		assertTrue(wave.visible(world, first, 40));
		assertTrue(wave.visible(world, second, 899));
		assertFalse(wave.visible(world, first.add(0, 0, -0.01), 40));
		assertFalse(wave.visible(world, second.add(0.01, 0, 0), 40));
		assertFalse(wave.visible(world, first.add(0, 1, 0), 40));
		assertFalse(wave.visible(world, first, 39));
		assertFalse(wave.visible(world, second, 900));

		var straight = new HordeWave(wave.id(), world, BlockPos.ZERO, bend, bend, 8, 40, 900);
		assertTrue(straight.visible(world, Vec3.atCenterOf(BlockPos.ZERO).add(-100, 0, 0), 40));
		assertFalse(straight.visible(world, Vec3.atCenterOf(bend).add(101, 0, 0), 40));
	}

	@Test void roundTripKeepsTheBendClockAndDimension() {
		var world = Identifier.withDefaultNamespace("overworld");
		var wave = new HordeWave(UUID.randomUUID(), world, BlockPos.ZERO, new BlockPos(10, 0, 4), new BlockPos(22, 0, 4), 20, 40, 900);
		var buffer = Unpooled.buffer();
		try {
			HordeWave.CODEC.encode(buffer, wave);
			assertEquals(wave, HordeWave.CODEC.decode(buffer));
			assertEquals(0, buffer.readableBytes());
		} finally {
			buffer.release();
		}
		assertEquals(11, wave.columns());
		assertEquals(13, wave.rows());
		assertTrue(wave.visible(world, Vec3.ZERO, 40));
		assertFalse(wave.visible(world, Vec3.ZERO, 900));
		assertFalse(wave.visible(world, new Vec3(200, 0, 0), 50));
		assertFalse(wave.visible(Identifier.withDefaultNamespace("the_end"), Vec3.ZERO, 50));
		assertThrows(IllegalArgumentException.class, () -> new HordeWave(wave.id(), world, BlockPos.ZERO, BlockPos.ZERO, wave.end(), 12, 0, 20));
	}
}
