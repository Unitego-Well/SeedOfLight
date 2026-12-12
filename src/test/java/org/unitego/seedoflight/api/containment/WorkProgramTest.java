package org.unitego.seedoflight.api.containment;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WorkProgramTest {
	private static final Identifier TYPE = Identifier.parse("external:custom");

	@Test
	void javaAndDataUseTheSameContract() {
		var json = JsonParser.parseString("""
				{"boxes":12, "preferences":{"external:custom":0.75},
				 "research_stages":[{"id":"external:stage","points":3,"blueprints":["external:gift"]}]}
				""");
		var stage = new WorkProgram.Stage(Identifier.parse("external:stage"), 3, List.of(Identifier.parse("external:gift")));
		var program = new WorkProgram(12, Map.of(TYPE, 0.75), List.of(stage), 1, 1, true);
		assertEquals(program, WorkProgram.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		var event = new GatherWorkProgramsEvent();
		event.register(TYPE, program);
		assertThrows(IllegalArgumentException.class, () -> event.register(TYPE, program));
		assertEquals(Map.of(TYPE, program), event.defaults());
		assertThrows(UnsupportedOperationException.class, () -> event.defaults().clear());
	}

	@Test
	void rejectsInvalidYieldsDuplicateStagesAndNonFiniteChances() {
		var stage = new WorkProgram.Stage(TYPE, 0, List.of());
		assertThrows(IllegalArgumentException.class, () -> new WorkProgram(0, Map.of(TYPE, 1.0), List.of(), 1, 1, true));
		assertThrows(IllegalArgumentException.class, () -> new WorkProgram(1, Map.of(TYPE, Double.NaN), List.of(), 1, 1, true));
		assertThrows(IllegalArgumentException.class, () -> new WorkProgram(1, Map.of(TYPE, 1.0), List.of(stage, stage), 1, 1, true));
		assertThrows(IllegalArgumentException.class, () -> new WorkProgram(1, Map.of(TYPE, 1.0), List.of(), 1, -1, true));
	}
}
