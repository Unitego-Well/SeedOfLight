package org.unitego.seedoflight.client.visual.text;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.unitego.seedoflight.client.particle.text.TextGlyphMesh;

final class GlyphVertices {
	static final VertexFormat FORMAT;
	static {
		var builder = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR)
				.add("UV0", VertexFormatElement.UV0).add("UV2", VertexFormatElement.UV2);
		if (GlyphAttribute.AVAILABLE) for (var attribute : GlyphAttribute.values()) builder.add(attribute.name, attribute.element());
		FORMAT = builder.build();
	}
	private final float[] points;
	private final int[] colors;
	private final float[] geometry;
	private final int position;
	private final float radius;

	GlyphVertices(TextRenderable surface, boolean flat, int position, float radius, boolean bold) {
		this(surface, flat, position, radius, bold, 0);
	}
	GlyphVertices(TextRenderable surface, boolean flat, int position, float radius, boolean bold, float lowerMargin) {
		this.position = position; this.radius = radius;
		var capture = new TextGlyphMesh.Capture();
		surface.render(new Matrix4f(), capture, 0, flat);
		var mesh = capture.finish(() -> surface.renderType(Font.DisplayMode.NORMAL, false), 0, 0);
		points = mesh.vertices(); colors = mesh.colors(); geometry = new float[colors.length * 7];
		boolean secondary = false;
		for (int first = 0; first + 3 < colors.length; first += 4) {
			float shift = !secondary && bold && first + 7 < colors.length ? duplicateShift(first) : 0;
			float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
			for (int vertex = first; vertex < first + 4; vertex++) { minY = Math.min(minY, points[vertex * 5 + 1]); maxY = Math.max(maxY, points[vertex * 5 + 1]); }
			float height = Math.max(0.001F, maxY - minY);
			for (int vertex = first; vertex < first + 4; vertex++) {
				int offset = vertex * 5, data = vertex * 7;
				int adjacent = first + ((vertex - first + 1) & 3), other = first + ((vertex - first + 3) & 3);
				if (Math.abs(points[adjacent * 5 + 1] - points[offset + 1]) > Math.abs(points[other * 5 + 1] - points[offset + 1])) { int swap = adjacent; adjacent = other; other = swap; }
				float dx = points[offset] - points[adjacent * 5];
				geometry[data] = Math.max(0.001F, Math.abs(dx)); geometry[data + 1] = height;
				geometry[data + 2] = secondary ? -1 : shift;
				float vertical = radius + (points[offset + 1] > minY ? height * lowerMargin : 0);
				geometry[data + 3] = Math.signum(dx) * (radius + shift) + (points[offset] - points[other * 5]) * vertical / height;
				geometry[data + 4] = points[offset + 1] > minY ? vertical : -vertical;
				geometry[data + 5] = dx > 0 ? 1 : 0; geometry[data + 6] = points[offset + 1] > minY ? 1 : 0;
			}
			secondary = shift > 0;
		}
	}
	private float duplicateShift(int first) {
		float shift = points[(first + 4) * 5] - points[first * 5];
		if (!(shift > 0)) return 0;
		for (int index = first; index < first + 4; index++) {
			int left = index * 5, right = left + 20;
			if (colors[index] != colors[index + 4] || Math.abs(points[right] - points[left] - shift) > 0.001F || points[right + 1] != points[left + 1] || points[right + 3] != points[left + 3] || points[right + 4] != points[left + 4]) return 0;
		}
		return shift;
	}
	private static void send(VertexConsumer sink, GlyphAttribute field, float x, float y, float z, float w) {
		if (sink instanceof GlyphAttributeSink fast) fast.lobecorp$glyphAttribute(field, x, y, z, w);
		else sink.misc(field.element(), Float.floatToRawIntBits(x), Float.floatToRawIntBits(y), Float.floatToRawIntBits(z), Float.floatToRawIntBits(w));
	}
	void render(Matrix4fc pose, VertexConsumer out, int light, GlyphFrame frame, float pivotX, float pivotY) {
		var angles = frame.rotation(); var scale = frame.scale();
		for (int index = 0; index < colors.length; index++) {
			int offset = index * 5, data = index * 7;
			out.addVertex(pose, points[offset], points[offset + 1], points[offset + 2]).setColor(colors[index]).setUv(points[offset + 3], points[offset + 4]).setLight(light);
			if (!GlyphAttribute.AVAILABLE) continue;
			send(out, GlyphAttribute.BASIS_X, pose.m00(), pose.m01(), pose.m02(), (float) angles.x);
			send(out, GlyphAttribute.BASIS_Y, pose.m10(), pose.m11(), pose.m12(), (float) angles.y);
			send(out, GlyphAttribute.BASIS_Z, pose.m20(), pose.m21(), pose.m22(), (float) angles.z);
			send(out, GlyphAttribute.LOCAL, points[offset] - pivotX, points[offset + 1] - pivotY, points[offset + 2], position);
			send(out, GlyphAttribute.SHAPE, geometry[data], geometry[data + 1], radius, geometry[data + 2]);
			send(out, GlyphAttribute.PAD, geometry[data + 3], geometry[data + 4], geometry[data + 5], geometry[data + 6]);
			send(out, GlyphAttribute.SCALE, (float) scale.x, (float) scale.y, (float) scale.z, frame.progress());
			send(out, GlyphAttribute.CLOCK, frame.ageTicks(), frame.entranceTicks(), frame.opacity(), frame.damageFlash() ? -1 : frame.highlight());
		}
	}
}

