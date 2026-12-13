package org.unitego.seedoflight.api.client.window;

import org.unitego.seedoflight.client.window.SubWindowManager;

public interface SubWindow extends AutoCloseable {
    static SubWindow open(SubWindowOptions options, SubWindowRenderer renderer) {
        return SubWindowManager.open(options, renderer);
    }

    static SubWindow layer(int order, SubWindowOptions options, SubWindowLayer content) {
        return SubWindowManager.layer(order, options, content);
    }

    SubWindowOptions options();

    void configure(SubWindowOptions options);

    default void move(int left, int top) {
        configure(options().at(left, top));
    }

    default void resize(int width, int height) {
        configure(options().sized(width, height));
    }

    void setVisible(boolean visible);

    boolean isVisible();

    Mode mode();

    @Override
    void close();

    enum Mode {
        SUSPENDED, NATIVE, COMPOSITE, CLOSED
    }
}
