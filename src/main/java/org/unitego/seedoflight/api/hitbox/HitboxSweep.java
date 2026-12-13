package org.unitego.seedoflight.api.hitbox;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.hitbox.HitboxGeometry.Basis;
import org.unitego.seedoflight.api.hitbox.HitboxGeometry.Pose;

import java.util.List;

/// 一次服务端结算共用的扫掠轨迹，按动画采样顺序查询接触。旋转细分只展开候选实际触及的区间。
public class HitboxSweep {
	/// 开始验证真实姿态或内缩目标的表面位移阈值，单位为格。
	private static final double ANGULAR_TOLERANCE = 0.0001;
	/// 有限精度下仍无法证实的擦边，细分至该表面位移后核对端点。
	private static final double GRAZE_RESOLUTION = 0.000001;
	/// 原版实体粗筛使用开区间，向外留出舍入量以包含边界接触。
	private static final double BOUNDS_MARGIN = 1.0E-7;
	private static final AABB EMPTY = new AABB(0, 0, 0, 0, 0, 0);

	private final Segment[] segments;
	private final AABB bounds;

	private HitboxSweep(Segment[] segments) {
		this.segments = segments;
		AABB combined = null;
		for (var segment : segments) {
			if (segment != null) {
				combined = combined == null ? segment.bounds : combined.minmax(segment.bounds);
			}
		}

		bounds = combined == null ? EMPTY : combined;
	}

	public static HitboxSweep prepare(@Nullable Pose previous, Pose current, List<Pose> samples, boolean continuous) {
		if (samples.isEmpty()) {
			return new HitboxSweep(new Segment[]{segment(previous, current, false)});
		}

		var segments = new Segment[samples.size()];
		var from = continuous ? previous : null;
		for (int i = 0; i < segments.length; i++) {
			var sample = samples.get(i);
			segments[i] = segment(from, sample, continuous);
			from = continuous ? sample : null;
		}

		return new HitboxSweep(segments);
	}

	/// 独立粗筛入口也覆盖显式插值的箱体尺寸。
	public static AABB bounds(Pose from, Pose to) {
		var segment = segment(from, to, true);
		return segment == null ? EMPTY : segment.bounds;
	}

	public static boolean intersects(Pose from, Pose to, AABB target) {
		return query(from, to, target, false, false) != null;
	}

	public static @Nullable Vec3 contact(Pose from, Pose to, AABB target) {
		return query(from, to, target, false, true);
	}

	public static boolean intersectsResizingBox(Pose from, Pose to, AABB target) {
		return query(from, to, target, true, false) != null;
	}

	public static @Nullable Vec3 resizingContact(Pose from, Pose to, AABB target) {
		return query(from, to, target, true, true);
	}

	private static @Nullable Vec3 query(Pose from, Pose to, AABB target, boolean resize, boolean contact) {
		var segment = segment(from, to, resize);
		var point = segment == null ? null : segment.query(target, contact);
		return point != null && contact ? targetPoint(target, point) : point;
	}

	private static @Nullable Segment segment(@Nullable Pose previous, Pose to, boolean resize) {
		var from = previous == null || (!previous.size().equals(to.size())
				&& !(resize && previous.size() instanceof BoxSize && to.size() instanceof BoxSize)) ? to : previous;
		var turn = new Vec3(angle(to.rotation().x - from.rotation().x), angle(to.rotation().y - from.rotation().y),
				angle(to.rotation().z - from.rotation().z));
		double radius = Math.max(radius(from.size()), radius(to.size()));
		if (!Double.isFinite(radius) || nonFinite(turn) || nonFinite(to.position().subtract(from.position()))) {
			return null;
		}

		if (from.size() instanceof SphereSize) {
			turn = Vec3.ZERO;
		} else if ((from.size() instanceof CylinderSize || from.size() instanceof RingCylinderSize)
				&& turn.x == 0 && from.rotation().x % 180 == 0) {
			// 此时局部 Y 轴与欧拉 Y 旋转轴重合，圆截面的自转不改变几何体。
			turn = new Vec3(0, 0, turn.z);
		}

		var firstBounds = HitboxGeometry.boundingBox(from);
		var lastBounds = from.equals(to) ? firstBounds : HitboxGeometry.boundingBox(to);
		return new Segment(from, to, turn, radius, firstBounds, lastBounds);
	}

	private static double radius(IHitboxSize size) {
		return switch (size) {
			case SphereSize(double r) -> r;
			case BoxSize(double x, double y, double z) -> Math.sqrt(x * x + y * y + z * z) * 0.5;
			case BoxRingCylinderSize(double x, double y, double z, _) -> Math.sqrt(x * x + y * y + z * z) * 0.5;
			case CylinderSize(double r, double h) -> Math.hypot(r, h * 0.5);
			case RingCylinderSize(double r, double h, _) -> Math.hypot(r, h * 0.5);
			case SectorCylinderSize(double r, double h, _) -> Math.hypot(r, h * 0.5);
			case ConeSize(double length, double degrees) ->
					Math.hypot(length, length * Math.tan(Math.toRadians(degrees * 0.5)));
			case EllipsoidSize(double x, double y, double z) -> Math.max(x, Math.max(y, z));
			default -> throw new IllegalArgumentException("Unsupported hitbox size: " + size.getClass().getName());
		};
	}

	/// 原版 AABB 的上界为开区间，边界接触取最邻近的盒内可表示坐标。
	private static Vec3 targetPoint(AABB target, Vec3 point) {
		return new Vec3(Math.clamp(point.x, target.minX, Math.max(target.minX, Math.nextDown(target.maxX))),
				Math.clamp(point.y, target.minY, Math.max(target.minY, Math.nextDown(target.maxY))),
				Math.clamp(point.z, target.minZ, Math.max(target.minZ, Math.nextDown(target.maxZ))));
	}

	private static double angle(double degrees) {
		return degrees - 360 * Math.floor((degrees + 180) / 360);
	}

	private static boolean nonFinite(Vec3 value) {
		return !Double.isFinite(value.x) || !Double.isFinite(value.y) || !Double.isFinite(value.z);
	}

	public AABB bounds() {
		return bounds;
	}

	public @Nullable Vec3 contact(AABB target) {
		for (var segment : segments) {
			if (segment != null) {
				var point = segment.query(target, true);
				if (point != null) {
					return targetPoint(target, point);
				}
			}
		}

		return null;
	}

	/// 区间端点共享包围盒。中点和两个子区间在首次需要时构造，作用域限于当前命中框本次结算。
	private static class Segment {
		private final Pose from;
		private final Pose to;
		private final Vec3 turn;
		private final double radius;
		private final double error;
		private final AABB firstBounds;
		private final AABB lastBounds;
		private final AABB bounds;
		private @Nullable Linear linear;
		private @Nullable Segment left;
		private @Nullable Segment right;

		private Segment(Pose from, Pose to, Vec3 turn, double radius, AABB firstBounds, AABB lastBounds) {
			this.from = from;
			this.to = to;
			this.turn = turn;
			this.radius = radius;
			this.firstBounds = firstBounds;
			this.lastBounds = lastBounds;
			double radians = Math.toRadians(Math.abs(turn.x) + Math.abs(turn.y) + Math.abs(turn.z));
			error = radius * Math.min(2, radians * 0.5);
			var ends = firstBounds.minmax(lastBounds);
			if (error == 0) {
				bounds = ends.inflate(BOUNDS_MARGIN);
				return;
			}

			double resize = 0;
			if (!from.size().equals(to.size()) && from.size() instanceof BoxSize(double ax, double ay, double az)
					&& to.size() instanceof BoxSize(double bx, double by, double bz)) {
				resize = new Vec3(bx - ax, by - ay, bz - az).length() * 0.5;
			}

			// 距端点弦的偏差 <= max|p''| / 8。欧拉组合的二阶项为 rω²，线性缩放再贡献 2ω|s'|。
			double deviation = radians * (radius * radians + 2 * resize) / 8;
			var centerBounds = new AABB(from.position(), to.position()).inflate(radius);
			bounds = ends.inflate(Math.min(2 * radius, deviation)).intersect(centerBounds).inflate(BOUNDS_MARGIN);
		}

		private static @Nullable Vec3 at(Pose pose, AABB target, boolean contact) {
			return new Linear(pose, pose, pose.rotation()).query(target, contact);
		}

		private @Nullable Vec3 query(AABB target, boolean contact) {
			if (!bounds.intersects(target)) {
				return null;
			}

			if (linear == null) {
				linear = new Linear(from, to, from.rotation().add(turn.scale(0.5)));
			}

			if (error == 0) {
				return linear.query(target, contact);
			}

			if (linear.query(target.inflate(error), false) == null) {
				return null;
			}

			if (error <= ANGULAR_TOLERANCE) {
				var hit = verifiedContact(linear, target, contact);
				if (hit != null) {
					return hit;
				}

				if (error <= GRAZE_RESOLUTION) {
					var start = at(from, target, contact);
					return start != null ? start : at(to, target, contact);
				}
			}

			if (left == null || right == null) {
				var halfTurn = turn.scale(0.5);
				var middle = poseAt(0.5);
				var middleBounds = HitboxGeometry.boundingBox(middle);
				left = new Segment(from, middle, halfTurn, radius, firstBounds, middleBounds);
				right = new Segment(middle, to, halfTurn, radius, middleBounds, lastBounds);
			}

			var point = left.query(target, contact);
			return point != null ? point : right.query(target, contact);
		}

		private @Nullable Vec3 verifiedContact(Linear frozen, AABB target, boolean contact) {
			if (frozen.box != null) {
				double time = frozen.box.interiorTime(target);
				if (time <= 1) {
					var hit = at(poseAt(time), target, contact);
					if (hit != null) {
						return hit;
					}
				}
			} else if (Math.min(target.getXsize(), Math.min(target.getYsize(), target.getZsize())) > 2 * error) {
				// 冻结形状触及内缩目标时，同一材料点在真实姿态中仍落在原目标内。
				var hit = frozen.query(target.deflate(error), contact);
				if (hit != null) {
					return hit;
				}
			}

			return at(poseAt(0.5), target, contact);
		}

		private Pose poseAt(double time) {
			var size = from.size() instanceof BoxSize a && to.size() instanceof BoxSize b
					? BoxSweep.interpolate(a, b, time) : from.size();
			return new Pose(size, from.position().lerp(to.position(), time), from.rotation().add(turn.scale(time)));
		}
	}

	/// 中点方向固定后，平移和箱体三轴缩放仍是连续运动。
	private static class Linear {
		private final Pose pose;
		private final Vec3 movement;
		private final Basis basis;
		private final @Nullable BoxSweep box;
		private final @Nullable SphereSweep sphere;
		private final @Nullable RingSweep ring;

		private Linear(Pose from, Pose to, Vec3 rotation) {
			pose = new Pose(from.size(), from.position(), rotation);
			movement = to.position().subtract(from.position());
			basis = new Basis(rotation);
			box = from.size() instanceof BoxSize a && to.size() instanceof BoxSize b
					? new BoxSweep(basis, from.position(), movement, a, b) : null;
			sphere = from.size() instanceof SphereSize(
					double radius
			) ? new SphereSweep(from.position(), movement, radius) : null;
			ring = from.size() instanceof RingCylinderSize || from.size() instanceof BoxRingCylinderSize
					? new RingSweep(pose, basis, movement) : null;
		}

		private @Nullable Vec3 query(AABB target, boolean contact) {
			if (box != null) {
				return contact ? box.contact(target) : box.intersects(target) ? Vec3.ZERO : null;
			}

			if (sphere != null) {
				return sphere.contact(target);
			}

			if (!intersects(target)) {
				return null;
			}

			return contact ? HitboxGeometry.refineContact(target, pose.position(), this::intersects) : Vec3.ZERO;
		}

		private boolean intersects(AABB target) {
			return ring != null ? ring.intersects(target) : HitboxGeometry.intersectsTranslation(pose, basis, movement, target);
		}
	}
}
