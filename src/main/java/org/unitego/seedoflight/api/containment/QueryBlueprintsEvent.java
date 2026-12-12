package org.unitego.seedoflight.api.containment;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Map;
import java.util.Objects;

public final class QueryBlueprintsEvent extends Event {
	private final MinecraftServer server;
	private final Identifier species;
	private Map<Identifier, ResearchBlueprint> recipes = Map.of();
	private boolean resolved;

	private QueryBlueprintsEvent(MinecraftServer server, Identifier species) {
		this.server = Objects.requireNonNull(server);
		this.species = Objects.requireNonNull(species);
	}

	public static Map<Identifier, ResearchBlueprint> lookup(MinecraftServer server, Identifier species) {
		return NeoForge.EVENT_BUS.post(new QueryBlueprintsEvent(server, species)).recipes;
	}

	public MinecraftServer server() { return server; }
	public Identifier species() { return species; }

	public void resolve(Map<Identifier, ResearchBlueprint> recipes) {
		if (resolved) throw new IllegalStateException("Multiple blueprint resolvers for " + species);
		this.recipes = Objects.requireNonNull(recipes);
		resolved = true;
	}
}
