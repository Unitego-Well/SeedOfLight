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

import java.util.List;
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
		verify(unloaded, never()).getBrightness(any(), any());
		assertArrayEquals(new float[]{-1, -1, 1, 120, 0, 0, 5, 4, 5, 0, 5, 6, 32, 20, 10, 4, 0, 15, 0, 0}, parameters);
	}

	@Test void lanesUseTheirOwnGroundEyeLightAndHeadingAcrossTheBend() {
		var start = new BlockPos(-17, 64, -17);
		var bend = start.south(5);
		var scene = wave(start, bend, bend.east(5));
		var camera = Vec3.atBottomCenterOf(start);
		var level = loadedLevel();
		var slab = start.west(3).south(2);
		var flat = start.west().south(2);
		when(level.getBlockState(slab)).thenReturn(Blocks.STONE_SLAB.defaultBlockState());
		when(level.getBrightness(LightLayer.BLOCK, slab.above(2))).thenReturn(9);
		when(level.getBrightness(LightLayer.SKY, slab.above(2))).thenReturn(3);
		when(level.getBrightness(LightLayer.SKY, flat.above())).thenReturn(12);
		var terrain = new HordeBatchTerrain();
		terrain.begin(level, 50);
		var motion = new HordeBatchMotion(scene);
		var wave = new float[20 + 24 * 8];
		wave[13] = 20;
		var origin = HordeBatchTransform.writeRoute(wave, level, scene, camera, 50, 10);
		assertEquals(24, motion.write(wave, terrain, List.of(), origin, camera, 50));
		assertEquals(20, wave[18]);
		assertEquals(8, wave[19]);
		assertEquals(-2.7, wave[20], 0.00001);
		assertEquals(0.5, wave[21]);
		assertEquals(2.3, wave[22], 0.00001);
		assertEquals(9 + 3 * 16, wave[24]);
		assertEquals(0, wave[25]);
		assertEquals(1, wave[26]);
		assertEquals(0, wave[29]);
		assertEquals(12 * 16, wave[32]);
		int turned = 20 + 2 * 4 * 8;
		assertEquals(1, wave[turned + 5]);
		assertEquals(0, wave[turned + 6]);
		motion.write(wave, terrain, List.of(), origin, camera, 50);
		verify(level).getBrightness(LightLayer.SKY, slab.above(2));
	}

	@Test void splitSamplesTheDisplacedColumnOnceAndKeepsTheOtherBatchIndependent() {
		var level = loadedLevel();
		var start = new BlockPos(0, 64, 0);
		var scene = new HordeWave(UUID.randomUUID(), Identifier.withDefaultNamespace("overworld"),
				start, start.south(10), start.south(20), 1, 40, 900);
		var camera = Vec3.atBottomCenterOf(start);
		var slab = start.west().south();
		when(level.getBlockState(slab)).thenReturn(Blocks.STONE_SLAB.defaultBlockState());
		when(level.getBrightness(LightLayer.BLOCK, slab.above(2))).thenReturn(14);
		var terrain = new HordeBatchTerrain();
		var first = new HordeBatchMotion(scene);
		var second = new HordeBatchMotion(scene);
		var circles = List.of(new HordeSplitState.Circle(1, 2, 2, 0, 2));
		var upper = List.of(new HordeSplitState.Circle(1, 2, 2, 2, 4));
		var wave = new float[20 + scene.rows() * 8];
		wave[13] = 20;
		for (int tick = 40; tick <= 45; tick++) {
			terrain.begin(level, tick);
			var origin = HordeBatchTransform.writeRoute(wave, level, scene, camera, tick, 10);
			second.write(wave, terrain, upper, origin, camera, tick);
			assertEquals(0, wave[20]);
			first.write(wave, terrain, circles, origin, camera, tick);
		}
		assertTrue(wave[20] < -0.5);
		assertEquals(0.5, wave[21]);
		assertEquals(14, wave[24]);
		assertTrue(wave[25] < 0);
		assertEquals(1, Math.hypot(wave[25], wave[26]), 0.00001);
		var previous = wave.clone();
		first.write(wave, terrain, circles, camera, camera, 45);
		assertArrayEquals(previous, wave);
		terrain.begin(level, 127);
		var origin = HordeBatchTransform.writeRoute(wave, level, scene, camera, 127, 10);
		first.write(wave, terrain, circles, origin, camera, 127);
		assertEquals(0, wave[20]);
		assertEquals(0, wave[25]);
	}

	@Test void nearCorridorChecksIntermediateCellsBeforeSelectingTheSecondLane() {
		var level = loadedLevel();
		var terrain = new HordeBatchTerrain();
		var start = new BlockPos(0, 64, 0);
		for (int lane = 0; lane <= 2; lane++) {
			for (int cell = 0; cell <= 4; cell++) {
				when(level.getBlockState(start.east(lane).south(cell).below())).thenReturn(Blocks.STONE.defaultBlockState());
			}
		}
		when(level.getBlockState(start.south(2))).thenReturn(Blocks.WATER.defaultBlockState());
		when(level.getBlockState(start.east().south(3))).thenReturn(Blocks.STONE.defaultBlockState());
		terrain.begin(level, 5);
		assertEquals(2, terrain.detour(Vec3.ZERO, 0.5, 64, 0.5, 0, 1, -1, 0));
		assertEquals(0, terrain.detour(new Vec3(-65, 0, 0), 0.5, 64, 0.5, 0, 1, -1, 0));
		when(level.getBlockState(start.east())).thenReturn(Blocks.WATER.defaultBlockState());
		terrain.begin(level, 6);
		assertEquals(0, terrain.detour(Vec3.ZERO, 0.5, 64, 0.5, 0, 1, 1, 0));
	}

	@Test void nearWindowFallsBackToRouteHeightAndUnloadedLightNeverSurvivesTheTick() {
		var level = loadedLevel();
		var slab = new BlockPos(-65, 64, -1);
		when(level.getBlockState(slab)).thenReturn(Blocks.STONE_SLAB.defaultBlockState());
		when(level.getBrightness(LightLayer.BLOCK, slab.above())).thenReturn(8);
		var terrain = new HordeBatchTerrain();
		terrain.begin(level, 50);
		assertEquals(64, terrain.ground(Vec3.ZERO, -65, 64, -1));
		verify(level, never()).getBlockState(any());
		assertEquals(8, terrain.light(-65, 64, -1));
		assertEquals(64.5, terrain.ground(new Vec3(-0.1, 0, 0), -65, 64, -1));
		when(level.getChunk(-5, -1, ChunkStatus.FULL, false)).thenReturn(null);
		terrain.begin(level, 51);
		assertEquals(64, terrain.ground(new Vec3(-0.1, 0, 0), -65, 64, -1));
		assertEquals(240, terrain.light(-65, 64, -1));
		verify(level).getBrightness(LightLayer.BLOCK, slab.above());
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
