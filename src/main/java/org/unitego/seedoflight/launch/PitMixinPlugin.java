package org.unitego.seedoflight.launch;

import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class PitMixinPlugin implements IMixinConfigPlugin {
	private static final String PACKAGE = "org.unitego.seedoflight.mixin.pit.";

	public static boolean enabled(Predicate<String> loaded) {
		return loaded.test("ego_equipment") && !loaded.test("lobecorp")
				&& (!loaded.test("iris") || loaded.test("sodium"));
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName.startsWith("org.unitego.seedoflight.mixin.text.")) {
			return FMLLoader.getCurrent().getLoadingModList().getModFileById("lobecorp") == null;
		}
		if (!mixinClassName.startsWith(PACKAGE)) return true;
		var mods = FMLLoader.getCurrent().getLoadingModList();
		return applies(mixinClassName, id -> mods.getModFileById(id) != null);
	}

	static boolean applies(String mixin, Predicate<String> loaded) {
		if (!enabled(loaded)) return false;
		if (mixin.startsWith(PACKAGE + "PitIris")) return loaded.test("iris");
		if (mixin.startsWith(PACKAGE + "PitSodium")) return loaded.test("sodium");
		if (mixin.startsWith(PACKAGE + "PitGeo")) return loaded.test("geckolib");
		return true;
	}

	@Override public void onLoad(String mixinPackage) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
	@Override public List<String> getMixins() { return null; }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
