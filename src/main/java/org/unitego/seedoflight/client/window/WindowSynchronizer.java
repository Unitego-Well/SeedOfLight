package org.unitego.seedoflight.client.window;

import net.minecraft.client.Minecraft;
import org.lwjgl.system.MemoryStack;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.client.window.WindowRect;

import static org.lwjgl.glfw.GLFW.*;

final class WindowSynchronizer {
    private WindowSynchronizer() {}

    static WindowLayout snapshot(Minecraft client) {
        var window = client.getWindow();
        var main = client.getMainRenderTarget();
        long handle = window.handle();
        boolean positioned = glfwGetPlatform() != GLFW_PLATFORM_WAYLAND;
        long monitor = glfwGetWindowMonitor(handle);
        try (var stack = MemoryStack.stackPush()) {
            var first = stack.callocInt(1);
            var second = stack.callocInt(1);
            if (positioned) {
                glfwGetWindowPos(handle, first, second);
            }
            int left = first.get(0);
            int top = second.get(0);
            glfwGetWindowSize(handle, first, second);
            var bounds = new WindowRect(left, top, first.get(0), second.get(0));
            glfwGetFramebufferSize(handle, first, second);
            boolean active = window.isFocused() && glfwGetWindowAttrib(handle, GLFW_FOCUSED) == GLFW_TRUE
                    && glfwGetWindowAttrib(handle, GLFW_ICONIFIED) == GLFW_FALSE
                    && !client.gameRenderer.getGameRenderState().windowRenderState.isMinimized
                    && bounds.width() > 0 && bounds.height() > 0 && first.get(0) > 0 && second.get(0) > 0
                    && main.width > 0 && main.height > 0;
            boolean nativeSupported = SeedOfLight.STANDALONE && positioned && glfwGetCurrentContext() == handle;
            boolean maximized = glfwGetWindowAttrib(handle, GLFW_MAXIMIZED) == GLFW_TRUE;
            var work = nativeSupported && monitor == 0 && !maximized ? workArea(stack, bounds) : WindowRect.EMPTY;
            return new WindowLayout(bounds, main.width, main.height, window.getGuiScale(), active,
                    nativeSupported, monitor != 0, maximized, work);
        }
    }

    private static WindowRect workArea(MemoryStack stack, WindowRect bounds) {
        var monitors = glfwGetMonitors();
        if (monitors == null) return WindowRect.EMPTY;
        var left = stack.mallocInt(1);
        var top = stack.mallocInt(1);
        var width = stack.mallocInt(1);
        var height = stack.mallocInt(1);
        long best = 0;
        var selected = WindowRect.EMPTY;
        while (monitors.hasRemaining()) {
            glfwGetMonitorWorkarea(monitors.get(), left, top, width, height);
            if (width.get(0) <= 2 || height.get(0) <= 2) continue;
            var work = new WindowRect(left.get(0) + 1, top.get(0) + 1, width.get(0) - 2, height.get(0) - 2);
            long overlap = bounds.intersect(work).area();
            if (overlap > best) {
                selected = work;
                best = overlap;
            }
        }
        return selected;
    }
}
