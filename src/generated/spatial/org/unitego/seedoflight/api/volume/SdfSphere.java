package org.unitego.seedoflight.api.volume;

import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.volume.util.SdfVolumeUtil;

public record SdfSphere(Vec3 center, double radius) implements ISdfVolume {
	public SdfSphere {
		SdfVolumeUtil.requireFinite(center);
		SdfVolumeUtil.requirePositive(radius);
	}
}