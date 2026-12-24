package org.unitego.seedoflight.api.combat;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class CombatShields {
	private static final ModConfigSpec.Builder RULES = new ModConfigSpec.Builder().push("combat").push("shields");
	private static final ModConfigSpec.BooleanValue MULTIPLE = RULES.define("enable_multi_shield", false);
	private static final ModConfigSpec.BooleanValue IMMUNITY = RULES.define("enable_shield_damage_immunity", false);
	private static final ModConfigSpec.DoubleValue PER_LEVEL = RULES.defineInRange("shield_additional_value_per_level", 10D, 0D, 1000D);
	private static final ModConfigSpec CONFIG = RULES.pop(2).build();
	// A cancelled incoming event may never reach Pre. Its container must not be kept alive.
	private static final Map<DamageContainer, Hit> RESOLVED = Collections.synchronizedMap(new WeakHashMap<>());
	private static final ScopedValue<Hit> CURRENT = ScopedValue.newInstance();

	private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(BuiltInRegistries.MOB_EFFECT, "lobecorp");
	private static final Channel[] CHANNELS = Channel.values();
	private static final DeferredHolder<MobEffect, MobEffect> PHYSICS = register(Channel.PHYSICS, 0xFF5555);
	private static final DeferredHolder<MobEffect, MobEffect> SPIRIT = register(Channel.SPIRIT, 0xFFFFFF);
	private static final DeferredHolder<MobEffect, MobEffect> EROSION = register(Channel.EROSION, 0xAA55AA);
	private static final DeferredHolder<MobEffect, MobEffect> SOUL = register(Channel.THE_SOUL, 0x55FFFF);

	// 与原 LcShieldState 保持相同的四池顺序，只同步余额和容量。
	static final StreamCodec<ByteBuf, CompoundTag> STREAM_CODEC = new StreamCodec<>() {
		@Override public void encode(ByteBuf buffer, CompoundTag state) {
			for (var channel : CHANNELS) {
				buffer.writeFloat(amount(state, channel));
				buffer.writeFloat(maximum(state, channel));
			}
		}

		@Override public CompoundTag decode(ByteBuf buffer) {
			var state = new CompoundTag();
			for (var channel : CHANNELS) {
				write(state, channel, buffer.readFloat(), buffer.readFloat());
			}
			return state;
		}
	};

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

	public static void init(IEventBus bus, ModContainer container) {
		container.registerConfig(ModConfig.Type.SERVER, CONFIG);
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, CombatShields::bind);
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatShields::beforeDamage);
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

	/// Apply the health remainder of CombatResources.resolve without repeating multipliers or shields.
	public static boolean hurtResolved(ServerLevel level, LivingEntity target, DamageSource source, float amount) {
		if (amount <= 0 || !Float.isFinite(amount)) return false;
		return hurt(level, target, source, amount, null);
	}

	static boolean hurt(ServerLevel level, LivingEntity target, DamageSource source, float amount, CombatHit pending) {
		var hit = new Hit(target, source, pending, amount);
		return ScopedValue.where(CURRENT, hit).call(() -> {
			if (amount > 0) return target.hurtServer(level, source, amount);
			if (target.isDeadOrDying() || target.isInvulnerableTo(level, source)) return false;

			// 纯资源命中仍允许取消，但不触发原版击退、无敌帧或受伤动画。
			var container = new DamageContainer(source, 0);
			if (CommonHooks.onEntityIncomingDamage(target, container)) return false;

			float overflow = CommonHooks.onLivingDamagePre(target, container);
			return overflow > 0 && hurtResolved(level, target, source, overflow);
		});
	}

	private static void bind(LivingIncomingDamageEvent event) {
		if (CURRENT.isBound()) {
			CURRENT.get().matches(event.getEntity(), event.getContainer());
		}
	}

	/// For melee attacks already inside NeoForge's damage pipeline.
	public static void setResolved(LivingIncomingDamageEvent event, float amount) {
		defer(event, null, amount);
	}

	static void defer(LivingIncomingDamageEvent event, CombatHit pending, float amount) {
		event.setAmount(amount);
		RESOLVED.put(event.getContainer(), new Hit(event.getEntity(), event.getSource(), pending, amount));
	}

	/// 当前容器已完成四色结算，后续入伤监听器只处理生命余量。
	public static boolean resolved(LivingIncomingDamageEvent event) {
		return RESOLVED.containsKey(event.getContainer())
				|| CURRENT.isBound() && CURRENT.get().matches(event.getEntity(), event.getContainer());
	}

	private static void beforeDamage(LivingDamageEvent.Pre event) {
		var target = event.getEntity();
		if (target.level().isClientSide()) return;

		var hit = RESOLVED.remove(event.getContainer());
		if (hit == null && CURRENT.isBound() && CURRENT.get().matches(target, event.getContainer())) {
			hit = CURRENT.get();
		}
		if (hit != null) {
			if (hit.pending != null) {
				float actual = hit.pending.commit();
				if (actual != hit.preview) {
					event.setNewDamage(Math.max(0, event.getNewDamage() + (actual - hit.preview)));
				}
			}
			return;
		}
		if (!target.hasData(CombatAttachments.SHIELDS)) return;
		float damage = event.getNewDamage();
		if (!(damage > 0)) return;
		for (var channel : CHANNELS) {
			damage = absorb(target, channel, damage);
			if (damage <= 0) break;
		}
		event.setNewDamage(damage);
	}

	private static void added(MobEffectEvent.Added event) {
		var target = event.getEntity();
		if (target.level().isClientSide()) return;
		var incoming = event.getEffectInstance();
		var old = event.getOldEffectInstance();
		if (old != null && old.getAmplifier() > incoming.getAmplifier()) return;
		for (var channel : CHANNELS) {
			if (!incoming.getEffect().equals(effect(channel))) continue;
			if (!CONFIG.isLoaded() || !MULTIPLE.get()) {
				for (var other : CHANNELS) if (other != channel) target.removeEffect(effect(other));
			}
			float capacity = (float) ((incoming.getAmplifier() + 1D) * (CONFIG.isLoaded() ? PER_LEVEL.get() : 10D));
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

	private static float maximum(CompoundTag data, Channel channel) {
		float maximum = data.getCompoundOrEmpty(key(channel)).getFloatOr("maximum", 0);
		return Float.isFinite(maximum) && maximum > 0 ? maximum : 0;
	}

	static float amount(CompoundTag data, Channel channel) {
		float value = data.getCompoundOrEmpty(key(channel)).getFloatOr("amount", 0);
		return Float.isFinite(value) ? Math.clamp(value, 0, maximum(data, channel)) : 0;
	}

	public static float remaining(LivingEntity target, Channel channel) {
		if (!SeedOfLight.STANDALONE) return 0;
		var data = target.getExistingDataOrNull(CombatAttachments.SHIELDS);
		return data != null && target.hasEffect(effect(channel)) ? amount(data, channel) : 0;
	}

	/// 授予时记录的容量，客户端无需读取服务端的每级护盾配置。
	public static float capacity(LivingEntity target, Channel channel) {
		if (!SeedOfLight.STANDALONE || !target.hasEffect(effect(channel))) return 0;
		var data = target.getExistingDataOrNull(CombatAttachments.SHIELDS);
		return data == null ? 0 : maximum(data, channel);
	}

	static float absorb(LivingEntity target, Channel channel, float damage) {
		return absorb(target, channel, damage, true);
	}

	static float absorb(LivingEntity target, Channel channel, float damage, boolean commit) {
		if (damage <= 0 || !SeedOfLight.STANDALONE) return damage;
		float available = remaining(target, channel);
		if (available <= 0 || target.level().isClientSide()) return damage;
		float absorbed = Math.min(available, damage);
		float left = available - absorbed;
		if (commit) {
			var data = target.getData(CombatAttachments.SHIELDS).copy();
			write(data, channel, left, data.getCompoundOrEmpty(key(channel)).getFloatOr("maximum", 0));
			target.setData(CombatAttachments.SHIELDS, data);
			if (left == 0) {
				target.removeEffect(effect(channel));
			}
		}
		if (left == 0 && CONFIG.isLoaded() && IMMUNITY.get()) return 0;
		return damage - absorbed;
	}

	private static class Hit {
		private final LivingEntity target;
		private final DamageSource source;
		private final CombatHit pending;
		private final float preview;
		private DamageContainer container;

		private Hit(LivingEntity target, DamageSource source, CombatHit pending, float preview) {
			this.pending = pending;
			this.preview = preview;
			this.target = target;
			this.source = source;
		}

		boolean matches(LivingEntity victim, DamageContainer incoming) {
			if (target != victim || source != incoming.getSource()) return false;
			// 即使嵌套伤害复用了来源，只有本次命中的容器已结算。
			if (container == null) {
				container = incoming;
			}
			return container == incoming;
		}
	}
}
