package org.unitego.seedoflight.api.volume;

import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.volume.util.SdfQueryUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public record SdfOutline(SdfProgram program, List<Vec3> samples) {
	public SdfOutline {
		Objects.requireNonNull(program);
		samples = samples.stream().filter(point -> SdfQueryUtil.contains(program, point, 0)).toList();
	}

	public static SdfOutline arc(SdfProgram program, double radius, double halfAngle, int segments) {
		if (!Double.isFinite(radius) || radius <= 0 || !(halfAngle > 0 && halfAngle <= Math.PI)
				|| segments < 1 || segments > 4096) throw new IllegalArgumentException("Invalid arc");
		var points = new ArrayList<Vec3>(segments + 1);
		for (int index = 0; index <= segments; index++) {
			double angle = halfAngle * (2.0 * index / segments - 1);
			points.add(new Vec3(Math.sin(angle) * radius, 0, Math.cos(angle) * radius));
		}
		return new SdfOutline(program, points);
	}
}
