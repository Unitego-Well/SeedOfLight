package org.unitego.seedoflight.api.client;

import com.geckolib.animatable.GeoItem;
import com.geckolib.constant.DataTickets;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoArmorRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.RenderPassInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.unitego.seedoflight.api.animation.pose.LcSkeletalPose;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.ICurioRenderer;

import java.util.ArrayList;
import java.util.List;

public final class WearableRenderer<Wearable extends Item & GeoItem> extends GeoArmorRenderer<Wearable, HumanoidRenderState> implements ICurioRenderer {
	private record Bone(String name, PartPose pose, boolean visible, float translateX, float translateY, float translateZ) {}
	@FunctionalInterface
	public interface Animation {
		LcSkeletalPose sample(ItemStack stack, SlotContext context, float partialTick);
	}
	private record Pose(List<Bone> bones, LcSkeletalPose animation) {}
	private static final DataTicket<Pose> POSE = DataTicket.create("seed_of_light:equipment_pose", Pose.class);
	private final Wearable item;
	private final List<EquipmentSlot> slots;
	private final Animation animation;

	public WearableRenderer(Wearable item, Identifier model, List<EquipmentSlot> slots) {
		this(item, model, slots, null);
	}

	public WearableRenderer(Wearable item, Identifier model, List<EquipmentSlot> slots, Animation animation) {
		super(new GeoModel<Wearable>() {
			private final Identifier texture = model.withPath("geckolib/textures/" + model.getPath() + ".png");
			@Override public Identifier getModelResource(GeoRenderState state) { return model; }
			@Override public Identifier getTextureResource(GeoRenderState state) { return texture; }
			@Override public Identifier getAnimationResource(Wearable wearable) { return model; }
		});
		this.item = item;
		this.slots = List.copyOf(slots);
		this.animation = animation;
	}

	private Pose capture(HumanoidRenderState state, EquipmentSlot slot, HumanoidModel<?> model, LcSkeletalPose sampled) {
		var segments = getSegmentsForSlot(state, slot);
		var bones = new ArrayList<Bone>(segments.size());
		for (var segment : segments) {
			var part = segment.modelPartGetter.apply(model);
			var pose = part.storePose();
			var offset = segment.modelPartMatcher.apply(new Vector3f(pose.x(), pose.y(), pose.z()));
			bones.add(new Bone(getBoneNameForSegment(state, segment), pose, part.visible, offset.x, offset.y, offset.z));
		}
		return new Pose(List.copyOf(bones), sampled);
	}

	@SuppressWarnings("rawtypes")
	@Override public void adjustModelBonesForRender(RenderPassInfo pass, BoneSnapshots snapshots) {
		var captured = pass.renderState().getGeckolibData(POSE);
		if (captured == null) return;
		if (captured.animation() != null) captured.animation().bones().forEach((name, transform) ->
				snapshots.get(name).ifPresent(snapshot -> {
					var position = transform.position();
					var angles = captured.animation().rotationAngles(name);
					var scale = transform.scale();
					snapshot.setTranslation((float) position.x * 16, (float) position.y * 16, (float) -position.z * 16);
					snapshot.setRotation((float) -angles.x, (float) angles.y, (float) -angles.z);
					snapshot.setScale((float) scale.x, (float) scale.y, (float) scale.z);
				}));
		for (var bone : captured.bones()) {
			snapshots.get(bone.name()).ifPresent(snapshot -> {
				var pose = bone.pose();
				snapshot.setRotX(-pose.xRot()).setRotY(-pose.yRot()).setRotZ(pose.zRot())
						.setTranslateX(bone.translateX()).setTranslateY(bone.translateY()).setTranslateZ(bone.translateZ())
						.setScaleX(pose.xScale()).setScaleY(pose.yScale()).setScaleZ(pose.zScale())
						.skipRender(!bone.visible()).skipChildrenRender(!bone.visible());
			});
		}
	}

	@Override
	public <State extends LivingEntityRenderState, Model extends EntityModel<? super State>> void render(
			ItemStack stack, SlotContext context, PoseStack poses, SubmitNodeCollector collector, int light,
			State state, RenderLayerParent<State, Model> parent, EntityRendererProvider.Context renderer, float yaw, float pitch) {
		if (!stack.is(item) || !(parent.getModel() instanceof HumanoidModel<?> model)) return;
		float partial = Math.clamp(state.ageInTicks - context.entity().tickCount, 0, 1);
		var camera = Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
		var root = model.root().storePose();
		var sampled = animation == null ? null : animation.sample(stack, context, partial);
		poses.pushPose();
		try {
			poses.translate(root.x() / 16, root.y() / 16, root.z() / 16);
			poses.mulPose(new Quaternionf().rotationZYX(root.zRot(), root.yRot(), root.xRot()));
			poses.scale(root.xScale(), root.yScale(), root.zScale());
			for (var slot : slots) {
				var visual = new HumanoidRenderState();
				visual.ageInTicks = state.ageInTicks;
				fillRenderState(item, new RenderData(stack, slot, context.entity(), model), visual, partial);
				((GeoRenderState) visual).addGeckolibData(POSE, capture(visual, slot, model, sampled));
				((GeoRenderState) visual).addGeckolibData(DataTickets.PACKED_LIGHT, light);
				performRenderPass(visual, poses, collector, camera, List.of());
			}
		} finally {
			poses.popPose();
		}
	}
}
