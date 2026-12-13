package org.unitego.seedoflight.api.combat;

import net.minecraft.world.entity.Entity;

public interface CombatParticipant {
	default boolean isNaturalCombatAlly(Entity entity) { return false; }
	default boolean acceptsConductorControl() { return true; }
}
