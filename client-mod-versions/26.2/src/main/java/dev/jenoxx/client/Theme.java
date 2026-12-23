package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Kurzformen fuer aeltere Bildschirme; die Farben kommen aus dem aktuellen Design ({@link Look}, {@link Ui}). */
public final class Theme {
	public static int TEXT = 0xFFF5F5F7;
	public static int TEXT_DIM = 0xFFA3A3A8;
	public static int TEXT_MUTE = 0xFF6E6E73;
	public static int ACCENT = 0xFFFFFFFF;

	private Theme() {}

	/** Wird von Look nach jeder Design-Aenderung aufgerufen. */
	static void sync() {
		TEXT = Ui.TEXT;
		TEXT_DIM = Ui.DIM;
		TEXT_MUTE = Ui.MUTE;
		ACCENT = Ui.BLUE_TEXT;
	}

	/** Bildschirm leicht abdunkeln (hell: aufhellen), damit das Glas-Panel lesbar bleibt. */
	public static void dim(GuiGraphicsExtractor g, int w, int h) {
		g.fill(0, 0, w, h, Look.dark() ? 0x60000000 : 0x40FFFFFF);
	}

	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Ui.panel(g, x, y, w, h, 16);
	}
}
