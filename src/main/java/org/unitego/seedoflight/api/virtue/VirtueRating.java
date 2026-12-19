package org.unitego.seedoflight.api.virtue;

public enum VirtueRating {
	I(1, 1), II(2, 30), III(3, 45), IV(4, 65), V(5, 85), EX(6, 101);

	private final int wireId;
	private final int minimum;

	VirtueRating(int wireId, int minimum) {
		this.wireId = wireId;
		this.minimum = minimum;
	}

	public int wireId() {
		return wireId;
	}

	public static VirtueRating byWireId(int id) {
		return switch (id) {
			case 1 -> I;
			case 2 -> II;
			case 3 -> III;
			case 4 -> IV;
			case 5 -> V;
			case 6 -> EX;
			default -> throw new IllegalArgumentException("Invalid virtue rating ID: " + id);
		};
	}

	public static VirtueRating of(double points) {
		for (int id = EX.wireId(); id >= I.wireId(); id--) {
			var rating = byWireId(id);
			if (points >= rating.minimum) {
				return rating;
			}
		}

		return I;
	}
}
