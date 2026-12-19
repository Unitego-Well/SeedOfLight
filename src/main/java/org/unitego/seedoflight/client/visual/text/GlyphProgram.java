package org.unitego.seedoflight.client.visual.text;

import java.util.ArrayList;
import java.util.List;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.text.TextEffect;
import org.unitego.seedoflight.api.text.TextLayer;

public record GlyphProgram(List<TextLayer.Shader> layers, int outline, boolean outlinePass) {
	static final TextLayer.Shader GRADIENT = new TextLayer.Shader(SeedOfLight.id("gradient"), 0);
	static final TextLayer.Shader SHINE = new TextLayer.Shader(SeedOfLight.id("shine"), 0);
	static final TextLayer.Shader WAVE = new TextLayer.Shader(SeedOfLight.id("wave"), 0);
	public GlyphProgram { layers = List.copyOf(layers); }
	static GlyphProgram of(List<TextLayer> layers, boolean allowOutline, boolean outlinePass) {
		var shaders = new ArrayList<TextLayer.Shader>();
		int edge = -1;
		for (var layer : layers) {
			if (layer == TextEffect.WAVE) shaders.add(WAVE);
			else if (layer instanceof TextLayer.Outline outline && allowOutline) edge = outline.rgb();
			else if (layer instanceof TextLayer.Shader shader && shader.strength() > 0) shaders.add(shader);
			else if (!outlinePass) {
				if (layer == TextEffect.GRADIENT) shaders.add(GRADIENT);
				else if (layer == TextEffect.SHINE) shaders.add(SHINE);
			}
		}
		return new GlyphProgram(shaders, edge, outlinePass);
	}
}

