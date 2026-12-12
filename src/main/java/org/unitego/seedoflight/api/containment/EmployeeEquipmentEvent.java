package org.unitego.seedoflight.api.containment;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;

public final class EmployeeEquipmentEvent extends Event {
	private final ServerPlayer supervisor;
	private final LivingEntity employee;
	private final InteractionHand hand;
	private boolean handled;

	public EmployeeEquipmentEvent(ServerPlayer supervisor, LivingEntity employee, InteractionHand hand) {
		this.supervisor = supervisor;
		this.employee = employee;
		this.hand = hand;
	}
	public ServerPlayer supervisor() { return supervisor; }
	public LivingEntity employee() { return employee; }
	public InteractionHand hand() { return hand; }
	public boolean handled() { return handled; }
	public void complete() { handled = true; }
}
