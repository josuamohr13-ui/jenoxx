package dev.jenoxx.client;

import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/**
 * Eingaben ab 1.21.9: Maus/Tastatur kommen als Event-Objekte. Die Bildschirme der Mod rechnen weiter
 * mit Koordinaten und Tastencodes; hier werden die Zusatzinfos (Doppelklick, Modifier) fuer super-Aufrufe gemerkt.
 */
public final class In {
	/** Doppelklick-Info des gerade verarbeiteten Klicks. */
	public static boolean dbl;
	/** Modifier (Shift/Strg/...) des gerade verarbeiteten Maus-Events. */
	public static int mods;

	private In() {}

	public static MouseButtonEvent mb(double x, double y, int button) {
		return new MouseButtonEvent(x, y, new MouseButtonInfo(button, mods));
	}
}
