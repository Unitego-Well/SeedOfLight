package org.unitego.seedoflight.api.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.volume.SdfPlacement;
import org.unitego.seedoflight.client.photon.PhotonEffects;

public final class WorldEffects {
	private WorldEffects() {}

	public static boolean play(Identifier effect, SdfPlacement placement, int maxTicks) {
		return start(effect, placement, maxTicks) != null;
	}

	/// 同一实例只释放一次。缺少客户端后端或资源时交给调用方绘制回退效果。
	public static @Nullable Playback start(Identifier effect, SdfPlacement placement, int maxTicks) {
		if (maxTicks <= 0) {
			throw new IllegalArgumentException("Invalid duration");
		}

		if (!SeedOfLight.STANDALONE || !ModList.get().isLoaded("photon")) {
			return null;
		}

		var game = Minecraft.getInstance();
		if (game == null || game.level == null) {
			return null;
		}

		try {
			return PhotonEffects.open(game, effect, placement, maxTicks);
		} catch (RuntimeException | LinkageError failure) {
			LogUtils.getLogger().warn("Cannot play Photon effect {}", effect, failure);
			return null;
		}
	}

	public interface Playback {
		void scale(double scale);
		void release();
	}
}
