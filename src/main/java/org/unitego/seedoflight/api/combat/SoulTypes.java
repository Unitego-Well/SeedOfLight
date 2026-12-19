package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Registry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class SoulTypes {
	private static final DeferredRegister<SoulType> REGISTER = DeferredRegister.create(ResourceBreaks.SOUL_TYPE, "lobecorp");
	public static final DeferredHolder<SoulType, SoulType> FINAL_CURTAIN =
			register("final_curtain", () -> new SoulType(0.1, -1, 0.1));
	public static final DeferredHolder<SoulType, SoulType> FRACTURED_ECHO =
			register("fractured_echo", () -> new SoulType(0.5, 0, 0.05));

	private SoulTypes() {}

	private static DeferredHolder<SoulType, SoulType> register(String name, Supplier<SoulType> type) {
		return REGISTER.register(name, type);
	}

	static void init(IEventBus bus) {
		REGISTER.makeRegistry(builder -> builder.sync(true));
		REGISTER.register(bus);
	}

	static Registry<SoulType> registry() {
		return REGISTER.getRegistry().get();
	}
}
