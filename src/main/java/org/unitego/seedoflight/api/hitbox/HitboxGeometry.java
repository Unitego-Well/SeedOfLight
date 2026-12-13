package org.unitego.seedoflight.api.hitbox;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/// 判断框旋转、外包围盒和凸体相交计算。
public class HitboxGeometry {
	/// GJK 防止退化模型无限迭代的上限。
	private static final int MAXIMUM_GJK_ITERATIONS = 32;
	/// 向量退化判断的平方误差。
	private static final double DIRECTION_EPSILON_SQUARED = 1.0E-12;
	/// 接触区域最长边的细分目标，单位为格。
	private static final double CONTACT_RESOLUTION = 0.001;
	private static final int MAXIMUM_CONTACT_REFINEMENTS = 36;

	private HitboxGeometry() {
	}

	/// 判断实例的实际旋转几何体是否与实体 AABB 相交。
	///
	/// @param instance 判断框实例
	/// @param bounds   目标实体的世界 AABB
	/// @return 两个凸体是否相交
	public static boolean intersects(Pose instance, AABB bounds) {
		var basis = new Basis(instance.rotation());
		if (!boundingBox(instance, basis).intersects(bounds)) {
			return false;
		}

		if (instance.size() instanceof RingCylinderSize || instance.size() instanceof BoxRingCylinderSize) {
			return new RingSweep(instance, basis, Vec3.ZERO).intersects(bounds);
		}

		return intersectsTranslation(instance, basis, Vec3.ZERO, bounds);
	}

	/// 凸体与线段的 Minkowski 和用于固定方向的连续平移。
	public static boolean intersectsTranslation(Pose pose, Vec3 displacement, AABB bounds) {
		return intersectsTranslation(pose, new Basis(pose.rotation()), displacement, bounds);
	}

	protected static boolean intersectsTranslation(Pose pose, Basis basis, Vec3 displacement, AABB bounds) {
		var relative = bounds.move(pose.position().reverse());
		Vec3 direction = relative.getCenter();
		if (direction.lengthSqr() <= DIRECTION_EPSILON_SQUARED) {
			direction = new Vec3(1, 0, 0);
		}
		var simplex = new ArrayList<Vec3>(4);
		Vec3 point = translationSupport(pose.size(), basis, displacement, relative, direction);
		simplex.add(point);
		direction = point.reverse();
		for (int iteration = 0; iteration < MAXIMUM_GJK_ITERATIONS; iteration++) {
			if (direction.lengthSqr() <= DIRECTION_EPSILON_SQUARED) {
				return true;
			}
			point = translationSupport(pose.size(), basis, displacement, relative, direction);
			if (point.dot(direction) < 0) {
				return false;
			}
			simplex.addFirst(point);
			var result = updateSimplex(simplex);
			if (result.containsOrigin()) {
				return true;
			}
			direction = result.direction();
		}
		return false;
	}

	private static Vec3 translationSupport(IHitboxSize size, Basis basis, Vec3 displacement, AABB bounds, Vec3 direction) {
		Vec3 point = basis.toWorld(localSupport(size, basis.toLocal(direction))).subtract(aabbSupport(bounds, direction.reverse()));
		return displacement.dot(direction) > 0 ? point.add(displacement) : point;
	}

	public static Vec3 contactPosition(Pose pose, AABB target) {
		return refineContact(target.intersect(boundingBox(pose)), pose.position(), bounds -> intersects(pose, bounds));
	}

	protected static Vec3 closestPoint(AABB bounds, Vec3 point) {
		return new Vec3(Math.clamp(point.x, bounds.minX, bounds.maxX),
				Math.clamp(point.y, bounds.minY, bounds.maxY), Math.clamp(point.z, bounds.minZ, bounds.maxZ));
	}

	protected static Vec3 refineContact(AABB region, Vec3 origin, Predicate<AABB> intersects) {
		for (int refinement = 0; refinement < MAXIMUM_CONTACT_REFINEMENTS; refinement++) {
			double width = region.getXsize();
			double height = region.getYsize();
			double depth = region.getZsize();
			if (Math.max(width, Math.max(height, depth)) <= CONTACT_RESOLUTION) {
				break;
			}

			var center = region.getCenter();
			AABB lower;
			AABB upper;
			boolean preferLower;
			if (width >= height && width >= depth) {
				lower = region.setMaxX(center.x);
				upper = region.setMinX(center.x);
				preferLower = origin.x <= center.x;
			} else if (height >= depth) {
				lower = region.setMaxY(center.y);
				upper = region.setMinY(center.y);
				preferLower = origin.y <= center.y;
			} else {
				lower = region.setMaxZ(center.z);
				upper = region.setMinZ(center.z);
				preferLower = origin.z <= center.z;
			}

			var first = preferLower ? lower : upper;
			var second = preferLower ? upper : lower;
			if (intersects.test(first)) {
				region = first;
			} else if (intersects.test(second)) {
				region = second;
			} else {
				break;
			}
		}

		return region.getCenter();
	}

	/// 计算旋转形状的世界轴对齐外包围盒。
	///
	/// @param instance 判断框实例
	/// @return 可用于候选实体粗筛的 AABB
	public static AABB boundingBox(Pose instance) {
		return boundingBox(instance, new Basis(instance.rotation()));
	}

	private static AABB boundingBox(Pose pose, Basis basis) {
		var center = pose.position();
		return switch (pose.size()) {
			case SphereSize(double radius) -> AABB.ofSize(center, radius * 2, radius * 2, radius * 2);
			case BoxSize(double width, double height, double depth) -> basis.boxBounds(center, width, height, depth);
			case BoxRingCylinderSize(double width, double height, double depth, _) ->
					basis.boxBounds(center, width, height, depth);
			default -> new AABB(
					support(pose, basis, new Vec3(-1, 0, 0)).x, support(pose, basis, new Vec3(0, -1, 0)).y,
					support(pose, basis, new Vec3(0, 0, -1)).z, support(pose, basis, new Vec3(1, 0, 0)).x,
					support(pose, basis, new Vec3(0, 1, 0)).y, support(pose, basis, new Vec3(0, 0, 1)).z);
		};
	}

	/// 按 X、Y、Z 顺序应用欧拉旋转。
	///
	/// @param vector       原向量
	/// @param pitchDegrees X 轴角度
	/// @param yawDegrees   Y 轴角度
	/// @param rollDegrees  Z 轴角度
	/// @return 旋转后的向量
	public static Vec3 rotate(Vec3 vector, double pitchDegrees, double yawDegrees, double rollDegrees) {
		Vec3 rotated = rotateX(vector, Math.toRadians(pitchDegrees));
		rotated = rotateY(rotated, Math.toRadians(yawDegrees));
		return rotateZ(rotated, Math.toRadians(rollDegrees));
	}

	private static Vec3 support(Pose pose, Basis basis, Vec3 direction) {
		return basis.toWorld(localSupport(pose.size(), basis.toLocal(direction))).add(pose.position());
	}

	private static Vec3 localSupport(IHitboxSize size, Vec3 direction) {
		return switch (size) {
			case SphereSize sphere -> sphereSupport(sphere, direction);
			case CylinderSize cylinder -> cylinderSupport(cylinder.radius(), cylinder.height(), direction);
			case RingCylinderSize ring -> cylinderSupport(ring.radius(), ring.height(), direction);
			case BoxSize box -> boxSupport(box.width(), box.height(), box.depth(), direction);
			case BoxRingCylinderSize ring -> boxSupport(ring.width(), ring.height(), ring.depth(), direction);
			case SectorCylinderSize sector -> sectorSupport(sector, direction);
			case ConeSize cone -> coneSupport(cone, direction);
			case EllipsoidSize ellipsoid -> ellipsoidSupport(ellipsoid, direction);
			default -> throw new IllegalStateException("Unsupported hitbox size: " + size.getClass().getName());
		};
	}

	private static Vec3 boxSupport(double width, double height, double depth, Vec3 direction) {
		return new Vec3(
				direction.x >= 0.0 ? width / 2.0 : -width / 2.0,
				direction.y >= 0.0 ? height / 2.0 : -height / 2.0,
				direction.z >= 0.0 ? depth / 2.0 : -depth / 2.0
		);
	}

	private static Vec3 ellipsoidSupport(EllipsoidSize ellipsoid, Vec3 direction) {
		double x = ellipsoid.radiusX() * direction.x;
		double y = ellipsoid.radiusY() * direction.y;
		double z = ellipsoid.radiusZ() * direction.z;
		double denominator = Math.sqrt(x * x + y * y + z * z);
		if (denominator <= DIRECTION_EPSILON_SQUARED) {
			return Vec3.ZERO;
		}

		return new Vec3(
				ellipsoid.radiusX() * x / denominator,
				ellipsoid.radiusY() * y / denominator,
				ellipsoid.radiusZ() * z / denominator
		);
	}

	private static Vec3 coneSupport(ConeSize cone, Vec3 direction) {
		double radius = Math.tan(Math.toRadians(cone.angleDegrees() / 2.0)) * cone.length();
		double radialLength = Math.sqrt(direction.x * direction.x + direction.y * direction.y);
		Vec3 base;
		if (radialLength == 0.0) {
			base = new Vec3(0.0, 0.0, cone.length());
		} else {
			base = new Vec3(direction.x / radialLength * radius,
					direction.y / radialLength * radius, cone.length());
		}

		if (base.dot(direction) > 0.0) {
			return base;
		}

		return Vec3.ZERO;
	}

	private static Vec3 sphereSupport(SphereSize sphere, Vec3 direction) {
		if (direction.lengthSqr() <= DIRECTION_EPSILON_SQUARED) {
			return Vec3.ZERO;
		}

		return direction.normalize().scale(sphere.radius());
	}

	private static Vec3 cylinderSupport(double radius, double height, Vec3 direction) {
		double horizontalLength = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
		double x = 0.0;
		double z = 0.0;
		if (horizontalLength > 0.0) {
			x = direction.x / horizontalLength * radius;
			z = direction.z / horizontalLength * radius;
		}

		double y = direction.y >= 0.0 ? height / 2.0 : -height / 2.0;
		return new Vec3(x, y, z);
	}

	private static Vec3 sectorSupport(SectorCylinderSize sector, Vec3 direction) {
		double halfAngle = Math.toRadians(sector.angleDegrees() / 2.0);
		double directionAngle = Math.atan2(direction.x, direction.z);
		double clampedAngle = Math.max(-halfAngle, Math.min(halfAngle, directionAngle));
		double x = Math.sin(clampedAngle) * sector.radius();
		double z = Math.cos(clampedAngle) * sector.radius();
		if (x * direction.x + z * direction.z < 0.0) {
			x = 0.0;
			z = 0.0;
		}

		double y = direction.y >= 0.0 ? sector.height() / 2.0 : -sector.height() / 2.0;
		return new Vec3(x, y, z);
	}

	private static Vec3 aabbSupport(AABB bounds, Vec3 direction) {
		return new Vec3(
				direction.x >= 0.0 ? bounds.maxX : bounds.minX,
				direction.y >= 0.0 ? bounds.maxY : bounds.minY,
				direction.z >= 0.0 ? bounds.maxZ : bounds.minZ
		);
	}

	private static SimplexResult updateSimplex(List<Vec3> simplex) {
		return switch (simplex.size()) {
			case 2 -> updateLine(simplex);
			case 3 -> updateTriangle(simplex);
			case 4 -> updateTetrahedron(simplex);
			default -> new SimplexResult(false, simplex.getFirst().reverse());
		};
	}

	private static SimplexResult updateLine(List<Vec3> simplex) {
		Vec3 a = simplex.get(0);
		Vec3 b = simplex.get(1);
		Vec3 ao = a.reverse();
		Vec3 ab = b.subtract(a);
		if (ab.dot(ao) > 0.0) {
			return new SimplexResult(false, tripleCross(ab, ao, ab));
		}

		simplex.clear();
		simplex.add(a);
		return new SimplexResult(false, ao);
	}

	private static SimplexResult updateTriangle(List<Vec3> simplex) {
		Vec3 a = simplex.get(0);
		Vec3 b = simplex.get(1);
		Vec3 c = simplex.get(2);
		Vec3 ao = a.reverse();
		Vec3 ab = b.subtract(a);
		Vec3 ac = c.subtract(a);
		Vec3 normal = ab.cross(ac);

		if (normal.cross(ac).dot(ao) > 0.0) {
			if (ac.dot(ao) > 0.0) {
				simplex.clear();
				simplex.add(a);
				simplex.add(c);
				return new SimplexResult(false, tripleCross(ac, ao, ac));
			}

			simplex.clear();
			simplex.add(a);
			simplex.add(b);
			return updateLine(simplex);
		}

		if (ab.cross(normal).dot(ao) > 0.0) {
			simplex.clear();
			simplex.add(a);
			simplex.add(b);
			return updateLine(simplex);
		}

		if (normal.dot(ao) > 0.0) {
			return new SimplexResult(false, normal);
		}

		simplex.set(1, c);
		simplex.set(2, b);
		return new SimplexResult(false, normal.reverse());
	}

	private static SimplexResult updateTetrahedron(List<Vec3> simplex) {
		Vec3 a = simplex.get(0);
		Vec3 b = simplex.get(1);
		Vec3 c = simplex.get(2);
		Vec3 d = simplex.get(3);
		Vec3 ao = a.reverse();

		Vec3 abc = outwardNormal(a, b, c, d);
		if (abc.dot(ao) > 0.0) {
			setTriangle(simplex, a, b, c);
			return updateTriangle(simplex);
		}

		Vec3 acd = outwardNormal(a, c, d, b);
		if (acd.dot(ao) > 0.0) {
			setTriangle(simplex, a, c, d);
			return updateTriangle(simplex);
		}

		Vec3 adb = outwardNormal(a, d, b, c);
		if (adb.dot(ao) > 0.0) {
			setTriangle(simplex, a, d, b);
			return updateTriangle(simplex);
		}

		return new SimplexResult(true, Vec3.ZERO);
	}

	private static Vec3 outwardNormal(Vec3 a, Vec3 b, Vec3 c, Vec3 opposite) {
		Vec3 normal = b.subtract(a).cross(c.subtract(a));
		if (normal.dot(opposite.subtract(a)) > 0.0) {
			return normal.reverse();
		}

		return normal;
	}

	private static void setTriangle(List<Vec3> simplex, Vec3 a, Vec3 b, Vec3 c) {
		simplex.clear();
		simplex.add(a);
		simplex.add(b);
		simplex.add(c);
	}

	private static Vec3 tripleCross(Vec3 first, Vec3 second, Vec3 third) {
		return first.cross(second).cross(third);
	}

	private static Vec3 rotateX(Vec3 vector, double angle) {
		double cosine = Math.cos(angle);
		double sine = Math.sin(angle);
		return new Vec3(vector.x, vector.y * cosine - vector.z * sine, vector.y * sine + vector.z * cosine);
	}

	private static Vec3 rotateY(Vec3 vector, double angle) {
		double cosine = Math.cos(angle);
		double sine = Math.sin(angle);
		return new Vec3(vector.x * cosine + vector.z * sine, vector.y, -vector.x * sine + vector.z * cosine);
	}

	private static Vec3 rotateZ(Vec3 vector, double angle) {
		double cosine = Math.cos(angle);
		double sine = Math.sin(angle);
		return new Vec3(vector.x * cosine - vector.y * sine, vector.x * sine + vector.y * cosine, vector.z);
	}

	/// 与 rotate 相同的三个世界空间局部轴，一次构造可供整段轨迹的查询共用。
	protected static class Basis {
		protected final Vec3 x;
		protected final Vec3 y;
		protected final Vec3 z;

		protected Basis(Vec3 rotation) {
			double cx = Math.cos(Math.toRadians(rotation.x));
			double sx = Math.sin(Math.toRadians(rotation.x));
			double cy = Math.cos(Math.toRadians(rotation.y));
			double sy = Math.sin(Math.toRadians(rotation.y));
			double cz = Math.cos(Math.toRadians(rotation.z));
			double sz = Math.sin(Math.toRadians(rotation.z));
			x = new Vec3(cz * cy, sz * cy, -sy);
			y = new Vec3(cz * sy * sx - sz * cx, sz * sy * sx + cz * cx, cy * sx);
			z = new Vec3(cz * sy * cx + sz * sx, sz * sy * cx - cz * sx, cy * cx);
		}

		protected Vec3 toLocal(Vec3 vector) {
			return new Vec3(x.dot(vector), y.dot(vector), z.dot(vector));
		}

		protected Vec3 toWorld(Vec3 vector) {
			return new Vec3(x.x * vector.x + y.x * vector.y + z.x * vector.z,
					x.y * vector.x + y.y * vector.y + z.y * vector.z,
					x.z * vector.x + y.z * vector.y + z.z * vector.z);
		}

		protected AABB boxBounds(Vec3 center, double width, double height, double depth) {
			return AABB.ofSize(center, Math.abs(x.x) * width + Math.abs(y.x) * height + Math.abs(z.x) * depth,
					Math.abs(x.y) * width + Math.abs(y.y) * height + Math.abs(z.y) * depth,
					Math.abs(x.z) * width + Math.abs(y.z) * height + Math.abs(z.z) * depth);
		}
	}

	/// 不可变空间快照，几何查询不会修改真实实例。
	public record Pose(IHitboxSize size, Vec3 position, Vec3 rotation) {
	}

	private record SimplexResult(boolean containsOrigin, Vec3 direction) {
	}
}
