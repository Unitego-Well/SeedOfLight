package org.unitego.seedoflight.api.client.horde;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.horde.HordeWave;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HordeBatchTransformTest {
	@Test void bakedPositionAndNormalFaceTheShaderForwardAxis() {
		var pose = HordeBatchTransform.modelPose().last();
		var position = pose.pose().transformPosition(new Vector3f(1, 2, -3));
		var normal = pose.normal().transform(new Vector3f(-1, 2, -3));
		assertEquals(new Vector3f(-1, 2, 3), position);
		assertEquals(new Vector3f(1, 2, 3), normal);
	}

	@Test void bentRouteKeepsTheOriginalRowsAndAnimationPhaseWhenGroundChanges() {
		var start = new BlockPos(-17, 64, -17);
		var bend = start.south(5);
		var end = bend.east(5);
		var scene = wave(start, bend, end);
		var camera = Vec3.atBottomCenterOf(start).add(1, 1, -1);
		var level = loadedLevel();
		when(level.getBlockState(start)).thenReturn(Blocks.STONE_SLAB.defaultBlockState());
		when(level.getBlockState(bend.below(4))).thenReturn(Blocks.STONE.defaultBlockState());
		when(level.getBlockState(end)).thenReturn(Blocks.STONE.defaultBlockState());
		when(level.getBrightness(LightLayer.BLOCK, bend.below(2))).thenReturn(7);
		when(level.getBrightness(LightLayer.SKY, bend.below(2))).thenReturn(13);
		var parameters = new float[20];
		parameters[12] = 32;
		parameters[13] = 20;
		parameters[15] = 4;
		var origin = HordeBatchTransform.writeRoute(parameters, level, scene, camera, 160, 10);
		assertEquals(new Vec3(-16.5, 64.5, -16.5), origin);
		double scale = (Math.hypot(5, 3.5) + Math.hypot(5, 4)) / 10;
		assertArrayEquals(new float[]{-1, -0.5f, 1, (float) (120 * scale), 0, -3.5f, 5, 4,
				5, 0.5f, 5, 6, 32, 20, (float) (10 * scale), 4, 7, 13, 0, 0}, parameters, 0.00001f);
		assertEquals(12, parameters[3] / parameters[14], 0.00001);

		var unloaded = mock(LevelReader.class);
		var fallback = HordeBatchTransform.writeRoute(parameters, unloaded, scene, camera, 160, 10);
		assertEquals(Vec3.atBottomCenterOf(start), fallback);
		verify(unloaded).getChunk(-2, -2, ChunkStatus.FULL, false);
		verify(unloaded, never()).getBlockState(any(BlockPos.class));
		assertArrayEquals(new float[]{-1, -1, 1, 120, 0, 0, 5, 4, 5, 0, 5, 6, 32, 20, 10, 4, 0, 0, 0, 0}, parameters);
	}

	@Test void straightRouteUsesItsMidpointAndSkipsDistantColumns() {
		var end = BlockPos.ZERO.east(16);
		var level = loadedLevel();
		when(level.getBlockState(BlockPos.ZERO)).thenReturn(Blocks.WATER.defaultBlockState());
		when(level.getBlockState(BlockPos.ZERO.below(2))).thenReturn(Blocks.STONE.defaultBlockState());
		when(level.getBlockState(BlockPos.ZERO.east(8))).thenReturn(Blocks.STONE.defaultBlockState());
		var parameters = new float[20];
		var camera = new Vec3(-55.5, 1, 0);
		var origin = HordeBatchTransform.writeRoute(parameters, level, wave(BlockPos.ZERO, end, end), camera, 40, 10);
		assertEquals(Vec3.atBottomCenterOf(BlockPos.ZERO), origin);
		assertEquals(8, parameters[4]);
		assertEquals(1, parameters[5]);
		assertEquals(16, parameters[8]);
		assertEquals(0, parameters[9]);
		verify(level, never()).getChunk(1, 0, ChunkStatus.FULL, false);
	}

	@Test void blockedHeadroomAndExcessiveDropKeepTheRouteHeight() {
		var start = BlockPos.ZERO;
		var bend = start.south(5);
		var end = bend.east(5);
		var level = loadedLevel();
		when(level.getBlockState(start)).thenReturn(Blocks.STONE.defaultBlockState());
		when(level.getBlockState(start.above(2))).thenReturn(Blocks.STONE.defaultBlockState());
		when(level.getBlockState(bend.below(4))).thenReturn(Blocks.STONE_SLAB.defaultBlockState());
		when(level.getBlockState(end)).thenReturn(Blocks.OAK_FENCE.defaultBlockState());
		var parameters = new float[20];
		var origin = HordeBatchTransform.writeRoute(parameters, level, wave(start, bend, end), Vec3.ZERO, 50, 10);
		assertEquals(Vec3.atBottomCenterOf(start), origin);
		assertEquals(0, parameters[5]);
		assertEquals(0, parameters[9]);
		assertEquals(10, parameters[3]);
	}

	@Test void verticalLegNeverSuppliesAZeroHorizontalDirection() {
		var level = mock(LevelReader.class);
		var bend = BlockPos.ZERO.above(4);
		var parameters = new float[20];
		var vertical = wave(BlockPos.ZERO, bend, bend.above());
		assertNull(HordeBatchTransform.writeRoute(parameters, level, vertical, Vec3.ZERO, 40, 10));
		verifyNoInteractions(level);
		var slope = wave(BlockPos.ZERO, bend, bend.east(8));
		assertNotNull(HordeBatchTransform.writeRoute(parameters, level, slope, Vec3.ZERO, 40, 10));
		assertEquals(4, parameters[4]);
		assertEquals(4, parameters[8] - parameters[4]);
	}

	private static LevelReader loadedLevel() {
		var level = mock(LevelReader.class);
		var chunk = mock(ChunkAccess.class);
		when(level.getChunk(anyInt(), anyInt(), eq(ChunkStatus.FULL), eq(false))).thenReturn(chunk);
		when(level.getBlockState(any(BlockPos.class))).thenReturn(Blocks.AIR.defaultBlockState());
		return level;
	}

	private static HordeWave wave(BlockPos start, BlockPos bend, BlockPos end) {
		return new HordeWave(UUID.randomUUID(), Identifier.withDefaultNamespace("overworld"), start, bend, end, 8, 40, 900);
	}
}
