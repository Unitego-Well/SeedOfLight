package org.unitego.seedoflight.api.animation.pose;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.unitego.seedoflight.api.transform.LcTransform;

import java.util.LinkedHashMap;
import java.util.Map;

/// 动画通道的不可变局部增量，不包含骨架绑定姿态。
public record LcSkeletalPose(Map<String, LcTransform> bones, Map<String, Vec3> eulerRotations) {
	public LcSkeletalPose {
		bones = Map.copyOf(bones);
		eulerRotations = Map.copyOf(eulerRotations);
	}

	public LcSkeletalPose(Map<String, LcTransform> bones) {
		this(bones, Map.of());
	}

	public static LcSkeletalPose empty() {
		return new LcSkeletalPose(Map.of());
	}

	public Vec3 rotationAngles(String bone) {
		Vec3 angles = eulerRotations.get(bone);

		if (angles != null) {
			return angles;
		}

		var rotation = get(bone).rotation().getEulerAnglesZYX(new Vector3f());
		return new Vec3(rotation.x, rotation.y, rotation.z);
	}

	public LcSkeletalPose withEulerRotation(String bone, Vec3 angles) {
		var result = new LinkedHashMap<>(eulerRotations);
		result.put(bone, angles);
		LcTransform transform = get(bone);
		var values = new LinkedHashMap<>(bones);
		values.put(bone, new LcTransform(transform.position(),
				transform.rotation().rotationZYX((float) angles.z, (float) angles.y, (float) angles.x), transform.scale()));
		return new LcSkeletalPose(values, result);
	}

	public LcTransform get(String bone) {
		return bones.getOrDefault(bone, LcTransform.identity());
	}

	public LcSkeletalPose withBone(String bone, LcTransform transform) {
		var result = new LinkedHashMap<>(bones);
		result.put(bone, transform);
		var angles = new LinkedHashMap<>(eulerRotations);
		angles.remove(bone);
		return new LcSkeletalPose(result, angles);
	}

	public LcSkeletalPose overlay(LcSkeletalPose overrides) {
		if (overrides.bones().isEmpty()) {
			return this;
		}

		var result = new LinkedHashMap<>(bones);
		var angles = new LinkedHashMap<>(eulerRotations);
		result.putAll(overrides.bones());
		overrides.bones().keySet().forEach(angles::remove);
		angles.putAll(overrides.eulerRotations());
		return new LcSkeletalPose(result, angles);
	}

	public LcSkeletalPose interpolateFrom(LcSkeletalPose previous, double weight) {
		if (bones.isEmpty() || previous.bones.isEmpty() || weight >= 1 || equals(previous)) {
			return this;
		}

		var result = new LinkedHashMap<>(bones);
		var angles = new LinkedHashMap<>(eulerRotations);
		for (var entry : bones.entrySet()) {
			var bone = entry.getKey();
			var before = previous.bones.get(bone);
			if (before == null) {
				continue;
			}

			var target = before.interpolate(entry.getValue(), weight);
			var oldAngles = previous.eulerRotations.get(bone);
			var newAngles = eulerRotations.get(bone);
			if (oldAngles != null && newAngles != null) {
				var interpolated = oldAngles.lerp(newAngles, weight);
				angles.put(bone, interpolated);
				target = new LcTransform(target.position(), target.rotation()
						.rotationZYX((float) interpolated.z, (float) interpolated.y, (float) interpolated.x), target.scale());
			} else {
				angles.remove(bone);
			}
			result.put(bone, target);
		}
		return new LcSkeletalPose(result, angles);
	}
}
