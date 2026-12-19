package org.unitego.seedoflight.api.animation;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.unitego.seedoflight.api.animation.player.LcPlayerItemTransform;
import org.unitego.seedoflight.api.animation.pose.LcAnimationClip;
import org.unitego.seedoflight.api.animation.pose.LcSkeletalPose;
import org.unitego.seedoflight.api.animation.pose.LcSkeleton;
import org.unitego.seedoflight.api.animation.resource.LcAnimationMirror;
import org.unitego.seedoflight.api.hitbox.BoxSize;
import org.unitego.seedoflight.api.hitbox.HitboxGeometry.Pose;
import org.unitego.seedoflight.api.transform.LcTransform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class PlayerClips {
	private static final LcAnimationMirror MIRROR = new LcAnimationMirror(Map.of(
			"right_arm", "left_arm", "right_leg", "left_leg", "right_item", "left_item"));
	private static final LcSkeleton RIG = LcSkeleton.parse(read(PlayerClips.class, "/data/seed_of_light/rig/player.geo.json"));
	private final Identifier source;
	private final Map<String, LcAnimationClip> right;
	private final Map<String, LcAnimationClip> left;

	public PlayerClips(Class<?> owner, Identifier source, List<String> names) {
		var path = "/data/" + source.getNamespace() + "/" + file(source).getPath();
		this(source, names, JsonParser.parseString(read(owner, path)).getAsJsonObject(), null);
	}

	private static Identifier file(Identifier source) {
		return source.withPrefix("animations/player/").withSuffix(".animation.json");
	}

	private PlayerClips(Identifier source, Collection<String> names, JsonObject root, PlayerClips fallback) {
		this.source = source;
		var clips = root.getAsJsonObject("animations");
		clips.keySet().retainAll(names);
		var originals = LcAnimationClip.parseAll(root.deepCopy()).clips();
		for (var name : clips.keySet()) MIRROR.derive(root, name, source);
		var mirrors = LcAnimationClip.parseAll(root).clips();
		var required = fallback == null ? names : clips.keySet();
		if (!originals.keySet().containsAll(required) || !mirrors.keySet().containsAll(required)) {
			throw new IllegalArgumentException("Invalid player clips in " + file(source));
		}
		right = fallback == null ? originals : overlay(fallback.right, originals);
		left = fallback == null ? mirrors : overlay(fallback.left, mirrors);
	}

	private static Map<String, LcAnimationClip> overlay(Map<String, LcAnimationClip> base,
	                                                    Map<String, LcAnimationClip> overrides) {
		var merged = new HashMap<>(base);
		merged.putAll(overrides);
		return Map.copyOf(merged);
	}

	/// 只替换声明过的片段，同一代的原片段和镜像一起发布。活动播放可继续持有旧实例。
	public PlayerClips withOverrides(ResourceManager resources) {
		var resource = resources.getResource(file(source));
		if (resource.isEmpty()) return this;
		try (var reader = resource.get().openAsReader()) {
			return new PlayerClips(source, right.keySet(), JsonParser.parseReader(reader).getAsJsonObject(), this);
		} catch (IOException | RuntimeException failure) {
			throw new IllegalArgumentException("Cannot load player clips from " + file(source), failure);
		}
	}

	private static String read(Class<?> owner, String path) {
		try (var input = Objects.requireNonNull(owner.getResourceAsStream(path), path)) {
			return new String(input.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	public record Frame(HumanoidArm arm, LcSkeletalPose pose, LcTransform grip) {
		public Pose heldBox(LcTransform root, BoxSize box, double offset) {
			var bone = LcPlayerItemTransform.bone(arm);
			var matrix = RIG.locatorMatrix(pose, bone, bone, root).translate(0, 0, offset);
			var transform = LcTransform.fromMatrix(matrix);
			var angles = transform.rotation().getEulerAnglesZYX(new Vector3f());
			return new Pose(box, transform.position(), new Vec3(Math.toDegrees(angles.x), Math.toDegrees(angles.y), Math.toDegrees(angles.z)));
		}
	}

	public Frame sample(String name, HumanoidArm arm, double seconds) {
		boolean mirrored = arm == HumanoidArm.LEFT;
		var clip = Objects.requireNonNull((mirrored ? left : right).get(name), name);
		var pose = clip.sample(seconds, query -> 0);
		return new Frame(arm, pose, LcPlayerItemTransform.correction(RIG, pose, LcPlayerItemTransform.bone(arm), mirrored));
	}
}
