package org.unitego.seedoflight.api.client.horde;

import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.horde.HordeSamplingUtil;
import org.unitego.seedoflight.api.horde.HordeWave;

import java.util.Arrays;
import java.util.List;

/// 保留 Wave 原有的五个 vec4。后续按 gl_InstanceID 排列相机相对位置、缩放、双通道光、朝向和帧号。
final class HordeBatchMotion {
	static final int HEADER = 20;
	static final int STRIDE = 8;
	private static final double SPEED = 0.23;
	private static final double MAX_SIDE_SPEED = SPEED * 0.7;
	private static final double ACCELERATION = MAX_SIDE_SPEED / 4;
	private static final double HEIGHT = 1.8F;
	private static final double RADIUS = 0.3F;
	private static final double BAND = HordeSplitState.band(SPEED);
	private final HordeWave scene;
	final HordeSplitState split = new HordeSplitState();
	private final double[] offsets;
	private final double[] velocities;
	private final int[] sides;
	private final double[] laps;
	private double lastTime = Double.NaN;

	HordeBatchMotion(HordeWave scene) {
		this.scene = scene;
		int count = scene.columns() * scene.rows();
		offsets = new double[count];
		velocities = new double[count];
		sides = new int[count];
		laps = new double[scene.rows()];
	}

	int write(float[] wave, HordeBatchTerrain terrain, List<HordeSplitState.Circle> circles,
	          Vec3 origin, Vec3 camera, double time) {
		double delta = Double.isNaN(lastTime) ? 0 : time - lastTime;
		lastTime = time;
		wave[18] = HEADER;
		wave[19] = STRIDE;
		var bend = new Vec3(wave[4], wave[5], wave[6]);
		var second = new Vec3(wave[8], wave[9], wave[10]).subtract(bend);
		double firstLength = bend.length();
		double length = firstLength + second.length();
		int columns = scene.columns();
		int rows = scene.rows();
		double head = HordeTide.head(wave[3], SPEED);
		for (int row = 0; row < rows; row++) {
			double station = HordeTide.station(head, row, length / rows);
			double lap = Math.floor(station / length);
			station -= lap * length;
			// 循环路线重用行槽，新入场的行从原列开始，不带走终点的锁侧与速度。
			boolean reset = delta < 0 || lap != laps[row];
			if (reset) {
				int from = row * columns;
				Arrays.fill(offsets, from, from + columns, 0);
				Arrays.fill(velocities, from, from + columns, 0);
				Arrays.fill(sides, from, from + columns, 0);
				laps[row] = lap;
			}
			boolean first = station < firstLength;
			var segment = first ? bend : second;
			double along = first ? station / firstLength : (station - firstLength) / second.length();
			var center = segment.scale(along).add(first ? Vec3.ZERO : bend);
			double horizontal = segment.horizontalDistance();
			double forwardX = segment.x / horizontal;
			double forwardZ = segment.z / horizontal;
			double scale = HordeSamplingUtil.smooth(Math.min(station, length - station));
			for (int column = 0; column < columns; column++) {
				int instance = row * columns + column;
				double lateral = HordeTide.lateral(column, columns, 1.8);
				double baseX = center.x + forwardZ * lateral;
				double baseZ = center.z - forwardX * lateral;
				double routeHeight = origin.y + center.y;
				if (!reset && delta > 0) {
					double seed = HordeTide.seed(row, column);
					double target = 0;
					if (!circles.isEmpty()) {
						int anchorX = (int) Math.floor(origin.x + baseX);
						int anchorZ = (int) Math.floor(origin.z + baseZ);
						double baseY = terrain.ground(camera, anchorX, routeHeight, anchorZ) - origin.y;
						target = splitTarget(instance, circles, baseX, baseY, baseZ, forwardX, forwardZ,
								seed, time - scene.started());
					}
					double currentX = origin.x + baseX + forwardZ * offsets[instance];
					double currentZ = origin.z + baseZ - forwardX * offsets[instance];
					int detour = terrain.detour(camera, currentX, routeHeight, currentZ, forwardX, forwardZ,
							sides[instance] == 0 ? preferredSide(seed) : sides[instance], offsets[instance]);
					if (detour != 0) {
						target = offsets[instance] + detour;
						sides[instance] = Integer.signum(detour);
					}
					if (sides[instance] != 0) steer(instance, target, delta);
				}
				double x = origin.x + baseX + forwardZ * offsets[instance];
				double z = origin.z + baseZ - forwardX * offsets[instance];
				int blockX = (int) Math.floor(x);
				int blockZ = (int) Math.floor(z);
				double y = terrain.ground(camera, blockX, routeHeight, blockZ);
				int at = HEADER + instance * STRIDE;
				wave[at] = (float) (x - camera.x);
				wave[at + 1] = (float) (y - camera.y);
				wave[at + 2] = (float) (z - camera.z);
				wave[at + 3] = (float) scale;
				wave[at + 4] = terrain.light(blockX, y, blockZ);
				double lateralSpeed = velocities[instance];
				double speed = Math.hypot(SPEED, lateralSpeed);
				wave[at + 5] = (float) ((forwardX * SPEED + forwardZ * lateralSpeed) / speed);
				wave[at + 6] = (float) ((forwardZ * SPEED - forwardX * lateralSpeed) / speed);
				double phase = wave[3] / wave[14] + instance * 0.618034;
				wave[at + 7] = (int) ((phase - Math.floor(phase)) * wave[13]);
			}
		}
		return offsets.length;
	}

	/// 对应 horde_avoidance_solve 的两侧代价、重叠软并集和锁侧。圆心以路线原点为基准。
	private double splitTarget(int instance, List<HordeSplitState.Circle> circles, double x, double y, double z,
	                           double forwardX, double forwardZ, double seed, double time) {
		double left = 0, right = 0, leftCost = 0, rightCost = 0;
		double phase = HordeTide.random(seed, 13) * Math.TAU;
		double radiusFactor = 0.8 + 0.55 * HordeTide.random(seed, 17);
		for (var circle : circles) {
			if (circle.radius() <= 0 || y >= circle.maximumY() || y + HEIGHT <= circle.minimumY()) continue;
			double dx = circle.centerX() - x;
			double dz = circle.centerZ() - z;
			double across = dx * forwardZ - dz * forwardX;
			double fade = HordeSplitState.influence(circle.radius());
			double clearance = (circle.radius() + (0.45 + RADIUS) * fade) * radiusFactor;
			if (Math.abs(across) >= clearance + 1.5) continue;
			double axis = dx * forwardX + dz * forwardZ - Math.sin(phase) * clearance * 0.2;
			double reach = clearance + BAND * fade;
			if (axis > 0) {
				double required = Math.min(softDelta(clearance + Math.abs(across) * 0.45) * 1.45,
						HordeSamplingUtil.MAX_VISUAL_OFFSET) + 1.5;
				reach += SPEED * (required / MAX_SIDE_SPEED + 4);
			}
			if (Math.abs(axis) >= reach) continue;
			double longitudinal = 1 - axis * axis / (reach * reach);
			double lateral = 1 - HordeSamplingUtil.smooth(Math.abs(across) * 2 / (clearance + 1.5) - 1);
			double pressure = longitudinal * longitudinal * lateral * lateral;
			double toLeft = fade * softDelta(clearance - across * 0.45);
			double toRight = fade * softDelta(clearance + across * 0.45);
			left = union(left, pressure * toLeft);
			right = union(right, pressure * toRight);
			leftCost = union(leftCost, toLeft);
			rightCost = union(rightCost, toRight);
		}
		if (left == 0 && right == 0) return 0;
		double strength = (1.2 + 0.25 * HordeTide.random(seed, 11)) * (0.985 + 0.015 * Math.sin(time * 0.07 + phase));
		if (sides[instance] == 0) {
			double position = offsets[instance];
			double difference = Math.abs(position + strength * leftCost) - Math.abs(position - strength * rightCost);
			sides[instance] = Math.abs(difference) <= 0.25 ? preferredSide(seed) : (int) Math.signum(difference);
		}
		return strength * (sides[instance] < 0 ? -left : right);
	}

	private static int preferredSide(double seed) {
		return HordeTide.random(seed, 7) < 0.5 ? -1 : 1;
	}

	private void steer(int instance, double target, double delta) {
		double position = offsets[instance];
		double limit = HordeSamplingUtil.MAX_VISUAL_OFFSET;
		double error = Math.clamp(target, -limit, limit) - position;
		double desired = Math.copySign(Math.min(MAX_SIDE_SPEED, Math.sqrt(2 * ACCELERATION * Math.abs(error))), error);
		double velocity = velocities[instance];
		velocity += Math.clamp(desired - velocity, -ACCELERATION * delta, ACCELERATION * delta);
		double step = Math.clamp(velocity * delta, -Math.abs(error), Math.abs(error));
		offsets[instance] = Math.clamp(position + step, -limit, limit);
		velocities[instance] = (offsets[instance] - position) / delta;
		if (target == 0 && offsets[instance] == 0 && velocities[instance] == 0) sides[instance] = 0;
	}

	private static double softDelta(double demand) {
		return 0.5 * (demand + Math.hypot(demand, 0.6));
	}

	private static double union(double first, double second) {
		double width = 0.25 * Math.min(first, second);
		double overlap = Math.max(0, width - Math.abs(first - second));
		return Math.max(first, second) + overlap * overlap / Math.max(4 * width, 0.000001);
	}
}
