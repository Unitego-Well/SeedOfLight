package org.unitego.seedoflight.client.hud;

import net.minecraft.client.player.LocalPlayer;
import org.unitego.seedoflight.api.client.hud.ContainerHudRenderer;
import org.unitego.seedoflight.api.client.hud.RectangleHudRenderer;
import org.unitego.seedoflight.api.client.hud.TextureHudRenderer;
import org.unitego.seedoflight.api.combat.CombatAttributes;
import org.unitego.seedoflight.api.combat.CombatShields;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;
import org.unitego.seedoflight.client.hud.PlayerHudConfig.Health;
import org.unitego.seedoflight.client.hud.PlayerHudConfig.Style;

final class PlayerStatusPanelHud extends ContainerHudRenderer {
	private static final int AVATAR_SIZE = 50;
	final PlayerAvatar avatar = new PlayerAvatar();
	final PanelStatusBar health = new PanelStatusBar(false);
	final PanelStatusBar rationality = new PanelStatusBar(true);
	private final RectangleHudRenderer soulShield = new RectangleHudRenderer();

	PlayerStatusPanelHud() {
		setPosition(8, 8);
		setAutoSize(true);
		var box = TextureHudRenderer.sprite(StatusBar.sprite("newhud/avatar_box"));
		box.setSize(AVATAR_SIZE, AVATAR_SIZE);
		avatar.setPosition((AVATAR_SIZE - avatar.getWidth()) / 2, (AVATAR_SIZE - avatar.getHeight()) / 2);
		health.setPosition(AVATAR_SIZE, 8);
		soulShield.setSize(AVATAR_SIZE, AVATAR_SIZE);
		add(box);
		add(avatar);
		add(soulShield);
		add(health);
		add(rationality);
	}

	void prepare(LocalPlayer player, PlayerHudConfig config, float delta, boolean shift) {
		avatar.prepare(player);
		int alpha = soulShieldAlpha(player);
		soulShield.setVisible(alpha > 0);
		soulShield.setColor(alpha << 24 | 0xA6DFFF);
		health.setVisible(config.health() == Health.NEW);
		rationality.setVisible(config.rationality() == Style.NEW);
		rationality.setPosition(AVATAR_SIZE, health.isVisible() ? 25 : 8);
		if (health.isVisible()) health.prepare(player, config, delta, shift);
		else health.clear();
		if (rationality.isVisible()) rationality.prepare(player, config, delta, shift);
		else rationality.clear();
	}

	static int soulShieldAlpha(LocalPlayer player) {
		float shield = CombatShields.remaining(player, Channel.THE_SOUL);
		if (shield <= 0 || player.getAttribute(CombatAttributes.MAX_SOUL) == null) return 0;
		float maximum = (float) player.getAttributeValue(CombatAttributes.MAX_SOUL);
		return maximum > 0 ? Math.round(127 * Math.clamp(shield / maximum, 0, 1)) : 0;
	}

	void clear() {
		avatar.clear();
		soulShield.setVisible(false);
		health.clear();
		rationality.clear();
	}
}
