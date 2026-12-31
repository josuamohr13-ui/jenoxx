package dev.jenoxx.client;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

/**
 * Borderless Fullscreen (ab 26.1): Minecraft hat jetzt einen eigenen randlosen Vollbildmodus ("Fullscreen" an,
 * "Exclusive Fullscreen" aus - GLFW "Soft Fullscreen"). Den nutzen wir statt eines bildschirmgrossen Fensters ohne
 * Rahmen: der alte Weg passt nicht mehr zum neuen Fenster-System und kann die Bildrate auf die Bildwiederholrate
 * (z. B. 60 FPS) begrenzen.
 */
public final class Borderless {
	private static boolean active;
	private static boolean applying;
	/** F11: fuer diese Sitzung als normales Fenster - Borderless selbst bleibt eingeschaltet. */
	private static boolean windowed;
	private static int checkTimer;

	private Borderless() {}

	public static boolean active() {
		return active;
	}

	private static boolean onTop;

	static String info() {
		return active ? "an" : "aus";
	}

	public static void tick(Minecraft mc) {
		if (mc.getWindow() == null || mc.options == null) {
			return;
		}
		boolean want = Settings.BORDERLESS.enabled && !windowed;
		boolean top = want && active && Settings.BL_TOP.bool();
		if (top != onTop) {
			onTop = top;
			org.lwjgl.glfw.GLFW.glfwSetWindowAttrib(mc.getWindow().handle(), org.lwjgl.glfw.GLFW.GLFW_FLOATING, top ? org.lwjgl.glfw.GLFW.GLFW_TRUE : org.lwjgl.glfw.GLFW.GLFW_FALSE);
		}
		if (want != active) {
			apply(mc, want);
			return;
		}
		// Falls Minecraft das Vollbild selbst verlassen hat (Aufloesungs-Wechsel o. Ae.), wieder herstellen
		if (active && ++checkTimer >= 20) {
			checkTimer = 0;
			if (!mc.getWindow().isFullscreen() && !mc.getWindow().isIconified()) {
				apply(mc, true);
			}
		}
	}

	private static void apply(Minecraft mc, boolean on) {
		Window w = mc.getWindow();
		applying = true;
		try {
			if (on) {
				// randlos statt exklusiv (die Einstellung greift beim naechsten Start, das Fenster sofort)
				if (mc.options.exclusiveFullscreen().get()) {
					mc.options.exclusiveFullscreen().set(false);
				}
				if (!w.isFullscreen()) {
					w.toggleFullScreen();
				}
				mc.options.fullscreen().set(true);
			} else {
				if (w.isFullscreen()) {
					w.toggleFullScreen();
				}
				mc.options.fullscreen().set(false);
			}
			mc.options.save();
		} finally {
			applying = false;
		}
		active = on;
	}

	/** Mixin (Window.toggleFullScreen): F11 wechselt zwischen Fenster und Borderless (das Modul bleibt an). */
	public static boolean handleF11() {
		if (applying || !Settings.BL_F11.bool() || !Settings.BORDERLESS.enabled) {
			return false;
		}
		// nur echte Tastendruecke: beim Start ruft Minecraft toggleFullScreen() selbst auf
		if (!fullscreenKeyDown()) {
			return false;
		}
		windowed = !windowed;
		tick(Minecraft.getInstance());
		return true;
	}

	/** Ist die Vollbild-Taste (normal F11) gerade wirklich gedrueckt? */
	private static boolean fullscreenKeyDown() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options == null || mc.getWindow() == null) {
			return false;
		}
		var key = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(mc.options.keyFullscreen);
		if (key.getType() != com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM || key.getValue() < 0) {
			return false;
		}
		return org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().handle(), key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
	}
}
