package org.unitego.seedoflight.client.visual.text;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Style;
import org.joml.Matrix4fc;
import org.unitego.seedoflight.api.text.TextLayer;

public final class MaterialGlyph implements TextRenderable.Styled {
	private static final GlyphProgram PLAIN = new GlyphProgram(List.of(), -1, false);
	private final TextRenderable surface;
	private final Style style;
	private final GlyphProgram program;
	private final float radius;
	private final float extent;
	private final float lowerMargin;
	private final int position;
	private GlyphVertices gui, world;
	MaterialGlyph(TextRenderable surface, Style style, GlyphProgram program, int position, float radius) {
		this.surface = surface; this.style = style; this.program = program; this.position = position; this.radius = radius;
		extent = radius + TextShaderRegistry.displacement(program.layers());
		lowerMargin = TextShaderRegistry.lowerMargin(program.layers());
	}
	public TextRenderable surface() { return surface; }
	public static MaterialGlyph from(TextRenderable source) {
		if (source instanceof MaterialGlyph material) return material;
		return new MaterialGlyph(source, source instanceof Styled styled ? styled.style() : Style.EMPTY, PLAIN, 0, 0);
	}
	public List<TextLayer.Shader> shaders() { return program.layers(); }
	MaterialGlyph append(TextLayer.Shader layer, int index) {
		var stack = new ArrayList<>(program.layers());
		stack.add(layer);
		return new MaterialGlyph(surface, style, new GlyphProgram(stack, program.outline(), program.outlinePass()), index, radius);
	}
	@Override public Style style() { return style; }
	@Override public void render(Matrix4fc pose, VertexConsumer vertices, int light, boolean flat) { render(pose, vertices, light, flat, 1, 0); }
	public void render(Matrix4fc pose, VertexConsumer vertices, int light, boolean flat, float opacity, float highlight) {
		var frame = opacity == 1 && highlight == 0 ? GlyphFrame.STILL : new GlyphFrame(GlyphFrame.STILL.rotation(), GlyphFrame.UNIT, 0, 0, opacity, highlight);
		render(pose, vertices, light, flat, frame, (surface.left() + surface.right()) / 2, (surface.top() + surface.bottom()) / 2);
	}
	public void render(Matrix4fc pose, VertexConsumer vertices, int light, boolean flat, GlyphFrame frame, float pivotX, float pivotY) {
		var data = flat ? gui : world;
		if (data == null) {
			data = new GlyphVertices(surface, flat, position, radius, style.isBold(), lowerMargin);
			if (flat) gui = data; else world = data;
		}
		data.render(pose, vertices, light, frame, pivotX, pivotY);
	}
	@Override public RenderType renderType(Font.DisplayMode mode) { return renderType(mode, false); }
	@Override public RenderType renderType(Font.DisplayMode mode, boolean blur) { return TextShaderRegistry.select(program, surface.renderType(mode, blur)); }
	@Override public GpuTextureView textureView() { return surface.textureView(); }
	@Override public RenderPipeline guiPipeline() { return TextShaderRegistry.select(program, surface.guiPipeline()); }
	@Override public float left() { return surface.left() - extent - (style.isBold() ? 1.5F : 0); }
	@Override public float top() { return surface.top() - extent; }
	@Override public float right() { return surface.right() + extent + (style.isBold() ? 1.5F : 0); }
	@Override public float bottom() { return surface.bottom() + extent + (surface.bottom() - surface.top()) * lowerMargin; }
	@Override public float activeLeft() { return surface instanceof Styled styled ? styled.activeLeft() : surface.left(); }
	@Override public float activeTop() { return surface instanceof Styled styled ? styled.activeTop() : surface.top(); }
	@Override public float activeRight() { return surface instanceof Styled styled ? styled.activeRight() : surface.right(); }
	@Override public float activeBottom() { return surface instanceof Styled styled ? styled.activeBottom() : surface.bottom(); }
}

