package org.unitego.seedoflight.api.animation.player;

import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4d;
import org.unitego.seedoflight.api.animation.pose.LcSkeletalPose;
import org.unitego.seedoflight.api.animation.pose.LcSkeleton;
import org.unitego.seedoflight.api.transform.LcTransform;

public class LcPlayerItemTransform {
	public static String bone(HumanoidArm arm) {
		return arm == HumanoidArm.RIGHT ? "right_item" : "left_item";
	}

	public static LcTransform correction(LcSkeleton skeleton, LcSkeletalPose pose, String name, boolean left) {
		var bone = skeleton.bones().get(name);
		if (bone == null) {
			return LcTransform.identity();
		}
		var offset = bone.pivot();
		if (bone.parent() != null) {
			offset = offset.subtract(skeleton.bones().get(bone.parent()).pivot());
		}
		var delta = pose.get(name);
		var rotation = bone.rotation().add(pose.rotationAngles(name));
		var bind = new Matrix4d().translation(offset.x, offset.y, offset.z)
				.rotateZYX(bone.rotation().z, bone.rotation().y, bone.rotation().x);
		var animated = new Matrix4d().translation(delta.position().x, delta.position().y, delta.position().z)
				.translate(offset.x, offset.y, offset.z)
				.rotateZYX(rotation.z, rotation.y, rotation.x)
				.scale(delta.scale().x, delta.scale().y, delta.scale().z);
		var basis = new Matrix4d().scaling(1, -1, -1);
		var rig = skeleton.playerRig();
		if (rig == null) {
			return LcTransform.identity();
		}
		var grip = rig.grip(left);
		var correction = new Matrix4d(grip).invert().mul(basis)
				.mul(animated).mul(bind.invert()).mul(basis).mul(grip);
		return LcTransform.fromMatrix(correction);
	}
}
