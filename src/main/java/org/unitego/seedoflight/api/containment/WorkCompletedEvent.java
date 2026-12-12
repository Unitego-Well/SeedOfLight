package org.unitego.seedoflight.api.containment;

import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Objects;
import java.util.function.Consumer;

public final class WorkCompletedEvent extends Event {
	private final WorkContext context;
	private final Consumer<ItemStack> output;

	private WorkCompletedEvent(WorkContext context, Consumer<ItemStack> output) {
		this.context = Objects.requireNonNull(context);
		this.output = Objects.requireNonNull(output);
	}

	public static void post(WorkContext context, Consumer<ItemStack> output) {
		if (!context.level().getServer().isSameThread()) {
			throw new IllegalStateException("Rewards require the server thread");
		}
		NeoForge.EVENT_BUS.post(new WorkCompletedEvent(context, output));
	}

	public WorkContext context() { return context; }

	public void grant(ItemStack stack) {
		if (stack.isEmpty() || stack.getCount() > stack.getMaxStackSize()) {
			throw new IllegalArgumentException("Invalid work reward stack");
		}
		output.accept(stack.copy());
	}
}
