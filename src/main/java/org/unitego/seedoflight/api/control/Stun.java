package org.unitego.seedoflight.api.control;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.combat.CombatAttributes;

public final class Stun {
	private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(BuiltInRegistries.MOB_EFFECT, "lobecorp");
	public static final DeferredHolder<MobEffect, MobEffect> EFFECT = EFFECTS.register("stun", () ->
			new MobEffect(MobEffectCategory.HARMFUL, 0xFFFFFF) {
				@Override public void onEffectStarted(LivingEntity entity, int amplifier) {
					super.onEffectStarted(entity, amplifier);
					if (amplifier >= 2 && entity.level() instanceof ServerLevel) {
						entity.stopUsingItem();
						if (entity instanceof Interruptible actor) actor.interruptForStun();
					}
				}
			}
					.addAttributeModifier(Attributes.MOVEMENT_SPEED, Identifier.parse("lobecorp:effect.stun_movement_speed"),
							Operation.ADD_MULTIPLIED_TOTAL, amplifier -> Math.max(-1, -0.5 * (amplifier + 1)))
					.addAttributeModifier(Attributes.ATTACK_SPEED, Identifier.parse("lobecorp:effect.stun_attack_speed"),
							Operation.ADD_MULTIPLIED_TOTAL, Stun::speedModifier)
					.addAttributeModifier(CombatAttributes.SKILL_COOLDOWN_SPEED, Identifier.parse("lobecorp:effect.stun_cooldown_speed"),
							Operation.ADD_MULTIPLIED_TOTAL, Stun::speedModifier));

	private static double speedModifier(int amplifier) {
		return amplifier >= 2 ? -1 : -0.25 * (amplifier + 1);
	}

	private Stun() {}

	/// Cancel actions whose normal update is suspended with the mob's AI.
	public interface Interruptible {
		void interruptForStun();
	}

	public static boolean preventsActions(LivingEntity entity) {
		if (!SeedOfLight.STANDALONE) return false;
		var effect = entity.getEffect(EFFECT);
		return effect != null && effect.getAmplifier() >= 2;
	}

	public static void init(IEventBus bus) {
		EFFECTS.register(bus);
		var events = NeoForge.EVENT_BUS;
		events.addListener(EventPriority.HIGHEST, (LivingEntityUseItemEvent.Start event) -> {
			if (preventsActions(event.getEntity())) event.setCanceled(true);
		});
		events.addListener(EventPriority.HIGHEST, (LivingEntityUseItemEvent.Tick event) -> {
			if (preventsActions(event.getEntity())) {
				// Stop first so a cancelled tick cannot finish consuming the item.
				event.getEntity().stopUsingItem();
				event.setCanceled(true);
			}
		});
		events.addListener(EventPriority.HIGHEST, (LivingEntityUseItemEvent.Stop event) -> {
			if (preventsActions(event.getEntity())) event.setCanceled(true);
		});
		events.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickItem event) -> {
			if (preventsActions(event.getEntity())) {
				event.setCancellationResult(InteractionResult.FAIL);
				event.setCanceled(true);
			}
		});
		events.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.RightClickBlock event) -> {
			if (preventsActions(event.getEntity())) {
				event.setCancellationResult(InteractionResult.FAIL);
				event.setCanceled(true);
			}
		});
		events.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.EntityInteract event) -> {
			if (preventsActions(event.getEntity())) {
				event.setCancellationResult(InteractionResult.FAIL);
				event.setCanceled(true);
			}
		});
		events.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.EntityInteractSpecific event) -> {
			if (preventsActions(event.getEntity())) {
				event.setCancellationResult(InteractionResult.FAIL);
				event.setCanceled(true);
			}
		});
		events.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.LeftClickBlock event) -> {
			if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.ABORT && preventsActions(event.getEntity())) {
				event.setCanceled(true);
			}
		});
		events.addListener(EventPriority.HIGHEST, (BreakBlockEvent event) -> {
			if (preventsActions(event.getPlayer())) event.setCanceled(true);
		});
	}
}
