package org.unitego.seedoflight.api.hitbox;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.hitbox.HitboxGeometry.Basis;

/// 固定方向的 OBB。中心和各边长线性变化时，15 条分离轴上的两个重叠条件都是时间的一次不等式。
public class BoxSweep {
	private static final Vec3 WORLD_X = new Vec3(1, 0, 0);
	private static final Vec3 WORLD_Y = new Vec3(0, 1, 0);
	private static final Vec3 WORLD_Z = new Vec3(0, 0, 1);
	/// 单位轴上的浮点舍入余量，单位为格。
	private static final double ROUND_OFF = 1.0E-10;

	private final Basis basis;
	private final Vec3 start;
	private final Vec3 movement;
	private final BoxSize from;
	private final BoxSize to;
	private final Axis[] axes;
	private int axisCount;

	protected BoxSweep(Basis basis, Vec3 start, Vec3 movement, BoxSize from, BoxSize to) {
		this.basis = basis;
		this.start = start;
		this.movement = movement;
		this.from = from;
		this.to = to;
		boolean aligned = basis.x.y == 0 && basis.x.z == 0 && basis.y.x == 0 && basis.y.z == 0
				&& basis.z.x == 0 && basis.z.y == 0;
		axes = new Axis[aligned ? 3 : 15];
		addAxis(WORLD_X);
		addAxis(WORLD_Y);
		addAxis(WORLD_Z);
		if (!aligned) {
			addBoxAxes(basis.x);
			addBoxAxes(basis.y);
			addBoxAxes(basis.z);
		}
	}

	private static double projectedRadius(Vec3 local, BoxSize size) {
		return (Math.abs(local.x) * size.width() + Math.abs(local.y) * size.height()
				+ Math.abs(local.z) * size.depth()) * 0.5;
	}

	private static Vec3 corner(AABB bounds, int index) {
		return new Vec3((index & 1) == 0 ? bounds.minX : bounds.maxX, (index & 2) == 0 ? bounds.minY : bounds.maxY,
				(index & 4) == 0 ? bounds.minZ : bounds.maxZ);
	}

	private static @Nullable Vec3 edgeContact(Vec3[] corners, AABB bounds) {
		var interval = new double[2];
		for (int i = 0; i < corners.length; i++) {
			for (int bit = 1; bit <= 4; bit <<= 1) {
				if ((i & bit) != 0) {
					continue;
				}

				var start = corners[i];
				var edge = corners[i | bit].subtract(start);
				interval[0] = 0;
				interval[1] = 1;
				if (clip(start.x, edge.x, bounds.minX, bounds.maxX, interval)
						&& clip(start.y, edge.y, bounds.minY, bounds.maxY, interval)
						&& clip(start.z, edge.z, bounds.minZ, bounds.maxZ, interval)) {
					return start.add(edge.scale(interval[0]));
				}
			}
		}

		return null;
	}

	private static boolean clip(double start, double delta, double min, double max, double[] interval) {
		double lower = min - ROUND_OFF - start;
		double upper = max + ROUND_OFF - start;
		if (delta == 0) {
			return lower <= 0 && upper >= 0;
		}

		double entry = (delta > 0 ? lower : upper) / delta;
		double exit = (delta > 0 ? upper : lower) / delta;
		interval[0] = Math.max(interval[0], entry);
		interval[1] = Math.min(interval[1], exit);
		return interval[0] <= interval[1];
	}

	protected static BoxSize interpolate(BoxSize first, BoxSize last, double time) {
		if (first.equals(last)) {
			return first;
		}

		return new BoxSize(first.width() + (last.width() - first.width()) * time,
				first.height() + (last.height() - first.height()) * time,
				first.depth() + (last.depth() - first.depth()) * time);
	}

	private void addBoxAxes(Vec3 axis) {
		addAxis(axis);
		addAxis(WORLD_X.cross(axis));
		addAxis(WORLD_Y.cross(axis));
		addAxis(WORLD_Z.cross(axis));
	}

	private void addAxis(Vec3 direction) {
		double length = direction.length();
		if (length <= 1.0E-12) {
			return;
		}

		var normal = direction.scale(1 / length);
		var local = basis.toLocal(normal);
		double first = projectedRadius(local, from);
		double last = projectedRadius(local, to);
		axes[axisCount++] = new Axis(normal, normal.dot(movement), first, last - first);
	}

	protected boolean intersects(AABB target) {
		return overlapTime(target.move(start.reverse()), false) <= 1;
	}

	protected @Nullable Vec3 contact(AABB worldTarget) {
		// 在起点的相对坐标中求时间和接触点，避免世界边界附近先加回世界坐标丢失低位。
		var target = worldTarget.move(start.reverse());
		double time = overlapTime(target, false);
		if (time > 1) {
			return null;
		}

		var center = movement.scale(time);
		var size = interpolate(from, to, time);
		var nearest = HitboxGeometry.closestPoint(target, center);
		var local = basis.toLocal(nearest.subtract(center));
		if (Math.abs(local.x) <= size.width() * 0.5 + ROUND_OFF
				&& Math.abs(local.y) <= size.height() * 0.5 + ROUND_OFF
				&& Math.abs(local.z) <= size.depth() * 0.5 + ROUND_OFF) {
			return start.add(nearest);
		}

		// 两个凸盒交集的顶点必定在至少一个盒子的棱上，分别裁切两组棱可得到实际接触点。
		var relative = target.move(center.reverse());
		var localBox = AABB.ofSize(Vec3.ZERO, size.width(), size.height(), size.depth());
		var corners = new Vec3[8];
		for (int i = 0; i < corners.length; i++) {
			corners[i] = basis.toWorld(corner(localBox, i));
		}

		var onBox = edgeContact(corners, relative);
		if (onBox != null) {
			return start.add(center.add(onBox));
		}

		for (int i = 0; i < corners.length; i++) {
			corners[i] = basis.toLocal(corner(relative, i));
		}

		var onTarget = edgeContact(corners, localBox);
		return onTarget == null ? null : start.add(center.add(basis.toWorld(onTarget)));
	}

	/// 固定方向扫过目标的时间区间内点，用于在真实旋转姿态上验证命中。
	protected double interiorTime(AABB target) {
		return overlapTime(target.move(start.reverse()), true);
	}

	private double overlapTime(AABB target, boolean interior) {
		double begin = 0;
		double end = 1;
		var offset = target.getCenter();
		double halfX = target.getXsize() * 0.5;
		double halfY = target.getYsize() * 0.5;
		double halfZ = target.getZsize() * 0.5;
		for (int index = 0; index < axisCount; index++) {
			var axis = axes[index];
			var n = axis.normal();
			double distance = offset.dot(n);
			double radius = axis.radius() + Math.abs(n.x) * halfX + Math.abs(n.y) * halfY + Math.abs(n.z) * halfZ;
			// 两个有向间距都须 <= 0，缩放使它们具有不同的斜率。
			double left = distance - radius;
			double right = -distance - radius;
			double leftSlope = -axis.speed() - axis.growth();
			double rightSlope = axis.speed() - axis.growth();
			if (leftSlope < 0) {
				begin = Math.max(begin, -left / leftSlope);
			} else if (leftSlope > 0) {
				end = Math.min(end, -left / leftSlope);
			} else if (left > ROUND_OFF) {
				return Double.POSITIVE_INFINITY;
			}

			if (rightSlope < 0) {
				begin = Math.max(begin, -right / rightSlope);
			} else if (rightSlope > 0) {
				end = Math.min(end, -right / rightSlope);
			} else if (right > ROUND_OFF) {
				return Double.POSITIVE_INFINITY;
			}

			if (begin > end) {
				return Double.POSITIVE_INFINITY;
			}
		}

		return interior ? begin + (end - begin) * 0.5 : begin;
	}

	private record Axis(Vec3 normal, double speed, double radius, double growth) {
	}
}
