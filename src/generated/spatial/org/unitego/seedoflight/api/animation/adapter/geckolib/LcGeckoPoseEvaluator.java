package org.unitego.seedoflight.api.animation.adapter.geckolib;

import com.geckolib.animation.AnimationProcessor;
import com.geckolib.animation.state.AnimationPoint;
import com.geckolib.animation.state.ControllerState;
import com.geckolib.loading.math.value.Variable;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.base.GeoRenderState;
import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.animation.pose.ILcAnimationQueries;
import org.unitego.seedoflight.api.animation.pose.LcSkeletalPose;
import org.unitego.seedoflight.api.transform.LcTransform;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class LcGeckoPoseEvaluator {
	public static boolean ownsState(@Nullable ControllerState state) {
		return state != null && state.renderState() instanceof EvaluationState;
	}

	public static LcSkeletalPose sample(AnimationPoint point, ILcAnimationQueries queries, float partialTick) {
		var values = new Reference2DoubleOpenHashMap<Variable>();
		for (var variable : point.animation().usedVariables()) {
			var name = variable.name();
			values.put(variable, name.startsWith("temp.") || name.startsWith("t.")
					? 0 : LcMolangContext.query(queries, name));
		}

		var state = new ControllerState(point, null, -1, 0, false, null,
				new EvaluationState(queries, partialTick), values);
		var transforms = new LinkedHashMap<String, LcTransform>();
		var angles = new LinkedHashMap<String, Vec3>();
		var bones = point.animation().boneAnimations();
		for (int index = 0; index < bones.length; index++) {
			var translation = vector(state, index, AnimationPoint.Transform.TRANSLATION);
			var rotation = vector(state, index, AnimationPoint.Transform.ROTATION);
			var scale = vector(state, index, AnimationPoint.Transform.SCALE);
			var converted = new Vec3(-rotation.x, rotation.y, -rotation.z);
			angles.put(bones[index].boneName(), converted);
			transforms.put(bones[index].boneName(), new LcTransform(
					new Vec3(translation.x, translation.y, -translation.z).scale(1.0 / 16),
					new Quaternionf().rotationZYX((float) converted.z, (float) converted.y, (float) converted.x), scale));
		}
		return new LcSkeletalPose(transforms, angles);
	}

	protected static double query(ControllerState state, String name) {
		return state.renderState() instanceof EvaluationState evaluation ? LcMolangContext.query(evaluation.queries, name) : 0;
	}


	private static Vec3 vector(ControllerState state, int bone, AnimationPoint.Transform transform) {
		return new Vec3(value(state, bone, transform, AnimationPoint.Axis.X),
				value(state, bone, transform, AnimationPoint.Axis.Y),
				value(state, bone, transform, AnimationPoint.Axis.Z));
	}

	private static float value(ControllerState state, int bone, AnimationPoint.Transform transform, AnimationPoint.Axis axis) {
		return AnimationProcessor.findAnimationPointValue(null, state, state.animationPoint(), null,
				bone, transform, axis, null);
	}

	private static class EvaluationState implements GeoRenderState {
		private final Map<DataTicket<?>, Object> data = new HashMap<>();
		private final ILcAnimationQueries queries;
		private final float partialTick;

		private EvaluationState(ILcAnimationQueries queries, float partialTick) {
			this.queries = queries;
			this.partialTick = partialTick;
		}

		@Override
		public Map<DataTicket<?>, Object> getDataMap() {
			return data;
		}

		@Override
		public float getPartialTick() {
			return partialTick;
		}
	}
}
