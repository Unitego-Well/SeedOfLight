package org.unitego.seedoflight.api.combat;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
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
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.control.Stun;

import java.util.Optional;

public final class ResourceBreaks {
	private static final TagKey<EntityType<?>> BOSS = TagKey.create(Registries.ENTITY_TYPE, Identifier.parse("lobecorp:boss"));
	private static final Identifier MOVEMENT = Identifier.parse("lobecorp:panic_movement");
	private static final Identifier INCOMING = Identifier.parse("lobecorp:panic_incoming_damage");
	private static final Identifier HEALTH = Identifier.parse("lobecorp:soul_fracture_health");
	private static final Identifier VULNERABILITY = Identifier.parse("lobecorp:soul_fracture_damage_taken");
	private static final String PANIC = "lobecorp:panic";
	private static final String ATROPHIED = "lobecorp:atrophied";
	private static final String AGITATED = "lobecorp:agitated";
	private static final String FINAL_CURTAIN = "lobecorp:final_curtain";
	private static final String FRACTURED_ECHO = "lobecorp:fractured_echo";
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

	static void init() {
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
				refresh(living, true);
			}
		});
	}

	static boolean boss(LivingEntity entity) {
		return entity.is(Tags.EntityTypes.BOSSES) || entity.is(BOSS);
	}

	private static String defaultPanic(LivingEntity entity, boolean boss) {
		if (boss) return AGITATED;
		return entity instanceof Enemy || entity.getType().getCategory() == MobCategory.MONSTER ? ATROPHIED : PANIC;
	}

	public static boolean preventsCombat(LivingEntity entity) {
		if (!SeedOfLight.STANDALONE) return false;
		if (Stun.preventsActions(entity)) return true;
		var state = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		return state != null && state.getBooleanOr("panic_broken", false) && PANIC.equals(state.getStringOr("panic_type", ""));
	}

	static double outgoing(LivingEntity entity) {
		var state = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		if (state == null || CombatResources.balance(entity, Resource.SPIRIT) >= 0) return 1;
		boolean broken = state.getBooleanOr("panic_broken", false);
		return switch (state.getStringOr("panic_type", "")) {
			case ATROPHIED -> broken ? 0.6 : 0.8;
			case AGITATED -> broken ? 1.3 : 1.15;
			default -> 1;
		};
	}

	static void refresh(LivingEntity entity) {
		refresh(entity, false);
	}

	private static void refresh(LivingEntity entity, boolean tick) {
		if (!entity.isAlive() || entity.level().isClientSide()) return;
		var stored = entity.getExistingDataOrNull(CombatAttachments.BREAK);
		var state = stored;
		boolean boss = boss(entity);
		if (state == null || !state.contains("panic_type") || !state.contains("soul_type")) {
			state = state == null ? new CompoundTag() : state.copy();
			if (!state.contains("panic_type")) state.putString("panic_type", defaultPanic(entity, boss));
			if (!state.contains("soul_type")) state.putString("soul_type", boss ? FRACTURED_ECHO : FINAL_CURTAIN);
		}
		float mind = CombatResources.balance(entity, Resource.SPIRIT);
		float soul = CombatResources.balance(entity, Resource.SOUL);
		float maxSoul = CombatResources.maximum(entity, Resource.SOUL);
		float maxMind = CombatResources.maximum(entity, Resource.SPIRIT);
		boolean panic = CombatResources.broken(Resource.SPIRIT, state.getBooleanOr("panic_broken", false),
				mind, maxMind);
		boolean previous = state.getBooleanOr("soul_broken", false);
		boolean depleted = CombatResources.broken(Resource.SOUL, previous, soul, maxSoul);
		if (previous != depleted) {
			long delay = boss ? 600L : 1200L;
			entity.setData(CombatAttachments.RECOVERY, depleted ? entity.level().getGameTime() + delay : 0L);
		}
		var type = state.getStringOr("soul_type", "");
		double penalty = penalty(type, soul, maxSoul);
		if (previous != depleted || panic != state.getBooleanOr("panic_broken", false)
				|| penalty != state.getDoubleOr("soul_health_penalty_ratio", 0)) {
			if (state == stored) state = state.copy();
			state.putBoolean("panic_broken", panic);
			state.putBoolean("soul_broken", depleted);
			state.putDouble("soul_health_penalty_ratio", penalty);
		}
		if (state != stored) entity.setData(CombatAttachments.BREAK, state);
		var behavior = state.getStringOr("panic_type", "");
		boolean stunned = panic && PANIC.equals(behavior);
		if (stunned && entity.isUsingItem() && entity.getUseItem().getItem() instanceof ProjectileWeaponItem) entity.stopUsingItem();
		modifier(entity, Attributes.MOVEMENT_SPEED, MOVEMENT, stunned ? -0.5 : 0);
		modifier(entity, CombatAttributes.DAMAGE_TAKEN, INCOMING, mind < 0 && AGITATED.equals(behavior) ? panic ? 0.5 : 0.15 : 0);
		if (modifier(entity, Attributes.MAX_HEALTH, HEALTH, -penalty) && penalty > 0 && entity.getHealth() > entity.getMaxHealth()) {
			entity.setHealth(entity.getMaxHealth());
		}
		double vulnerability = switch (type) {
			case FINAL_CURTAIN -> 0.1;
			case FRACTURED_ECHO -> 0.05;
			default -> 0;
		};
		modifier(entity, CombatAttributes.DAMAGE_TAKEN, VULNERABILITY, depleted ? vulnerability : 0);
		if (depleted && FRACTURED_ECHO.equals(type)) entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 2, 0, false, false, true));
		if (tick && (mind >= 0 && mind < maxMind || soul < maxSoul)) {
			ResourceRecovery.tick(entity, mind, maxMind, soul, maxSoul);
		}
	}

	static double penalty(String type, float soul, float maximum) {
		if (!(maximum > 0)) return 0;
		double lost = 1 - Math.clamp((double) soul / maximum, 0, 1);
		return switch (type) {
			case FINAL_CURTAIN -> lost * 0.1;
			case FRACTURED_ECHO -> lost * 0.5;
			default -> 0;
		};
	}

	private static boolean modifier(LivingEntity entity, Holder<Attribute> attribute, Identifier id, double amount) {
		var instance = entity.getAttribute(attribute);
		if (instance == null) return false;
		var previous = instance.getModifier(id);
		if (amount == 0) return previous != null && instance.removeModifier(id);
		if (previous != null && previous.amount() == amount) return false;
		if (previous != null) instance.removeModifier(id);
		instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		return true;
	}
}
