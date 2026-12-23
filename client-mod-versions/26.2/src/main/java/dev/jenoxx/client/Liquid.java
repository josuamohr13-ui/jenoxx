package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Arrays;

/**
 * Fluessiges Glas: weiches Bild der Welt in der Flaeche, am Rand gebogenes Licht wie bei einer Linse, dazu
 * Glanzlichter, die der Maus folgen. Rechnet nur die Formen aus, gezeichnet wird in {@link Glass}.
 */
final class Liquid {
	/** Aufteilung des Umrisses: Punkte je Ecke und je gerader Kante. */
	private static final int EDGE = 5, MAX_ARC = 24, MAX = 4 * (MAX_ARC + 1 + EDGE);
	private static int ARC, N;
	private static final float[] COS = new float[MAX], SIN = new float[MAX];
	/** Tiefen der Linse (Anteil an der Randbreite). */
	private static final float[] LENS = {0f, 0.07f, 0.16f, 0.27f, 0.4f, 0.56f, 0.76f, 1f};

	/** Grosse Rundungen (Emote-Rad) brauchen mehr Punkte, sonst sieht man Ecken. */
	private static void detail(int arc) {
		if (arc == ARC) {
			return;
		}
		ARC = arc;
		N = 4 * (ARC + 1 + EDGE);
		for (int c = 0; c < 4; c++) {
			for (int i = 0; i <= ARC; i++) {
				double a = Math.PI + c * Math.PI / 2 + i * Math.PI / 2 / ARC; // links oben beginnend, im Uhrzeigersinn
				COS[c * (ARC + 1) + i] = (float) Math.cos(a);
				SIN[c * (ARC + 1) + i] = (float) Math.sin(a);
			}
		}
	}

	private Liquid() {}

	/** Soll das Bild der Welt gemerkt werden? Nur mit offenem JenoXx-Menue in einer Welt. */
	static boolean wanted(Minecraft mc) {
		return mc.level != null && mc.gui.screen() != null && Settings.TH_LIQUID.bool()
				&& mc.gui.screen().getClass().getName().startsWith("dev.jenoxx.client.");
	}

	/** Kann gerade echtes Glas gezeichnet werden? Sonst nehmen die Menues das einfache Milchglas. */
	static boolean on() {
		return !Ui.hud && Settings.TH_LIQUID.bool() && Glass.ready();
	}

	// ---- Netz sammeln ----

	private static float[] v = new float[4096];
	private static int[] c = new int[1024];
	private static int n;

	private static void vert(float x, float y, float u, float w, int col) {
		if (n == c.length) {
			c = Arrays.copyOf(c, n * 2);
			v = Arrays.copyOf(v, n * 8);
		}
		v[n * 4] = x;
		v[n * 4 + 1] = y;
		v[n * 4 + 2] = u;
		v[n * 4 + 3] = w;
		c[n++] = col;
	}

	private static void draw(GuiGraphicsExtractor g, int tex) {
		Glass.mesh(g, tex, v, c, n);
		n = 0;
	}

	// ---- Umriss ----

	private static float x, y, w, h, r;
	private static final float[] NX = new float[MAX], NY = new float[MAX];
	/** Umrisspunkte zweier benachbarter Ringe. */
	private static float[] px = new float[MAX], py = new float[MAX], qx = new float[MAX], qy = new float[MAX];
	private static float sx, sy, tx, ty, gw, gh, lx, ly;

	private static void shape(GuiGraphicsExtractor g, float ax, float ay, float aw, float ah, float ar) {
		x = ax;
		y = ay;
		w = aw;
		h = ah;
		r = Math.max(0.5f, Math.min(ar, Math.min(w, h) / 2f));
		detail(r > 40 ? MAX_ARC : 8);
		float[] p = Glass.pose(g);
		sx = p[0];
		sy = p[1];
		tx = p[2];
		ty = p[3];
		gw = g.guiWidth();
		gh = g.guiHeight();
		int k = 0;
		for (int q = 0; q < 4; q++) {
			for (int i = 0; i <= ARC; i++, k++) {
				NX[k] = COS[q * (ARC + 1) + i];
				NY[k] = SIN[q * (ARC + 1) + i];
			}
			for (int i = 0; i < EDGE; i++, k++) {
				NX[k] = q == 0 || q == 2 ? 0 : q == 1 ? 1 : -1;
				NY[k] = q == 0 ? -1 : q == 2 ? 1 : 0;
			}
		}
		// Licht kommt von oben links und wandert ein wenig mit der Maus
		Minecraft mc = Minecraft.getInstance();
		double mx = mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth());
		double ang = Math.toRadians(-128 + 46 * (Math.max(0, Math.min(1, mx)) - 0.5) * 2);
		lx = (float) Math.cos(ang);
		ly = (float) Math.sin(ang);
	}

	/** Umriss um d nach innen versetzt. */
	private static void ring(float d, float[] ox, float[] oy) {
		float m = Math.max(r, d), rr = Math.max(0, r - d);
		float x0 = x + m, y0 = y + m, x1 = x + w - m, y1 = y + h - m;
		int k = 0;
		for (int q = 0; q < 4; q++) {
			float ccx = q == 0 || q == 3 ? x0 : x1, ccy = q < 2 ? y0 : y1;
			for (int i = 0; i <= ARC; i++, k++) {
				ox[k] = ccx + NX[k] * rr;
				oy[k] = ccy + NY[k] * rr;
			}
			float nx = q == 0 || q == 1 ? x1 : x0, ny = q == 1 || q == 2 ? y1 : y0;
			float bx = nx + (q == 1 ? rr : q == 3 ? -rr : 0), by = ny + (q == 0 ? -rr : q == 2 ? rr : 0);
			float axx = ox[k - 1], ayy = oy[k - 1];
			for (int i = 0; i < EDGE; i++, k++) {
				float f = (i + 1f) / (EDGE + 1f);
				ox[k] = axx + (bx - axx) * f;
				oy[k] = ayy + (by - ayy) * f;
			}
		}
	}

	private static void swap() {
		float[] a = px, b = py;
		px = qx;
		py = qy;
		qx = a;
		qy = b;
	}

	/** Glanz an diesem Umrisspunkt (0..1): hell zum Licht hin und schwaecher gegenueber. */
	private static float shine(int i, float ax, float ay) {
		float dn = NX[i] * lx + NY[i] * ly;
		float dq = ((ax - x - w / 2) / (w / 2) * lx + (ay - y - h / 2) / (h / 2) * ly) / 1.4f;
		float s = 0.5f * dn + 0.5f * dq;
		float a = Math.min(1, Math.abs(s) * 1.12f);
		return a * a * (s > 0 ? 1f : 0.62f);
	}

	private static float u(float ax) {
		return (ax * sx + tx) / gw;
	}

	private static float t(float ay) {
		return (ay * sy + ty) / gh;
	}

	/** Weiche Kante: halbe Breite eines echten Pixels. */
	private static float soft(GuiGraphicsExtractor g) {
		double gui = Minecraft.getInstance().getWindow().getGuiScale();
		return (float) (0.55 / Math.max(0.5, gui * Math.abs(sx)));
	}

	/** Bild der Welt in der Flaeche; am Rand (Breite rim) wird es wie in einer Linse nach innen gebogen. */
	private static void body(GuiGraphicsExtractor g, int tex, float rim, float bend, float alpha) {
		float e = soft(g);
		int full = Math.round(255 * alpha) << 24 | 0xFFFFFF;
		ring(-e, px, py);
		float pa = bend;
		boolean first = true;
		for (int k = 0; k < LENS.length; k++) {
			float d = k == 0 ? e : e + (rim - e) * LENS[k];
			float a = bend * (1 - LENS[k]) * (1 - LENS[k]);
			ring(d, qx, qy);
			for (int i = 0; i < N; i++) {
				int j = (i + 1) % N;
				int co = first ? 0xFFFFFF : full;
				vert(px[i], py[i], u(px[i] - NX[i] * pa), t(py[i] - NY[i] * pa), co);
				vert(px[j], py[j], u(px[j] - NX[j] * pa), t(py[j] - NY[j] * pa), co);
				vert(qx[j], qy[j], u(qx[j] - NX[j] * a), t(qy[j] - NY[j] * a), full);
				vert(qx[i], qy[i], u(qx[i] - NX[i] * a), t(qy[i] - NY[i] * a), full);
			}
			first = false;
			pa = a;
			swap();
		}
		fan(full, full, true);
		draw(g, tex);
	}

	/** Innenflaeche ab dem letzten Ring. */
	private static void fan(int top, int bottom, boolean uv) {
		float mx = x + w / 2, my = y + h / 2;
		int mid = Ui.argbMix(top, bottom, 0.5);
		for (int i = 0; i < N; i++) {
			int j = (i + 1) % N;
			vert(px[i], py[i], uv ? u(px[i]) : 0, uv ? t(py[i]) : 0, at(top, bottom, py[i]));
			vert(px[j], py[j], uv ? u(px[j]) : 0, uv ? t(py[j]) : 0, at(top, bottom, py[j]));
			vert(mx, my, uv ? u(mx) : 0, uv ? t(my) : 0, mid);
			vert(mx, my, uv ? u(mx) : 0, uv ? t(my) : 0, mid);
		}
	}

	private static int at(int top, int bottom, float py) {
		return top == bottom ? top : Ui.argbMix(top, bottom, Math.max(0, Math.min(1, (py - y) / h)));
	}

	/** Klares, staerker gebogenes Bild nur am Rand, nach innen auslaufend; mit einem Hauch Farbsaum. */
	private static void refraction(GuiGraphicsExtractor g, int tex, float rim, float bend, float alpha) {
		float e = soft(g);
		for (int pass = 0; pass < 3; pass++) {
			// 0 = Bild, 1/2 = rot und blau leicht versetzt (Farbsaum wie bei dickem Glas)
			float shift = pass == 0 ? 1f : pass == 1 ? 0.86f : 1.16f;
			float al = pass == 0 ? alpha : alpha * 0.3f;
			int rgb = pass == 0 ? 0xFFFFFF : pass == 1 ? 0xFFB4A8 : 0xA8C8FF;
			ring(-e, px, py);
			float pa = bend * shift;
			int pc = rgb;
			for (int k = 0; k < LENS.length; k++) {
				float d = k == 0 ? e : e + (rim - e) * LENS[k];
				float q = 1 - LENS[k];
				float a = bend * shift * q * q;
				int co = Math.round(255 * al * (float) Math.pow(q, 1.3)) << 24 | rgb;
				ring(d, qx, qy);
				for (int i = 0; i < N; i++) {
					int j = (i + 1) % N;
					vert(px[i], py[i], u(px[i] - NX[i] * pa), t(py[i] - NY[i] * pa), pc);
					vert(px[j], py[j], u(px[j] - NX[j] * pa), t(py[j] - NY[j] * pa), pc);
					vert(qx[j], qy[j], u(qx[j] - NX[j] * a), t(qy[j] - NY[j] * a), co);
					vert(qx[i], qy[i], u(qx[i] - NX[i] * a), t(qy[i] - NY[i] * a), co);
				}
				pc = co;
				pa = a;
				swap();
			}
		}
		draw(g, tex);
	}

	/** Einfarbige Flaeche (Verlauf oben - unten) mit glatter Kante. */
	private static void tint(GuiGraphicsExtractor g, int top, int bottom) {
		float e = soft(g);
		ring(-e, px, py);
		ring(e, qx, qy);
		for (int i = 0; i < N; i++) {
			int j = (i + 1) % N;
			int ci = at(top, bottom, py[i]), cj = at(top, bottom, py[j]);
			vert(px[i], py[i], 0, 0, ci & 0xFFFFFF);
			vert(px[j], py[j], 0, 0, cj & 0xFFFFFF);
			vert(qx[j], qy[j], 0, 0, cj);
			vert(qx[i], qy[i], 0, 0, ci);
		}
		swap();
		fan(top, bottom, false);
	}

	/** Band zwischen zwei Tiefen; Deckkraft haengt vom Glanz an der Stelle ab (base + k * Glanz). */
	private static void band(float d0, float d1, float base0, float k0, float base1, float k1, int rgb) {
		ring(d0, px, py);
		ring(d1, qx, qy);
		for (int i = 0; i < N; i++) {
			int j = (i + 1) % N;
			float si = shine(i, px[i], py[i]), sj = shine(j, px[j], py[j]);
			vert(px[i], py[i], 0, 0, a(base0 + k0 * si) | rgb);
			vert(px[j], py[j], 0, 0, a(base0 + k0 * sj) | rgb);
			vert(qx[j], qy[j], 0, 0, a(base1 + k1 * sj) | rgb);
			vert(qx[i], qy[i], 0, 0, a(base1 + k1 * si) | rgb);
		}
	}

	private static int a(float f) {
		return Math.round(255 * Math.max(0, Math.min(1, f))) << 24;
	}

	/** Lichtkante (feiner Strich) und weiches Leuchten nach innen. */
	private static void light(GuiGraphicsExtractor g, float base, float k, float glow, float depth) {
		float e = soft(g), wd = Math.max(2 * e, 0.8f);
		if (glow > 0) {
			band(0, depth * 0.35f, glow * 0.35f, glow, glow * 0.12f, glow * 0.4f, 0xFFFFFF);
			band(depth * 0.35f, depth, glow * 0.12f, glow * 0.4f, 0, 0, 0xFFFFFF);
		}
		band(-e, e, 0, 0, base, k, 0xFFFFFF);
		band(e, wd, base, k, base, k, 0xFFFFFF);
		band(wd, wd + 2 * e, base, k, 0, 0, 0xFFFFFF);
	}

	/** Weicher Schatten: mehrere Baender nach aussen, unten etwas laenger. */
	private static void shade(GuiGraphicsExtractor g, float size, float alpha) {
		float ox = x, oy = y;
		y += size * 0.22f;
		float[] d = {size * 0.3f, 0, -size * 0.3f, -size * 0.62f, -size};
		float[] k = {alpha, alpha * 0.8f, alpha * 0.42f, alpha * 0.14f, 0};
		for (int i = 0; i + 1 < d.length; i++) {
			band(d[i], d[i + 1], k[i], 0, k[i + 1], 0, 0);
		}
		x = ox;
		y = oy;
		draw(g, Glass.NONE);
	}

	// ---- Fertige Teile ----

	/** Farbe der Scheibe durchsichtiger (k > 1) oder dichter (k < 1) machen. */
	private static int clear(int argb, float k) {
		int al = argb >>> 24;
		return Look.alpha(argb, Math.round(k <= 1 ? 245 - (245 - al) * k : al * (1 - (k - 1) * 0.75f)));
	}

	/** Grosse Scheibe aus dickem Milchglas. */
	static void pane(GuiGraphicsExtractor g, int ax, int ay, int aw, int ah, int ar, int top, int bottom) {
		boolean dark = Look.dark();
		shape(g, ax, ay, aw, ah, Look.r(ar));
		float rim = Math.min(Math.min(aw, ah) * 0.28f, 15f);
		shade(g, 16, dark ? 0.34f : 0.17f);
		body(g, Glass.SOFT, rim, rim * 1.5f, 1f);
		float k = Settings.TH_GLASS.get() / 50f; // 1 = normal, kleiner = dichter, groesser = klarer
		tint(g, clear(top, k), clear(bottom, k));
		draw(g, Glass.NONE);
		refraction(g, Glass.CLEAR, rim, rim * 2.1f, dark ? 0.8f : 0.72f);
		light(g, dark ? 0.12f : 0.5f, dark ? 0.86f : 0.5f, dark ? 0.15f : 0.34f, rim);
		if (!dark) {
			band(-0.6f, 0.2f, 0, 0, 0.12f, 0, 0);
		}
		draw(g, Glass.NONE);
	}

	/** Kachel auf der Scheibe: duenne Linse mit Lichtkante. on = eingeschaltet (heller), hover weich 0..1. */
	static void tile(GuiGraphicsExtractor g, int ax, int ay, int aw, int ah, int ar, int fill, float hover, float on) {
		boolean dark = Look.dark();
		shape(g, ax, ay, aw, ah, Look.r(ar));
		float rim = Math.min(Math.min(aw, ah) * 0.3f, 9f);
		tint(g, Look.alpha(fill, (fill >>> 24) * 5 / 4), Look.alpha(fill, (fill >>> 24) * 4 / 5));
		draw(g, Glass.NONE);
		refraction(g, Glass.SOFT, rim, rim * 3f, (dark ? 0.42f : 0.35f) + 0.2f * on + 0.12f * hover);
		light(g, dark ? 0.05f + 0.06f * on : 0.35f, (dark ? 0.32f : 0.4f) + 0.34f * on + 0.2f * hover,
				(dark ? 0.035f : 0.16f) + 0.07f * on + 0.04f * hover, rim);
		if (!dark) {
			band(-0.5f, 0.4f, 0, 0, 0.07f + 0.06f * on, 0, 0);
		}
		draw(g, Glass.NONE);
	}

	/** Klare Linse (Knopf direkt ueber der Welt): man sieht die Welt gebogen durch. */
	static void lens(GuiGraphicsExtractor g, int ax, int ay, int aw, int ah, int ar, int top, int bottom) {
		shape(g, ax, ay, aw, ah, Look.r(ar));
		float rim = Math.min(aw, ah) * 0.46f;
		shade(g, 11, 0.3f);
		body(g, Glass.SOFT, rim, rim * 1.3f, 1f);
		tint(g, top, bottom);
		draw(g, Glass.NONE);
		refraction(g, Glass.CLEAR, rim, rim * 2f, 0.85f);
		light(g, 0.25f, 0.75f, 0.24f, rim * 0.8f);
		draw(g, Glass.NONE);
	}

	/** Gefuellte Glas-Pille in einer Farbe (Auswahl, Hauptknopf): Glanz oben, Lichtkante. */
	static void gem(GuiGraphicsExtractor g, int ax, int ay, int aw, int ah, int ar, int color) {
		shape(g, ax, ay, aw, ah, Look.r(ar));
		int al = color >>> 24;
		shade(g, 5, 0.2f * al / 255f);
		tint(g, Look.alpha(color, al * 96 / 100), Look.alpha(Look.mix(color, 0x808088, 0.1), al * 80 / 100));
		draw(g, Glass.NONE);
		light(g, 0.2f, 0.8f, 0.22f, Math.min(aw, ah) * 0.3f);
		draw(g, Glass.NONE);
	}
}
