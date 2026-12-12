package org.unitego.seedoflight;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.unitego.seedoflight.api.combat.CombatAttributes;
import org.unitego.seedoflight.api.combat.CombatAttachments;
import org.unitego.seedoflight.api.combat.EquipmentComponents;

@Mod(SeedOfLight.ID)
public final class SeedOfLight {
	public static final String ID = "seed_of_light";

	public SeedOfLight(IEventBus bus) {
		if (!ModList.get().isLoaded("lobecorp")) {
			CombatAttributes.init(bus);
			CombatAttachments.init(bus);
			EquipmentComponents.init(bus);
		}
	}
}
