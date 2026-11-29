package dev.jenoxx.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Gemeinsames Aussehen: schwarz-blauer Stahl mit Glas-Effekt. */
public final class Theme {
	// Flaechen
	public static final int DIM_TOP = 0x70080A12;
	public static final int DIM_BOTTOM = 0x80080A12;
	public static final int PANEL_TOP = 0xD815233B;
	public static final int PANEL_BOTTOM = 0xE0070C16;
	public static final int PANEL_BORDER = 0xFF3F5A86;

	public static final int CARD_OFF_TOP = 0xD2182339;
	public static final int CARD_OFF_BOTTOM = 0xD20D1524;
	public static final int CARD_OFF_BORDER = 0xFF283955;
	public static final int CARD_ON_TOP = 0xD2235A98;
	public static final int CARD_ON_BOTTOM = 0xD2112B50;
	public static final int CARD_ON_BORDER = 0xFF56ADFF;

	public static final int FIELD = 0xFF0A101C;
	public static final int FIELD_HOVER = 0xFF1A2842;
	public static final int ROW = 0x9E111A2C;

	// Akzent + Text
	public static final int ACCENT = 0xFF5CB8FF;
	public static final int ACCENT_DIM = 0xFF2F6FB5;
	public static final int ACCENT_SOFT = 0xFFA9D6FF;
	public static final int TEXT = 0xFFF4F7FC;
	public static final int TEXT_DIM = 0xFFA3ACBF;
	public static final int TEXT_MUTE = 0xFF6E778B;
	public static final int GREEN = 0xFF35C46A;
	public static final int GREEN_HOVER = 0xFF47D77C;
	public static final int RED = 0xFFE5534B;
	public static final int RED_HOVER = 0xFFF2685F;
	public static final int GOLD = 0xFFFFC857;

	private Theme() {}

	public static int lerp(int a, int b, float t) {
		int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
		int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		return ((int) Math.floor(aa + (ba - aa) * t) << 24) | ((int) Math.floor(ar + (br - ar) * t) << 16)
				| ((int) Math.floor(ag + (bg - ag) * t) << 8) | (int) Math.floor(ab + (bb - ab) * t);
	}

	/** Seitlicher Einzug pro Zeile fuer abgerundete Ecken. */
	private static int[] insets(int h, int r) {
		int[] in = new int[h];
		r = Math.min(r, h / 2);
		for (int row = 0; row < h; row++) {
			if (r > 0 && (row < r || row >= h - r)) {
				double dy = row < r ? r - (row + 0.5) : (row - (h - r)) + 0.5;
				double dx = Math.sqrt(Math.max(0, r * r - dy * dy));
				in[row] = (int) Math.round(r - dx);
			}
		}
		return in;
	}

	/** Abgerundete Flaeche mit senkrechtem Farbverlauf und 1px Rand. border = 0 -> kein Rand. */
	public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int top, int bottom, int border) {
		if (w <= 2 || h <= 2) {
			return;
		}
		int[] in = insets(h, r);
		for (int row = 0; row < h; row++) {
			int x1 = x + in[row];
			int x2 = x + w - in[row];
			int c = lerp(top, bottom, h <= 1 ? 0f : row / (float) (h - 1));
			g.fill(x1, y + row, x2, y + row + 1, c);
			if (border != 0) {
				if (row == 0 || row == h - 1) {
					g.fill(x1, y + row, x2, y + row + 1, border);
				} else {
					int prev = row < h / 2 ? in[row - 1] : in[row + 1];
					int ext = Math.max(1, Math.abs(prev - in[row]) + 1);
					g.fill(x1, y + row, x1 + ext, y + row + 1, border);
					g.fill(x2 - ext, y + row, x2, y + row + 1, border);
				}
			}
		}
	}

	/** Heller Glanz im oberen Teil einer Flaeche (macht den Glas-Eindruck). */
	public static void sheen(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		int sh = Math.max(4, Math.min(h / 2, 26));
		g.fillGradient(x + r, y + 1, x + w - r, y + sh, 0x2CFFFFFF, 0x00FFFFFF);
		g.fill(x + r, y + 1, x + w - r, y + 2, 0x38FFFFFF);
	}

	public static void dim(GuiGraphicsExtractor g, int w, int h) {
		g.fillGradient(0, 0, w, h, DIM_TOP, DIM_BOTTOM);
	}

	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Ui.panel(g, x, y, w, h, 14);
	}

	public static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on, boolean hover) {
		Ui.box(g, x, y, w, h, 10, hover ? Ui.CARD_HOVER : Ui.CARD, on ? 0x70FFFFFF : Ui.CARD_RING);
	}

	/** Kleiner Glas-Button; kind: 0 normal, 1 Akzent (blau), 2 gruen, 3 rot. */
	public static void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String label,
							  boolean hover, boolean selected, int kind) {
		int fill;
		int ring = 0;
		switch (kind) {
			case 2 -> fill = hover ? Ui.GREEN_HI : Ui.GREEN;
			case 3 -> fill = hover ? 0xFFE35A60 : Ui.RED;
			case 1 -> fill = hover ? 0xFF3F95F0 : Ui.ACCENT_DEEP;
			default -> {
				fill = selected ? 0x4CFFFFFF : (hover ? 0x3CFFFFFF : 0x26FFFFFF);
				ring = selected ? 0x60FFFFFF : 0;
			}
		}
		Ui.box(g, x, y, w, h, h / 2, fill, ring);
		Ui.center(g, font, Ui.fit(font, label, w - 8), x + w / 2, y + (h - 8) / 2,
				selected || kind != 0 ? 0xFFFFFFFF : TEXT);
	}

	/** Runder Ein/Aus-Schalter (Spur + Knopf). */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on, boolean hover) {
		int r = h / 2;
		if (on) {
			glass(g, x, y, w, h, r, hover ? GREEN_HOVER : GREEN, 0xFF1F8A47, 0xFF6BE39A);
		} else {
			glass(g, x, y, w, h, r, hover ? 0xFF2F3E5C : 0xFF222E46, 0xFF182136, hover ? 0xFF4D6E9E : 0xFF34476B);
		}
		int d = h - 4;
		int kx = on ? x + w - d - 2 : x + 2;
		Draw.roundedFill(g, kx, y + 2, d, d, d / 2, on ? 0xFFFFFFFF : 0xFFB5C3DD);
	}

	/** Kleiner "..."-Button (Einstellungen). */
	public static void dotsButton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hover) {
		glass(g, x, y, w, h, h / 2, hover ? 0xE02F73C0 : 0xE01B2A44, hover ? 0xE0143460 : 0xE00E1626,
				hover ? CARD_ON_BORDER : 0xFF34476B);
		int cy = y + h / 2 - 1;
		int cx = x + w / 2;
		int c = hover ? 0xFFFFFFFF : TEXT_DIM;
		for (int i = -1; i <= 1; i++) {
			g.fill(cx + i * 4 - 1, cy, cx + i * 4 + 1, cy + 2, c);
		}
	}

	/** Kleine abgerundete Beschriftung (z. B. Hotkey). */
	public static void badge(GuiGraphicsExtractor g, Font font, int x, int y, int h, String text, int color) {
		int w = font.width(text) + 10;
		Draw.roundedFill(g, x, y, w, h, h / 2, 0x80060A12);
		Txt.drawString(g, font, text, x + 5, y + (h - 8) / 2, color, false);
	}

	/** Zahnrad (9x9) um den Mittelpunkt. */
	public static void gear(GuiGraphicsExtractor g, int cx, int cy, int color) {
		for (int dy = -4; dy <= 4; dy++) {
			for (int dx = -4; dx <= 4; dx++) {
				int d2 = dx * dx + dy * dy;
				boolean ring = d2 >= 5 && d2 <= 11;
				boolean teeth = (Math.abs(dx) <= 1 && Math.abs(dy) == 4) || (Math.abs(dy) <= 1 && Math.abs(dx) == 4)
						|| (Math.abs(dx) == 3 && Math.abs(dy) == 3);
				if (ring || teeth) {
					g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
				}
			}
		}
	}

	/** Kreuz (7x7) um den Mittelpunkt. */
	public static void cross(GuiGraphicsExtractor g, int cx, int cy, int color) {
		for (int i = -3; i <= 3; i++) {
			g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, color);
			g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, color);
		}
	}

	/** Gefuellter Kreis mit Durchmesser d. */
	public static void dot(GuiGraphicsExtractor g, int cx, int cy, int d, int color) {
		Draw.roundedFill(g, cx - d / 2, cy - d / 2, d, d, d / 2, color);
	}
}
