package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Registry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PanicTypes {
	private static final DeferredRegister<PanicType> REGISTER = DeferredRegister.create(ResourceBreaks.PANIC_TYPE, "lobecorp");
	public static final DeferredHolder<PanicType, PanicType> PANIC = register("panic", CombatPanicType.Behavior.PANIC);
	public static final DeferredHolder<PanicType, PanicType> ATROPHIED = register("atrophied", CombatPanicType.Behavior.ATROPHIED);
	public static final DeferredHolder<PanicType, PanicType> AGITATED = register("agitated", CombatPanicType.Behavior.AGITATED);

	private PanicTypes() {}

	private static DeferredHolder<PanicType, PanicType> register(String name, CombatPanicType.Behavior behavior) {
		return REGISTER.register(name, () -> new CombatPanicType(behavior));
	}

	static void init(IEventBus bus) {
		REGISTER.makeRegistry(builder -> builder.sync(true));
		REGISTER.register(bus);
	}

	static Registry<PanicType> registry() {
		return REGISTER.getRegistry().get();
	}
}
