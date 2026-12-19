package org.unitego.seedoflight.api.combat;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.combat.CombatAttachments.DangerState;
import org.unitego.seedoflight.api.combat.DangerRating.Grade;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DangerRatingTest {
	private static final List<Grade> LEGACY_IDS = List.of(Grade.ZAYIN, Grade.TETH, Grade.HE, Grade.WAW, Grade.ALEPH);
	private final LivingEntity entity = mock(LivingEntity.class, withSettings().extraInterfaces(DangerRating.class));

	@Test void existingCatalogProvidersUseOneBasedRatingsAndDoNotCreateAnAttachment() {
		when(((DangerRating) entity).dangerRating()).thenReturn(1, 2, 3, 4, 5, 0, 6);
		for (var grade : LEGACY_IDS) assertEquals(grade, DangerRating.get(entity).orElseThrow());
		assertTrue(DangerRating.get(entity).isEmpty());
		assertTrue(DangerRating.get(entity).isEmpty());
		verify(entity, never()).getData(CombatAttachments.DANGER_LEVEL);
		verify(entity, never()).setData(eq(CombatAttachments.DANGER_LEVEL), any(DangerState.class));
	}

	@Test void legacyOverrideAndExplicitClearTakePrecedenceOverTheCatalogAfterReload() {
		when(((DangerRating) entity).dangerRating()).thenReturn(2);
		var state = new CompoundTag();
		state.putBoolean("initialized", true);
		state.putString("level", "aleph");
		assertEquals(new DangerState(true, Optional.of(Grade.ALEPH)), restore(state));
		assertEquals(Grade.ALEPH, DangerRating.get(entity).orElseThrow());
		state.remove("level");
		assertEquals(new DangerState(true, Optional.empty()), restore(state));
		assertTrue(DangerRating.get(entity).isEmpty());
		verify((DangerRating) entity, never()).dangerRating();
	}

	private DangerState restore(CompoundTag state) {
		var attachments = new CompoundTag();
		var wrapper = new CompoundTag();
		wrapper.put("state", state);
		attachments.put("lobecorp:danger_level", wrapper);
		var holder = new AttachmentHolder.AsField(entity);
		var report = new ProblemReporter.Collector();
		holder.deserializeInternal(RegistryAccess.EMPTY, TagValueInput.create(report, RegistryAccess.EMPTY, attachments));
		var restored = holder.getExistingDataOrNull(CombatAttachments.DANGER_LEVEL);
		assertNotNull(restored);
		when(entity.getExistingDataOrNull(CombatAttachments.DANGER_LEVEL)).thenReturn(restored);
		var output = TagValueOutput.createWithContext(report, RegistryAccess.EMPTY);
		holder.serializeAttachments(output);
		assertTrue(report.isEmpty());
		assertEquals(attachments, output.buildResult());
		return restored;
	}

	@Test void syncUsesTheLegacyFlagsAndZeroBasedIdsIncludingZayinAndClear() {
		var bytes = Unpooled.buffer();
		try {
			for (int id = 0; id < LEGACY_IDS.size(); id++) {
				var state = new DangerState(true, Optional.of(LEGACY_IDS.get(id)));
				DangerState.STREAM_CODEC.encode(bytes, state);
				assertEquals(3, bytes.readableBytes());
				assertEquals(1, bytes.getByte(0));
				assertEquals(1, bytes.getByte(1));
				assertEquals(id, bytes.getByte(2));
				assertEquals(state, DangerState.STREAM_CODEC.decode(bytes));
				bytes.clear();
			}
			bytes.writeBoolean(true).writeBoolean(false);
			assertEquals(new DangerState(true, Optional.empty()), DangerState.STREAM_CODEC.decode(bytes));
			assertFalse(bytes.isReadable());
		} finally {
			bytes.release();
		}
	}
}
