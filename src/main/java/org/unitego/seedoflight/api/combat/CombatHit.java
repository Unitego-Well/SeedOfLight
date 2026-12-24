package org.unitego.seedoflight.api.combat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.function.Supplier;

/// 一次命中的通道快照。预估生命余量不扣除资源，只有同一伤害容器进入 Pre 才提交。
public class CombatHit {
	final LivingEntity target;
	final float physical;
	final float erosion;
	final float spirit;
	final float soul;
	private boolean submitted;
	private boolean committed;
	private boolean lost;

	CombatHit(LivingEntity target, float physical, float erosion, float spirit, float soul) {
		this.target = target;
		this.physical = physical;
		this.erosion = erosion;
		this.spirit = spirit;
		this.soul = soul;
	}

	public boolean lostResource() {
		return lost;
	}

	void recordLoss() {
		lost = true;
	}

	public void applyTo(LivingIncomingDamageEvent event) {
		if (target != event.getEntity()) throw new IllegalArgumentException("Damage target mismatch");

		CombatShields.defer(event, this, submit());
	}

	public boolean hurt(ServerLevel level, DamageSource source) {
		return hurt(level, () -> source);
	}

	public boolean hurt(ServerLevel level, Supplier<DamageSource> source) {
		float amount = submit();
		if (physical == 0 && erosion == 0 && spirit == 0 && soul == 0) return false;

		return CombatShields.hurt(level, target, source.get(), amount, this);
	}

	private float submit() {
		if (submitted) throw new IllegalStateException("Hit already submitted");

		submitted = true;
		return CombatResources.settle(this, false);
	}

	float commit() {
		if (committed) throw new IllegalStateException("Hit already committed");

		committed = true;
		return CombatResources.settle(this, true);
	}
}
