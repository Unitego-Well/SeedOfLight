package org.unitego.seedoflight.api.volume.util;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.volume.SdfProgram;

import java.util.Objects;
import java.util.Optional;

/// 查询编译后、已量化的局部距离场；不推进动画，不修改世界或渲染状态。
public class SdfQueryUtil {
	public static double distanceEstimate(SdfProgram program, Vec3 position) {
		return distanceEstimate(program, position, new double[program.stackSize()]);
	}

	/// `scratch` 由调用方持有，长度至少为程序栈深；并发查询不能共享同一数组。
	public static double distanceEstimate(SdfProgram program, Vec3 position, double[] scratch) {
		Objects.requireNonNull(program);
		SdfVolumeUtil.requireFinite(position);
		Objects.requireNonNull(scratch);
		if (scratch.length < program.stackSize()) {
			throw new IllegalArgumentException("切割体查询工作栈不足");
		}

		return evaluate(program, position.x, position.y, position.z, scratch);
	}

	/// 局部格坐标下，边界及距离不超过 `tolerance` 的外侧样本也视为内部。
	public static boolean contains(SdfProgram program, Vec3 position, double tolerance) {
		SdfVolumeUtil.requireTolerance(tolerance);
		return distanceEstimate(program, position) <= tolerance;
	}

	/// 中心差分法线朝向体积外侧；零梯度或无法求出有限梯度时返回空结果。
	public static Optional<Vec3> normal(SdfProgram program, Vec3 position, double sampleStep) {
		Objects.requireNonNull(program);
		SdfVolumeUtil.requireFinite(position);
		SdfVolumeUtil.requirePositive(sampleStep);
		var scratch = new double[program.stackSize()];
		double gradientX = evaluate(program, position.x + sampleStep, position.y, position.z, scratch)
				- evaluate(program, position.x - sampleStep, position.y, position.z, scratch);
		double gradientY = evaluate(program, position.x, position.y + sampleStep, position.z, scratch)
				- evaluate(program, position.x, position.y - sampleStep, position.z, scratch);
		double gradientZ = evaluate(program, position.x, position.y, position.z + sampleStep, scratch)
				- evaluate(program, position.x, position.y, position.z - sampleStep, scratch);
		double length = Math.hypot(Math.hypot(gradientX, gradientY), gradientZ);
		if (!Double.isFinite(length) || length == 0) {
			return Optional.empty();
		}

		return Optional.of(new Vec3(gradientX / length, gradientY / length, gradientZ / length));
	}

	/// 用中心样本和半对角线保守分类；`INTERSECTING` 也可能包含无法排除的空区域。
	public static Relation classify(SdfProgram program, AABB localBounds, double tolerance) {
		SdfVolumeUtil.requireFinite(localBounds);
		SdfVolumeUtil.requireTolerance(tolerance);
		double radius = Math.hypot(
				Math.hypot(localBounds.getXsize(), localBounds.getYsize()), localBounds.getZsize()) * 0.5;
		double distance = distanceEstimate(program, localBounds.getCenter());
		if (distance > radius + tolerance) {
			return Relation.OUTSIDE;
		}

		if (distance < -radius - tolerance) {
			return Relation.INSIDE;
		}

		return Relation.INTERSECTING;
	}

	private static double evaluate(SdfProgram program, double positionX, double positionY,
	                               double positionZ, double[] stack) {
		int depth = 0;
		for (int instruction = 0; instruction < program.instructionCount(); instruction++) {
			var opcode = program.opcode(instruction);
			switch (opcode) {
				case SPHERE, BOX, CAPSULE ->
						stack[depth++] = primitive(program, instruction, positionX, positionY, positionZ);
				case UNION, INTERSECTION, SUBTRACT -> {
					double right = stack[--depth];
					double left = stack[depth - 1];
					stack[depth - 1] = switch (opcode) {
						case UNION -> Math.min(left, right);
						case INTERSECTION -> Math.max(left, right);
						case SUBTRACT -> Math.max(left, -right);
						default -> throw new IllegalStateException("切割体组合指令不匹配");
					};
				}
			}
		}

		return stack[0];
	}

	private static double primitive(SdfProgram program, int instruction, double positionX,
	                                double positionY, double positionZ) {
		double offsetX = positionX - program.parameter(instruction, 0);
		double offsetY = positionY - program.parameter(instruction, 1);
		double offsetZ = positionZ - program.parameter(instruction, 2);
		return switch (program.opcode(instruction)) {
			case SPHERE -> Math.hypot(Math.hypot(offsetX, offsetY), offsetZ) - program.parameter(instruction, 3);
			case BOX -> {
				double distanceX = Math.abs(offsetX) - program.parameter(instruction, 4);
				double distanceY = Math.abs(offsetY) - program.parameter(instruction, 5);
				double distanceZ = Math.abs(offsetZ) - program.parameter(instruction, 6);
				yield Math.hypot(Math.hypot(Math.max(distanceX, 0), Math.max(distanceY, 0)), Math.max(distanceZ, 0))
						+ Math.min(Math.max(distanceX, Math.max(distanceY, distanceZ)), 0);
			}
			case CAPSULE -> {
				double segmentX = (double) program.parameter(instruction, 4) - program.parameter(instruction, 0);
				double segmentY = (double) program.parameter(instruction, 5) - program.parameter(instruction, 1);
				double segmentZ = (double) program.parameter(instruction, 6) - program.parameter(instruction, 2);
				double length = Math.hypot(Math.hypot(segmentX, segmentY), segmentZ);
				double directionX = length == 0 ? 0 : segmentX / length;
				double directionY = length == 0 ? 0 : segmentY / length;
				double directionZ = length == 0 ? 0 : segmentZ / length;
				double along = Math.clamp(
						offsetX * directionX + offsetY * directionY + offsetZ * directionZ, 0, length);
				yield Math.hypot(Math.hypot(offsetX - directionX * along, offsetY - directionY * along),
						offsetZ - directionZ * along) - program.parameter(instruction, 3);
			}
			default -> throw new IllegalStateException("切割体形状指令不匹配");
		};
	}

	public enum Relation {
		OUTSIDE, INSIDE, INTERSECTING
	}
}