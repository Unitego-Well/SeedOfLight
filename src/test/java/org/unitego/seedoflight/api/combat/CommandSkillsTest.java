package org.unitego.seedoflight.api.combat;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.unitego.seedoflight.api.combat.CommandSkills.Offer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommandSkillsTest {
	@Test void snapshotIsBoundedAndUnambiguous() {
		var id = Identifier.parse("example:heal");
		var heal = new Offer(id, false, 0);
		var source = new ArrayList<>(List.of(heal));
		var snapshot = CommandSkills.validate(source);
		source.clear();
		assertEquals(List.of(heal), snapshot);
		assertThrows(UnsupportedOperationException.class, snapshot::clear);
		assertThrows(IllegalArgumentException.class, () -> new Offer(id, false, -1));
		assertThrows(IllegalArgumentException.class, () -> CommandSkills.validate(List.of(heal, new Offer(id, true, 1))));
		assertThrows(IllegalArgumentException.class, () -> CommandSkills.validate(Collections.nCopies(33, heal)));
	}
}
