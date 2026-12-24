package org.unitego.seedoflight.mixin.text;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.unitego.seedoflight.client.visual.text.TextPipelineCopy;

import java.util.Map;

@Mixin(RenderSetup.class)
abstract class TextRenderSetupMixin implements TextPipelineCopy {
	@Shadow @Final private Map<String, ?> textures;
	@Shadow @Final private TextureTransform textureTransform;
	@Shadow @Final private OutputTarget outputTarget;
	@Shadow @Final private RenderSetup.OutlineProperty outlineProperty;
	@Shadow @Final private boolean useLightmap;
	@Shadow @Final private boolean useOverlay;
	@Shadow @Final private boolean affectsCrumbling;
	@Shadow @Final private boolean sortOnUpload;
	@Shadow @Final private int bufferSize;
	@Shadow @Final private LayeringTransform layeringTransform;

	@Invoker("<init>")
	public static RenderSetup newRenderSetup(RenderPipeline pipeline, Map<String, ?> textures, boolean useLightmap,
			boolean useOverlay, LayeringTransform layering, OutputTarget output, TextureTransform transform,
			RenderSetup.OutlineProperty outline, boolean crumbling, boolean sort, int size) {
		throw new AssertionError();
	}

	@Override
	public RenderSetup lobecorp$copyPipeline(RenderPipeline replacement) {
		return newRenderSetup(replacement, Map.copyOf(textures), useLightmap, useOverlay, layeringTransform,
				outputTarget, textureTransform, outlineProperty, affectsCrumbling, sortOnUpload, bufferSize);
	}
}
