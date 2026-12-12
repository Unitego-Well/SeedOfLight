package org.unitego.seedoflight.api.volume;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/// 不可变后序指令；形状参数先量化为 float，CPU 查询与 GPU 上传共同消费这些参数。
///
/// 不持有世界、渲染通道或 GPU 资源。交集和差集沿用左侧保守包围盒，可能包含空区域。
public class SdfProgram {
	/// 与 GLSL include 的固定指令容量一致；超限时拒绝编译，不截断表达式。
	public static final int MAX_INSTRUCTIONS = 64;
	/// 每条指令保存两个四分量参数向量，不包含独立的整数操作码向量。
	public static final int PARAMETER_WORDS = 8;
	private final Opcode[] opcodes;
	private final float[] parameters;
	private final AABB localBounds;
	private final int stackSize;

	private SdfProgram(Compiler compiler, AABB localBounds) {
		this.opcodes = compiler.opcodes.toArray(Opcode[]::new);
		this.parameters = new float[opcodes.length * PARAMETER_WORDS];
		for (int index = 0; index < opcodes.length; index++) {
			System.arraycopy(compiler.parameters.get(index), 0, parameters, index * PARAMETER_WORDS, PARAMETER_WORDS);
		}

		this.localBounds = localBounds;
		this.stackSize = compiler.maximumStack;
	}

	public static SdfProgram compile(ISdfVolume volume) {
		Objects.requireNonNull(volume);
		var compiler = new Compiler();
		var bounds = compiler.append(volume, 1);
		return new SdfProgram(compiler, bounds);
	}

	public int instructionCount() {
		return opcodes.length;
	}

	public int stackSize() {
		return stackSize;
	}

	public AABB localBounds() {
		return localBounds;
	}

	public Opcode opcode(int instruction) {
		return opcodes[Objects.checkIndex(instruction, opcodes.length)];
	}

	public float parameter(int instruction, int component) {
		return parameters[Objects.checkIndex(instruction, opcodes.length) * PARAMETER_WORDS
				+ Objects.checkIndex(component, PARAMETER_WORDS)];
	}

	/// 数值为 GPU 协议，不依赖 enum ordinal。
	public enum Opcode {
		SPHERE(0), BOX(1), CAPSULE(2), UNION(3), INTERSECTION(4), SUBTRACT(5);

		private final int code;

		private Opcode(int code) {
			this.code = code;
		}

		public int code() {
			return code;
		}
	}

	private static class Compiler {
		private final List<Opcode> opcodes = new ArrayList<>();
		private final List<float[]> parameters = new ArrayList<>();
		private int stackDepth;
		private int maximumStack;

		private static float scalar(double value) {
			float encoded = (float) value;
			if (!Float.isFinite(encoded)) {
				throw new IllegalArgumentException("切割体局部参数超出有限 float 范围");
			}

			return encoded;
		}

		private static float positive(double value) {
			float encoded = scalar(value);
			if (encoded <= 0) {
				throw new IllegalArgumentException("切割体尺寸量化后必须大于零");
			}

			return encoded;
		}

		private AABB append(ISdfVolume volume, int expressionDepth) {
			if (expressionDepth > MAX_INSTRUCTIONS) {
				throw new IllegalArgumentException("切割体表达式嵌套超过指令容量");
			}

			return switch (volume) {
				case SdfSphere(var center, var radius) -> appendSphere(center, radius);
				case SdfBox(var center, var halfExtents) -> appendBox(center, halfExtents);
				case SdfCapsule(var start, var end, var radius) -> appendCapsule(start, end, radius);
				case SdfCombination(var left, var operation, var right) -> {
					var leftBounds = append(left, expressionDepth + 1);
					var rightBounds = append(right, expressionDepth + 1);
					var opcode = switch (operation) {
						case UNION -> Opcode.UNION;
						case INTERSECTION -> Opcode.INTERSECTION;
						case SUBTRACT -> Opcode.SUBTRACT;
					};
					add(opcode, new float[PARAMETER_WORDS]);
					stackDepth--;
					yield operation == SdfCombination.Operation.UNION
							? leftBounds.minmax(rightBounds) : leftBounds;
				}
			};
		}

		private AABB appendSphere(Vec3 center, double radius) {
			var values = new float[]{
					scalar(center.x), scalar(center.y), scalar(center.z), positive(radius), 0, 0, 0, 0};
			addShape(Opcode.SPHERE, values);
			return new AABB(
					(double) values[0] - values[3], (double) values[1] - values[3], (double) values[2] - values[3],
					(double) values[0] + values[3], (double) values[1] + values[3], (double) values[2] + values[3]);
		}

		private AABB appendBox(Vec3 center, Vec3 halfExtents) {
			var values = new float[]{scalar(center.x), scalar(center.y), scalar(center.z), 0,
					positive(halfExtents.x), positive(halfExtents.y), positive(halfExtents.z), 0};
			addShape(Opcode.BOX, values);
			return new AABB(
					(double) values[0] - values[4], (double) values[1] - values[5], (double) values[2] - values[6],
					(double) values[0] + values[4], (double) values[1] + values[5], (double) values[2] + values[6]);
		}

		private AABB appendCapsule(Vec3 start, Vec3 end, double radius) {
			var values = new float[]{scalar(start.x), scalar(start.y), scalar(start.z), positive(radius),
					scalar(end.x), scalar(end.y), scalar(end.z), 0};
			scalar(Math.hypot(Math.hypot((double) values[4] - values[0], (double) values[5] - values[1]),
					(double) values[6] - values[2]));
			addShape(Opcode.CAPSULE, values);
			return new AABB(values[0], values[1], values[2], values[4], values[5], values[6]).inflate(values[3]);
		}

		private void addShape(Opcode opcode, float[] values) {
			add(opcode, values);
			stackDepth++;
			maximumStack = Math.max(maximumStack, stackDepth);
		}

		private void add(Opcode opcode, float[] values) {
			if (opcodes.size() >= MAX_INSTRUCTIONS) {
				throw new IllegalArgumentException("切割体表达式超过 " + MAX_INSTRUCTIONS + " 条指令");
			}

			opcodes.add(opcode);
			parameters.add(values);
		}
	}
}