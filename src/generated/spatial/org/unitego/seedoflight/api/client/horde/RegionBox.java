package org.unitego.seedoflight.api.client.horde;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public record RegionBox(double x, double y, double z, double sizeX, double sizeY, double sizeZ) {
	private static final double VISUAL_GAP_SCALE = 1.5;
	private static final double MIN_VISUAL_CLEARANCE = 3;

	public static RegionBox forEntity(AABB bounds) {
		double bodyRadius = Math.hypot(bounds.getXsize(), bounds.getZsize()) * 0.5;
		double radius = Math.max(bodyRadius * VISUAL_GAP_SCALE, bodyRadius + MIN_VISUAL_CLEARANCE);
		var center = bounds.getCenter();
		return new RegionBox(center.x - radius, bounds.minY, center.z - radius,
				radius * 2, bounds.getYsize(), radius * 2);
	}

	/// 参战成员只按自身水平外接圆取核心，不加三格净空：成员是浪潮里的实体，不该撑出硬禁区。
	public static RegionBox forMember(AABB bounds) {
		double radius = Math.max(0.5, Math.hypot(bounds.getXsize(), bounds.getZsize()) * 0.5);
		var center = bounds.getCenter();
		return new RegionBox(center.x - radius, bounds.minY, center.z - radius,
				radius * 2, bounds.getYsize(), radius * 2);
	}

	public static RegionBox of(AABB bounds, int grid) {
		int x = Math.floorDiv((int) Math.floor(bounds.minX), grid) * grid;
		int y = Math.floorDiv((int) Math.floor(bounds.minY), grid) * grid;
		int z = Math.floorDiv((int) Math.floor(bounds.minZ), grid) * grid;
		return new RegionBox(x, y, z, Math.ceilDiv((int) Math.ceil(bounds.maxX) - x, grid) * grid,
				Math.ceilDiv((int) Math.ceil(bounds.maxY) - y, grid) * grid,
				Math.ceilDiv((int) Math.ceil(bounds.maxZ) - z, grid) * grid);
	}

	public double radius() {
		return Math.max(sizeX, sizeZ) * 0.5;
	}

	public boolean contains(Vec3 point) {
		double dx = point.x - x - sizeX * 0.5;
		double dz = point.z - z - sizeZ * 0.5;
		return point.y >= y && point.y < y + sizeY && dx * dx + dz * dz < radius() * radius();
	}

	/// 引导外轮廓沿潮方向延长，但不扩大圆核心禁区。
	public double contourDistance(Vec3 point, Vec3 forward, double speed) {
		if (radius() <= 0 || point.y < y || point.y >= y + sizeY) {
			return Double.POSITIVE_INFINITY;
		}
		var direction = forward.multiply(1, 0, 1).normalize();
		double dx = point.x - x - sizeX * 0.5;
		double dz = point.z - z - sizeZ * 0.5;
		double along = dx * direction.x + dz * direction.z;
		double across = -dx * direction.z + dz * direction.x;
		double influence = HordeSplitState.influence(radius());
		double radius = radius() + 0.45 * influence;
		double band = HordeSplitState.band(speed) * influence;
		double nearest = Math.clamp(along, -band - radius * 0.6, band * 0.6 + radius * 0.5);
		return Math.hypot(along - nearest, across) - radius;
	}
}
