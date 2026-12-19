package org.unitego.seedoflight.client.visual.text;

import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class FlatGlyphTemplate {
	private static final Matrix4fc IDENTITY = new Matrix4f();
	private static final VertexFormat FORMAT = GlyphVertices.FORMAT;
	private static final int STRIDE = FORMAT.getVertexSize();
	private static final int POSITION = FORMAT.getOffset(VertexFormatElement.POSITION);
	private static final int BASIS_X = GlyphAttribute.AVAILABLE ? FORMAT.getOffset(GlyphAttribute.BASIS_X.element()) : -1;
	private static final int BASIS_Y = GlyphAttribute.AVAILABLE ? FORMAT.getOffset(GlyphAttribute.BASIS_Y.element()) : -1;
	private final byte[] vertices;

	FlatGlyphTemplate(ByteBuffer source) {
		if (source.remaining() % (4 * STRIDE) != 0) throw new IllegalArgumentException("Incomplete glyph quad");
		vertices = new byte[source.remaining()];
		source.get(source.position(), vertices);
	}

	public static FlatGlyphTemplate bake(VertexFormat format, MaterialGlyph glyph, float pivotX, float pivotY) {
		if (!GlyphAttribute.AVAILABLE || format != FORMAT) return null;
		var builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, format);
		glyph.render(IDENTITY, builder, 0xF000F0, true, GlyphFrame.STILL, pivotX, pivotY);
		try (var mesh = builder.build()) {
			return new FlatGlyphTemplate(mesh == null ? ByteBuffer.allocate(0) : mesh.vertexBuffer());
		}
	}

	public int size() { return vertices.length; }

	public void write(ByteBuffer target, Matrix4fc pose) {
		if (target.order() != ByteOrder.nativeOrder()) throw new IllegalArgumentException("Expected native byte order");
		int start = target.position();
		target.put(vertices);
		for (int base = start; base < target.position(); base += STRIDE) {
			int position = base + POSITION;
			float horizontal = target.getFloat(position);
			float vertical = target.getFloat(position + Float.BYTES);
			target.putFloat(position, pose.m00() * horizontal + pose.m10() * vertical + pose.m30());
			target.putFloat(position + Float.BYTES, pose.m01() * horizontal + pose.m11() * vertical + pose.m31());
			target.putFloat(base + BASIS_X, pose.m00());
			target.putFloat(base + BASIS_X + Float.BYTES, pose.m01());
			target.putFloat(base + BASIS_Y, pose.m10());
			target.putFloat(base + BASIS_Y + Float.BYTES, pose.m11());
		}
	}
}

