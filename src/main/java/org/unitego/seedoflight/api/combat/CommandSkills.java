package org.unitego.seedoflight.api.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

public interface CommandSkills {
	int MAX_OFFERS = 32;

	record Offer(Identifier id, boolean targeted, int remainingTicks) {
		public Offer {
			Objects.requireNonNull(id);
			if (remainingTicks < 0) throw new IllegalArgumentException("Negative skill cooldown");
		}
	}

	List<Offer> commandSkills();
	boolean commandSkill(Identifier id, Mob target);

	/// 两端按技能查询选地射程，零表示只支持原有目标类型。
	default double commandPositionRange(Identifier id) { return 0; }

	/// 仅在服务端提交，提供者仍须复核技能资格和落点。
	default boolean commandSkillAt(Identifier id, Vec3 position) { return false; }

	static boolean canTargetPosition(LivingEntity observer, Vec3 position, double range) {
		if (!(observer.level() instanceof ServerLevel level) || position == null || range <= 0 || !Double.isFinite(range)
				|| !(observer.position().distanceToSqr(position) <= range * range)) return false;
		var block = BlockPos.containing(position);
		if (level.isOutsideBuildHeight(block) || !level.getWorldBorder().isWithinBounds(block) || !level.isLoaded(block)) return false;
		var eye = observer.getEyePosition();
		// 射线终点稍高于支撑面，避免把落点本身判作遮挡。
		var end = position.add(0, 1.0e-4, 0);
		var path = new AABB(eye, end);
		if (!level.hasChunksAt(BlockPos.containing(path.minX, path.minY, path.minZ),
				BlockPos.containing(path.maxX, path.maxY, path.maxZ))) return false;
		return level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, observer))
				.getType() == HitResult.Type.MISS;
	}

	static List<Offer> available(Mob unit) {
		if (!(unit instanceof CommandSkills provider) || ResourceBreaks.preventsCombat(unit)) return List.of();
		return validate(provider.commandSkills());
	}

	static List<Offer> validate(List<Offer> offers) {
		if (offers.size() > MAX_OFFERS) throw new IllegalArgumentException("Too many command skills");
		var seen = new HashSet<Identifier>();
		for (var offer : offers) {
			if (!seen.add(offer.id())) throw new IllegalArgumentException("Duplicate command skill " + offer.id());
		}
		return List.copyOf(offers);
	}
}
