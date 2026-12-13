package org.unitego.seedoflight.api.animation;

import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import org.unitego.seedoflight.api.animation.player.LcPlayerItemTransform;
import org.unitego.seedoflight.api.animation.pose.LcAnimationClip;
import org.unitego.seedoflight.api.animation.pose.LcSkeletalPose;
import org.unitego.seedoflight.api.animation.pose.LcSkeleton;
import org.unitego.seedoflight.api.animation.resource.LcAnimationMirror;
import org.unitego.seedoflight.api.transform.LcTransform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class PlayerClips {
	private static final LcAnimationMirror MIRROR = new LcAnimationMirror(Map.of(
			"right_arm", "left_arm", "right_leg", "left_leg", "right_item", "left_item"));
	private static final LcSkeleton RIG = LcSkeleton.parse(read(PlayerClips.class, "/data/seed_of_light/rig/player.geo.json"));
	private final Map<String, LcAnimationClip> right;
	private final Map<String, LcAnimationClip> left;

	public PlayerClips(Class<?> owner, Identifier source, List<String> names) {
		var path = "/data/" + source.getNamespace() + "/animations/player/" + source.getPath() + ".animation.json";
		var root = JsonParser.parseString(read(owner, path)).getAsJsonObject();
		var clips = root.getAsJsonObject("animations");
		clips.keySet().retainAll(names);
		right = LcAnimationClip.parseAll(root.deepCopy()).clips();
		for (var name : names) MIRROR.derive(root, name, source);
		left = LcAnimationClip.parseAll(root).clips();
		if (!right.keySet().containsAll(names) || !left.keySet().containsAll(names)) {
			throw new IllegalArgumentException("Invalid player clips in " + path);
		}
	}

	private static String read(Class<?> owner, String path) {
		try (var input = Objects.requireNonNull(owner.getResourceAsStream(path), path)) {
			return new String(input.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	public record Frame(HumanoidArm arm, LcSkeletalPose pose, LcTransform grip) {}

	public Frame sample(String name, HumanoidArm arm, double seconds) {
		boolean mirrored = arm == HumanoidArm.LEFT;
		var clip = Objects.requireNonNull((mirrored ? left : right).get(name), name);
		var pose = clip.sample(seconds, query -> 0);
		return new Frame(arm, pose, LcPlayerItemTransform.correction(RIG, pose, LcPlayerItemTransform.bone(arm), mirrored));
	}
}
