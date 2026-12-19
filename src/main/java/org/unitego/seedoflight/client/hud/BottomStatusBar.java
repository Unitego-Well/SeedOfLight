package org.unitego.seedoflight.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.client.hud.ContainerHudRenderer;
import org.unitego.seedoflight.api.client.hud.RectangleHudRenderer;
import org.unitego.seedoflight.api.client.hud.TextHudRenderer;
import org.unitego.seedoflight.api.client.hud.TextureHudRenderer;
import org.unitego.seedoflight.api.combat.CombatShields;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.text.DecimalFormat;

final class BottomStatusBar extends StatusBar {
	private static final int FILL_WIDTH = 78;
	private static final String HEALTH = "hud/bar/health/";
	private static final String MIND = "hud/bar/rationality/";
	private final @Nullable Channel shield;
	private final boolean health;
	private final AbsorptionFlash absorption = new AbsorptionFlash();
	private final DecimalFormat extra = numberFormat("#,##0.00");
	private final TextHudRenderer text = new TextHudRenderer();
	private final ContainerHudRenderer clip = new ContainerHudRenderer();
	private final RectangleHudRenderer trail = new RectangleHudRenderer();
	private final TextureHudRenderer background;
	private final TextureHudRenderer fill;
	private final TextureHudRenderer flash;
	private final TextureHudRenderer highlight;
	private String appearance;

	private BottomStatusBar(boolean rationality, @Nullable Channel shield, String path) {
		super(rationality, !rationality && shield == null ? 90 : 93, !rationality && shield == null ? 9 : 11, FILL_WIDTH);
		this.shield = shield;
		health = !rationality && shield == null;
		appearance = path;
		background = TextureHudRenderer.sprite(sprite(path + "_bottom"));
		background.setSize(getWidth(), getHeight());
		fill = TextureHudRenderer.sprite(sprite(path));
		fill.setSize(FILL_WIDTH, 7);
		clip.setClip(true);
		clip.add(fill);
		flash = TextureHudRenderer.sprite(sprite(health ? HEALTH + "light" : path + "_light"));
		flash.setSize(getWidth(), getHeight());
		highlight = TextureHudRenderer.sprite(sprite(health ? HEALTH + "absorbing" : MIND + "rationality_low_dynamic"));
		highlight.setSize(health ? 80 : 98, health ? 9 : 14);
		text.setAlignment(TextHudRenderer.Alignment.RIGHT);
	}

	static BottomStatusBar health() { return new BottomStatusBar(false, null, HEALTH + "full"); }
	static BottomStatusBar rationality() { return new BottomStatusBar(true, null, MIND + "rationality"); }

	static BottomStatusBar shield(Channel channel) {
		String name = switch (channel) {
			case PHYSICS -> "physic";
			case SPIRIT -> "spirit";
			case EROSION -> "erosion";
			case THE_SOUL -> "soul";
		};
		return new BottomStatusBar(false, channel, "hud/bar/shield/" + name + "_shield_bar");
	}

	void prepare(LocalPlayer player, float delta) {
		if (shield != null) {
			sample(CombatShields.remaining(player, shield), CombatShields.capacity(player, shield), delta);
			return;
		}
		samplePlayer(player, delta);
		if (health) {
			absorption.prepare(player.getAbsorptionAmount(), delta, isVisible());
			if (!isVisible()) return;
			setAppearance(HEALTH + switch (heartType(player)) {
				case POISIONED -> "poisioned";
				case WITHERED -> "withered";
				case FROZEN -> "frozen";
				default -> "full";
			});
		} else {
			setAppearance(MIND + switch (rationalityRow(gauge.getRenderedValue() - maximumValue, maximumValue)) {
				case 0 -> "rationality_tall";
				case 1 -> "rationality_low";
				default -> "rationality";
			});
		}
	}

	private void setAppearance(String path) {
		if (path.equals(appearance)) return;
		appearance = path;
		boolean low = path.equals(MIND + "rationality_low");
		background.setTexture(sprite(path + "_bottom"));
		background.setPosition(low ? -1 : 0, low ? -2 : 0);
		background.setSize(low ? 94 : getWidth(), low ? 14 : getHeight());
		fill.setTexture(sprite(path));
		if (rationality) flash.setTexture(sprite(path + "_light"));
	}

	Component valueText() {
		var value = Component.literal(format(currentValue));
		if (absorption.absorption() > 0) {
			value.append(Component.literal("+" + extra.format(absorption.absorption())).withColor(0xFFE400));
		}
		return value.append("/").append(format(maximumValue));
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
		if (rationality && maximumValue > 0 && currentValue <= -maximumValue) {
			highlight.render(graphics, x - 3, y - 1);
		} else if (shield == null || currentValue > 0) {
			float left = health ? x + 3 : x;
			float top = health ? y + 1 : y + 2;
			background.render(graphics, left, y);
			trail.setSize(gauge.getTrailWidth(), 7);
			trail.setColor(gauge.getTrailColor());
			trail.render(graphics, x + 14 + gauge.getTrailStart(), top);
			clip.setSize(gauge.getFill() * FILL_WIDTH, 7);
			if (clip.getWidth() > 0) clip.render(graphics, x + 14, top);
			if (gauge.isFlashing()) flash.render(graphics, left, y);
			if (health && absorption.absorption() > 0) {
				highlight.setTexture(sprite(HEALTH + (absorption.lightTicks() > 0 ? "absorbing_light" : "absorbing")));
				highlight.render(graphics, x + 13, y);
			}
		}
		text.setText(valueText());
		text.render(graphics, x, y + Minecraft.getInstance().font.lineHeight / 2 - 3);
	}

	@Override void clear() {
		super.clear();
		absorption.clear();
	}
}
