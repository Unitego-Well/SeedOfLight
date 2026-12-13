package org.unitego.seedoflight.client.window;

import org.unitego.seedoflight.api.client.window.SubWindowOptions;
import org.unitego.seedoflight.api.client.window.WindowRect;

record WindowLayout(WindowRect desktop, int pixelWidth, int pixelHeight, int guiScale, boolean active,
                    boolean nativeSupported, boolean fullscreen, boolean maximized, WindowRect workArea) {
	WindowRect game() {
		return new WindowRect(0, 0, pixelWidth, pixelHeight);
	}

	boolean allowsOverflow() {
		return active && nativeSupported && !fullscreen && !maximized && !workArea.empty() && !desktop.contains(workArea);
	}

	WindowRect pixels(WindowRect rect) {
		return WindowRect.edges(toPixelX(rect.left()), toPixelY(rect.top()), toPixelX(rect.right()), toPixelY(rect.bottom()));
	}

	private int toPixelX(int position) {
		return (int) Math.round((position - (double) desktop.left()) * pixelWidth / desktop.width());
	}

	private int toPixelY(int position) {
		return (int) Math.round((position - (double) desktop.top()) * pixelHeight / desktop.height());
	}

	WindowRect desktopBounds(WindowRect pixels) {
		double scaleX = (double) desktop.width() / pixelWidth;
		double scaleY = (double) desktop.height() / pixelHeight;
		return WindowRect.edges(desktop.left() + (int) Math.floor(pixels.left() * scaleX),
				desktop.top() + (int) Math.floor(pixels.top() * scaleY),
				desktop.left() + (int) Math.ceil(pixels.right() * scaleX),
				desktop.top() + (int) Math.ceil(pixels.bottom() * scaleY)).intersect(workArea);
	}

	WindowRect availableArea(boolean allowNative) {
		return allowNative && allowsOverflow() ? pixels(workArea).union(game()) : game();
	}

	WindowRect canvas(SubWindowOptions options, boolean allowNative) {
		var game = game();
		var requested = options.space() == SubWindowOptions.Space.GUI
				? new WindowRect(Math.multiplyExact(options.left(), guiScale), Math.multiplyExact(options.top(), guiScale),
				Math.multiplyExact(options.width(), guiScale), Math.multiplyExact(options.height(), guiScale))
				: pixels(new WindowRect(options.left(), options.top(), options.width(), options.height()));
		var available = availableArea(allowNative);
		if (requested.contains(game)) return requested.intersect(available);
		double fit = Math.min(1, Math.min((double) available.width() / requested.width(),
				(double) available.height() / requested.height()));
		int width = Math.max(1, (int) Math.round(requested.width() * fit));
		int height = Math.max(1, (int) Math.round(requested.height() * fit));
		return new WindowRect(Math.clamp(requested.left(), available.left(), available.right() - width),
				Math.clamp(requested.top(), available.top(), available.bottom() - height), width, height);
	}
}
