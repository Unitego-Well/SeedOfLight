package org.unitego.seedoflight.api.volume.util;

import net.minecraft.world.phys.Vec3;
import org.unitego.seedoflight.api.volume.SdfPlacement;
import org.unitego.seedoflight.api.volume.SdfProgram;

import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ReadOnlyBufferException;
import java.util.Objects;

/// 写入 `sdf_volume.glsl` 的 std140 数据，不分配 GPU 资源或切换 Iris 状态。
public class SdfGpuPackingUtil {
	public static final String UNIFORM_NAME = "LobecorpSdfVolume";
	/// 头部依次为整数程序信息、相对锚点与缩放、逆旋转四元数。
	public static final int HEADER_BYTES = 3 * 16;
	/// 每条指令为一个整数向量和两个浮点参数向量。
	public static final int INSTRUCTION_BYTES = 16 + SdfProgram.PARAMETER_WORDS * Float.BYTES;
	public static final int UNIFORM_BYTES = HEADER_BYTES + SdfProgram.MAX_INSTRUCTIONS * INSTRUCTION_BYTES;

	/// 写满固定大小块并推进 position，保留目标的字节序和 limit；剩余指令槽清零。
	///
	/// 锚点先以 double 减去 `renderOrigin` 再转 float；着色器输入必须相对同一个原点。
	public static void write(SdfProgram program, SdfPlacement placement, Vec3 renderOrigin, ByteBuffer target) {
		Objects.requireNonNull(program);
		Objects.requireNonNull(placement);
		SdfVolumeUtil.requireFinite(renderOrigin);
		Objects.requireNonNull(target);
		if (target.isReadOnly()) {
			throw new ReadOnlyBufferException();
		}

		if (target.remaining() < UNIFORM_BYTES) {
			throw new BufferOverflowException();
		}

		float offsetX = scalar(placement.anchor().x - renderOrigin.x);
		float offsetY = scalar(placement.anchor().y - renderOrigin.y);
		float offsetZ = scalar(placement.anchor().z - renderOrigin.z);
		float scale = scalar(placement.scale());
		if (scale <= 0) {
			throw new IllegalArgumentException("切割体缩放量化后必须大于零");
		}

		var inverse = placement.rotation().conjugate();
		int end = target.position() + UNIFORM_BYTES;
		var output = target.duplicate().order(ByteOrder.nativeOrder());
		output.limit(end);
		output.putInt(program.instructionCount()).putInt(program.stackSize()).putInt(0).putInt(0);
		output.putFloat(offsetX).putFloat(offsetY).putFloat(offsetZ).putFloat(scale);
		output.putFloat(inverse.x).putFloat(inverse.y).putFloat(inverse.z).putFloat(inverse.w);
		for (int instruction = 0; instruction < program.instructionCount(); instruction++) {
			output.putInt(program.opcode(instruction).code()).putInt(0).putInt(0).putInt(0);
			for (int component = 0; component < SdfProgram.PARAMETER_WORDS; component++) {
				output.putFloat(program.parameter(instruction, component));
			}
		}

		while (output.position() < end) {
			output.putLong(0);
		}

		target.position(end);
	}

	private static float scalar(double value) {
		float encoded = (float) value;
		if (!Float.isFinite(encoded)) {
			throw new IllegalArgumentException("切割体相对位置或缩放超出有限 float 范围");
		}

		return encoded;
	}
}