package org.unitego.seedoflight.client.window;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.User32;
import com.mojang.logging.LogUtils;
import org.unitego.seedoflight.api.client.window.WindowRect;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

final class NativeSurface implements AutoCloseable {
    private final long handle;
    private final GLCapabilities capabilities;
    private final int reader;
    private final Win32Drawable drawable;
    private static boolean legacyOnly;
    private static boolean checked;
    private WindowRect bounds;
    private boolean shown;
    private int width;
    private int height;

    static void checkCompatibility(WindowRect work) {
        if (checked || !supportsDirect()) return;
        checked = true;
        long started = System.nanoTime();
        var bounds = new WindowRect(work.left(), work.top(), 1, 1);
        try (var probe = create(bounds, glfwGetCurrentContext(), true)) {
            probe.drawable.checkCompatibility();
        } catch (RuntimeException | LinkageError failure) {
            legacyOnly = true;
            LogUtils.getLogger().warn("Cannot reuse the game context for transparent windows", failure);
        } finally {
            LogUtils.getLogger().debug("Overlay compatibility check took {} ms", (System.nanoTime() - started) / 1e6);
        }
    }

    private static boolean supportsDirect() {
        long owner = glfwGetCurrentContext();
        if (!legacyOnly && Platform.get() == Platform.WINDOWS
                && glfwGetWindowAttrib(owner, GLFW_CONTEXT_CREATION_API) == GLFW_NATIVE_CONTEXT_API) {
            try {
                return Win32Drawable.supported();
            } catch (RuntimeException | LinkageError failure) {
                legacyOnly = true;
                LogUtils.getLogger().warn("Cannot query WGL support", failure);
            }
        }
        return false;
    }

    static NativeSurface create(WindowRect bounds) {
        long owner = glfwGetCurrentContext();
        if (supportsDirect()) {
            try {
                return create(bounds, owner, true);
            } catch (RuntimeException | LinkageError failure) {
                legacyOnly = true;
                LogUtils.getLogger().warn("Falling back to shared GLFW context", failure);
            }
        }
        return create(bounds, owner, false);
    }

    private static NativeSurface create(WindowRect bounds, long owner, boolean direct) {
        long handle;
        glfwDefaultWindowHints();
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_FOCUSED, GLFW_FALSE);
            glfwWindowHint(GLFW_FOCUS_ON_SHOW, GLFW_FALSE);
            glfwWindowHint(GLFW_CENTER_CURSOR, GLFW_FALSE);
            glfwWindowHint(GLFW_DECORATED, GLFW_FALSE);
            glfwWindowHint(GLFW_RESIZABLE, GLFW_FALSE);
            glfwWindowHint(GLFW_FLOATING, Platform.get() == Platform.WINDOWS ? GLFW_FALSE : GLFW_TRUE);
            glfwWindowHint(GLFW_MOUSE_PASSTHROUGH, GLFW_TRUE);
            glfwWindowHint(GLFW_TRANSPARENT_FRAMEBUFFER, GLFW_TRUE);
            if (direct) {
                glfwWindowHint(GLFW_POSITION_X, bounds.left());
                glfwWindowHint(GLFW_POSITION_Y, bounds.top());
                glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API);
            } else {
                for (int hint : new int[]{GLFW_CONTEXT_VERSION_MAJOR, GLFW_CONTEXT_VERSION_MINOR, GLFW_OPENGL_PROFILE,
                        GLFW_OPENGL_FORWARD_COMPAT, GLFW_CONTEXT_CREATION_API}) {
                    glfwWindowHint(hint, glfwGetWindowAttrib(owner, hint));
                }
            }
            handle = glfwCreateWindow(bounds.width(), bounds.height(), "Seed of Light", 0, direct ? 0 : owner);
        } finally {
            glfwDefaultWindowHints();
        }
        if (handle == 0) throw new IllegalStateException("Cannot create shared GLFW window");
        try {
            if (glfwGetWindowAttrib(handle, GLFW_TRANSPARENT_FRAMEBUFFER) != GLFW_TRUE) {
                throw new IllegalStateException("Transparent window unavailable");
            }
            if (Platform.get() == Platform.WINDOWS) attachOwner(handle, owner);
            return new NativeSurface(handle, bounds, direct);
        } catch (RuntimeException | Error failure) {
            glfwDestroyWindow(handle);
            throw failure;
        }
    }

    private static void attachOwner(long window, long owner) {
        long hwnd = GLFWNativeWin32.glfwGetWin32Window(window);
        long parent = GLFWNativeWin32.glfwGetWin32Window(owner);
        int ownerIndex = -8;
        User32.SetWindowLongPtr(null, hwnd, ownerIndex, parent);
        if (User32.GetWindowLongPtr(hwnd, ownerIndex) != parent) {
            throw new IllegalStateException("Cannot attach overlay to game window");
        }
        long style = User32.GetWindowLongPtr(hwnd, User32.GWL_EXSTYLE);
        User32.SetWindowLongPtr(null, hwnd, User32.GWL_EXSTYLE,
                (style | User32.WS_EX_TOOLWINDOW | User32.WS_EX_NOACTIVATE) & ~User32.WS_EX_APPWINDOW);
    }

    private NativeSurface(long handle, WindowRect bounds, boolean direct) {
        this.handle = handle;
        this.bounds = bounds;
        if (direct) {
            drawable = new Win32Drawable(handle);
            capabilities = null;
            reader = 0;
            return;
        }
        glfwSetWindowPos(handle, bounds.left(), bounds.top());
        drawable = null;
        long previous = glfwGetCurrentContext();
        var previousCapabilities = GL.getCapabilities();
        try {
            activate();
            capabilities = GL.createCapabilities();
            glfwSwapInterval(0);
            reader = glGenFramebuffers();
        } finally {
            glfwMakeContextCurrent(previous);
            GL.setCapabilities(previousCapabilities);
        }
    }

    private void activate() {
        glfwMakeContextCurrent(handle);
        if (glfwGetCurrentContext() != handle) throw new IllegalStateException("Cannot activate sub-window");
    }

    WindowRect bounds() { return bounds; }

    boolean shouldClose() {
        return glfwWindowShouldClose(handle);
    }

    void moveTo(int left, int top) {
        if (left == bounds.left() && top == bounds.top()) return;
        glfwSetWindowPos(handle, left, top);
        bounds = new WindowRect(left, top, bounds.width(), bounds.height());
    }

    void prepare(WindowRect next, int limit) {
        if (width > 0 && height > 0 && bounds.equals(next) && drawable != null && width <= limit && height <= limit) return;
        if (bounds.width() != next.width() || bounds.height() != next.height()) {
            hide();
            glfwSetWindowSize(handle, next.width(), next.height());
        }
        moveTo(next.left(), next.top());
        bounds = next;
        try (var stack = MemoryStack.stackPush()) {
            var horizontal = stack.mallocInt(1);
            var vertical = stack.mallocInt(1);
            glfwGetFramebufferSize(handle, horizontal, vertical);
            width = horizontal.get(0);
            height = vertical.get(0);
        }
        if (width < 1 || height < 1 || width > limit || height > limit) {
            throw new IllegalStateException("Invalid sub-window framebuffer size: " + width + "x" + height);
        }
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    void present(int texture, WindowRect viewport, WindowRect game) {
        if (drawable != null) {
            try {
                drawable.present(texture, width, height, viewport, game);
            } catch (RuntimeException failure) {
                legacyOnly = true;
                throw failure;
            }
            return;
        }
        long previous = glfwGetCurrentContext();
        var previousCapabilities = GL.getCapabilities();
        long written = signal();
        long consumed = 0;
        try {
            activate();
            GL.setCapabilities(capabilities);
            glWaitSync(written, 0, GL_TIMEOUT_IGNORED);
            copy(reader, texture, width, height, viewport, game);
            consumed = signal();
            glfwSwapBuffers(handle);
        } finally {
            glfwMakeContextCurrent(previous);
            GL.setCapabilities(previousCapabilities);
            glDeleteSync(written);
            if (consumed != 0) {
                glWaitSync(consumed, 0, GL_TIMEOUT_IGNORED);
                glDeleteSync(consumed);
            }
        }
    }

    static void copy(int reader, int texture, int width, int height, WindowRect viewport, WindowRect game) {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, reader);
        try {
            glFramebufferTexture2D(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
            if (glCheckFramebufferStatus(GL_READ_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("Cannot read shared texture");
            }
            var inner = viewport.intersect(game);
            if (inner.empty()) {
                copyStrip(0, 0, width, height);
            } else {
                double scaleX = (double) width / viewport.width();
                double scaleY = (double) height / viewport.height();
                int left = (int) Math.round((inner.left() - viewport.left()) * scaleX);
                int top = (int) Math.round((inner.top() - viewport.top()) * scaleY);
                int right = (int) Math.round((inner.right() - viewport.left()) * scaleX);
                int bottom = (int) Math.round((inner.bottom() - viewport.top()) * scaleY);
                try (var stack = MemoryStack.stackPush()) {
                    glClearBufferfv(GL_COLOR, 0, stack.callocFloat(4));
                }
                copyStrip(0, 0, width, height - bottom);
                copyStrip(0, height - top, width, height);
                copyStrip(0, height - bottom, left, height - top);
                copyStrip(right, height - bottom, width, height - top);
            }
        } finally {
            glFramebufferTexture2D(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, 0, 0);
        }
    }

    private static void copyStrip(int left, int bottom, int right, int top) {
        if (left >= right || bottom >= top) return;
        glBlitFramebuffer(left, bottom, right, top, left, bottom, right, top, GL_COLOR_BUFFER_BIT, GL_NEAREST);
    }

    private static long signal() {
        long fence = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        if (fence == 0) {
            glFinish();
            throw new IllegalStateException("Cannot synchronize sub-window");
        }
        glFlush();
        return fence;
    }

    void show() {
        if (!shown) {
            glfwShowWindow(handle);
            shown = true;
        }
    }

    void hide() {
        if (shown) {
            glfwHideWindow(handle);
            shown = false;
        }
    }

    @Override
    public void close() {
        try {
            if (drawable != null) drawable.close();
        } finally {
            glfwDestroyWindow(handle);
        }
    }
}
