package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * "Onyx"-Design des JenoXx Clients: neutrales schwarzes Milchglas mit heller Glanzkante oben, schwebende Flaechen
 * mit weichem Schatten, weisse Auswahl-Pillen, gruene Schalter fuer "an" und Blau als Akzent. Die Rundungen kommen aus
 * 9-Slice-Texturen (fill_* / ring_*), die Schrift ist Poppins (faellt sie aus, greift die Standardschrift).
 */
public final class Ui {
	// ---- Palette (Onyx: neutrales Schwarz statt Blaugrau) ----
	public static final int PANEL = 0xA00C0D11;
	public static final int PANEL_RING = 0x30FFFFFF;
	public static final int CARD = 0x10FFFFFF;
	public static final int CARD_HOVER = 0x1DFFFFFF;
	public static final int CARD_RING = 0x1AFFFFFF;
	public static final int FIELD = 0x48000000;
	public static int ACCENT = 0xFF5CB8FF;
	public static int ACCENT_DEEP = 0xFF2F7FE0;
	public static final int TEXT = 0xFFF5F5F7;
	public static final int DIM = 0xFFA1A1AA;
	public static final int MUTE = 0xFF6B6B76;
	public static final int GREEN = 0xFF22B567;
	public static final int GREEN_HI = 0xFF34CC7A;
	public static final int RED = 0xFFE5484D;

	/** Onyx: fast weisse Flaeche (gewaehlte Pille) und fast schwarze Schrift darauf. */
	public static final int WHITE = 0xFFF2F2F4;
	public static final int INK = 0xFF0B0B0D;
	/** Glas fuer Popups (Ausklapplisten, Farbwaehler, Tooltips): fast deckend. */
	public static final int POPUP = 0xF40A0A0C;
	/** Milchglas: Fenster (heller, durchsichtiger) und dichtere Variante fuer Dock/Leisten. */
	public static final int GLASS = 0xA00C0D11;
	public static final int GLASS_DENSE = 0xB40C0D11;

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

	// ---- Flaechen ----
	public static final int BG = 0xEA060607;
	public static final int SIDEBAR = 0x5A000000;
	public static final int LINE = 0x12FFFFFF;
	public static final int TILE = 0x0CFFFFFF;
	public static final int TILE_HOVER = 0x18FFFFFF;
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

	/** Weiss mit eigenem Alpha (fuer Glas-Toene). */
	public static int white(int alpha) {
		return (alpha << 24) | 0xFFFFFF;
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

	/** Weicher, schwebender Schatten unter einer Flaeche (drei Lagen, nach unten verschoben). */
	public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		fill(g, x - 6, y - 2, w + 12, h + 12, r + 8, 0x0E000000);
		fill(g, x - 3, y, w + 6, h + 7, r + 5, 0x16000000);
		fill(g, x - 1, y + 1, w + 2, h + 3, r + 2, 0x20000000);
	}

	/**
	 * Glanz von oben: die obere Haelfte der Flaeche wird in drei Stufen leicht aufgehellt, dazu eine hellere Kante oben.
	 * So wirkt das schwarze Glas wie eine echte Scheibe. alpha = Staerke (z. B. 0x12).
	 */
	public static void sheen(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int alpha) {
		if (w <= 0 || h <= 0 || alpha <= 0) {
			return;
		}
		// acht feine Stufen (50 % .. 8 % der Hoehe) -> weicher Verlauf ohne sichtbare Streifen
		int step = Math.max(1, Math.round(alpha / 8f));
		for (int i = 0; i < 8; i++) {
			int p = h * (50 - i * 6) / 100;
			if (p < 2) {
				continue;
			}
			g.enableScissor(x, y, x + w, y + p);
			fill(g, x, y, w, h, r, white(step));
			g.disableScissor();
		}
		// helle Oberkante (Licht faellt von oben auf die Scheibe)
		g.enableScissor(x, y, x + w, y + Math.max(2, Math.min(r, h / 2)));
		ring(g, x, y, w, h, r, white(Math.min(0xFF, alpha * 2 + 0x10)));
		g.disableScissor();
	}

	/** Schwarzes Milchglas mit Schatten, Glanz und feinem Rand (Grundform aller Fenster). */
	public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int fill) {
		shadow(g, x, y, w, h, r);
		fill(g, x, y, w, h, r, fill);
		frost(g, x, y, w, h, r, 1f);
	}

	/** Milchglas-Schicht: weisser Hauch, Glanz von oben, helle Kante oben und feiner Rand (k = Deckkraft 0..1). */
	public static void frost(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float k) {
		fill(g, x, y, w, h, r, white(Math.round(0x09 * k)));
		sheen(g, x, y, w, h, r, Math.round(0x18 * k));
		ring(g, x, y, w, h, r, fade(PANEL_RING, k));
	}

	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		glass(g, x, y, w, h, r, PANEL);
	}

	/** Popup-Flaeche (Ausklappliste, Farbwaehler): fast deckendes Schwarz mit hellerem Rand. */
	public static void popup(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		shadow(g, x, y, w, h, r);
		shadow(g, x, y + 2, w, h, r);
		fill(g, x, y, w, h, r, POPUP);
		sheen(g, x, y, w, h, r, 0x10);
		ring(g, x, y, w, h, r, 0x2AFFFFFF);
	}

	// ---- Bausteine ----

	/** Pille mit zentriertem Text. */
	public static void pill(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String label, int fill, int ring, int textColor) {
		box(g, x, y, w, h, h / 2, fill, ring);
		center(g, f, fit(f, label, w - 8), x + w / 2, y + (h - 8) / 2, textColor);
	}

	/**
	 * Onyx-Knopf: 0 Glas, 1 Akzent (blau mit Glanz), 2 gruen, 3 Gefahr (rot getoent, bei Hover voll rot), 4 weiss.
	 * hover 0..1 (weich animiert). Gibt die Schriftfarbe zurueck.
	 */
	public static int button(GuiGraphicsExtractor g, int x, int y, int w, int h, int kind, float hover, boolean enabled) {
		int r = Math.min(8, h / 2);
		float k = enabled ? clamp01(hover) : 0f;
		int text;
		switch (kind) {
			case 1 -> {
				if (k > 0.02f) {
					glow(g, x + w / 2, y + h / 2, w / 2 + 8, blue(Math.round(0x38 * k)));
				}
				fill(g, x, y, w, h, r, lerp(BLUE, BLUE_HI, k));
				sheen(g, x, y, w, h, r, 0x1C);
				text = 0xFFFFFFFF;
			}
			case 2 -> {
				fill(g, x, y, w, h, r, lerp(GREEN, GREEN_HI, k));
				sheen(g, x, y, w, h, r, 0x1C);
				text = 0xFFFFFFFF;
			}
			case 3 -> {
				fill(g, x, y, w, h, r, lerp(0x30E5484D, 0xFFE5484D, k));
				ring(g, x, y, w, h, r, lerp(0x70E5484D, 0xFFFF7A7E, k));
				text = lerp(0xFFFFA4A7, 0xFFFFFFFF, k);
			}
			case 4 -> {
				fill(g, x, y, w, h, r, lerp(WHITE, 0xFFFFFFFF, k));
				text = INK;
			}
			default -> {
				fill(g, x, y, w, h, r, lerp(0x14FFFFFF, 0x26FFFFFF, k));
				sheen(g, x, y, w, h, r, 0x0A);
				ring(g, x, y, w, h, r, lerp(0x1EFFFFFF, 0x46FFFFFF, k));
				text = lerp(0xFFE4E4E7, 0xFFFFFFFF, k);
			}
		}
		if (!enabled) {
			fill(g, x, y, w, h, r, 0x70000000);
			text = MUTE;
		}
		return text;
	}

	/** Animierter Zustand der Schalter (nach Position), damit sie weich umschalten: {Wert, Zeit in ns}. */
	private static final Map<Long, double[]> TOGGLES = new HashMap<>();
	/** Animierte Position der weissen Pille in Segment-Schaltern. */
	private static final Map<Long, double[]> SEGS = new HashMap<>();

	private static long key(int x, int y, int w, int h) {
		return ((long) x << 40) ^ ((long) (y & 0xFFFFF) << 16) ^ ((long) w << 8) ^ h;
	}

	/** Runder Schalter: an = gruen, weisser Knopf gleitet weich hin und her. */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on, boolean hover) {
		float t = animStep(TOGGLES, key(x, y, w, h), on ? 1f : 0f, 16f);
		int r = h / 2;
		int off = hover ? 0x34FFFFFF : 0x22FFFFFF;
		int onCol = hover ? GREEN_HI : GREEN;
		fill(g, x, y, w, h, r, lerp(off, onCol, t));
		if (t < 0.98f) {
			ring(g, x, y, w, h, r, white(Math.round(0x1C * (1f - t))));
		}
		int d = h - 4;
		int kx = Math.round(x + 2 + (w - d - 4) * t);
		fill(g, kx, y + 3, d, d, d / 2, 0x40000000);
		fill(g, kx, y + 2, d, d, d / 2, on || t > 0.5f ? 0xFFFFFFFF : 0xFFD4D4D8);
	}

	/** Zeitbasierte, weiche Annaeherung an target (unabhaengig von der Bildrate). */
	private static float animStep(Map<Long, double[]> map, long key, float target, float speed) {
		long now = System.nanoTime();
		if (map.size() > 512) {
			map.clear();
		}
		double[] st = map.computeIfAbsent(key, k -> new double[]{target, now});
		double dt = Math.min(0.1, Math.max(0, (now - st[1]) / 1e9));
		st[1] = now;
		st[0] += (target - st[0]) * Math.min(1.0, dt * speed);
		if (Math.abs(st[0] - target) < 0.004) {
			st[0] = target;
		}
		return (float) st[0];
	}

	/** Weisses UI-Symbol (textures/gui/ui/NAME.png, 64x64). */
	public static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int tint) {
		g.blit(RenderPipelines.GUI_TEXTURED, tex(name), x, y, 0f, 0f, size, size, 64, 64, 64, 64, tint);
	}

	/** Farbquadrat (bei Rainbow zweifarbig animiert). */
	public static void swatch(GuiGraphicsExtractor g, int x, int y, int w, int h, Setting color) {
		fill(g, x, y, w, h, 5, 0x30FFFFFF);
		fill(g, x + 1, y + 1, w - 2, h - 2, 4, 0xFF0B0B0D);
		if (color.rainbow()) {
			int half = (w - 4) / 2;
			fill(g, x + 2, y + 2, w - 4, h - 4, 3, color.argb());
			g.fill(x + 2 + half, y + 2, x + w - 2, y + h - 2, 0xFF000000 | Draw.rainbowRgb(0.5f));
		} else {
			fill(g, x + 2, y + 2, w - 4, h - 4, 3, color.argb());
		}
		sheen(g, x + 2, y + 2, w - 4, h - 4, 3, 0x18);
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

	/** Symbol-Knopf (abgerundetes Quadrat mit Symbol), z. B. Zahnrad oder Papierkorb. */
	public static void iconButton(GuiGraphicsExtractor g, String icon, int x, int y, int size, boolean hover, int hoverFill, int tint) {
		int r = Math.max(3, size * 3 / 10);
		box(g, x, y, size, size, r, hover ? hoverFill : 0x10FFFFFF, hover ? 0x30FFFFFF : 0x14FFFFFF);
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

	/** Segment-Schalter: schwarze Rinne, die gewaehlte Option ist eine weisse Pille, die weich hinueber gleitet. */
	public static void segmented(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String[] opts, int sel, int mx, int my) {
		box(g, x, y, w, h, h / 2, 0x48000000, 0x16FFFFFF);
		int[] xs = segmentEdges(f, x, w, opts);
		if (sel >= 0 && sel < opts.length) {
			long k = key(x, y, w, h);
			float px = animStep(SEGS, k, xs[sel], 18f);
			float pw = animStep(SEGS, k ^ 0x5A5A5A5AL, xs[sel + 1] - xs[sel], 18f);
			fill(g, Math.round(px), y + 2, Math.round(pw), h - 4, (h - 4) / 2, WHITE);
		}
		for (int i = 0; i < opts.length; i++) {
			int sx = xs[i];
			int sw = xs[i + 1] - xs[i];
			boolean hov = mx >= sx && mx < sx + sw && my >= y && my < y + h;
			if (i != sel && hov) {
				fill(g, sx, y + 2, sw, h - 4, (h - 4) / 2, 0x16FFFFFF);
			}
			center(g, f, fit(f, opts[i], sw - 6), sx + sw / 2, y + (h - 8) / 2, i == sel ? INK : (hov ? TEXT : DIM));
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

	/** Schmale Scrollleiste (feine Rinne, Daumen wird bei Hover hell); gibt {daumenY, daumenH} zurueck. */
	public static int[] scrollbar(GuiGraphicsExtractor g, int x, int y, int h, int content, int view, int scroll, boolean active) {
		int max = Math.max(1, content - view);
		int thumbH = Math.max(18, (int) ((long) h * view / Math.max(1, content)));
		int thumbY = y + (int) ((h - thumbH) * (scroll / (double) max));
		fill(g, x + 1, y, 2, h, 1, 0x0EFFFFFF);
		fill(g, x, thumbY, 4, thumbH, 2, active ? 0xD8FFFFFF : 0x4CFFFFFF);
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

	// ---- Farben ----

	public static float clamp01(float v) {
		return v < 0f ? 0f : (v > 1f ? 1f : v);
	}

	/** Mischt zwei ARGB-Farben (t = 0..1). */
	public static int lerp(int c1, int c2, float t) {
		t = clamp01(t);
		int a = Math.round(((c1 >>> 24) & 0xFF) + (((c2 >>> 24) & 0xFF) - ((c1 >>> 24) & 0xFF)) * t);
		int r = Math.round(((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
		int gg = Math.round(((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
		int b = Math.round((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
		return (a << 24) | (r << 16) | (gg << 8) | b;
	}

	/** Farbe mit zusaetzlichem Deckungsfaktor k (0..1). */
	public static int fade(int argb, float k) {
		int a = Math.round(((argb >>> 24) & 0xFF) * clamp01(k));
		return (a << 24) | (argb & 0xFFFFFF);
	}
}
