package org.unitego.lobecorp.world.entity.combat;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.combat.CombatRelations;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CombatDataTest {
	@Test
	void preservesLegacyStringKeysAndDirectionalEnemiesAcrossNbtReload() {
		var first = UUID.randomUUID();
		var second = UUID.randomUUID();
		var source = JsonParser.parseString("""
				{"factions":{"blue":{"enemies":["red"]},"red":{"enemies":[]}},
				 "affiliations":{"%s":{"faction":"blue","group":"team"},"%s":{"faction":"red","group":"team"}}}
				""".formatted(first, second));
		var saved = JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, source);
		var data = CombatData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
		CombatRelations relations = data;
		assertEquals(Set.of("red"), relations.enemiesOf("blue"));
		assertTrue(relations.enemiesOf("missing").isEmpty());
		assertThrows(UnsupportedOperationException.class, () -> relations.enemiesOf("blue").clear());
		assertEquals(saved, CombatData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow());
		assertTrue(data.enemies(first, second));
		assertFalse(data.enemies(second, first));
		assertFalse(data.sameGroup(first, second));
		assertFalse(data.allied(first, second));

		data.assign(second, "blue", "team");
		assertTrue(data.sameGroup(first, second));
		assertTrue(data.allied(first, second));
		data.assign(second, "blue", "");
		data.assign(first, "blue", "");
		assertFalse(data.sameGroup(first, second));
		data.remove(second);
		assertNull(data.affiliation(second));
		assertFalse(data.allied(first, second));
		assertFalse(data.enemies(second, first));
	}
}
