package org.unitego.seedoflight.api.text;

import com.mojang.serialization.JsonOps;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextGlyphAnimationTest {
	@Test void loopPreservesFullRotationsAndMirroredScale() {
		var start = new TextGlyphKeyframe(0, Vec3.ZERO, new Vec3(1, 1, 1));
		var end = new TextGlyphKeyframe(8, new Vec3(0, 720, 0), new Vec3(-1, 2, 1));
		var animation = new TextGlyphAnimation(List.of(start, end), true);
		var encoded = TextGlyphAnimation.CODEC.encodeStart(JsonOps.INSTANCE, animation).getOrThrow();
		assertEquals(animation, TextGlyphAnimation.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
		assertEquals(360, animation.sample(12).rotation().y);
		assertEquals(0, animation.sample(4).scale().x);
		assertEquals(2, animation.maxScale());
		assertThrows(IllegalArgumentException.class, () -> new TextGlyphAnimation(List.of(end, start), false));
		assertEquals(TextGlyphAnimation.NONE.sample(0), animation.sample(Double.NaN));
		assertEquals(TextGlyphAnimation.NONE.sample(0), animation.sample(Double.POSITIVE_INFINITY));
	}
}
