package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

public final class CombatShields {
	private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(BuiltInRegistries.MOB_EFFECT, "lobecorp");
	private static final Channel[] CHANNELS = Channel.values();
	private static final DeferredHolder<MobEffect, MobEffect> PHYSICS = register(Channel.PHYSICS, 0xFF5555);
	private static final DeferredHolder<MobEffect, MobEffect> SPIRIT = register(Channel.SPIRIT, 0xFFFFFF);
	private static final DeferredHolder<MobEffect, MobEffect> EROSION = register(Channel.EROSION, 0xAA55AA);
	private static final DeferredHolder<MobEffect, MobEffect> SOUL = register(Channel.THE_SOUL, 0x55FFFF);

	private CombatShields() {}

	private static String key(Channel channel) {
		return channel == Channel.THE_SOUL ? "soul" : channel.getSerializedName();
	}

	private static DeferredHolder<MobEffect, MobEffect> register(Channel channel, int color) {
		return EFFECTS.register(key(channel) + "_absorption_shield", () -> new MobEffect(MobEffectCategory.BENEFICIAL, color) {});
	}

	public static Holder<MobEffect> effect(Channel channel) {
		return switch (channel) {
			case PHYSICS -> PHYSICS;
			case SPIRIT -> SPIRIT;
			case EROSION -> EROSION;
			case THE_SOUL -> SOUL;
		};
	}

	public static void init(IEventBus bus) {
		EFFECTS.register(bus);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatShields::added);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (MobEffectEvent.Remove event) -> {
			if (!event.isCanceled()) clear(event.getEntity(), event.getEffect());
		});
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (MobEffectEvent.Expired event) -> {
			var instance = event.getEffectInstance();
			if (!event.isCanceled() && instance != null) clear(event.getEntity(), instance.getEffect());
		});
	}

	private static void added(MobEffectEvent.Added event) {
		var target = event.getEntity();
		if (target.level().isClientSide()) return;
		var incoming = event.getEffectInstance();
		var old = event.getOldEffectInstance();
		if (old != null && old.getAmplifier() > incoming.getAmplifier()) return;
		for (var channel : CHANNELS) {
			if (!incoming.getEffect().equals(effect(channel))) continue;
			for (var other : CHANNELS) if (other != channel) target.removeEffect(effect(other));
			float capacity = (incoming.getAmplifier() + 1F) * 10F;
			var data = target.getData(CombatAttachments.SHIELDS).copy();
			write(data, channel, capacity, capacity);
			target.setData(CombatAttachments.SHIELDS, data);
			return;
		}
	}

	private static void clear(LivingEntity target, Holder<MobEffect> removed) {
		if (target.level().isClientSide()) return;
		var data = target.getExistingDataOrNull(CombatAttachments.SHIELDS);
		if (data == null) return;
		for (var channel : CHANNELS) {
			if (!removed.equals(effect(channel))) continue;
			var next = data.copy();
			write(next, channel, 0, 0);
			target.setData(CombatAttachments.SHIELDS, next);
			return;
		}
	}

	static void write(CompoundTag data, Channel channel, float amount, float maximum) {
		for (var field : CHANNELS) {
			if (field != channel && data.contains(key(field))) continue;
			var pool = data.getCompoundOrEmpty(key(field));
			pool.putFloat("amount", field == channel ? amount : 0);
			pool.putFloat("maximum", field == channel ? maximum : 0);
			data.put(key(field), pool);
		}
	}

	static float amount(CompoundTag data, Channel channel) {
		var pool = data.getCompoundOrEmpty(key(channel));
		float maximum = pool.getFloatOr("maximum", 0);
		float value = pool.getFloatOr("amount", 0);
		return maximum > 0 && Float.isFinite(maximum) && Float.isFinite(value) ? Math.clamp(value, 0, maximum) : 0;
	}

	public static float remaining(LivingEntity target, Channel channel) {
		if (!SeedOfLight.STANDALONE) return 0;
		var data = target.getExistingDataOrNull(CombatAttachments.SHIELDS);
		return data != null && target.hasEffect(effect(channel)) ? amount(data, channel) : 0;
	}

	static float absorb(LivingEntity target, Channel channel, float damage) {
		if (damage <= 0 || !SeedOfLight.STANDALONE) return damage;
		float available = remaining(target, channel);
		if (available <= 0 || target.level().isClientSide()) return damage;
		var data = target.getData(CombatAttachments.SHIELDS).copy();
		float absorbed = Math.min(available, damage);
		float left = available - absorbed;
		write(data, channel, left, data.getCompoundOrEmpty(key(channel)).getFloatOr("maximum", 0));
		target.setData(CombatAttachments.SHIELDS, data);
		if (left == 0) target.removeEffect(effect(channel));
		return damage - absorbed;
	}
}
