package org.unitego.seedoflight.client.window;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.WGL;
import org.lwjgl.opengl.WGLEXTSwapControl;
import org.lwjgl.system.MemoryStack;
import org.unitego.seedoflight.api.client.window.WindowRect;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

@Tag("external-runtime")
@EnabledOnOs(OS.WINDOWS)
@EnabledIfSystemProperty(named = "seedOfLight.test.offscreenWindow", matches = "true")
class Win32DrawableTest {
	@Test
	void switchingDrawablesRestoresOwnerAndFramebufferState() throws ReflectiveOperationException {
		assertTrue(glfwInit());
		glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
		glfwWindowHint(GLFW_FOCUSED, GLFW_FALSE);
		glfwWindowHint(GLFW_FOCUS_ON_SHOW, GLFW_FALSE);
		glfwWindowHint(GLFW_CENTER_CURSOR, GLFW_FALSE);
		glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
		glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
		glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
		long owner = glfwCreateWindow(256, 160, "Hidden drawable test", 0, 0);
		try {
			assertNotEquals(0L, owner);
			assertEquals(GLFW_FALSE, glfwGetWindowAttrib(owner, GLFW_VISIBLE));
			assertEquals(GLFW_FALSE, glfwGetWindowAttrib(owner, GLFW_FOCUSED));
			glfwMakeContextCurrent(owner);
			var capabilities = GL.createCapabilities();
			glfwSwapInterval(1);
			long main = WGL.wglGetCurrentDC();
			long context = WGL.wglGetCurrentContext(null);
			var game = new WindowRect(0, 0, 256, 160);
			var area = new WindowRect(20, 20, 128, 96);
			NativeSurface.checkCompatibility(area);
			var drawable = NativeSurface.class.getDeclaredField("drawable");
			drawable.setAccessible(true);
			int texture = glGenTextures();
			int framebuffer = glGenFramebuffers();
			glBindTexture(GL_TEXTURE_2D, texture);
			glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
			glEnable(GL_SCISSOR_TEST);
			glEnable(GL_FRAMEBUFFER_SRGB);
			glColorMask(false, true, false, true);
			for (int cycle = 0; cycle < 3; cycle++) {
				try (var surface = NativeSurface.create(area); var stack = MemoryStack.stackPush()) {
					assertNotNull(drawable.get(surface));
					var mask = stack.malloc(4);
					for (int frame = 0; frame < 60; frame++) {
						int extra = frame / 15 * 16;
						var bounds = new WindowRect(20 + frame, 20, 128 + extra, 96 + extra);
						surface.prepare(bounds, 4096);
						if (frame % 15 == 0) {
							glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, surface.width(), surface.height(), 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
							glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
						}
						surface.present(texture, new WindowRect(-64, -32, bounds.width(), bounds.height()), game);
						assertEquals(owner, glfwGetCurrentContext());
						assertSame(capabilities, GL.getCapabilities());
						assertEquals(context, WGL.wglGetCurrentContext(null));
						assertEquals(main, WGL.wglGetCurrentDC());
						assertEquals(framebuffer, glGetInteger(GL_READ_FRAMEBUFFER_BINDING));
						assertEquals(framebuffer, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
						assertTrue(glIsEnabled(GL_SCISSOR_TEST));
						assertTrue(glIsEnabled(GL_FRAMEBUFFER_SRGB));
						glGetBooleanv(GL_COLOR_WRITEMASK, mask);
						assertTrue(mask.get(0) == 0 && mask.get(1) != 0 && mask.get(2) == 0 && mask.get(3) != 0);
						assertEquals(1, WGLEXTSwapControl.wglGetSwapIntervalEXT());
						assertEquals(GL_NO_ERROR, glGetError());
						glfwPollEvents();
					}
				}
			}
			glDeleteFramebuffers(framebuffer);
			glDeleteTextures(texture);
		} finally {
			glfwMakeContextCurrent(0);
			GL.setCapabilities(null);
			if (owner != 0) glfwDestroyWindow(owner);
			glfwTerminate();
		}
	}
}
