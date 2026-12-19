package org.unitego.seedoflight.api.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.unitego.seedoflight.api.combat.DangerRating.Grade;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.control.EntityGrabState;
import org.unitego.seedoflight.api.control.EntityGrabUtil;

import java.util.Map;
import java.util.Optional;

public final class CombatAttachments {
	private static final DeferredRegister<AttachmentType<?>> TYPES =
			DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "lobecorp");
	static final DeferredHolder<AttachmentType<?>, AttachmentType<DangerState>> DANGER_LEVEL = TYPES.register(
			"danger_level", () -> AttachmentType.builder(() -> DangerState.UNINITIALIZED)
					.serialize(DangerState.CODEC.fieldOf("state")).sync(DangerState.STREAM_CODEC).build());
	public static final DeferredHolder<AttachmentType<?>, AttachmentType<Balances>> RESOURCES = TYPES.register(
			"lc_resources", () -> AttachmentType.builder(Balances::full).serialize(Balances.CODEC.fieldOf("resources"))
					.sync(Balances.STREAM_CODEC).build());
	static final DeferredHolder<AttachmentType<?>, AttachmentType<CurrentValues>> CURRENT_VALUES = TYPES.register(
			"current_resources", () -> AttachmentType.builder(() -> CurrentValues.EMPTY).sync(CurrentValues.STREAM_CODEC).build());
	static final DeferredHolder<AttachmentType<?>, AttachmentType<ResourceRecovery>> RECOVERY_CLOCK = TYPES.register(
			"recovery_clock", () -> AttachmentType.builder(ResourceRecovery::new).build());
	public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> RECOVERY = TYPES.register(
			"resource_recovery", () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG.fieldOf("soul_depleted_until")).build());
	public static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> BREAK = TYPES.register(
			"resource_break", () -> AttachmentType.builder(() -> new CompoundTag()).serialize(CompoundTag.CODEC.fieldOf("state"))
					.sync(ResourceBreaks.STREAM_CODEC).build());
	public static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> SHIELDS = TYPES.register(
			"lc_shields", () -> AttachmentType.builder(() -> new CompoundTag()).serialize(CompoundTag.CODEC.fieldOf("shields"))
					.sync(CombatShields.STREAM_CODEC).build());

	public static final DeferredHolder<AttachmentType<?>, AttachmentType<EntityGrabState>> ENTITY_GRAB = TYPES.register(
			"entity_grab", () -> AttachmentType.builder(EntityGrabState::new).sync(EntityGrabState.STREAM_CODEC).build());

	public static final DeferredHolder<AttachmentType<?>, AttachmentType<Map<Identifier, Long>>> SKILL_COOLDOWNS = TYPES.register(
			"entity_skill_cooldowns", () -> AttachmentType.builder(Map::<Identifier, Long>of)
					.serialize(Codec.unboundedMap(Identifier.CODEC, Codec.LONG).fieldOf("cooldowns")).copyOnDeath().build());
	static final DeferredHolder<AttachmentType<?>, AttachmentType<EntitySkillCooldownClock>> SKILL_CLOCK = TYPES.register(
			"entity_skill_cooldown_clock", () -> AttachmentType.builder(EntitySkillCooldownClock::new).build());

	private CombatAttachments() {}

	public static void init(IEventBus bus) {
		TYPES.register(bus);
		EntityGrabUtil.init();
		EntitySkillCooldownClock.init();
	}

	/// 旧档中已初始化但没有 level 表示显式清空，再次入场时保留空值。
	record DangerState(boolean initialized, Optional<Grade> level) {
		private static final DangerState UNINITIALIZED = new DangerState(false, Optional.empty());
		static final Codec<DangerState> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.BOOL.fieldOf("initialized").forGetter(DangerState::initialized),
				Grade.CODEC.optionalFieldOf("level").forGetter(DangerState::level)
		).apply(fields, DangerState::new));
		static final StreamCodec<ByteBuf, DangerState> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, DangerState::initialized,
				ByteBufCodecs.optional(ByteBufCodecs.idMapper(Grade.BY_ID::get, Grade::ordinal)), DangerState::level,
				DangerState::new);

		static void join(LivingEntity entity, boolean loadedFromDisk) {
			if (loadedFromDisk) return;
			var level = DangerRating.get(entity.getType());
			if (level.isEmpty()) return;
			var existing = entity.getExistingDataOrNull(DANGER_LEVEL);
			if (existing == null || !existing.initialized()) entity.setData(DANGER_LEVEL, new DangerState(true, level));
		}
	}

	/// 独立版存档使用绝对值。未写入的通道随上限填满，只在追踪时传递已有值。
	record CurrentValues(Optional<Float> rationality, Optional<Float> soul) {
		private static final CurrentValues EMPTY = new CurrentValues(Optional.empty(), Optional.empty());
		private static final StreamCodec<ByteBuf, CurrentValues> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.optional(ByteBufCodecs.FLOAT), CurrentValues::rationality,
				ByteBufCodecs.optional(ByteBufCodecs.FLOAT), CurrentValues::soul, CurrentValues::new);

		static void sync(LivingEntity entity, CompoundTag data) {
			var next = new CurrentValues(data.getFloat("containment:rationality").filter(Float::isFinite),
					data.getFloat("containment:soul").filter(Float::isFinite));
			var previous = entity.getExistingDataOrNull(CURRENT_VALUES);
			if (next.equals(previous)) return;
			if (!next.equals(EMPTY)) entity.setData(CURRENT_VALUES, next);
			else if (previous != null) entity.removeData(CURRENT_VALUES);
		}

		float current(Resource resource, float limit) {
			return (resource == Resource.SPIRIT ? rationality : soul).orElse(limit);
		}
	}

	public record Balances(float rationality, float soul, float maxRationality, float maxSoul) {
		static final Codec<Balances> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.FLOAT.fieldOf("rationality").forGetter(Balances::rationality),
				Codec.FLOAT.fieldOf("the_soul").forGetter(Balances::soul),
				Codec.FLOAT.fieldOf("max_rationality").forGetter(Balances::maxRationality),
				Codec.FLOAT.fieldOf("max_the_soul").forGetter(Balances::maxSoul)
		).apply(fields, Balances::new));
		private static final StreamCodec<ByteBuf, Balances> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.FLOAT, Balances::rationality, ByteBufCodecs.FLOAT, Balances::soul,
				ByteBufCodecs.FLOAT, Balances::maxRationality, ByteBufCodecs.FLOAT, Balances::maxSoul, Balances::new);

		private static Balances full(IAttachmentHolder holder) {
			if (!(holder instanceof LivingEntity entity)) return new Balances(0, 0, 0, 0);
			float spirit = (float) entity.getAttributeValue(CombatAttributes.MAX_RATIONALITY);
			float soul = (float) entity.getAttributeValue(CombatAttributes.MAX_SOUL);
			var data = entity.getPersistentData();
			return new Balances(data.getFloatOr("containment:rationality", spirit), data.getFloatOr("containment:soul", soul), spirit, soul);
		}

		float current(Resource resource, float limit) {
			float maximum = resource == Resource.SPIRIT ? maxRationality : maxSoul;
			float value = resource == Resource.SPIRIT ? rationality : soul;
			if (!(maximum > 0) || !Float.isFinite(value)) return limit;
			return Math.clamp(value / maximum, resource == Resource.SPIRIT ? -1F : 0F, 1F) * limit;
		}

		Balances with(Resource resource, float value, float limit) {
			return resource == Resource.SPIRIT ? new Balances(value, soul, limit, maxSoul)
					: new Balances(rationality, value, maxRationality, limit);
		}
	}
}
