package org.unitego.seedoflight;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.minecraft.resources.Identifier;
import org.unitego.seedoflight.api.combat.CombatAttributes;
import org.unitego.seedoflight.api.combat.CombatShields;
import org.unitego.seedoflight.api.combat.CombatAttachments;
import org.unitego.seedoflight.api.combat.EquipmentComponents;
import org.unitego.seedoflight.api.combat.Remains;
import org.unitego.seedoflight.api.control.Stun;
import org.unitego.seedoflight.api.virtual.VirtualSpace;
import org.unitego.seedoflight.network.TextParticleNetwork;

@Mod(SeedOfLight.ID)
public final class SeedOfLight {
	public static final String ID = "seed_of_light";
	public static final boolean STANDALONE = !ModList.get().isLoaded("lobecorp");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("lobecorp", path);
	}

	public SeedOfLight(IEventBus bus, ModContainer container) {
		if (STANDALONE) {
			Stun.init(bus);
			CombatAttributes.init(bus);
			CombatShields.init(bus, container);
			CombatAttachments.init(bus);
			Remains.init(bus);
			VirtualSpace.init(bus);
			EquipmentComponents.init(bus);
			TextParticleNetwork.init(bus);
		}
	}
}
