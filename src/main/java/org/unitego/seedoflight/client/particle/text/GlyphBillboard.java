package org.unitego.seedoflight.client.particle.text;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

final class GlyphBillboard {
	private GlyphBillboard() {}
	private static final float RIGHT_ANGLE = (float) (Math.PI / 2);
	private static final float VERTICAL_DEADBAND = (float) Math.sin(Math.toRadians(2));

	static Matrix4f baseline(float x, float y, float z, float pitch, float heading, float slope, float unit) {
		return new Matrix4f().translation(x, y, z).rotateXYZ(pitch, heading, slope).scale(unit, -unit, unit);
	}

	static Matrix4f face(Matrix4f baseline, float x, float y, float unit, float fallbackYaw) {
		var center = baseline.transformPosition(x, y, 0, new Vector3f());
		float pitch = (float) Math.atan2(center.y, Math.hypot(center.x, center.z));
		return new Matrix4f().translation(center).rotateY(yaw(center.x, center.z, fallbackYaw)).rotateX(pitch).scale(unit, -unit, unit);
	}

	private static float yaw(float x, float z, float fallback) {
		return x * x + z * z < 1.0e-10F ? fallback : (float) Math.atan2(-x, -z);
	}

	static float alignUpright(Matrix4f face, Matrix4f line, Vector3fc cameraRight, float animationRoll, float previous) {
		var right = face.getColumn(0, new Vector3f()).normalize();
		var up = face.getColumn(1, new Vector3f()).normalize().negate();
		var direction = line.getColumn(0, new Vector3f()).normalize();
		float horizontal = (float) Math.atan2(cameraRight.dot(up), cameraRight.dot(right));
		float along = direction.dot(right), rise = direction.dot(up);
		float roll = Float.isNaN(previous) ? 0 : previous;
		if (along * along + rise * rise > 1.0e-8F) {
			float angle = (float) Math.atan2(rise, along) - horizontal;
			float cosine = (float) Math.cos(angle), sine = (float) Math.sin(angle);
			if (Math.abs(cosine) <= VERTICAL_DEADBAND) {
				roll = Math.copySign(RIGHT_ANGLE, Float.isNaN(previous) || previous == 0 ? sine : previous);
			} else {
				roll = (float) Math.atan2(cosine < 0 ? -sine : sine, Math.abs(cosine));
			}
		}
		float readable = Math.clamp(roll - animationRoll, -RIGHT_ANGLE, RIGHT_ANGLE);
		double correction = horizontal + (double) readable + animationRoll;
		float cosine = (float) Math.cos(correction), sine = (float) Math.sin(correction);
		face.mul(new Matrix4f().m00(cosine).m01(-sine).m10(sine).m11(cosine));
		return roll;
	}

	static float opacity(double age, int ticks) {
		if (ticks == 0) return 1;
		float progress = (float) Math.clamp(age / ticks, 0, 1);
		return progress * progress * (3 - 2 * progress);
	}
}

