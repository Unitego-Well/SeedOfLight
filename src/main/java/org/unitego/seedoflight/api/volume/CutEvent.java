package org.unitego.seedoflight.api.volume;

import net.neoforged.bus.api.Event;

import java.util.Objects;

public final class CutEvent extends Event {
	private final SdfProgram program;
	private final SdfPlacement placement;
	private boolean submitted;

	public CutEvent(SdfProgram program, SdfPlacement placement) {
		this.program = Objects.requireNonNull(program);
		this.placement = Objects.requireNonNull(placement);
	}

	public SdfProgram program() { return program; }
	public SdfPlacement placement() { return placement; }
	public boolean submitted() { return submitted; }

	public boolean submit(ISdfVolumeSubmitter backend) {
		if (submitted) return false;
		submitted = true;
		backend.submit(program, placement);
		return true;
	}
}
