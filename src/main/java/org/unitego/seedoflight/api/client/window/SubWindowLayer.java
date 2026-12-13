package org.unitego.seedoflight.api.client.window;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.unitego.seedoflight.api.client.window.SubWindowRenderContext.Frame;

public interface SubWindowLayer {
	WindowRect prepare(Frame frame, WindowRect game, WindowRect canvas);

	void draw(RenderTarget target, WindowRect viewport, boolean overflow);

	default boolean extendToWorkArea() { return false; }

	default boolean changed() { return true; }
}
