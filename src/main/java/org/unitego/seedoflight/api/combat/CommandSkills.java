package org.unitego.seedoflight.api.combat;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

public interface CommandSkills {
	int MAX_OFFERS = 32;

	record Offer(Identifier id, boolean targeted, int remainingTicks) {
		public Offer {
			Objects.requireNonNull(id);
			if (remainingTicks < 0) throw new IllegalArgumentException("Negative skill cooldown");
		}
	}

	List<Offer> commandSkills();
	boolean commandSkill(Identifier id, Mob target);

	static List<Offer> available(Mob unit) {
		if (!(unit instanceof CommandSkills provider) || ResourceBreaks.preventsCombat(unit)) return List.of();
		return validate(provider.commandSkills());
	}

	static List<Offer> validate(List<Offer> offers) {
		if (offers.size() > MAX_OFFERS) throw new IllegalArgumentException("Too many command skills");
		var seen = new HashSet<Identifier>();
		for (var offer : offers) {
			if (!seen.add(offer.id())) throw new IllegalArgumentException("Duplicate command skill " + offer.id());
		}
		return List.copyOf(offers);
	}
}
