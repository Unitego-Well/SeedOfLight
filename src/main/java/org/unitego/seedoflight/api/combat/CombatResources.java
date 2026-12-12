package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Holder;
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
		float physical = scaled(target, amounts, Channel.PHYSICS, CombatAttributes.PHYSICAL);
		float erosion = scaled(target, amounts, Channel.EROSION, CombatAttributes.EROSION);
		float spirit = scaled(target, amounts, Channel.SPIRIT, CombatAttributes.SPIRIT);
		float soul = scaled(target, amounts, Channel.THE_SOUL, CombatAttributes.SOUL);
		float overflow = drain(target, Resource.SPIRIT, "containment:rationality", CombatAttributes.MAX_RATIONALITY, spirit + erosion)
				+ drain(target, Resource.SOUL, "containment:soul", CombatAttributes.MAX_SOUL, soul);
		return physical + erosion + overflow;
	}

	private static float scaled(LivingEntity target, Map<Channel, Float> amounts, Channel channel, Holder<Attribute> vulnerability) {
		float amount = amounts.getOrDefault(channel, 0F);
		if (!Float.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid channel value");
		if (amount == 0) return 0;
		return (float) Math.min(Float.MAX_VALUE, amount * Math.max(0, target.getAttributeValue(vulnerability)));
	}

	public static float fraction(LivingEntity target, Resource resource) {
		boolean spirit = resource == Resource.SPIRIT;
		float limit = (float) target.getAttributeValue(spirit ? CombatAttributes.MAX_RATIONALITY : CombatAttributes.MAX_SOUL);
		if (!(limit > 0)) return 0;
		var balances = SeedOfLight.STANDALONE ? target.getExistingDataOrNull(CombatAttachments.RESOURCES) : null;
		return current(target, resource, spirit ? "containment:rationality" : "containment:soul", limit, balances) / limit;
	}

	public static void restore(LivingEntity target, Resource resource, float amount) {
		if (!Float.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid resource recovery");
		if (amount == 0) return;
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
		return Math.clamp(initial + Math.max(0, now - last) / 20F, 0, limit);
	}

	private static float drain(LivingEntity target, Resource resource, String key, Holder<Attribute> maximum, float cost) {
		if (cost <= 0) return 0;
		return change(target, resource, key, maximum, cost);
	}

	private static float change(LivingEntity target, Resource resource, String key, Holder<Attribute> maximum, float cost) {
		var data = target.getPersistentData();
		float limit = (float) target.getAttributeValue(maximum);
		var balances = SeedOfLight.STANDALONE ? target.getExistingDataOrNull(CombatAttachments.RESOURCES) : null;
		float current = current(target, resource, key, limit, balances);
		var event = NeoForge.EVENT_BUS.post(new ResourceDamageEvent(target, resource, current, cost));
		float balance = current - event.damage();
		float remaining = Math.clamp(balance, 0, limit);
		if (balances == null) data.putFloat(key, remaining);
		else target.setData(CombatAttachments.RESOURCES, balances.with(resource, remaining, limit));
		data.putLong(key + "_tick", target.level().getGameTime());
		return Math.max(0, -balance);
	}
}
