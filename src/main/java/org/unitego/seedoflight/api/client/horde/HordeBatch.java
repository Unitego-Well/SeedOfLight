package org.unitego.seedoflight.api.client.horde;

import com.geckolib.cache.GeckoLibResources;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;
import org.unitego.seedoflight.api.horde.HordeWave;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;

public final class HordeBatch implements AutoCloseable {
	private static final Identifier SHADER = Identifier.parse("seed_of_light:core/horde_batch");
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
			.withLocation(Identifier.parse("seed_of_light:pipeline/horde_batch"))
			.withVertexShader(SHADER).withFragmentShader(SHADER)
			.withSampler("Sampler0").withSampler("Sampler2").withSampler("Animation").withSampler("Wave").withSampler("Split")
			.withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS).withCull(false)
			.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, true))
			.withColorTargetState(ColorTargetState.DEFAULT).build();
	private final HordeVisualDefinition visual;
	private final Map<HordeWave, HordeBatchMotion> motions = new HashMap<>();
	private final HordeBatchTerrain terrain = new HordeBatchTerrain();
	private List<HordeWave> previous = List.of();
	private float[] parameters = new float[HordeBatchMotion.HEADER];
	private Object generation;
	private GpuBuffer vertices;
	private HordeDataTexture animation;
	private HordeDataTexture wave;
	private int indices;
	private float animationTicks;

	public HordeBatch(HordeVisualDefinition visual) { this.visual = visual; }

	public boolean prepare() {
		var current = GeckoLibResources.getBakedModels();
		if (generation != current) {
			if (generation != null) {
				releaseModel();
				motions.values().forEach(motion -> motion.split.releaseTexture());
			}
			HordeMeshCache.retain(visual, current);
			generation = current;
		}
		if (vertices != null) return true;
		HordeMeshCache.request(visual);
		HordeMeshCache.advance(2_000_000);
		var mesh = HordeMeshCache.ready(visual);
		if (mesh == null) return false;
		var device = RenderSystem.getDevice();
		if (!device.precompilePipeline(PIPELINE).isValid()) throw new IllegalStateException("Invalid horde pipeline");
		var data = MemoryUtil.memAlloc(Math.multiplyExact(mesh.vertexCount(), DefaultVertexFormat.POSITION_TEX.getVertexSize()));
		try {
			var values = mesh.vertices();
			for (int offset = 0; offset < values.length; offset += HordeMeshCache.VERTEX_STRIDE) {
				for (int component = 0; component < 5; component++) data.putFloat(values[offset + component]);
			}
			indices = mesh.vertexCount() / 4 * 6;
			parameters[12] = mesh.vertexCount();
			parameters[13] = mesh.geometryFrames();
			animationTicks = mesh.duration() * 20;
			animation = new HordeDataTexture("Horde baked motion", mesh.frameVertices());
			vertices = device.createBuffer(() -> "Horde mesh", GpuBuffer.USAGE_VERTEX, data.flip());
			return true;
		} catch (RuntimeException failure) {
			close();
			throw failure;
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	public int draw(List<HordeWave> scenes, Map<String, RegionBox> obstacles, Matrix4fc modelView, double time) {
		if (!previous.equals(scenes)) {
			previous = List.copyOf(scenes);
			motions.entrySet().removeIf(entry -> {
				if (scenes.contains(entry.getKey())) return false;
				entry.getValue().split.close();
				return true;
			});
			if (scenes.isEmpty()) terrain.clear();
		}
		if (scenes.isEmpty() || !prepare()) return 0;
		var game = Minecraft.getInstance();
		var level = game.level;
		if (level == null) return 0;
		var target = game.getMainRenderTarget();
		var color = RenderSystem.outputColorTextureOverride != null ? RenderSystem.outputColorTextureOverride : target.getColorTextureView();
		var depth = RenderSystem.outputDepthTextureOverride != null ? RenderSystem.outputDepthTextureOverride : target.getDepthTextureView();
		if (color == null || depth == null) return 0;
		var camera = game.gameRenderer.getMainCamera().position();
		terrain.begin(level, level.getGameTime());
		var transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(1), new Vector3f(), new Matrix4f());
		var sequential = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		var indexBuffer = sequential.getBuffer(indices);
		var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		var texture = game.getTextureManager().getTexture(visual.texture());
		int submitted = 0;
		for (var scene : scenes) {
			var origin = HordeBatchTransform.writeRoute(parameters, level, scene, camera, time, animationTicks);
			if (origin == null) continue;
			var motion = motions.computeIfAbsent(scene, HordeBatchMotion::new);
			var split = motion.split;
			split.update(obstacles, origin, time);
			parameters[15] = split.count();
			int words = HordeBatchMotion.HEADER + scene.columns() * scene.rows() * HordeBatchMotion.STRIDE;
			if (words > parameters.length) {
				parameters = Arrays.copyOf(parameters, Integer.highestOneBit(words - 1) << 1);
				if (wave != null) wave.close();
				wave = null;
			}
			int count = motion.write(parameters, terrain, split.circles(), origin, camera, time);
			if (wave == null) wave = new HordeDataTexture("Horde route and poses", parameters);
			else wave.update(0, parameters, 0, words);
			try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
					() -> "Seed of Light horde", color, OptionalInt.empty(), depth, OptionalDouble.empty())) {
				pass.setPipeline(PIPELINE);
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("DynamicTransforms", transforms);
				pass.bindTexture("Sampler0", texture.getTextureView(), texture.getSampler());
				pass.bindTexture("Sampler2", game.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
				pass.bindTexture("Animation", animation.texture().getTextureView(), nearest);
				pass.bindTexture("Wave", wave.texture().getTextureView(), nearest);
				pass.bindTexture("Split", split.view(), nearest);
				pass.setIndexBuffer(indexBuffer, sequential.type());
				pass.setVertexBuffer(0, vertices);
				pass.drawIndexed(0, 0, indices, count);
			}
			submitted += count;
		}
		return submitted;
	}

	private void releaseModel() {
		if (vertices != null) vertices.close();
		if (animation != null) animation.close();
		if (wave != null) wave.close();
		vertices = null;
		animation = null;
		wave = null;
		terrain.clear();
		if (generation != null) HordeMeshCache.release(visual, generation);
		generation = null;
	}

	@Override public void close() {
		releaseModel();
		motions.values().forEach(motion -> motion.split.close());
		motions.clear();
		parameters = new float[HordeBatchMotion.HEADER];
		previous = List.of();
	}
}
