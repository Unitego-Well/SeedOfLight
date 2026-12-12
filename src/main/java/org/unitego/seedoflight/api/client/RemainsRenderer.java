package org.unitego.seedoflight.api.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.combat.Remains;

@EventBusSubscriber(modid = SeedOfLight.ID, value = Dist.CLIENT)
public final class RemainsRenderer extends EntityRenderer<Remains, RemainsRenderer.State> {
	@SubscribeEvent
	public static void register(EntityRenderersEvent.RegisterRenderers event) {
		if (SeedOfLight.STANDALONE) event.registerEntityRenderer(Remains.TYPE.get(), RemainsRenderer::new);
	}

	private RemainsRenderer(EntityRendererProvider.Context context) { super(context); }
	@Override public State createRenderState() { return new State(); }

	@Override
	@SuppressWarnings("unchecked")
	public void extractRenderState(Remains entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		var mob = entity.visual();
		state.renderer = null;
		state.visual = null;
		if (mob == null) return;
		mob.absSnapTo(entity.getX(), entity.getY(), entity.getZ(), 0, 0);
		state.yaw = entity.getYRot(partialTick);
		state.renderer = (EntityRenderer<Entity, EntityRenderState>) entityRenderDispatcher.getRenderer(mob);
		state.visual = state.renderer.createRenderState(mob, 0);
		state.visual.nameTag = null;
		state.visual.lightCoords = state.lightCoords;
		if (state.visual instanceof LivingEntityRenderState living) {
			living.bodyRot = 0;
			living.deathTime = 0;
			living.hasRedOverlay = false;
		}
	}

	@Override
	public void submit(State state, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poses, collector, camera);
		if (state.renderer == null || state.isInvisible) return;
		poses.pushPose();
		try {
			poses.mulPose(Axis.YP.rotationDegrees(state.yaw));
			poses.mulPose(Axis.XP.rotationDegrees(-90));
			poses.translate(0, -state.visual.boundingBoxHeight / 2, 0);
			state.renderer.submit(state.visual, poses, collector, camera);
		} finally {
			poses.popPose();
		}
	}

	static final class State extends EntityRenderState {
		private EntityRenderer<Entity, EntityRenderState> renderer;
		private EntityRenderState visual;
		private float yaw;
	}
}
