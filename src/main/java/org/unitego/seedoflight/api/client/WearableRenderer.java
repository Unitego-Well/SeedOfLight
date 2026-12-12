package org.unitego.seedoflight.api.client;

import com.geckolib.animatable.GeoItem;
import com.geckolib.constant.DataTickets;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoArmorRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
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
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.ICurioRenderer;

import java.util.List;

public final class WearableRenderer<Wearable extends Item & GeoItem> extends GeoArmorRenderer<Wearable, HumanoidRenderState> implements ICurioRenderer {
	private final Wearable item;
	private final List<EquipmentSlot> slots;

	public WearableRenderer(Wearable item, Identifier model, List<EquipmentSlot> slots) {
		super(new GeoModel<Wearable>() {
			private final Identifier texture = model.withPath("geckolib/textures/" + model.getPath() + ".png");
			@Override public Identifier getModelResource(GeoRenderState state) { return model; }
			@Override public Identifier getTextureResource(GeoRenderState state) { return texture; }
			@Override public Identifier getAnimationResource(Wearable wearable) { return model; }
		});
		this.item = item;
		this.slots = List.copyOf(slots);
	}

	@Override
	public <State extends LivingEntityRenderState, Model extends EntityModel<? super State>> void render(
			ItemStack stack, SlotContext context, PoseStack poses, SubmitNodeCollector collector, int light,
			State state, RenderLayerParent<State, Model> parent, EntityRendererProvider.Context renderer, float yaw, float pitch) {
		if (!stack.is(item) || !(parent.getModel() instanceof HumanoidModel<?> model)) return;
		float partial = Math.clamp(state.ageInTicks - context.entity().tickCount, 0, 1);
		var camera = Minecraft.getInstance().gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
		var root = model.root().storePose();
		poses.pushPose();
		try {
			poses.translate(root.x() / 16, root.y() / 16, root.z() / 16);
			poses.mulPose(new Quaternionf().rotationZYX(root.zRot(), root.yRot(), root.xRot()));
			poses.scale(root.xScale(), root.yScale(), root.zScale());
			for (var slot : slots) {
				var visual = new HumanoidRenderState();
				visual.ageInTicks = state.ageInTicks;
				fillRenderState(item, new RenderData(stack, slot, context.entity(), model), visual, partial);
				((GeoRenderState) visual).addGeckolibData(DataTickets.PACKED_LIGHT, light);
				performRenderPass(visual, poses, collector, camera, List.of());
			}
		} finally {
			poses.popPose();
		}
	}
}
