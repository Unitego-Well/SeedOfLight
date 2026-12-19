package org.unitego.seedoflight.api.combat;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.control.Stun;

import java.util.Optional;

public final class ResourceBreaks {
	public static final ResourceKey<Registry<PanicType>> PANIC_TYPE =
			ResourceKey.createRegistryKey(Identifier.parse("lobecorp:panic_type"));
	public static final ResourceKey<Registry<SoulType>> SOUL_TYPE =
			ResourceKey.createRegistryKey(Identifier.parse("lobecorp:soul_type"));
	private static final TagKey<EntityType<?>> BOSS = TagKey.create(Registries.ENTITY_TYPE, Identifier.parse("lobecorp:boss"));
	private static final Identifier HEALTH = Identifier.parse("lobecorp:soul_fracture_health");
	private static final Identifier VULNERABILITY = Identifier.parse("lobecorp:soul_fracture_damage_taken");

	static final StreamCodec<ByteBuf, CompoundTag> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.optional(Identifier.STREAM_CODEC), state -> type(state, "panic_type"),
			ByteBufCodecs.optional(Identifier.STREAM_CODEC), state -> type(state, "soul_type"),
			ByteBufCodecs.BOOL, state -> state.getBooleanOr("panic_broken", false),
			ByteBufCodecs.BOOL, state -> state.getBooleanOr("soul_broken", false),
			ByteBufCodecs.DOUBLE, state -> state.getDoubleOr("soul_health_penalty_ratio", 0),
			ResourceBreaks::readState);

	private ResourceBreaks() {}

	private static Optional<Identifier> type(CompoundTag state, String key) {
		return state.getString(key).filter(value -> !value.isEmpty()).map(Identifier::tryParse)
				.filter(id -> id.toString().length() <= FriendlyByteBuf.MAX_STRING_LENGTH);
	}

	private static CompoundTag readState(Optional<Identifier> panic, Optional<Identifier> soul, boolean panicBroken,
	                                     boolean soulBroken, double penalty) {
		var state = new CompoundTag();
		panic.ifPresent(type -> state.putString("panic_type", type.toString()));
		soul.ifPresent(type -> state.putString("soul_type", type.toString()));
		state.putBoolean("panic_broken", panicBroken);
		state.putBoolean("soul_broken", soulBroken);
		state.putDouble("soul_health_penalty_ratio", Double.isFinite(penalty) ? Math.clamp(penalty, 0, 1) : 0);
		return state;
	}

	static void init(IEventBus bus) {
		PanicTypes.init(bus);
		SoulTypes.init(bus);
		NeoForge.EVENT_BUS.addListener((AttackEntityEvent event) -> {
			if (preventsCombat(event.getEntity())) event.setCanceled(true);
		});
		NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Start event) -> {
			if (event.getItem().getItem() instanceof ProjectileWeaponItem && preventsCombat(event.getEntity())) {
				event.setCanceled(true);
			}
		});
		NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post event) -> {
			if (event.getEntity() instanceof LivingEntity living && !living.level().isClientSide() && living.isAlive()
					&& (living.hasData(CombatAttachments.BREAK) || living.hasData(CombatAttachments.RESOURCES))) {
				update(living, Update.TICK, null);
			}
		});
	}

	static boolean boss(LivingEntity entity) {
		return entity.is(Tags.EntityTypes.BOSSES) || entity.is(BOSS);
	}

	private static DeferredHolder<PanicType, PanicType> defaultPanic(LivingEntity entity, boolean boss) {
		if (boss) return PanicTypes.AGITATED;
		return entity instanceof Enemy || entity.getType().getCategory() == MobCategory.MONSTER
				? PanicTypes.ATROPHIED : PanicTypes.PANIC;
	}

	public static ResourceBreakState snapshot(LivingEntity entity) {
		if (!SeedOfLight.STANDALONE) return ResourceBreakState.EMPTY;
		var state = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		if (state == null) return ResourceBreakState.EMPTY;
		return new ResourceBreakState(
				type(state, "panic_type").map(id -> DeferredHolder.create(PANIC_TYPE, id)),
				type(state, "soul_type").map(id -> DeferredHolder.create(SOUL_TYPE, id)),
				state.getBooleanOr("panic_broken", false), state.getBooleanOr("soul_broken", false),
				state.getDoubleOr("soul_health_penalty_ratio", 0));
	}

	public static void setPanicType(LivingEntity entity, Holder<PanicType> type) {
		if (!SeedOfLight.STANDALONE || entity.level().isClientSide() || !entity.isAlive()) return;
		var state = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		if (state != null && state.contains("panic_type") && state.getBooleanOr("panic_broken", false)) return;
		assign(entity, state, "panic_type", type, PanicTypes.registry());
	}

	public static void setSoulType(LivingEntity entity, Holder<SoulType> type) {
		if (!SeedOfLight.STANDALONE || entity.level().isClientSide() || !entity.isAlive()) return;
		var state = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		if (state != null && state.contains("soul_type") && (state.getBooleanOr("soul_broken", false)
				|| state.getDoubleOr("soul_health_penalty_ratio", 0) > 0)) return;
		assign(entity, state, "soul_type", type, SoulTypes.registry());
	}

	private static <T> void assign(LivingEntity entity, @Nullable CompoundTag state, String key,
	                               Holder<T> holder, Registry<T> registry) {
		var id = holder.isBound() ? registry.getKey(holder.value()) : null;
		if (id == null) throw new IllegalArgumentException("资源耗尽类型尚未注册");
		if (state != null && state.contains(key)) {
			var previous = type(state, key).map(registry::getValue).orElse(null);
			if (previous == null || previous == holder.value()) return;
			if (previous instanceof CombatPanicType) CombatPanicType.clearModifiers(entity);
		}
		var next = state == null ? new CompoundTag() : state.copy();
		next.putString(key, id.toString());
		update(entity, Update.APPLY, next);
	}

	static boolean panicBroken(LivingEntity entity) {
		var state = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		return state != null && state.getBooleanOr("panic_broken", false);
	}

	private static @Nullable PanicType panicType(LivingEntity entity) {
		var state = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		return state == null ? null : type(state, "panic_type").map(PanicTypes.registry()::getValue).orElse(null);
	}

	public static boolean preventsCombat(LivingEntity entity) {
		if (!SeedOfLight.STANDALONE) return false;
		if (Stun.preventsActions(entity)) return true;
		var panic = panicType(entity);
		return panic != null && panic.preventsCombat(entity);
	}

	static float outgoing(LivingEntity entity) {
		var panic = panicType(entity);
		return panic == null ? 1.0F : panic.outgoingMultiplier(entity);
	}

	static void join(LivingEntity entity) {
		if (entity.isAlive()) update(entity, Update.APPLY, null);
	}

	static void changed(LivingEntity entity, Resource resource) {
		if (!entity.isAlive()) return;
		update(entity, Update.CHANGE, null);
		if (resource == Resource.SPIRIT && entity.isAlive()) {
			var behavior = panicType(entity);
			if (behavior != null) behavior.onRationalityChanged(entity);
		}
	}

	private enum Update { APPLY, TICK, CHANGE }

	private static void update(LivingEntity entity, Update update, @Nullable CompoundTag assigned) {
		var stored = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		var state = assigned == null ? stored : assigned;
		if (assigned == null && (state == null || !state.contains("panic_type") || !state.contains("soul_type"))) {
			boolean boss = boss(entity);
			state = stored == null ? new CompoundTag() : stored.copy();
			if (!state.contains("panic_type")) {
				state.putString("panic_type", defaultPanic(entity, boss).getId().toString());
			}
			if (!state.contains("soul_type")) {
				var defaultSoul = boss ? SoulTypes.FRACTURED_ECHO : SoulTypes.FINAL_CURTAIN;
				state.putString("soul_type", defaultSoul.getId().toString());
			}
		}
		float mind = CombatResources.balance(entity, Resource.SPIRIT);
		float soul = CombatResources.balance(entity, Resource.SOUL);
		float maxSoul = CombatResources.maximum(entity, Resource.SOUL);
		float maxMind = CombatResources.maximum(entity, Resource.SPIRIT);
		boolean wasPanicked = state.getBooleanOr("panic_broken", false);
		boolean wasDepleted = state.getBooleanOr("soul_broken", false);
		boolean panic = CombatResources.broken(Resource.SPIRIT, wasPanicked, mind, maxMind);
		boolean depleted = CombatResources.broken(Resource.SOUL, wasDepleted, soul, maxSoul);
		var soulType = type(state, "soul_type").map(SoulTypes.registry()::getValue).orElse(null);
		double penalty = soulType == null ? 0 : soulType.healthPenaltyRatio(soul, maxSoul);
		if (wasDepleted != depleted || wasPanicked != panic || penalty != state.getDoubleOr("soul_health_penalty_ratio", 0)) {
			if (state == stored) state = state.copy();
			state.putBoolean("panic_broken", panic);
			state.putBoolean("soul_broken", depleted);
			state.putDouble("soul_health_penalty_ratio", penalty);
		}
		if (state != stored) entity.setData(CombatAttachments.BREAK, state);
		var behavior = panicType(entity);
		if (behavior != null) {
			boolean firstAssignment = assigned != null && stored != null && !stored.contains("panic_type")
					&& assigned.contains("panic_type");
			if (panic && (!wasPanicked || firstAssignment)) behavior.onDepleted(entity);
			else if (!panic && wasPanicked) behavior.onRecovered(entity);
			if (update != Update.CHANGE) behavior.tick(entity);
		}
		if (wasDepleted != depleted) {
			long delay = boss(entity) ? 600L : 1200L;
			entity.setData(CombatAttachments.RECOVERY, depleted ? entity.level().getGameTime() + delay : 0L);
		}
		applySoul(entity, soulType, penalty, depleted);
		if (update == Update.TICK && (mind >= 0 && mind < maxMind || soul < maxSoul)) {
			ResourceRecovery.tick(entity, mind, maxMind, soul, maxSoul);
		}
	}

	private static void applySoul(LivingEntity entity, @Nullable SoulType type, double penalty, boolean depleted) {
		if (modifier(entity, Attributes.MAX_HEALTH, HEALTH, -penalty) && penalty > 0 && entity.getHealth() > entity.getMaxHealth()) {
			entity.setHealth(entity.getMaxHealth());
		}
		double vulnerability = depleted && type != null ? type.depletedDamageBonus() : 0;
		modifier(entity, CombatAttributes.DAMAGE_TAKEN, VULNERABILITY, vulnerability);
		if (depleted && type != null && type.weaknessAmplifier() >= 0) {
			entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 2, type.weaknessAmplifier(), false, false, true));
		}
	}

	static boolean modifier(LivingEntity entity, Holder<Attribute> attribute, Identifier id, double amount) {
		var instance = entity.getAttribute(attribute);
		if (instance == null) return false;
		var previous = instance.getModifier(id);
		if (amount == 0) return previous != null && instance.removeModifier(id);
		if (previous != null && previous.amount() == amount
				&& previous.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) return false;
		if (previous != null) instance.removeModifier(id);
		instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		return true;
	}
}
