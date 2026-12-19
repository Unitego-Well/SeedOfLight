package org.unitego.seedoflight.api.virtue;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.unitego.seedoflight.api.combat.CombatAttributes;

import java.util.Locale;

public enum VirtueType {
	FORTITUDE(CombatAttributes.FORTITUDE),
	PRUDENCE(CombatAttributes.PRUDENCE),
	TEMPERANCE(CombatAttributes.TEMPERANCE),
	JUSTICE(CombatAttributes.JUSTICE);

	private final Holder<Attribute> attribute;
	private final Identifier modifierId = Identifier.fromNamespaceAndPath("lobecorp", "virtue/" + name().toLowerCase(Locale.ROOT));

	Identifier modifierId() { return modifierId; }

	VirtueType(Holder<Attribute> attribute) {
		this.attribute = attribute;
	}

	public Holder<Attribute> attribute() {
		return attribute;
	}
}
