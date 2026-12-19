package org.unitego.seedoflight.api.client.pit;

import net.neoforged.fml.ModList;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Method;

final class PitIris {
	enum Pass {
		VANILLA, IRIS, IRIS_REVERSE, SHADOW, UNAVAILABLE;

		boolean color() {
			return this != SHADOW && this != UNAVAILABLE;
		}

		boolean drawsAt(boolean afterLevel) {
			return color() && afterLevel == (this != VANILLA);
		}
	}

	private static final boolean INSTALLED = ModList.get() != null && ModList.get().isLoaded("iris");
	private static final PitIris ACCESS = INSTALLED ? resolve() : null;

	private final Object api;
	private final Method active;
	private final Method shadow;
	private final Method reverse;
	private final Method manager;
	private final Method pipeline;
	private final Method programs;
	private final VarHandle bypass;
	private final VarHandle extended;
	private final VarHandle multiply;

	private PitIris() throws ReflectiveOperationException {
		var loader = PitIris.class.getClassLoader();
		var apiType = loader.loadClass("net.irisshaders.iris.api.v0.IrisApi");
		api = apiType.getMethod("getInstance").invoke(null);
		active = apiType.getMethod("isShaderPackInUse");
		shadow = apiType.getMethod("isRenderingShadowPass");
		reverse = apiType.getMethod("isReverseZDuringShaders");
		// 并行客户端初始化期间只解析入口，避免主动触发 Iris 的按键类别注册。
		manager = loader.loadClass("net.irisshaders.iris.Iris").getMethod("getPipelineManager");
		pipeline = manager.getReturnType().getMethod("getPipelineNullable");
		programs = pipeline.getReturnType().getMethod("getSodiumPrograms");
		var state = loader.loadClass("net.irisshaders.iris.vertices.ImmediateState");
		var lookup = MethodHandles.publicLookup();
		bypass = lookup.findStaticVarHandle(state, "bypass", boolean.class);
		extended = lookup.findStaticVarHandle(state, "renderWithExtendedVertexFormat", boolean.class);
		multiply = lookup.findStaticVarHandle(state, "safeToMultiply", boolean.class);
	}

	private static PitIris resolve() {
		try {
			var access = new PitIris();
			if (access.api == null || access.active.getReturnType() != boolean.class
					|| access.shadow.getReturnType() != boolean.class || access.reverse.getReturnType() != boolean.class
					|| !access.bypass.isAccessModeSupported(VarHandle.AccessMode.SET)
					|| !access.extended.isAccessModeSupported(VarHandle.AccessMode.SET)
					|| !access.multiply.isAccessModeSupported(VarHandle.AccessMode.SET)) return null;
			return access;
		} catch (ReflectiveOperationException | LinkageError | SecurityException unavailable) {
			return null;
		}
	}

	static boolean available() {
		return !INSTALLED || ACCESS != null;
	}

	static Pass pass() {
		if (!INSTALLED) return Pass.VANILLA;
		if (ACCESS == null) return Pass.UNAVAILABLE;
		try {
			if ((boolean) ACCESS.shadow.invoke(ACCESS.api)) return Pass.SHADOW;
			if (!(boolean) ACCESS.active.invoke(ACCESS.api)) return Pass.VANILLA;
			return (boolean) ACCESS.reverse.invoke(ACCESS.api) ? Pass.IRIS_REVERSE : Pass.IRIS;
		} catch (ReflectiveOperationException | LinkageError unavailable) {
			return Pass.UNAVAILABLE;
		}
	}

	static boolean supportsTerrainMask() {
		var pass = pass();
		if (pass == Pass.VANILLA) return true;
		if (pass == Pass.UNAVAILABLE) return false;
		try {
			// 切包及换维度会替换管线，只缓存访问入口。
			var manager = ACCESS.manager.invoke(null);
			var pipeline = manager == null ? null : ACCESS.pipeline.invoke(manager);
			return pipeline != null && ACCESS.programs.invoke(pipeline) instanceof IPitTerrainMaskSupport support
					&& support.seedOfLight$supportsTerrainMask();
		} catch (ReflectiveOperationException | LinkageError unavailable) {
			return false;
		}
	}

	static void nativeDraw(Runnable draw) {
		if (!INSTALLED) {
			draw.run();
			return;
		}
		if (ACCESS == null) return;
		boolean bypass = (boolean) ACCESS.bypass.get();
		boolean extended = (boolean) ACCESS.extended.get();
		boolean multiply = (boolean) ACCESS.multiply.get();
		try {
			ACCESS.bypass.set(true);
			ACCESS.extended.set(false);
			ACCESS.multiply.set(false);
			draw.run();
		} finally {
			ACCESS.multiply.set(multiply);
			ACCESS.extended.set(extended);
			ACCESS.bypass.set(bypass);
		}
	}
}
