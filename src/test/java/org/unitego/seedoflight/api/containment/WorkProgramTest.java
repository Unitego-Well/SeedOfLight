package org.unitego.seedoflight.api.containment;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WorkProgramTest {
	@Test void nestedIncidentOverridesPreserveExistingFacilityDefaults() {
		var json = JsonParser.parseString("""
				{"incidents":{"bird_research":41,"blessing_limit":5,"swan_cooldown":60,"meltdown_penalty":9}}
				""");
		var rules = FacilityRules.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
		assertEquals(41, rules.incidents().birdResearch());
		assertEquals(5, rules.incidents().blessingLimit());
		assertEquals(60, rules.incidents().swanCooldown());
		assertEquals(3F, rules.incidents().swanDamage());
		assertEquals(9, rules.incidents().meltdownPenalty());
		assertEquals(FacilityRules.DEFAULT.hireEmeralds(), rules.hireEmeralds());
		assertThrows(IllegalArgumentException.class, () -> new FacilityRules.Incidents(0, 0, 1, 1, 0));
	}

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
	void toolDefinitionsKeepSeparateModeCheckedCallbacks() {
		var json = JsonParser.parseString("""
				{"mode":"BORROWED","duration_ticks":80,"effect":"external:custom"}
				""");
		var tool = ToolProgram.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
		assertEquals(WorkRisk.NONE, tool.risk());
		assertEquals(new ToolProgram(tool.mode(), 80, 0, tool.effect(), List.of(), true), tool);
		var event = new GatherToolProgramsEvent();
		event.register(TYPE, tool);
		event.effect(TYPE, tool.mode(), context -> true);
		assertEquals(ToolProgram.Mode.BORROWED, event.effects().get(TYPE).mode());
		assertEquals(tool, event.defaults().get(TYPE));
		assertThrows(IllegalArgumentException.class, () -> event.register(TYPE, tool));
		assertThrows(IllegalArgumentException.class, () -> event.effect(TYPE, tool.mode(), context -> true));
		assertThrows(IllegalArgumentException.class, () -> new ToolProgram(tool.mode(), 0, 1, tool.effect(), List.of(), true));
	}

	@Test
	void timedToolRiskUsesTheWorkChannelsAndRating() {
		var json = JsonParser.parseString("""
				{"mode":"CHANNELLED","duration_ticks":400,"risk":{"rating":3,"retaliation":{"physics":6,"spirit":4}}}
				""");
		var tool = ToolProgram.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
		assertEquals(new WorkRisk(0, false, Map.of(WorkRisk.Channel.PHYSICS, 6F, WorkRisk.Channel.SPIRIT, 4F), 3), tool.risk());
		var encoded = ToolProgram.CODEC.encodeStart(JsonOps.INSTANCE, tool).getOrThrow();
		assertEquals(tool, ToolProgram.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
		json.getAsJsonObject().getAsJsonObject("risk").addProperty("rating", 6);
		assertTrue(ToolProgram.CODEC.parse(JsonOps.INSTANCE, json).isError());
	}

	@Test
	void riskRoundTripsAndRejectsInvalidChannelsAndNaN() {
		assertEquals(1, WorkRisk.NONE.rating());
		assertThrows(IllegalArgumentException.class, () -> new WorkRisk(0, false, Map.of(), 6));
		var risk = new WorkRisk(3, true, Map.of(WorkRisk.Channel.THE_SOUL, 2F));
		var encoded = WorkRisk.CODEC.encodeStart(JsonOps.INSTANCE, risk).getOrThrow();
		assertEquals(risk, WorkRisk.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
		assertTrue(WorkRisk.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"retaliation\":{\"other\":2}}")).isError());
		assertThrows(IllegalArgumentException.class, () -> new WorkRisk(-1, false, Map.of()));
		assertThrows(IllegalArgumentException.class, () -> new WorkRisk(1, true, Map.of(WorkRisk.Channel.SPIRIT, Float.NaN)));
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
