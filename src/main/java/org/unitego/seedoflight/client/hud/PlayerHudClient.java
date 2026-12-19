package org.unitego.seedoflight.client.hud;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.unitego.seedoflight.SeedOfLight;

@Mod(value = SeedOfLight.ID, dist = Dist.CLIENT)
public final class PlayerHudClient {
	public PlayerHudClient(IEventBus bus, ModContainer container) {
		if (!SeedOfLight.STANDALONE) return;
		container.registerConfig(ModConfig.Type.CLIENT, PlayerHudConfig.SPEC);
		var hud = new PlayerStatusHud();
		bus.addListener(hud::register);
		// 退回菜单后不再提取 HUD，仍需及时释放上个世界与玩家。
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
			var game = Minecraft.getInstance();
			hud.synchronizeSession(game.level, game.player);
		});
	}
}
