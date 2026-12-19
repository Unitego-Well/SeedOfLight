package org.unitego.seedoflight.api.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.volume.SdfPlacement;
import org.unitego.seedoflight.client.photon.PhotonEffects;

public final class WorldEffects {
	private WorldEffects() {}

	public static boolean play(Identifier effect, SdfPlacement placement, int maxTicks) {
		if (maxTicks <= 0) {
			throw new IllegalArgumentException("Invalid duration");
		}

		if (!SeedOfLight.STANDALONE || !ModList.get().isLoaded("photon")) {
			return false;
		}

		var game = Minecraft.getInstance();
		if (game == null || game.level == null) {
			return false;
		}

		try {
			return PhotonEffects.play(game, effect, placement, maxTicks);
		} catch (RuntimeException | LinkageError failure) {
			LogUtils.getLogger().warn("Cannot play Photon effect {}", effect, failure);
			return false;
		}
	}
}
