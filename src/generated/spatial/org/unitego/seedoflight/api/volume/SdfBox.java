package org.unitego.seedoflight.api.volume;

import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.volume.util.SdfVolumeUtil;

/// 局部空间轴对齐盒；旋转和世界放置通过 [SdfPlacement] 表达。
public record SdfBox(Vec3 center, Vec3 halfExtents) implements ISdfVolume {
	public SdfBox {
		SdfVolumeUtil.requireFinite(center);
		SdfVolumeUtil.requireFinite(halfExtents);
		SdfVolumeUtil.requirePositive(halfExtents.x);
		SdfVolumeUtil.requirePositive(halfExtents.y);
		SdfVolumeUtil.requirePositive(halfExtents.z);
	}
}