package org.unitego.seedoflight.network;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.unitego.seedoflight.SeedOfLight;

public final class TextParticleNetwork {
	private TextParticleNetwork() {
	}

	public static void init(IEventBus bus) {
		bus.addListener(TextParticleNetwork::register);
	}

	private static void register(RegisterPayloadHandlersEvent event) {
		if (!SeedOfLight.STANDALONE) {
			return;
		}

		event.registrar("1").playToClient(TextParticleStatePayload.TYPE, TextParticleStatePayload.STREAM_CODEC,
				(payload, context) -> payload.handle(context));
	}
}
