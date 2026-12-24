package org.unitego.seedoflight.mixin.text;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.neoforged.neoforge.client.extensions.IVertexConsumerExtension;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.unitego.seedoflight.client.visual.text.GlyphAttribute;
import org.unitego.seedoflight.client.visual.text.GlyphAttributeSink;

@Mixin(BufferBuilder.class)
abstract class GlyphBufferMixin implements GlyphAttributeSink, IVertexConsumerExtension {
	@Shadow private long beginElement(VertexFormatElement element) { throw new AssertionError(); }

	@Override public VertexConsumer misc(VertexFormatElement element, int... values) {
		var attribute = GlyphAttribute.Lookup.find(element);
		if (attribute != null && values.length == 4) {
			lobecorp$glyphAttribute(attribute, Float.intBitsToFloat(values[0]), Float.intBitsToFloat(values[1]), Float.intBitsToFloat(values[2]), Float.intBitsToFloat(values[3]));
		}
		return (VertexConsumer) (Object) this;
	}

	@Override public void lobecorp$glyphAttribute(GlyphAttribute attribute, float first, float second, float third, float fourth) {
		long address = beginElement(attribute.element());
		if (address == -1L) return;

		MemoryUtil.memPutFloat(address, first);
		MemoryUtil.memPutFloat(address + 4, second);
		MemoryUtil.memPutFloat(address + 8, third);
		MemoryUtil.memPutFloat(address + 12, fourth);
	}
}
