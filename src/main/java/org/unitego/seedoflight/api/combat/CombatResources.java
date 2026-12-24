package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.util.Map;

public final class CombatResources {
	private CombatResources() {}

	public static float resolve(LivingEntity target, Map<Channel, Float> amounts) {
		return resolve(target, null, amounts);
	}

	/// 即时结算供直接修改资源的调用使用。可能被入伤事件取消的攻击使用 prepare。
	public static float resolve(LivingEntity target, @Nullable LivingEntity attacker, Map<Channel, Float> amounts) {
		return prepare(target, attacker, amounts).commit();
	}

	public static CombatHit prepare(LivingEntity target, @Nullable LivingEntity attacker, Map<Channel, Float> amounts) {
		double multiplier = 1;
		if (SeedOfLight.STANDALONE) {
			var taken = target.getAttribute(CombatAttributes.DAMAGE_TAKEN);
			if (taken != null) {
				multiplier = taken.getValue();
			}
			if (attacker != null) {
				if (attacker != target && ResourceBreaks.preventsCombat(attacker)) return new CombatHit(target, 0, 0, 0, 0);
				multiplier *= ResourceBreaks.outgoing(attacker);
			}
		}
		float physical = scaled(target, amounts, multiplier, Channel.PHYSICS, CombatAttributes.PHYSICAL, CombatAttributes.PHYSICAL_DEFENSE);
		float erosion = scaled(target, amounts, multiplier, Channel.EROSION, CombatAttributes.EROSION, CombatAttributes.EROSION_DEFENSE);
		float spirit = scaled(target, amounts, multiplier, Channel.SPIRIT, CombatAttributes.SPIRIT, CombatAttributes.SPIRIT_DEFENSE);
		float soul = scaled(target, amounts, multiplier, Channel.THE_SOUL, CombatAttributes.SOUL, CombatAttributes.SOUL_DEFENSE);
		return new CombatHit(target, physical, erosion, spirit, soul);
	}

	static float settle(CombatHit hit, boolean commit) {
		var target = hit.target;
		boolean hasMind = (hit.spirit != 0 || hit.erosion > 0) && target.getAttribute(CombatAttributes.MAX_RATIONALITY) != null;
		boolean hasSoul = hit.soul != 0 && target.getAttribute(CombatAttributes.MAX_SOUL) != null;
		float physical = CombatShields.absorb(target, Channel.PHYSICS, hit.physical, commit);
		float erosion = CombatShields.absorb(target, Channel.EROSION, hit.erosion, commit);
		float spirit = CombatShields.absorb(target, Channel.SPIRIT, hasMind ? hit.spirit : hit.spirit * 0.5F, commit);
		float converted = hasSoul ? hit.soul : (float) Math.clamp(hit.soul * 1.5D, 0, Float.MAX_VALUE);
		float soul = CombatShields.absorb(target, Channel.THE_SOUL, converted, commit);
		double health = (double) physical + erosion;
		if (!hasMind) {
			health += spirit;
		}
		if (hasMind && commit) {
			float cost = (float) Math.min(Float.MAX_VALUE, (double) spirit + Math.max(0, erosion));
			if (cost != 0) {
				change(target, Resource.SPIRIT, "containment:rationality", CombatAttributes.MAX_RATIONALITY, cost, hit);
			}
		}
		if (hasSoul && soul != 0) {
			float overflow = commit
					? change(target, Resource.SOUL, "containment:soul", CombatAttributes.MAX_SOUL, soul, hit)
					: Math.max(0, soul - balance(target, Resource.SOUL));
			health += compensation(overflow, target.getAttributeValue(CombatAttributes.MAX_SOUL), target.getMaxHealth());
		} else {
			health += soul;
		}
		if (commit && health < 0) {
			target.heal((float) Math.min(Float.MAX_VALUE, -health));
		}
		return (float) Math.clamp(health, 0, Float.MAX_VALUE);
	}

	static float compensation(float overflow, double limit, float health) {
		if (!Float.isFinite(overflow) || overflow <= 0 || !Double.isFinite(limit) || limit <= 0 || !Float.isFinite(health) || health <= 0) return 0;
		return (float) Math.min(Float.MAX_VALUE, overflow / limit * health);
	}

	private static float scaled(LivingEntity target, Map<Channel, Float> amounts, double multiplier, Channel channel,
	                            Holder<Attribute> vulnerability, Holder<Attribute> defense) {
		float amount = amounts.getOrDefault(channel, 0F);
		if (!Float.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid channel value");
		amount = (float) Math.min(Float.MAX_VALUE, amount * multiplier);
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

	static float maximum(LivingEntity target, Resource resource) {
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
				spirit ? CombatAttributes.MAX_RATIONALITY : CombatAttributes.MAX_SOUL, -amount, null);
	}

	private static float current(LivingEntity target, Resource resource, String key, float limit, CombatAttachments.Balances balances) {
		float initial;
		if (balances != null) {
			initial = balances.current(resource, limit);
		} else if (SeedOfLight.STANDALONE && target.level().isClientSide()) {
			var values = target.getExistingDataOrNull(CombatAttachments.CURRENT_VALUES);
			initial = values == null ? limit : values.current(resource, limit);
		} else {
			initial = target.getPersistentData().getFloatOr(key, limit);
		}
		if (!Float.isFinite(initial)) initial = limit;
		if (SeedOfLight.STANDALONE) return Math.clamp(initial, resource == Resource.SPIRIT ? -limit : 0, limit);
		long now = target.level().getGameTime();
		long last = target.getPersistentData().getLongOr(key + "_tick", now);
		if (resource == Resource.SPIRIT && initial < 0) return Math.max(-limit, initial);
		return Math.clamp(initial + Math.max(0, now - last) / 20F, 0, limit);
	}

	static boolean broken(Resource resource, boolean previous, float remaining, float limit) {
		if (limit <= 0) return false;
		return resource == Resource.SPIRIT ? remaining <= -limit || previous && remaining < 0
				: remaining <= 0 || previous && remaining < limit;
	}

	private static float change(LivingEntity target, Resource resource, String key, Holder<Attribute> maximum, float cost,
	                            @Nullable CombatHit hit) {
		var data = target.getPersistentData();
		float limit = (float) target.getAttributeValue(maximum);
		var balances = SeedOfLight.STANDALONE ? target.getExistingDataOrNull(CombatAttachments.RESOURCES) : null;
		float current = current(target, resource, key, limit, balances);
		var event = NeoForge.EVENT_BUS.post(new ResourceDamageEvent(target, resource, current, cost));
		float balance = current - event.damage();
		boolean spirit = resource == Resource.SPIRIT;
		float remaining = Math.clamp(balance, spirit ? -limit : 0, limit);
		if (!SeedOfLight.STANDALONE) {
			data.putFloat(key, remaining);
			data.putLong(key + "_tick", target.level().getGameTime());
		} else if (!target.level().isClientSide()) {
			if (balances == null) {
				data.putFloat(key, remaining);
				CombatAttachments.CurrentValues.sync(target, data);
			} else if (remaining != current) {
				target.setData(CombatAttachments.RESOURCES, balances.with(resource, remaining, limit));
			}
			if (remaining != current) ResourceBreaks.changed(target, resource);
		}
		if (cost > 0 && remaining < current) {
			hit.recordLoss();
			float lost = (float) Math.min(Float.MAX_VALUE, (double) current - remaining);
			NeoForge.EVENT_BUS.post(new ResourceDamageEvent.Loss(target, resource, lost));
		}
		return Math.max(0, -balance);
	}
}
