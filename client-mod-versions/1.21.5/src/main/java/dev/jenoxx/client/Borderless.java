package dev.jenoxx.client;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/**
 * Borderless Fullscreen: Fenster ohne Rahmen genau so gross wie der Monitor.
 * Beim Wechsel auf einen anderen Bildschirm (Alt+Tab, zweiter Monitor) bleibt das Spiel sichtbar.
 */
public final class Borderless {
	private static boolean active;
	private static boolean applying;
	private static int oldX, oldY, oldW, oldH;

	private Borderless() {}

	public static boolean active() {
		return active;
	}

	public static void tick(Minecraft mc) {
		boolean want = Settings.BORDERLESS.enabled;
		if (want != active) {
			apply(mc, want);
		}
	}

	private static void apply(Minecraft mc, boolean on) {
		Window w = mc.getWindow();
		long h = w.getWindow();
		if (on) {
			if (w.isFullscreen()) {
				applying = true;
				try {
					w.toggleFullScreen(); // echtes Vollbild zuerst verlassen
				} finally {
					applying = false;
				}
			}
			int[] x = new int[1], y = new int[1], ww = new int[1], hh = new int[1];
			GLFW.glfwGetWindowPos(h, x, y);
			GLFW.glfwGetWindowSize(h, ww, hh);
			oldX = x[0];
			oldY = y[0];
			oldW = ww[0];
			oldH = hh[0];
			long monitor = monitorOf(h, x[0] + ww[0] / 2, y[0] + hh[0] / 2);
			GLFWVidMode mode = GLFW.glfwGetVideoMode(monitor);
			int[] mx = new int[1], my = new int[1];
			GLFW.glfwGetMonitorPos(monitor, mx, my);
			GLFW.glfwSetWindowAttrib(h, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
			if (mode != null) {
				GLFW.glfwSetWindowPos(h, mx[0], my[0]);
				GLFW.glfwSetWindowSize(h, mode.width(), mode.height());
			}
		} else {
			GLFW.glfwSetWindowAttrib(h, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
			if (oldW > 0 && oldH > 0) {
				GLFW.glfwSetWindowPos(h, oldX, oldY);
				GLFW.glfwSetWindowSize(h, oldW, oldH);
			}
		}
		active = on;
	}

	/** Monitor, auf dem der Fenstermittelpunkt liegt (sonst Hauptmonitor). */
	private static long monitorOf(long window, int cx, int cy) {
		PointerBuffer monitors = GLFW.glfwGetMonitors();
		if (monitors != null) {
			for (int i = 0; i < monitors.limit(); i++) {
				long m = monitors.get(i);
				GLFWVidMode mode = GLFW.glfwGetVideoMode(m);
				int[] mx = new int[1], my = new int[1];
				GLFW.glfwGetMonitorPos(m, mx, my);
				if (mode != null && cx >= mx[0] && cx < mx[0] + mode.width() && cy >= my[0] && cy < my[0] + mode.height()) {
					return m;
				}
			}
		}
		return GLFW.glfwGetPrimaryMonitor();
	}

	/** Mixin (Window.toggleFullScreen): F11 schaltet Borderless statt echtem Vollbild. */
	public static boolean handleF11() {
		if (applying || !Settings.BL_F11.bool() || !(Settings.BORDERLESS.enabled || active)) {
			return false;
		}
		Settings.BORDERLESS.enabled = !Settings.BORDERLESS.enabled;
		Settings.save();
		tick(Minecraft.getInstance());
		return true;
	}
}
