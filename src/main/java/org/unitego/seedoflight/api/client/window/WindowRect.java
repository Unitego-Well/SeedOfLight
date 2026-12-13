package org.unitego.seedoflight.api.client.window;

public record WindowRect(int left, int top, int width, int height) {
	public static final WindowRect EMPTY = new WindowRect(0, 0, 0, 0);

	public static WindowRect edges(int left, int top, int right, int bottom) {
		if (right <= left || bottom <= top) return EMPTY;
		return new WindowRect(left, top, right - left, bottom - top);
	}

	public int right() { return left + width; }
	public int bottom() { return top + height; }
	public boolean empty() { return width <= 0 || height <= 0; }
	public long area() { return (long) width * height; }

	public boolean contains(WindowRect other) {
		return other.left >= left && other.top >= top && other.right() <= right() && other.bottom() <= bottom();
	}

	public WindowRect intersect(WindowRect other) {
		return edges(Math.max(left, other.left), Math.max(top, other.top),
				Math.min(right(), other.right()), Math.min(bottom(), other.bottom()));
	}

	public WindowRect union(WindowRect other) {
		if (empty()) return other;
		if (other.empty() || contains(other)) return this;
		return edges(Math.min(left, other.left), Math.min(top, other.top),
				Math.max(right(), other.right()), Math.max(bottom(), other.bottom()));
	}

	public WindowRect outside(WindowRect game) {
		if (game.contains(this)) return EMPTY;
		if (left >= game.left && right() <= game.right()) {
			if (top >= game.top) return edges(left, Math.max(top, game.bottom()), right(), bottom());
			if (bottom() <= game.bottom()) return edges(left, top, right(), Math.min(bottom(), game.top));
		} else if (top >= game.top && bottom() <= game.bottom()) {
			if (left >= game.left) return edges(Math.max(left, game.right()), top, right(), bottom());
			if (right() <= game.right()) return edges(left, top, Math.min(right(), game.left), bottom());
		}
		return this;
	}
}
