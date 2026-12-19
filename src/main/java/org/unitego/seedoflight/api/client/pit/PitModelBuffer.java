package org.unitego.seedoflight.api.client.pit;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class PitModelBuffer implements VertexConsumer {
	private final VertexConsumer output;
	private final PitRendering.EntityBores cuts;
	private final boolean walls;
	private final List<PitVertex> quad = new ArrayList<>(4);
	private float x;
	private float y;
	private float z;
	private float u;
	private float v;
	private int color;
	private int overlay;
	private int light;

	public PitModelBuffer(VertexConsumer output, PitRendering.EntityBores cuts, boolean walls) {
		this.output = output;
		this.cuts = cuts;
		this.walls = walls;
	}

	public void cube(ModelPart.Cube cube, PoseStack.Pose pose) {
		if (!walls || cube.polygons.length != 6) {
			return;
		}
		var corners = new ArrayList<Vec3>(24);
		for (var polygon : cube.polygons) {
			for (var vertex : polygon.vertices()) {
				corners.add(new Vec3(pose.pose().transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), new Vector3f())));
			}
		}
		closedCube(corners);
	}

	public void closedCube(List<Vec3> corners) {
		if (!walls) {
			return;
		}
		var box = new AABB(corners.getFirst(), corners.getFirst());
		for (var corner : corners) {
			box = box.minmax(new AABB(corner, corner));
		}
		var center = box.getCenter();
		var planes = new ArrayList<PitBore.Plane>(6);
		for (int side = 0; side < 6; side++) {
			int start = side * 4;
			var anchor = corners.get(start);
			var normal = corners.get(start + 1).subtract(anchor).cross(corners.get(start + 2).subtract(anchor)).normalize();
			if (normal.lengthSqr() == 0) {
				return;
			}
			if (normal.dot(center.subtract(anchor)) > 0) {
				normal = normal.reverse();
			}
			planes.add(new PitBore.Plane(normal, normal.dot(anchor)));
		}
		for (var bore : cuts.bores()) {
			cuts.addWalls(bore.walls(box, planes, cuts.bores()));
		}
	}

	@Override
	public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
	                      float normalX, float normalY, float normalZ) {
		quad.add(new PitVertex(new Vec3(x, y, z), color, u, v, overlay, light, new Vec3(normalX, normalY, normalZ)));
		if (quad.size() == 4) {
			var retained = PitBore.subtract(quad, cuts.bores(), PitVertex::position, PitVertex::interpolate);
			if (retained.size() == 1 && retained.getFirst() == quad) {
				quad.forEach(vertex -> vertex.write(output));
			} else {
				for (var face : retained) {
					for (int index = 1; index + 1 < face.size(); index++) {
						face.getFirst().write(output);
						face.get(index).write(output);
						face.get(index + 1).write(output);
						face.get(index + 1).write(output);
					}
				}
			}
			quad.clear();
		}
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		this.x = x;
		this.y = y;
		this.z = z;
		return this;
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		return setColor(ARGB.color(alpha, red, green, blue));
	}

	@Override
	public VertexConsumer setColor(int packed) {
		color = packed;
		return this;
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		this.u = u;
		this.v = v;
		return this;
	}

	@Override
	public VertexConsumer setUv1(int low, int high) {
		overlay = low | high << 16;
		return this;
	}

	@Override
	public VertexConsumer setUv2(int low, int high) {
		light = low | high << 16;
		return this;
	}

	@Override
	public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
		addVertex(x, y, z, color, u, v, overlay, light, normalX, normalY, normalZ);
		return this;
	}

	@Override
	public VertexConsumer setLineWidth(float width) {
		return this;
	}
}
