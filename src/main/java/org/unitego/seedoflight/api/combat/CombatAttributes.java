package org.unitego.seedoflight.api.combat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.unitego.seedoflight.api.containment.FacilityService;
import org.unitego.seedoflight.api.virtue.VirtueType;
import org.unitego.seedoflight.api.virtue.Virtues;

import java.util.List;

public final class CombatAttributes {
	private static final DeferredRegister<Attribute> REGISTER = DeferredRegister.create(BuiltInRegistries.ATTRIBUTE, "lobecorp");
	public static final DeferredHolder<Attribute, RangedAttribute> MAX_RATIONALITY = register("max_rationality", 20, 0);
	public static final DeferredHolder<Attribute, RangedAttribute> MAX_SOUL = register("max_the_soul", 20, 0);
	public static final DeferredHolder<Attribute, RangedAttribute> RATIONALITY_RECOVERY_AMOUNT = register("rationality_recovery_amount", 1, 0);
	public static final DeferredHolder<Attribute, RangedAttribute> RATIONALITY_RECOVERY_INTERVAL = register("rationality_recovery_interval", 0.5, 0);
	public static final DeferredHolder<Attribute, RangedAttribute> RATIONALITY_RECOVERY_DELAY = register("rationality_recovery_delay", 10, 0);
	public static final DeferredHolder<Attribute, RangedAttribute> SOUL_RECOVERY_AMOUNT = register("soul_recovery_amount", 1, 0);
	public static final DeferredHolder<Attribute, RangedAttribute> SOUL_RECOVERY_INTERVAL = register("soul_recovery_interval", 0.5, 0);
	public static final DeferredHolder<Attribute, RangedAttribute> SOUL_RECOVERY_DELAY = register("soul_recovery_delay", 10, 0);
	public static final DeferredHolder<Attribute, RangedAttribute> SKILL_COOLDOWN_SPEED = register("entity_skill_cooldown_speed", 1, 0, 1024);
	public static final DeferredHolder<Attribute, RangedAttribute> SKILL_COOLDOWN_MULTIPLIER = register("entity_skill_cooldown_multiplier", 1, 0, 1024);
	public static final DeferredHolder<Attribute, RangedAttribute> DAMAGE_TAKEN = register("damage_taken_multiplier", 1, 0, 1024);
	public static final DeferredHolder<Attribute, RangedAttribute> WORK_SUCCESS = register("work_success_rate", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> WORK_SPEED = register("work_speed", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> PHYSICAL = register("physics_vulnerable", 1, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> SPIRIT = register("spirit_vulnerable", 1, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> EROSION = register("erosion_vulnerable", 1.5, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> SOUL = register("the_soul_vulnerable", 2, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> PHYSICAL_DEFENSE = register("physics_defense", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> SPIRIT_DEFENSE = register("spirit_defense", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> EROSION_DEFENSE = register("erosion_defense", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> SOUL_DEFENSE = register("the_soul_defense", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> FORTITUDE = register("fortitude_points", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> PRUDENCE = register("prudence_points", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> TEMPERANCE = register("temperance_points", 0, -1024);
	public static final DeferredHolder<Attribute, RangedAttribute> JUSTICE = register("justice_points", 0, -1024);

	private static DeferredHolder<Attribute, RangedAttribute> register(String name, double base, double minimum) {
		return register(name, base, minimum, minimum == 0 ? Double.MAX_VALUE : 1024);
	}

	private static DeferredHolder<Attribute, RangedAttribute> register(String name, double base, double minimum, double maximum) {
		return REGISTER.register(name, () -> {
			var attribute = new RangedAttribute("attribute.name.lobecorp." + name, base, minimum, maximum);
			attribute.setSyncable(true);
			return attribute;
		});
	}

	private static void copyVirtues(PlayerEvent.Clone event) {
		if (!(event.getEntity() instanceof ServerPlayer player)) return;
		double penalty = event.isWasDeath() ? FacilityService.find(player.level().getServer())
				.map(FacilityService::deathAttributePenalty).orElse(0.0) : 0;
		for (var type : VirtueType.values()) {
			var previous = event.getOriginal().getAttribute(type.attribute());
			var next = player.getAttribute(type.attribute());
			if (previous == null || next == null) continue;
			double base = previous.getBaseValue();
			next.setBaseValue(penalty > 0 ? base - base * penalty : base);
			for (var modifier : previous.getPermanentModifiers()) {
				next.addOrReplacePermanentModifier(modifier);
			}
		}
		Virtues.refresh(player);
	}

	public static void init(IEventBus bus) {
		REGISTER.register(bus);
		ResourceBreaks.init(bus);
		ResourceRecovery.init();
		NeoForge.EVENT_BUS.addListener(CombatAttributes::copyVirtues);
		NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
			if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living) {
				CombatAttachments.DangerState.join(living, event.loadedFromDisk());
				ResourceRecovery.join(living, event.loadedFromDisk());
				ResourceBreaks.join(living);
				Virtues.refresh(living);
			}
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, (LivingIncomingDamageEvent event) -> {
			if (CombatShields.resolved(event)) return;
			double multiplier = event.getEntity().getAttributeValue(DAMAGE_TAKEN);
			if (event.getSource().getEntity() instanceof LivingEntity actor) {
				if (actor != event.getEntity() && ResourceBreaks.preventsCombat(actor)) {
					event.setCanceled(true);
					return;
				}
				multiplier *= ResourceBreaks.outgoing(actor);
			}
			if (multiplier != 1) event.setAmount((float) Math.min(Float.MAX_VALUE, event.getAmount() * multiplier));
		});
		bus.addListener((EntityAttributeModificationEvent event) -> {
			var shared = List.of(MAX_RATIONALITY, MAX_SOUL, DAMAGE_TAKEN, PHYSICAL, SPIRIT, EROSION, SOUL,
					PHYSICAL_DEFENSE, SPIRIT_DEFENSE, EROSION_DEFENSE, SOUL_DEFENSE,
					RATIONALITY_RECOVERY_AMOUNT, RATIONALITY_RECOVERY_INTERVAL, RATIONALITY_RECOVERY_DELAY,
					SOUL_RECOVERY_AMOUNT, SOUL_RECOVERY_INTERVAL, SOUL_RECOVERY_DELAY,
					FORTITUDE, PRUDENCE, TEMPERANCE, JUSTICE);
			for (var type : event.getTypes()) {
				for (var attribute : shared) {
					if (!event.has(type, attribute)) event.add(type, attribute);
				}
			}
			event.add(EntityType.PLAYER, SKILL_COOLDOWN_SPEED);
			event.add(EntityType.PLAYER, SKILL_COOLDOWN_MULTIPLIER);
			event.add(EntityType.PLAYER, WORK_SUCCESS);
			event.add(EntityType.PLAYER, WORK_SPEED);
		});
	}
}
