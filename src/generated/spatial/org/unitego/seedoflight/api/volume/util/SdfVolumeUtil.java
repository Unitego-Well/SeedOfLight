package org.unitego.seedoflight.api.volume.util;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Matrix4dc;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.unitego.seedoflight.api.volume.SdfPlacement;

import java.util.Objects;
import java.util.Optional;

public class SdfVolumeUtil {
	/// 接受 float 渲染矩阵的基轴舍入误差，不将明显的剪切或非统一缩放当作刚体变换。
	private static final double MATRIX_TOLERANCE = 1.0e-5;

	/// 解析可上传的正统一缩放仿射矩阵；镜像、剪切、退化或非有限矩阵返回空结果。
	///
	/// 旋转按归一化基轴提取，统一尺度采用三轴长度均值；调用方据此决定跳过可选效果。
	public static Optional<SdfPlacement> tryFromMatrix(Matrix4dc matrix) {
		Objects.requireNonNull(matrix);
		if (!matrix.isFinite() || matrix.m03() != 0 || matrix.m13() != 0 || matrix.m23() != 0 || matrix.m33() != 1) {
			return Optional.empty();
		}

		var axisX = new Vector3d(matrix.m00(), matrix.m01(), matrix.m02());
		var axisY = new Vector3d(matrix.m10(), matrix.m11(), matrix.m12());
		var axisZ = new Vector3d(matrix.m20(), matrix.m21(), matrix.m22());
		double scaleX = length(axisX), scaleY = length(axisY), scaleZ = length(axisZ);
		double scale = (scaleX + scaleY + scaleZ) / 3;
		float encodedScale = (float) scale;
		if (!Float.isFinite(encodedScale) || encodedScale <= 0 || scaleX == 0 || scaleY == 0 || scaleZ == 0
				|| Math.abs(scaleX - scale) > scale * MATRIX_TOLERANCE
				|| Math.abs(scaleY - scale) > scale * MATRIX_TOLERANCE
				|| Math.abs(scaleZ - scale) > scale * MATRIX_TOLERANCE) {
			return Optional.empty();
		}

		axisX.div(scaleX);
		axisY.div(scaleY);
		axisZ.div(scaleZ);
		double determinant = new Vector3d(axisX).cross(axisY).dot(axisZ);
		if (Math.abs(axisX.dot(axisY)) > MATRIX_TOLERANCE
				|| Math.abs(axisX.dot(axisZ)) > MATRIX_TOLERANCE
				|| Math.abs(axisY.dot(axisZ)) > MATRIX_TOLERANCE
				|| Math.abs(determinant - 1) > MATRIX_TOLERANCE) {
			return Optional.empty();
		}

		var rotation = new Quaternionf().setFromNormalized(new Matrix3d(axisX, axisY, axisZ));
		return Optional.of(new SdfPlacement(new Vec3(matrix.m30(), matrix.m31(), matrix.m32()), rotation, scale));
	}

	public static void requireFinite(Vec3 value) {
		Objects.requireNonNull(value);
		if (!Double.isFinite(value.x) || !Double.isFinite(value.y) || !Double.isFinite(value.z)) {
			throw new IllegalArgumentException("切割体坐标必须有限");
		}
	}

	public static void requireFinite(AABB bounds) {
		Objects.requireNonNull(bounds);
		if (!Double.isFinite(bounds.minX) || !Double.isFinite(bounds.minY) || !Double.isFinite(bounds.minZ)
				|| !Double.isFinite(bounds.maxX) || !Double.isFinite(bounds.maxY) || !Double.isFinite(bounds.maxZ)) {
			throw new IllegalArgumentException("切割体包围盒必须有限");
		}
	}

	public static void requirePositive(double value) {
		if (!Double.isFinite(value) || value <= 0) {
			throw new IllegalArgumentException("切割体尺寸、缩放或采样步长必须为有限正数");
		}
	}

	public static void requireTolerance(double tolerance) {
		if (!Double.isFinite(tolerance) || tolerance < 0) {
			throw new IllegalArgumentException("切割体容差必须为有限非负数");
		}
	}

	private static double length(Vector3d vector) {
		return Math.hypot(Math.hypot(vector.x, vector.y), vector.z);
	}
}