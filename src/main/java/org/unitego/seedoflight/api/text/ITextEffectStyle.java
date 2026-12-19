package org.unitego.seedoflight.api.text;

import java.util.List;
import net.minecraft.network.chat.Style;
import org.jspecify.annotations.Nullable;

public interface ITextEffectStyle {
	@Nullable List<TextLayer> lobecorp$effects();

	Style lobecorp$withEffects(List<TextLayer> effects);

	static ITextEffectStyle of(Style style) {
		return (ITextEffectStyle) (Object) style;
	}
}

