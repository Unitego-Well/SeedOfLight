package org.unitego.seedoflight.api.client.pit;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PitEntityTest {
	private final ClientLevel level = mock(ClientLevel.class, withSettings().mockMaker(MockMakers.INLINE));
	private final LivingEntity entity = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
	private final LivingEntityRenderState state = new LivingEntityRenderState();
	private final Vec3 axis = new Vec3(0, 0, 1);

	@BeforeEach void setup() {
		when(entity.level()).thenReturn(level);
		when(entity.getId()).thenReturn(42);
		when(level.getGameTime()).thenReturn(100L);
	}

	@AfterEach void clear() {
		PitRendering.clear();
	}

	@Test void localCutFollowsTheBodyShrinksAndExpiresOnTheWorldClock() {
		PitRendering.entity(level, 42, new Vec3(0, 1, 0.25), axis, 0.14, 160, -1);
		state.bodyRot = 90;
		PitRendering.extractEntity(entity, state);
		var position = new Vec3(8, 2, -3);
		PitRendering.prepareEntity(state, position);
		var bore = state.getRenderData(PitRendering.ENTITY_BORES).bores().getFirst();
		assertEquals(0, bore.origin().distanceTo(new Vec3(7.75, 3, -3)), 1e-6);
		assertEquals(0, bore.axis().distanceTo(new Vec3(-1, 0, 0)), 1e-6);
		assertEquals(0.14, bore.radius(), 1e-6);
		when(level.getGameTime()).thenReturn(155L);
		PitRendering.extractEntity(entity, state);
		PitRendering.prepareEntity(state, position);
		assertEquals(0.07, state.getRenderData(PitRendering.ENTITY_BORES).bores().getFirst().radius(), 1e-6);
		when(level.getGameTime()).thenReturn(160L);
		PitRendering.tick(level);
		PitRendering.extractEntity(entity, state);
		assertNull(state.getRenderData(PitRendering.ENTITY_BORES));
	}

	@Test void reusedStateCannotKeepCutsAfterHidingRemovalOrWorldChange() {
		PitRendering.entity(level, 42, Vec3.ZERO, axis, 0.14, 160, -1);
		PitRendering.extractEntity(entity, state);
		assertNotNull(state.getRenderData(PitRendering.ENTITY_BORES));
		state.isInvisible = true;
		PitRendering.extractEntity(entity, state);
		assertNull(state.getRenderData(PitRendering.ENTITY_BORES));
		state.isInvisible = false;
		PitRendering.removeEntity(42);
		PitRendering.extractEntity(entity, state);
		assertNull(state.getRenderData(PitRendering.ENTITY_BORES));
		PitRendering.entity(level, 42, Vec3.ZERO, axis, 0.14, 160, -1);
		PitRendering.extractEntity(entity, state);
		assertNotNull(state.getRenderData(PitRendering.ENTITY_BORES));
		PitRendering.clear();
		PitRendering.extractEntity(entity, state);
		assertNull(state.getRenderData(PitRendering.ENTITY_BORES));
	}

	@Test void modelBufferRemovesOnlyTheQuadInsideTheBore() {
		PitRendering.entity(level, 42, Vec3.ZERO, axis, 0.14, 160, -1);
		PitRendering.extractEntity(entity, state);
		PitRendering.prepareEntity(state, Vec3.ZERO);
		var output = mock(VertexConsumer.class);
		var clipped = new PitModelBuffer(output, state.getRenderData(PitRendering.ENTITY_BORES), true);
		quad(clipped, 0);
		verifyNoInteractions(output);
		quad(clipped, 1);
		verify(output, times(4)).addVertex(anyFloat(), anyFloat(), eq(0F), eq(-1), eq(0F), eq(0F),
				eq(0), eq(12), eq(0F), eq(0F), eq(1F));
	}

	private static void quad(VertexConsumer output, float offset) {
		for (int index = 0; index < 4; index++) {
			float x = offset + (index == 1 || index == 2 ? 0.05F : -0.05F);
			float y = index < 2 ? -0.05F : 0.05F;
			output.addVertex(x, y, 0, -1, 0, 0, 0, 12, 0, 0, 1);
		}
	}
}
