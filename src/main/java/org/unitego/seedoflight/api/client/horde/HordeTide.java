package org.unitego.seedoflight.api.client.horde;

import net.minecraft.world.phys.Vec3;

import java.util.BitSet;

/// 按进度的潮：单位位置只由波头站程、行列和事件时钟决定，不保存任何逐单位状态。
///
/// 本类与 `horde_motion.glsl` 的 `movingLocation` 使用同一组公式，供粒子候选、调试叠层与无游戏测试复用。
/// 地形让步（GPU 侧横向阻尼位移）不在 CPU 版本内，粒子与调试读数按此差异标注。
public final class HordeTide {
	/// CPU路线每节点16个字；上传GPU时另行压缩为六个有效字。
	private static final int NODE_WORDS = 16;
	/// 相邻路段的水平包围盒，用作二维和三维最近点查询的距离下界。
	private static final int PROJECTION_SEGMENTS = 16;
	private final float[] route;
	private final float[] heights;
	private final int nodes;
	private final int heightColumns;
	private final int lookupCount;
	private final double length;
	private final double groundWidth;
	private final Vec3 origin;
	private final double[] projectionBounds;

	public HordeTide(float[] route, float[] heights, int nodes, int heightColumns, double length,
	                 double groundWidth, Vec3 origin) {
		this.route = route;
		this.heights = heights;
		this.nodes = nodes;
		this.heightColumns = heightColumns;
		this.length = length;
		this.groundWidth = groundWidth;
		this.origin = origin;
		this.lookupCount = Math.max(1, (int) Math.ceil(length) + 1);
		projectionBounds = new double[Math.ceilDiv(nodes - 1, PROJECTION_SEGMENTS) * 4];
		for (int group = 0; group < projectionBounds.length / 4; group++) {
			updateProjectionGroup(group);
		}
	}

	/// 波头站程：事件已行进弧长。
	public static double head(double time, double speed) {
		return time * speed;
	}

	/// 单位站程 = 波头站程 − 行号 × 行距；行号是相对波头的固定身份。
	public static double station(double head, long row, double rowSpacing) {
		return head - row * rowSpacing;
	}

	/// 列横向偏移（线路中心为 0）。
	public static double lateral(int column, int columns, double columnSpacing) {
		return (column - (columns - 1) * 0.5) * columnSpacing;
	}

	/// 个体种子只依赖全局行号与列号，和帧号、视角、历史无关。
	public static double seed(long row, int column) {
		return Math.floorMod(row, 1024) * 17.0 + column * 31.0;
	}

	/// 与 GLSL `motionRandom` 等价的确定性伪随机。
	static double random(double seed, double salt) {
		return fract(Math.sin(seed * 12.9898 + salt * 78.233) * 43758.5453);
	}

	private static double fract(double value) {
		return value - Math.floor(value);
	}

	/// 纵向个体差异，最大约 ±1.8 格，连续且不反向。
	static double drift(double time, double seed) {
		double a = random(seed, 1.0);
		double b = random(seed, 2.0);
		double phase = a * Math.PI * 2.0;
		return 1.2 * Math.sin(time * mix(0.04, 0.07, b) + phase)
				+ 0.6 * Math.sin(time * mix(0.015, 0.03, b) + b * Math.PI * 2.0);
	}

	/// 横向摆动，最大约 ±1.5 格。
	static double sway(double time, double seed) {
		double a = random(seed, 1.0);
		double b = random(seed, 2.0);
		double c = random(seed, 3.0);
		double phase = a * Math.PI * 2.0;
		return (0.9 * Math.sin(time * mix(0.036, 0.09, c) + phase)
				+ 0.6 * Math.sin(time * mix(0.018, 0.048, a) + b * Math.PI * 2.0)) * mix(0.5, 1.0, b);
	}

	private static double mix(double from, double to, double weight) {
		return from + (to - from) * weight;
	}

	private static double clamp(double value, double minimum, double maximum) {
		return value < minimum ? minimum : Math.min(value, maximum);
	}

	/// 单位在线路上的解析位置（世界坐标），不含分割让步。
	public Vec3 position(long row, int column, int columns, double time, double rowSpacing,
	                     double columnSpacing, double speed) {
		double head = head(time, speed);
		double station = station(head, row, rowSpacing) + drift(time, seed(row, column));
		double lateral = lateral(column, columns, columnSpacing) + sway(time, seed(row, column));
		return origin.add(local(station, lateral));
	}

	/// 事件局部坐标下的线路位置；横向地形流为 0，与 GPU 全量让步存在小幅差异。
	public Vec3 local(double station, double lateral) {
		double s = clamp(station, 0.0, length);
		int node = nodeAt(s);
		int next = Math.min(node + 1, nodes - 1);
		int first = node * NODE_WORDS;
		int second = next * NODE_WORDS;
		double from = route[first + 3];
		double to = route[second + 3];
		double weight = clamp((s - from) / Math.max(to - from, 0.0001), 0.0, 1.0);
		double forwardX = mix(route[first + 4], route[second + 4], weight);
		double forwardZ = mix(route[first + 5], route[second + 5], weight);
		double forwardLength = Math.hypot(forwardX, forwardZ);
		if (forwardLength <= 0.0001) {
			forwardX = 0.0;
			forwardZ = 1.0;
			forwardLength = 1.0;
		}
		double sideX = -forwardZ / forwardLength;
		double sideZ = forwardX / forwardLength;
		double centerX = mix(route[first], route[second], weight);
		double centerZ = mix(route[first + 2], route[second + 2], weight);
		double y = mix(terrain(node, lateral, 0), terrain(next, lateral, 0), weight);
		return new Vec3(centerX + sideX * lateral, y, centerZ + sideZ * lateral);
	}


	/// 粒子近似使用的世界坐标入口，不改变原始单位位置公式。
	public Vec3 world(double station, double lateral) {
		return origin.add(local(station, lateral));
	}

	/// 当前站程的插值方向，与线路位置使用相同的节点方向。
	public Vec3 forward(double station) {
		double s = clamp(station, 0, length);
		int node = nodeAt(s);
		int next = Math.min(node + 1, nodes - 1);
		double weight = clamp((s - route[node * NODE_WORDS + 3])
				/ Math.max(route[next * NODE_WORDS + 3] - route[node * NODE_WORDS + 3], 0.0001), 0, 1);
		double x = mix(route[node * NODE_WORDS + 4], route[next * NODE_WORDS + 4], weight);
		double z = mix(route[node * NODE_WORDS + 5], route[next * NODE_WORDS + 5], weight);
		double magnitude = Math.hypot(x, z);
		return magnitude > 0.0001 ? new Vec3(x / magnitude, 0, z / magnitude) : new Vec3(0, 0, 1);
	}

	/// 粒子投影只考虑水平距离，保证坡道和高空视角都使用原来的站程。
	public double particleStation(Vec3 world) {
		return nearestStation(world, true);
	}

	/// 平滑接收新路线后，只刷新与变动节点相邻的段组；高度变化无需扩大水平包围。
	public void refreshProjection(BitSet changed) {
		int updated = -1;
		for (int node = changed.nextSetBit(0); node >= 0; node = changed.nextSetBit(node + 1)) {
			int first = Math.max(0, node - 1) / PROJECTION_SEGMENTS;
			int last = Math.min(nodes - 2, node) / PROJECTION_SEGMENTS;
			for (int group = Math.max(first, updated + 1); group <= last; group++) {
				updateProjectionGroup(group);
				updated = group;
			}
		}
	}

	private void updateProjectionGroup(int group) {
		int first = group * PROJECTION_SEGMENTS;
		int end = Math.min(nodes - 1, first + PROJECTION_SEGMENTS);
		double minX = route[first * NODE_WORDS], maxX = minX;
		double minZ = route[first * NODE_WORDS + 2], maxZ = minZ;
		for (int node = first + 1; node <= end; node++) {
			int i = node * NODE_WORDS;
			minX = Math.min(minX, route[i]);
			maxX = Math.max(maxX, route[i]);
			minZ = Math.min(minZ, route[i + 2]);
			maxZ = Math.max(maxZ, route[i + 2]);
		}

		int i = group * 4;
		projectionBounds[i] = minX;
		projectionBounds[i + 1] = maxX;
		projectionBounds[i + 2] = minZ;
		projectionBounds[i + 3] = maxZ;
	}

	private double distanceToGroup(int group, double x, double z) {
		int i = group * 4;
		double dx = Math.max(0, Math.max(projectionBounds[i] - x, x - projectionBounds[i + 1]));
		double dz = Math.max(0, Math.max(projectionBounds[i + 2] - z, z - projectionBounds[i + 3]));
		return dx * dx + dz * dz;
	}

	private double nearestStation(Vec3 world, boolean horizontal) {
		double x = world.x - origin.x, y = world.y - origin.y, z = world.z - origin.z;
		int groups = projectionBounds.length / 4;
		int preferred = 0;
		double lower = Double.POSITIVE_INFINITY;
		for (int group = 0; group < groups; group++) {
			double bound = distanceToGroup(group, x, z);
			if (bound < lower) {
				lower = bound;
				preferred = group;
			}
		}

		double best = Double.POSITIVE_INFINITY, station = 0;
		int bestSegment = Integer.MAX_VALUE;
		for (int pass = -1; pass < groups; pass++) {
			int group = pass < 0 ? preferred : pass;
			if (pass >= 0 && (group == preferred || distanceToGroup(group, x, z) > best)) {
				continue;
			}

			int first = group * PROJECTION_SEGMENTS;
			int end = Math.min(nodes - 1, first + PROJECTION_SEGMENTS);
			for (int node = first; node < end; node++) {
				int a = node * NODE_WORDS, b = a + NODE_WORDS;
				double ax = route[a], ay = route[a + 1], az = route[a + 2];
				double dx = route[b] - ax, dz = route[b + 2] - az;
				double dy = horizontal ? 0 : route[b + 1] - ay;
				double weight;
				if (horizontal) {
					// 粒子原来从 float 路线相减取得切向，与既有细分边界保持一致。
					double hx = route[b] - route[a], hz = route[b + 2] - route[a + 2];
					weight = clamp(((x - ax) * hx + (z - az) * hz) / Math.max(hx * hx + hz * hz, 0.0001), 0, 1);
				} else {
					double squared = dx * dx + dy * dy + dz * dz;
					weight = squared == 0 ? 0 : clamp(((x - ax) * dx + (y - ay) * dy + (z - az) * dz) / squared, 0, 1);
				}

				double px = x - (ax + dx * weight), pz = z - (az + dz * weight);
				double py = horizontal ? 0 : y - (ay + dy * weight);
				double distance = px * px + py * py + pz * pz;
				// 自交和重叠段的等距情形沿用原扫描顺序，取编号最小的路段。
				if (distance < best || distance == best && node < bestSegment) {
					best = distance;
					bestSegment = node;
					station = horizontal ? mix(route[a + 3], route[b + 3], weight)
							: route[a + 3] + (route[b + 3] - route[a + 3]) * weight;
				}
			}
		}

		return station;
	}

	/// 指定站程的地面高度（事件局部 Y）。
	public double groundHeight(double station, double lateral) {
		double s = clamp(station, 0.0, length);
		int node = nodeAt(s);
		int next = Math.min(node + 1, nodes - 1);
		double from = route[node * NODE_WORDS + 3];
		double to = route[next * NODE_WORDS + 3];
		double weight = clamp((s - from) / Math.max(to - from, 0.0001), 0.0, 1.0);
		return mix(terrain(node, lateral, 0), terrain(next, lateral, 0), weight);
	}

	/// 原始路线节点数，供调试与粒子边界判定。
	public int nodes() {
		return nodes;
	}

	public double length() {
		return length;
	}

	/// 按站程定位原始路段；与 GLSL 的查找表加前向扫描一致。
	public int nodeAt(double station) {
		int index = (int) Math.floor(clamp(station, 0.0, length));
		int node = index < lookupCount ? (int) route[nodes * NODE_WORDS + index] : 0;
		while (node + 2 < nodes && route[(node + 1) * NODE_WORDS + 3] <= station) {
			node++;
		}
		return Math.clamp(node, 0, nodes - 1);
	}

	/// 与服务端路线投影使用相同的三维线段距离，避免计数器按最近节点跳变。
	public double projectedStation(Vec3 world) {
		return nearestStation(world, false);
	}

	/// 世界坐标在路线上的最近站程；供粒子与调试把相机位置换算成行号。
	///
	/// 先按节点粗扫再在相邻节点内细化，代价与节点数成正比，只在采样时调用。
	public double stationOf(Vec3 world) {
		double localX = world.x - origin.x;
		double localZ = world.z - origin.z;
		double best = Double.POSITIVE_INFINITY;
		int nearest = 0;
		for (int node = 0; node < nodes; node++) {
			int at = node * NODE_WORDS;
			double dx = route[at] - localX;
			double dz = route[at + 2] - localZ;
			double distance = dx * dx + dz * dz;
			if (distance < best) {
				best = distance;
				nearest = node;
			}
		}
		return route[nearest * NODE_WORDS + 3];
	}

	/// 与 GLSL `heightAt` 等价的地面高度采样；CPU 侧只有地面高度，不含 GPU 地形流场位移。
	private double terrain(int node, double lateral, int component) {
		double column = clamp(lateral / Math.max(groundWidth, 0.0001) + 0.5, 0.0, 1.0) * (heightColumns - 1.0);
		int low = Math.max(0, Math.min(Math.max(0, heightColumns - 2), (int) column));
		int base = Math.clamp(node, 0, nodes - 1) * heightColumns;
		double from = heights[base + low];
		double to = heights[base + Math.min(low + 1, heightColumns - 1)];
		return mix(from, to, column - low);
	}
}
