package org.unitego.seedoflight.api.client;

import com.lowdragmc.photon.client.fx.FXHelper;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.fx.IEffectExecutor;
import com.lowdragmc.photon.client.gameobject.IFXObject;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;
import org.unitego.seedoflight.api.volume.SdfPlacement;

public final class WorldEffects {
	private WorldEffects() {}

	public static boolean play(Identifier effect, SdfPlacement placement, int maxTicks) {
		if (maxTicks <= 0) throw new IllegalArgumentException("Invalid duration");
		var game = Minecraft.getInstance();
		if (game.level == null || !ModList.get().isLoaded("photon")) return false;
		if (game.getResourceManager().getResource(effect.withPath("fx/" + effect.getPath() + ".fx")).isEmpty()) return false;
		try {
			return Photon.start(game.level, effect, placement, maxTicks);
		} catch (RuntimeException failure) {
			LogUtils.getLogger().warn("Cannot play Photon effect {}", effect, failure);
			return false;
		}
	}

	private record Photon(ClientLevel level, FXRuntime runtime, long deadline) implements IEffectExecutor {
		static boolean start(ClientLevel level, Identifier id, SdfPlacement placement, int maxTicks) {
			var definition = FXHelper.getFX(id);
			if (definition == null) return false;
			var runtime = definition.createRuntime();
			var anchor = placement.anchor();
			try {
				runtime.root.updatePos(new Vector3f((float) anchor.x, (float) anchor.y, (float) anchor.z));
				runtime.root.updateRotation(placement.rotation());
				runtime.root.updateScale(new Vector3f((float) placement.scale()));
				runtime.emit(new Photon(level, runtime, level.getGameTime() + maxTicks));
				return true;
			} catch (RuntimeException failure) {
				runtime.destroy(true);
				throw failure;
			}
		}

		@Override public ClientLevel getLevel() { return level; }

		@Override public void updateFXObjectTick(IFXObject object) {
			if (object != runtime.root || !runtime.isValid()) return;
			if (Minecraft.getInstance().level != level) runtime.destroy(true);
			else if (level.getGameTime() >= deadline) runtime.destroy(false);
		}
	}
}
