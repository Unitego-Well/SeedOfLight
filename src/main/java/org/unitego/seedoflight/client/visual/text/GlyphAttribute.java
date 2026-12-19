package org.unitego.seedoflight.client.visual.text;

import com.mojang.blaze3d.vertex.VertexFormatElement;

public enum GlyphAttribute {
	BASIS_X("GlyphBasisX"), BASIS_Y("GlyphBasisY"), BASIS_Z("GlyphBasisZ"), LOCAL("GlyphLocal"), SHAPE("GlyphShape"),
	PAD("GlyphPad"), SCALE("GlyphScale"), CLOCK("GlyphClock");
	final String name;
	static final boolean AVAILABLE;
	private VertexFormatElement element;
	static {
		int free = 0;
		for (int id = 0; id < VertexFormatElement.MAX_COUNT; id++) if (VertexFormatElement.byId(id) == null) free++;
		var fields = values();
		AVAILABLE = free >= fields.length;
		if (AVAILABLE) for (var field : fields) {
			field.element = VertexFormatElement.register(VertexFormatElement.findNextId(), 0, VertexFormatElement.Type.FLOAT, false, 4);
			Lookup.fields[field.element.id()] = field;
		}
	}
	GlyphAttribute(String name) { this.name = name; }
	public VertexFormatElement element() { return element; }
	public static final class Lookup {
		private static final GlyphAttribute[] fields = new GlyphAttribute[VertexFormatElement.MAX_COUNT];
		private Lookup() {}
		public static GlyphAttribute find(VertexFormatElement element) { return fields[element.id()]; }
	}
}

