package org.unitego.seedoflight.api.client.window;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Objects;

public record SubWindowRenderContext(RenderTarget target, SubWindowOptions options, Frame frame) {
    public record Frame(long number, long timeNanos, float partialTick, int guiScale) {}

    public void clear(int argb) {
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                Objects.requireNonNull(target.getColorTexture()), argb,
                Objects.requireNonNull(target.getDepthTexture()), 1.0);
    }
}
