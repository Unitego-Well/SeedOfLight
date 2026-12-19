package org.unitego.seedoflight.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.animation.PlayerClips.Frame;

import java.util.function.Function;

public final class FirstPersonHands {
	private final Renderer wide;
	private final Renderer slim;

	public FirstPersonHands(EntityRendererProvider.Context context) {
		wide = new Renderer(context, false);
		slim = new Renderer(context, true);
	}

	public void addLayer(Function<RenderLayerParent<AvatarRenderState, PlayerModel>,
			RenderLayer<AvatarRenderState, PlayerModel>> factory) {
		wide.addLayer(factory.apply(wide));
		slim.addLayer(factory.apply(slim));
	}

	public void submit(RenderHandEvent event, LocalPlayer player) {
		var game = Minecraft.getInstance();
		if (!SeedOfLight.STANDALONE || event.isCanceled() || player != game.getCameraEntity()
				|| !game.options.getCameraType().isFirstPerson() || !Pass.enabled(player)) return;
		var renderer = player.getSkin().model() == PlayerModelType.SLIM ? slim : wide;
		var state = renderer.createRenderState(player, event.getPartialTick());
		var pass = Pass.select(player, event.getHand(), state.mainArm, state.getRenderData(PlayerPoses.FRAME), renderer.hasLayers());
		if (pass == null) return;
		renderer.submit(player, state, pass, event.getPoseStack(), event.getSubmitNodeCollector(), event.getPackedLight());
		if (pass.arm() != null) event.setCanceled(true);
	}

	// 原版逐手派发事件。弓弩只派发一手时，图层随该手提交，动作仍需要完整双臂。
	record Pass(HumanoidArm arm, boolean both, boolean layers) {
		static boolean enabled(Player player) {
			return !player.isScoping() && !player.isSpectator();
		}

		static Pass select(Player player, InteractionHand hand, HumanoidArm mainArm, Frame frame, boolean hasLayers) {
			var only = singleHand(player);
			if (only != null && hand != only) return null;
			boolean layers = hasLayers && !player.isInvisible() && (hand == InteractionHand.MAIN_HAND || only != null);
			if (frame == null) return layers ? new Pass(null, false, true) : null;
			// 动作来源只控制对应手的握持修正，双臂都使用同一份姿态。
			var arm = hand == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite();
			return new Pass(arm, only != null, layers);
		}

		private static InteractionHand singleHand(Player player) {
			var crossbow = player.getMainHandItem();
			if (player.isUsingItem()) {
				var used = player.getUseItem();
				if (used.is(Items.BOW) || used.is(Items.CROSSBOW)) return player.getUsedItemHand();
				if (player.getUsedItemHand() != InteractionHand.MAIN_HAND) return null;
				crossbow = player.getOffhandItem();
			}
			return crossbow.is(Items.CROSSBOW) && CrossbowItem.isCharged(crossbow) ? InteractionHand.MAIN_HAND : null;
		}
	}

	private static final class Renderer extends AvatarRenderer<AbstractClientPlayer> {
		private final Hands hands = new Hands(this);

		private Renderer(EntityRendererProvider.Context context, boolean slim) {
			super(context, slim);
			layers.clear();
		}

		private boolean hasLayers() { return !layers.isEmpty(); }

		private void submit(LocalPlayer player, AvatarRenderState state, Pass pass, PoseStack poses,
		                    SubmitNodeCollector collector, int light) {
			model.setupAnim(state);
			var camera = Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
			var offset = getRenderOffset(state);
			poses.pushPose();
			try {
				// RenderHandEvent 位于原版屏幕持物延迟旋转之后，身体锚点需要进入该旋转之前的空间。
				float partial = state.partialTick;
				float yaw = Mth.lerp(partial, player.yBobO, player.yBob);
				float pitch = Mth.lerp(partial, player.xBobO, player.xBob);
				poses.mulPose(Axis.YP.rotationDegrees((yaw - player.getViewYRot(partial)) * 0.1F));
				poses.mulPose(Axis.XP.rotationDegrees((pitch - player.getViewXRot(partial)) * 0.1F));
				poses.mulPose(camera.viewRotationMatrix);
				poses.translate(state.x - camera.pos.x + offset.x, state.y - camera.pos.y + offset.y, state.z - camera.pos.z + offset.z);
				poses.scale(state.scale, state.scale, state.scale);
				setupRotations(state, poses, state.bodyRot, state.scale);
				poses.scale(-1, -1, 1);
				scale(state, poses);
				poses.translate(0, EntityModel.MODEL_Y_OFFSET, 0);
				if (pass.layers()) {
					for (var layer : layers) layer.submit(poses, collector, light, state, state.yRot, state.xRot);
				}
				if (pass.arm() != null) {
					submitHand(player, state, pass.arm(), poses, collector, light);
					if (pass.both()) submitHand(player, state, pass.arm().getOpposite(), poses, collector, light);
				}
			} finally {
				poses.popPose();
			}
		}

		private void submitHand(LocalPlayer player, AvatarRenderState state, HumanoidArm arm, PoseStack poses,
		                        SubmitNodeCollector collector, int light) {
			if (!state.isInvisible) submitArm(player, state, arm, poses, collector, light);
			hands.submitHand(state, arm, poses, collector, light);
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

	static final class MapGrip {
		private static final Matrix4fc LEFT = transform(-1);
		private static final Matrix4fc RIGHT = transform(1);

		static Matrix4fc forItem(ItemStack stack, HumanoidArm arm) {
			if (!(stack.getItem() instanceof MapItem)) return null;
			return arm == HumanoidArm.LEFT ? LEFT : RIGHT;
		}

		// 原版成人手掌握点之后接 renderMap 的 128 像素局部坐标。
		private static Matrix4fc transform(int side) {
			return new Matrix4f().rotationX(-Mth.HALF_PI).rotateY(Mth.PI)
					.translate(side / 16F, 2 / 16F, -10 / 16F)
					.rotateY(Mth.PI).rotateZ(Mth.PI).scale(0.38F)
					.translate(-0.5F, -0.5F, 0).scale(1 / 128F);
		}
	}

	private static final class Hands extends ItemInHandLayer<AvatarRenderState, PlayerModel> {
		private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("textures/map/map_background.png");
		private static final Identifier CHECKERBOARD = Identifier.withDefaultNamespace("textures/map/map_background_checkerboard.png");

		private Hands(RenderLayerParent<AvatarRenderState, PlayerModel> parent) { super(parent); }

		private void submitHand(AvatarRenderState state, HumanoidArm arm, PoseStack poses, SubmitNodeCollector collector, int light) {
			var stack = state.getUseItemStackForArm(arm);
			var mapGrip = MapGrip.forItem(stack, arm);
			if (mapGrip == null) {
				var item = arm == HumanoidArm.RIGHT ? state.rightHandItemState : state.leftHandItemState;
				submitArmWithItem(state, item, stack, arm, poses, collector, light);
				return;
			}
			poses.pushPose();
			try {
				getParentModel().translateToHand(state, arm, poses);
				poses.mulPose(mapGrip);
				submitMap(stack, poses, collector, light);
			} finally {
				poses.popPose();
			}
		}

		private static void submitMap(ItemStack stack, PoseStack poses, SubmitNodeCollector collector, int light) {
			var game = Minecraft.getInstance();
			var data = MapItem.getSavedData(stack, game.level);
			collector.submitCustomGeometry(poses, RenderTypes.text(data == null ? BACKGROUND : CHECKERBOARD), (pose, buffer) -> {
				buffer.addVertex(pose, -7, 135, 0).setColor(-1).setUv(0, 1).setLight(light);
				buffer.addVertex(pose, 135, 135, 0).setColor(-1).setUv(1, 1).setLight(light);
				buffer.addVertex(pose, 135, -7, 0).setColor(-1).setUv(1, 0).setLight(light);
				buffer.addVertex(pose, -7, -7, 0).setColor(-1).setUv(0, 0).setLight(light);
			});
			if (data == null) return;
			var map = new MapRenderState();
			game.getMapRenderer().extractRenderState(stack.get(DataComponents.MAP_ID), data, map);
			game.getMapRenderer().render(map, poses, collector, false, light);
		}
	}
}
