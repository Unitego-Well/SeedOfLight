package org.unitego.seedoflight.api.containment;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;

import java.util.Optional;

/// Only shared entity types whose individual instances represent different definitions opt in.
public interface SpecimenIdentity {
	/// Empty means unbound or invalid. The shared type itself cannot stand in for a definition.
	Optional<Identifier> definitionId();

	static Optional<Identifier> resolve(LivingEntity subject) {
		if (subject == null) return Optional.empty();
		if (subject instanceof SpecimenIdentity shared) return shared.definitionId();
		return BuiltInRegistries.ENTITY_TYPE.getResourceKey(subject.getType()).map(ResourceKey::identifier);
	}

	static boolean matches(LivingEntity subject, Identifier expected) {
		return expected != null && resolve(subject).filter(expected::equals).isPresent();
	}
}
