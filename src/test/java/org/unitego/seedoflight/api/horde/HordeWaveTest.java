package org.unitego.seedoflight.api.horde;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HordeWaveTest {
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
