package org.unitego.seedoflight.api.containment;

import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class GatherBlueprintsEvent extends Event {
	private final Map<Identifier, ResearchBlueprint> defaults = new HashMap<>();

	public void register(Identifier id, ResearchBlueprint blueprint) {
		if (defaults.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(blueprint)) != null) {
			throw new IllegalArgumentException("Duplicate research blueprint: " + id);
		}
	}

	public Map<Identifier, ResearchBlueprint> defaults() {
		return Map.copyOf(defaults);
	}
}
