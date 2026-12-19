package org.unitego.seedoflight.client.hud;

import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;

import java.util.Locale;

record PlayerHudConfig(Health health, Style rationality, Style shields) {
	private static final String PREFIX = "lobecorp.configuration.client.hud";
	private static final ModConfigSpec.EnumValue<Health> HEALTH;
	private static final ModConfigSpec.EnumValue<Style> RATIONALITY;
	private static final ModConfigSpec.EnumValue<Style> SHIELDS;
	static final ModConfigSpec SPEC;

	static {
		var builder = new ModConfigSpec.Builder().translation(PREFIX).push("hud")
				.translation(PREFIX + ".statusBars").push("statusBars");
		HEALTH = builder.translation(PREFIX + ".healthStyle").defineEnum("healthStyle", Health.VANILLA);
		RATIONALITY = builder.translation(PREFIX + ".rationalityStyle").defineEnum("rationalityStyle", Style.DEFAULT);
		SHIELDS = builder.translation(PREFIX + ".shieldStyle").defineEnum("shieldStyle", Style.DEFAULT);
		SPEC = builder.pop(2).build();
	}

	static PlayerHudConfig current() {
		if (!SPEC.isLoaded()) return new PlayerHudConfig(HEALTH.getDefault(), RATIONALITY.getDefault(), SHIELDS.getDefault());
		return new PlayerHudConfig(HEALTH.get(), RATIONALITY.get(), SHIELDS.get());
	}

	boolean inPanel(Channel channel) {
		return shields == Style.NEW && switch (channel) {
			case PHYSICS, EROSION -> health == Health.NEW;
			case SPIRIT -> rationality == Style.NEW;
			case THE_SOUL -> false;
		};
	}

	enum Health implements TranslatableEnum {
		DEFAULT, VANILLA, NEW;

		@Override public Component getTranslatedName() { return translation(this); }
	}

	enum Style implements TranslatableEnum {
		DEFAULT, NEW;

		@Override public Component getTranslatedName() { return translation(this); }
	}

	private static Component translation(Enum<?> style) {
		return Component.translatable(PREFIX + ".style." + style.name().toLowerCase(Locale.ROOT));
	}
}
