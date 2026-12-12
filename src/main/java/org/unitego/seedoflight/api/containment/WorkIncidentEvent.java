package org.unitego.seedoflight.api.containment;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

import java.util.Objects;

public final class WorkIncidentEvent extends Event {
	private final LivingEntity specimen;
	private final boolean escaped;

	public WorkIncidentEvent(LivingEntity specimen, boolean escaped) {
		this.specimen = Objects.requireNonNull(specimen);
		this.escaped = escaped;
	}

	public LivingEntity specimen() { return specimen; }
	public boolean escaped() { return escaped; }

	public static final class Retaliation extends Event implements ICancellableEvent {
		private final WorkContext context;
		private final LivingEntity specimen;
		private final WorkRisk risk;

		public Retaliation(WorkContext context, LivingEntity specimen, WorkRisk risk) {
			this.context = Objects.requireNonNull(context);
			this.specimen = Objects.requireNonNull(specimen);
			this.risk = Objects.requireNonNull(risk);
		}

		public WorkContext context() { return context; }
		public LivingEntity specimen() { return specimen; }
		public WorkRisk risk() { return risk; }
	}
}
