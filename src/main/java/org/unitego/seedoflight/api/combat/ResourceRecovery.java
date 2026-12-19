package org.unitego.seedoflight.api.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;

import static org.unitego.seedoflight.api.combat.CombatAttributes.*;

/// Ordinary cooldowns are local to the loaded entity. Only the soul depletion deadline survives a reload.
final class ResourceRecovery {
	private long nextMind;
	private long nextSoul;

	static void init() {
		NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post event) -> {
			if (event.getHealthDamage() > 0) pause(event.getEntity());
		});
		NeoForge.EVENT_BUS.addListener((ResourceDamageEvent.Loss event) -> pause(event.target()));
	}

	static void join(LivingEntity living, boolean loadedFromDisk) {
		if (living.hasData(CombatAttachments.RESOURCES)) {
			if (!living.hasData(CombatAttachments.BREAK)) ResourceBreaks.refresh(living);
			return;
		}
		var data = living.getPersistentData();
		boolean saved = data.contains("containment:rationality") || data.contains("containment:soul");
		if (saved) {
			CombatAttachments.CurrentValues.sync(living, data);
			if (!living.hasData(CombatAttachments.BREAK)) ResourceBreaks.refresh(living);
		}
		if (living instanceof Player || data.getBooleanOr("seed_of_light:resources_initialized", false)) return;
		// Independent balances are created lazily. Remember the first join even while both pools are full.
		data.putBoolean("seed_of_light:resources_initialized", true);
		if (loadedFromDisk || saved || living.hasData(CombatAttachments.BREAK)) return;
		double maximum = living.getMaxHealth() * 0.5;
		var mind = living.getAttribute(MAX_RATIONALITY);
		var soul = living.getAttribute(MAX_SOUL);
		if (mind != null) mind.setBaseValue(maximum);
		if (soul != null) soul.setBaseValue(maximum);
	}

	private static long deadline(long now, double seconds) {
		long ticks = Math.max(1L, (long) Math.ceil(seconds * 20));
		return now > Long.MAX_VALUE - ticks ? Long.MAX_VALUE : now + ticks;
	}

	private static ResourceRecovery clock(LivingEntity entity) {
		var clock = entity.getExistingDataOrNull(CombatAttachments.RECOVERY_CLOCK);
		if (clock == null) {
			clock = new ResourceRecovery();
			entity.setData(CombatAttachments.RECOVERY_CLOCK, clock);
		}
		return clock;
	}

	private static void pause(LivingEntity entity) {
		if (!entity.isAlive() || entity.level().isClientSide() || ResourceBreaks.boss(entity)) return;
		var clock = clock(entity);
		long now = entity.level().getGameTime();
		clock.nextMind = Math.max(clock.nextMind, deadline(now, entity.getAttributeValue(RATIONALITY_RECOVERY_DELAY)));
		clock.nextSoul = Math.max(clock.nextSoul, deadline(now, entity.getAttributeValue(SOUL_RECOVERY_DELAY)));
	}

	static void tick(LivingEntity entity, float mind, float maxMind, float soul, float maxSoul) {
		long now = entity.level().getGameTime();
		var clock = clock(entity);
		if (mind >= 0 && mind < maxMind && now >= clock.nextMind) {
			clock.nextMind = recover(entity, Resource.SPIRIT, maxMind, now, clock.nextMind);
		}
		if (soul < maxSoul && now >= clock.nextSoul) {
			clock.nextSoul = recover(entity, Resource.SOUL, maxSoul, now, clock.nextSoul);
		}
	}

	private static long recover(LivingEntity entity, Resource resource, float max, long now, long next) {
		boolean mind = resource == Resource.SPIRIT;
		double interval = entity.getAttributeValue(mind ? RATIONALITY_RECOVERY_INTERVAL : SOUL_RECOVERY_INTERVAL);
		if (next == 0) return deadline(now, interval);
		if (!mind) {
			var until = entity.getExistingDataOrNull(CombatAttachments.RECOVERY);
			if (until != null && now < until) return next;
		}
		double base = entity.getAttributeValue(mind ? RATIONALITY_RECOVERY_AMOUNT : SOUL_RECOVERY_AMOUNT);
		float ratio = ResourceBreaks.boss(entity) ? 0.05F : 0.01F;
		CombatResources.restore(entity, resource, (float) Math.min(Float.MAX_VALUE, base + max * ratio));
		return deadline(now, interval);
	}
}
