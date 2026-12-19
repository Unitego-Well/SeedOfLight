package org.unitego.seedoflight.api.client.pit;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;

import static org.junit.jupiter.api.Assertions.*;

class PitIrisTest {
	private enum Stage { VERTEX, GEOMETRY, TESS_CONTROL, TESS_EVAL, FRAGMENT }

	private static final String POSITION = "_vert_position + u_RegionOffset + _get_draw_translation(_draw_id)";
	private static final String VERTEX = "void main() { gl_Position = vec4(" + POSITION + ", 1.0); }";
	private static final String FRAGMENT = "layout(early_fragment_tests) in; void main() {}";

	private static EnumMap<Stage, String> stages() {
		var shaders = new EnumMap<Stage, String>(Stage.class);
		for (var stage : Stage.values()) shaders.put(stage, null);
		shaders.put(Stage.VERTEX, VERTEX);
		shaders.put(Stage.FRAGMENT, FRAGMENT);
		return shaders;
	}

	@Test void nullStagesAndOriginalSourcesSurviveBothPositionFormats() {
		var shaders = stages();
		var patched = PitTerrainShaders.iris(shaders);
		assertNotSame(shaders, patched);
		assertEquals(shaders.keySet(), patched.keySet());
		assertNull(patched.get(Stage.GEOMETRY));
		assertEquals(VERTEX, shaders.get(Stage.VERTEX));
		assertEquals(FRAGMENT, shaders.get(Stage.FRAGMENT));
		assertTrue(patched.get(Stage.VERTEX).contains("lobecorpPitPosition = " + POSITION + ";"));
		assertTrue(patched.get(Stage.FRAGMENT).contains("if (lobecorpInPit()) discard;"));
		assertFalse(patched.get(Stage.FRAGMENT).contains("early_fragment_tests"));
		shaders.put(Stage.VERTEX, "vec3 getVertexPosition() { return " + POSITION + "; } " + VERTEX);
		assertTrue(PitTerrainShaders.iris(shaders).get(Stage.VERTEX)
				.contains("lobecorpPitPosition = getVertexPosition().xyz;"));
	}

	@Test void unsupportedProgramsKeepBothStagesUntouched() {
		for (var stage : new Stage[]{Stage.GEOMETRY, Stage.TESS_CONTROL, Stage.TESS_EVAL}) {
			var shaders = stages();
			shaders.put(stage, "void main() {}");
			assertSame(shaders, PitTerrainShaders.iris(shaders));
			assertEquals(VERTEX, shaders.get(Stage.VERTEX));
			assertEquals(FRAGMENT, shaders.get(Stage.FRAGMENT));
		}
		var shaders = stages();
		shaders.put(Stage.VERTEX, "void main() { gl_Position = vec4(u_RegionOffset + _get_draw_translation(0), 1); }");
		assertSame(shaders, PitTerrainShaders.iris(shaders));
		shaders.put(Stage.VERTEX, VERTEX);
		shaders.put(Stage.FRAGMENT, null);
		assertSame(shaders, PitTerrainShaders.iris(shaders));
		shaders.remove(Stage.FRAGMENT);
		assertSame(shaders, PitTerrainShaders.iris(shaders));
	}

	@Test void wallsUseOneColorStageAndNeverTheShadowPass() {
		assertTrue(PitIris.Pass.VANILLA.drawsAt(false));
		assertFalse(PitIris.Pass.VANILLA.drawsAt(true));
		for (var pass : new PitIris.Pass[]{PitIris.Pass.IRIS, PitIris.Pass.IRIS_REVERSE}) {
			assertTrue(pass.drawsAt(true));
			assertFalse(pass.drawsAt(false));
		}
		for (var pass : new PitIris.Pass[]{PitIris.Pass.SHADOW, PitIris.Pass.UNAVAILABLE}) {
			assertFalse(pass.color());
			assertFalse(pass.drawsAt(false));
			assertFalse(pass.drawsAt(true));
		}
	}
}
