package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Das JenoXx-Design: Milchglas-Flaechen, Schwarz/Weiss oder eine eigene Akzentfarbe, runde oder eckige Ecken,
 * Schrift Inter statt Minecraft-Pixelschrift. Faellt die Schrift aus, greift automatisch die Standardschrift.
 */
public final class Ui {
	// ---- Palette (wird von Look.update() je nach Design gesetzt) ----
	public static int ON_ACCENT = 0xFF0B0B0C;
	public static int SURFACE = 0x22FFFFFF;
	public static int HILITE = 0x30FFFFFF;
	public static int TRACK = 0x30FFFFFF;
	public static int SHADE = 0x52000000;
	public static int PANEL = 0xB0101420;
	public static int PANEL_RING = 0x3CFFFFFF;
	public static int CARD = 0x1AFFFFFF;
	public static int CARD_HOVER = 0x2AFFFFFF;
	public static int CARD_RING = 0x22FFFFFF;
	public static int FIELD = 0x30000000;
	public static int ACCENT = 0xFF5CB8FF;
	public static int ACCENT_DEEP = 0xFF2F7FE0;
	public static int TEXT = 0xFFF4F7FC;
	public static int DIM = 0xFFA3ACBF;
	public static int MUTE = 0xFF6E778B;
	public static int GREEN = 0xFF1FA35A;
	public static int GREEN_HI = 0xFF2BB96B;
	public static int RED = 0xFFD2494F;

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

	public static int BG = 0xE0080A10;
	public static int SIDEBAR = 0x50000000;
	public static int LINE = 0x14FFFFFF;
	public static int TILE = 0x0FFFFFFF;
	public static int TILE_HOVER = 0x1CFFFFFF;
	public static int BLUE = 0xFF3D8BFF;
	public static int BLUE_HI = 0xFF5C9DFF;
	public static int BLUE_SOFT = 0x333D8BFF;
	public static int BLUE_TEXT = 0xFF8CBBFF;

	static {
		Look.update();
	}

	private Ui() {}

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
	static double pixelScale(GuiGraphicsExtractor g) {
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

	/** Nur die obere bzw. untere Zeile eines 9-Teile-Rechtecks (runde Ecken mit weicher Kante). */
	private static void nineCap(GuiGraphicsExtractor g, Identifier[] set, int x, int y, int w, int h, int r, int argb, boolean top) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
			return;
		}
		int d = Math.max(1, Math.min(r, Math.min(w, h) / 2));
		int idx = pick(d * pixelScale(g));
		Identifier tex = set[idx];
		final int c = SIZES[idx];
		final int src = 3 * c;
		int mw = w - 2 * d;
		if (top) g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0, 0, d, d, c, c, src, src, argb);
		if (top) g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - d, y, src - c, 0, d, d, c, c, src, src, argb);
		if (!top) g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + h - d, 0, src - c, d, d, c, c, src, src, argb);
		if (!top) g.blit(RenderPipelines.GUI_TEXTURED, tex, x + w - d, y + h - d, src - c, src - c, d, d, c, c, src, src, argb);
		if (mw > 0) {
			if (top) g.blit(RenderPipelines.GUI_TEXTURED, tex, x + d, y, c, 0, mw, d, c, c, src, src, argb);
			if (!top) g.blit(RenderPipelines.GUI_TEXTURED, tex, x + d, y + h - d, c, src - c, mw, d, c, c, src, src, argb);
		}
	}

	/** Flaeche in Menues (Ecken je nach Design rund oder eckig). */
	public static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		nine(g, FILL, x, y, w, h, Look.r(r), argb);
	}

	/** Duenner Rahmen in Menues. */
	public static void ring(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		nine(g, RING, x, y, w, h, Look.r(r), argb);
	}

	/** Abgerundete Flaeche unabhaengig vom Menue-Design (fuer HUD und Welt-Anzeigen mit eigenen Einstellungen). */
	public static void fillRaw(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		nine(g, FILL, x, y, w, h, r, argb);
	}

	public static void ringRaw(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		nine(g, RING, x, y, w, h, r, argb);
	}

	/** Milchglas: Schatten, Flaeche, heller Lichtrand oben und feiner Rahmen. */
	public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int fill) {
		if (Liquid.on()) {
			int a = Look.dark() ? 0xA0 : 0xA8;
			Liquid.pane(g, x, y, w, h, r, Look.alpha(fill, a - 0x10), Look.alpha(fill, a + 0x10));
			return;
		}
		shadow(g, x, y, w, h, r);
		fill(g, x, y, w, h, r, fill);
		int rr = Look.r(r);
		g.fill(x + Math.max(2, rr), y + 1, x + w - Math.max(2, rr), y + 2, HILITE);
		ring(g, x, y, w, h, r, PANEL_RING);
	}

	/** Kleines Fenster ueber dem Menue (Auswahl, Farbwaehler): deckend, damit weder Spiel noch Text durchscheinen. */
	public static void popup(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		int base = 0xFF000000 | PANEL;
		shadow(g, x, y, w, h, r);
		if (Look.square()) {
			fill(g, x, y, w, h, r, base);
		} else {
			gradient(g, x, y, w, h, r, argbMix(base, 0xFFFFFFFF, Look.dark() ? 0.13 : 0.7), argbMix(base, 0xFFFFFFFF, Look.dark() ? 0.03 : 0.1));
		}
		ring(g, x, y, w, h, r, Look.dark() ? 0x52FFFFFF : 0x30000000);
	}

	/** Auswahl oder Hauptknopf in einer kraeftigen Farbe: Glas-Pille mit Glanz (ohne Glas-Effekt eine einfache Flaeche). */
	public static void gem(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
		if (Liquid.on()) {
			Liquid.gem(g, x, y, w, h, r, color);
		} else {
			fill(g, x, y, w, h, r, color);
		}
	}

	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int fill, int ring) {
		fill(g, x, y, w, h, r, fill);
		if ((ring >>> 24) != 0) {
			ring(g, x, y, w, h, r, ring);
		}
	}

	/** Weicher Schatten unter einer Flaeche. */
	public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		int a = SHADE >>> 24;
		fill(g, x - 6, y - 2, w + 12, h + 12, r + 8, Look.alpha(0, a / 5));
		fill(g, x - 3, y, w + 6, h + 6, r + 4, Look.alpha(0, a / 3));
		fill(g, x - 1, y + 1, w + 2, h + 2, r + 1, Look.alpha(0, a / 3));
	}

	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		glass(g, x, y, w, h, r, PANEL);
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
		fill(g, x, y, w, h, r, on ? (hover ? BLUE_HI : BLUE) : (hover ? Look.alpha(TRACK, (TRACK >>> 24) + 24) : TRACK));
		int d = h - 4;
		int kx = on ? x + w - d - 2 : x + 2;
		fill(g, kx, y + 3, d, d, d / 2, 0x30000000);
		fill(g, kx, y + 2, d, d, d / 2, on ? ON_ACCENT : 0xFFFFFFFF);
	}

	/** Schalter mit Zwischenstellung (k = 0 aus .. 1 an), fuer weiche Uebergaenge. */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float k, boolean hover) {
		int off = hover ? Look.alpha(TRACK, (TRACK >>> 24) + 24) : TRACK;
		fill(g, x, y, w, h, h / 2, argbMix(off, hover ? BLUE_HI : BLUE, k));
		int d = h - 4;
		int kx = Math.round(x + 2 + (w - d - 4) * k);
		fill(g, kx, y + 3, d, d, d / 2, 0x30000000);
		fill(g, kx, y + 2, d, d, d / 2, argbMix(0xFFFFFFFF, ON_ACCENT, k));
	}

	/** Weisses UI-Symbol (textures/gui/ui/NAME.png, 128x128), eingefaerbt mit tint. */
	public static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int tint) {
		g.blit(RenderPipelines.GUI_TEXTURED, tex(name), x, y, 0f, 0f, size, size, 128, 128, 128, 128, tint);
	}

	/** Ganzes Bild aus dem ui-Ordner (px x px), beliebig gestreckt und eingefaerbt. */
	public static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int px, int tint) {
		g.blit(RenderPipelines.GUI_TEXTURED, tex(name), x, y, 0f, 0f, w, h, px, px, px, px, tint);
	}

	/** Farbquadrat (bei Rainbow zweifarbig animiert). */
	public static void swatch(GuiGraphicsExtractor g, int x, int y, int w, int h, Setting color) {
		fill(g, x, y, w, h, 4, LINE | 0xFF000000 & 0x60FFFFFF);
		fill(g, x + 1, y + 1, w - 2, h - 2, 3, FIELD | 0xFF000000);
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

	/** Weicher Lichtfleck. */
	public static void glow(GuiGraphicsExtractor g, int cx, int cy, int radius, int argb) {
		g.blit(RenderPipelines.GUI_TEXTURED, tex("glow"), cx - radius, cy - radius, 0f, 0f, radius * 2, radius * 2, 128, 128, 128, 128, argb);
	}

	/** Runder Symbol-Knopf (Kreis mit Symbol), z. B. Zahnrad oder Papierkorb. */
	public static void iconButton(GuiGraphicsExtractor g, String icon, int x, int y, int size, boolean hover, int hoverFill, int tint) {
		fill(g, x, y, size, size, size / 2, hover ? TILE_HOVER : TILE);
		int is = Math.max(6, size - 8);
		icon(g, icon, x + (size - is) / 2, y + (size - is) / 2, is, hover ? TEXT : tint);
	}

	/** Breite eines Segment-Schalters mit diesen Optionen (Text + Polster je Option). */
	public static int segmentedWidth(Font f, String[] opts) {
		int w = 4;
		for (String o : opts) {
			w += width(f, o) + 16;
		}
		return w;
	}

	/** Segment-Schalter: alle Optionen sichtbar, die gewaehlte liegt auf einer hellen Glas-Pille. Gibt die Options-Breiten zurueck. */
	public static void segmented(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String[] opts, int sel, int mx, int my) {
		fill(g, x, y, w, h, h / 2, FIELD);
		ring(g, x, y, w, h, h / 2, LINE);
		int[] xs = segmentEdges(f, x, w, opts);
		for (int i = 0; i < opts.length; i++) {
			int sx = xs[i];
			int sw = xs[i + 1] - xs[i];
			boolean hov = mx >= sx && mx < sx + sw && my >= y && my < y + h;
			if (i == sel) {
				fill(g, sx, y + 3, sw, h - 4, (h - 4) / 2, 0x22000000);
				fill(g, sx, y + 2, sw, h - 4, (h - 4) / 2, SURFACE);
			} else if (hov) {
				fill(g, sx, y + 2, sw, h - 4, (h - 4) / 2, TILE);
			}
			center(g, f, fit(f, opts[i], sw - 6), sx + sw / 2, y + (h - 8) / 2, i == sel ? TEXT : (hov ? TEXT : DIM));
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
		fill(g, x, y, 4, h, 2, LINE);
		fill(g, x, thumbY, 4, thumbH, 2, active ? TEXT : MUTE);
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
	// ---- Hilfen fuer Bildschirme, die nach dem Design dazugekommen sind (Cosmetics, MCStory, Emotes ...) ----

	/** Vordergrund (helle Flaeche) und Schrift darauf. */
	public static final int WHITE = 0xFFEDEDEE;
	public static final int INK = 0xFF111113;
	/** Wird waehrend des HUD-Zeichnens gesetzt. */
	public static boolean hud;

	public static boolean light() {
		return !hud && !Look.dark();
	}

	public static int tone(int argb) {
		return argb;
	}

	public static int pick(int dark, int lightCol) {
		return light() ? lightCol : dark;
	}

	public static int blue(int alpha) {
		return (alpha << 24) | (BLUE & 0xFFFFFF);
	}

	public static int deep(int alpha) {
		return (alpha << 24) | (ACCENT_DEEP & 0xFFFFFF);
	}

	public static int fade(int argb, float k) {
		int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, k)));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	public static int lerp(int c1, int c2, float t) {
		return Look.mix(c1, c2, Math.max(0f, Math.min(1f, t)));
	}

	public static void veil(GuiGraphicsExtractor g, int w, int h, int alpha) {
		g.fill(0, 0, w, h, light() ? ((Math.min(255, alpha * 2) << 24) | 0xF2F2F4) : (alpha << 24));
	}

	public static void sheen(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int alpha) {
		g.fill(x + Math.max(2, r), y + 1, x + w - Math.max(2, r), y + 2, (alpha << 24) | 0xFFFFFF);
	}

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

	// ---- Milchglas im iOS-Stil (Mod-Menue) ----

	/** ARGB-Mischung inklusive Deckkraft. */
	public static int argbMix(int a, int b, double t) {
		int aa = a >>> 24, ba = b >>> 24;
		return (((int) Math.round(aa + (ba - aa) * t)) << 24) | (Look.mix(a, b, t) & 0xFFFFFF);
	}

	/** Abgerundete Flaeche mit senkrechtem Farbverlauf. Ecken weich aus der Textur, Mitte als Streifen. */
	public static void gradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int top, int bottom) {
		if (w <= 0 || h <= 0) {
			return;
		}
		int rr = Look.r(r);
		int d = Math.max(1, Math.min(rr, Math.min(w, h) / 2));
		nineCap(g, FILL, x, y, w, h, rr, argbMix(top, bottom, d / (2.0 * h)), true);
		nineCap(g, FILL, x, y, w, h, rr, argbMix(top, bottom, 1 - d / (2.0 * h)), false);
		for (int i = d; i < h - d; i++) {
			g.fill(x, y + i, x + w, y + i + 1, argbMix(top, bottom, i / (double) Math.max(1, h - 1)));
		}
	}

	/** Grosse Milchglas-Flaeche: neutral, durchscheinend, mit Lichtkante, die nach unten auslaeuft. */
	public static void iosGlass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		boolean lightMode = !Look.dark();
		if (Liquid.on()) {
			Liquid.pane(g, x, y, w, h, r, lightMode ? 0xA4FFFFFF : 0x86161619, lightMode ? 0x92F1F1F5 : 0xA008080A);
			return;
		}
		shadow(g, x, y, w, h, r);
		gradient(g, x, y, w, h, r, lightMode ? 0xCCFFFFFF : 0x9A1C1C20, lightMode ? 0xB4F1F1F5 : 0xB40A0A0C);
		edge(g, x, y, w, h, r, lightMode ? 0xE0FFFFFF : 0x58FFFFFF, lightMode ? 0x1E000000 : 0x1AFFFFFF);
	}

	/** Rahmen wie eine Glaskante: oben hell, unten zart. */
	public static void edge(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int top, int bottom) {
		int rr = Look.r(r);
		ring(g, x, y, w, h, r, bottom);
		if (w > 2 * rr && h > 2 * rr) {
			nineCap(g, RING, x, y, w, h, rr, top, true);
			// Licht laeuft an den Seiten weich nach unten aus
			int end = Math.min(y + h - rr, y + rr + 40);
			g.fillGradient(x, y + rr, x + 1, end, top, top & 0xFFFFFF);
			g.fillGradient(x + w - 1, y + rr, x + w, end, top, top & 0xFFFFFF);
		}
	}

	/** Glas-Kachel auf dem Glas. on = eingeschaltet: helleres Glas mit klarer Kante; hover 0..1 weich. */
	public static void iosTile(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float hover, float on) {
		boolean lightMode = !Look.dark();
		int off = lightMode ? 0x70FFFFFF : 0x0EFFFFFF;
		int lit = lightMode ? 0xE6FFFFFF : 0x2AFFFFFF;
		int c = argbMix(off, lit, on);
		int add = Math.round(hover * (lightMode ? 24 : 14));
		c = Look.alpha(c, (c >>> 24) + add);
		if (Liquid.on()) {
			Liquid.tile(g, x, y, w, h, r, c, hover, on);
			return;
		}
		fill(g, x, y, w, h, r, c);
		int hi = lightMode ? argbMix(0x14000000, 0x30000000, on) : argbMix(0x16FFFFFF, 0x4CFFFFFF, on);
		int lo = lightMode ? argbMix(0x10000000, 0x24000000, on) : argbMix(0x0EFFFFFF, 0x20FFFFFF, on);
		edge(g, x, y, w, h, r, Look.alpha(hi, (hi >>> 24) + add), lo);
	}

	/** Hintergrund hinter dem Mod-Menue: dezenter Verlauf ueber der unscharfen Welt (schwarz/weiss). */
	public static void iosBackdrop(GuiGraphicsExtractor g, int w, int h) {
		boolean lightMode = !Look.dark();
		int dim = Settings.TH_DIM.get();
		if (dim > 0) {
			g.fill(0, 0, w, h, Math.round(dim * 2.55f) << 24);
		}
		if (Liquid.on()) { // die Welt bleibt klar, weich ist sie nur im Glas
			g.fillGradient(0, 0, w, h, lightMode ? 0x2CFFFFFF : 0x36000000, lightMode ? 0x40F2F2F6 : 0x62000000);
			return;
		}
		int top = lightMode ? 0x38FFFFFF : 0x4C000000;
		int bottom = lightMode ? 0x60EEEEF2 : 0x80000000;
		for (int i = 0; i < h; i += 2) {
			g.fill(0, i, w, Math.min(h, i + 2), argbMix(top, bottom, i / (double) Math.max(1, h)));
		}
	}
}
