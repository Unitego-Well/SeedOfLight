package org.unitego.seedoflight.client.particle.text;

import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleGroupsEvent;
import net.neoforged.neoforge.client.resources.VanillaClientListeners;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.client.particle.text.TextParticleClient;
import org.unitego.seedoflight.client.particle.text.TextParticleGroup;

public interface TextParticleRegistration {

	public static final ParticleRenderType TYPE = new ParticleRenderType(SeedOfLight.id("text").toString());
	Identifier RELOAD_ID = SeedOfLight.id("text_particle_layouts");

	public static void register(RegisterParticleGroupsEvent event) {
		event.register(TYPE, TextParticleGroup::new);
	}

	public static void registerReload(AddClientReloadListenersEvent event) {
		event.addListener(RELOAD_ID, (ResourceManagerReloadListener) _ -> TextParticleClient.invalidateLayouts());
		event.addDependency(VanillaClientListeners.FONTS, RELOAD_ID);
		event.addDependency(VanillaClientListeners.PARTICLE_RESOURCES, RELOAD_ID);
	}
}

