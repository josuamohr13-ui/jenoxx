package dev.jenoxx.client;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

/**
 * Borderless Fullscreen: Fenster ohne Rahmen, so breit wie der Monitor und einen (unsichtbaren) Bildpunkt hoeher.
 * Genau monitorgrosse Fenster behandelt der Grafiktreiber wie echtes Vollbild und bremst sie auf seine FPS-Grenze.
 * Beim Wechsel auf einen anderen Bildschirm (Alt+Tab, zweiter Monitor) bleibt das Spiel sichtbar.
 */
public final class Borderless {
	private static final int EXTRA = 1;
	private static boolean active;
	private static boolean applying;
	/** F11: fuer diese Sitzung als normales (kleineres) Fenster - Borderless selbst bleibt eingeschaltet. */
	private static boolean windowed;
	private static int oldX, oldY, oldW, oldH;

	private Borderless() {}

	public static boolean active() {
		return active;
	}

	private static boolean onTop;
	private static int checkTimer;
	/** Wie oft Borderless von selbst erneut angewendet wurde - begrenzt, damit es nie dauernd mit Windows/Treiber um die Fenstergroesse kaempft. */
	private static int reapplied;

	public static void tick(Minecraft mc) {
		boolean want = Settings.BORDERLESS.enabled && !windowed;
		boolean top = want && active && Settings.BL_TOP.bool();
		if (top != onTop) {
			onTop = top;
			GLFW.glfwSetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FLOATING, top ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
		}
		if (want != active) {
			apply(mc, want);
			return;
		}
		// Beim Spielstart (und z. B. nach Aufloesungs-Wechsel) setzt Minecraft Fenstergroesse/-rahmen
		// selbst noch einmal - dann Borderless erneut anwenden, damit es nach jedem Neustart an bleibt.
		if (active && reapplied < 5 && ++checkTimer >= 20) {
			checkTimer = 0;
			long h = mc.getWindow().getWindow();
			if (GLFW.glfwGetWindowAttrib(h, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_FALSE && !fitsMonitor(mc, h)) {
				reapplied++;
				apply(mc, true);
			}
		}
	}

	/** Liegt das Fenster rahmenlos genau auf einem Monitor? */
	private static boolean fitsMonitor(Minecraft mc, long h) {
		if (mc.getWindow().isFullscreen()) {
			return false;
		}
		if (GLFW.glfwGetWindowAttrib(h, GLFW.GLFW_DECORATED) == GLFW.GLFW_TRUE) {
			return false;
		}
		int[] x = new int[1], y = new int[1], ww = new int[1], hh = new int[1];
		GLFW.glfwGetWindowPos(h, x, y);
		GLFW.glfwGetWindowSize(h, ww, hh);
		long monitor = monitorOf(h, x[0] + ww[0] / 2, y[0] + hh[0] / 2);
		GLFWVidMode mode = (monitor == 0L ? null : GLFW.glfwGetVideoMode(monitor));
		int[] mx = new int[1], my = new int[1];
		if (monitor != 0L) { // kein Monitor gefunden (z. B. waehrend eines Wechsels): nicht abstuerzen
			GLFW.glfwGetMonitorPos(monitor, mx, my);
		}
		return mode == null || (x[0] == mx[0] && y[0] == my[0] && ww[0] == mode.width() && hh[0] == mode.height() + EXTRA);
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
			// Minecrafts eigene Vollbild-Option aus: sonst startet das Spiel beim naechsten Mal wieder im echten Vollbild
			if (mc.options.fullscreen().get()) {
				applying = true;
				try {
					mc.options.fullscreen().set(false);
					mc.options.save();
				} finally {
					applying = false;
				}
			}
			if (GLFW.glfwGetWindowAttrib(h, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE) {
				GLFW.glfwRestoreWindow(h); // maximierte Fenster lassen sich sonst nicht auf Monitorgroesse setzen
			}
			int[] x = new int[1], y = new int[1], ww = new int[1], hh = new int[1];
			GLFW.glfwGetWindowPos(h, x, y);
			GLFW.glfwGetWindowSize(h, ww, hh);
			if (!active || oldW <= 0) { // beim erneuten Anwenden die alte Fenstergroesse behalten
				oldX = x[0];
				oldY = y[0];
				oldW = ww[0];
				oldH = hh[0];
			}
			long monitor = monitorOf(h, x[0] + ww[0] / 2, y[0] + hh[0] / 2);
			GLFWVidMode mode = (monitor == 0L ? null : GLFW.glfwGetVideoMode(monitor));
			int[] mx = new int[1], my = new int[1];
			if (monitor != 0L) { // kein Monitor gefunden (z. B. waehrend eines Wechsels): nicht abstuerzen
			GLFW.glfwGetMonitorPos(monitor, mx, my);
		}
			GLFW.glfwSetWindowAttrib(h, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
			if (mode != null) {
				GLFW.glfwSetWindowPos(h, mx[0], my[0]);
				GLFW.glfwSetWindowSize(h, mode.width(), mode.height() + EXTRA);
			}
		} else {
			GLFW.glfwSetWindowAttrib(h, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
			// war das Fenster vorher schon bildschirmgross (z. B. Start im Borderless), sichtbar kleiner machen
			int[] cx = new int[1], cy = new int[1], cw = new int[1], ch = new int[1];
			GLFW.glfwGetWindowPos(h, cx, cy);
			GLFW.glfwGetWindowSize(h, cw, ch);
			long monitor = monitorOf(h, cx[0] + cw[0] / 2, cy[0] + ch[0] / 2);
			GLFWVidMode mode = (monitor == 0L ? null : GLFW.glfwGetVideoMode(monitor));
			int[] mx = new int[1], my = new int[1];
			if (monitor != 0L) { // kein Monitor gefunden (z. B. waehrend eines Wechsels): nicht abstuerzen
			GLFW.glfwGetMonitorPos(monitor, mx, my);
		}
			if (mode != null && (oldW <= 0 || oldH <= 0 || oldW >= mode.width() - 40 || oldH >= mode.height() - 40)) {
				oldW = mode.width() * 7 / 10;
				oldH = mode.height() * 7 / 10;
				oldX = mx[0] + (mode.width() - oldW) / 2;
				oldY = my[0] + (mode.height() - oldH) / 2;
			}
			if (oldW > 0 && oldH > 0) {
				GLFW.glfwSetWindowPos(h, oldX, oldY);
				GLFW.glfwSetWindowSize(h, oldW, oldH);
			}
		}
		active = on;
	}

	/** Ist die Vollbild-Taste (normal F11) gerade wirklich gedrueckt? */
	private static boolean fullscreenKeyDown() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options == null || mc.getWindow() == null) {
			return false;
		}
		var key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(mc.options.keyFullscreen);
		if (key.getType() != com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM || key.getValue() < 0) {
			return false;
		}
		return GLFW.glfwGetKey(mc.getWindow().getWindow(), key.getValue()) == GLFW.GLFW_PRESS;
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
		if (applying || !Settings.BL_F11.bool() || !Settings.BORDERLESS.enabled) {
			return false;
		}
		// Nur echte Tastendruecke: beim Spielstart ruft Minecraft toggleFullScreen() selbst auf (wenn in options.txt
		// fullscreen:true steht) - das hat frueher Borderless bei jedem Neustart ausgeschaltet.
		if (!fullscreenKeyDown()) {
			return false;
		}
		// nur fuer diese Sitzung: ins Fenster und mit F11 wieder zurueck (Borderless bleibt an)
		windowed = !windowed;
		reapplied = 0;
		tick(Minecraft.getInstance());
		return true;
	}
}
