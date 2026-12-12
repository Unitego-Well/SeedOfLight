package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.neoforged.neoforge.common.NeoForge;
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

	private static float drain(LivingEntity target, Resource resource, String key, Holder<Attribute> maximum, float cost) {
		if (cost <= 0) return 0;
		var data = target.getPersistentData();
		long now = target.level().getGameTime();
		float limit = (float) target.getAttributeValue(maximum);
		float recovered = Math.max(0, now - data.getLongOr(key + "_tick", now)) / 20F;
		float current = Math.clamp(data.getFloatOr(key, limit) + recovered, 0, limit);
		var event = NeoForge.EVENT_BUS.post(new ResourceDamageEvent(target, resource, current, cost));
		float balance = current - event.damage();
		data.putFloat(key, Math.clamp(balance, 0, limit));
		data.putLong(key + "_tick", now);
		return Math.max(0, -balance);
	}
}
