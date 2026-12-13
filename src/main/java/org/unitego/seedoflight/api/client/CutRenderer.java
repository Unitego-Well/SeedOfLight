package org.unitego.seedoflight.api.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForge;
import org.unitego.seedoflight.api.volume.CutEvent;
import org.unitego.seedoflight.api.volume.SdfOutline;
import org.unitego.seedoflight.api.volume.SdfPlacement;

public final class CutRenderer {
	private CutRenderer() {}

	public static void show(SdfOutline outline, SdfPlacement placement, ParticleOptions fallback) {
		show(outline, placement, fallback, null);
	}

	public static void show(SdfOutline outline, SdfPlacement placement, ParticleOptions fallback, Identifier effect) {
		var game = Minecraft.getInstance();
		if (game.level == null || game.player == null || game.player.distanceToSqr(placement.anchor()) > 64 * 64) return;
		if (NeoForge.EVENT_BUS.post(new CutEvent(outline.program(), placement)).submitted()) return;
		if (effect != null && WorldEffects.play(effect, placement, 20)) return;
		for (var sample : outline.samples()) {
			var point = placement.localToWorld(sample);
			game.level.addParticle(fallback, point.x, point.y, point.z, 0, 0, 0);
		}
	}
}
