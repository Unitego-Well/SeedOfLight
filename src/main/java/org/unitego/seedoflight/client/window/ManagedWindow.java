package org.unitego.seedoflight.client.window;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.unitego.seedoflight.api.client.window.SubWindow;
import org.unitego.seedoflight.api.client.window.SubWindowLayer;
import org.unitego.seedoflight.api.client.window.SubWindowOptions;
import org.unitego.seedoflight.api.client.window.SubWindowRenderContext.Frame;
import org.unitego.seedoflight.api.client.window.WindowRect;

import java.util.Objects;

final class ManagedWindow implements SubWindow {
	final int order;
	final SubWindowLayer renderer;
	private SubWindowOptions options;
	private Mode mode = Mode.SUSPENDED;
	private boolean visible = true;
	private WindowRect outside = WindowRect.EMPTY;
	private boolean dirty = true;

	ManagedWindow(int order, SubWindowOptions options, SubWindowLayer renderer) {
		this.order = order;
		this.options = Objects.requireNonNull(options);
		this.renderer = Objects.requireNonNull(renderer);
	}

	@Override public SubWindowOptions options() { return options; }
	@Override public boolean isVisible() { return visible; }
	@Override public Mode mode() { return mode; }

	@Override
	public void configure(SubWindowOptions options) {
		checkOpen();
		this.options = Objects.requireNonNull(options);
		dirty = true;
	}

	@Override
	public void setVisible(boolean visible) {
		checkOpen();
		this.visible = visible;
		if (!visible) suspend();
	}

	private void checkOpen() {
		RenderSystem.assertOnRenderThread();
		if (mode == Mode.CLOSED) throw new IllegalStateException("Sub-window layer is closed");
	}

	WindowRect prepare(WindowLayout layout, Frame frame, WindowRect game, boolean nativeAllowed) {
		if (!visible || !layout.active()) {
			suspend();
			return WindowRect.EMPTY;
		}
		boolean nativeOutput = nativeAllowed && options.mousePassthrough() && options.floating();
		var canvas = renderer.extendToWorkArea() ? layout.availableArea(nativeOutput) : layout.canvas(options, nativeOutput);
		var overflow = renderer.prepare(frame, game, canvas);
		if (!visible) return WindowRect.EMPTY;
		var next = overflow.intersect(canvas).outside(game);
		dirty |= !next.equals(outside) || mode == Mode.SUSPENDED || renderer.changed();
		outside = next;
		mode = outside.empty() ? Mode.COMPOSITE : Mode.NATIVE;
		return outside;
	}

	boolean takeDirty() {
		boolean value = dirty;
		dirty = false;
		return value;
	}

	void draw(RenderTarget target, WindowRect viewport, boolean overflow) {
		if (!visible || mode == Mode.SUSPENDED || (overflow && mode != Mode.NATIVE)) return;
		renderer.draw(target, viewport, overflow);
	}

	void fallback() {
		if (mode == Mode.NATIVE) mode = Mode.COMPOSITE;
	}

	private void suspend() {
		if (mode == Mode.CLOSED || mode == Mode.SUSPENDED) return;
		mode = Mode.SUSPENDED;
		outside = WindowRect.EMPTY;
		dirty = true;
		if (renderer instanceof TextureLayer texture) texture.release();
	}

	@Override
	public void close() {
		RenderSystem.assertOnRenderThread();
		if (mode == Mode.CLOSED) return;
		visible = false;
		mode = Mode.CLOSED;
		dirty = true;
		if (renderer instanceof TextureLayer texture) texture.release();
	}
}
