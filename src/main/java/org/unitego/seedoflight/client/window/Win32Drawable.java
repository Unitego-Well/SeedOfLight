package org.unitego.seedoflight.client.window;

import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.WGL;
import org.lwjgl.opengl.WGLEXTSwapControl;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.windows.GDI32;
import org.lwjgl.system.windows.PIXELFORMATDESCRIPTOR;
import org.lwjgl.system.windows.User32;
import org.unitego.seedoflight.api.client.window.WindowRect;

import static org.lwjgl.opengl.GL33C.*;

final class Win32Drawable implements AutoCloseable {
	private final long hwnd;
	private final long dc;
	private final long context;
	private final int reader;
	private boolean initialized;

	static boolean supported() {
		return WGL.wglGetCurrentContext(null) != 0 && WGL.wglGetCurrentDC() != 0
				&& GL.getCapabilitiesWGL().WGL_EXT_swap_control;
	}

	Win32Drawable(long handle) {
		context = WGL.wglGetCurrentContext(null);
		long main = WGL.wglGetCurrentDC();
		hwnd = GLFWNativeWin32.glfwGetWin32Window(handle);
		dc = User32.GetDC(hwnd);
		if (dc == 0) throw new IllegalStateException("No overlay device context");
		try (var stack = MemoryStack.stackPush()) {
			int format = GDI32.GetPixelFormat(null, main);
			var description = PIXELFORMATDESCRIPTOR.calloc(stack);
			if (format <= 0 || GDI32.DescribePixelFormat(null, main, format, description) == 0
					|| description.cAlphaBits() < 8 || !GDI32.SetPixelFormat(null, dc, format, description)) {
				throw new IllegalStateException("Incompatible overlay pixel format");
			}
			reader = glGenFramebuffers();
		} catch (RuntimeException | Error failure) {
			User32.ReleaseDC(hwnd, dc);
			throw failure;
		}
	}

	private void bind() {
		if (!WGL.wglMakeCurrent(null, dc, context)) throw new IllegalStateException("Cannot bind overlay drawable");
		if (!initialized) {
			if (!WGLEXTSwapControl.wglSwapIntervalEXT(0)) throw new IllegalStateException("Cannot disable overlay vsync");
			initialized = true;
		}
	}

	private void restore(long main) {
		if (!WGL.wglMakeCurrent(null, main, context)) throw new IllegalStateException("Cannot restore game drawable");
	}

	void checkCompatibility() {
		long main = WGL.wglGetCurrentDC();
		int interval = WGLEXTSwapControl.wglGetSwapIntervalEXT();
		int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
		try {
			bind();
			glBindFramebuffer(GL_DRAW_FRAMEBUFFER, 0);
			if (!glGetBoolean(GL_DOUBLEBUFFER) || glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,
					GL_BACK_LEFT, GL_FRAMEBUFFER_ATTACHMENT_ALPHA_SIZE) < 8) {
				throw new IllegalStateException("Overlay requires a double-buffered RGBA drawable");
			}
		} finally {
			restore(main);
			glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
			if (interval != WGLEXTSwapControl.wglGetSwapIntervalEXT()) {
				WGLEXTSwapControl.wglSwapIntervalEXT(interval);
				throw new IllegalStateException("Overlay and game share a swap interval");
			}
		}
	}

	void present(int texture, int width, int height, WindowRect viewport, WindowRect game) {
		long main = WGL.wglGetCurrentDC();
		if (context != WGL.wglGetCurrentContext(null) || main == 0) throw new IllegalStateException("Lost owner context");
		int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
		int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
		boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
		boolean srgb = glIsEnabled(GL_FRAMEBUFFER_SRGB);
		try (var stack = MemoryStack.stackPush()) {
			var mask = stack.malloc(4);
			glGetBooleanv(GL_COLOR_WRITEMASK, mask);
			try {
				bind();
				if (scissor) glDisable(GL_SCISSOR_TEST);
				if (srgb) glDisable(GL_FRAMEBUFFER_SRGB);
				glColorMask(true, true, true, true);
				glBindFramebuffer(GL_DRAW_FRAMEBUFFER, 0);
				NativeSurface.copy(reader, texture, width, height, viewport, game);
				if (!GDI32.SwapBuffers(null, dc)) throw new IllegalStateException("Overlay swap failed");
			} finally {
				restore(main);
				glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
				glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
				glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
				if (scissor) glEnable(GL_SCISSOR_TEST);
				if (srgb) glEnable(GL_FRAMEBUFFER_SRGB);
			}
		}
	}

	@Override
	public void close() {
		try {
			glDeleteFramebuffers(reader);
		} finally {
			User32.ReleaseDC(hwnd, dc);
		}
	}
}
