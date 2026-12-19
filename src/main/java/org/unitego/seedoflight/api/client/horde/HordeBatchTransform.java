package org.unitego.seedoflight.api.client.horde;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.horde.HordeWave;

/// horde_batch.vsh 使用模型的 +Z 作为前方，路线与分割圆共用起点局部坐标。
final class HordeBatchTransform {
	private static final int NEAR_RADIUS = 64;
	private static final int MAX_DROP = 3;

	private HordeBatchTransform() {}

	static PoseStack modelPose() {
		var stack = new PoseStack();
		// GeckoLib 模型面向 -Z，绕 Y 轴转半圈，同时修正顶点和法线。
		stack.scale(-1, 1, -1);
		return stack;
	}

	/// 写入实际上传的 Wave 参数，返回分割圆所用的世界原点。全竖直路线没有可归一化的水平朝向。
	static @Nullable Vec3 writeRoute(float[] parameters, LevelReader level, HordeWave scene, Vec3 camera,
	                                  double time, float animationTicks) {
		var start = Vec3.atBottomCenterOf(scene.start());
		var bend = Vec3.atBottomCenterOf(scene.via());
		var end = Vec3.atBottomCenterOf(scene.end());
		double length = start.distanceTo(bend) + bend.distanceTo(end);
		boolean firstVertical = start.x == bend.x && start.z == bend.z;
		boolean lastVertical = bend.x == end.x && bend.z == end.z;
		if (firstVertical && lastVertical) return null;
		// 直线的 via 与 end 重合，利用空出的控制点细化中段，避免着色器取到零方向。
		if (firstVertical || lastVertical) bend = start.lerp(end, 0.5);

		var origin = ground(level, camera, start);
		var via = ground(level, camera, bend);
		var destination = ground(level, camera, end);
		// 着色器用同一时钟计算循环站程与动作相位。地形改变弧长时同步缩放时钟和动作周期。
		double scale = (origin.distanceTo(via) + via.distanceTo(destination)) / length;
		put(parameters, 0, origin.subtract(camera));
		parameters[3] = (float) ((time - scene.started()) * scale);
		put(parameters, 4, via.subtract(origin));
		parameters[7] = scene.columns();
		put(parameters, 8, destination.subtract(origin));
		parameters[11] = scene.rows();
		parameters[14] = (float) (animationTicks * scale);
		// 旧资源包仍读取路线头中的亮度，新版在最终落点独立采光。
		var probe = BlockPos.containing(via).above();
		boolean loaded = level.getChunk(probe.getX() >> 4, probe.getZ() >> 4, ChunkStatus.FULL, false) != null;
		parameters[16] = loaded ? level.getBrightness(LightLayer.BLOCK, probe) : 0;
		parameters[17] = loaded ? level.getBrightness(LightLayer.SKY, probe) : 15;
		return origin;
	}

	private static Vec3 ground(LevelReader level, Vec3 camera, Vec3 point) {
		var anchor = BlockPos.containing(point);
		if (!near(camera, anchor.getX(), anchor.getZ())
				|| level.getChunk(anchor.getX() >> 4, anchor.getZ() >> 4, ChunkStatus.FULL, false) == null) {
			return point;
		}
		return new Vec3(point.x, useGround(support(level, anchor), point.y), point.z);
	}

	static boolean near(Vec3 camera, int x, int z) {
		return Math.abs(x - Math.floor(camera.x)) <= NEAR_RADIUS && Math.abs(z - Math.floor(camera.z)) <= NEAR_RADIUS;
	}

	static double useGround(double height, double routeHeight) {
		return height <= routeHeight + 1 && height >= routeHeight - MAX_DROP ? height : routeHeight;
	}

	static double support(LevelReader level, BlockPos anchor) {
		// 从路线所在层向下找支撑，避免地下设施的浪潮吸附到屋顶。
		for (int depth = 0; depth <= MAX_DROP + 1; depth++) {
			var floor = anchor.below(depth);
			var state = level.getBlockState(floor);
			if (!state.getFluidState().isEmpty()) return Double.NaN;
			var shape = state.getCollisionShape(level, floor);
			if (shape.isEmpty()) continue;
			if (!clear(level, floor.above()) || !clear(level, floor.above(2))) return Double.NaN;
			return floor.getY() + shape.max(Direction.Axis.Y);
		}
		return Double.NaN;
	}

	private static boolean clear(LevelReader level, BlockPos position) {
		var state = level.getBlockState(position);
		return state.getFluidState().isEmpty() && state.getCollisionShape(level, position).isEmpty();
	}

	private static void put(float[] parameters, int index, Vec3 point) {
		parameters[index] = (float) point.x;
		parameters[index + 1] = (float) point.y;
		parameters[index + 2] = (float) point.z;
	}
}
