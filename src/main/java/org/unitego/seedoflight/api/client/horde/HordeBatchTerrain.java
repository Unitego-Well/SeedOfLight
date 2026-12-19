package org.unitego.seedoflight.api.client.horde;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.horde.HordeSamplingUtil;

/// 同一批的各条路线在一个逻辑刻内共享采样。支撑按路线所在层缓存，光照按眼部方块缓存。
final class HordeBatchTerrain {
	private static final int OPEN_SKY = 15 << 4;
	private static final double EYE_HEIGHT = 1.62F;
	private final Long2BooleanOpenHashMap loaded = new Long2BooleanOpenHashMap();
	private final Long2DoubleOpenHashMap supports = new Long2DoubleOpenHashMap();
	private final Long2IntOpenHashMap lights = new Long2IntOpenHashMap();
	private LevelReader level;
	private long tick;

	void begin(LevelReader level, long tick) {
		if (this.level == level && this.tick == tick) return;
		clear();
		this.level = level;
		this.tick = tick;
	}

	void clear() {
		level = null;
		loaded.clear();
		supports.clear();
		lights.clear();
	}

	private boolean loaded(int x, int z) {
		int chunkX = x >> 4;
		int chunkZ = z >> 4;
		long key = BlockPos.asLong(chunkX, 0, chunkZ);
		if (!loaded.containsKey(key)) {
			loaded.put(key, level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) != null);
		}
		return loaded.get(key);
	}

	double ground(Vec3 camera, int x, double routeHeight, int z) {
		return HordeBatchTransform.useGround(sample(camera, x, routeHeight, z), routeHeight);
	}

	private double sample(Vec3 camera, int x, double routeHeight, int z) {
		if (!HordeBatchTransform.near(camera, x, z) || !loaded(x, z)) return Double.NaN;
		int layer = (int) Math.floor(routeHeight);
		long key = BlockPos.asLong(x, layer, z);
		if (!supports.containsKey(key)) {
			supports.put(key, HordeBatchTransform.support(level, new BlockPos(x, layer, z)));
		}
		return supports.get(key);
	}

	/// 旧浪潮在 0.23 格/刻时前探四格。侧路先逐格检查横移段，再检查与正前方等长的走廊。
	int detour(Vec3 camera, double x, double routeHeight, double z, double forwardX, double forwardZ,
	           int preferred, double offset) {
		double reference = sample(camera, (int) Math.floor(x), routeHeight, (int) Math.floor(z));
		if (!Double.isFinite(reference) || reference != HordeBatchTransform.useGround(reference, routeHeight)) return 0;
		int best = corridor(camera, x, routeHeight, z, forwardX, forwardZ, reference, 0);
		int chosen = 0;
		for (int distance = 1; distance <= 2 && best > 0; distance++) {
			for (int choice = 0; choice < 2 && best > 0; choice++) {
				int side = choice == 0 ? preferred : -preferred;
				int step = side * distance;
				if (Math.abs(offset + step) > HordeSamplingUtil.MAX_VISUAL_OFFSET) continue;
				int rank = corridor(camera, x, routeHeight, z, forwardX, forwardZ, reference, step);
				if (rank < best) {
					best = rank;
					chosen = step;
				}
			}
		}
		return chosen;
	}

	private int corridor(Vec3 camera, double x, double routeHeight, double z, double forwardX, double forwardZ,
	                     double reference, int step) {
		double previous = reference;
		int rank = 0;
		int distance = Math.abs(step);
		for (int cell = 1; cell <= distance + 4; cell++) {
			int side = Math.min(cell, distance) * Integer.signum(step);
			int ahead = Math.max(0, cell - distance);
			int nextX = (int) Math.floor(x + forwardZ * side + forwardX * ahead);
			int nextZ = (int) Math.floor(z - forwardX * side + forwardZ * ahead);
			double next = sample(camera, nextX, routeHeight, nextZ);
			if (!Double.isFinite(next) || next - previous > 1 || previous - next > 3) return 3;
			if (next < reference - 0.001) rank = 2;
			else if (Math.abs(next - previous) > 0.001) rank = Math.max(rank, 1);
			previous = next;
		}
		return rank;
	}

	int light(int x, double ground, int z) {
		if (!loaded(x, z)) return OPEN_SKY;
		int eye = (int) Math.floor(ground + EYE_HEIGHT);
		long key = BlockPos.asLong(x, eye, z);
		if (!lights.containsKey(key)) {
			var probe = new BlockPos(x, eye, z);
			int block = level.getBrightness(LightLayer.BLOCK, probe);
			int sky = level.getBrightness(LightLayer.SKY, probe);
			lights.put(key, block | sky << 4);
		}
		return lights.get(key);
	}
}
