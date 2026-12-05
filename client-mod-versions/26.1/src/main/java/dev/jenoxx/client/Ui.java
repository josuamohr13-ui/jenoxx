package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Das "Glass"-Design des JenoXx Clients: weiche Rundungen (9-Slice-Texturen), halbtransparente Flaechen,
 * saubere Schrift (Poppins) statt Minecraft-Pixelschrift. Faellt die Schrift aus, greift automatisch die Standardschrift.
 */
public final class Ui {
	// ---- Palette ----
	public static final int PANEL = 0xB0101420;
	public static final int PANEL_RING = 0x3CFFFFFF;
	public static final int CARD = 0x0EFFFFFF;
	public static final int CARD_HOVER = 0x1AFFFFFF;
	public static final int CARD_RING = 0x0CFFFFFF;
	public static final int FIELD = 0x30000000;
	public static int ACCENT = 0xFF5CB8FF;
	public static int ACCENT_DEEP = 0xFF2F7FE0;
	public static final int TEXT = 0xFFF4F7FC;
	public static final int DIM = 0xFFA3ACBF;
	public static final int MUTE = 0xFF6E778B;
	public static final int GREEN = 0xFF1FA35A;
	public static final int GREEN_HI = 0xFF2BB96B;
	public static final int RED = 0xFFD2494F;

	// ---- Schrift ----
	public static final Identifier REG = Identifier.fromNamespaceAndPath("jenoxxclient", "ui");
	public static final Identifier BOLD = Identifier.fromNamespaceAndPath("jenoxxclient", "ui_bold");
	public static final Identifier LIGHT = Identifier.fromNamespaceAndPath("jenoxxclient", "ui_light");

	/** Rundungs-Texturen in mehreren Aufloesungen (Ecke = 4..64 Texel), damit Kanten bei jeder GUI-Groesse glatt sind. */
	private static final int[] SIZES = {4, 8, 16, 32, 64};
	private static final Identifier[] FILL = new Identifier[SIZES.length];
	private static final Identifier[] RING = new Identifier[SIZES.length];
	static {
		for (int i = 0; i < SIZES.length; i++) {
			FILL[i] = tex("fill_" + SIZES[i]);
			RING[i] = tex("ring_" + SIZES[i]);
		}
	}

	// ---- neue Palette (schwarz, Blau als Zweitfarbe) ----
	public static final int BG = 0xE0080A10;
	public static final int SIDEBAR = 0x50000000;
	public static final int LINE = 0x14FFFFFF;
	public static final int TILE = 0x0FFFFFFF;
	public static final int TILE_HOVER = 0x1CFFFFFF;
	public static int BLUE = 0xFF3D8BFF;
	public static int BLUE_HI = 0xFF5C9DFF;
	public static int BLUE_SOFT = 0x333D8BFF;
	public static int BLUE_TEXT = 0xFF8CBBFF;

	private Ui() {}

	/** Akzentfarbe (einstellbar, siehe Accent) mit eigenem Alpha, z. B. blue(0xA0). */
	public static int blue(int alpha) {
		return (alpha << 24) | (BLUE & 0xFFFFFF);
	}

	/** Dunklere Akzentfarbe mit eigenem Alpha. */
	public static int deep(int alpha) {
		return (alpha << 24) | (ACCENT_DEEP & 0xFFFFFF);
	}

	private static Identifier tex(String name) {
		return Identifier.fromNamespaceAndPath("jenoxxclient", "textures/gui/ui/" + name + ".png");
	}

	public static Component c(String s, Identifier font) {
		return Component.literal(s).withStyle(st -> st.withFont(new net.minecraft.network.chat.FontDescription.Resource(font)));
	}

	// ---- Text ----

	public static int width(Font f, String s) {
		return f.width(c(s, REG));
	}

	public static int width(Font f, String s, Identifier font) {
		return f.width(c(s, font));
	}

	public static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
		Txt.drawString(g, f, c(s, REG), x, y, color, false);
	}

	public static void text(GuiGraphicsExtractor g, Font f, String s, Identifier font, int x, int y, int color) {
		Txt.drawString(g, f, c(s, font), x, y, color, false);
	}

	public static void center(GuiGraphicsExtractor g, Font f, String s, int cx, int y, int color) {
		Txt.drawString(g, f, c(s, REG), cx - width(f, s) / 2, y, color, false);
	}

	public static void right(GuiGraphicsExtractor g, Font f, String s, int rx, int y, int color) {
		Txt.drawString(g, f, c(s, REG), rx - width(f, s), y, color, false);
	}

	/** Kuerzt Text mit "..." auf maxW Pixel. */
	public static String fit(Font f, String s, int maxW) {
		if (width(f, s) <= maxW) {
			return s;
		}
		String t = s;
		while (t.length() > 1 && width(f, t + "...") > maxW) {
			t = t.substring(0, t.length() - 1);
		}
		return t + "...";
	}

	// ---- Formen ----

	/** Echte Pixel pro GUI-Einheit an dieser Stelle (GUI-Skalierung x aktuelle Pose-Skalierung). */
	private static double pixelScale(GuiGraphicsExtractor g) {
		double gui = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
		var m = g.pose();
		double ps = Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01());
		return gui * (ps <= 0 ? 1 : ps);
	}

	private static int pick(double realRadius) {
		int best = 0;
		double bestErr = Double.MAX_VALUE;
		for (int i = 0; i < SIZES.length; i++) {
			double err = Math.abs(Math.log(SIZES[i] / Math.max(1.0, realRadius)));
			if (err < bestErr) {
				bestErr = err;
				best = i;
			}
		}
		return best;
	}

	private static void nine(GuiGraphicsExtractor g, Identifier[] set, int x, int y, int w, int h, int r, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
			return;
		}
		int d = Math.max(1, Math.min(r, Math.min(w, h) / 2));
		int idx = pick(d * pixelScale(g));
		Identifier tex = set[idx];
		final int c = SIZES[idx];
		final int src = 3 * c;
		int mw = w - 2 * d;
		int mh = h - 2 * d;
		g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0, 0, d, d, c, c, src, src, argb);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - d, y, src - c, 0, d, d, c, c, src, src, argb);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + h - d, 0, src - c, d, d, c, c, src, src, argb);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - d, y + h - d, src - c, src - c, d, d, c, c, src, src, argb);
		if (mw > 0) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x + d, y, c, 0, mw, d, c, c, src, src, argb);
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x + d, y + h - d, c, src - c, mw, d, c, c, src, src, argb);
		}
		if (mh > 0) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + d, 0, c, d, mh, c, c, src, src, argb);
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - d, y + d, src - c, c, d, mh, c, c, src, src, argb);
		}
		if (mw > 0 && mh > 0) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x + d, y + d, c, c, mw, mh, c, c, src, src, argb);
		}
	}

	/** Weich abgerundete Flaeche (ARGB, auch halbtransparent). */
	public static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		nine(g, FILL, x, y, w, h, r, argb);
	}

	/** Duenner abgerundeter Rahmen. */
	public static void ring(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		nine(g, RING, x, y, w, h, r, argb);
	}

	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int fill, int ring) {
		fill(g, x, y, w, h, r, fill);
		if ((ring >>> 24) != 0) {
			ring(g, x, y, w, h, r, ring);
		}
	}

	/** Weicher Schatten unter einer Flaeche. */
	public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		fill(g, x - 3, y - 1, w + 6, h + 6, r + 4, 0x16000000);
		fill(g, x - 1, y, w + 2, h + 3, r + 2, 0x1C000000);
	}

	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		shadow(g, x, y, w, h, r);
		box(g, x, y, w, h, r, PANEL, PANEL_RING);
	}

	// ---- Bausteine ----

	/** Pille mit zentriertem Text. */
	public static void pill(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String label, int fill, int ring, int textColor) {
		box(g, x, y, w, h, h / 2, fill, ring);
		center(g, f, fit(f, label, w - 8), x + w / 2, y + (h - 8) / 2, textColor);
	}

	/** Runder Schalter. */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on, boolean hover) {
		int r = h / 2;
		fill(g, x, y, w, h, r, on ? (hover ? BLUE_HI : BLUE) : (hover ? 0x40FFFFFF : 0x2AFFFFFF));
		int d = h - 4;
		fill(g, on ? x + w - d - 2 : x + 2, y + 2, d, d, d / 2, on ? 0xFFFFFFFF : 0xFFD5DBE6);
	}

	/** Weisses UI-Symbol (textures/gui/ui/NAME.png, 64x64). */
	public static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int tint) {
		g.blit(RenderPipelines.GUI_TEXTURED, tex(name), x, y, 0f, 0f, size, size, 64, 64, 64, 64, tint);
	}

	/** Farbquadrat (bei Rainbow zweifarbig animiert). */
	public static void swatch(GuiGraphicsExtractor g, int x, int y, int w, int h, Setting color) {
		fill(g, x, y, w, h, 4, 0xFFFFFFFF);
		fill(g, x + 1, y + 1, w - 2, h - 2, 3, 0xFF202633);
		if (color.rainbow()) {
			int half = (w - 4) / 2;
			fill(g, x + 2, y + 2, w - 4, h - 4, 2, color.argb());
			g.fill(x + 2 + half, y + 2, x + w - 2, y + h - 2, 0xFF000000 | Draw.rainbowRgb(0.5f));
		} else {
			fill(g, x + 2, y + 2, w - 4, h - 4, 2, color.argb());
		}
	}

	/** Text in einer bestimmten Groesse (1 = normal). */
	public static void textScaled(GuiGraphicsExtractor g, Font f, String s, Identifier font, float x, float y, int color, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		Txt.drawString(g, f, c(s, font), 0, 0, color, false);
		g.pose().popMatrix();
	}

	/** Text mit Buchstabenabstand (Logo-Schrift). */
	public static void spaced(GuiGraphicsExtractor g, Font f, String s, Identifier font, int x, int y, int color, float gap) {
		spaced(g, f, s, font, x, y, color, gap, 1f);
	}

	public static void spaced(GuiGraphicsExtractor g, Font f, String s, Identifier font, int x, int y, int color, float gap, float scale) {
		float cx = x;
		for (int i = 0; i < s.length(); i++) {
			String ch = s.substring(i, i + 1);
			textScaled(g, f, ch, font, cx, y, color, scale);
			cx += (width(f, ch, font) + gap) * scale;
		}
	}

	/** Flaeche, bei der nur die unteren Ecken rund sind (z. B. Namensleiste einer Karte). */
	public static void fillBottom(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		g.enableScissor(x, y, x + w, y + h);
		fill(g, x, y - r - 2, w, h + r + 2, r, argb);
		g.disableScissor();
	}

	/** Weicher Lichtfleck (fuer den blauen Schimmer). */
	public static void glow(GuiGraphicsExtractor g, int cx, int cy, int radius, int argb) {
		g.blit(RenderPipelines.GUI_TEXTURED, tex("glow"), cx - radius, cy - radius, 0f, 0f, radius * 2, radius * 2, 128, 128, 128, 128, argb);
	}

	/** Runder Symbol-Knopf (Kreis mit Symbol), z. B. Zahnrad oder Papierkorb. */
	public static void iconButton(GuiGraphicsExtractor g, String icon, int x, int y, int size, boolean hover, int hoverFill, int tint) {
		fill(g, x, y, size, size, size / 2, hover ? hoverFill : 0x14FFFFFF);
		int is = Math.max(6, size - 8);
		icon(g, icon, x + (size - is) / 2, y + (size - is) / 2, is, hover ? 0xFFFFFFFF : tint);
	}

	/** Breite eines Segment-Schalters mit diesen Optionen (Text + Polster je Option). */
	public static int segmentedWidth(Font f, String[] opts) {
		int w = 4;
		for (String o : opts) {
			w += width(f, o) + 16;
		}
		return w;
	}

	/** Segment-Schalter: alle Optionen sichtbar, die gewaehlte ist blau hinterlegt. Gibt die Options-Breiten zurueck. */
	public static void segmented(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String[] opts, int sel, int mx, int my) {
		fill(g, x, y, w, h, h / 2, 0x0EFFFFFF);
		int[] xs = segmentEdges(f, x, w, opts);
		for (int i = 0; i < opts.length; i++) {
			int sx = xs[i];
			int sw = xs[i + 1] - xs[i];
			boolean hov = mx >= sx && mx < sx + sw && my >= y && my < y + h;
			if (i == sel) {
				fill(g, sx, y + 2, sw, h - 4, (h - 4) / 2, 0x2CFFFFFF);
			} else if (hov) {
				fill(g, sx, y + 2, sw, h - 4, (h - 4) / 2, 0x1CFFFFFF);
			}
			center(g, f, fit(f, opts[i], sw - 6), sx + sw / 2, y + (h - 8) / 2, i == sel ? 0xFFFFFFFF : (hov ? TEXT : DIM));
		}
	}

	/** Grenzen der Segmente: Breite proportional zur Textlaenge, gesamt genau w. */
	public static int[] segmentEdges(Font f, int x, int w, String[] opts) {
		int[] out = new int[opts.length + 1];
		int inner = w - 4;
		int total = 0;
		int[] tw = new int[opts.length];
		for (int i = 0; i < opts.length; i++) {
			tw[i] = width(f, opts[i]) + 16;
			total += tw[i];
		}
		double acc = 0;
		out[0] = x + 2;
		for (int i = 0; i < opts.length; i++) {
			acc += tw[i] * inner / (double) Math.max(1, total);
			out[i + 1] = x + 2 + (int) Math.round(acc);
		}
		return out;
	}

	/** Index des Segments unter der Maus oder -1. */
	public static int segmentAt(Font f, int x, int y, int w, int h, String[] opts, double mx, double my) {
		if (my < y || my >= y + h || mx < x || mx >= x + w) {
			return -1;
		}
		int[] xs = segmentEdges(f, x, w, opts);
		for (int i = 0; i < opts.length; i++) {
			if (mx >= xs[i] && mx < xs[i + 1]) {
				return i;
			}
		}
		return -1;
	}

	/** Schmale Scrollleiste; gibt {daumenY, daumenH} zurueck. */
	public static int[] scrollbar(GuiGraphicsExtractor g, int x, int y, int h, int content, int view, int scroll, boolean active) {
		int max = Math.max(1, content - view);
		int thumbH = Math.max(18, (int) ((long) h * view / Math.max(1, content)));
		int thumbY = y + (int) ((h - thumbH) * (scroll / (double) max));
		fill(g, x, y, 4, h, 2, 0x12FFFFFF);
		fill(g, x, thumbY, 4, thumbH, 2, active ? 0xFFFFFFFF : 0x70FFFFFF);
		return new int[]{thumbY, thumbH};
	}

	/** Scroll-Wert, wenn der Daumen bei Maus-y gezogen wird (grabOffset = Abstand Maus zum Daumen-Anfang). */
	public static int scrollFromThumb(double my, int y, int h, int content, int view, int grabOffset) {
		int max = Math.max(0, content - view);
		int thumbH = Math.max(18, (int) ((long) h * view / Math.max(1, content)));
		double f = (my - grabOffset - y) / Math.max(1.0, h - thumbH);
		return (int) Math.round(Math.max(0, Math.min(1, f)) * max);
	}

	public static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}
}
