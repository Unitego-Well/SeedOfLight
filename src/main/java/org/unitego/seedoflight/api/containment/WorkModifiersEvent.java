package org.unitego.seedoflight.api.containment;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import org.unitego.seedoflight.api.containment.FacilityService.Assignment;

import java.util.Objects;

public final class WorkModifiersEvent extends Event {
	private final LivingEntity worker;
	private final Assignment assignment;
	private double speed;
	private double success;

	public WorkModifiersEvent(LivingEntity worker, Assignment assignment) {
		this.worker = Objects.requireNonNull(worker);
		this.assignment = Objects.requireNonNull(assignment);
	}

	public LivingEntity worker() { return worker; }
	public Assignment assignment() { return assignment; }
	public double speed() { return speed; }
	public double success() { return success; }
	public void add(double speed, double success) {
		if (!Double.isFinite(this.speed + speed) || !Double.isFinite(this.success + success)) {
			throw new IllegalArgumentException("Non-finite work modifier");
		}
		this.speed += speed;
		this.success += success;
	}
}
