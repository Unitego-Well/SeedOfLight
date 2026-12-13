package org.unitego.seedoflight.api.client.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HudLayoutTest {
	private static final class Probe extends BasicHudRenderer {
		int layouts;
		float left;
		float drawnWidth;

		@Override public void layout() { layouts++; }
		@Override protected void renderContent(GuiGraphicsExtractor graphics, float horizontal, float vertical, float width, float height) {
			left = horizontal;
			drawnWidth = width;
		}
	}

	@Test void nestedLayoutRunsOnceAndAlignsOnlyFinalEdges() {
		var parent = new ContainerHudRenderer();
		parent.setPixelAlignment(PixelAlignment.ROUND);
		parent.setPosition(0.3F, 0);
		var group = new ContainerHudRenderer();
		group.setPosition(0.3F, 0);
		group.setAutoSize(true);
		group.setLayout(ContainerHudRenderer.Layout.HORIZONTAL);
		group.setGap(2);
		var first = new Probe();
		var hidden = new Probe();
		var last = new Probe();
		first.setSize(3.5F, 1);
		last.setSize(2, 1);
		hidden.setVisible(false);
		parent.add(group);
		group.add(parent);
		assertNull(parent.getParent());
		group.add(first);
		group.add(hidden);
		group.add(last);
		parent.render(null);
		assertEquals(1, first.layouts);
		assertEquals(0, hidden.layouts);
		assertEquals(1, last.layouts);
		assertEquals(7.5F, group.getWidth());
		assertEquals(1, first.left);
		assertEquals(3, first.drawnWidth);
		assertEquals(6, last.left);
		group.clearChildren();
		assertNull(first.getParent());
	}

	@Test void invalidTextureDimensionsNeverReachTheRenderer() {
		var renderer = TextureHudRenderer.sprite(Identifier.parse("test:panel"));
		assertThrows(IllegalArgumentException.class, () -> renderer.setRegion(0, 8, 0, 0, 4, 4));
		assertThrows(IllegalArgumentException.class, () -> renderer.setRegion(8, 8, 0, 0, Float.NaN, 4));
		renderer.setAlpha(Float.NaN);
		assertEquals(0, renderer.getAlpha());
	}
}
