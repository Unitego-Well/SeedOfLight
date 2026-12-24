package org.unitego.seedoflight.mixin.text;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.unitego.seedoflight.api.text.ITextEffectStyle;

import java.util.Objects;

@Mixin(Style.class)
abstract class TextStyleEqualityMixin {
	@ModifyReturnValue(method = "equals", at = @At("RETURN"))
	private boolean lobecorp$equal(boolean equal, Object other) {
		if (!equal) return false;

		var effects = ((ITextEffectStyle) this).lobecorp$effects();
		return Objects.equals(effects, ((ITextEffectStyle) other).lobecorp$effects());
	}

	@ModifyReturnValue(method = "hashCode", at = @At("RETURN"))
	private int lobecorp$hash(int hash) {
		var effects = ((ITextEffectStyle) this).lobecorp$effects();
		return effects == null ? hash : 31 * hash + effects.hashCode();
	}
}
