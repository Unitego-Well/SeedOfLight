package org.unitego.seedoflight.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.unitego.seedoflight.api.animation.PlayerClips.Frame;

public final class PlayerPoses {
	public static final ContextKey<Frame> FRAME = new ContextKey<>(Identifier.parse("seed_of_light:player_motion"));

	private PlayerPoses() {}

	public static void apply(AvatarRenderState state, PlayerModel model) {
		var frame = state.getRenderData(FRAME);
		if (frame == null) return;
		apply(frame, "body", model.body);
		apply(frame, "head", model.head);
		apply(frame, "right_arm", model.rightArm);
		apply(frame, "left_arm", model.leftArm);
		apply(frame, "right_leg", model.rightLeg);
		apply(frame, "left_leg", model.leftLeg);
	}

	private static void apply(Frame frame, String bone, ModelPart part) {
		var pose = frame.pose();
		var delta = pose.bones().get(bone);
		if (delta == null) return;
		var bind = part.getInitialPose();
		var angles = pose.rotationAngles(bone);
		part.x = bind.x() + (float) delta.position().x * 16;
		part.y = bind.y() - (float) delta.position().y * 16;
		part.z = bind.z() - (float) delta.position().z * 16;
		part.xRot = bind.xRot() + (float) angles.x;
		part.yRot = bind.yRot() - (float) angles.y;
		part.zRot = bind.zRot() - (float) angles.z;
		part.xScale = bind.xScale() * (float) delta.scale().x;
		part.yScale = bind.yScale() * (float) delta.scale().y;
		part.zScale = bind.zScale() * (float) delta.scale().z;
	}

	public static void grip(AvatarRenderState state, HumanoidArm arm, PoseStack poses) {
		var frame = state.getRenderData(FRAME);
		if (frame != null && frame.arm() == arm) poses.mulPose(new Matrix4f(frame.grip().matrix()));
	}
}
