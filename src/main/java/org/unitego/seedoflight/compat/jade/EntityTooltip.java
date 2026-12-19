package org.unitego.seedoflight.compat.jade;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.JadeUI;

import java.util.Locale;

enum EntityTooltip implements IEntityComponentProvider {
	INSTANCE;

	private static final int[] COLORS = {0x00FF00, 0x1E90FF, 0xFFFF00, 0x8A2BE2, 0xFF0000};

	@Override public Identifier getUid() { return EntityInformation.UID; }

	@Override public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
		var data = accessor.getServerData().getCompound(EntityInformation.DATA).orElse(null);
		if (data == null) return;
		int rating = data.getIntOr("danger_level", -1);
		if (rating >= 0 && rating < COLORS.length) {
			tooltip.add(Math.min(1, tooltip.size()), Component.literal(EntityInformation.LEVELS.get(rating)).withColor(COLORS[rating]));
		}
		if (!data.contains("PHYSICS")) return;
		tooltip.add(Component.translatable("jade.lobecorp.resistances"));
		for (var channel : Channel.values()) {
			var name = channel.getSerializedName();
			int color = switch (channel) {
				case PHYSICS -> 0xFF5555;
				case SPIRIT -> 0xFFFFFF;
				case EROSION -> 0xAA00AA;
				case THE_SOUL -> 0x55FFFF;
			};
			tooltip.add(JadeUI.sprite(Identifier.fromNamespaceAndPath("lobecorp", "jade/" + name), 8, 8));
			tooltip.append(Component.translatable("jade.lobecorp." + name, format(data.getDoubleOr(channel.name(), 0))).withColor(color));
		}
		resource(tooltip, data, "rationality", 0xFFFFFF);
		resource(tooltip, data, "soul", 0x55FFFF);
	}

	private static String format(double number) { return String.format(Locale.ROOT, "%.2f", number); }

	private static void resource(ITooltip tooltip, CompoundTag data, String name, int color) {
		if (!data.contains(name)) return;
		tooltip.add(Component.translatable("jade.lobecorp." + name, format(data.getFloatOr(name, 0)),
				format(data.getFloatOr("max_" + name, 0))).withColor(color));
	}
}
