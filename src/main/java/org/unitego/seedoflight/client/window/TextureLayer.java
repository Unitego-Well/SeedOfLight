package org.unitego.seedoflight.client.window;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.unitego.seedoflight.api.client.window.SubWindow;
import org.unitego.seedoflight.api.client.window.SubWindowLayer;
import org.unitego.seedoflight.api.client.window.SubWindowRenderContext;
import org.unitego.seedoflight.api.client.window.SubWindowRenderer;
import org.unitego.seedoflight.api.client.window.WindowRect;

import java.util.Objects;

final class TextureLayer implements SubWindowLayer {
	private final SubWindowRenderer callback;
	SubWindow owner;
	private TextureTarget texture;
	private WindowRect area;
	private boolean drawing;

	TextureLayer(SubWindowRenderer callback) {
		this.callback = Objects.requireNonNull(callback);
	}

	@Override
	public WindowRect prepare(SubWindowRenderContext.Frame frame, WindowRect game, WindowRect canvas) {
		area = canvas;
		if (texture == null) {
			texture = new TextureTarget("Seed of Light window layer", area.width(), area.height(), true);
		} else if (texture.width != area.width() || texture.height != area.height()) {
			texture.resize(area.width(), area.height());
		}
		var previousColor = RenderSystem.outputColorTextureOverride;
		var previousDepth = RenderSystem.outputDepthTextureOverride;
		drawing = true;
		try {
			var context = new SubWindowRenderContext(texture, owner.options(), frame);
			context.clear(owner.options().transparent() ? 0 : 0xff000000);
			RenderSystem.outputColorTextureOverride = texture.getColorTextureView();
			RenderSystem.outputDepthTextureOverride = texture.getDepthTextureView();
			callback.render(context);
		} finally {
			drawing = false;
			RenderSystem.outputColorTextureOverride = previousColor;
			RenderSystem.outputDepthTextureOverride = previousDepth;
			if (!owner.isVisible()) release();
		}
		return area.outside(game);
	}

	@Override
	public void draw(RenderTarget target, WindowRect viewport, boolean overflow) {
		if (viewport.intersect(area).empty()) return;
		double scaleX = (double) target.width / viewport.width();
		double scaleY = (double) target.height / viewport.height();
		CompositeSurface.present(target, texture, new WindowRect((int) Math.round((area.left() - viewport.left()) * scaleX),
				(int) Math.round((area.top() - viewport.top()) * scaleY), Math.max(1, (int) Math.round(area.width() * scaleX)),
				Math.max(1, (int) Math.round(area.height() * scaleY))));
	}

	void release() {
		if (!drawing && texture != null) {
			texture.destroyBuffers();
			texture = null;
		}
	}
}
