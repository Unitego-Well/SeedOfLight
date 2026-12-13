package org.unitego.seedoflight.client.window;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.client.window.SubWindow;
import org.unitego.seedoflight.api.client.window.SubWindowLayer;
import org.unitego.seedoflight.api.client.window.SubWindowOptions;
import org.unitego.seedoflight.api.client.window.SubWindowRenderContext.Frame;
import org.unitego.seedoflight.api.client.window.WindowRect;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubWindowFollowTest {
	private static final WindowRect MAIN = new WindowRect(-1100, 100, 800, 480);
	private static final WindowRect WORK = new WindowRect(-1280, 0, 1280, 700);
	private static final SubWindowOptions AREA = SubWindowOptions.gui(-100, -60, 600, 360);

	private static WindowLayout layout(WindowRect work, boolean fullscreen, boolean maximized) {
		return new WindowLayout(MAIN, 1200, 720, 3, true, true, fullscreen, maximized, work);
	}

	@Test
	void logoutClosesOldLayersWithoutDisablingTheNextWorld() {
		try (var system = mockStatic(RenderSystem.class, withSettings().mockMaker(MockMakers.INLINE))) {
			var old = SubWindow.layer(10, AREA, mock(SubWindowLayer.class));
			SubWindowManager.clear();
			assertEquals(SubWindow.Mode.CLOSED, old.mode());
			assertThrows(IllegalStateException.class, () -> old.setVisible(true));
			old.close();
			try (var fresh = SubWindow.layer(0, AREA, mock(SubWindowLayer.class))) {
				assertTrue(fresh.isVisible());
				assertEquals(SubWindow.Mode.SUSPENDED, fresh.mode());
			} finally {
				SubWindowManager.clear();
			}
		}
	}

	@Test
	void inactiveWindowSkipsCallbacksAndNonPassthroughLayersStayInGame() {
		var inactive = new WindowLayout(MAIN, 1200, 720, 3, false, true, false, false, WORK);
		var renderer = mock(SubWindowLayer.class);
		var frame = new Frame(1, System.nanoTime(), 0, 3);
		var options = new SubWindowOptions(SubWindowOptions.Space.GUI, -50, 0, 80, 80, true, true, false);
		var layer = new ManagedWindow(0, options, renderer);
		assertTrue(layer.prepare(inactive, frame, inactive.game(), true).empty());
		verifyNoInteractions(renderer);
		var active = layout(WORK, false, false);
		when(renderer.extendToWorkArea()).thenReturn(true);
		when(renderer.prepare(any(), any(), any())).thenReturn(new WindowRect(-30, 0, 80, 80));
		assertTrue(layer.prepare(active, frame, active.game(), true).empty());
		verify(renderer).prepare(frame, active.game(), active.game());
		assertEquals(SubWindow.Mode.COMPOSITE, layer.mode());
	}

	@Test
	void moveCallbackExistsInCurrentClient() throws ReflectiveOperationException {
		assertEquals(void.class, Window.class.getDeclaredMethod("onMove", long.class, int.class, int.class).getReturnType());
	}

	@Test
	void clipsNegativeOriginAndAllFourTaskbarEdges() {
		for (var work : List.of(WORK, new WindowRect(-1280, 72, 1280, 648),
				new WindowRect(-1180, 0, 1180, 720), new WindowRect(-1280, 0, 1100, 720))) {
			var display = layout(work, false, false);
			var canvas = display.canvas(AREA, true);
			assertTrue(canvas.contains(display.game()));
			assertFalse(canvas.equals(display.game()));
			var requested = display.desktopBounds(canvas);
			var padded = SharedOverlay.padded(requested, work);
			assertTrue(padded.contains(requested));
			assertTrue(work.contains(padded));
			assertEquals(display.game(), display.pixels(MAIN));
		}
	}

	@Test
	void freeLayerExtendsPastRequestedAreaButNeverPastWorkArea() {
		var display = layout(WORK, false, false);
		var renderer = mock(SubWindowLayer.class);
		var frame = new Frame(1, System.nanoTime(), 0, 3);
		var layer = new ManagedWindow(100, AREA, renderer);
		var game = display.game();
		var available = display.pixels(WORK);
		assertNotEquals(available, display.canvas(AREA, true));
		when(renderer.extendToWorkArea()).thenReturn(true);
		when(renderer.prepare(any(), any(), any())).thenReturn(new WindowRect(1500, 50, 500, 30));
		assertEquals(new WindowRect(1500, 50, available.right() - 1500, 30), layer.prepare(display, frame, game, true));
		verify(renderer).prepare(frame, game, available);
		assertTrue(layer.prepare(display, frame, game, false).empty());
		verify(renderer).prepare(frame, game, game);
		when(renderer.extendToWorkArea()).thenReturn(false);
		assertTrue(layer.prepare(display, frame, game, true).empty());
	}

	@Test
	void fullscreenMaximizedAndBorderlessUseOnlyGamePixels() {
		for (var display : List.of(layout(WORK, true, false), layout(WORK, false, true), layout(MAIN, false, false),
				layout(WindowRect.EMPTY, false, false))) {
			assertFalse(display.allowsOverflow());
			assertEquals(display.game(), display.canvas(AREA, true));
		}
	}

	@Test
	void onlyOutsidePortionsContributeToTheSharedBounds() {
		var game = new WindowRect(0, 0, 1280, 720);
		assertTrue(new WindowRect(10, 10, 120, 20).outside(game).empty());
		var left = new WindowRect(-30, 20, 100, 20).outside(game);
		var top = new WindowRect(10, -15, 20, 30).outside(game);
		assertEquals(new WindowRect(-30, 20, 30, 20), left);
		assertEquals(new WindowRect(10, -15, 20, 15), top);
		assertEquals(new WindowRect(-30, -15, 60, 55), left.union(top));
	}

	@Test
	void sameOrderIsStableAndNoOverflowDoesNotCreateANativeSurface() {
		var display = layout(WORK, false, false);
		var first = mock(SubWindowLayer.class);
		var second = mock(SubWindowLayer.class);
		var lower = mock(SubWindowLayer.class);
		for (var layer : List.of(first, second, lower)) when(layer.prepare(any(), any(), any())).thenReturn(WindowRect.EMPTY);
		var target = mock(RenderTarget.class);
		var frame = new Frame(1, System.nanoTime(), 0, 3);
		try (var system = mockStatic(RenderSystem.class, withSettings().mockMaker(MockMakers.INLINE));
		     var nativeWindows = mockStatic(NativeSurface.class, withSettings().mockMaker(MockMakers.INLINE))) {
			try (var firstWindow = SubWindow.layer(100, AREA, first);
			     var secondWindow = SubWindow.layer(100, AREA, second);
			     var bottomWindow = SubWindow.layer(-1, AREA, lower)) {
				SubWindowManager.render(display, frame, target);
				var order = inOrder(lower, first, second);
				order.verify(lower).draw(target, display.game(), false);
				order.verify(first).draw(target, display.game(), false);
				order.verify(second).draw(target, display.game(), false);
				assertEquals(SubWindow.Mode.COMPOSITE, firstWindow.mode());
				secondWindow.setVisible(false);
				bottomWindow.close();
				SubWindowManager.render(display, frame, target);
				verify(first, times(2)).draw(target, display.game(), false);
				verify(second).draw(target, display.game(), false);
				assertEquals(SubWindow.Mode.SUSPENDED, secondWindow.mode());
			}
			SubWindowManager.render(display, frame, target);
			nativeWindows.verifyNoInteractions();
		}
	}

	@Test
	void overflowMovesBeforeResizingAndNeverShrinksTheOtherAxisDuringGrowth() {
		var previous = new WindowRect(-1130, 280, 400, 128);
		var shifted = new WindowRect(-860, 262, 390, 124);
		var moved = SharedOverlay.fit(previous, shifted, SharedOverlay.padded(shifted, WORK), WORK);
		assertTrue(moved.contains(shifted));
		assertEquals(previous.width(), moved.width());
		assertEquals(previous.height(), moved.height());
		var wider = new WindowRect(-1010, 300, 540, 20);
		var grown = SharedOverlay.fit(previous, wider, SharedOverlay.padded(wider, WORK), WORK);
		assertTrue(grown.contains(wider));
		assertEquals(previous.height(), grown.height());
		assertEquals(previous.top(), grown.top());
		assertSame(grown, SharedOverlay.fit(grown, wider, SharedOverlay.padded(wider, WORK), WORK));
	}

	@Test
	void allocationFitsEveryRequestedRegionAndStaysInsideTheWorkArea() {
		var random = new Random(71);
		for (int index = 0; index < 10000; index++) {
			var previous = region(random);
			var requested = region(random);
			var result = SharedOverlay.fit(previous, requested, SharedOverlay.padded(requested, WORK), WORK);
			assertTrue(WORK.contains(result));
			assertTrue(result.contains(requested));
			if (previous.width() >= requested.width()) assertEquals(previous.width(), result.width());
			if (previous.height() >= requested.height()) assertEquals(previous.height(), result.height());
		}
	}

	private static WindowRect region(Random random) {
		int width = random.nextInt(1, WORK.width() + 1);
		int height = random.nextInt(1, WORK.height() + 1);
		return new WindowRect(WORK.left() + random.nextInt(WORK.width() - width + 1),
				WORK.top() + random.nextInt(WORK.height() - height + 1), width, height);
	}

	@Test
	void unchangedLayerReusesItsOverflowUntilItIsMovedOrHidden() {
		var display = layout(WORK, false, false);
		var renderer = mock(SubWindowLayer.class);
		var overflow = new WindowRect(-30, 10, 30, 20);
		when(renderer.prepare(any(), any(), any())).thenReturn(overflow);
		when(renderer.changed()).thenReturn(false);
		try (var system = mockStatic(RenderSystem.class, withSettings().mockMaker(MockMakers.INLINE));
		     var layer = new ManagedWindow(0, AREA, renderer)) {
			var frame = new Frame(1, System.nanoTime(), 0, 3);
			assertEquals(overflow, layer.prepare(display, frame, display.game(), true));
			assertTrue(layer.takeDirty());
			assertEquals(overflow, layer.prepare(display, frame, display.game(), true));
			assertFalse(layer.takeDirty());
			layer.move(-80, -50);
			layer.prepare(display, frame, display.game(), true);
			assertTrue(layer.takeDirty());
			layer.setVisible(false);
			assertTrue(layer.prepare(display, frame, display.game(), true).empty());
			assertTrue(layer.takeDirty());
			assertEquals(SubWindow.Mode.SUSPENDED, layer.mode());
		}
	}

	@Test
	void oneBrokenLayerDoesNotStopSiblingDrawing() {
		var display = layout(WORK, false, true);
		var broken = mock(SubWindowLayer.class);
		var sibling = mock(SubWindowLayer.class);
		var target = mock(RenderTarget.class);
		var frame = new Frame(1, System.nanoTime(), 0, 3);
		when(broken.prepare(any(), any(), any())).thenThrow(new IllegalStateException("intentional layer failure"));
		when(sibling.prepare(any(), any(), any())).thenReturn(WindowRect.EMPTY);
		try (var system = mockStatic(RenderSystem.class, withSettings().mockMaker(MockMakers.INLINE))) {
			try (var first = SubWindow.layer(0, AREA, broken); var second = SubWindow.layer(1, AREA, sibling)) {
				SubWindowManager.render(display, frame, target);
				assertEquals(SubWindow.Mode.CLOSED, first.mode());
				assertEquals(SubWindow.Mode.COMPOSITE, second.mode());
				verify(sibling).draw(target, display.game(), false);
			}
			SubWindowManager.render(display, frame, target);
		}
	}

	@Test
	void dragFollowsTheMainWindowButHidesBeforeCrossingWorkArea() throws ReflectiveOperationException {
		var display = layout(WORK, false, false);
		var surface = mock(NativeSurface.class, withSettings().mockMaker(MockMakers.INLINE));
		try (var overlay = new SharedOverlay()) {
			set(overlay, "surface", surface);
			set(overlay, "layout", display);
			set(overlay, "originalBounds", new WindowRect(-1160, 100, 120, 60));
			set(overlay, "presented", true);
			set(overlay, "follows", true);
			overlay.follow(-1000, 160);
			overlay.follow(-990, 170);
			verify(surface).moveTo(-1060, 160);
			verify(surface).moveTo(-1050, 170);
			overlay.follow(-960, 680);
			verify(surface).hide();
			verify(surface, times(2)).moveTo(anyInt(), anyInt());
		}
	}

	private static void set(SharedOverlay overlay, String name, Object value) throws ReflectiveOperationException {
		var field = SharedOverlay.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(overlay, value);
	}
}
