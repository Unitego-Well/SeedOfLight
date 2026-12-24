package org.unitego.seedoflight.mixin.text;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.unitego.seedoflight.client.visual.text.GlyphLayers;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.text.ITextEffectStyle;

@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
abstract class GlyphDecorationMixin {
	@Unique private static final String LOBECORP_DECORATE = "accept(ILnet/minecraft/network/chat/Style;Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;)Z";

	@WrapOperation(method = LOBECORP_DECORATE, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/font/glyphs/EffectGlyph;createEffect(FFFFFIIF)Lnet/minecraft/client/gui/font/TextRenderable;"))
	private TextRenderable lobecorp$line(EffectGlyph glyph, float left, float top, float right, float bottom, float depth, int color, int shadow, float shadowOffset, Operation<TextRenderable> original, @Local(argsOnly = true) Style style, @Local(argsOnly = true) int position) {
		var effects = ITextEffectStyle.of(style).lobecorp$effects();
		var line = original.call(glyph, left, top, right, bottom, depth, color, shadow, shadowOffset);
		return effects == null || effects.isEmpty() ? line : GlyphLayers.decoration(line, style, effects, position);
	}
}
