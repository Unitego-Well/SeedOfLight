package org.unitego.seedoflight.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.GuiLayer;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.client.hud.ContainerHudRenderer;
import org.unitego.seedoflight.api.combat.CombatShields;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;
import org.unitego.seedoflight.client.hud.PlayerHudConfig.Health;
import org.unitego.seedoflight.client.hud.PlayerHudConfig.Style;

import java.util.EnumMap;

final class PlayerStatusHud extends ContainerHudRenderer implements GuiLayer {
	private static final Identifier STATUS = Identifier.fromNamespaceAndPath("lobecorp", "player_status_hud");
	private static final Identifier TOP_LEFT = Identifier.fromNamespaceAndPath("lobecorp", "event_hud");
	private static final int GAP = 2;
	final PlayerStatusPanelHud panel = new PlayerStatusPanelHud();
	final BottomStatusBar health = BottomStatusBar.health();
	final BottomStatusBar rationality = BottomStatusBar.rationality();
	private final EnumMap<Channel, BottomStatusBar> shields = new EnumMap<>(Channel.class);
	private @Nullable ClientLevel level;
	private @Nullable LocalPlayer player;

	PlayerStatusHud() {
		add(health);
		add(rationality);
		for (var channel : Channel.values()) {
			var bar = BottomStatusBar.shield(channel);
			shields.put(channel, bar);
			add(bar);
		}
	}

	void register(RegisterGuiLayersEvent event) {
		event.registerAbove(VanillaGuiLayers.PLAYER_HEALTH, STATUS, this);
		event.wrapLayer(VanillaGuiLayers.PLAYER_HEALTH, original -> (graphics, delta) -> {
			if (vanillaHearts(Minecraft.getInstance().player, PlayerHudConfig.current())) {
				original.render(graphics, delta);
			}
		});
		event.wrapLayer(VanillaGuiLayers.ARMOR_LEVEL, original -> (graphics, delta) -> {
			var player = Minecraft.getInstance().player;
			var pose = graphics.pose();
			pose.pushMatrix();
			try {
				if (survival(player)) {
					int offset = positionBars(player, PlayerHudConfig.current(), graphics.guiWidth(), graphics.guiHeight());
					pose.translate(0, -offset);
				}
				original.render(graphics, delta);
			} finally {
				pose.popMatrix();
			}
		});
		event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, TOP_LEFT, this::renderPanel);
	}

	void synchronizeSession(@Nullable ClientLevel nextLevel, @Nullable LocalPlayer nextPlayer) {
		if (level == nextLevel && player == nextPlayer) return;
		level = nextLevel;
		player = nextPlayer;
		health.clear();
		rationality.clear();
		shields.values().forEach(BottomStatusBar::clear);
		panel.clear();
	}

	private static boolean survival(@Nullable LocalPlayer player) {
		return player != null && !player.isSpectator() && !player.isCreative();
	}

	static boolean vanillaHearts(@Nullable LocalPlayer player, PlayerHudConfig config) {
		return config.health() == Health.VANILLA || !survival(player);
	}

	boolean visible(boolean hideGui) {
		return !hideGui && level != null && player != null && !player.isSpectator();
	}

	private void renderPanel(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		var game = Minecraft.getInstance();
		synchronizeSession(game.level, game.player);
		if (!visible(game.options.hideGui)) return;
		panel.prepare(player, PlayerHudConfig.current(), game.isPaused() ? 0 : delta.getRealtimeDeltaTicks(),
				game.hasShiftDown());
		panel.render(graphics);
	}

	@Override
	public void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		var game = Minecraft.getInstance();
		synchronizeSession(game.level, game.player);
		if (!visible(game.options.hideGui)) return;
		prepare(player, PlayerHudConfig.current(), graphics.guiWidth(), graphics.guiHeight(),
				game.isPaused() ? 0 : delta.getRealtimeDeltaTicks());
		super.render(graphics);
	}

	void prepare(LocalPlayer player, PlayerHudConfig config, int width, int height, float delta) {
		setSize(width, height);
		positionBars(player, config, width, height);
		health.prepare(player, delta);
		rationality.prepare(player, delta);
		for (var shield : shields.values()) shield.prepare(player, delta);
	}

	/// 绘制和护甲包装都按本帧可见条计算，护甲不依赖之前的绘制是否被取消。
	int positionBars(LocalPlayer player, PlayerHudConfig config, int width, int height) {
		boolean survival = survival(player);
		int left = width / 2 - 105;
		int bottom = height - 30 + (player.isCreative() ? 5 : config.health() == Health.VANILLA ? -10 : 0);
		int top = place(health, survival && config.health() == Health.DEFAULT, left, bottom);
		top = place(rationality, !player.isSpectator() && config.rationality() == Style.DEFAULT, left, top);
		for (var entry : shields.entrySet()) {
			var channel = entry.getKey();
			boolean visible = survival && !config.inPanel(channel) && player.hasEffect(CombatShields.effect(channel));
			top = place(entry.getValue(), visible, left, top);
		}
		return survival ? Math.max(0, bottom - top - GAP) + 1 : 0;
	}

	private static int place(BottomStatusBar bar, boolean visible, int left, int bottom) {
		bar.setVisible(visible);
		if (!visible) return bottom;
		int top = bottom - (int) bar.getHeight();
		bar.setPosition(left, top);
		return top - GAP;
	}
}
