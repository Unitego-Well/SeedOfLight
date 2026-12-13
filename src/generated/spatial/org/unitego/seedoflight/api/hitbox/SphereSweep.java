package org.unitego.seedoflight.api.hitbox;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/// 球心穿过 AABB 面所在平面时，到盒体最近点的表达式改变。每段的距离平方都是二次函数。
public class SphereSweep {
	private final Vec3 start;
	private final Vec3 movement;
	private final double radiusSquared;

	protected SphereSweep(Vec3 start, Vec3 movement, double radius) {
		this.start = start;
		this.movement = movement;
		this.radiusSquared = radius * radius;
	}

	private static int crossings(double[] times, int count, double speed, double min, double max) {
		if (speed != 0) {
			double entry = min / speed;
			double exit = max / speed;
			if (entry > 0 && entry < 1) {
				times[count++] = entry;
			}

			if (exit > 0 && exit < 1) {
				times[count++] = exit;
			}
		}

		return count;
	}

	protected @Nullable Vec3 contact(AABB worldTarget) {
		var target = worldTarget.move(start.reverse());
		var nearest = HitboxGeometry.closestPoint(target, Vec3.ZERO);
		if (nearest.lengthSqr() <= radiusSquared) {
			return start.add(nearest);
		}

		double[] times = {0, 1, 0, 0, 0, 0, 0, 0};
		int count = crossings(times, 2, movement.x, target.minX, target.maxX);
		count = crossings(times, count, movement.y, target.minY, target.maxY);
		count = crossings(times, count, movement.z, target.minZ, target.maxZ);
		Arrays.sort(times, 0, count);
		for (int i = 1; i < count; i++) {
			double begin = times[i - 1];
			double end = times[i];
			if (end == begin) {
				continue;
			}

			var middle = movement.scale((begin + end) * 0.5);
			var velocity = new Vec3(middle.x < target.minX || middle.x > target.maxX ? movement.x : 0,
					middle.y < target.minY || middle.y > target.maxY ? movement.y : 0,
					middle.z < target.minZ || middle.z > target.maxZ ? movement.z : 0);
			var center = movement.scale(begin);
			var offset = center.subtract(HitboxGeometry.closestPoint(target, center));
			if (offset.lengthSqr() <= radiusSquared) {
				return start.add(HitboxGeometry.closestPoint(target, center));
			}

			double speedSquared = velocity.lengthSqr();
			if (speedSquared == 0) {
				continue;
			}

			double minimum = -offset.dot(velocity) / speedSquared;
			double at = Math.clamp(minimum, 0, end - begin);
			if (offset.add(velocity.scale(at)).lengthSqr() > radiusSquared) {
				continue;
			}

			double perpendicular = offset.add(velocity.scale(minimum)).lengthSqr();
			double reach = Math.sqrt(Math.max(0, radiusSquared - perpendicular) / speedSquared);
			double time = begin + Math.clamp(minimum - reach, 0, end - begin);
			return start.add(HitboxGeometry.closestPoint(target, movement.scale(time)));
		}

		return null;
	}
}
