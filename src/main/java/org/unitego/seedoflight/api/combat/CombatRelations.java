package org.unitego.seedoflight.api.combat;

import net.minecraft.server.MinecraftServer;
import org.unitego.lobecorp.world.entity.combat.CombatData;

import java.util.Set;
import java.util.UUID;

public interface CombatRelations {
	static CombatRelations get(MinecraftServer server) { return CombatData.get(server); }

	Set<String> enemiesOf(String faction);
	void putFaction(String name, Set<String> enemies);
	void assign(UUID entity, String faction, String group);
	void remove(UUID entity);
	boolean allied(UUID first, UUID second);
	boolean sameGroup(UUID first, UUID second);
	boolean enemies(UUID first, UUID second);
}
