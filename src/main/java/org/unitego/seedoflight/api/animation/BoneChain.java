package org.unitego.seedoflight.api.animation;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.unitego.seedoflight.api.animation.pose.LcSkeletalPose;
import org.unitego.seedoflight.api.animation.pose.LcSkeleton;
import org.unitego.seedoflight.api.transform.LcTransform;

import java.util.HashMap;
import java.util.List;

public final class BoneChain {
	private final LcSkeleton skeleton;
	private final List<String> joints;

	public BoneChain(LcSkeleton skeleton, List<String> joints) {
		this.skeleton = skeleton;
		this.joints = List.copyOf(joints);
		if (joints.size() < 2) throw new IllegalArgumentException("A chain needs a joint and a tip");
		String previous = null;
		for (var name : this.joints) {
			var bone = skeleton.bones().get(name);
			if (bone == null || previous != null && !previous.equals(bone.parent())) {
				throw new IllegalArgumentException("Disconnected joint: " + name);
			}
			previous = name;
		}
	}

	public Vec3 tip(LcSkeletalPose pose, LcTransform root) {
		var matrix = skeleton.boneMatrix(pose, joints.getLast(), root);
		return new Vec3(matrix.m30(), matrix.m31(), matrix.m32());
	}

	public LcSkeletalPose reach(LcSkeletalPose pose, LcTransform root, Vec3 target) {
		if (!Double.isFinite(target.lengthSqr())) throw new IllegalArgumentException("Invalid target");
		var endpoint = tip(pose, root);
		var best = pose;
		double error = endpoint.distanceToSqr(target);
		for (int iteration = 0; iteration <= 6 && error > 1.0e-5; iteration++) {
			var transforms = new HashMap<>(best.bones());
			var angles = new HashMap<>(best.eulerRotations());
			int firstJoint = iteration == 0 ? 0 : joints.size() - 2;
			for (int index = firstJoint; index >= 0; index--) {
				var name = joints.get(index);
				var joint = skeleton.boneMatrix(best, name, root);
				if (Math.abs(joint.determinant()) < 1.0e-10) continue;
				var inverse = joint.invert(new Matrix4d());
				var local = inverse.transformPosition(endpoint.x, endpoint.y, endpoint.z, new Vector3d());
				var goal = inverse.transformPosition(target.x, target.y, target.z, new Vector3d());
				var delta = best.get(name);
				var scale = delta.scale();
				local.mul(scale.x, scale.y, scale.z);
				goal.mul(scale.x, scale.y, scale.z);
				if (local.lengthSquared() < 1.0e-12 || goal.lengthSquared() < 1.0e-12) continue;
				var correction = new Quaterniond().rotationTo(local, goal);
				var bind = skeleton.bones().get(name).rotation();
				var current = bind.add(best.rotationAngles(name));
				var euler = new Quaterniond().rotationZYX(current.z, current.y, current.x)
						.mul(correction).getEulerAnglesZYX(new Vector3d());
				var offset = new Vec3(euler.x, euler.y, euler.z).subtract(bind);
				angles.put(name, offset);
				transforms.put(name, new LcTransform(delta.position(), delta.rotation().rotationZYX(
						(float) offset.z, (float) offset.y, (float) offset.x), scale));
				correction.transform(local).div(scale.x, scale.y, scale.z);
				joint.transformPosition(local);
				endpoint = new Vec3(local.x, local.y, local.z);
			}
			var next = new LcSkeletalPose(transforms, angles);
			endpoint = tip(next, root);
			double distance = endpoint.distanceToSqr(target);
			if (!(distance < error)) {
				if (iteration != 0) break;
				endpoint = tip(best, root);
				continue;
			}
			best = next;
			error = distance;
		}
		return best;
	}

	public static boolean touches(Vec3 from, Vec3 to, AABB bounds, double width) {
		if (!Double.isFinite(width) || width <= 0) throw new IllegalArgumentException("Invalid width");
		var expanded = bounds.inflate(width / 2);
		return expanded.contains(from) || expanded.contains(to) || expanded.clip(from, to).isPresent();
	}
}
