package org.unitego.seedoflight.api.containment;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

public final class GatherWorkRewardsEvent extends Event {
	@FunctionalInterface
	public interface Handler {
		void grant(WorkContext context, Consumer<ItemStack> output);
	}

	public record Callback(Identifier species, Handler handler) {
		public Callback {
			Objects.requireNonNull(species);
			Objects.requireNonNull(handler);
		}
	}

	private final Map<Identifier, WorkReward> defaults = new LinkedHashMap<>();
	private final Map<Identifier, Callback> callbacks = new LinkedHashMap<>();

	public void register(Identifier id, WorkReward reward) {
		requireFree(id);
		defaults.put(id, Objects.requireNonNull(reward));
	}

	public void register(Identifier id, Identifier species, Handler handler) {
		requireFree(id);
		callbacks.put(id, new Callback(species, handler));
	}

	private void requireFree(Identifier id) {
		Objects.requireNonNull(id);
		if (defaults.containsKey(id) || callbacks.containsKey(id)) {
			throw new IllegalArgumentException("Duplicate work reward: " + id);
		}
	}

	public Map<Identifier, WorkReward> defaults() { return Map.copyOf(defaults); }
	public Map<Identifier, Callback> callbacks() { return Map.copyOf(callbacks); }
}
