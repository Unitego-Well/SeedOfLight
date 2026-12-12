package org.unitego.seedoflight.api.containment;

import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class GatherAbnormalitiesEvent extends Event {
	public record Profile(Identifier id, int boxes, List<Identifier> gifts, Map<Identifier, ResearchBlueprint> blueprints) {
		public Profile {
			Objects.requireNonNull(id);
			gifts = List.copyOf(gifts);
			blueprints = Map.copyOf(blueprints);
			if (boxes < 1 || blueprints.values().stream().anyMatch(recipe -> !recipe.species().equals(id))) {
				throw new IllegalArgumentException("Invalid abnormality profile: " + id);
			}
		}
	}

	private final Map<Identifier, Profile> entries = new LinkedHashMap<>();

	public void register(Profile profile) {
		if (entries.putIfAbsent(profile.id(), profile) != null) {
			throw new IllegalArgumentException("Duplicate abnormality: " + profile.id());
		}
	}

	public static List<Profile> collect() {
		return List.copyOf(NeoForge.EVENT_BUS.post(new GatherAbnormalitiesEvent()).entries.values());
	}
}
