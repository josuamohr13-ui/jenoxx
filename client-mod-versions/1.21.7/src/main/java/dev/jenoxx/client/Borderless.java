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
	/** So viel weicht das Fenster vom Monitor ab: x, y, Breite, Hoehe. Der erste Wert reicht fast immer. */
	private static final int[][] SIZES = {{0, 0, 0, 1}, {0, -1, 0, 2}, {-1, -1, 2, 2}, {0, 0, 0, 8}};
	private static int capped, tried;
	private static boolean free;

	private static int[] size() {
		return SIZES[Math.floorMod(Settings.BL_SIZE.getText().isEmpty() ? 0 : Settings.BL_SIZE.getText().charAt(0) - '0', SIZES.length)];
	}

	static String info() {
		return !active ? "aus" : "an (" + Settings.BL_SIZE.getText() + (free ? ", frei)" : ")");
	}

	/** Bleiben die FPS genau an der Grenze vom Treiber haengen? Dann die naechste Fenstergroesse probieren (sieht man nicht). */
	private static void uncap(Minecraft mc) {
		int cap = Integer.getInteger("jenoxx.fpscap", 0), fps = HudOverlay.fps();
		if (cap <= 0 || free || !active || tried >= SIZES.length || mc.level == null || mc.screen != null || !mc.isWindowActive() || mc.options.framerateLimit().get() < 260 || mc.options.enableVsync().get()) {
			capped = 0;
			return;
		}
		if (fps > cap * 1.08) {
			free = true;
			return;
		}
		capped = Math.abs(fps - cap) <= Math.max(3, cap / 50) ? capped + 1 : 0;
		if (capped > 120) { // sechs Sekunden lang
			capped = 0;
			tried++;
			Settings.BL_SIZE.setText(String.valueOf(Math.floorMod((Settings.BL_SIZE.getText().isEmpty() ? 0 : Settings.BL_SIZE.getText().charAt(0) - '0') + 1, SIZES.length)));
			Settings.save();
			JenoXxClient.LOGGER.info("Treiber bremst auf {} FPS: Fenstergroesse {} von {}", cap, tried, SIZES.length);
			apply(mc, true);
		}
	}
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
	private static int lastW, lastH;

	/** Aufloesung vom Monitor; null, solange keiner da ist (Bildschirm aus, abgezogen, gesperrt): Windows meldet dann 0 x 0. */
	private static GLFWVidMode mode(long monitor) {
		GLFWVidMode m = monitor == 0L ? null : GLFW.glfwGetVideoMode(monitor);
		if (m == null || m.width() < 320 || m.height() < 240) {
			return null;
		}
		if (m.width() != lastW || m.height() != lastH) { // anderer Bildschirm: wieder anpassen duerfen
			lastW = m.width();
			lastH = m.height();
			reapplied = 0;
		}
		return m;
	}

	public static void tick(Minecraft mc) {
		uncap(mc);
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
		GLFWVidMode mode = mode(monitor);
		int[] mx = new int[1], my = new int[1];
		if (monitor != 0L) { // kein Monitor gefunden (z. B. waehrend eines Wechsels): nicht abstuerzen
			GLFW.glfwGetMonitorPos(monitor, mx, my);
		}
		int[] s = size();
		return mode == null || (x[0] == mx[0] + s[0] && y[0] == my[0] + s[1] && ww[0] == mode.width() + s[2] && hh[0] == mode.height() + s[3]);
	}

	private static void apply(Minecraft mc, boolean on) {
		Window w = mc.getWindow();
		long h = w.getWindow();
		GLFWVidMode main = GLFW.glfwGetPrimaryMonitor() == 0L ? null : GLFW.glfwGetVideoMode(GLFW.glfwGetPrimaryMonitor());
		if (on && (main == null || main.width() < 320)) {
			return; // gerade kein Bildschirm: sonst waere das Fenster danach 0 Punkte gross
		}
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
			GLFWVidMode mode = mode(monitor);
			int[] mx = new int[1], my = new int[1];
			if (monitor != 0L) { // kein Monitor gefunden (z. B. waehrend eines Wechsels): nicht abstuerzen
			GLFW.glfwGetMonitorPos(monitor, mx, my);
		}
			GLFW.glfwSetWindowAttrib(h, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
			if (mode != null) {
				int[] s = size();
				GLFW.glfwSetWindowPos(h, mx[0] + s[0], my[0] + s[1]);
				GLFW.glfwSetWindowSize(h, mode.width() + s[2], mode.height() + s[3]);
			}
		} else {
			GLFW.glfwSetWindowAttrib(h, GLFW.GLFW_DECORATED, GLFW.GLFW_TRUE);
			// war das Fenster vorher schon bildschirmgross (z. B. Start im Borderless), sichtbar kleiner machen
			int[] cx = new int[1], cy = new int[1], cw = new int[1], ch = new int[1];
			GLFW.glfwGetWindowPos(h, cx, cy);
			GLFW.glfwGetWindowSize(h, cw, ch);
			long monitor = monitorOf(h, cx[0] + cw[0] / 2, cy[0] + ch[0] / 2);
			GLFWVidMode mode = mode(monitor);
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
