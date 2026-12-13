package org.unitego.lobecorp.world.entity.combat;

import org.unitego.seedoflight.api.combat.CombatParticipant;

public interface ICombatant extends CombatParticipant {
	CombatPolicy getCombatPolicy();
}
