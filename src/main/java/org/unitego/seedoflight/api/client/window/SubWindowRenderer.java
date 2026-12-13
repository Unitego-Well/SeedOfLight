package org.unitego.seedoflight.api.client.window;

@FunctionalInterface
public interface SubWindowRenderer {
    void render(SubWindowRenderContext context);
}
