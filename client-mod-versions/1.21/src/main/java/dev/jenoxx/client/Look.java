package dev.jenoxx.client;

/**
 * Das Design des JenoXx Clients: Hell/Dunkel, zehn Farb-Vorlagen oder eigene Farben, runde oder eckige Ecken.
 * Gleiche Vorlagen wie im Launcher und auf der Webseite. Rechnet daraus die Farben in {@link Ui} aus.
 */
public final class Look {
	public static final String[] PRESET_NAMES = {"Mono", "Lemon", "Emerald", "Mint", "Lavender", "Pink", "Cherry",
			"Tangerine", "Sand", "Rose", "Custom"};
	/** Akzentfarbe je Vorlage im dunklen bzw. hellen Modus (gleiche Werte wie Launcher/Webseite). */
	static final int[] DARK = {0xFFFFFF, 0xFFD60A, 0x30D158, 0x66E3C4, 0xBF5AF2, 0xFF6FB5, 0xFF453A, 0xFF9F0A, 0xE6C79A, 0xF7B4C6};
	static final int[] LIGHT = {0x0B0B0C, 0xA88600, 0x1A9A45, 0x0F9B78, 0x9233C7, 0xD9318A, 0xD3261C, 0xC86F00, 0x99733D, 0xB9587A};
	public static final int CUSTOM = 10;

	private static boolean dark = true;
	private static boolean square = false;
	/** Fluessiges Glas: Nebentexte brauchen mehr Kontrast, weil die Welt durchscheint. */
	private static boolean clear = true;
	private static int accent = 0xFFFFFF;
	private static int base = 0x0E0E10;
	private static long signature = Long.MIN_VALUE;

	private Look() {}

	/** Liest die Einstellungen und rechnet die Farben neu, wenn sich etwas geaendert hat (billig, jedes Bild aufrufbar). */
	public static void update() {
		int mode = Settings.TH_MODE.get();
		int preset = Settings.TH_PRESET.get();
		int acc = Settings.TH_ACCENT.rgb();
		int bg = Settings.TH_BG.rgb();
		int corners = Settings.TH_CORNERS.get() + (Settings.TH_LIQUID.bool() ? 2 : 0);
		long sig = ((long) mode << 60) ^ ((long) preset << 52) ^ ((long) acc << 24) ^ bg ^ ((long) corners << 50);
		if (sig == signature) {
			return;
		}
		signature = sig;
		square = (corners & 1) == 1;
		clear = corners >= 2;
		if (preset >= 0 && preset < CUSTOM) {
			dark = mode == 0;
			accent = dark ? DARK[preset] : LIGHT[preset];
			base = dark ? 0x0E0E10 : 0xF2F2F4;
		} else {
			base = bg;
			dark = luminance(bg) < 0.3;
			accent = acc;
		}
		apply();
	}

	public static boolean dark() {
		return dark;
	}

	public static boolean square() {
		return square;
	}

	/** Radius fuer Menue-Formen: bei "eckig" nur ein Hauch Rundung. */
	public static int r(int r) {
		return square ? Math.min(r, 2) : r;
	}

	/** Die Farben fuer alle Menues. */
	private static void apply() {
		int ink = dark ? 0xF5F5F7 : 0x0B0B0C;
		int pane = dark ? mix(base, 0x000000, 0.15) : mix(base, 0xFFFFFF, 0.55);
		Ui.TEXT = 0xFF000000 | ink;
		Ui.DIM = 0xFF000000 | mix(ink, pane, clear ? 0.2 : 0.34);
		Ui.MUTE = 0xFF000000 | mix(ink, pane, clear ? dark ? 0.36 : 0.4 : 0.56);
		Ui.BG = (dark ? 0xD4 : 0xE0) << 24 | pane;
		Ui.PANEL = (dark ? 0xE4 : 0xEE) << 24 | mix(pane, dark ? 0xFFFFFF : 0xFFFFFF, dark ? 0.04 : 0.3);
		Ui.PANEL_RING = dark ? 0x2EFFFFFF : 0x1A000000;
		Ui.SIDEBAR = dark ? 0x26000000 : 0x0C000000;
		Ui.LINE = dark ? 0x1AFFFFFF : 0x16000000;
		Ui.TILE = dark ? 0x10FFFFFF : 0x8CFFFFFF;
		Ui.TILE_HOVER = dark ? 0x1EFFFFFF : 0xD8FFFFFF;
		Ui.CARD = Ui.TILE;
		Ui.CARD_HOVER = Ui.TILE_HOVER;
		Ui.CARD_RING = Ui.LINE;
		Ui.SURFACE = dark ? 0x22FFFFFF : 0xFFFFFFFF;
		Ui.HILITE = dark ? 0x30FFFFFF : 0xE6FFFFFF;
		Ui.FIELD = dark ? 0x38000000 : 0x10000000;
		Ui.TRACK = dark ? 0x30FFFFFF : 0x24000000;
		Ui.BLUE = 0xFF000000 | accent;
		Ui.ACCENT = Ui.BLUE;
		Ui.ACCENT_DEEP = Ui.BLUE;
		Ui.BLUE_HI = 0xFF000000 | (dark ? mix(accent, 0xFFFFFF, 0.14) : mix(accent, 0x000000, 0.12));
		Ui.BLUE_SOFT = 0x30000000 | accent;
		Ui.BLUE_TEXT = 0xFF000000 | (contrast(accent, pane) >= 2.2 ? accent : ink);
		Ui.ON_ACCENT = luminance(accent) > 0.42 ? 0xFF0B0B0C : 0xFFFFFFFF;
		Ui.GREEN = dark ? 0xFF30D158 : 0xFF1A9A45;
		Ui.GREEN_HI = dark ? 0xFF4ADB6F : 0xFF22AE51;
		Ui.RED = dark ? 0xFFFF453A : 0xFFD3261C;
		Ui.SHADE = dark ? 0x52000000 : 0x26000000;
		Theme.sync();
	}

	// ---- Farbrechnung ----

	public static int mix(int a, int b, double t) {
		int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
		int br = (b >> 16) & 255, bgc = (b >> 8) & 255, bb = b & 255;
		return ((int) Math.round(ar + (br - ar) * t) << 16) | ((int) Math.round(ag + (bgc - ag) * t) << 8)
				| (int) Math.round(ab + (bb - ab) * t);
	}

	public static double luminance(int rgb) {
		double r = lin(((rgb >> 16) & 255) / 255.0), g = lin(((rgb >> 8) & 255) / 255.0), b = lin((rgb & 255) / 255.0);
		return 0.2126 * r + 0.7152 * g + 0.0722 * b;
	}

	private static double lin(double v) {
		return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
	}

	private static double contrast(int a, int b) {
		double la = luminance(a) + 0.05, lb = luminance(b) + 0.05;
		return Math.max(la, lb) / Math.min(la, lb);
	}

	/** ARGB-Farbe mit neuer Deckkraft (0..255). */
	public static int alpha(int argb, int a) {
		return (Math.max(0, Math.min(255, a)) << 24) | (argb & 0xFFFFFF);
	}
}
