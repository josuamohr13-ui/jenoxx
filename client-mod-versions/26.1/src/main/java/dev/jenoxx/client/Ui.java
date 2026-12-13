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
 * "Mono"-Design des JenoXx Clients: deckende, flache Flaechen ohne Glas, kleine Ecken, feine Linien und nur Schwarz,
 * Weiss und Grau. Ausgewaehltes wird invertiert (helle Flaeche, dunkle Schrift). Es gibt einen dunklen und einen hellen
 * Modus: alle Farben sind fuer Dunkel festgelegt, im hellen Modus dreht tone() neutrale Farben (Grau/Schwarz/Weiss)
 * automatisch um; bunte Farben (Gruen, Rot, Gold ...) bleiben. So funktionieren auch alle anderen Menues ohne Umbau.
 * Die Rundungen kommen aus 9-Slice-Texturen (fill_* / ring_*), die Schrift ist Poppins.
 */
public final class Ui {
	// ---- Palette (Mono, dunkler Modus; der helle Modus entsteht ueber tone()) ----
	public static final int PANEL = 0xF6151517;
	public static final int PANEL_RING = 0xFF2A2A2E;
	public static final int CARD = 0xFF1C1C1F;
	public static final int CARD_HOVER = 0xFF242428;
	public static final int CARD_RING = 0xFF2C2C31;
	public static final int FIELD = 0xFF0F0F11;
	public static int ACCENT = 0xFFE8E8EA;
	public static int ACCENT_DEEP = 0xFF3F3F46;
	public static final int TEXT = 0xFFF2F2F3;
	public static final int DIM = 0xFF9B9BA2;
	public static final int MUTE = 0xFF62626A;
	public static final int GREEN = 0xFF22B567;
	public static final int GREEN_HI = 0xFF34CC7A;
	public static final int RED = 0xFFE5484D;

	/** Vordergrund (ausgewaehlte Flaeche) und Schrift darauf. */
	public static final int WHITE = 0xFFEDEDEE;
	public static final int INK = 0xFF111113;
	/** Popups (Ausklapplisten, Farbwaehler, Tooltips): deckend. */
	public static final int POPUP = 0xFF1B1B1E;
	/** Fenster und dichtere Leisten (Namen aus dem Glas-Design, jetzt deckend). */
	public static final int GLASS = 0xF6151517;
	public static final int GLASS_DENSE = 0xFA151517;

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
	public static final int BG = 0xFA101012;
	public static final int SIDEBAR = 0xFF111113;
	public static final int LINE = 0xFF27272B;
	public static final int TILE = 0xFF1C1C1F;
	public static final int TILE_HOVER = 0xFF242428;
	/** Akzent: im Mono-Design ein neutrales Grau (mit "Accent colour in menus" die echte Akzentfarbe). */
	public static int BLUE = 0xFF3F3F46;
	public static int BLUE_HI = 0xFF52525B;
	public static int BLUE_SOFT = 0x333F3F46;
	public static int BLUE_TEXT = 0xFFD4D4D8;

	private Ui() {}

	// ---- Hell / Dunkel ----

	/** Wird waehrend des HUD-Zeichnens gesetzt: das HUD bleibt immer wie es ist. */
	public static boolean hud;
	/** Kurz ausschalten, um etwas ohne Umfaerben zu zeichnen (z. B. Bilder-Vorschau). */
	public static boolean noTone;

	/** Heller Modus aktiv? (nur in JenoXx-Menues und im JenoXx-Esc-Menue, nie im HUD) */
	public static boolean light() {
		if (hud || noTone || Settings.CL_THEME.get() != 1) {
			return false;
		}
		var s = net.minecraft.client.Minecraft.getInstance().screen;
		if (s == null) {
			return false;
		}
		if (s instanceof net.minecraft.client.gui.screens.PauseScreen) {
			return Settings.CL_PAUSE.bool();
		}
		return s.getClass().getName().startsWith("dev.jenoxx");
	}

	/**
	 * Farbe fuer den aktuellen Modus: im hellen Modus werden neutrale Farben (kaum Buntheit) umgedreht, Weiss wird
	 * Schwarz und umgekehrt. Bunte Farben bleiben, Alpha bleibt.
	 */
	public static int tone(int argb) {
		if ((argb >>> 24) == 0 || !light()) {
			return argb;
		}
		return invertNeutral(argb);
	}

	private static int invertNeutral(int argb) {
		int r = (argb >> 16) & 0xFF, gg = (argb >> 8) & 0xFF, b = argb & 0xFF;
		int max = Math.max(r, Math.max(gg, b)), min = Math.min(r, Math.min(gg, b));
		if (max - min > 34) {
			return argb;
		}
		// leicht warmes Papierweiss statt reinem Weiss
		int nr = 255 - r, ng = 255 - gg, nb = 255 - b;
		if (nr > 200) {
			nb = Math.max(0, nb - 3);
		}
		return (argb & 0xFF000000) | (nr << 16) | (ng << 8) | nb;
	}

	/**
	 * Feste Farbe je Modus: dark im dunklen, lightCol im hellen Modus (wird so vorbereitet, dass tone() genau lightCol
	 * ergibt). Fuer Stellen, an denen die automatische Umkehr nicht passt.
	 */
	public static int pick(int dark, int lightCol) {
		return light() ? invertNeutral(lightCol) : dark;
	}

	/** Schleier hinter den Menues (dunkel: abdunkeln, hell: aufhellen). */
	public static void veil(GuiGraphicsExtractor g, int w, int h, int alpha) {
		g.fill(0, 0, w, h, light() ? ((Math.min(255, alpha * 3) << 24) | 0xF2F2EF) : (alpha << 24));
	}

	/** Akzentfarbe (siehe Accent) mit eigenem Alpha, z. B. blue(0xA0). */
	public static int blue(int alpha) {
		return (alpha << 24) | (BLUE & 0xFFFFFF);
	}

	/** Dunklere Akzentfarbe mit eigenem Alpha. */
	public static int deep(int alpha) {
		return (alpha << 24) | (ACCENT_DEEP & 0xFFFFFF);
	}

	/** Weiss mit eigenem Alpha (im hellen Modus wird daraus Schwarz). */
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
		Txt.drawString(g, f, c(s, REG), x, y, tone(color), false);
	}

	public static void text(GuiGraphicsExtractor g, Font f, String s, Identifier font, int x, int y, int color) {
		Txt.drawString(g, f, c(s, font), x, y, tone(color), false);
	}

	public static void center(GuiGraphicsExtractor g, Font f, String s, int cx, int y, int color) {
		Txt.drawString(g, f, c(s, REG), cx - width(f, s) / 2, y, tone(color), false);
	}

	public static void right(GuiGraphicsExtractor g, Font f, String s, int rx, int y, int color) {
		Txt.drawString(g, f, c(s, REG), rx - width(f, s), y, tone(color), false);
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

	/** Abgerundete Flaeche (ARGB, auch halbtransparent). */
	public static void fill(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		nine(g, FILL, x, y, w, h, r, tone(argb));
	}

	/** Duenner abgerundeter Rahmen. */
	public static void ring(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		nine(g, RING, x, y, w, h, r, tone(argb));
	}

	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int fill, int ring) {
		fill(g, x, y, w, h, r, fill);
		if ((ring >>> 24) != 0) {
			ring(g, x, y, w, h, r, ring);
		}
	}

	/** Flacher, kurzer Schatten (eine Lage, leicht nach unten versetzt; im hellen Modus zarter). */
	public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		boolean l = light();
		nine(g, FILL, x - 1, y + 1, w + 2, h + 3, r + 1, l ? 0x10000000 : 0x38000000);
		nine(g, FILL, x - 3, y + 2, w + 6, h + 6, r + 3, l ? 0x08000000 : 0x18000000);
	}

	/** Im Mono-Design gibt es keinen Glanz mehr (bleibt fuer aeltere Aufrufe erhalten). */
	public static void sheen(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int alpha) {
	}

	/** Fenster: deckende Flaeche mit feinem Rand und kurzem Schatten (Name aus dem Glas-Design). */
	public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int fill) {
		r = Math.min(r, 8);
		shadow(g, x, y, w, h, r);
		fill(g, x, y, w, h, r, 0xFF000000 | fill);
		ring(g, x, y, w, h, r, PANEL_RING);
	}

	/** Nur noch der feine Rand (k = Deckkraft 0..1). */
	public static void frost(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float k) {
		ring(g, x, y, w, h, Math.min(r, 8), fade(PANEL_RING, k));
	}

	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		glass(g, x, y, w, h, r, PANEL);
	}

	/** Popup-Flaeche (Ausklappliste, Farbwaehler): deckend, hellerer Rand, Schatten. */
	public static void popup(GuiGraphicsExtractor g, int x, int y, int w, int h, int r) {
		r = Math.min(r, 6);
		shadow(g, x, y, w, h, r);
		shadow(g, x, y + 2, w, h, r);
		fill(g, x, y, w, h, r, POPUP);
		ring(g, x, y, w, h, r, 0xFF34343A);
	}

	// ---- Bausteine ----

	/** Kleines Feld mit zentriertem Text (frueher eine Pille, jetzt mit kleinen Ecken). */
	public static void pill(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String label, int fill, int ring, int textColor) {
		box(g, x, y, w, h, Math.min(4, h / 2), fill, ring);
		center(g, f, fit(f, label, w - 8), x + w / 2, y + (h - 8) / 2, textColor);
	}

	/**
	 * Mono-Knopf: 0 normal (Flaeche mit Rand), 1 Haupt-Knopf (Vordergrund-Flaeche, dunkle Schrift), 2 gruen,
	 * 3 Gefahr (roter Rand, bei Hover voll rot), 4 wie 1. hover 0..1 (weich animiert). Gibt die Schriftfarbe zurueck.
	 */
	public static int button(GuiGraphicsExtractor g, int x, int y, int w, int h, int kind, float hover, boolean enabled) {
		int r = Math.min(4, h / 2);
		float k = enabled ? clamp01(hover) : 0f;
		int text;
		switch (kind) {
			case 1, 4 -> {
				fill(g, x, y, w, h, r, lerp(WHITE, 0xFFFFFFFF, k));
				text = INK;
			}
			case 2 -> {
				fill(g, x, y, w, h, r, lerp(GREEN, GREEN_HI, k));
				text = 0xFFFFFFFF;
			}
			case 3 -> {
				fill(g, x, y, w, h, r, lerp(CARD, RED, k));
				ring(g, x, y, w, h, r, lerp(0xFF7A2E31, RED, k));
				text = lerp(0xFFFF8A8E, 0xFFFFFFFF, k);
			}
			default -> {
				fill(g, x, y, w, h, r, lerp(CARD, 0xFF2A2A2F, k));
				ring(g, x, y, w, h, r, lerp(CARD_RING, 0xFF45454C, k));
				text = lerp(0xFFDCDCDF, 0xFFFFFFFF, k);
			}
		}
		if (!enabled) {
			fill(g, x, y, w, h, r, 0x80000000);
			text = MUTE;
		}
		return text;
	}

	/** Animierter Zustand der Schalter (nach Position), damit sie weich umschalten: {Wert, Zeit in ns}. */
	private static final Map<Long, double[]> TOGGLES = new HashMap<>();
	/** Animierte Position der Auswahl in Segment-Schaltern. */
	private static final Map<Long, double[]> SEGS = new HashMap<>();

	private static long key(int x, int y, int w, int h) {
		return ((long) x << 40) ^ ((long) (y & 0xFFFFF) << 16) ^ ((long) w << 8) ^ h;
	}

	/** Eckiger Schalter: aus = dunkle Rinne mit grauem Knopf links, an = helle Flaeche mit dunklem Knopf rechts. */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on, boolean hover) {
		float t = animStep(TOGGLES, key(x, y, w, h), on ? 1f : 0f, 16f);
		int r = Math.min(4, h / 2);
		fill(g, x, y, w, h, r, lerp(hover ? 0xFF16161A : FIELD, WHITE, t));
		ring(g, x, y, w, h, r, lerp(hover ? 0xFF4A4A52 : 0xFF34343A, WHITE, t));
		int d = h - 4;
		int kx = Math.round(x + 2 + (w - d - 4) * t);
		fill(g, kx, y + 2, d, d, Math.max(1, r - 1), lerp(hover ? 0xFF8A8A92 : 0xFF6A6A72, INK, t));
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

	/** UI-Symbol (textures/gui/ui/NAME.png, 64x64), eingefaerbt. */
	public static void icon(GuiGraphicsExtractor g, String name, int x, int y, int size, int tint) {
		g.blit(RenderPipelines.GUI_TEXTURED, tex(name), x, y, 0f, 0f, size, size, 64, 64, 64, 64, tone(tint));
	}

	/** Farbquadrat (bei Rainbow zweifarbig animiert). */
	public static void swatch(GuiGraphicsExtractor g, int x, int y, int w, int h, Setting color) {
		fill(g, x, y, w, h, 3, 0xFF3A3A40);
		boolean was = noTone;
		noTone = true; // die gewaehlte Farbe selbst nie umdrehen
		if (color.rainbow()) {
			int half = (w - 4) / 2;
			fill(g, x + 2, y + 2, w - 4, h - 4, 2, color.argb());
			g.fill(x + 2 + half, y + 2, x + w - 2, y + h - 2, 0xFF000000 | Draw.rainbowRgb(0.5f));
		} else {
			fill(g, x + 2, y + 2, w - 4, h - 4, 2, color.argb());
		}
		noTone = was;
	}

	/** Text in einer bestimmten Groesse (1 = normal). */
	public static void textScaled(GuiGraphicsExtractor g, Font f, String s, Identifier font, float x, float y, int color, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		Txt.drawString(g, f, c(s, font), 0, 0, tone(color), false);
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

	/** Breite eines gesperrten Textes (wie spaced). */
	public static float spacedWidth(Font f, String s, Identifier font, float gap, float scale) {
		float w = 0;
		for (int i = 0; i < s.length(); i++) {
			w += (width(f, s.substring(i, i + 1), font) + gap) * scale;
		}
		return w - gap * scale;
	}

	/** Kleine Ueberschrift in Grossbuchstaben mit Abstand (z. B. "GENERAL"). */
	public static void label(GuiGraphicsExtractor g, Font f, String s, int x, int y, int color) {
		spaced(g, f, s.toUpperCase(java.util.Locale.ROOT), BOLD, x, y, color, 1.2f, 0.62f);
	}

	/** Flaeche, bei der nur die unteren Ecken rund sind. */
	public static void fillBottom(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int argb) {
		g.enableScissor(x, y, x + w, y + h);
		fill(g, x, y - r - 2, w, h + r + 2, r, argb);
		g.disableScissor();
	}

	/** Im Mono-Design gibt es keine Lichtflecken mehr (bleibt fuer aeltere Aufrufe erhalten). */
	public static void glow(GuiGraphicsExtractor g, int cx, int cy, int radius, int argb) {
	}

	/** Symbol-Knopf (Quadrat mit kleinen Ecken), z. B. Zahnrad oder Papierkorb. */
	public static void iconButton(GuiGraphicsExtractor g, String icon, int x, int y, int size, boolean hover, int hoverFill, int tint) {
		int r = Math.min(4, size / 3);
		box(g, x, y, size, size, r, hover ? CARD_HOVER : CARD, hover ? 0xFF45454C : CARD_RING);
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

	/** Segment-Schalter: dunkle Rinne, die gewaehlte Option ist eine helle Flaeche, die weich hinueber gleitet. */
	public static void segmented(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, String[] opts, int sel, int mx, int my) {
		int r = Math.min(4, h / 2);
		box(g, x, y, w, h, r, FIELD, 0xFF2E2E33);
		int[] xs = segmentEdges(f, x, w, opts);
		if (sel >= 0 && sel < opts.length) {
			long k = key(x, y, w, h);
			float px = animStep(SEGS, k, xs[sel], 18f);
			float pw = animStep(SEGS, k ^ 0x5A5A5A5AL, xs[sel + 1] - xs[sel], 18f);
			fill(g, Math.round(px), y + 2, Math.round(pw), h - 4, Math.max(1, r - 1), WHITE);
		}
		for (int i = 0; i < opts.length; i++) {
			int sx = xs[i];
			int sw = xs[i + 1] - xs[i];
			boolean hov = mx >= sx && mx < sx + sw && my >= y && my < y + h;
			if (i != sel && hov) {
				fill(g, sx, y + 2, sw, h - 4, Math.max(1, r - 1), 0xFF222226);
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

	/** Schmale Scrollleiste (feine Linie, Daumen wird bei Hover hell); gibt {daumenY, daumenH} zurueck. */
	public static int[] scrollbar(GuiGraphicsExtractor g, int x, int y, int h, int content, int view, int scroll, boolean active) {
		int max = Math.max(1, content - view);
		int thumbH = Math.max(18, (int) ((long) h * view / Math.max(1, content)));
		int thumbY = y + (int) ((h - thumbH) * (scroll / (double) max));
		fill(g, x + 1, y, 2, h, 1, 0xFF222226);
		fill(g, x + 1, thumbY, 2, thumbH, 1, active ? 0xFFE0E0E3 : 0xFF55555C);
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

	/** Duenne Linie (1 Pixel) in Linienfarbe des Modus. */
	public static void hline(GuiGraphicsExtractor g, int x1, int x2, int y, int argb) {
		g.fill(x1, y, x2, y + 1, tone(argb));
	}

	/** Sonne/Mond-Symbol fuer den Hell/Dunkel-Schalter (aus Formen gezeichnet, keine eigene Textur). */
	public static void themeIcon(GuiGraphicsExtractor g, int x, int y, int size, int color, boolean sun) {
		if (sun) {
			int c = size / 2;
			int d = Math.max(4, size / 2);
			fill(g, x + c - d / 2, y + c - d / 2, d, d, d / 2, color);
			int col = tone(color);
			int o = c - 1;
			g.fill(x + c, y, x + c + 1, y + 2, col);
			g.fill(x + c, y + size - 2, x + c + 1, y + size, col);
			g.fill(x, y + c, x + 2, y + c + 1, col);
			g.fill(x + size - 2, y + c, x + size, y + c + 1, col);
			g.fill(x + 1, y + 1, x + 2, y + 2, col);
			g.fill(x + size - 2, y + 1, x + size - 1, y + 2, col);
			g.fill(x + 1, y + size - 2, x + 2, y + size - 1, col);
			g.fill(x + size - 2, y + size - 2, x + size - 1, y + size - 1, col);
			if (o < 0) {
				return;
			}
		} else {
			int d = size - 2;
			fill(g, x + 1, y + 1, d, d, d / 2, color);
			int bg = (color & 0xFF000000) | (CARD & 0xFFFFFF);
			fill(g, x + 1 + d * 2 / 5, y - 1, d, d, d / 2, bg);
		}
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
