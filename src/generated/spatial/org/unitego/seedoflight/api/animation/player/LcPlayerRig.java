package org.unitego.seedoflight.api.animation.player;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.jspecify.annotations.Nullable;

import org.unitego.seedoflight.api.transform.LcTransform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// 玩家骨架随模型声明的动画映射与附件基准；偏移单位为模型像素。
public record LcPlayerRig(List<String> bodyBones, Map<String, String> modelParts, Map<String, Vec3> logicalAnchors,
                          double modelHeight, double gripRotationX, double gripRotationY,
                          double gripOffsetX, double gripOffsetY, double gripOffsetZ, double backDepth) {
	public static final Identifier MODEL_ID = Identifier.parse("lobecorp:entity/player/player");
	private static final String SECTION = "lobecorp:player";
	private static final double MODEL_UNITS_PER_BLOCK = 16;

	public LcPlayerRig {
		bodyBones = List.copyOf(bodyBones);
		modelParts = Map.copyOf(modelParts);
		logicalAnchors = Map.copyOf(logicalAnchors);
	}

	public static @Nullable LcPlayerRig parse(String modelJson) {
		return parse(JsonParser.parseString(modelJson).getAsJsonObject());
	}

	public static @Nullable LcPlayerRig parse(JsonObject root) {
		var section = root.getAsJsonObject(SECTION);
		if (section == null) {
			return null;
		}

		var rotation = numbers(section, "grip_rotation", 2);
		var offset = numbers(section, "grip_offset", 3);
		var parts = new LinkedHashMap<String, String>();
		section.getAsJsonObject("model_parts").entrySet().forEach(entry ->
				parts.put(entry.getKey(), entry.getValue().getAsString()));
		var anchors = new LinkedHashMap<String, Vec3>();
		var anchorDefinitions = section.getAsJsonObject("logical_anchors");
		for (var name : anchorDefinitions.keySet()) {
			var position = numbers(anchorDefinitions, name, 3);
			anchors.put(name, new Vec3(position[0], position[1], position[2]).scale(1 / MODEL_UNITS_PER_BLOCK));
		}

		var bodyBones = strings(section, "body_bones");
		if (!parts.containsKey("root") || !parts.keySet().containsAll(bodyBones)) {
			throw new IllegalArgumentException("玩家骨架映射缺少根节点或身体节点");
		}

		return new LcPlayerRig(bodyBones, parts, anchors, number(section, "model_height"),
				rotation[0], rotation[1], offset[0], offset[1], offset[2], number(section, "back_depth"));
	}

	private static List<String> strings(JsonObject section, String key) {
		var array = array(section, key);
		var result = new ArrayList<String>(array.size());
		for (var element : array) {
			if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
				throw new IllegalArgumentException("玩家骨架字段必须是字符串数组：" + key);
			}

			result.add(element.getAsString());
		}

		return result;
	}

	private static double number(JsonObject section, String key) {
		var value = section.get(key);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
			throw new IllegalArgumentException("玩家骨架字段必须是数值：" + key);
		}

		return value.getAsDouble();
	}

	private static double[] numbers(JsonObject section, String key, int size) {
		var array = array(section, key);
		if (array.size() != size) {
			throw new IllegalArgumentException("玩家骨架字段长度必须是 " + size + "：" + key);
		}

		var result = new double[size];
		for (int index = 0; index < size; index++) {
			result[index] = array.get(index).getAsDouble();
		}

		return result;
	}

	private static JsonArray array(JsonObject section, String key) {
		var value = section.get(key);
		if (value == null || !value.isJsonArray()) {
			throw new IllegalArgumentException("玩家骨架字段必须是数组：" + key);
		}

		return value.getAsJsonArray();
	}

	/// 无动画时服务端使用的实体局部近似挂点；视觉端仍采样原版模型最终姿态。
	public LcTransform logicalAnchor(String name) {
		var position = logicalAnchors.get(name);
		if (position == null) {
			throw new IllegalArgumentException("玩家骨架不存在逻辑挂点：" + name);
		}

		return new LcTransform(position, LcTransform.identity().rotation(), LcTransform.identity().scale());
	}

	public Matrix4d grip(boolean left) {
		return new Matrix4d().rotateX(Math.toRadians(gripRotationX)).rotateY(Math.toRadians(gripRotationY))
				.translate((left ? -1 : 1) * gripOffsetX / MODEL_UNITS_PER_BLOCK,
						gripOffsetY / MODEL_UNITS_PER_BLOCK, gripOffsetZ / MODEL_UNITS_PER_BLOCK);
	}

	public double backDepthBlocks() {
		return backDepth / MODEL_UNITS_PER_BLOCK;
	}
}
