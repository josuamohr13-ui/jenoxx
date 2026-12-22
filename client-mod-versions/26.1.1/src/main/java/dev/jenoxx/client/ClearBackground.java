package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Clear Background: kein dunkler/verschwommener Hintergrund hinter Inventaren und Menues (nur in einer Welt). */
public final class ClearBackground {
	private ClearBackground() {}

	private static boolean applies(Screen s) {
		Hooks.clearBg = true;
		return Settings.CLEAR_BG.enabled && Minecraft.getInstance().level != null
				&& !s.getClass().getName().startsWith("dev.jenoxx"); // eigene Menues behalten ihren Look
	}

	/** Inventare/Kisten (Vanilla: dunkler Verlauf). true = Vanilla ueberspringen. */
	public static boolean inventory(Screen s, GuiGraphicsExtractor g) {
		if (!applies(s)) {
			return false;
		}
		int dim = Settings.CB_DIM.get();
		if (dim > 0) {
			g.fill(0, 0, s.width, s.height, Math.round(dim * 2.2f) << 24 | Settings.CB_COLOR.argb() & 0xFFFFFF);
		}
		return true;
	}

	public static boolean noBlur(Screen s) {
		return applies(s) && Settings.CB_BLUR.bool();
	}

	/** Andere Menues (Pause, Optionen ...): dunkle Ebene ersetzen. */
	public static boolean menu(Screen s, GuiGraphicsExtractor g) {
		if (!applies(s)) {
			return false;
		}
		int dim = Settings.CB_MENU_DIM.get();
		if (dim > 0) {
			g.fill(0, 0, s.width, s.height, Math.round(dim * 2.2f) << 24 | Settings.CB_COLOR.argb() & 0xFFFFFF);
		}
		return true;
	}
}
