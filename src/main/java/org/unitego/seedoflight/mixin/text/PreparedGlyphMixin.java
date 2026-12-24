package org.unitego.seedoflight.mixin.text;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unitego.seedoflight.client.visual.text.GlyphLayers;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.text.ITextEffectStyle;

@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
abstract class PreparedGlyphMixin {
	@Unique private static final String LOBECORP_ACCEPT = "accept(ILnet/minecraft/network/chat/Style;Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;)Z";
	@Unique private Font lobecorp$font;
	@Unique private boolean lobecorp$nativeOutline;
	@Unique private boolean lobecorp$outlinePass;

	@Inject(method = "<init>(Lnet/minecraft/client/gui/Font;FFIIZZ)V", at = @At("RETURN"))
	private void lobecorp$font(Font font, float left, float top, int color, int background, boolean shadow, boolean empty, CallbackInfo callback) {
		lobecorp$font = font;
	}

	@Inject(method = "<init>(Lnet/minecraft/client/gui/Font;FFIZZ)V", at = @At("RETURN"))
	private void lobecorp$outlined(Font font, float left, float top, int color, boolean shadow, boolean empty, CallbackInfo callback) {
		lobecorp$nativeOutline = true;
		lobecorp$outlinePass = !empty;
	}

	@WrapOperation(method = LOBECORP_ACCEPT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/font/glyphs/BakedGlyph;createGlyph(FFIILnet/minecraft/network/chat/Style;FF)Lnet/minecraft/client/gui/font/TextRenderable$Styled;"))
	private TextRenderable.Styled lobecorp$glyph(BakedGlyph glyph, float left, float top, int color, int shadow, Style style, float boldOffset, float shadowOffset, Operation<TextRenderable.Styled> original, @Local(argsOnly = true) int position) {
		var effects = ITextEffectStyle.of(style).lobecorp$effects();
		if (effects == null || effects.isEmpty()) return original.call(glyph, left, top, color, shadow, style, boldOffset, shadowOffset);
		return GlyphLayers.prepare(effects, style, glyph, left, top, color, shadow, position, lobecorp$nativeOutline, lobecorp$outlinePass,
				(px, py, tint, shade) -> original.call(glyph, px, py, tint, shade, style, boldOffset, shadowOffset),
				() -> ((FontProviderAccess) lobecorp$font).lobecorp$provider().effect());
	}
}
