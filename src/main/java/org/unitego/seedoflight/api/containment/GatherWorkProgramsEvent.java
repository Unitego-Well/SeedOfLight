package org.unitego.seedoflight.api.containment;

import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class GatherWorkProgramsEvent extends Event {
	private final Map<Identifier, WorkProgram> programs = new HashMap<>();

	public void register(Identifier species, WorkProgram program) {
		if (programs.putIfAbsent(Objects.requireNonNull(species), Objects.requireNonNull(program)) != null) {
			throw new IllegalArgumentException("Duplicate work program: " + species);
		}
	}

	public Map<Identifier, WorkProgram> defaults() {
		return Map.copyOf(programs);
	}
}
