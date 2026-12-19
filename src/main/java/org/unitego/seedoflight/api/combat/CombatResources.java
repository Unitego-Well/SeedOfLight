package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.neoforged.neoforge.common.NeoForge;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.util.Map;

public final class CombatResources {
	private CombatResources() {}

	public static float resolve(LivingEntity target, Map<Channel, Float> amounts) {
		float physical = scaled(target, amounts, Channel.PHYSICS, CombatAttributes.PHYSICAL, CombatAttributes.PHYSICAL_DEFENSE);
		float erosion = scaled(target, amounts, Channel.EROSION, CombatAttributes.EROSION, CombatAttributes.EROSION_DEFENSE);
		float spirit = scaled(target, amounts, Channel.SPIRIT, CombatAttributes.SPIRIT, CombatAttributes.SPIRIT_DEFENSE);
		float soul = scaled(target, amounts, Channel.THE_SOUL, CombatAttributes.SOUL, CombatAttributes.SOUL_DEFENSE);
		boolean hasMind = (spirit != 0 || erosion > 0) && target.getAttribute(CombatAttributes.MAX_RATIONALITY) != null;
		boolean hasSoul = soul != 0 && target.getAttribute(CombatAttributes.MAX_SOUL) != null;
		if (!hasMind) spirit *= 0.5F;
		if (!hasSoul) soul = (float) Math.clamp(soul * 1.5D, 0, Float.MAX_VALUE);
		physical = CombatShields.absorb(target, Channel.PHYSICS, physical);
		erosion = CombatShields.absorb(target, Channel.EROSION, erosion);
		spirit = CombatShields.absorb(target, Channel.SPIRIT, spirit);
		soul = CombatShields.absorb(target, Channel.THE_SOUL, soul);
		double health = (double) physical + erosion;
		if (hasMind) {
			float cost = (float) Math.min(Float.MAX_VALUE, (double) spirit + Math.max(0, erosion));
			if (cost != 0) change(target, Resource.SPIRIT, "containment:rationality", CombatAttributes.MAX_RATIONALITY, cost);
		} else {
			health += spirit;
		}
		if (hasSoul && soul != 0) {
			float overflow = change(target, Resource.SOUL, "containment:soul", CombatAttributes.MAX_SOUL, soul);
			if (overflow > 0) health += compensation(overflow, target.getAttributeValue(CombatAttributes.MAX_SOUL), target.getMaxHealth());
		} else {
			health += soul;
		}
		if (health < 0) target.heal((float) Math.min(Float.MAX_VALUE, -health));
		return (float) Math.clamp(health, 0, Float.MAX_VALUE);
	}

	static float compensation(float overflow, double limit, float health) {
		if (!Float.isFinite(overflow) || overflow <= 0 || !Double.isFinite(limit) || limit <= 0 || !Float.isFinite(health) || health <= 0) return 0;
		return (float) Math.min(Float.MAX_VALUE, overflow / limit * health);
	}

	private static float scaled(LivingEntity target, Map<Channel, Float> amounts, Channel channel,
	                            Holder<Attribute> vulnerability, Holder<Attribute> defense) {
		float amount = amounts.getOrDefault(channel, 0F);
		if (!Float.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid channel value");
		if (amount == 0) return 0;
		double coefficient = target.getAttributeValue(vulnerability);
		double scaled = amount * coefficient;
		if (coefficient > 0) scaled = Math.max(0, scaled - target.getAttributeValue(defense));
		return (float) Math.clamp(scaled, -Float.MAX_VALUE, Float.MAX_VALUE);
	}

	public static float fraction(LivingEntity target, Resource resource) {
		float limit = maximum(target, resource);
		return limit > 0 ? Math.max(0, balance(target, resource, limit)) / limit : 0;
	}

	public static float balance(LivingEntity target, Resource resource) {
		float limit = maximum(target, resource);
		return limit > 0 ? balance(target, resource, limit) : 0;
	}

	private static float maximum(LivingEntity target, Resource resource) {
		var attribute = resource == Resource.SPIRIT ? CombatAttributes.MAX_RATIONALITY : CombatAttributes.MAX_SOUL;
		return target.getAttribute(attribute) == null ? 0 : (float) target.getAttributeValue(attribute);
	}

	private static float balance(LivingEntity target, Resource resource, float limit) {
		var balances = SeedOfLight.STANDALONE ? target.getExistingDataOrNull(CombatAttachments.RESOURCES) : null;
		return current(target, resource, resource == Resource.SPIRIT ? "containment:rationality" : "containment:soul", limit, balances);
	}

	public static void restore(LivingEntity target, Resource resource, float amount) {
		if (!Float.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid resource recovery");
		if (amount == 0 || maximum(target, resource) <= 0) return;
		boolean spirit = resource == Resource.SPIRIT;
		change(target, resource, spirit ? "containment:rationality" : "containment:soul",
				spirit ? CombatAttributes.MAX_RATIONALITY : CombatAttributes.MAX_SOUL, -amount);
	}

	private static float current(LivingEntity target, Resource resource, String key, float limit, CombatAttachments.Balances balances) {
		var data = target.getPersistentData();
		long now = target.level().getGameTime();
		long last = data.getLongOr(key + "_tick", now);
		if (resource == Resource.SOUL && SeedOfLight.STANDALONE) {
			var until = target.getExistingDataOrNull(CombatAttachments.RECOVERY);
			if (until != null) last = Math.max(last, until);
		}
		float initial = balances == null ? data.getFloatOr(key, limit) : balances.current(resource, limit);
		if (!Float.isFinite(initial)) initial = limit;
		if (resource == Resource.SPIRIT && initial < 0) return Math.max(-limit, initial);
		return Math.clamp(initial + Math.max(0, now - last) / 20F, 0, limit);
	}

	static boolean broken(Resource resource, boolean previous, float remaining, float limit) {
		if (limit <= 0) return false;
		return resource == Resource.SPIRIT ? remaining <= -limit || previous && remaining < 0
				: remaining <= 0 || previous && remaining < limit;
	}

	private static float change(LivingEntity target, Resource resource, String key, Holder<Attribute> maximum, float cost) {
		var data = target.getPersistentData();
		float limit = (float) target.getAttributeValue(maximum);
		var balances = SeedOfLight.STANDALONE ? target.getExistingDataOrNull(CombatAttachments.RESOURCES) : null;
		float current = current(target, resource, key, limit, balances);
		var event = NeoForge.EVENT_BUS.post(new ResourceDamageEvent(target, resource, current, cost));
		float balance = current - event.damage();
		boolean spirit = resource == Resource.SPIRIT;
		float remaining = Math.clamp(balance, spirit ? -limit : 0, limit);
		if (balances == null) data.putFloat(key, remaining);
		else target.setData(CombatAttachments.RESOURCES, balances.with(resource, remaining, limit));
		data.putLong(key + "_tick", target.level().getGameTime());
		if (SeedOfLight.STANDALONE && limit > 0) {
			var state = target.getExistingDataOrNull(CombatAttachments.BREAK);
			String field = spirit ? "panic_broken" : "soul_broken";
			boolean previous = state != null && state.getBooleanOr(field, false);
			boolean broken = broken(resource, previous, remaining, limit);
			if (previous != broken) {
				var next = state == null ? new CompoundTag() : state.copy();
				next.putBoolean(field, broken);
				target.setData(CombatAttachments.BREAK, next);
			}
		}
		return Math.max(0, -balance);
	}
}
