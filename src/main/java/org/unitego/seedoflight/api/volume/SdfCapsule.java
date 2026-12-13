package org.unitego.seedoflight.api.volume;

import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.volume.util.SdfVolumeUtil;

/// 线段与球的闵可夫斯基和；端点重合时按球求值。
public record SdfCapsule(Vec3 start, Vec3 end, double radius) implements ISdfVolume {
	public SdfCapsule {
		SdfVolumeUtil.requireFinite(start);
		SdfVolumeUtil.requireFinite(end);
		SdfVolumeUtil.requirePositive(radius);
	}
}