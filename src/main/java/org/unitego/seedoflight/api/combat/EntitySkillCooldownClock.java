package org.unitego.seedoflight.api.combat;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class EntitySkillCooldownClock {
	private static final long UNINITIALIZED_TICK = -1L;
	private final Map<Identifier, Double> fractions = new HashMap<>();
	private long lastTick = UNINITIALIZED_TICK;

	static void init() {
		NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post event) -> {
			if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) return;
			var current = entity.getExistingDataOrNull(CombatAttachments.SKILL_COOLDOWNS);
			if (current == null || current.isEmpty()) return;
			var attribute = entity.getAttribute(CombatAttributes.SKILL_COOLDOWN_SPEED);
			var clock = entity.getData(CombatAttachments.SKILL_CLOCK);
			var next = clock.advance(current, entity.tickCount, attribute == null ? 1 : attribute.getValue());
			if (next != current) entity.setData(CombatAttachments.SKILL_COOLDOWNS, next);
		});
	}

	public static long remaining(LivingEntity entity, Identifier skill) {
		var current = entity.getExistingDataOrNull(CombatAttachments.SKILL_COOLDOWNS);
		return current == null ? 0 : Math.max(0, current.getOrDefault(skill, 0L));
	}

	/// 成功施放时只应用一次倍率。已结算的剩余刻仍由 set 原样写入。
	public static void start(LivingEntity entity, Identifier skill, int baseTicks) {
		var multiplier = entity.getAttribute(CombatAttributes.SKILL_COOLDOWN_MULTIPLIER);
		int ticks = multiplier == null ? baseTicks : (int) Math.ceil(baseTicks * multiplier.getValue());
		set(entity, skill, Math.max(0, ticks));
	}

	public static void set(LivingEntity entity, Identifier skill, long ticks) {
		var clock = entity.getExistingDataOrNull(CombatAttachments.SKILL_CLOCK);
		if (clock != null) clock.reset(skill);
		if (remaining(entity, skill) == ticks) return;
		var current = entity.getExistingDataOrNull(CombatAttachments.SKILL_COOLDOWNS);
		Map<Identifier, Long> next = current == null ? new LinkedHashMap<>() : new LinkedHashMap<>(current);
		if (ticks > 0) next.put(skill, ticks);
		else next.remove(skill);
		entity.setData(CombatAttachments.SKILL_COOLDOWNS, Map.copyOf(next));
	}

	Map<Identifier, Long> advance(Map<Identifier, Long> cooldowns, long now, double speed) {
		if (now == lastTick) {
			return cooldowns;
		}

		Map<Identifier, Long> next = new LinkedHashMap<>(cooldowns);
		for (var entry : cooldowns.entrySet()) {
			Identifier skill = entry.getKey();
			if (entry.getValue() <= 0) {
				fractions.remove(skill);
				next.remove(skill);
				continue;
			}

			double remaining = entry.getValue() + fractions.getOrDefault(skill, 0.0)
					- Math.max(0, speed);
			long rounded = (long) Math.ceil(Math.max(0.0, remaining));
			if (rounded > 0) {
				next.put(skill, rounded);
			} else {
				next.remove(skill);
			}
			if (rounded == 0L) {
				fractions.remove(skill);
			} else {
				fractions.put(skill, remaining - rounded);
			}
		}

		fractions.keySet().retainAll(cooldowns.keySet());
		lastTick = now;
		return next.equals(cooldowns) ? cooldowns : Map.copyOf(next);
	}

	/// 重新设置某技能冷却时，仅清除该技能的旧小数进度。
	private void reset(Identifier skill) {
		fractions.remove(skill);
	}
}
