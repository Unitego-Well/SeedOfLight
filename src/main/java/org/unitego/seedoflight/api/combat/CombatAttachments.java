package org.unitego.seedoflight.api.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import java.util.Map;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.control.EntityGrabState;
import org.unitego.seedoflight.api.control.EntityGrabUtil;

public final class CombatAttachments {
	private static final DeferredRegister<AttachmentType<?>> TYPES =
			DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "lobecorp");
	public static final DeferredHolder<AttachmentType<?>, AttachmentType<Balances>> RESOURCES = TYPES.register(
			"lc_resources", () -> AttachmentType.builder(Balances::full).serialize(Balances.CODEC.fieldOf("resources")).build());
	static final DeferredHolder<AttachmentType<?>, AttachmentType<ResourceRecovery>> RECOVERY_CLOCK = TYPES.register(
			"recovery_clock", () -> AttachmentType.builder(ResourceRecovery::new).build());
	public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> RECOVERY = TYPES.register(
			"resource_recovery", () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG.fieldOf("soul_depleted_until")).build());
	public static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> BREAK = compound("resource_break", "state");
	public static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> SHIELDS = compound("lc_shields", "shields");

	public static final DeferredHolder<AttachmentType<?>, AttachmentType<EntityGrabState>> ENTITY_GRAB = TYPES.register(
			"entity_grab", () -> AttachmentType.builder(EntityGrabState::new).sync(EntityGrabState.STREAM_CODEC).build());

	public static final DeferredHolder<AttachmentType<?>, AttachmentType<Map<Identifier, Long>>> SKILL_COOLDOWNS = TYPES.register(
			"entity_skill_cooldowns", () -> AttachmentType.builder(Map::<Identifier, Long>of)
					.serialize(Codec.unboundedMap(Identifier.CODEC, Codec.LONG).fieldOf("cooldowns")).copyOnDeath().build());
	static final DeferredHolder<AttachmentType<?>, AttachmentType<EntitySkillCooldownClock>> SKILL_CLOCK = TYPES.register(
			"entity_skill_cooldown_clock", () -> AttachmentType.builder(EntitySkillCooldownClock::new).build());

	private CombatAttachments() {}

	private static DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> compound(String id, String field) {
		return TYPES.register(id, () -> AttachmentType.builder(() -> new CompoundTag())
				.serialize(CompoundTag.CODEC.fieldOf(field)).build());
	}

	public static void init(IEventBus bus) {
		TYPES.register(bus);
		EntityGrabUtil.init();
		EntitySkillCooldownClock.init();
	}

	public record Balances(float rationality, float soul, float maxRationality, float maxSoul) {
		static final Codec<Balances> CODEC = RecordCodecBuilder.create(fields -> fields.group(
				Codec.FLOAT.fieldOf("rationality").forGetter(Balances::rationality),
				Codec.FLOAT.fieldOf("the_soul").forGetter(Balances::soul),
				Codec.FLOAT.fieldOf("max_rationality").forGetter(Balances::maxRationality),
				Codec.FLOAT.fieldOf("max_the_soul").forGetter(Balances::maxSoul)
		).apply(fields, Balances::new));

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
