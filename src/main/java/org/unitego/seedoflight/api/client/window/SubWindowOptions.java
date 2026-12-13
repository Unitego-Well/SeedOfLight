package org.unitego.seedoflight.api.client.window;

import java.util.Objects;

public record SubWindowOptions(Space space, int left, int top, int width, int height,
                               boolean transparent, boolean floating, boolean mousePassthrough) {
    public enum Space {
        GUI, DESKTOP
    }

    public SubWindowOptions {
        Objects.requireNonNull(space);
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Sub-window dimensions must be positive");
        }
    }

    public static SubWindowOptions gui(int left, int top, int width, int height) {
        return new SubWindowOptions(Space.GUI, left, top, width, height, true, true, true);
    }

    public static SubWindowOptions desktop(int left, int top, int width, int height) {
        return new SubWindowOptions(Space.DESKTOP, left, top, width, height, true, true, true);
    }

    public SubWindowOptions at(int left, int top) {
        return new SubWindowOptions(space, left, top, width, height, transparent, floating, mousePassthrough);
    }

    public SubWindowOptions sized(int width, int height) {
        return new SubWindowOptions(space, left, top, width, height, transparent, floating, mousePassthrough);
    }
}
