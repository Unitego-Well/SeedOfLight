package org.unitego.seedoflight.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.MapItem;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderHandEvent;

public final class FirstPersonHands {
	private final Renderer wide;
	private final Renderer slim;

	public FirstPersonHands(EntityRendererProvider.Context context) {
		wide = new Renderer(context, false);
		slim = new Renderer(context, true);
	}

	public void submit(RenderHandEvent event, LocalPlayer player) {
		var game = Minecraft.getInstance();
		if (event.isCanceled() || player != game.getCameraEntity() || !game.options.getCameraType().isFirstPerson()
				|| player.isScoping() || player.isSpectator() || event.getItemStack().getItem() instanceof MapItem) return;
		var renderer = player.getSkin().model() == PlayerModelType.SLIM ? slim : wide;
		var state = renderer.createRenderState(player, event.getPartialTick());
		var frame = state.getRenderData(PlayerPoses.FRAME);
		if (frame == null || frame.arm() != state.mainArm) return;
		var arm = event.getHand() == InteractionHand.MAIN_HAND ? state.mainArm : state.mainArm.getOpposite();
		renderer.submitHand(player, state, arm, event.getPoseStack(), event.getSubmitNodeCollector(), event.getPackedLight());
		event.setCanceled(true);
	}

	private static final class Renderer extends AvatarRenderer<AbstractClientPlayer> {
		private final Hands hands = new Hands(this);

		private Renderer(EntityRendererProvider.Context context, boolean slim) {
			super(context, slim);
			layers.clear();
		}

		private void submitHand(LocalPlayer player, AvatarRenderState state, HumanoidArm arm, PoseStack poses,
		                        SubmitNodeCollector collector, int light) {
			model.setupAnim(state);
			var camera = Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
			var offset = getRenderOffset(state);
			poses.pushPose();
			try {
				poses.mulPose(camera.viewRotationMatrix);
				poses.translate(state.x - camera.pos.x + offset.x, state.y - camera.pos.y + offset.y, state.z - camera.pos.z + offset.z);
				poses.scale(state.scale, state.scale, state.scale);
				setupRotations(state, poses, state.bodyRot, state.scale);
				poses.scale(-1, -1, 1);
				scale(state, poses);
				poses.translate(0, EntityModel.MODEL_Y_OFFSET, 0);
				if (!state.isInvisible) submitArm(player, state, arm, poses, collector, light);
				hands.submitHand(state, arm, poses, collector, light);
			} finally {
				poses.popPose();
			}
		}

		private void submitArm(LocalPlayer player, AvatarRenderState state, HumanoidArm arm, PoseStack poses,
		                       SubmitNodeCollector collector, int light) {
			poses.pushPose();
			try {
				model.root().translateAndRotate(poses);
				if (!ClientHooks.renderSpecificFirstPersonArm(poses, collector, light, player, arm)) {
					collector.submitModelPart(model.getArm(arm), poses, model.renderType(getTextureLocation(state)),
							light, OverlayTexture.NO_OVERLAY, null);
				}
			} finally {
				poses.popPose();
			}
		}
	}

	private static final class Hands extends ItemInHandLayer<AvatarRenderState, PlayerModel> {
		private Hands(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

		private void submitHand(AvatarRenderState state, HumanoidArm arm, PoseStack poses, SubmitNodeCollector collector, int light) {
			boolean right = arm == HumanoidArm.RIGHT;
			submitArmWithItem(state, right ? state.rightHandItemState : state.leftHandItemState,
					right ? state.rightHandItemStack : state.leftHandItemStack, arm, poses, collector, light);
		}
	}
}
