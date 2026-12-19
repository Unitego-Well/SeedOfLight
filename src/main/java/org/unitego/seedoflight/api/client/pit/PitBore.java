package org.unitego.seedoflight.api.client.pit;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

final class PitBore {
	public static final int SIDES = 16;
	private final double radius;
	private final int color;
	private final Vec3 origin;
	private final Vec3 axis;
	private final List<Plane> planes;
	private final List<Vec3> ring;

	public PitBore(Vec3 origin, Vec3 axis, double radius, int color) {
		this.origin = origin;
		this.axis = axis;
		this.radius = radius;
		this.color = color;
		var radial = axis.cross(Math.abs(axis.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
		var tangent = axis.cross(radial);
		var corners = new ArrayList<Vec3>(SIDES);
		var sides = new ArrayList<Plane>(SIDES);
		for (int side = 0; side < SIDES; side++) {
			double angle = side * Math.TAU / SIDES;
			corners.add(radial.scale(Math.cos(angle)).add(tangent.scale(Math.sin(angle))).scale(radius));
		}
		for (int side = 0; side < SIDES; side++) {
			var corner = corners.get(side);
			var normal = corner.add(corners.get((side + 1) % SIDES)).normalize();
			sides.add(new Plane(normal, normal.dot(origin.add(corner))));
		}
		planes = List.copyOf(sides);
		ring = List.copyOf(corners);
	}

	public Vec3 origin() {
		return origin;
	}

	public Vec3 axis() {
		return axis;
	}

	public double radius() {
		return radius;
	}

	public static <T> List<List<T>> subtract(List<T> polygon, List<PitBore> bores,
	                                         Function<T, Vec3> position, IInterpolator<T> interpolator) {
		return subtract(polygon, bores, position, interpolator, 0);
	}

	private static <T> List<List<T>> subtract(List<T> polygon, List<PitBore> bores,
	                                          Function<T, Vec3> position, IInterpolator<T> interpolator, double inset) {
		List<List<T>> retained = List.of(polygon);
		for (var bore : bores) {
			var next = new ArrayList<List<T>>();
			for (var face : retained) {
				var inside = face;
				var outside = new ArrayList<List<T>>();
				for (var plane : bore.planes) {
					var piece = clip(inside, plane, false, position, interpolator, inset);
					if (piece.size() >= 3) {
						outside.add(piece);
					}
					inside = clip(inside, plane, true, position, interpolator, inset);
					if (inside.size() < 3) {
						break;
					}
				}
				if (inside.size() < 3) {
					next.add(face);
				} else {
					next.addAll(outside);
				}
			}
			retained = next;
		}
		return retained;
	}

	public List<Wall> walls(AABB box, List<PitBore> bores) {
		return walls(box, List.of(
				new Plane(new Vec3(1, 0, 0), box.maxX), new Plane(new Vec3(-1, 0, 0), -box.minX),
				new Plane(new Vec3(0, 1, 0), box.maxY), new Plane(new Vec3(0, -1, 0), -box.minY),
				new Plane(new Vec3(0, 0, 1), box.maxZ), new Plane(new Vec3(0, 0, -1), -box.minZ)), bores);
	}

	public List<Wall> walls(AABB box, List<Plane> bounds, List<PitBore> bores) {
		var center = box.getCenter();
		double extent = new Vec3(box.getXsize(), box.getYsize(), box.getZsize()).length();
		var middle = origin.add(axis.scale(center.subtract(origin).dot(axis)));
		var start = middle.subtract(axis.scale(extent));
		var end = middle.add(axis.scale(extent));
		var faces = new ArrayList<Wall>();
		int index = bores.indexOf(this);
		for (int side = 0; side < SIDES; side++) {
			var first = ring.get(side);
			var second = ring.get((side + 1) % SIDES);
			List<Vec3> face = List.of(start.add(first), end.add(first), end.add(second), start.add(second));
			for (var plane : bounds) {
				face = clip(face, plane, true, Function.identity(), Vec3::lerp, 0);
				if (face.size() < 3) {
					break;
				}
			}
			if (face.size() >= 3) {
				List<List<Vec3>> pieces = List.of(face);
				for (int other = 0; other < bores.size(); other++) {
					if (other != index) {
						var neighbor = bores.get(other);
						var retained = new ArrayList<List<Vec3>>();
						for (var piece : pieces) {
							retained.addAll(subtract(piece, List.of(neighbor), Function.identity(), Vec3::lerp,
									other < index ? -1.0E-7 : 1.0E-7));
						}
						pieces = retained;
					}
				}
				float shade = (float) (0.48 + 0.52 * Math.max(0, planes.get(side).normal.y * -0.6
						+ planes.get(side).normal.x * 0.35 + 0.3));
				for (var piece : pieces) {
					faces.add(new Wall(piece, color, shade, origin, axis));
				}
			}
		}
		return faces;
	}

	private static <T> List<T> clip(List<T> points, Plane plane, boolean inner,
	                                Function<T, Vec3> position, IInterpolator<T> interpolate, double inset) {
		var result = new ArrayList<T>(points.size() + 1);
		var previous = points.getLast();
		double previousDistance = plane.distance(position.apply(previous)) + inset;
		for (var next : points) {
			double distance = plane.distance(position.apply(next)) + inset;
			boolean previousKept = (previousDistance <= 0) == inner;
			boolean nextKept = (distance <= 0) == inner;
			if (previousKept != nextKept) {
				result.add(interpolate.between(previous, next, previousDistance / (previousDistance - distance)));
			}
			if (nextKept) {
				result.add(next);
			}
			previous = next;
			previousDistance = distance;
		}
		return result;
	}

	public interface IInterpolator<T> {
		T between(T before, T after, double amount);
	}

	public record Wall(List<Vec3> vertices, int color, float shade, Vec3 origin, Vec3 axis) {
		public float shadeAt(Vec3 point) {
			double depth = Math.abs(point.subtract(origin).dot(axis));
			return shade * (float) (1 - 0.35 / (1 + depth * 4));
		}
	}

	public record Plane(Vec3 normal, double offset) {
		public double distance(Vec3 point) {
			return normal.dot(point) - offset;
		}
	}
}
