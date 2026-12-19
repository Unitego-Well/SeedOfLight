package org.unitego.seedoflight.api.hitbox;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.hitbox.HitboxGeometry.Pose;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/// 一次连续的服务端攻击窗口。技能提供世界姿态，在结束、取消或切换锚点时关闭窗口。
public final class ServerHitbox implements AutoCloseable {
	private final ServerLevel level;
	private final LivingEntity source;
	private final Predicate<LivingEntity> filter;
	private final Set<UUID> hits = new HashSet<>();
	private @Nullable Pose previous;
	private boolean closed;

	public ServerHitbox(ServerLevel level, LivingEntity source, Predicate<LivingEntity> filter) {
		this.level = level;
		this.source = source;
		this.filter = filter;
	}

	public boolean active() {
		if (!closed && (source.level() != level || source.isRemoved() || !source.isAlive())) close();
		return !closed;
	}

	/// 首帧检测当前姿态，后续帧连接上一姿态。回调接收目标和世界接触点，返回成功才消耗该目标。
	public void sweep(Pose current, BiPredicate<LivingEntity, Vec3> effect) {
		if (!active()) return;
		var sweep = HitboxSweep.prepare(previous, current, List.of(current), true);
		previous = current;
		var candidates = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, sweep.bounds(), this::accepts));
		if (!active()) return;
		candidates.sort(Comparator.comparingDouble(target -> target.getBoundingBox().getCenter()
				.distanceToSqr(current.position())));
		for (var target : candidates) {
			// 过滤和效果回调都可能中断技能，失败也要立即释放失效的窗口。
			boolean accepted = accepts(target);
			if (!active()) return;
			if (!accepted) continue;
			var point = sweep.contact(target.getBoundingBox());
			if (point == null || !visible(target)) continue;
			var id = target.getUUID();
			boolean applied = effect.test(target, point);
			if (!active()) return;
			if (applied) hits.add(id);
		}
	}

	private boolean accepts(LivingEntity target) {
		return !closed && target != source && target.level() == level && !target.isRemoved() && target.isAlive()
				&& !target.isSpectator() && !hits.contains(target.getUUID()) && filter.test(target);
	}

	private boolean visible(LivingEntity target) {
		var collision = CollisionContext.of(source);
		var ends = samplePoints(target.getBoundingBox());
		for (var start : samplePoints(source.getBoundingBox())) {
			for (var end : ends) {
				var result = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
						ClipContext.Fluid.NONE, collision));
				if (result.getType() == HitResult.Type.MISS) return true;
			}
		}
		return false;
	}

	private static List<Vec3> samplePoints(AABB bounds) {
		var center = bounds.getCenter();
		return List.of(center,
				new Vec3(bounds.minX, center.y, center.z), new Vec3(bounds.maxX, center.y, center.z),
				new Vec3(center.x, bounds.minY, center.z), new Vec3(center.x, bounds.maxY, center.z),
				new Vec3(center.x, center.y, bounds.minZ), new Vec3(center.x, center.y, bounds.maxZ));
	}

	@Override public void close() {
		closed = true;
		previous = null;
		hits.clear();
	}
}
