package org.unitego.seedoflight.api.client.pit;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class PitTerrainMask {
	private static final int BUCKETS = 256;
	private static final int MAX_HOLES = 300;
	private static final int BUFFER_BYTES = 32 + BUCKETS * Integer.BYTES + MAX_HOLES * 48;
	private static final Frame EMPTY = new Frame(Vec3.ZERO, List.of());
	private static Frame frame = EMPTY;
	private static Frame uploaded;
	private static Frame colorPass;
	private static int buffer;
	private static int binding;

	private PitTerrainMask() {}

	static List<Cell> frame(Vec3 camera, List<Cell> cells) {
		if (cells.isEmpty()) {
			clearFrame();
			return List.of();
		}

		var ordered = new ArrayList<>(cells);
		ordered.sort(Comparator.comparingDouble((Cell cell) -> cell.relative.lengthSqr()).thenComparing(Cell::pos));
		var selected = new ArrayList<Cell>();
		int remaining = MAX_HOLES;
		for (var cell : ordered) {
			int count = Math.min(remaining, cell.bores.size());
			if (count > 0) {
				selected.add(count == cell.bores.size() ? cell : new Cell(cell.pos, cell.relative, List.copyOf(cell.bores.subList(0, count))));
				remaining -= count;
			}
			if (remaining == 0) {
				break;
			}
		}

		frame = new Frame(camera, List.copyOf(selected));
		return frame.cells;
	}

	static void clearFrame() {
		frame = EMPTY;
		colorPass = null;
	}

	static boolean drewMaskedTerrain() {
		return colorPass == frame;
	}

	static void close() {
		clearFrame();
		if (buffer != 0) {
			GL15C.glDeleteBuffers(buffer);
			buffer = 0;
		}
		uploaded = null;
	}

	public static void bind(int program) {
		int block = GL31C.glGetUniformBlockIndex(program, "LobecorpPitMask");
		if (block == GL31C.GL_INVALID_INDEX) {
			return;
		}
		if (buffer == 0) {
			buffer = GL15C.glGenBuffers();
			binding = GL11C.glGetInteger(GL31C.GL_MAX_UNIFORM_BUFFER_BINDINGS) - 1;
		}
		var current = frame;
		if (current != uploaded && (uploaded == null || !current.cells.isEmpty() || !uploaded.cells.isEmpty())) {
			upload(current);
		}
		GL31C.glUniformBlockBinding(program, block, binding);
		int previous = GL11C.glGetInteger(GL31C.GL_UNIFORM_BUFFER_BINDING);
		GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, binding, buffer);
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, previous);
		uploaded = current;
		if (colorPass != current && !current.cells.isEmpty() && PitIris.pass().color()) {
			colorPass = current;
		}
	}

	private static void upload(Frame current) {
		var cameraBlock = BlockPos.containing(current.camera);
		var fraction = current.camera.subtract(Vec3.atLowerCornerOf(cameraBlock));
		var groups = new ArrayList<List<Entry>>(BUCKETS);
		for (int index = 0; index < BUCKETS; index++) {
			groups.add(new ArrayList<>());
		}
		int count = 0;
		for (var cell : current.cells) {
			var grid = cell.pos.subtract(cameraBlock);
			var group = groups.get(hash(grid));
			for (var bore : cell.bores) {
				group.add(new Entry(grid, cell.relative, bore));
				count++;
			}
		}
		try (var stack = MemoryStack.stackPush()) {
			var data = stack.calloc(BUFFER_BYTES);
			put(data, fraction, count);
			data.position(32);
			int offset = 0;
			for (var group : groups) {
				data.putInt(offset << 16 | group.size());
				offset += group.size();
			}
			for (var group : groups) {
				for (var entry : group) {
					var bore = entry.bore;
					put(data, bore.origin().add(entry.relative), (float) bore.radius());
					put(data, bore.axis(), 0);
					put(data, Vec3.atLowerCornerOf(entry.grid), 0);
				}
			}
			data.position(0);
			int previous = GL11C.glGetInteger(GL31C.GL_UNIFORM_BUFFER_BINDING);
			GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, buffer);
			GL15C.glBufferData(GL31C.GL_UNIFORM_BUFFER, data, GL15C.GL_STREAM_DRAW);
			GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, previous);
		}
	}

	private static int hash(BlockPos pos) {
		return (pos.getX() * 73856093 ^ pos.getY() * 19349663 ^ pos.getZ() * 83492791) & (BUCKETS - 1);
	}

	private static void put(ByteBuffer data, Vec3 vec, float extra) {
		data.putFloat((float) vec.x).putFloat((float) vec.y).putFloat((float) vec.z).putFloat(extra);
	}

	record Cell(BlockPos pos, Vec3 relative, List<PitBore> bores) {
	}

	private record Frame(Vec3 camera, List<Cell> cells) {
	}

	private record Entry(BlockPos grid, Vec3 relative, PitBore bore) {
	}
}
