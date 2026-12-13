package org.unitego.seedoflight.api.animation.adapter.geckolib;

import com.geckolib.loading.math.MolangQueries;
import org.unitego.seedoflight.api.animation.pose.ILcAnimationQueries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class LcMolangContext {
	private static final Map<String, String> PARAMETERS = new ConcurrentHashMap<>();

	public static void registerQuery(String name, String parameter) {
		var canonical = canonicalQuery(name);
		MolangQueries.setVariableFunction(canonical, state -> LcGeckoPoseEvaluator.query(state, canonical));
		PARAMETERS.put(canonical, parameter);
	}

	protected static double query(ILcAnimationQueries queries, String name) {
		return queries.get(PARAMETERS.getOrDefault(canonicalQuery(name), name));
	}

	private static String canonicalQuery(String name) {
		return name.startsWith("q.") ? "query." + name.substring(2) : name;
	}
}
