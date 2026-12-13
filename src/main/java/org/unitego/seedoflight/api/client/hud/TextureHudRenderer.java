package org.unitego.seedoflight.api.client.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NullMarked;

/// 图集 ID 与完整原始纹理路径明确区分；精灵默认保留缩放元数据。
@NullMarked
public class TextureHudRenderer extends BasicHudRenderer {
	private final Type type;
	private Identifier texture;
	private int color = -1;
	private float alpha = 1;
	private boolean region;
	private float textureWidth = 1, textureHeight = 1, sourceWidth = 1, sourceHeight = 1;
	private int u, v;

	protected TextureHudRenderer(Identifier texture, Type type) {
		this.texture = texture;
		this.type = type;
	}

	public static TextureHudRenderer sprite(Identifier id) {
		return new TextureHudRenderer(id, Type.SPRITE);
	}

	public static TextureHudRenderer texture(Identifier path) {
		return new TextureHudRenderer(path, Type.TEXTURE);
	}

	public Identifier getTexture() {
		return texture;
	}

	public void setTexture(Identifier texture) {
		this.texture = texture;
	}

	public void setColor(int color) {
		this.color = color;
	}

	public float getAlpha() {
		return alpha;
	}

	public void setAlpha(float alpha) {
		this.alpha = Float.isFinite(alpha) ? Math.clamp(alpha, 0, 1) : 0;
	}

	public void setRegion(float textureWidth, float textureHeight, int u, int v, float sourceWidth, float sourceHeight) {
		if (!(textureWidth > 0 && textureHeight > 0 && sourceWidth > 0 && sourceHeight > 0)
				|| !Float.isFinite(textureWidth + textureHeight + sourceWidth + sourceHeight)) {
			throw new IllegalArgumentException("Invalid texture region");
		}
		this.textureWidth = textureWidth;
		this.textureHeight = textureHeight;
		this.u = u;
		this.v = v;
		this.sourceWidth = sourceWidth;
		this.sourceHeight = sourceHeight;
		region = true;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
		if (alpha <= 0 || width <= 0 || height <= 0) {
			return;
		}
		int tint = Math.round((color >>> 24) * alpha) << 24 | color & 0xFFFFFF;
		int pixelsWide = Math.max(1, Math.round(region ? sourceWidth : width));
		int pixelsHigh = Math.max(1, Math.round(region ? sourceHeight : height));
		var pose = graphics.pose();
		pose.pushMatrix();
		try {
			pose.translate(x, y).scale(width / pixelsWide, height / pixelsHigh);
			if (type == Type.TEXTURE) {
				graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, u, v, pixelsWide, pixelsHigh,
						region ? Math.max(1, Math.round(textureWidth)) : pixelsWide,
						region ? Math.max(1, Math.round(textureHeight)) : pixelsHigh, tint);
			} else if (region) {
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, texture, Math.max(1, Math.round(textureWidth)),
						Math.max(1, Math.round(textureHeight)), u, v, 0, 0, pixelsWide, pixelsHigh, tint);
			} else {
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, texture, 0, 0, pixelsWide, pixelsHigh, tint);
			}
		} finally {
			pose.popMatrix();
		}
	}

	public enum Type {SPRITE, TEXTURE}
}
