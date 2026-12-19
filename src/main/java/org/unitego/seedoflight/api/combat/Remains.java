package org.unitego.seedoflight.api.combat;

import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

public final class Remains extends LivingEntity implements IEntityWithComplexSpawn {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final DeferredRegister.Entities TYPES = DeferredRegister.createEntities("lobecorp");
	public static final DeferredHolder<EntityType<?>, EntityType<Remains>> TYPE = TYPES.registerEntityType(
			"entity_corpse", Remains::new, MobCategory.MISC, builder -> builder.sized(1.8F, 0.3F));
	private CompoundTag owner = new CompoundTag();
	private long cleanupAt = -1;
	private @Nullable Mob visual;
	private @Nullable EntityDimensions dimensions;

	public static void init(IEventBus bus) {
		TYPES.register(bus);
		bus.addListener((EntityAttributeCreationEvent event) -> event.put(TYPE.get(), createLivingAttributes().build()));
	}

	private Remains(EntityType<? extends Remains> type, Level level) {
		super(type, level);
	}

	public static Remains capture(ServerLevel level, Mob source) {
		if (source.level() != level || source.getEncodeId() == null) throw new IllegalArgumentException("Invalid source mob");
		var result = new Remains(TYPE.get(), level);
		try (var reporter = new ProblemReporter.ScopedCollector(source.problemPath(), LOGGER)) {
			var output = TagValueOutput.createWithContext(reporter, level.registryAccess());
			source.saveWithoutId(output);
			output.putString("id", source.getEncodeId());
			result.owner = output.buildResult();
		}
		result.absSnapTo(source.getX(), source.getY(), source.getZ(), source.getYRot(), source.getXRot());
		result.cleanupAt = level.getGameTime() + 2400;
		result.resize(source);
		var health = result.getAttribute(Attributes.MAX_HEALTH);
		if (health != null) health.setBaseValue(source.getMaxHealth());
		result.setHealth(result.getMaxHealth());
		return result;
	}

	public void expireAt(long deadline) {
		if (deadline < 0) throw new IllegalArgumentException("Negative cleanup deadline");
		cleanupAt = cleanupAt < 0 ? deadline : Math.min(deadline, cleanupAt);
	}

	private void resize(Mob source) {
		var standing = source.getDimensions(Pose.STANDING);
		dimensions = EntityDimensions.fixed(standing.height(), standing.width() * 0.5F);
		refreshDimensions();
	}

	@Override protected EntityDimensions getDefaultDimensions(Pose pose) {
		return dimensions == null ? super.getDefaultDimensions(pose) : dimensions;
	}

	@Override public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
		return source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypes.DROWN) || source.is(DamageTypes.IN_WALL)
				|| source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.WITHER)
				|| source.is(DamageTypes.WITHER_SKULL) || source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.CACTUS)
				|| super.isInvulnerableTo(level, source);
	}

	@Override public void knockback(double strength, double horizontal, double depth) {}
	@Override protected double getDefaultGravity() { return 0.04; }

	public boolean represents(EntityType<?> type) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(type).toString().equals(owner.getStringOr("id", ""));
	}

	public CompoundTag snapshot() { return owner.copy(); }
	public @Nullable Mob visual() { return visual; }
	@Override public HumanoidArm getMainArm() { return HumanoidArm.RIGHT; }
	@Override public boolean attackable() { return false; }
	@Override public boolean isPushable() { return false; }
	@Override protected void pushEntities() {}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		owner = input.read("OwnerEntity", CompoundTag.CODEC).orElseGet(CompoundTag::new);
		cleanupAt = input.getLongOr("HordeCleanupAt", -1);
		visual = null;
		dimensions = null;
		if (level() instanceof ServerLevel) {
			var mob = loadVisual();
			if (mob != null) resize(mob);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("OwnerEntity", CompoundTag.CODEC, owner);
		output.putLong("HordeCleanupAt", cleanupAt);
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel server && (tickCount >= 2400 || cleanupAt >= 0 && server.getGameTime() >= cleanupAt
				|| tickCount % 20 == 0 && loadVisual() == null)) {
			discard();
			return;
		}
		if (isInWater() || isInLava()) {
			var velocity = getDeltaMovement();
			double damping = isInWater() ? 0.99 : 0.95;
			double lift = !isInWater() || velocity.y < 0.06 ? 0.015 : 0;
			setDeltaMovement(velocity.x * damping, Math.min(velocity.y + lift, 0.1), velocity.z * damping);
		}
	}

	private @Nullable Mob loadVisual() {
		if (visual != null || owner.isEmpty()) return visual;
		try (var reporter = new ProblemReporter.ScopedCollector(problemPath(), LOGGER)) {
			var input = TagValueInput.create(reporter, registryAccess(), owner);
			if (EntityType.create(input, level(), EntitySpawnReason.LOAD).orElse(null) instanceof Mob mob) visual = mob;
		}
		return visual;
	}

	@Override
	public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
		var mob = loadVisual();
		buffer.writeBoolean(mob != null);
		if (mob == null) return;
		EntityType.STREAM_CODEC.encode(buffer, mob.getType());
		buffer.writeFloat(mob.getScale());
		var values = mob.getEntityData().getNonDefaultValues();
		ClientboundSetEntityDataPacket.STREAM_CODEC.encode(buffer, new ClientboundSetEntityDataPacket(0, values == null ? List.of() : values));
		var slots = new ArrayList<Pair<EquipmentSlot, ItemStack>>();
		for (var slot : EquipmentSlot.values()) {
			var stack = mob.getItemBySlot(slot);
			if (!stack.isEmpty()) slots.add(Pair.of(slot, stack));
		}
		buffer.writeBoolean(!slots.isEmpty());
		if (!slots.isEmpty()) ClientboundSetEquipmentPacket.STREAM_CODEC.encode(buffer, new ClientboundSetEquipmentPacket(0, slots));
	}

	@Override
	public void readSpawnData(RegistryFriendlyByteBuf buffer) {
		if (!buffer.readBoolean()) return;
		var type = EntityType.STREAM_CODEC.decode(buffer);
		var scale = buffer.readFloat();
		var data = ClientboundSetEntityDataPacket.STREAM_CODEC.decode(buffer);
		var equipment = buffer.readBoolean() ? ClientboundSetEquipmentPacket.STREAM_CODEC.decode(buffer) : null;
		if (!(type.create(level(), EntitySpawnReason.LOAD) instanceof Mob mob)) return;
		mob.getEntityData().assignValues(data.packedItems());
		var attribute = mob.getAttribute(Attributes.SCALE);
		if (attribute != null) attribute.setBaseValue(scale);
		if (equipment != null) {
			for (var slot : equipment.getSlots()) mob.setItemSlot(slot.getFirst(), slot.getSecond());
		}
		visual = mob;
		resize(mob);
	}
}
