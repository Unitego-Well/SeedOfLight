package org.unitego.seedoflight.events;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.text.TextParticles;

@EventBusSubscriber(modid = SeedOfLight.ID)
public final class TextParticleEvents {
	private TextParticleEvents() {
	}

	@SubscribeEvent
	public static void tick(LevelTickEvent.Post event) {
		if (SeedOfLight.STANDALONE && event.getLevel() instanceof ServerLevel level) {
			TextParticles.tick(level);
		}
	}

	@SubscribeEvent
	public static void unload(LevelEvent.Unload event) {
		if (SeedOfLight.STANDALONE && event.getLevel() instanceof ServerLevel level) {
			TextParticles.clear(level);
		}
	}

	@SubscribeEvent
	public static void stop(ServerStoppedEvent event) {
		if (SeedOfLight.STANDALONE) {
			TextParticles.clear(event.getServer());
		}
	}
}
