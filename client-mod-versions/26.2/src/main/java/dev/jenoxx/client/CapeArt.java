package dev.jenoxx.client;

import java.util.Set;

/**
 * Bilder der animierten Umhaenge, reines Java ohne Minecraft-Klassen. Gezeichnet wird in 20 x 32 Einheiten
 * (von hinten gesehen, oben links = 0, 0) in beliebig vielen Pixeln; Kanten sind geglaettet.
 */
final class CapeArt {
	static final Set<String> IDS = Set.of("fire_cape", "ice_cape", "sun_cape", "soul_cape", "forest_cape", "sakura", "butterfly_cape", "void_cape", "frost_cape", "comet_cape", "celestial_cape", "galaxy",
			"flame", "lava", "rainbow", "ocean", "sunset", "matrix", "checker", "jenoxx");

	private final float t, aa;
	/** Wie stark das aktuelle Pixel leuchtet (0..1). */
	private float glow;
	private float r, g, b;

	private CapeArt(float t, float aa) {
		this.t = t;
		this.aa = aa;
	}

	/** Malt ein Bild: base = Farben, light = dieselben Farben mit der Leuchtkraft als Deckkraft. */
	static void paint(String id, float t, int w, int h, int[] base, int[] light) {
		CapeArt a = new CapeArt(t, 20f / w);
		a.prepare(id);
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				a.glow = 0;
				float x = (i + 0.5f) * 20 / w, y = (j + 0.5f) * 32 / h;
				a.pixel(id, x, y);
				// feiner dunkler Saum, damit der Umhang eine Kante hat
				float hem = Math.min(Math.min(x, 20 - x), Math.min(y, 32 - y));
				float k = hem < 0.45f ? 0.72f + 0.28f * hem / 0.45f : 1;
				int c = 0xFF000000 | b8(a.r * k) << 16 | b8(a.g * k) << 8 | b8(a.b * k);
				base[j * w + i] = c;
				light[j * w + i] = c & 0xFFFFFF | b8(a.glow * k) << 24;
			}
		}
	}

	private static int b8(float v) {
		return v <= 0 ? 0 : v >= 1 ? 255 : Math.round(v * 255);
	}

	// ---- Hilfen ----

	private static float sin(double v) {
		return (float) Math.sin(v);
	}

	private static float cos(double v) {
		return (float) Math.cos(v);
	}

	private static float c01(float v) {
		return v < 0 ? 0 : v > 1 ? 1 : v;
	}

	private static float step(float a, float b, float x) {
		x = c01((x - a) / (b - a));
		return x * x * (3 - 2 * x);
	}

	private static float rnd(int i) {
		return WingShapes.rnd(i);
	}

	private static float fbm(float x, float y) {
		return WingShapes.fbm(x, y);
	}

	private static float noise(float x, float y) {
		return WingShapes.noise(x, y);
	}

	private static float hyp(float x, float y) {
		return (float) Math.sqrt(x * x + y * y);
	}

	private static float fract(float v) {
		return v - (float) Math.floor(v);
	}

	private void set(int c) {
		r = (c >> 16 & 255) / 255f;
		g = (c >> 8 & 255) / 255f;
		b = (c & 255) / 255f;
	}

	/** Farbe c mit Deckkraft k darueber. */
	private void over(int c, float k) {
		if (k <= 0) {
			return;
		}
		k = Math.min(1, k);
		r += ((c >> 16 & 255) / 255f - r) * k;
		g += ((c >> 8 & 255) / 255f - g) * k;
		b += ((c & 255) / 255f - b) * k;
	}

	/** Licht dazu (addiert) und leuchten lassen. */
	private void light(int c, float k) {
		if (k <= 0.003f) {
			return;
		}
		r += (c >> 16 & 255) / 255f * k;
		g += (c >> 8 & 255) / 255f * k;
		b += (c & 255) / 255f * k;
		glow = Math.min(1, glow + k);
	}

	/** Deckkraft einer Form aus ihrem Abstand (innen negativ), mit weicher Kante. */
	private float in(float d) {
		return c01(0.5f - d / aa);
	}

	private void ramp(float f, int... cols) {
		f = c01(f) * (cols.length - 1);
		int i = Math.min(cols.length - 2, (int) f);
		set(cols[i]);
		over(cols[i + 1], f - i);
	}

	private static float line(float x, float y, float ax, float ay, float bx, float by) {
		float dx = bx - ax, dy = by - ay, k = c01(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy));
		return hyp(ax + dx * k - x, ay + dy * k - y);
	}

	/** Funkelnde Sterne auf einem Raster; einzelne grosse bekommen vier Strahlen. */
	private void stars(float x, float y, float size, float share, int seed, int col) {
		int cx = (int) Math.floor(x / size), cy = (int) Math.floor(y / size), h = cx * 7919 + cy * 104729 + seed;
		if (rnd(h) > share) {
			return;
		}
		float dx = x - (cx + 0.3f + 0.4f * rnd(h + 1)) * size, dy = y - (cy + 0.3f + 0.4f * rnd(h + 2)) * size;
		float tw = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * (0.08 + 0.14 * rnd(h + 3)) + h)), d = hyp(dx, dy);
		boolean big = rnd(h + 4) > 0.72f;
		float s = big ? 0.2f : 0.12f;
		light(col, tw * c01(1.3f - d / s));
		if (big) {
			float ray = size * 0.3f * tw;
			light(col, 0.8f * tw * (c01(1 - Math.abs(dx) / 0.1f) * c01(1 - Math.abs(dy) / ray) + c01(1 - Math.abs(dy) / 0.1f) * c01(1 - Math.abs(dx) / ray)));
			light(col, 0.12f * tw * c01(1 - d / (size * 0.3f)));
		}
	}

	/** Runder Lichtschein. */
	private void halo(int c, float d, float size, float k) {
		float f = c01(1 - d / size);
		light(c, k * f * f);
	}

	private float[] pts;

	private void prepare(String id) {
		switch (id) {
			case "void_cape" -> {
				// Blitz: neuer Verlauf alle fuenf Sekunden
				int seed = (int) (t / 100);
				pts = new float[18];
				float bx = 3 + rnd(seed) * 14;
				for (int i = 0; i < 9; i++) {
					pts[i * 2] = bx;
					pts[i * 2 + 1] = i * 3.4f;
					bx += (rnd(seed * 31 + i) - 0.5f) * 5;
				}
			}
			case "lava" -> {
				// Mittelpunkte der Platten, sie treiben langsam
				pts = new float[6 * 9 * 2];
				for (int k = 0; k < 54; k++) {
					pts[k * 2] = (k % 6 - 0.5f + 0.2f + 0.6f * rnd(k)) * 4.4f + 0.5f * sin(t * 0.02 + k);
					pts[k * 2 + 1] = (k / 6 - 0.5f + 0.2f + 0.6f * rnd(k + 90)) * 4.4f + 0.5f * cos(t * 0.017 + k * 2);
				}
			}
			default -> { }
		}
	}

	private void pixel(String id, float x, float y) {
		switch (id) {
			case "fire_cape" -> dragonEye(x, y, false);
			case "ice_cape" -> dragonEye(x, y, true);
			case "sun_cape" -> sunwing(x, y);
			case "soul_cape" -> soul(x, y);
			case "forest_cape" -> forest(x, y);
			case "sakura" -> sakura(x, y);
			case "butterfly_cape" -> butterflies(x, y);
			case "void_cape" -> hole(x, y);
			case "frost_cape" -> frost(x, y);
			case "comet_cape" -> comet(x, y);
			case "celestial_cape" -> celestial(x, y);
			case "galaxy" -> galaxy(x, y);
			case "flame" -> flame(x, y);
			case "lava" -> lava(x, y);
			case "rainbow" -> rainbow(x, y);
			case "ocean" -> ocean(x, y);
			case "sunset" -> sunset(x, y);
			case "matrix" -> matrix(x, y);
			case "checker" -> checker(x, y);
			default -> logo(x, y);
		}
	}

	// ---- Bilder ----

	/** Flammen: Rauschen, das nach oben zieht und sich selbst verbiegt. */
	private void flame(float x, float y) {
		float v = y / 32, wx = noise(x * 0.35f, y * 0.16f + t * 0.09f) - 0.5f;
		float n = fbm(x * 0.3f + wx * 1.6f, y * 0.17f + t * 0.13f), lick = noise(x * 0.55f + 9, y * 0.07f + t * 0.17f);
		float heat = v * 1.02f - 0.27f + (n - 0.5f) * 1.25f + (lick - 0.5f) * 0.5f * (1 - v * 0.6f);
		ramp(heat, 0xFF0B0304, 0xFF2A0605, 0xFF7E1206, 0xFFD9390A, 0xFFFF7A12, 0xFFFFB52A, 0xFFFFE27A, 0xFFFFF8DC);
		glow = step(0.22f, 0.6f, heat);
		for (int i = 0; i < 10; i++) { // Funken
			float life = fract(t * (0.011f + rnd(i) * 0.01f) + rnd(i + 20));
			float sx = 2 + rnd(i + 40) * 16 + sin(life * 9 + i) * 1.3f, sy = 27 - life * 27;
			float d = hyp(x - sx, y - sy);
			light(0xFFFFC45A, (1 - life) * c01(1.4f - d / 0.16f));
			halo(0xFFFF6A1A, d, 0.9f, 0.5f * (1 - life));
		}
	}

	/** Lava: Gesteinsplatten mit gluehenden Fugen. */
	private void lava(float x, float y) {
		float wx = x + (noise(x * 0.8f, y * 0.8f) - 0.5f) * 1.5f, wy = y + (noise(x * 0.8f + 40, y * 0.8f) - 0.5f) * 1.5f;
		float d1 = 1e9f, d2 = 1e9f;
		int id = 0;
		for (int k = 0; k < 54; k++) {
			float ox = wx - pts[k * 2], oy = wy - pts[k * 2 + 1];
			if (Math.abs(ox) > 7 || Math.abs(oy) > 7) {
				continue;
			}
			float d = hyp(ox, oy);
			if (d < d1) {
				d2 = d1;
				d1 = d;
				id = k;
			} else if (d < d2) {
				d2 = d;
			}
		}
		float gap = d2 - d1, rock = fbm(x * 0.9f + id * 3, y * 0.9f);
		float pulse = 0.65f + 0.35f * sin(t * 0.07 + fbm(x * 0.12f, y * 0.12f + t * 0.01f) * 9);
		ramp(rock * 0.9f + rnd(id) * 0.25f - 0.1f, 0xFF120A0A, 0xFF241513, 0xFF3A221C, 0xFF54332A);
		over(0xFF000000, 0.4f * step(1.5f, 0.3f, gap) * (1 - pulse * 0.6f));
		light(0xFFB82A06, 0.75f * pulse * step(1.5f, 0.1f, gap));
		light(0xFFFF7A14, pulse * step(0.62f, 0.12f, gap));
		light(0xFFFFE08A, pulse * step(0.26f, 0.02f, gap));
		for (int i = 0; i < 7; i++) {
			float life = fract(t * (0.006f + rnd(i) * 0.006f) + rnd(i + 8));
			float d = hyp(x - 2 - rnd(i + 30) * 16 - sin(life * 8 + i), y - 32 + life * 34);
			light(0xFFFFB04A, (1 - life) * c01(1.4f - d / 0.15f));
			halo(0xFFFF5A12, d, 0.8f, 0.4f * (1 - life));
		}
	}

	/** Galaxie: Spirale, die sich dreht, mit Nebel, Sternen und Sternschnuppe. */
	private void galaxy(float x, float y) {
		float dx = x - 10, dy = (y - 15) * 0.82f, ex = dx * 0.94f + dy * 0.34f, ey = (-dx * 0.34f + dy * 0.94f) * 1.25f;
		float d = hyp(ex, ey), a = (float) Math.atan2(ey, ex), wisp = fbm(x * 0.33f + 4, y * 0.33f);
		float turn = a * 2 - 4.6f * (float) Math.log(d + 0.9f) + t * 0.022f + (wisp - 0.5f) * 2.2f;
		float arm = (float) Math.pow(0.5f + 0.5f * sin(turn), 2.2), fall = (float) Math.exp(-d * 0.125f);
		float neb = fbm(x * 0.14f + t * 0.002f, y * 0.14f - t * 0.0015f);
		set(0xFF060512);
		over(0xFF1B1048, step(0.3f, 0.8f, neb) * 0.9f);
		over(0xFF0C2C66, step(0.45f, 0.9f, fbm(x * 0.12f + 30, y * 0.12f)) * 0.7f);
		over(0xFF5A2AA8, arm * fall * 1.25f * (0.6f + wisp * 0.7f));
		over(0xFFB05CF0, arm * arm * fall * 1.1f * wisp * 1.5f);
		light(0xFF4F8CFF, 0.38f * arm * fall * step(0.45f, 0.85f, wisp));
		halo(0xFFFFD9F2, d, 6.5f, 0.75f);
		light(0xFFFFF6E8, step(1.5f, 0.2f, d));
		stars(x, y, 2.3f, 0.62f, 11, 0xFFFFFFFF);
		stars(x + 1, y + 1, 1.15f, 0.22f, 77, 0xFFCFD8FF);
		shooting(x, y, 130, 0xFFFFFFFF, 0xFF8FB4FF);
	}

	/** Sternschnuppe von links oben nach rechts unten, alle every Ticks. */
	private void shooting(float x, float y, float every, int head, int tail) {
		float k = t % every;
		if (k > 26) {
			return;
		}
		int n = (int) (t / every);
		float sx = -4 + k * 1.15f, sy = 2 + rnd(n) * 12 + k * 0.55f, dx = x - sx, dy = y - sy;
		float along = -(dx * 0.902f + dy * 0.431f), across = Math.abs(dx * 0.431f - dy * 0.902f);
		if (along > -0.5f && along < 8) {
			float f = 1 - Math.max(0, along) / 8;
			light(tail, f * f * c01(1 - across / (0.08f + 0.22f * f)));
		}
		light(head, c01(1.4f - hyp(dx, dy) / 0.22f));
	}

	/** Regenbogen aus fliessender Seide. */
	private void rainbow(float x, float y) {
		float fold = sin(x * 0.55 + y * 0.12 + t * 0.045 + 2.4 * noise(x * 0.16f, y * 0.1f + t * 0.012f));
		float h = x * 0.018f + y * 0.03f + fold * 0.035f - t * 0.0045f, sheen = (float) Math.pow(0.5f + 0.5f * fold, 6);
		set(WingShapes.hsv(h, 0.74f - 0.22f * sheen, 0.82f + 0.18f * fold, 255));
		over(0xFF1A0F3A, 0.22f * c01(-fold));
		light(0xFFFFFFFF, 0.3f * sheen);
		glow = Math.max(glow * 0.6f, 0.25f);
		stars(x + 0.4f, y, 2.6f, 0.42f, 5, 0xFFFFFFFF);
	}

	/** Sonnenuntergang am Meer. */
	private void ocean(float x, float y) {
		float hz = 13.5f, sy = hz - 2.2f + 0.5f * sin(t * 0.012);
		if (y < hz) {
			ramp(y / hz, 0xFF1C1B4E, 0xFF4B2A74, 0xFFB2466F, 0xFFFF8154, 0xFFFFC277);
			float d = hyp(x - 10, y - sy);
			halo(0xFFFF9A50, d, 9, 0.45f);
			over(0xFFFFE9AE, in(d - 2.7f));
			glow = Math.max(glow, in(d - 2.7f));
			float cl = fbm(x * 0.16f + t * 0.006f, y * 0.75f), band = step(0.52f, 0.72f, cl) * step(0, 5, y);
			over(0xFFFFB08A, band * 0.75f);
			over(0xFF6A2F6E, band * 0.5f * step(0.6f, 0.8f, cl));
			stars(x, y, 2.4f, y < 5 ? 0.5f : 0, 3, 0xFFFFFFFF);
			for (int i = 0; i < 3; i++) { // Moewen
				float bx = ((t * 0.03f + i * 9) % 30) - 5, by = 4.5f + i * 1.7f + 0.3f * sin(t * 0.05 + i), wx = Math.abs(x - bx);
				float wing = by - (0.55f + 0.3f * sin(t * 0.25 + i * 2)) * sin(Math.min(1.1f, wx) * 2.6);
				over(0xFF2A1840, wx < 1.1f ? in(Math.abs(y - wing) - 0.11f) : 0);
			}
			return;
		}
		float f = (y - hz) / (32 - hz);
		ramp(f, 0xFFE0785E, 0xFF7A3D74, 0xFF1F3A78, 0xFF0C2352, 0xFF061331);
		// Wellen: Reihen, die nach vorn groesser werden
		float row = (float) Math.pow(f, 0.62) * 13, w = row + 0.42f * sin(x * (1.5 - f) + t * 0.05 + Math.floor(row) * 2.1) + 0.3f * noise(x * 0.5f, row + t * 0.02f);
		float crest = 1 - Math.abs(fract(w) - 0.5f) * 2;
		over(0xFF9FD3FF, (float) Math.pow(crest, 7) * (0.24f + 0.3f * f));
		over(0xFF030A20, 0.35f * step(0.5f, 0, crest));
		// Glitzerweg der Sonne
		float half = 1.4f + f * 4.6f, path = c01(1 - Math.abs(x - 10 + sin(row * 2.6 + t * 0.06) * 0.7f) / half);
		light(0xFFFFB766, path * (float) Math.pow(crest, 3) * (0.95f - 0.5f * f) * (0.55f + 0.45f * sin(row * 7 + x * 2.2 - t * 0.17)));
		// Gischt am Strand
		float shore = 29.6f + 0.7f * sin(x * 0.6 + t * 0.04) + 0.5f * sin(t * 0.03);
		over(0xFFE3C896, step(shore, shore + 0.5f, y));
		over(0xFFFFFFFF, 0.9f * step(0.55f, 0.1f, Math.abs(y - shore)));
	}

	/** Berge im Abendlicht, Wolken ziehen vorbei. */
	private void soul(float x, float y) {
		ramp(y / 32, 0xFF0C0F18, 0xFF10161F, 0xFF0E2430, 0xFF0B3447);
		over(0xFF1C2633, step(0.5f, 0.8f, fbm(x * 0.3f, y * 0.3f)) * 0.5f);
		// Seelenfeuer steigt von unten auf
		float v = y / 32, n = fbm(x * 0.3f + noise(x * 0.3f, y * 0.16f + t * 0.07f), y * 0.17f + t * 0.1f), heat = v * 1.3f - 0.8f + (n - 0.5f) * 1.15f;
		over(0xFF0B5E86, step(0.02f, 0.2f, heat));
		over(0xFF35D6EE, step(0.2f, 0.42f, heat));
		over(0xFFD8FFFF, step(0.44f, 0.66f, heat));
		glow = step(0.1f, 0.4f, heat) * 0.9f;
		// Schaedel mit Hoernern
		float cy = 11 + 0.25f * sin(t * 0.04), dx = Math.abs(x - 10), dy = y - cy, d = hyp(dx, dy);
		halo(0xFF1FA9CC, d, 9, 0.28f + 0.06f * sin(t * 0.09));
		float horn = Math.min(line(dx, dy, 3.6f, -2.6f, 6f, -3.8f) - 0.85f, Math.min(line(dx, dy, 6f, -3.8f, 7.1f, -6.4f) - 0.62f, line(dx, dy, 7.1f, -6.4f, 6.3f, -8.8f) - 0.3f));
		over(0xFF0A0D14, in(horn - 0.35f));
		over(0xFF5A6680, in(horn));
		over(0xFF35D6EE, in(horn) * step(-5, -8.4f, dy));
		float head = Math.min(ellD(dx, dy + 1.2f, 4.5f, 4f), Math.max(dx - 2.6f, Math.abs(dy - 3) - 1.7f));
		over(0xFF0A0D14, in(head - 0.45f));
		over(0xFFE9E2CC, in(head));
		over(0xFFAFA58A, in(head) * step(-1, 4.5f, dy) * 0.7f);
		float eye = ellD(dx - 1.95f, dy + 0.5f, 1.25f, 1.15f), nose = Math.max(dx - 0.55f + (dy - 1.3f) * -0.3f, Math.abs(dy - 1.6f) - 0.6f);
		over(0xFF0A0D14, Math.max(in(eye), in(nose)));
		float e = 0.75f + 0.25f * sin(t * 0.12);
		light(0xFF35D6EE, in(ellD(dx - 1.95f, dy + 0.35f, 0.72f, 0.66f)) * e);
		halo(0xFF35D6EE, hyp(dx - 1.95f, dy + 0.4f), 2, 0.5f * e);
		if (dy > 2.9f && dy < 4.8f && dx < 2.7f) { // Zaehne
			over(0xFF0A0D14, in(Math.abs(fract(dx / 1.05f + 0.5f) - 0.5f) * 1.05f - 0.12f));
		}
		for (int i = 0; i < 9; i++) { // Funken
			float life = fract(t * (0.006f + rnd(i) * 0.006f) + rnd(i + 20)), sx = 2 + rnd(i + 40) * 16 + sin(life * 8 + i), q = hyp(x - sx, y - 30 + life * 29);
			light(0xFF9AF2FF, (1 - life) * c01(1.5f - q / 0.18f));
			halo(0xFF35D6EE, q, 1, 0.35f * (1 - life));
		}
	}

	/** Drachenschuppen, zwischen denen es glueht, und ein grosses Auge, das sich umsieht und blinzelt. */
	private void dragonEye(float x, float y, boolean ice) {
		float ex = x - 10, ey = y - 12.5f, wide = 6.6f, blink = t % 150 < 9 ? Math.abs(t % 150 - 4.5f) / 4.5f : 1;
		// Schuppen stehen um das Auge herum und werden nach aussen groesser
		float row = y / 2.5f, best = -1, shade = 0, k = 0;
		for (int i = 1; i >= -1; i--) { // obere Reihe liegt ueber der unteren
			float rr = (float) Math.floor(row) - i, ox = x / 3f + (rr % 2 == 0 ? 0 : 0.5f), cx = (float) Math.floor(ox), dx = (ox - cx - 0.5f) * 3, dy = y - rr * 2.5f;
			float low = 2.5f * 1.5f - dx * dx * 0.62f; // unten zugespitzt
			if (dy >= 0 && dy < low) {
				best = low - dy;
				shade = dy / 3.75f;
				k = rnd((int) (cx * 31 + rr * 57));
				break;
			}
		}
		float wave = 0.5f + 0.5f * sin(t * 0.06 - y * 0.35 + x * 0.1), hot = fbm(x * 0.2f + 3, y * 0.2f - t * 0.02f);
		ramp(0.1f + shade * 0.62f + k * 0.18f, ice ? new int[]{0xFF0C1430, 0xFF1B3670, 0xFF2F6EB0, 0xFF6FC2E6} : new int[]{0xFF140A10, 0xFF2B111B, 0xFF56202A, 0xFF8E3A30});
		float seam = step(0.5f, 0.06f, best) * c01(hot * 1.6f - 0.35f + 0.35f * wave);
		over(0xFF000000, 0.35f * step(0.9f, 0.3f, best));
		light(ice ? 0xFF58C8F2 : 0xFFFF6A18, seam * 0.9f);
		light(ice ? 0xFFD8FAFF : 0xFFFFC04A, step(0.2f, 0.02f, best) * seam * 0.7f);
		// Augenlider: dicke Wuelste ueber und unter dem Auge
		float half = 3.1f * (1 - (ex / wide) * (ex / wide)), lid = Math.abs(ex) < wide + 1.6f ? Math.abs(ey) - Math.max(0, half) : 9;
		over(ice ? 0xFF0A1230 : 0xFF12080D, in(lid - 1.7f) * step(wide + 1.6f, wide - 0.4f, Math.abs(ex)));
		over(ice ? 0xFF3C78B8 : 0xFF6A2A2C, in(Math.abs(lid - 1.05f) - 0.34f) * step(wide + 1f, wide - 1f, Math.abs(ex)) * (ey < 0 ? 1 : 0.55f));
		float open = Math.max(0, half) * (0.06f + 0.94f * blink), ball = Math.abs(ey) - open;
		if (Math.abs(ex) < wide && ball < aa) {
			float look = 1.3f * sin(t * 0.021) * sin(t * 0.007 + 1), qx = ex - look, d = hyp(qx, ey * 0.92f), ang = (float) Math.atan2(ey, qx), fib = noise(ang * 9 + 30, d * 0.7f);
			float a = in(ball), or = r, og = g, ob = b;
			ramp(1 - d / 4.6f + (fib - 0.5f) * 0.5f, ice ? new int[]{0xFF0E2C66, 0xFF2A86CE, 0xFF7ADCF6, 0xFFF0FFFF} : new int[]{0xFF5C1008, 0xFFD23A0C, 0xFFFF9A22, 0xFFFFE88A});
			over(0xFF000000, 0.55f * step(1.1f, 0, -ball)); // Schatten vom Lid
			float slit = (0.34f + 0.3f * (0.5f + 0.5f * sin(t * 0.035))) * c01(1.15f - Math.abs(ey) / 3.1f);
			float glowing = 0.75f;
			over(0xFF08060A, in(Math.abs(qx) - slit));
			glowing *= 1 - in(Math.abs(qx) - slit);
			over(0xFFFFFFFF, 0.9f * in(ellD(ex + 1.5f - look * 0.4f, ey + 1.2f, 0.62f, 0.42f)));
			r = or + (r - or) * a;
			g = og + (g - og) * a;
			b = ob + (b - ob) * a;
			glow = Math.max(glow, glowing * a);
		}
		halo(ice ? 0xFF3EA6DE : 0xFFE84A10, hyp(ex * 0.72f, ey), 8.5f, 0.2f * blink);
		for (int i = 0; i < 12; i++) { // Funken steigen, Schnee faellt
			float life = fract(t * (0.006f + rnd(i) * 0.006f) + rnd(i + 20)), sx = 1.5f + rnd(i + 40) * 17 + sin(life * 8 + i), q = hyp(x - sx, y - (ice ? life * 34 - 1 : 33 - life * 34));
			light(ice ? 0xFFF4FFFF : 0xFFFFC45A, (ice ? 0.9f : 1 - life) * c01(1.5f - q / (ice ? 0.22f : 0.17f)));
			halo(ice ? 0xFF8FDCFF : 0xFFFF6A1A, q, 0.9f, 0.35f * (1 - life));
		}
	}

	/** Sonne ueber warmem Abendhimmel, davor ein grosser Sunwing mit Goldrahmen. */
	private void sunwing(float x, float y) {
		float ax = Math.abs(x - 10), cy = y - 15.5f, d = hyp(x - 10, cy);
		ramp(y / 32, 0xFF7A3552, 0xFFC7565A, 0xFFF0935C, 0xFFFFC985, 0xFFF0935C, 0xFF9A4252);
		float ray = 0.5f + 0.5f * sin(Math.atan2(cy, x - 10) * 12 + t * 0.012);
		light(0xFFFFD89A, 0.2f * step(0.35f, 0.75f, ray) * step(15, 6, d));
		over(0xFFFFEFC4, 0.85f * in(d - 7.4f));
		over(0xFFFFD27C, in(Math.abs(d - 7.9f) - 0.16f));
		float beat = 0.86f + 0.1f * sin(t * 0.06), u = ax / (0.43f * beat) - 0.6f, v = cy / 0.46f + 1.5f;
		over(0xFF8E3E3A, 0.35f * (WingShapes.glow | WingsMyth.sunAt(u - 0.9f, v - 1.1f) != 0 ? 1 : 0));
		long w = u > -0.9f ? WingsMyth.sunAt(u, v) : 0;
		if (w != 0) {
			int k = (int) (w >>> 32) >>> 3, c = k == WingsMyth.K_SUN ? WingsMyth.animate(k, (int) w, u, v, t) : (int) w;
			set(c);
			glow = k == WingsMyth.K_SUN ? 0.75f : 0.18f;
		}
		WingShapes.glow = false;
		over(0xFF5A2E2A, in(ellD(ax, cy - 0.3f, 0.52f, 3.1f)));
		over(0xFF5A2E2A, in(hyp(ax, cy + 3.1f) - 0.68f));
		over(0xFF5A2E2A, in(line(ax, cy, 0.2f, -3.5f, 1.9f, -6.3f) - 0.13f));
		over(0xFFFFC35A, in(hyp(ax - 1.95f, cy + 6.4f) - 0.36f));
		float side = Math.min(Math.min(x, 20 - x), Math.min(y, 32 - y)); // Rahmen mit Ecken
		over(0xFF7A3040, in(side - 1.25f));
		over(0xFFFFCF7E, in(Math.abs(side - 0.8f) - 0.13f));
		float cx2 = Math.min(x, 20 - x) - 2.2f, cy2 = Math.min(y, 32 - y) - 2.2f;
		over(0xFFFFE2A4, in(Math.abs(cx2) + Math.abs(cy2) - 0.85f));
		over(0xFFC4532A, in(Math.abs(cx2) + Math.abs(cy2) - 0.42f));
		for (int i = 0; i < 12; i++) { // Bluetenstaub
			float fx = 2 + 16 * rnd(i + 60) + sin(t * 0.015 + i * 2), fy = 3 + 26 * fract(rnd(i + 80) - t * 0.0012f), q = hyp(x - fx, y - fy), on = 0.5f + 0.5f * sin(t * (0.05 + 0.04 * rnd(i)) + i);
			light(0xFFFFF2C0, on * c01(1.4f - q / 0.18f));
			halo(0xFFFFD070, q, 1.1f, 0.4f * on);
		}
	}

	/** Lichtung im Wald: Sonne zwischen alten Baeumen, Gluehwuermchen, goldener Blattrand. */
	private void forest(float x, float y) {
		ramp(y / 30, 0xFF2F6B3A, 0xFF7DB04E, 0xFFE6E38A, 0xFF8FB552, 0xFF2C5A30);
		float d = hyp(x - 10.5f, (y - 12) * 0.9f);
		halo(0xFFFFF3B0, d, 9, 0.75f);
		for (int i = 0; i < 4; i++) { // Strahlen
			float a = 4 + i * 4.2f + 0.5f * sin(t * 0.012 + i * 2), w = Math.abs(x - a + (y - 4) * 0.34f);
			light(0xFFFFF0A0, 0.13f * c01(1.2f - w / 0.9f) * step(30, 6, y) * (0.7f + 0.3f * sin(t * 0.03 + i)));
		}
		int[] col = {0xFF6E9A48, 0xFF3C6B36, 0xFF1C3D26};
		for (int i = 0; i < 3; i++) { // Staemme, hinten hell, vorn dunkel
			float gap = 4.2f + i * 2.9f, at = x + i * 2.3f + 0.6f, k = (float) Math.floor(at / gap);
			float cx = (k + 0.3f + 0.4f * rnd((int) k + i * 17)) * gap, half = 0.35f + i * 0.5f, tx = at - cx + 0.5f * sin(y * 0.2 + k * 3);
			half += 0.9f * i * c01((y - 22) / 9) * 0.6f;
			over(col[i], in(Math.abs(tx) - half));
			over(0xFFE9D27A, 0.35f * in(Math.abs(tx + half * 0.8f) - 0.13f) * (i == 2 ? 1 : 0.5f));
			float crown = 7.5f - i * 2.4f + (noise(x * 0.5f + i * 9, 2 + t * 0.004f) - 0.5f) * 6;
			over(col[i], in(y - crown));
		}
		float ground = 26.5f - 1.6f * noise(x * 0.4f, 7);
		over(0xFF17331F, in(ground - y));
		float blade = fract(x / 0.9f), tip = ground - 1.9f * rnd((int) Math.floor(x / 0.9f) + 9);
		over(0xFF2C5A30, y > tip ? in(Math.abs(blade - 0.5f) * 0.9f - 0.3f * c01((y - tip) / 2)) : 0);
		for (int i = 0; i < 6; i++) { // Blumen
			float fx = 2 + i * 3.2f, fy = 27.6f + 1.6f * rnd(i + 4), q = hyp(x - fx, y - fy);
			over(i % 2 == 0 ? 0xFFFFC9DC : 0xFFFFF4C8, in(q - 0.62f));
			over(0xFFF2C14E, in(q - 0.24f));
		}
		// Ranke aus goldenen Blaettern am Rand
		float side = Math.min(x, 20 - x), leaf = fract(y / 2.6f) - 0.5f;
		over(0xFF1A3A22, in(side - 1.15f));
		over(0xFFF2C14E, in(Math.abs(side - 0.62f) - 0.1f));
		over(0xFFF2C14E, in(ellD(side - 0.75f - leaf * 0.5f, leaf * 2.6f, 0.34f, 0.85f)));
		for (int i = 0; i < 10; i++) { // Gluehwuermchen
			float fx = 3 + 14 * rnd(i + 60) + 1.3f * sin(t * 0.017 + i * 2), fy = 9 + 17 * rnd(i + 80) + 1.1f * cos(t * 0.021 + i), q = hyp(x - fx, y - fy), on = c01(0.35f + 0.9f * sin(t * (0.05 + 0.03 * rnd(i)) + i * 2));
			light(0xFFFFFBC8, on * c01(1.4f - q / 0.2f));
			halo(0xFFFFE860, q, 1.5f, 0.5f * on);
		}
	}

	private void sunset(float x, float y) {
		ramp(y / 25, 0xFF2B1B54, 0xFF6A2C78, 0xFFC6456E, 0xFFFF7A52, 0xFFFFC46A, 0xFFFFE7A6);
		float sy = 13.5f + 0.8f * sin(t * 0.01), d = hyp(x - 10, y - sy);
		halo(0xFFFFB066, d, 10, 0.4f);
		float disc = in(d - 4.1f);
		over(0xFFFFE27C, disc);
		over(0xFFFF7E5E, disc * step(sy - 3, sy + 4, y));
		glow = Math.max(glow, disc * 0.9f);
		for (int i = 0; i < 2; i++) {
			float cl = fbm(x * 0.15f - t * (0.004f + i * 0.004f) + i * 20, y * 0.62f + i * 7);
			over(i == 0 ? 0xFF8A3A78 : 0xFFFFC09A, step(0.56f, 0.74f, cl) * 0.7f * step(17, 11, y));
		}
		int[] col = {0xFFB4486E, 0xFF7A2F68, 0xFF43204F, 0xFF1E1130};
		for (int i = 0; i < 4; i++) {
			float top = 17.8f + i * 3.1f - (noise(x * (0.2f + i * 0.05f) + i * 13, 1) - 0.4f) * (6.2f - i) - 0.7f * noise(x * 1.2f, i);
			over(col[i], in(top - y));
			over(0xFFFFB48A, 0.25f * in(Math.abs(y - top - 0.12f) - 0.12f) * (1 - i * 0.25f));
			over(0xFFFFA08A, 0.18f * step(top, top + 4, y) * (i < 3 ? 1 : 0));
		}
		// Tannen vorn
		float cell = (float) Math.floor(x / 1.7f), tx = x - (cell + 0.5f) * 1.7f, th = 24.5f + rnd((int) cell + 60) * 3.2f;
		float w = (y - th) * 0.26f * (0.72f + 0.28f * fract((y - th) * 0.85f));
		over(0xFF100919, y > th ? in(Math.abs(tx) - Math.min(w, 0.95f)) : 0);
	}

	private static final String GLYPHS = "7497:F1248:2F2A6:97531:4E47F:E9A9F:1F248:6B5D2:F9F11:2E8E2:5F5A5:8C6B1";
	private static final int[][] BITS = new int[12][5];

	static {
		String[] q = GLYPHS.split(":");
		for (int i = 0; i < 12; i++) {
			for (int j = 0; j < 5; j++) {
				BITS[i][j] = j < q[i].length() ? Character.digit(q[i].charAt(j), 16) : 0;
			}
		}
	}

	/** Zeichenregen: gestochen scharfe Zeichen in zwei Ebenen. */
	private void matrix(float x, float y) {
		set(0xFF020704);
		over(0xFF06200E, 0.6f * noise(x * 0.2f, y * 0.12f + t * 0.01f));
		for (int k = 0; k < 2; k++) {
			float cw = k == 0 ? 1f : 1.6667f, ch = cw * 1.35f, dim = k == 0 ? 0.32f : 1;
			int cx = (int) (x / cw), cy = (int) (y / ch), h = cx * 131 + k * 999;
			if (rnd(h + 5) < 0.18f) {
				continue;
			}
			float rows = 32 / ch, len = 7 + rnd(h + 3) * 11, d = (t * (0.07f + rnd(h) * 0.13f) + rnd(h + 1) * 60) % (rows + len + 4) - cy;
			if (d < 0 || d > len) {
				continue;
			}
			int gx = (int) ((x / cw - cx) * 5), gy = (int) ((y / ch - cy) * 6);
			int[] glyph = BITS[Math.min(11, (int) (rnd(cx * 17 + cy * 71 + (int) (t / (9 + rnd(h + cy) * 30)) * 13 + k) * 12))];
			boolean on = gx < 4 && gy < 5 && (glyph[gy] >> 3 - gx & 1) != 0;
			float f = 1 - d / len;
			light(0xFF0E5A28, 0.35f * f * dim);
			if (on) {
				light(d < 1 ? 0xFFE6FFE9 : 0xFF35F06A, dim * (d < 1 ? 1 : 0.25f + 0.75f * f));
			}
		}
	}

	/** Zielflagge, die im Wind weht. */
	private void checker(float x, float y) {
		float wave = sin(y * 0.32 - t * 0.12 + x * 0.12), wx = x + wave * 0.75f, wy = y + 0.6f * sin(x * 0.35 - t * 0.09);
		float s = 3.3333f, px = fract(wx / s / 2) * 2 * s, py = fract(wy / s / 2) * 2 * s;
		float ax = Math.min(Math.abs(px - s), Math.min(px, 2 * s - px)), ay = Math.min(Math.abs(py - s), Math.min(py, 2 * s - py));
		boolean dark = px < s == py < s;
		float edge = in(-Math.min(ax, ay));
		set(dark ? 0xFF121217 : 0xFFF2F3F7);
		over(dark ? 0xFFF2F3F7 : 0xFF121217, 1 - edge);
		float shade = cos(y * 0.32 - t * 0.12 + x * 0.12);
		over(0xFF000000, 0.36f * c01(-shade));
		over(0xFFFFFFFF, 0.18f * c01(shade));
		float sweep = (t * 0.5f) % 90 - 20, q = c01(1 - Math.abs(x + y * 0.5f - sweep) / 2.2f);
		light(0xFFBFD8FF, 0.45f * q * q);
	}

	/** JenoXx: glaeserner Stern mit Lichtkante, Ringen und Staub. */
	private void logo(float x, float y) {
		float v = y / 32, dx = x - 10, dy = y - 13;
		ramp(v, 0xFF0A0C14, 0xFF10131E, 0xFF1A1F30);
		over(0xFF2C3450, 0.55f * step(0.45f, 0.85f, fbm(x * 0.12f + t * 0.003f, y * 0.12f)));
		float d = hyp(dx, dy);
		halo(0xFF7F9CFF, d, 13, 0.24f + 0.05f * sin(t * 0.06));
		for (int i = 0; i < 2; i++) { // Umlaufbahnen
			float a = i == 0 ? 0.5f : -0.6f, ex = dx * cos(a) + dy * sin(a), ey = (-dx * sin(a) + dy * cos(a)) * 2.7f, e = hyp(ex, ey);
			light(0xFFB9C8FF, 0.32f * c01(1 - Math.abs(e - 8.6f) / 0.32f));
			float at = t * (i == 0 ? 0.035f : -0.028f) + i * 2, q = hyp(ex - 8.6f * cos(at), (ey - 8.6f * sin(at)) / 2.7f);
			light(0xFFFFFFFF, c01(1.4f - q / 0.24f));
			halo(0xFF9DB4FF, q, 1.6f, 0.6f);
		}
		float s = star(dx, dy, 6.2f, 0.46f) - 0.75f, body = in(s);
		if (body > 0) {
			float lit = c01(0.55f - dy * 0.07f - dx * 0.03f), rim = step(-0.95f, 0, s);
			over(0xFFDDE6FF, body * (0.42f + 0.4f * lit));
			over(0xFFFFFFFF, body * 0.85f * rim);
			over(0xFF6E86D8, body * 0.3f * step(-1, 5, dy) * (1 - rim));
			float sweep = (t * 0.32f) % 60 - 18, q = c01(1 - Math.abs(dx + dy * 0.55f - sweep) / 1.5f);
			light(0xFFFFFFFF, body * (0.55f * q + 0.35f * rim));
			glow = Math.max(glow, body * 0.7f);
		} else {
			light(0xFFAFC2FF, 0.4f * step(1.6f, 0, s));
		}
		stars(x, y, 2.5f, 0.42f, 21, 0xFFDCE6FF);
		// feiner Lichtrahmen, an dem ein Funke entlanglaeuft
		float edge = Math.min(Math.min(x, 20 - x), Math.min(y, 32 - y)), run = x < y * 20 / 32 ? x + y : 104 - x - y;
		float spark = Math.abs(fract(run / 104 - t * 0.006f) - 0.5f) * 2;
		light(0xFFC6D4FF, in(Math.abs(edge - 1.1f) - 0.13f) * (0.4f + 0.6f * step(0.7f, 1, spark)));
	}

	/** Abstand zu einem Stern mit fuenf Zacken. */
	private static float star(float x, float y, float r, float inner) {
		double a = Math.atan2(x, -y), seg = Math.PI * 2 / 5;
		a = Math.abs((a % seg + seg * 1.5) % seg - seg / 2);
		float d = hyp(x, y), px = d * cos(a), py = d * sin(a), ix = r * inner * cos(Math.PI / 5), iy = r * inner * sin(Math.PI / 5);
		float ex = ix - r, ey = iy, k = c01(((px - r) * ex + py * ey) / (ex * ex + ey * ey)), q = hyp(px - r - ex * k, py - ey * k);
		return (px - r) * ey - py * ex < 0 ? -q : q;
	}

	/** Kirschbaum unter dem Mond. */
	private void sakura(float x, float y) {
		float v = y / 32;
		ramp(v, 0xFF1A1036, 0xFF3B1D55, 0xFF7C3C74, 0xFFC9688E, 0xFFE79AA8);
		stars(x, y, 2.2f, y < 13 ? 0.5f : 0, 9, 0xFFFFF0FA);
		float md = hyp(x - 14.6f, y - 5.6f);
		halo(0xFFFFD9EA, md, 7.5f, 0.42f);
		float moon = in(md - 2.9f);
		over(0xFFFFF3E2, moon);
		over(0xFFF0CDD2, moon * 0.6f * step(0.5f, 0.75f, fbm(x * 0.9f, y * 0.9f)));
		glow = Math.max(glow, moon);
		over(0xFFE9A8C4, 0.4f * step(0.55f, 0.8f, fbm(x * 0.13f - t * 0.005f, y * 0.6f)) * step(20, 8, y));
		for (int i = 0; i < 3; i++) { // Huegel
			float top = 23.5f + i * 2.3f - 1.6f * sin(x * (0.24 + i * 0.05) + i * 2.4);
			over(new int[]{0xFF8A4778, 0xFF572C5C, 0xFF2C1838}[i], in(top - y));
		}
		// Stamm und Aeste
		if (y > 13) {
			tree(x, y);
		}
		// Krone: Buendel aus vielen kleinen Blueten
		float sway = 0.3f * sin(t * 0.045);
		if (y > 4 && y < 20) {
			crown(x, y, sway);
		}
		for (int i = 0; i < 14; i++) { // fallende Blaetter
			float life = fract(t * (0.0042f + rnd(i) * 0.0035f) + rnd(i + 40));
			float px = x - 2 - rnd(i + 80) * 18 - sin(t * 0.035 + i) * 1.5f + life * 3, py = y - 9 - life * 24;
			if (Math.abs(px) > 0.5f || Math.abs(py) > 0.5f) {
				continue;
			}
			float a = t * 0.07f + i * 2, qx = px * cos(a) + py * sin(a), qy = (-px * sin(a) + py * cos(a)) * (1.7f + 0.7f * sin(t * 0.09 + i));
			over(rnd(i) > 0.5f ? 0xFFFFE0EC : 0xFFF590BA, in(hyp(qx, qy) - 0.36f) * c01((1 - life) * 6));
		}
	}

	private void tree(float x, float y) {
		float trunk = Math.min(line(x, y, 7.4f, 30, 8.2f, 23) - 1.0f, line(x, y, 8.2f, 23, 7.2f, 16) - 0.72f);
		trunk = Math.min(trunk, Math.min(line(x, y, 7.9f, 21, 12.4f, 14.5f) - 0.42f, line(x, y, 7.4f, 18.5f, 3.4f, 14.5f) - 0.38f));
		over(0xFF2A1418, in(trunk));
		over(0xFF7A4638, in(trunk + 0.28f) * 0.7f * step(8.4f, 6.6f, x + sin(y * 1.7) * 0.3f));
	}

	private void crown(float x, float y, float sway) {
		float n = fbm(x * 0.6f, y * 0.6f);
		float crown = Math.max(Math.max(1 - hyp(x - 7 - sway, (y - 11.6f) * 1.2f) / 6.6f, 1 - hyp(x - 12.4f - sway, (y - 12.4f) * 1.25f) / 5.2f),
				1 - hyp(x - 3.4f - sway, (y - 13.8f) * 1.3f) / 4.4f) + (n - 0.5f) * 0.42f;
		if (crown > 0.02f) {
			over(0xFF7E2C5C, c01(crown * 9));
			for (int k = 0; k < 2; k++) {
				float s = 0.95f, qx = x - sway + k * 0.5f, qy = y + k * 0.55f;
				int cx = (int) Math.floor(qx / s), cy = (int) Math.floor(qy / s), h = cx * 733 + cy * 919 + k * 51;
				float bx = qx - (cx + 0.5f + (rnd(h) - 0.5f) * 0.3f) * s, by = qy - (cy + 0.5f + (rnd(h + 1) - 0.5f) * 0.3f) * s, bd = hyp(bx, by);
				float petal = 0.36f + 0.1f * cos(5 * Math.atan2(by, bx) + h), lit = c01(0.62f - (y - 9) * 0.07f + (x - 8) * 0.045f + (n - 0.5f) * 0.9f + (rnd(h + 2) - 0.5f) * 0.4f);
				float cov = in(bd - petal) * c01(crown * 7 - k * 0.4f);
				over(WingShapes.mix(0xFFC04E82, 0xFFFFD9E8, lit), cov);
				over(0xFFFFE39A, cov * in(bd - 0.09f) * step(0.4f, 0.7f, lit));
			}
		}
	}

	/** Leuchtende Schmetterlinge ueber einer Nachtwiese. */
	private void butterflies(float x, float y) {
		ramp(y / 32, 0xFF040A22, 0xFF08194A, 0xFF0F3478, 0xFF1A5C96);
		over(0xFF2A7AC8, 0.3f * step(0.5f, 0.85f, fbm(x * 0.16f + t * 0.004f, y * 0.16f)));
		stars(x, y, 2.1f, y < 20 ? 0.5f : 0.1f, 31, 0xFFD6ECFF);
		for (int k = 0; k < 2 && y > 24; k++) { // Graeser
			float s = 0.9f - k * 0.2f;
			for (int o = -1; o <= 1; o++) {
				int c = (int) Math.floor(x / s) + o, h = c * 37 + k * 500;
				float top = 24.5f + k * 2.4f + rnd(h) * 4, up = c01((32 - y) / (32 - top)), bend = (rnd(h + 1) - 0.5f) * 1.8f + 0.4f * sin(t * 0.05 + c * 0.7);
				if (y > top) {
					over(k == 0 ? 0xFF0B2C54 : 0xFF041430, in(Math.abs(x - (c + 0.5f) * s - bend * up * up) - 0.26f * (1 - up)));
				}
			}
		}
		for (int i = 0; i < 4; i++) {
			float k = t * (0.016f + i * 0.003f) + i * 1.9f, big = i == 0 ? 2.5f : 1.25f + rnd(i) * 0.55f;
			float bx = 10 + sin(k * 1.3) * (i == 0 ? 3.4f : 7), by = (i == 0 ? 12 : 4.5f + i * 6.2f) + sin(k * 2.1 + i) * 2.4f;
			float near = hyp(x - bx, y - by);
			if (near > big * 2.2f + 4) {
				continue;
			}
			for (int j = 1; j < 9; j++) { // Lichtspur
				float q = k - j * 0.055f, sx = 10 + sin(q * 1.3) * (i == 0 ? 3.4f : 7), sy = (i == 0 ? 12 : 4.5f + i * 6.2f) + sin(q * 2.1 + i) * 2.4f;
				float dd = hyp(x - sx - (rnd(i * 9 + j) - 0.5f), y - sy - big * 0.4f - j * 0.16f);
				light(0xFF8ADcFF, 0.75f * (1 - j / 9f) * c01(1.3f - dd / 0.13f));
			}
			float lean = 0.35f * cos(k * 1.3), dx = x - bx, dy = y - by, px = dx * cos(lean) + dy * sin(lean), py = -dx * sin(lean) + dy * cos(lean);
			halo(0xFF3FA8FF, near, big * 2.1f, 0.42f);
			if (near > big * 1.7f) {
				continue;
			}
			float open = 0.35f + 0.65f * Math.abs(sin(t * 0.16 + i * 1.3)), wx = Math.abs(px) / open / big, wy = py / big;
			float upW = ell(wx, wy, 0.78f, -0.42f, 0.86f, 0.52f, -0.62f), low = ell(wx, wy, 0.52f, 0.55f, 0.58f, 0.44f, 0.75f), e = Math.min(upW, low);
			float cov = c01((1 - e) * big * 2.2f / aa * 0.3f);
			if (cov > 0) {
				over(0xFF04102C, cov);
				float inner = step(0.86f, 0.7f, e);
				over(WingShapes.mix(0xFFB8F4FF, 0xFF1B74F0, c01(hyp(wx, wy) * 0.95f)), cov * inner);
				float vein = Math.abs(sin(Math.atan2(wy, wx) * 7));
				over(0xFF0A2F7A, cov * inner * 0.6f * step(0.18f, 0.04f, vein) * step(0.2f, 0.5f, hyp(wx, wy)));
				float dots = Math.abs(e - 0.9f) < 0.07f && Math.abs(sin(Math.atan2(wy - 0.05f, wx) * 11)) > 0.8f ? 1 : 0;
				over(0xFFFFFFFF, cov * dots);
				glow = Math.max(glow, cov * (0.35f + 0.6f * inner));
			}
			over(0xFF020818, in(ellD(px, py, 0.13f * big, 0.62f * big)));
			for (int s = -1; s <= 1; s += 2) {
				over(0xFF020818, in(line(px, py, 0, -0.5f * big, s * 0.36f * big, -1.02f * big) - 0.05f));
			}
		}
	}

	private static float ell(float x, float y, float cx, float cy, float a, float b, float rot) {
		float c = cos(rot), s = sin(rot), px = (x - cx) * c + (y - cy) * s, py = -(x - cx) * s + (y - cy) * c;
		return px * px / (a * a) + py * py / (b * b);
	}

	private static float ellD(float x, float y, float a, float b) {
		return (hyp(x / a, y / b) - 1) * Math.min(a, b);
	}

	/** Schwarzes Loch mit gluehender Scheibe. */
	private void hole(float x, float y) {
		float dx = x - 10, dy = y - 14, d = hyp(dx, dy), a = (float) Math.atan2(dy, dx);
		// Raum wird zum Loch hin verbogen
		float pull = 1 + 7 / (d * d + 3), sx = 10 + dx * pull, sy = 14 + dy * pull;
		float neb = fbm(sx * 0.13f + t * 0.002f, sy * 0.13f);
		set(0xFF05030C);
		over(0xFF2B1160, step(0.38f, 0.85f, neb) * 0.95f);
		over(0xFF5A1E8E, step(0.6f, 0.95f, fbm(sx * 0.2f + 9, sy * 0.2f - t * 0.002f)) * 0.7f);
		stars(sx, sy, 2.2f, 0.5f, 61, 0xFFE9DCFF);
		// Wirbel, der hineinzieht
		float swirl = 0.5f + 0.5f * sin(a * 3 + 7 * Math.log(d + 0.6) + t * 0.09 + 3 * fbm(x * 0.3f, y * 0.3f));
		over(0xFF7C35D8, (float) Math.pow(swirl, 3) * step(14, 4, d) * 0.75f);
		// Scheibe, schraeg gesehen
		float ex = dx * 0.94f - dy * 0.34f, ey = (dx * 0.34f + dy * 0.94f), e = hyp(ex, ey * 3.1f), ang = (float) Math.atan2(ey * 3.1f, ex);
		float streak = 0.55f + 0.45f * noise(e * 2.1f, ang * 1.6f + t * 0.05f) + 0.25f * sin(e * 7 - t * 0.05);
		float disk = step(3.6f, 4.6f, e) * step(9.6f, 6, e) * streak * (1.15f - 0.35f * cos(ang));
		float core = in(d - 3.05f);
		boolean front = ey > 0;
		if (!front) {
			diskLight(disk, e);
		}
		over(0xFF000000, core);
		glow *= 1 - core;
		light(0xFFF3DEFF, step(0.42f, 0.02f, Math.abs(d - 3.2f)));
		halo(0xFFA45CFF, Math.max(0, d - 3.1f), 3.4f, d > 3 ? 0.62f : 0);
		if (front) {
			diskLight(disk, e);
		}
		float cyc = t % 100;
		if (cyc < 7) { // Blitz
			float best = 9;
			for (int i = 0; i < 8; i++) {
				best = Math.min(best, line(x, y, pts[i * 2], pts[i * 2 + 1], pts[i * 2 + 2], pts[i * 2 + 3]));
			}
			float f = (1 - cyc / 7) * (0.7f + 0.3f * sin(cyc * 5));
			light(0xFFFFFFFF, f * c01(1.3f - best / 0.16f));
			halo(0xFFA86AFF, best, 1.8f, 0.7f * f);
		}
	}

	private void diskLight(float k, float e) {
		light(WingShapes.mix(0xFFFFE9FF, 0xFF8A3CF0, step(4, 8, e)), k * 0.85f);
	}

	/** Polarlicht ueber verschneiten Bergen. */
	private void frost(float x, float y) {
		ramp(y / 24, 0xFF030A1C, 0xFF07203C, 0xFF0F4058, 0xFF2A6E80);
		stars(x, y, 1.9f, y < 17 ? 0.55f : 0, 13, 0xFFE6F6FF);
		for (int i = 0; i < 3; i++) { // Vorhaenge aus Licht
			float base = 9.5f + i * 2.8f + 2.1f * sin(x * (0.2 + i * 0.05) + t * (0.018 + i * 0.006) + i * 2) + 0.9f * sin(x * 0.55 - t * 0.026 + i);
			float up = base - y;
			if (up > -0.7f && up < 10) {
				float ray = 0.45f + 0.55f * noise(x * 1.5f + i * 9 + sin(t * 0.012 + i) * 2, t * 0.03f + i);
				float k = step(-0.7f, 0.5f, up) * (float) Math.exp(-Math.max(0, up) * 0.3f) * ray;
				light(WingShapes.mix(i == 1 ? 0xFF35F0C0 : 0xFF44F58E, i == 2 ? 0xFFE05CFF : 0xFF6A7BFF, c01(up / 6.5f)), k * (0.82f - i * 0.14f));
			}
		}
		for (int i = 0; i < 2; i++) { // Berge mit Schnee
			float f = 0.17f + i * 0.09f, m = noise(x * f + i * 17 + 3, 2) * 9 + noise(x * f * 3 + 5, 4) * 2.4f, top = 25.2f + i * 2 - m * (0.95f - i * 0.25f), dep = y - top;
			float side = noise(x * f + i * 17 + 3.12f, 2) - noise(x * f + i * 17 + 3, 2);
			float cov = in(-dep);
			over(i == 0 ? 0xFF28506E : 0xFF17344E, cov);
			over(side > 0 ? 0xFFE8F6FF : 0xFF9CC4DE, cov * step(3.6f, 2.2f, dep + 1.6f * noise(x * 1.7f, y * 0.9f)) * (0.95f - i * 0.2f));
		}
		for (int k = 0; k < 2; k++) { // Tannen
			float s = 2.6f - k * 0.5f;
			for (int o = -1; o <= 1; o++) {
				int c = (int) Math.floor(x / s + k * 0.4f) + o, h = c * 57 + k * 300;
				float cx = (c + 0.5f - k * 0.4f) * s + (rnd(h) - 0.5f) * 0.9f, top = 21.8f + k * 2.6f + rnd(h + 1) * 2.8f, dep = y - top;
				if (dep > 0) {
					float tier = fract(dep * 0.72f), w = Math.min(1.75f, dep * 0.3f) * (0.55f + 0.45f * tier), cov = in(Math.abs(x - cx) - w);
					over(k == 0 ? 0xFF0D2E3E : 0xFF071C2A, cov);
					over(0xFFDDF2FF, cov * 0.8f * step(0.34f, 0.1f, tier) * step(-0.4f, 0.4f, cx - x + 0.5f));
				}
			}
		}
		float ground = 29.4f + 0.5f * sin(x * 0.5 + 1);
		over(WingShapes.mix(0xFFF4FBFF, 0xFFA9CCE6, c01((y - ground) / 3)), in(ground - y));
		for (int k = 0; k < 2; k++) { // Schnee in zwei Ebenen
			float s = k == 0 ? 2.1f : 3.3f, fall = y - t * (0.05f + k * 0.045f), wx = x + 0.7f * sin(y * 0.3 + t * 0.03 + k);
			int cx = (int) Math.floor(wx / s), cy = (int) Math.floor(fall / s), h = cx * 311 + cy * 797 + k;
			float d = hyp(wx - (cx + 0.2f + 0.6f * rnd(h)) * s, fall - (cy + 0.2f + 0.6f * rnd(h + 1)) * s);
			light(0xFFFFFFFF, rnd(h + 2) < 0.7f ? (0.7f + k * 0.3f) * c01(1.4f - d / (0.13f + k * 0.1f)) : 0);
		}
	}

	/** Komet ueber einem Planeten. */
	private void comet(float x, float y) {
		ramp(y / 32, 0xFF04040E, 0xFF0A0B24, 0xFF151540);
		over(0xFF3A2370, 0.6f * step(0.45f, 0.9f, fbm(x * 0.13f, y * 0.13f + 4)));
		stars(x, y, 2f, 0.55f, 41, 0xFFFFFFFF);
		stars(x + 0.7f, y, 1.05f, 0.2f, 43, 0xFFB9C8FF);
		// Planet mit duenner Lufthuelle
		float pd = hyp(x - 5, y - 41) - 14.5f, disc = in(pd);
		if (pd > 0) {
			halo(0xFF4FA0FF, pd, 3.2f, 0.6f);
		}
		ramp(fbm(x * 0.2f - t * 0.004f, (y + x * 0.25f) * 0.65f), 0xFF0E2458, 0xFF2456A4, 0xFF5EA0E0, 0xFFE4F2FF);
		if (disc < 1) { // ausserhalb: Himmel behalten
			float kr = r, kg = g, kb = b;
			ramp(y / 32, 0xFF04040E, 0xFF0A0B24, 0xFF151540);
			over(0xFF3A2370, 0.6f * step(0.45f, 0.9f, fbm(x * 0.13f, y * 0.13f + 4)));
			float keep = glow;
			glow = 0;
			stars(x, y, 2f, 0.55f, 41, 0xFFFFFFFF);
			stars(x + 0.7f, y, 1.05f, 0.2f, 43, 0xFFB9C8FF);
			if (pd > 0) {
				halo(0xFF4FA0FF, pd, 3.2f, 0.6f);
			}
			glow = Math.max(glow, keep);
			r += (kr - r) * disc;
			g += (kg - g) * disc;
			b += (kb - b) * disc;
		} else {
			glow = 0;
			over(0xFF01030E, 0.8f * step(-1.5f, -7, pd));
			light(0xFF8CC8FF, 0.6f * step(-1.4f, 0, pd));
		}
		for (int i = 0; i < 2; i++) { // grosser Komet und ein kleiner
			float len = i == 0 ? 15 : 7, size = i == 0 ? 1 : 0.45f, k = fract(t / (i == 0 ? 170 : 110) + 0.3f + i * 0.45f);
			float hx = 25 - k * 33, hy = -4 + k * 29.5f + i * -6, dx = x - hx, dy = y - hy, along = dx * 0.745f - dy * 0.667f, across = dx * 0.667f + dy * 0.745f;
			if (along > -1.4f * size && along < len) {
				float f = 1 - Math.max(0, along) / len, w = size * (0.35f + 0.12f * along), wob = (noise(along * 0.8f - t * 0.25f, across * 1.8f) - 0.5f) * 0.8f;
				float q = c01(1 - Math.abs(across + wob * (1 - f)) / w);
				light(WingShapes.mix(0xFF2F62FF, 0xFFCDEBFF, f * f), f * q * (0.55f + 0.5f * noise(along * 1.4f - t * 0.4f, across * 3)));
				light(0xFFFFFFFF, f * f * c01(1 - Math.abs(across) / (0.2f * size)) * 0.8f);
			}
			float d = hyp(dx, dy);
			halo(0xFF6FB0FF, d, 3.2f * size, 0.8f);
			light(0xFFFFFFFF, c01(1.5f - d / (0.55f * size)));
		}
	}

	private static final float[][] CONSTELLATION = {{3.4f, 17.5f}, {6.2f, 20.3f}, {9.4f, 18.6f}, {13.2f, 20.8f}, {16.6f, 18.2f}, {14.6f, 24.4f}, {9.8f, 25.6f}, {5.6f, 28.2f}};

	/** Mond im goldenen Sternkreis, darunter ein Sternbild. */
	private void celestial(float x, float y) {
		ramp(y / 32, 0xFF070A24, 0xFF0D1440, 0xFF1C1A5C, 0xFF2A1E62);
		over(0xFF3C2C96, 0.75f * step(0.42f, 0.9f, fbm(x * 0.14f + t * 0.002f, y * 0.14f)));
		stars(x, y, 2f, 0.5f, 71, 0xFFE8ECFF);
		float dx = x - 10, dy = y - 9, d = hyp(dx, dy), a = (float) Math.atan2(dy, dx) + t * 0.006f;
		int gold = WingShapes.mix(0xFFB8832E, 0xFFFFE9A8, 0.5f + 0.5f * sin(a * 2 - t * 0.04));
		float ring = Math.max(in(Math.abs(d - 7.2f) - 0.11f), in(Math.abs(d - 5.9f) - 0.07f));
		float seg = (float) (Math.PI * 2 / 36), q = Math.abs(fract(a / seg) - 0.5f) * seg * d;
		boolean major = Math.floorMod((int) Math.floor(a / seg), 3) == 0;
		ring = Math.max(ring, d > (major ? 6 : 6.7f) && d < 7.2f ? in(q - 0.07f) : 0);
		float am = fract(a / (float) (Math.PI / 4)) - 0.5f, along = d * cos(am * Math.PI / 4), across = Math.abs(d * sin(am * Math.PI / 4)); // Strahlen aussen
		ring = Math.max(ring, along > 7.4f && along < 8.7f ? in(across - 0.3f * (8.7f - along) / 1.3f) : 0);
		over(gold, ring);
		glow = Math.max(glow, ring * 0.75f);
		halo(0xFFFFF0C8, d, 6.5f, 0.3f);
		float moon = Math.min(in(d - 3.7f), 1 - in(hyp(dx - 1.75f, dy + 0.55f) - 3.1f));
		over(WingShapes.mix(0xFFFFF7DC, 0xFFE3C98C, c01(0.5f + (fbm(x * 0.9f, y * 0.9f) - 0.5f) * 1.6f + dy * 0.06f)), moon);
		glow = Math.max(glow, moon);
		float lit = (t * 0.03f) % (CONSTELLATION.length + 3);
		for (int i = 0; i < CONSTELLATION.length; i++) {
			float[] p = CONSTELLATION[i];
			float on = c01(lit - i), sd = hyp(x - p[0], y - p[1]);
			if (i + 1 < CONSTELLATION.length) {
				float[] n = CONSTELLATION[i + 1];
				light(0xFFB4C4FF, (0.22f + 0.6f * on) * in(line(x, y, p[0], p[1], n[0], n[1]) - 0.07f));
			}
			float sx = Math.abs(x - p[0]), sy = Math.abs(y - p[1]), tip = 0.5f + 0.75f * on;
			light(0xFFFFFFFF, c01(1.4f - sd / 0.24f) + c01(1 - (sx / tip + sy * 9)) + c01(1 - (sy / tip + sx * 9)));
			halo(0xFF8FA6FF, sd, 1.7f, 0.25f + 0.45f * on);
		}
		shooting(x, y, 170, 0xFFFFFFFF, 0xFFFFE2A0);
	}
}
