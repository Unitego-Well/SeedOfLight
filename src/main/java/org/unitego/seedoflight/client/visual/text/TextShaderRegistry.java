package org.unitego.seedoflight.client.visual.text;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import com.mojang.blaze3d.shaders.ShaderType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import org.unitego.seedoflight.api.text.TextBlend;
import java.util.Map;
import java.util.WeakHashMap;
import com.mojang.blaze3d.shaders.UniformType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.unitego.seedoflight.mixin.text.TextRenderTypeAccess;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.text.TextLayer;

public final class TextShaderRegistry {
	private static final Map<Identifier, Material> MATERIALS = new HashMap<>();
	private static final Map<RenderType, Map<RenderPipeline, RenderType>> WORLD = new WeakHashMap<>();
	private static final Map<Identifier, LayerProgram> LAYERS = new HashMap<>();
	private static final Map<Identifier, Optional<String>> BODIES = new HashMap<>();
	private static final Map<RenderPipeline, Map<GlyphProgram, RenderPipeline>> STACKS = new HashMap<>();
	private static final Identifier TEMPLATE = Identifier.fromNamespaceAndPath(SeedOfLight.ID, "core/text_stack");
	private static final Identifier VERTEX = Identifier.fromNamespaceAndPath(SeedOfLight.ID, "core/text_scanline");
	private static int serial;
	static {
		registerLayer(GlyphProgram.GRADIENT.id(), Identifier.fromNamespaceAndPath(SeedOfLight.ID, "shaders/text/gradient.glsl"), 0);
		registerLayer(GlyphProgram.SHINE.id(), Identifier.fromNamespaceAndPath(SeedOfLight.ID, "shaders/text/shine.glsl"), 0);
		registerLayer(GlyphProgram.WAVE.id(), null, Identifier.fromNamespaceAndPath(SeedOfLight.ID, "shaders/text/wave.glsl"), 0, 1.5F);
		register(SeedOfLight.id("scanline"), VERTEX, 3);
		registerLayer(SeedOfLight.id("scanline"), Identifier.fromNamespaceAndPath(SeedOfLight.ID, "shaders/text/scanline.glsl"), 3);
		registerLayer(SeedOfLight.id("amber"), Identifier.fromNamespaceAndPath(SeedOfLight.ID, "shaders/text/amber.glsl"), 3);
	}
	private TextShaderRegistry() {}

	public static synchronized void registerLayer(Identifier id, Identifier body, int maxLevel) {
		registerLayer(id, body, null, maxLevel);
	}
	public static synchronized void registerLayer(Identifier id, Identifier body, Identifier vertexBody, int maxLevel) {
		registerLayer(id, body, vertexBody, maxLevel, 0);
	}
	public static synchronized void registerLayer(Identifier id, Identifier body, Identifier vertexBody, int maxLevel, float maxDisplacement) {
		if (maxLevel < 0 || maxLevel > 15) throw new IllegalArgumentException("等级范围为 0 至 15");
		if (body == null && vertexBody == null) throw new IllegalArgumentException("材质层至少需要一个阶段");
		if (!Float.isFinite(maxDisplacement) || maxDisplacement < 0) throw new IllegalArgumentException("效果边界必须是有限非负值");
		if (LAYERS.putIfAbsent(id, new LayerProgram(body, vertexBody, null, maxLevel, maxDisplacement, 0)) != null) throw new IllegalArgumentException("重复材质层：" + id);
	}
	public static synchronized void registerSurfaceLayer(Identifier id, Identifier body, int maxLevel, float lowerMargin) {
		if (maxLevel < 0 || maxLevel > 15 || !Float.isFinite(lowerMargin) || lowerMargin < 0 || body == null) throw new IllegalArgumentException("无效的覆盖率材质");
		if (LAYERS.putIfAbsent(id, new LayerProgram(null, null, body, maxLevel, 0, lowerMargin)) != null) throw new IllegalArgumentException("重复材质层：" + id);
	}
	static synchronized float lowerMargin(List<TextLayer.Shader> layers) {
		float margin = 0;
		for (var layer : layers) {
			var program = LAYERS.get(layer.id());
			if (program != null && layer.level() <= program.maxLevel) margin = Math.max(margin, program.lowerMargin);
		}
		return margin;
	}
	static synchronized float displacement(List<TextLayer.Shader> layers) {
		float extent = 0;
		for (var layer : layers) {
			var program = LAYERS.get(layer.id());
			if (program != null && layer.level() <= program.maxLevel) extent += layer.strength() * program.maxDisplacement;
		}
		return extent;
	}

	public static void registerReload(AddClientReloadListenersEvent event) {
		event.addListener(SeedOfLight.id("text_shader_stack"), (ResourceManagerReloadListener) manager -> clearStacks());
	}
	private static synchronized void clearStacks() { BODIES.clear(); STACKS.clear(); WORLD.clear(); }

	private static Optional<String> readBody(Identifier path) {
		try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(path)) {
			var text = new StringWriter();
			reader.transferTo(text);
			return Optional.of(text.toString());
		} catch (IOException missing) { return Optional.empty(); }
	}

	static synchronized RenderPipeline select(GlyphProgram program, RenderPipeline vanilla) {
		if (!GlyphAttribute.AVAILABLE) return vanilla;
		var shaders = program.layers();
		boolean geometry = program.outlinePass() || program.outline() >= 0;
		if (!geometry && shaders.size() == 1) {
			var only = shaders.getFirst();
			if (only.strength() == 1 && only.blend() == TextBlend.REPLACE && MATERIALS.containsKey(only.id()) && !LAYERS.containsKey(only.id())) return select(only, vanilla);
		}
		boolean intensity = vanilla == RenderPipelines.GUI_TEXT_INTENSITY || vanilla == RenderPipelines.TEXT_INTENSITY || vanilla == RenderPipelines.TEXT_INTENSITY_SEE_THROUGH;
		boolean through = vanilla == RenderPipelines.TEXT_SEE_THROUGH || vanilla == RenderPipelines.TEXT_INTENSITY_SEE_THROUGH;
		if (!intensity && !through && vanilla != RenderPipelines.GUI_TEXT && vanilla != RenderPipelines.TEXT && vanilla != RenderPipelines.TEXT_POLYGON_OFFSET) return vanilla;
		var cache = STACKS.computeIfAbsent(vanilla, ignored -> new HashMap<>());
		var cached = cache.get(program);
		if (cached != null && cached != vanilla) return cached;
		RenderPipeline base = vanilla;
		{
			var key = new GlyphProgram(List.of(), program.outline(), program.outlinePass());
			if (cache.containsKey(key)) base = cache.get(key);
			else if (cache.size() < 256) {
				base = compile(key, vanilla, intensity, through);
				cache.put(key, base);
			}
		}
		var result = TextShaderComposer.lastValid(shaders, vanilla, accepted -> {
			var layer = accepted.getLast();
			var definition = LAYERS.get(layer.id());
			if (definition == null || layer.level() > definition.maxLevel) return vanilla;
			var key = new GlyphProgram(accepted, program.outline(), program.outlinePass());
			var candidate = cache.get(key);
			if (candidate == null && cache.size() < 256) {
				candidate = compile(key, vanilla, intensity, through);
				cache.put(key, candidate);
			}
			return candidate;
		});
		if (result == vanilla && !geometry) for (var layer : shaders.reversed()) {
			if (layer.strength() != 1 || layer.blend() != TextBlend.REPLACE || !MATERIALS.containsKey(layer.id())) continue;
			var standalone = select(layer, vanilla);
			if (standalone != vanilla) return standalone;
		}
		return result == vanilla ? base : result;
	}

	private static RenderPipeline compile(GlyphProgram program, RenderPipeline vanilla, boolean intensity, boolean through) {
		var manager = Minecraft.getInstance().getShaderManager();
		String fragment = TextShaderComposer.compose(manager.getShader(TEMPLATE, ShaderType.FRAGMENT), program.layers(),
				id -> program.outlinePass() || LAYERS.get(id).body == null ? "" : BODIES.computeIfAbsent(LAYERS.get(id).body, TextShaderRegistry::readBody).orElse(null));
		String vertex = TextShaderComposer.composeVertex(manager.getShader(TEMPLATE, ShaderType.VERTEX), program.layers(),
				id -> LAYERS.get(id).vertex == null ? "" : BODIES.computeIfAbsent(LAYERS.get(id).vertex, TextShaderRegistry::readBody).orElse(null));
		if (fragment == null || vertex == null) return vanilla;
		String finalFragment = TextShaderComposer.surface(fragment, program.layers(),
				id -> program.outlinePass() || LAYERS.get(id).surface == null ? "" : BODIES.computeIfAbsent(LAYERS.get(id).surface, TextShaderRegistry::readBody).orElse(null));
		if (finalFragment == null) return vanilla;

		var id = Identifier.fromNamespaceAndPath(SeedOfLight.ID, "generated/text_stack_" + serial++);
		var builder = vanilla.toBuilder().withUniform("Globals", UniformType.UNIFORM_BUFFER).withLocation(id).withVertexShader(id).withFragmentShader(id)
				.withVertexFormat(GlyphVertices.FORMAT, vanilla.getVertexFormatMode());
		if (program.outline() >= 0) builder.withShaderDefine("LC_OUTLINE", program.outline());
		if (intensity) builder.withShaderDefine("INTENSITY");
		if (!through) builder.withShaderDefine("LIT_FOG");
		var pipeline = builder.build();
		return RenderSystem.getDevice().precompilePipeline(pipeline, (key, type) -> key.equals(id) ? (type == ShaderType.FRAGMENT ? finalFragment : vertex) : manager.getShader(key, type)).isValid() ? pipeline : vanilla;
	}
	private record LayerProgram(Identifier body, Identifier vertex, Identifier surface, int maxLevel, float maxDisplacement, float lowerMargin) {}

	public static synchronized void register(Identifier id, Identifier program, int maxLevel) {
		if (maxLevel < 0 || maxLevel > 15) throw new IllegalArgumentException("等级范围为 0 至 15");
		if (MATERIALS.putIfAbsent(id, new Material(program, maxLevel, new HashMap<>())) != null)
			throw new IllegalArgumentException("重复文字材质：" + id);
	}

	static synchronized RenderPipeline select(TextLayer.Shader shader, RenderPipeline vanilla) {
		Material material = MATERIALS.get(shader.id());
		boolean intensity = vanilla == RenderPipelines.GUI_TEXT_INTENSITY || vanilla == RenderPipelines.TEXT_INTENSITY || vanilla == RenderPipelines.TEXT_INTENSITY_SEE_THROUGH;
		boolean through = vanilla == RenderPipelines.TEXT_SEE_THROUGH || vanilla == RenderPipelines.TEXT_INTENSITY_SEE_THROUGH;
		if (material == null || !intensity && !through && vanilla != RenderPipelines.GUI_TEXT && vanilla != RenderPipelines.TEXT && vanilla != RenderPipelines.TEXT_POLYGON_OFFSET) return vanilla;
		var variants = material.variants.computeIfAbsent(vanilla, ignored -> new RenderPipeline[material.maxLevel + 1]);
		int level = shader.level();
		if (level >= variants.length) return vanilla;
		if (variants[level] == null) {
			var builder = vanilla.toBuilder().withUniform("Globals", UniformType.UNIFORM_BUFFER)
					.withLocation(shader.id().withSuffix("/" + vanilla.getLocation().getPath() + "_" + level))
					.withVertexShader(material.program).withFragmentShader(material.program)
					.withShaderDefine("LEVEL", level);
			if (!through) builder.withShaderDefine("LIT_FOG");
			if (intensity) builder.withShaderDefine("INTENSITY");
			variants[level] = builder.build();
		}
		return RenderSystem.getDevice().precompilePipeline(variants[level]).isValid() ? variants[level] : vanilla;
	}

	static synchronized RenderType select(GlyphProgram program, RenderType original) {
		var pipeline = select(program, original.pipeline());
		if (pipeline == original.pipeline()) return original;
		return WORLD.computeIfAbsent(original, ignored -> new HashMap<>()).computeIfAbsent(pipeline, selected -> {
			var setup = ((TextRenderTypeAccess) (Object) original).lobecorp$textState();
			return RenderType.create(selected.getLocation().toString(), ((TextPipelineCopy) (Object) setup).lobecorp$copyPipeline(selected));
		});
	}

	private record Material(Identifier program, int maxLevel, Map<RenderPipeline, RenderPipeline[]> variants) {}
}

