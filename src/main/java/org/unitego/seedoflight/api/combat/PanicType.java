package org.unitego.seedoflight.api.combat;

import net.minecraft.world.entity.LivingEntity;

/// 注册项由生物共享。生命周期回调在服务端执行，战斗查询也可能在客户端执行。
public abstract class PanicType {
	public abstract void onDepleted(LivingEntity entity);

	public void tick(LivingEntity entity) {}

	public void onRationalityChanged(LivingEntity entity) {}

	public float outgoingMultiplier(LivingEntity entity) {
		return 1.0F;
	}

	public boolean preventsCombat(LivingEntity entity) {
		return false;
	}

	public abstract void onRecovered(LivingEntity entity);
}
