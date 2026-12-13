package org.unitego.seedoflight.api.client.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.NullMarked;

@NullMarked
public class RectangleHudRenderer extends BasicHudRenderer {
	private int topColor = -1, bottomColor = -1;

	public void setColor(int color) {
		setColors(color, color);
	}

	public void setColors(int top, int bottom) {
		topColor = top;
		bottomColor = bottom;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
		if (width <= 0 || height <= 0) {
			return;
		}
		var pose = graphics.pose();
		pose.pushMatrix();
		try {
			pose.translate(x, y).scale(width, height);
			graphics.fillGradient(0, 0, 1, 1, topColor, bottomColor);
		} finally {
			pose.popMatrix();
		}
	}
}
