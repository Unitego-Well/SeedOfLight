package org.unitego.seedoflight.api.containment;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class GatherToolProgramsEvent extends Event {
	public enum Phase { START, TICK, FINISH, EXPIRE }
	public record Context(ServerPlayer actor, UUID facility, LivingEntity specimen, Phase phase, long elapsed) {}
	@FunctionalInterface
	public interface Effect { boolean apply(Context context); }
	public record Binding(ToolProgram.Mode mode, Effect effect) {
		public Binding {
			Objects.requireNonNull(mode);
			Objects.requireNonNull(effect);
		}
	}

	private final Map<Identifier, ToolProgram> defaults = new HashMap<>();
	private final Map<Identifier, Binding> effects = new HashMap<>();

	public void register(Identifier species, ToolProgram program) {
		if (defaults.putIfAbsent(Objects.requireNonNull(species), Objects.requireNonNull(program)) != null) {
			throw new IllegalArgumentException("Duplicate tool program: " + species);
		}
	}

	public void effect(Identifier id, ToolProgram.Mode mode, Effect effect) {
		if (effects.putIfAbsent(Objects.requireNonNull(id), new Binding(mode, effect)) != null) {
			throw new IllegalArgumentException("Duplicate tool effect: " + id);
		}
	}

	public Map<Identifier, ToolProgram> defaults() { return Map.copyOf(defaults); }
	public Map<Identifier, Binding> effects() { return Map.copyOf(effects); }
}
