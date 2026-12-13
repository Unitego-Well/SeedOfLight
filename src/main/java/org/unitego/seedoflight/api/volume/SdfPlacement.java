package org.unitego.seedoflight.api.volume;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.unitego.seedoflight.api.transform.LcTransform;
import org.unitego.seedoflight.api.volume.util.SdfVolumeUtil;

import java.util.Objects;

/// 每帧的不可变空间快照；仅接受正数统一缩放，不读取实体或骨骼的实时状态。
public record SdfPlacement(Vec3 anchor, Quaternionf rotation, double scale) {
	public SdfPlacement {
		SdfVolumeUtil.requireFinite(anchor);
		SdfVolumeUtil.requirePositive(scale);
		Objects.requireNonNull(rotation);
		float lengthSquared = rotation.lengthSquared();
		if (!Float.isFinite(lengthSquared) || lengthSquared <= 0) {
			throw new IllegalArgumentException("切割体旋转必须为有限的非零四元数");
		}

		rotation = new Quaternionf(rotation).normalize();
	}

	public static SdfPlacement identity() {
		return new SdfPlacement(Vec3.ZERO, new Quaternionf(), 1);
	}

	public static SdfPlacement from(LcTransform transform) {
		var scaling = transform.scale();
		if (scaling.x != scaling.y || scaling.x != scaling.z) {
			throw new IllegalArgumentException("切割体仅支持统一缩放");
		}

		return new SdfPlacement(transform.position(), transform.rotation(), scaling.x);
	}

	@Override
	public Quaternionf rotation() {
		return new Quaternionf(rotation);
	}

	public Vec3 worldToLocal(Vec3 position) {
		SdfVolumeUtil.requireFinite(position);
		var relative = new Vector3d(position.x - anchor.x, position.y - anchor.y, position.z - anchor.z);
		new Quaterniond(rotation).normalize().conjugate().transform(relative);
		return new Vec3(relative.x / scale, relative.y / scale, relative.z / scale);
	}

	public Vec3 localToWorld(Vec3 position) {
		SdfVolumeUtil.requireFinite(position);
		var relative = new Vector3d(position.x * scale, position.y * scale, position.z * scale);
		new Quaterniond(rotation).normalize().transform(relative);
		return new Vec3(relative.x + anchor.x, relative.y + anchor.y, relative.z + anchor.z);
	}

	/// 变换局部包围盒的八个顶点后取包络；调用方按自己的边界容差扩张结果。
	public AABB worldBounds(AABB localBounds) {
		SdfVolumeUtil.requireFinite(localBounds);
		var first = localToWorld(new Vec3(localBounds.minX, localBounds.minY, localBounds.minZ));
		double minX = first.x, minY = first.y, minZ = first.z;
		double maxX = first.x, maxY = first.y, maxZ = first.z;
		for (int corner = 1; corner < 8; corner++) {
			var position = localToWorld(new Vec3(
					(corner & 1) == 0 ? localBounds.minX : localBounds.maxX,
					(corner & 2) == 0 ? localBounds.minY : localBounds.maxY,
					(corner & 4) == 0 ? localBounds.minZ : localBounds.maxZ));
			minX = Math.min(minX, position.x);
			minY = Math.min(minY, position.y);
			minZ = Math.min(minZ, position.z);
			maxX = Math.max(maxX, position.x);
			maxY = Math.max(maxY, position.y);
			maxZ = Math.max(maxZ, position.z);
		}

		return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
	}
}