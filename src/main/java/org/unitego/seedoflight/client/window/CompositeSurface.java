package org.unitego.seedoflight.client.window;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.resources.Identifier;
import org.unitego.seedoflight.api.client.window.WindowRect;

import java.util.Objects;
import java.util.OptionalInt;

final class CompositeSurface {
    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.parse("seed_of_light:pipeline/sub_window"))
            .withVertexShader(Identifier.parse("seed_of_light:core/sub_window"))
            .withFragmentShader(Identifier.parse("seed_of_light:core/sub_window"))
            .withSampler("WindowTexture")
            .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
            .withCull(false)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .build();

    private CompositeSurface() {}

    static void present(RenderTarget main, RenderTarget source, WindowRect viewport) {
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        try (var pass = encoder.createRenderPass(() -> "Seed of Light sub-window",
                Objects.requireNonNull(main.getColorTextureView()), OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.setViewport(viewport.left(), main.height - viewport.top() - viewport.height(),
                    viewport.width(), viewport.height());
            pass.bindTexture("WindowTexture", Objects.requireNonNull(source.getColorTextureView()),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(0, 3);
        }
    }
}
