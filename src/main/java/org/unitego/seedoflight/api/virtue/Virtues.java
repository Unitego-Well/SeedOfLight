package org.unitego.seedoflight.api.virtue;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForgeMod;
import org.unitego.seedoflight.api.combat.CombatAttributes;

/// 可用于任意持有四德属性的生物，属性同步与持久化由引擎负责。
public final class Virtues {
	private Virtues() {}

	private static final double WORK_SUCCESS_PERCENTAGE_POINTS_PER_TEMPERANCE = 0.5;

	public static void setPoints(LivingEntity entity, VirtueType type, double points) {
		if (entity.level().isClientSide() || !Double.isFinite(points)) {
			return;
		}

		var attribute = entity.getAttribute(type.attribute());
		if (attribute != null) {
			attribute.setBaseValue(points);
			refresh(entity, type);
		}
	}

	public static double points(LivingEntity entity, VirtueType type) {
		var attribute = entity.getAttribute(type.attribute());
		return attribute == null ? 0 : attribute.getValue();
	}

	public static double basePoints(LivingEntity entity, VirtueType type) {
		var attribute = entity.getAttribute(type.attribute());
		return attribute == null ? 0.0 : attribute.getBaseValue();
	}

	public static void addBasePoints(LivingEntity entity, VirtueType type, double delta) {
		setPoints(entity, type, basePoints(entity, type) + delta);
	}

	public static VirtueRating rating(LivingEntity entity, VirtueType type) {
		return VirtueRating.of(points(entity, type));
	}

	public static boolean meets(LivingEntity entity, VirtueType type, VirtueRating required) {
		return rating(entity, type).wireId() >= required.wireId();
	}

	public static void refresh(LivingEntity entity) {
		if (entity.level().isClientSide()) {
			return;
		}

		for (var type : VirtueType.values()) {
			refresh(entity, type);
		}
	}

	private static void refresh(LivingEntity entity, VirtueType type) {
		var attribute = entity.getAttribute(type.attribute());
		if (attribute == null) return;
		double points = attribute.getValue();
		var id = type.modifierId();
		switch (type) {
			case FORTITUDE -> apply(entity, Attributes.MAX_HEALTH, id, points);
			case PRUDENCE -> apply(entity, CombatAttributes.MAX_RATIONALITY, id, points);
			case TEMPERANCE -> {
				apply(entity, Attributes.BLOCK_BREAK_SPEED, id, points * 0.02);
				apply(entity, Attributes.ATTACK_KNOCKBACK, id, points * 0.015);
				apply(entity, CombatAttributes.WORK_SUCCESS, id, points * WORK_SUCCESS_PERCENTAGE_POINTS_PER_TEMPERANCE);
				apply(entity, CombatAttributes.WORK_SPEED, id, points);
			}
			case JUSTICE -> {
				apply(entity, Attributes.MOVEMENT_SPEED, id, points * 0.001);
				apply(entity, Attributes.ATTACK_SPEED, id, points * 0.01);
				apply(entity, NeoForgeMod.SWIM_SPEED, id, points * 0.01);
			}
		}
	}

	private static void apply(LivingEntity entity, Holder<Attribute> attribute, Identifier id, double amount) {
		var instance = entity.getAttribute(attribute);
		if (instance == null) {
			return;
		}

		var old = instance.getModifier(id);
		if (amount == 0) {
			if (old != null) {
				instance.removeModifier(id);
			}
		} else if (old == null || old.amount() != amount) {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
		}
	}
}
