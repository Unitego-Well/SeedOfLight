package org.unitego.seedoflight.api.animation.resource;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public class LcAnimationMirror {
	private static final String METADATA = "lobecorp:animation_mirror";
	private final Map<String, String> bones;

	public LcAnimationMirror(Map<String, String> pairs) {
		var mapped = new LinkedHashMap<String, String>();
		pairs.forEach((right, left) -> {
			if (right.equals(left) || mapped.putIfAbsent(right, left) != null
					|| mapped.putIfAbsent(left, right) != null) {
				throw new IllegalArgumentException("镜像骨骼配对重复：" + right + "/" + left);
			}
		});
		bones = Map.copyOf(mapped);
	}

	public static @Nullable Source source(String json) {
		return source(JsonParser.parseString(json).getAsJsonObject());
	}

	public static @Nullable Source source(JsonObject definition) {
		var metadata = definition.getAsJsonObject(METADATA);
		if (metadata == null) {
			return null;
		}

		var pairs = new LinkedHashMap<String, String>();
		metadata.getAsJsonObject("pairs").entrySet().forEach(entry ->
				pairs.put(entry.getKey(), entry.getValue().getAsString()));
		return new Source(Identifier.parse(metadata.get("animation").getAsString()),
				metadata.get("clip").getAsString(), new LcAnimationMirror(pairs));
	}

	private static JsonElement channel(JsonElement value, boolean rotation) {
		if (value.isJsonArray() || value.isJsonPrimitive()) {
			var vector = value.isJsonArray() ? value.getAsJsonArray() : null;
			if (vector != null && vector.size() != 3) {
				throw new IllegalArgumentException("镜像动画向量必须有三个分量");
			}

			var result = new JsonArray();
			for (int axis = 0; axis < 3; axis++) {
				var component = vector == null ? value : vector.get(axis);
				result.add((rotation ? axis != 0 : axis == 0) ? negate(component) : component.deepCopy());
			}
			return result;
		}

		var result = value.getAsJsonObject().deepCopy();
		for (var entry : value.getAsJsonObject().entrySet()) {
			var key = entry.getKey();
			if (key.equals("pre") || key.equals("post") || key.equals("vector") || numeric(key)) {
				result.add(key, channel(entry.getValue(), rotation));
			}
		}
		return result;
	}

	private static boolean numeric(String value) {
		try {
			Double.parseDouble(value);
			return true;
		} catch (NumberFormatException ignored) {
			return false;
		}
	}

	private static JsonElement negate(JsonElement value) {
		var primitive = value.getAsJsonPrimitive();
		if (primitive.isNumber()) {
			return new JsonPrimitive(-primitive.getAsDouble());
		}

		var expression = primitive.getAsString().strip();
		int returned = expression.lastIndexOf("return ");
		if (returned >= 0) {
			var prefix = expression.substring(0, returned);
			var result = expression.substring(returned + "return ".length()).strip();
			if (result.endsWith(";")) {
				result = result.substring(0, result.length() - 1);
			}
			return new JsonPrimitive(prefix + "return -(" + result + ");");
		}

		if (expression.contains(";")) {
			throw new IllegalArgumentException("镜像动画的多语句表达式需要显式 return：" + expression);
		}
		return new JsonPrimitive("-(" + expression + ")");
	}

	public String bone(String name) {
		return bones.getOrDefault(name, name);
	}

	public String derive(String json, String clip, Identifier sourceAnimation) {
		return derive(JsonParser.parseString(json).getAsJsonObject(), clip, sourceAnimation).toString();
	}

	public JsonObject derive(JsonObject root, String clip, Identifier sourceAnimation) {
		var animation = Objects.requireNonNull(root.getAsJsonObject("animations").getAsJsonObject(clip), clip);
		var original = Objects.requireNonNull(animation.getAsJsonObject("bones"), clip);
		var mirrored = new JsonObject();
		for (var entry : original.entrySet()) {
			var track = entry.getValue().getAsJsonObject().deepCopy();
			if (track.has("position")) {
				track.add("position", channel(track.get("position"), false));
			}
			if (track.has("rotation")) {
				track.add("rotation", channel(track.get("rotation"), true));
			}
			mirrored.add(bone(entry.getKey()), track);
		}
		animation.add("bones", mirrored);
		var metadata = new JsonObject();
		metadata.addProperty("animation", sourceAnimation.toString());
		metadata.addProperty("clip", clip);
		var pairs = new JsonObject();
		bones.forEach((right, left) -> {
			if (right.compareTo(left) < 0) {
				pairs.addProperty(right, left);
			}
		});
		metadata.add("pairs", pairs);
		root.add(METADATA, metadata);
		return root;
	}

	public record Source(Identifier animation, String clip, LcAnimationMirror mirror) {
	}
}
