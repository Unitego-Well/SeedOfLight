package org.unitego.seedoflight.api.client.pit;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.launch.PitMixinPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PitRendering {
	private static final int DEFAULT_WALL_COLOR = 0xFF000000;
	public static final ContextKey<EntityBores> ENTITY_BORES = new ContextKey<>(Identifier.parse("seed_of_light:pit_entity_bores"));
	private static final Map<BlockPos, List<BlockPit>> BLOCKS = new HashMap<>();
	private static final Map<Integer, List<Hole>> ENTITIES = new HashMap<>();
	private static List<BlockFrame> blockFrames = List.of();
	private static List<EntityBores> entityFrames = List.of();

	private PitRendering() {}

	public static boolean enabled() {
		return PitMixinPlugin.enabled(ModList.get()::isLoaded) && PitIris.available();
	}

	public static void block(ClientLevel level, BlockPos pos, Vec3 origin, Vec3 axis, double radius, long expiresAt, int color) {
		if (expiresAt <= level.getGameTime() || !level.hasChunkAt(pos)) return;
		var state = level.getBlockState(pos);
		if (!state.isAir()) {
			BLOCKS.computeIfAbsent(pos.immutable(), _ -> new ArrayList<>())
					.add(new BlockPit(state, new Hole(origin, axis.normalize(), radius, expiresAt, color)));
		}
	}

	public static void entity(ClientLevel level, int id, Vec3 origin, Vec3 axis, double radius, long expiresAt, int color) {
		if (expiresAt <= level.getGameTime()) return;
		ENTITIES.computeIfAbsent(id, _ -> new ArrayList<>()).add(new Hole(origin, axis.normalize(), radius, expiresAt, color));
	}

	public static void removeEntity(int id) {
		ENTITIES.remove(id);
	}

	public static void tick(ClientLevel level) {
		if (BLOCKS.isEmpty() && ENTITIES.isEmpty()) return;
		long now = level.getGameTime();
		BLOCKS.entrySet().removeIf(entry -> {
			var pos = entry.getKey();
			if (!level.hasChunkAt(pos)) {
				return true;
			}
			var state = level.getBlockState(pos);
			entry.getValue().removeIf(pit -> pit.state != state || pit.hole.expiresAt <= now);
			return entry.getValue().isEmpty();
		});
		ENTITIES.values().removeIf(holes -> {
			holes.removeIf(hole -> hole.expiresAt <= now);
			return holes.isEmpty();
		});
	}

	public static void clear() {
		BLOCKS.clear();
		ENTITIES.clear();
		blockFrames = List.of();
		entityFrames = List.of();
		PitTerrainMask.clearFrame();
	}

	public static void close() {
		clear();
		PitTerrainMask.close();
	}

	public static void extractEntity(Entity entity, EntityRenderState state) {
		var holes = ENTITIES.isEmpty() ? null : ENTITIES.get(entity.getId());
		if (state instanceof LivingEntityRenderState living && holes != null && !state.isInvisible
				&& PitIris.pass() != PitIris.Pass.UNAVAILABLE) {
			state.setRenderData(ENTITY_BORES, new EntityBores(List.copyOf(holes), living.bodyRot * Mth.DEG_TO_RAD,
					entity.level().getGameTime() + state.partialTick));
		} else if (state.getRenderData(ENTITY_BORES) != null) {
			state.setRenderData(ENTITY_BORES, null);
		}
	}

	public static void prepareEntity(EntityRenderState state, Vec3 position) {
		var cuts = state.getRenderData(ENTITY_BORES);
		if (cuts != null) {
			cuts.prepare(position);
		}
	}

	public static void extract(ExtractLevelRenderStateEvent event) {
		if (BLOCKS.isEmpty() || !PitIris.supportsTerrainMask()) {
			PitTerrainMask.clearFrame();
			blockFrames = List.of();
		} else {
			blockFrames = extractBlocks(event);
		}

		if (ENTITIES.isEmpty()) {
			entityFrames = List.of();
			return;
		}

		var entities = new ArrayList<EntityBores>();
		for (var state : event.getRenderState().entityRenderStates) {
			var cuts = state.getRenderData(ENTITY_BORES);
			if (cuts != null) {
				entities.add(cuts);
			}
		}
		entityFrames = List.copyOf(entities);
	}

	private static List<BlockFrame> extractBlocks(ExtractLevelRenderStateEvent event) {
		var level = event.getLevel();
		double now = level.getGameTime() + event.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		var camera = event.getCamera().position();
		var masks = new ArrayList<PitTerrainMask.Cell>();
		for (var entry : BLOCKS.entrySet()) {
			var pos = entry.getKey();
			if (!level.hasChunkAt(pos)) {
				continue;
			}

			var state = level.getBlockState(pos);
			var bores = entry.getValue().stream().filter(pit -> pit.state == state && pit.hole.expiresAt > now)
					.map(pit -> pit.hole.bore(now, pit.hole.origin, pit.hole.axis)).toList();
			if (!bores.isEmpty()) {
				var relative = Vec3.atLowerCornerOf(pos).subtract(camera);
				masks.add(new PitTerrainMask.Cell(pos, relative, bores));
			}
		}

		var frames = new ArrayList<BlockFrame>();
		for (var cell : PitTerrainMask.frame(camera, masks)) {
			var pos = cell.pos();
			var state = level.getBlockState(pos);
			var offset = state.getOffset(pos);
			var walls = new ArrayList<PitBore.Wall>();
			for (var bounds : state.getShape(level, pos).toAabbs()) {
				var adjusted = bounds.move(offset);
				for (var bore : cell.bores()) {
					walls.addAll(bore.walls(adjusted, cell.bores()));
				}
			}
			frames.add(new BlockFrame(cell.relative(), walls));
		}
		return List.copyOf(frames);
	}

	public static void render() {
		render(null);
	}

	public static void render(@Nullable Matrix4fc view) {
		var blocks = PitTerrainMask.drewMaskedTerrain() ? blockFrames : List.<BlockFrame>of();
		if (blocks.isEmpty() && entityFrames.isEmpty()) {
			return;
		}
		var pass = PitIris.pass();
		if (!pass.drawsAt(view != null)) return;
		WorldEffectGeometry.draw(view, pass == PitIris.Pass.IRIS_REVERSE, output -> {
			for (var frame : blocks) {
				drawWalls(output, frame.walls, frame.relative);
			}
			for (var cuts : entityFrames) {
				drawWalls(output, cuts.walls, Vec3.ZERO);
			}
		});
	}

	private static void drawWalls(VertexConsumer output, List<PitBore.Wall> walls, Vec3 offset) {
		for (var wall : walls) {
			var vertices = wall.vertices();
			for (int index = 1; index + 1 < vertices.size(); index++) {
				wallVertex(output, wall, vertices.getFirst(), offset);
				wallVertex(output, wall, vertices.get(index), offset);
				wallVertex(output, wall, vertices.get(index + 1), offset);
				wallVertex(output, wall, vertices.get(index + 1), offset);
			}
		}
	}

	private static void wallVertex(VertexConsumer output, PitBore.Wall wall, Vec3 point, Vec3 offset) {
		int base = wall.color() == DEFAULT_WALL_COLOR ? 0xFF191B22 : wall.color();
		WorldEffectGeometry.vertex(output, point.add(offset), ARGB.scaleRGB(base, wall.shadeAt(point)));
	}

	private record Hole(Vec3 origin, Vec3 axis, double radius, long expiresAt, int color) {
		private PitBore bore(double now, Vec3 position, Vec3 direction) {
			return new PitBore(position, direction, radius * VisualShrink.scale(expiresAt - now), color);
		}
	}

	private record BlockPit(BlockState state, Hole hole) {
	}

	private record BlockFrame(Vec3 relative, List<PitBore.Wall> walls) {
	}

	public static final class EntityBores {
		private final List<Hole> holes;
		private final float yaw;
		private final double now;
		private final List<PitBore.Wall> walls = new ArrayList<>();
		private List<PitBore> bores = List.of();

		private EntityBores(List<Hole> holes, float yaw, double now) {
			this.holes = holes;
			this.yaw = yaw;
			this.now = now;
		}

		private void prepare(Vec3 position) {
			walls.clear();
			bores = holes.stream().filter(hole -> hole.expiresAt > now)
					.map(hole -> hole.bore(now, position.add(hole.origin.yRot(-yaw)), hole.axis.yRot(-yaw))).toList();
		}

		public boolean hasBores() {
			return !bores.isEmpty();
		}

		List<PitBore> bores() {
			return bores;
		}

		void addWalls(List<PitBore.Wall> faces) {
			walls.addAll(faces);
		}
	}
}
