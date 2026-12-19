package org.unitego.seedoflight.api.combat;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;

import java.util.Objects;

public final class ResourceDamageEvent extends Event {
	public enum Resource { SPIRIT, SOUL }

	/// Posted once after a positive loss is committed, before any refund. Never posted for recovery.
	public static final class Loss extends Event {
		private final LivingEntity target;
		private final Resource resource;
		private final float amount;

		Loss(LivingEntity target, Resource resource, float amount) {
			this.target = target;
			this.resource = resource;
			this.amount = amount;
		}

		public LivingEntity target() { return target; }
		public Resource resource() { return resource; }
		public float amount() { return amount; }
	}

	private final LivingEntity target;
	private final Resource resource;
	private final float current;
	private float damage;

	public ResourceDamageEvent(LivingEntity target, Resource resource, float current, float damage) {
		this.target = Objects.requireNonNull(target);
		this.resource = Objects.requireNonNull(resource);
		if (!Float.isFinite(current) || resource == Resource.SOUL && current < 0) throw new IllegalArgumentException("Invalid resource balance");
		this.current = current;
		setDamage(damage);
	}
	public LivingEntity target() { return target; }
	public Resource resource() { return resource; }
	public float current() { return current; }
	public float damage() { return damage; }
	public void setDamage(float amount) {
		if (!Float.isFinite(amount)) throw new IllegalArgumentException("Invalid resource damage");
		damage = amount;
	}
}
