package org.unitego.seedoflight.mixin.text;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.text.ITextEffectStyle;
import org.unitego.seedoflight.api.text.TextLayer;

import java.util.List;

@Mixin(Style.class)
abstract class TextStyleMixin implements ITextEffectStyle {
	@Unique private List<TextLayer> lobecorp$effects;

	@Override
	public List<TextLayer> lobecorp$effects() { return lobecorp$effects; }

	@Override
	public Style lobecorp$withEffects(List<TextLayer> effects) {
		Style copy = ((Style) (Object) this).applyFormats();
		((TextStyleMixin) (Object) copy).lobecorp$effects = List.copyOf(effects);
		return copy;
	}

	@ModifyExpressionValue(method = {"withColor", "withShadowColor", "withBold", "withItalic", "withUnderlined", "withStrikethrough", "withObfuscated", "withClickEvent", "withHoverEvent", "withInsertion", "withFont", "applyFormat", "applyLegacyFormat", "applyFormats"}, at = @At(value = "NEW", target = "net/minecraft/network/chat/Style"))
	private Style lobecorp$carry(Style created) {
		((TextStyleMixin) (Object) created).lobecorp$effects = lobecorp$effects;
		return created;
	}

	@ModifyExpressionValue(method = "applyTo", at = @At(value = "NEW", target = "net/minecraft/network/chat/Style"))
	private Style lobecorp$inherit(Style created, Style parent) {
		((TextStyleMixin) (Object) created).lobecorp$effects = lobecorp$effects != null ? lobecorp$effects : ITextEffectStyle.of(parent).lobecorp$effects();
		return created;
	}
}
