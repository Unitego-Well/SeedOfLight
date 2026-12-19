package org.unitego.seedoflight.events.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleGroupsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.client.particle.text.TextParticleClient;
import org.unitego.seedoflight.client.particle.text.TextParticleRegistration;
import org.unitego.seedoflight.client.photon.PhotonEffects;
import org.unitego.seedoflight.client.visual.text.TextShaderRegistry;

@EventBusSubscriber(modid = SeedOfLight.ID, value = Dist.CLIENT)
public final class WorldEffectEvents {
	@SubscribeEvent
	public static void registerReload(AddClientReloadListenersEvent event) {
		if (SeedOfLight.STANDALONE) {
			event.addListener(Identifier.fromNamespaceAndPath(SeedOfLight.ID, "world_effects"),
					(ResourceManagerReloadListener) _ -> PhotonEffects.clear());
			TextParticleRegistration.registerReload(event);
			TextShaderRegistry.registerReload(event);
		}
	}

	@SubscribeEvent
	public static void registerParticleGroups(RegisterParticleGroupsEvent event) {
		if (SeedOfLight.STANDALONE) {
			TextParticleRegistration.register(event);
		}
	}

	@SubscribeEvent
	public static void tick(ClientTickEvent.Post event) {
		if (SeedOfLight.STANDALONE) {
			PhotonEffects.tick();
		}
	}

	@SubscribeEvent
	public static void unload(LevelEvent.Unload event) {
		if (SeedOfLight.STANDALONE && event.getLevel() instanceof ClientLevel level) {
			PhotonEffects.unload(level);
			if (SeedOfLight.STANDALONE) {
				TextParticleClient.clear();
			}
		}
	}
}
