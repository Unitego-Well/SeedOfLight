package org.unitego.seedoflight.api.control;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Stun {
	private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(BuiltInRegistries.MOB_EFFECT, "lobecorp");
	public static final DeferredHolder<MobEffect, MobEffect> EFFECT = EFFECTS.register("stun", () ->
			new MobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF) {}
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, Identifier.parse("lobecorp:effect.stun_movement_speed"),
							Operation.ADD_MULTIPLIED_TOTAL, amplifier -> Math.max(-1, -0.5 * (amplifier + 1)))
					.addAttributeModifier(Attributes.ATTACK_SPEED, Identifier.parse("lobecorp:effect.stun_attack_speed"),
							Operation.ADD_MULTIPLIED_TOTAL, amplifier -> amplifier >= 2 ? -1 : -0.25 * (amplifier + 1)));

	private Stun() {}

	public static void init(IEventBus bus) { EFFECTS.register(bus); }
}
