package org.unitego.seedoflight.api.combat;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import org.unitego.seedoflight.SeedOfLight;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public interface DangerRating {
	/// 目录实体按实例提供 1 到 5 的等级，0 表示未声明。
	int dangerRating();

	enum Grade implements StringRepresentable {
		ZAYIN, TETH, HE, WAW, ALEPH;

		static final StringRepresentable.EnumCodec<Grade> CODEC = StringRepresentable.fromEnum(Grade::values);
		static final List<Grade> BY_ID = List.of(values());
		private static final Map<EntityType<?>, Grade> DECLARED = new ConcurrentHashMap<>();

		@Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

		public void declare(EntityType<? extends LivingEntity> type) {
			var previous = DECLARED.putIfAbsent(type, this);
			if (previous != null && previous != this) {
				throw new IllegalStateException("Conflicting danger level for " + type);
			}
		}
	}

	static Optional<Grade> get(EntityType<?> type) {
		return Optional.ofNullable(Grade.DECLARED.get(type));
	}

	static Optional<Grade> get(ItemStack stack) {
		if (!SeedOfLight.STANDALONE || stack.isEmpty()) return Optional.empty();
		var name = stack.get(EquipmentComponents.DANGER_LEVEL.get());
		if (name != null) return Optional.ofNullable(Grade.CODEC.byName(name.toLowerCase(Locale.ROOT)));
		if (!(stack.getItem() instanceof SpawnEggItem)) return Optional.empty();
		var type = SpawnEggItem.getType(stack);
		return type == null ? Optional.empty() : get(type);
	}

	/// 类型声明只在新实体入场时写入附件。旧存档缺少附件时不补写或推断类型等级。
	static Optional<Grade> get(Entity entity) {
		if (!SeedOfLight.STANDALONE) return Optional.empty();
		if (entity instanceof ItemEntity item) return get(item.getItem());
		var state = entity.getExistingDataOrNull(CombatAttachments.DANGER_LEVEL);
		if (state != null) return state.initialized() ? state.level() : Optional.empty();
		if (!(entity instanceof DangerRating rated)) return Optional.empty();
		int rating = rated.dangerRating();
		if (rating < 1 || rating > Grade.BY_ID.size()) return Optional.empty();
		return Optional.of(Grade.BY_ID.get(rating - 1));
	}
}
