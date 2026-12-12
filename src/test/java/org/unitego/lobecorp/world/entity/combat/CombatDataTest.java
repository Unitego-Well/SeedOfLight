package org.unitego.lobecorp.world.entity.combat;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;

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
