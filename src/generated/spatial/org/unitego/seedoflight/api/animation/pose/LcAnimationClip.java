package org.unitego.seedoflight.api.animation.pose;

import com.geckolib.loading.math.MathParser;
import com.google.gson.JsonObject;

import com.geckolib.animation.object.LoopType;
import com.geckolib.animation.state.AnimationPoint;
import com.geckolib.cache.animation.Animation;
import com.geckolib.cache.animation.KeyframeStack;
import com.geckolib.loading.definition.animation.ActorAnimations;
import org.unitego.seedoflight.api.animation.adapter.geckolib.LcGeckoPoseEvaluator;


import java.util.*;

/// 不依赖渲染控制器的资源动画；关键帧保持私有，实例变量只在采样时传入。
public class LcAnimationClip {
	public enum Channel { TRANSLATION, ROTATION, SCALE }

	private static final String MISSING_ANIMATION = "资源中不存在动画：";
	private static final String INVALID_DURATION = "动画时长必须是有限的非负秒数：";

	private final double durationSeconds;
	private final boolean looping;
	private final Animation animation;
	private final Map<String, Set<Channel>> channels;

	private LcAnimationClip(double durationSeconds, boolean looping, Animation animation) {
		this.durationSeconds = durationSeconds;
		this.looping = looping;
		this.animation = animation;
		var ownership = new LinkedHashMap<String, Set<Channel>>();
		for (var bone : animation.boneAnimations()) {
			var selected = EnumSet.noneOf(Channel.class);
			if (present(bone.positionKeyFrames())) {
				selected.add(Channel.TRANSLATION);
			}
			if (present(bone.rotationKeyFrames())) {
				selected.add(Channel.ROTATION);
			}
			if (present(bone.scaleKeyFrames())) {
				selected.add(Channel.SCALE);
			}
			ownership.put(bone.boneName(), Set.copyOf(selected));
		}
		channels = Map.copyOf(ownership);
	}

	private static boolean present(KeyframeStack frames) {
		return frames.xKeyframes().length > 0 || frames.yKeyframes().length > 0 || frames.zKeyframes().length > 0;
	}

	public Map<String, Set<Channel>> channels() {
		return channels;
	}

	public Animation animation() {
		return animation;
	}

	public static LcAnimationClip baked(Animation animation) {
		return new LcAnimationClip(animation.length(), animation.loopType() == LoopType.LOOP,
				animation);
	}

	@SuppressWarnings("UnstableApiUsage")
	public static Batch parseAll(String animationJson) {
		var definitions = ActorAnimations.GSON.fromJson(animationJson, ActorAnimations.class);
		return compileAll(definitions);
	}

	@SuppressWarnings("UnstableApiUsage")
	public static Batch parseAll(JsonObject animation) {
		return compileAll(ActorAnimations.GSON.fromJson(animation, ActorAnimations.class));
	}

	/// 同一动画文件只解析一次；每个名称仍使用独立的 LC Molang 解析器。
	@SuppressWarnings("UnstableApiUsage")
	public static Batch compileAll(ActorAnimations definitions) {
		Objects.requireNonNull(definitions);
		var animations = Objects.requireNonNull(definitions.animations());
		Map<String, LcAnimationClip> clips = new LinkedHashMap<>();
		Map<String, String> failures = new LinkedHashMap<>();
		var nativeParser = MathParser.createWithDeduplication();

		for (var name : animations.keySet()) {
			try {
				clips.put(name, compile(definitions, name, nativeParser));
			} catch (RuntimeException exception) {
				failures.put(name, failure(exception));
			}
		}

		return new Batch(clips, failures);
	}

	@SuppressWarnings("UnstableApiUsage")
	public static LcAnimationClip parse(String animationJson, String animationName) {
		return compile(ActorAnimations.GSON.fromJson(animationJson, ActorAnimations.class), animationName,
				MathParser.createWithDeduplication());
	}

	@SuppressWarnings("UnstableApiUsage")
	private static LcAnimationClip compile(ActorAnimations definitions, String animationName, MathParser nativeParser) {
		var animation = Objects.requireNonNull(definitions.animations().get(animationName),
				MISSING_ANIMATION + animationName);
		var nativeAnimation = animation.bake(animationName, nativeParser);
		var duration = nativeAnimation.length();

		if (!Double.isFinite(duration) || duration < 0) {
			throw new IllegalArgumentException(INVALID_DURATION + animationName);
		}

		return new LcAnimationClip(duration, nativeAnimation.loopType() == LoopType.LOOP, nativeAnimation);
	}

	private static String failure(Exception exception) {
		return exception.getClass().getSimpleName() + ": " + exception.getMessage();
	}

	public double durationSeconds() {
		return durationSeconds;
	}

	public boolean looping() {
		return looping;
	}

	public boolean holdsLastFrame() {
		return animation.loopType() == LoopType.HOLD_ON_LAST_FRAME;
	}

	public LcSkeletalPose sample(double seconds, ILcAnimationQueries queries) {
		if (!Double.isFinite(seconds)) {
			return LcSkeletalPose.empty();
		}

		var sampleTime = Math.clamp(seconds, 0, durationSeconds);
		var context = new SampleQueries(Objects.requireNonNull(queries), sampleTime);
		return LcGeckoPoseEvaluator.sample(AnimationPoint.createFor(animation, null, animation.loopType(), sampleTime),
				context, 0);
	}

	/// 批量编译结果；失败项单独保留，不覆盖其他已成功编译的动画。
	public record Batch(Map<String, LcAnimationClip> clips, Map<String, String> failures) {
		public Batch {
			clips = Collections.unmodifiableMap(new LinkedHashMap<>(clips));
			failures = Collections.unmodifiableMap(new LinkedHashMap<>(failures));
		}
	}

	private static class SampleQueries implements ILcAnimationQueries {
		private final ILcAnimationQueries instance;
		private final double seconds;
		private final Map<String, Double> temporary = new HashMap<>();

		private SampleQueries(ILcAnimationQueries instance, double seconds) {
			this.instance = instance;
			this.seconds = seconds;
		}

		@Override
		public double get(String name) {
			if (name.equals("query.anim_time")) {
				return seconds;
			}

			if (name.startsWith("temp.")) {
				return temporary.getOrDefault(name, 0.0);
			}

			return instance.get(name);
		}

		@Override
		public void set(String name, double value) {
			if (name.startsWith("temp.")) {
				temporary.put(name, value);
				return;
			}

			instance.set(name, value);
		}
	}
}
