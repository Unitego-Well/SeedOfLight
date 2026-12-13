package org.unitego.seedoflight.api.hitbox;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.hitbox.HitboxGeometry.Basis;
import org.unitego.seedoflight.api.hitbox.HitboxGeometry.Pose;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/// 在环的局部坐标中裁切目标扫过的棱柱。高度区间内的水平投影是凸集，
/// 它触及外轮廓且有点越过内轮廓时才接触环壁。
public class RingSweep {
	private static final Comparator<Vec3> PLANAR_ORDER = Comparator.comparingDouble((Vec3 point) -> point.x)
			.thenComparingDouble(point -> point.z);

	private final Basis basis;
	private final Vec3 center;
	private final Vec3 travel;
	private final double halfHeight;
	private final boolean round;
	private final double outerX;
	private final double outerZ;
	private final double innerX;
	private final double innerZ;

	protected RingSweep(Pose pose, Basis basis, Vec3 displacement) {
		this.basis = basis;
		center = pose.position();
		travel = basis.toLocal(displacement).reverse();
		if (pose.size() instanceof RingCylinderSize ring) {
			round = true;
			halfHeight = ring.height() * 0.5;
			outerX = outerZ = ring.radius();
			innerX = innerZ = ring.innerRadius();
		} else {
			var ring = (BoxRingCylinderSize) pose.size();
			round = false;
			halfHeight = ring.height() * 0.5;
			outerX = ring.width() * 0.5;
			outerZ = ring.depth() * 0.5;
			innerX = ring.innerWidth() * 0.5;
			innerZ = ring.innerDepth() * 0.5;
		}
	}

	private static void addCrossing(List<Vec3> points, Vec3 start, Vec3 edge, double height) {
		double time = (height - start.y) / edge.y;
		if (time > 0 && time < 1) {
			points.add(start.add(edge.scale(time)));
		}
	}

	private static int append(Vec3[] hull, int count, int base, Vec3 point) {
		while (count - base >= 2) {
			var a = hull[count - 2];
			var b = hull[count - 1];
			if ((b.x - a.x) * (point.z - a.z) > (b.z - a.z) * (point.x - a.x)) {
				break;
			}

			count--;
		}

		hull[count] = point;
		return count + 1;
	}

	protected boolean intersects(AABB target) {
		List<Vec3> points = clippedProjection(target);
		boolean touchesOuter = false;
		boolean outsideHole = false;
		for (var p : points) {
			if (round) {
				double squared = p.x * p.x + p.z * p.z;
				touchesOuter |= squared <= outerX * outerX;
				outsideHole |= innerX == 0 || squared > innerX * innerX;
			} else {
				touchesOuter |= Math.abs(p.x) <= outerX && Math.abs(p.z) <= outerZ;
				outsideHole |= innerX == 0 || innerZ == 0 || Math.abs(p.x) > innerX || Math.abs(p.z) > innerZ;
			}

			if (touchesOuter && outsideHole) {
				return true;
			}
		}

		if (!outsideHole || points.size() < 2) {
			return false;
		}

		points.sort(PLANAR_ORDER);
		var hull = new Vec3[points.size() * 2];
		int count = 0;
		for (var point : points) {
			count = append(hull, count, 0, point);
		}

		int lower = count - 1;
		for (int i = points.size() - 2; i >= 0; i--) {
			count = append(hull, count, lower, points.get(i));
		}

		boolean containsOrigin = count > 3;
		for (int i = 1; i < count; i++) {
			var a = hull[i - 1];
			var b = hull[i];
			if (edgeTouchesOuter(a, b)) {
				return true;
			}

			containsOrigin &= a.x * b.z - a.z * b.x >= 0;
		}

		return containsOrigin;
	}

	/// 目标的三个边向量和平移构成四个参数轴。两张平行裁切面仅在原棱上生成新顶点。
	private List<Vec3> clippedProjection(AABB target) {
		var origin = basis.toLocal(new Vec3(target.minX - center.x, target.minY - center.y, target.minZ - center.z));
		var edges = new Vec3[]{
				basis.toLocal(new Vec3(target.getXsize(), 0, 0)), basis.toLocal(new Vec3(0, target.getYsize(), 0)),
				basis.toLocal(new Vec3(0, 0, target.getZsize())), travel
		};
		int dimensions = travel.lengthSqr() == 0 ? 3 : 4;
		var corners = new Vec3[1 << dimensions];
		var points = new ArrayList<Vec3>(corners.length);
		corners[0] = origin;
		for (int mask = 0; mask < corners.length; mask++) {
			if (mask != 0) {
				int edge = Integer.numberOfTrailingZeros(mask);
				corners[mask] = corners[mask & (mask - 1)].add(edges[edge]);
			}

			var point = corners[mask];
			if (Math.abs(point.y) <= halfHeight) {
				points.add(point);
			}

			for (int i = 0; i < dimensions; i++) {
				if ((mask & (1 << i)) == 0 && edges[i].y != 0) {
					addCrossing(points, point, edges[i], -halfHeight);
					if (halfHeight != 0) {
						addCrossing(points, point, edges[i], halfHeight);
					}
				}
			}
		}

		return points;
	}

	private boolean edgeTouchesOuter(Vec3 a, Vec3 b) {
		double dx = b.x - a.x;
		double dz = b.z - a.z;
		if (round) {
			double squared = dx * dx + dz * dz;
			double time = squared == 0 ? 0 : Math.clamp(-(a.x * dx + a.z * dz) / squared, 0, 1);
			double x = a.x + time * dx;
			double z = a.z + time * dz;
			return x * x + z * z <= outerX * outerX;
		}

		double x = (a.x + b.x) * 0.5;
		double z = (a.z + b.z) * 0.5;
		return Math.abs(x) <= outerX + Math.abs(dx) * 0.5 && Math.abs(z) <= outerZ + Math.abs(dz) * 0.5
				&& Math.abs(x * dz - z * dx) <= outerX * Math.abs(dz) + outerZ * Math.abs(dx);
	}
}
