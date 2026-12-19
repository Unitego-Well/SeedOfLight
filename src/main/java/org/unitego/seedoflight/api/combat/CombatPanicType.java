package org.unitego.seedoflight.api.combat;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.control.Stun;

final class CombatPanicType extends PanicType {
	enum Behavior { PANIC, ATROPHIED, AGITATED }

	private static final Identifier MOVEMENT = Identifier.parse("lobecorp:panic_movement");
	private static final Identifier INCOMING = Identifier.parse("lobecorp:panic_incoming_damage");
	private final Behavior behavior;

	CombatPanicType(Behavior behavior) {
		this.behavior = behavior;
	}

	@Override public void onDepleted(LivingEntity entity) {
		applyModifiers(entity);
		if (behavior != Behavior.PANIC) return;
		if (entity.isUsingItem() && entity.getUseItem().getItem() instanceof ProjectileWeaponItem) entity.stopUsingItem();
		if (entity instanceof Stun.Interruptible actor) actor.interruptForStun();
	}

	@Override public void onRecovered(LivingEntity entity) {
		clearModifiers(entity);
	}

	static void clearModifiers(LivingEntity entity) {
		ResourceBreaks.modifier(entity, Attributes.MOVEMENT_SPEED, MOVEMENT, 0);
		ResourceBreaks.modifier(entity, CombatAttributes.DAMAGE_TAKEN, INCOMING, 0);
	}

	@Override public void onRationalityChanged(LivingEntity entity) {
		applyModifiers(entity);
	}

	@Override public void tick(LivingEntity entity) {
		applyModifiers(entity);
	}

	private void applyModifiers(LivingEntity entity) {
		boolean low = CombatResources.balance(entity, Resource.SPIRIT) < 0;
		boolean panic = low && ResourceBreaks.panicBroken(entity);
		double movement = panic && behavior == Behavior.PANIC ? -0.5 : 0;
		double incoming = low && behavior == Behavior.AGITATED ? panic ? 0.5 : 0.15 : 0;
		ResourceBreaks.modifier(entity, Attributes.MOVEMENT_SPEED, MOVEMENT, movement);
		ResourceBreaks.modifier(entity, CombatAttributes.DAMAGE_TAKEN, INCOMING, incoming);
	}

	@Override public boolean preventsCombat(LivingEntity entity) {
		return behavior == Behavior.PANIC && ResourceBreaks.panicBroken(entity);
	}

	@Override public float outgoingMultiplier(LivingEntity entity) {
		if (CombatResources.balance(entity, Resource.SPIRIT) >= 0) return 1.0F;
		boolean panic = ResourceBreaks.panicBroken(entity);
		return switch (behavior) {
			case ATROPHIED -> panic ? 0.6F : 0.8F;
			case AGITATED -> panic ? 1.3F : 1.15F;
			case PANIC -> 1.0F;
		};
	}
}
