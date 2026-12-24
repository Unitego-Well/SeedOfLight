package org.unitego.seedoflight.client.photon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.client.CutRenderer;
import org.unitego.seedoflight.api.client.WorldEffects;
import org.unitego.seedoflight.api.volume.SdfOutline;
import org.unitego.seedoflight.api.volume.SdfPlacement;
import org.unitego.seedoflight.api.volume.SdfSphere;
import org.unitego.seedoflight.client.photon.PhotonEffects.Player;
import org.unitego.seedoflight.events.client.WorldEffectEvents;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorldEffectsTest {
	private static final Identifier SLASH = Identifier.parse("ego_equipment:slash");
	private static final SdfPlacement PLACEMENT = SdfPlacement.identity();
	private final ClientLevel level = mock(ClientLevel.class, withSettings().mockMaker(MockMakers.INLINE));

	@AfterEach void clear() {
		PhotonEffects.clear();
	}

	@Test void missingPhotonKeepsSlashParticlesAndDurationValidation() {
		assertFalse(ModList.get().isLoaded("photon"));
		assertThrows(IllegalArgumentException.class, () -> WorldEffects.play(SLASH, PLACEMENT, 0));
		var game = mock(Minecraft.class, withSettings().mockMaker(MockMakers.INLINE));
		game.level = level;
		game.player = mock(LocalPlayer.class, withSettings().mockMaker(MockMakers.INLINE));
		var outline = new SdfOutline(new SdfSphere(Vec3.ZERO, 1).compile(), List.of(new Vec3(0.5, 0, 0)));

		try (var client = mockStatic(Minecraft.class, withSettings().mockMaker(MockMakers.INLINE))) {
			client.when(Minecraft::getInstance).thenReturn(game);
			assertFalse(WorldEffects.play(SLASH, PLACEMENT, 20));
			CutRenderer.show(outline, PLACEMENT, ParticleTypes.END_ROD, SLASH);
			verify(level).addParticle(ParticleTypes.END_ROD, 0.5, 0, 0, 0, 0, 0);
			verify(game, never()).getResourceManager();
		}
	}

	@Test void deadlineStartsOneReleaseAndKeepsTheTailUntilItEnds() {
		var game = mock(Minecraft.class, withSettings().mockMaker(MockMakers.INLINE));
		game.level = level;
		var player = mock(Player.class);
		when(level.getGameTime()).thenReturn(40L);
		PhotonEffects.start(level, SLASH, PLACEMENT, 5, player);
		verify(player).emit(PLACEMENT);

		try (var client = mockStatic(Minecraft.class, withSettings().mockMaker(MockMakers.INLINE))) {
			client.when(Minecraft::getInstance).thenReturn(game);
			when(level.getGameTime()).thenReturn(44L);
			WorldEffectEvents.tick(new ClientTickEvent.Post());
			verify(player, never()).destroy(anyBoolean());

			when(level.getGameTime()).thenReturn(45L);
			WorldEffectEvents.tick(new ClientTickEvent.Post());
			verify(player).destroy(false);
			when(level.getGameTime()).thenReturn(46L);
			WorldEffectEvents.tick(new ClientTickEvent.Post());
			verify(player).destroy(false);
			verify(player, never()).destroy(true);

			when(player.ended()).thenReturn(true);
			WorldEffectEvents.tick(new ClientTickEvent.Post());
			WorldEffectEvents.tick(new ClientTickEvent.Post());
			verify(player).destroy(true);
		}
	}

	@Test void anOldHandleCannotReleaseOrResizeAReusedPlayer() {
		var player = mock(Player.class);
		var first = PhotonEffects.start(level, SLASH, PLACEMENT, 100, player);
		first.scale(0.85);
		first.release();
		first.release();
		verify(player).scale(0.85F);
		verify(player).destroy(false);

		PhotonEffects.unload(level);
		var second = PhotonEffects.start(level, SLASH, PLACEMENT, 100, player);
		first.scale(0.95);
		first.release();
		verify(player, never()).scale(0.95F);
		verify(player).destroy(false);
		second.release();
		verify(player, times(2)).destroy(false);
	}

	@Test void unloadTargetsOnlyItsLevelAndReloadReleasesRemainingPlayersOnce() {
		var previous = mock(ClientLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		var old = mock(Player.class);
		var broken = mock(Player.class);
		var current = mock(Player.class);
		doThrow(new IllegalStateException("release")).when(broken).destroy(true);
		PhotonEffects.start(previous, SLASH, PLACEMENT, 20, old);
		PhotonEffects.start(level, SLASH, PLACEMENT, 20, broken);
		PhotonEffects.start(level, SLASH, PLACEMENT, 20, current);
		WorldEffectEvents.unload(new LevelEvent.Unload(previous));
		verify(old).destroy(true);
		verify(current, never()).destroy(anyBoolean());

		var event = mock(AddClientReloadListenersEvent.class);
		WorldEffectEvents.registerReload(event);
		var listener = ArgumentCaptor.forClass(ResourceManagerReloadListener.class);
		verify(event).addListener(eq(Identifier.parse("seed_of_light:world_effects")), listener.capture());
		listener.getValue().onResourceManagerReload(ResourceManager.Empty.INSTANCE);
		verify(old).destroy(true);
		verify(broken).destroy(true);
		verify(current).destroy(true);

		var replacement = mock(Player.class);
		PhotonEffects.start(level, SLASH, PLACEMENT, 20, replacement);
		verify(replacement).emit(PLACEMENT);
		listener.getValue().onResourceManagerReload(ResourceManager.Empty.INSTANCE);
		verify(replacement).destroy(true);
		verify(broken).destroy(true);
		verify(current).destroy(true);
	}

	@Test void partiallyEmittedPlayerIsReleasedAndNeverEntersTheActiveList() {
		var player = mock(Player.class);
		var failure = new NoClassDefFoundError("optional emitter");
		doThrow(failure).when(player).emit(PLACEMENT);
		assertSame(failure, assertThrows(NoClassDefFoundError.class,
				() -> PhotonEffects.start(level, SLASH, PLACEMENT, 20, player)));
		PhotonEffects.clear();
		verify(player).destroy(true);
	}
}
