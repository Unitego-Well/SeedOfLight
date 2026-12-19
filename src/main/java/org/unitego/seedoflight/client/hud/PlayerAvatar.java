package org.unitego.seedoflight.client.hud;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.client.hud.BasicHudRenderer;
import org.unitego.seedoflight.api.combat.CombatResources;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;

final class PlayerAvatar extends BasicHudRenderer {
	private static final float OUTER_SIZE = 23.6F;
	private static final float FACE_SIZE = OUTER_SIZE / 1.1F;
	private static final float INSET = (OUTER_SIZE - FACE_SIZE) / 2;
	private @Nullable LocalPlayer player;
	private float grayHeight;

	PlayerAvatar() {
		setSize(OUTER_SIZE, OUTER_SIZE);
	}

	void prepare(LocalPlayer player) {
		this.player = player;
		float fraction = CombatResources.fraction(player, Resource.SOUL);
		grayHeight = OUTER_SIZE * (1 - Math.clamp(fraction, 0, 1));
	}

	void clear() {
		player = null;
		grayHeight = 0;
	}

	float cutoff(float top) {
		return top + grayHeight;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
		if (player == null) return;
		var skin = player.getSkin().body().texturePath();
		float cutoff = cutoff(y);
		drawLayer(graphics, skin, x + INSET, y + INSET, FACE_SIZE, 8, cutoff);
		drawLayer(graphics, skin, x, y, OUTER_SIZE, 40, cutoff);
	}

	// 两层皮肤共用同一条屏幕分界线，先裁剪，再用姿态矩阵放大原始 8×8 区域。
	private static void drawLayer(GuiGraphicsExtractor graphics, Identifier skin, float x, float y,
	                              float size, int u, float cutoff) {
		int top = (int) Math.floor(y);
		int bottom = (int) Math.ceil(y + size);
		int boundary = Math.round(cutoff);
		if (cutoff > y) {
			drawPart(graphics, Grayscale.PIPELINE, skin, x, y, size, u, top, Math.min(boundary, bottom));
		}
		if (cutoff < y + size) {
			drawPart(graphics, RenderPipelines.GUI_TEXTURED, skin, x, y, size, u, Math.max(boundary, top), bottom);
		}
	}

	private static void drawPart(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier skin,
	                             float x, float y, float size, int u, int top, int bottom) {
		if (top >= bottom) return;
		var pose = graphics.pose();
		graphics.enableScissor((int) Math.floor(x), top, (int) Math.ceil(x + size), bottom);
		pose.pushMatrix();
		try {
			pose.translate(x, y).scale(size / 8, size / 8);
			graphics.blit(pipeline, skin, 0, 0, u, 8, 8, 8, 64, 64);
		} finally {
			pose.popMatrix();
			graphics.disableScissor();
		}
	}

	private static final class Grayscale {
		private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
				.withLocation(Identifier.fromNamespaceAndPath("lobecorp", "pipeline/avatar_grayscale"))
				.withFragmentShader(Identifier.fromNamespaceAndPath("lobecorp", "core/avatar_grayscale")).build();
	}
}
