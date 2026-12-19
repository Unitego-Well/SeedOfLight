package org.unitego.seedoflight.client.hud;

import net.minecraft.client.gui.Gui.HeartType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.client.ClientHooks;
import org.unitego.seedoflight.api.client.hud.BasicHudRenderer;
import org.unitego.seedoflight.api.combat.CombatAttributes;
import org.unitego.seedoflight.api.combat.CombatResources;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

abstract class StatusBar extends BasicHudRenderer {
	final boolean rationality;
	final StatusGauge gauge;
	private final DecimalFormat number = numberFormat("0.00");
	private final DecimalFormat integer = numberFormat("0");
	float currentValue;
	float maximumValue;

	StatusBar(boolean rationality, int width, int height, int valueWidth) {
		this.rationality = rationality;
		gauge = new StatusGauge(valueWidth);
		setSize(width, height);
	}

	static Identifier sprite(String name) {
		return Identifier.fromNamespaceAndPath("lobecorp", name);
	}

	static DecimalFormat numberFormat(String pattern) {
		var format = new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.ROOT));
		format.setRoundingMode(RoundingMode.HALF_UP);
		return format;
	}

	String format(float value) {
		return value == Math.rint(value) ? integer.format(value) : number.format(value);
	}

	static HeartType heartType(LocalPlayer player) {
		var vanilla = player.hasEffect(MobEffects.POISON) ? HeartType.POISIONED
				: player.hasEffect(MobEffects.WITHER) ? HeartType.WITHERED
				: player.isFullyFrozen() ? HeartType.FROZEN : HeartType.NORMAL;
		return ClientHooks.firePlayerHeartTypeEvent(player, vanilla);
	}

	static int rationalityRow(float value, float maximum) {
		float ratio = maximum > 0 ? value / maximum : 1;
		return ratio >= 0.7F ? 0 : ratio < 1F / 3F ? 1 : 2;
	}

	void samplePlayer(LocalPlayer player, float delta) {
		if (rationality) {
			float maximum = player.getAttribute(CombatAttributes.MAX_RATIONALITY) == null ? 0
					: (float) player.getAttributeValue(CombatAttributes.MAX_RATIONALITY);
			sample(CombatResources.balance(player, Resource.SPIRIT), maximum, delta);
		} else {
			sample(player.getHealth(), player.getMaxHealth(), delta);
		}
	}

	void sample(float value, float maximum, float delta) {
		currentValue = value;
		maximumValue = maximum;
		gauge.advance(gaugeValue(), gaugeMaximum(), delta, isVisible());
	}

	// 理智零点在条的中间，文字和高低阈值仍使用带符号的实际读数。
	float gaugeValue() {
		return rationality ? currentValue + maximumValue : currentValue;
	}

	float gaugeMaximum() {
		return rationality ? 2 * maximumValue : maximumValue;
	}

	void clear() {
		currentValue = 0;
		maximumValue = 0;
		gauge.clear();
	}
}
