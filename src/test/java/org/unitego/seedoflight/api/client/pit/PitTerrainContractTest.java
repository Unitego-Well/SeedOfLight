package org.unitego.seedoflight.api.client.pit;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PitTerrainContractTest {
	@AfterEach void clear() {
		PitRendering.clear();
	}

	@Test
	void idleFrameDoesNotReadWorldCameraOrEntityStates() {
		var event = mock(ExtractLevelRenderStateEvent.class, withSettings().mockMaker(MockMakers.INLINE));
		PitRendering.clear();
		PitRendering.extract(event);
		verifyNoInteractions(event);
		assertFalse(PitTerrainMask.drewMaskedTerrain());
	}

	@Test
	void preprocessorRenamesTheActiveEntryAfterTheVersionDirective() {
		String prefix = "/*\n#version 100\n*/\n#version 330";
		String body = "\n// void main() {}\n#define ENTRY main\nvoid ENTRY();\n#if ALT\nvoid ENTRY(void) {}\n#else\nvoid main() {}\n#endif\n";
		assertFalse(PitTerrainShaders.supports(" "));
		var patched = PitTerrainShaders.vertex(prefix + body, "Position");
		assertTrue(patched.startsWith(prefix + "\n#define main lobecorpOriginalMain\n" + body + "\n#undef main\n"));
		assertTrue(patched.contains("lobecorpPitPosition = Position;"));
		var fragment = PitTerrainShaders.fragment(prefix + "\nlayout(early_fragment_tests) in;\nvoid main() {}");
		assertFalse(fragment.contains("early_fragment_tests"));
		assertTrue(fragment.contains("if (lobecorpInPit()) discard;\n    lobecorpOriginalMain();"));
	}

	@Test
	void wallsAndUniformsShareTheLastPartialCell() {
		var bore = new PitBore(Vec3.ZERO, new Vec3(0, 1, 0), 0.3, -1);
		var near = new PitTerrainMask.Cell(BlockPos.ZERO, Vec3.ZERO, Collections.nCopies(299, bore));
		var middle = new PitTerrainMask.Cell(new BlockPos(1, 0, 0), new Vec3(1, 0, 0), List.of(bore, bore));
		var far = new PitTerrainMask.Cell(new BlockPos(2, 0, 0), new Vec3(2, 0, 0), List.of(bore));
		var selected = PitTerrainMask.frame(Vec3.ZERO, List.of(far, middle, near));
		assertEquals(List.of(near, new PitTerrainMask.Cell(middle.pos(), middle.relative(), List.of(bore))), selected);
		assertTrue(PitTerrainMask.frame(Vec3.ZERO, List.of()).isEmpty());
	}

	@Test void onlyLoadedUnchangedBlocksReachExtractionAndUnboundTerrainDrawsNoWalls() {
		var level = mock(ClientLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		var camera = mock(Camera.class, withSettings().mockMaker(MockMakers.INLINE));
		var event = mock(ExtractLevelRenderStateEvent.class, withSettings().mockMaker(MockMakers.INLINE));
		var pos = new BlockPos(8, 20, 5);
		var origin = new Vec3(0.5, 0.5, 0.5);
		var axis = new Vec3(0, 0, 1);
		when(level.getGameTime()).thenReturn(10L);
		when(level.hasChunkAt(pos)).thenReturn(true);
		when(level.getBlockState(pos)).thenReturn(Blocks.STONE.defaultBlockState());
		when(event.getLevel()).thenReturn(level);
		when(event.getCamera()).thenReturn(camera);
		when(event.getDeltaTracker()).thenReturn(DeltaTracker.ZERO);
		when(camera.position()).thenReturn(Vec3.ZERO);
		PitRendering.block(level, pos, origin, axis, 0.14, 70, -1);
		PitRendering.extract(event);
		verify(event).getCamera();
		assertFalse(PitTerrainMask.drewMaskedTerrain());
		PitRendering.render();
		when(level.getBlockState(pos)).thenReturn(Blocks.DIRT.defaultBlockState());
		PitRendering.tick(level);
		clearInvocations(event);
		PitRendering.extract(event);
		verifyNoInteractions(event);
		PitRendering.block(level, pos, origin, axis, 0.14, 70, -1);
		when(level.hasChunkAt(pos)).thenReturn(false);
		clearInvocations(level);
		PitRendering.tick(level);
		PitRendering.extract(event);
		verify(level, never()).getBlockState(pos);
		verifyNoInteractions(event);
	}

	@Test void closedCubeWallsUseTheSameSixteenSidesAndDeduplicateCoincidentCuts() {
		var first = new PitBore(Vec3.ZERO, new Vec3(0, 0, 1), 0.14, -1);
		var second = new PitBore(Vec3.ZERO, new Vec3(0, 0, 1), 0.14, -1);
		var cube = new AABB(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5);
		var bores = List.of(first, second);
		var faces = first.walls(cube, bores);
		assertEquals(16, faces.size());
		assertTrue(second.walls(cube, bores).isEmpty());
		for (var face : faces) {
			for (var point : face.vertices()) {
				assertEquals(0.14, Math.hypot(point.x, point.y), 1e-6);
				assertEquals(0.5, Math.abs(point.z), 1e-6);
			}
		}
	}
}
