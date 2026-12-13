package org.unitego.seedoflight.api.hitbox;

import org.joml.Matrix4dc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/// 立方体判断框的完整边长。
///
/// @param width  X 轴边长
/// @param height Y 轴边长
/// @param depth  Z 轴边长
public record BoxSize(double width, double height, double depth) implements IHitboxSize {
	/// 长方体尺寸小于零时的错误说明。
	private static final String NEGATIVE_SIZE_MESSAGE = "box size must not be negative";

	public BoxSize {
		if (width < 0.0 || height < 0.0 || depth < 0.0) {
			throw new IllegalArgumentException(NEGATIVE_SIZE_MESSAGE);
		}
	}

	public @Nullable BoxSize enclosing(Matrix4dc transform, Quaternionfc orientation) {
		double determinant = transform.determinant();
		if (!Double.isFinite(determinant) || Math.abs(determinant) < 1.0E-12) {
			return null;
		}

		var inverse = new Quaternionf(orientation).conjugate();
		var xAxis = inverse.transform(new Vector3d(transform.m00(), transform.m01(), transform.m02()));
		var yAxis = inverse.transform(new Vector3d(transform.m10(), transform.m11(), transform.m12()));
		var zAxis = inverse.transform(new Vector3d(transform.m20(), transform.m21(), transform.m22()));
		double x = Math.abs(xAxis.x) * width + Math.abs(yAxis.x) * height + Math.abs(zAxis.x) * depth;
		double y = Math.abs(xAxis.y) * width + Math.abs(yAxis.y) * height + Math.abs(zAxis.y) * depth;
		double z = Math.abs(xAxis.z) * width + Math.abs(yAxis.z) * height + Math.abs(zAxis.z) * depth;
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
			return null;
		}

		return new BoxSize(x, y, z);
	}

	@Override
	public HitboxShapeType type() {
		return HitboxShapeType.BOX;
	}
}
