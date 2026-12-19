package org.unitego.seedoflight.client.photon;

import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXHelper;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.fx.IEffectExecutor;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.unitego.seedoflight.api.volume.SdfPlacement;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PhotonEffects {
	private static final int MAX_IDLE = 2;
	private static final List<PhotonEffects> ACTIVE = new ArrayList<>();
	private static final Map<Identifier, ArrayDeque<Player>> IDLE = new HashMap<>();
	private final ClientLevel level;
	private final Identifier effect;
	private final long deadline;
	private final Player player;
	private boolean releasing;

	private PhotonEffects(ClientLevel level, Identifier effect, int maxTicks, Player player) {
		this.level = level;
		this.effect = effect;
		this.deadline = level.getGameTime() + maxTicks;
		this.player = player;
	}

	public static boolean play(Minecraft game, Identifier effect, SdfPlacement placement, int maxTicks) {
		var player = borrow(game, effect);
		if (player == null) {
			player = Photon.create(game, effect);
		}
		if (player == null) {
			return false;
		}

		start(game.level, effect, placement, maxTicks, player);
		return true;
	}

	static void start(ClientLevel level, Identifier effect, SdfPlacement placement, int maxTicks, Player player) {
		var playback = new PhotonEffects(level, effect, maxTicks, player);
		try {
			player.emit(placement);
			ACTIVE.add(playback);
		} catch (RuntimeException | LinkageError failure) {
			playback.close();
			throw failure;
		}
	}

	public static void tick() {
		if (!ACTIVE.isEmpty()) {
			var current = Minecraft.getInstance().level;
			ACTIVE.removeIf(playback -> playback.retire(current));
		}
	}

	private boolean retire(ClientLevel current) {
		try {
			if (level == current && !player.ended()) {
				if (!releasing && level.getGameTime() >= deadline) {
					releasing = true;
					if (player instanceof Photon photon) {
						photon.requestRelease();
					} else {
						player.destroy(false);
					}
				}

				return false;
			}
		} catch (RuntimeException | LinkageError failure) {
			LogUtils.getLogger().warn("Cannot update Photon effect {}", effect, failure);
		}

		if (player instanceof Photon photon && photon.canReuse(level)) {
			park(photon);
		} else {
			close();
		}
		return true;
	}

	private static Player borrow(Minecraft game, Identifier id) {
		var queue = IDLE.get(id);
		while (queue != null && !queue.isEmpty()) {
			var player = queue.removeFirst();
			if (player instanceof Photon photon && photon.canBorrow(game.level)) {
				return player;
			}
			close(player);
		}
		if (queue != null && queue.isEmpty()) {
			IDLE.remove(id);
		}
		return null;
	}

	private static void park(Photon photon) {
		try {
			photon.destroy(true);
			var queue = IDLE.computeIfAbsent(photon.id(), _ -> new ArrayDeque<>());
			if (queue.size() >= MAX_IDLE) {
				close(photon);
			} else {
				queue.addLast(photon);
			}
		} catch (RuntimeException | LinkageError failure) {
			LogUtils.getLogger().warn("Cannot reuse Photon effect {}", photon.id(), failure);
			close(photon);
		}
	}

	public static void unload(ClientLevel level) {
		ACTIVE.removeIf(playback -> {
			if (playback.level != level) {
				return false;
			}

			playback.close();
			return true;
		});
		IDLE.values().removeIf(queue -> {
			queue.removeIf(player -> {
				if (!(player instanceof Photon photon) || photon.level() != level) {
					return false;
				}
				close(player);
				return true;
			});
			return queue.isEmpty();
		});
	}

	public static void clear() {
		ACTIVE.forEach(PhotonEffects::close);
		ACTIVE.clear();
		IDLE.values().forEach(queue -> queue.forEach(PhotonEffects::close));
		IDLE.clear();
	}

	private void close() {
		close(player);
	}

	private static void close(Player player) {
		try {
			player.destroy(true);
		} catch (RuntimeException | LinkageError failure) {
			var id = player instanceof Photon photon ? photon.id() : null;
			LogUtils.getLogger().warn("Cannot release Photon effect {}", id, failure);
		}
	}

	interface Player {
		void emit(SdfPlacement placement);
		boolean ended();
		void destroy(boolean force);
	}

	// 缺装时客户端仍会接收事件，只有实际播放才加载 Photon 类型。
	private record Photon(ClientLevel level, Identifier id, FX definition, FXRuntime runtime)
			implements Player, IEffectExecutor {
		private static Player create(Minecraft game, Identifier id) {
			if (game.getResourceManager().getResource(FXHelper.fileLocation(id)).isEmpty()) {
				return null;
			}

			var definition = FXHelper.getFX(id);
			return definition == null ? null : new Photon(game.level, id, definition, definition.createRuntime());
		}

		@Override public ClientLevel getLevel() { return level; }

		@Override public void emit(SdfPlacement placement) {
			var anchor = placement.anchor();
			runtime.root.updatePos(new Vector3f((float) anchor.x, (float) anchor.y, (float) anchor.z));
			runtime.root.updateRotation(placement.rotation());
			runtime.root.updateScale(new Vector3f((float) placement.scale()));
			runtime.emit(this);
		}

		@Override public boolean ended() {
			// 自然退场后 isValid() 立即变为 false，退出段和尾粒子仍由引擎跟踪。
			return !runtime.isTracked() || FXHelper.getCachedFX(id) != definition || runtime.isFinished();
		}

		private boolean canBorrow(ClientLevel current) {
			return level == current && FXHelper.getCachedFX(id) == definition;
		}

		private boolean canReuse(ClientLevel current) {
			return level == current && FXHelper.getCachedFX(id) == definition;
		}

		private void requestRelease() {
			if (runtime.sections().hasRelease()) {
				runtime.sections().release();
			} else {
				runtime.destroy(false);
			}
		}

		@Override public void destroy(boolean force) {
			runtime.destroy(force);
		}
	}
}
