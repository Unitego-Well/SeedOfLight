package org.unitego.seedoflight.client.window;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import org.unitego.seedoflight.api.client.window.WindowRect;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

final class SharedOverlay implements AutoCloseable {
	private static final long IDLE = TimeUnit.SECONDS.toNanos(5);
	private static final long SHRINK_DELAY = TimeUnit.MILLISECONDS.toNanos(450);
	private NativeSurface surface;
	private TextureTarget texture;
	private WindowLayout layout;
	private WindowRect viewport = WindowRect.EMPTY;
	private long retryAt = System.nanoTime();
	private WindowRect originalBounds;
	private long lastUsed;
	private long shrinkAfter;
	private boolean follows;
	private boolean presented;

	boolean available(long now) { return now - retryAt >= 0; }

	static WindowRect padded(WindowRect requested, WindowRect work) {
		int grid = 64;
		return WindowRect.edges(Math.floorDiv(requested.left() - 8, grid) * grid,
				Math.floorDiv(requested.top() - 8, grid) * grid,
				Math.ceilDiv(requested.right() + 8, grid) * grid,
				Math.ceilDiv(requested.bottom() + 8, grid) * grid).intersect(work);
	}

	private WindowRect reserve(WindowRect requested, WindowRect work, long now) {
		if (surface == null || !work.contains(surface.bounds())) {
			shrinkAfter = now + SHRINK_DELAY;
			return padded(requested, work);
		}
		var previous = surface.bounds();
		var next = padded(requested, work);
		if (next.area() * 2 < previous.area() && now - shrinkAfter >= 0) {
			shrinkAfter = now + SHRINK_DELAY;
			return next;
		}
		if (next.area() * 2 >= previous.area()) shrinkAfter = now + SHRINK_DELAY;
		return fit(previous, requested, next, work);
	}

	static WindowRect fit(WindowRect previous, WindowRect requested, WindowRect padded, WindowRect work) {
		if (previous.contains(requested)) return previous;
		int width = capacity(previous.width(), requested.width(), padded.width(), work.width());
		int height = capacity(previous.height(), requested.height(), padded.height(), work.height());
		int preferredLeft = requested.left() < previous.left() ? padded.left()
				: requested.right() > previous.right() ? padded.right() - width : previous.left();
		int preferredTop = requested.top() < previous.top() ? padded.top()
				: requested.bottom() > previous.bottom() ? padded.bottom() - height : previous.top();
		int left = Math.clamp(preferredLeft, Math.max(work.left(), requested.right() - width),
				Math.min(requested.left(), work.right() - width));
		int top = Math.clamp(preferredTop, Math.max(work.top(), requested.bottom() - height),
				Math.min(requested.top(), work.bottom() - height));
		return new WindowRect(left, top, width, height);
	}

	private static int capacity(int previous, int required, int padded, int limit) {
		if (required <= previous) return previous;
		return Math.min(limit, Math.max(padded, previous + Math.min(192, previous / 4)));
	}

	boolean present(WindowLayout next, long now, WindowRect overflow, boolean dirty, boolean follow,
	                List<ManagedWindow> layers, int count) {
		try {
			if (!next.allowsOverflow()) {
				if (next.fullscreen() || next.maximized() || next.desktop().contains(next.workArea())) close();
				else park(now);
				return false;
			}
			if (overflow.empty() || !available(now)) {
				park(now);
				return false;
			}
			var requested = next.desktopBounds(overflow);
			if (requested.empty()) {
				park(now);
				return false;
			}
			var bounds = reserve(requested, next.workArea(), now);
			var region = next.pixels(bounds);
			int limit = RenderSystem.getDevice().getMaxTextureSize();
			if (bounds.width() > limit || bounds.height() > limit) throw new IllegalStateException("Overlay too large");
			if (surface == null) {
				NativeSurface.checkCompatibility(next.workArea());
				surface = NativeSurface.create(bounds);
			}
			if (surface.shouldClose()) throw new IllegalStateException("Overlay closed");
			if (!next.workArea().contains(surface.bounds())) surface.hide();
			surface.prepare(bounds, limit);
			if (texture == null) {
				texture = new TextureTarget("Seed of Light shared overflow", surface.width(), surface.height(), false);
				dirty = true;
			} else if (texture.width != surface.width() || texture.height != surface.height()) {
				texture.resize(surface.width(), surface.height());
				dirty = true;
			}
			dirty |= !presented || !viewport.equals(region) || !next.equals(layout);
			viewport = region;
			originalBounds = bounds;
			layout = next;
			follows = follow;
			lastUsed = now;
			if (!dirty) return true;
			var color = (GlTexture) Objects.requireNonNull(texture.getColorTexture());
			var encoder = RenderSystem.getDevice().createCommandEncoder();
			encoder.clearColorTexture(color, 0);
			for (int index = 0; index < count; index++) layers.get(index).draw(texture, region, true);
			surface.present(color.glId(), region, next.game());
			surface.show();
			presented = true;
			return true;
		} catch (RuntimeException | LinkageError failure) {
			close();
			retryAt = now + IDLE;
			LogUtils.getLogger().warn("Disabling native overflow temporarily", failure);
			return false;
		}
	}

	void follow(int left, int top) {
		if (surface == null || !presented) return;
		var moved = new WindowRect(left + originalBounds.left() - layout.desktop().left(),
				top + originalBounds.top() - layout.desktop().top(), originalBounds.width(), originalBounds.height());
		if (follows && layout.workArea().contains(moved)) {
			surface.moveTo(moved.left(), moved.top());
		} else {
			surface.hide();
			presented = false;
		}
	}

	void park(long now) {
		if (surface == null) return;
		surface.hide();
		presented = false;
		if (now - lastUsed >= IDLE) close();
	}

	@Override
	public void close() {
		if (surface != null) surface.close();
		if (texture != null) texture.destroyBuffers();
		surface = null;
		texture = null;
		presented = false;
		viewport = WindowRect.EMPTY;
		originalBounds = null;
		layout = null;
	}
}
