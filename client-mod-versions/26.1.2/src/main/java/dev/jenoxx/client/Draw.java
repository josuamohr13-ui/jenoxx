package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

/** Kleine Zeichen-Helfer (Rahmen, abgerundete Flaechen, Farben). */
public final class Draw {
	public static final String[] COLOR_NAMES = {
			"White", "Yellow", "Gold", "Red", "Green", "Aqua", "Pink", "Gray", "Rainbow"
	};
	private static final int[] COLORS = {
			0xFFFFFF, 0xFFFF55, 0xFFAA00, 0xFF5555, 0x55FF55, 0x55FFFF, 0xFF55FF, 0xAAAAAA
	};

	private Draw() {}

	/** Farbe (ARGB) zu einem Eintrag aus COLOR_NAMES; "Rainbow" ist animiert. */
	public static int color(int index) {
		if (index >= COLORS.length) {
			float hue = (System.currentTimeMillis() % 4000L) / 4000f;
			return 0xFF000000 | Mth.hsvToRgb(hue, 0.7f, 1f);
		}
		return 0xFF000000 | COLORS[index];
	}

	/** Rainbow-Farbe (RGB) abhaengig von der Zeit; offset 0..1 verschiebt den Farbton. */
	public static float rainbowHue(float offset) {
		return ((System.currentTimeMillis() % 4000L) / 4000f + offset) % 1f;
	}

	public static int rainbowRgb(float offset) {
		return Mth.hsvToRgb(rainbowHue(offset), 0.75f, 1f) & 0xFFFFFF;
	}

	/** HSL (alle 0..1) zu RGB. */
	public static int hslToRgb(float h, float s, float l) {
		float c = (1f - Math.abs(2f * l - 1f)) * s;
		float hp = (h % 1f) * 6f;
		float x = c * (1f - Math.abs(hp % 2f - 1f));
		float r = 0, g = 0, b = 0;
		if (hp < 1) { r = c; g = x; } else if (hp < 2) { r = x; g = c; } else if (hp < 3) { g = c; b = x; }
		else if (hp < 4) { g = x; b = c; } else if (hp < 5) { r = x; b = c; } else { r = c; b = x; }
		float m = l - c / 2f;
		return (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8) | Math.round((b + m) * 255);
	}

	/** RGB zu {h, s, l} (0..1). */
	public static float[] rgbToHsl(int rgb) {
		float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
		float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		float l = (max + min) / 2f, h = 0, s = 0;
		float d = max - min;
		if (d > 1e-6f) {
			s = d / (1f - Math.abs(2f * l - 1f));
			if (max == r) h = ((g - b) / d) % 6f;
			else if (max == g) h = (b - r) / d + 2f;
			else h = (r - g) / d + 4f;
			h /= 6f;
			if (h < 0) h += 1f;
		}
		return new float[]{h, Math.min(1f, s), l};
	}

	public static int withAlpha(int argb, float alpha) {
		int a = Mth.clamp((int) (alpha * 255f), 8, 255);
		return (a << 24) | (argb & 0x00FFFFFF);
	}

	public static void outline(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c) {
		g.fill(x1, y1, x2, y1 + 1, c);
		g.fill(x1, y2 - 1, x2, y2, c);
		g.fill(x1, y1, x1 + 1, y2, c);
		g.fill(x2 - 1, y1, x2, y2, c);
	}

	/** Gefuelltes Rechteck mit weich abgerundeten Ecken (Radius r in GUI-Pixeln; 0 = eckig). */
	public static void roundedFill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
		if (w <= 0 || h <= 0) {
			return;
		}
		if (r <= 0) {
			g.fill(x, y, x + w, y + h, color);
			return;
		}
		Ui.fillRaw(g, x, y, w, h, r, color);
	}

	/** Duenner Rahmen mit denselben runden Ecken wie {@link #roundedFill}. */
	public static void roundedOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
		if (w <= 1 || h <= 1) {
			return;
		}
		if (r <= 0) {
			outline(g, x, y, x + w, y + h, color);
			return;
		}
		Ui.ringRaw(g, x, y, w, h, r, color);
	}
}
