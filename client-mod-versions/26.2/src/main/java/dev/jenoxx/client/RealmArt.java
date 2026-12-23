package dev.jenoxx.client;

/**
 * Gemalte Pixelbilder der drei Welten-Sets (reines Java, keine Minecraft-Klassen): Fluegel, Schild und Umhang.
 * Jedes Pixel ist entweder fest (Metall, Obsidian, Steine) oder Portal: dort ist nur Helligkeit und Lage in der
 * Straehne gespeichert, die Farbe wird je Bild aus einer Tabelle geholt. So fliesst das Portal, ohne viel zu rechnen.
 */
final class RealmArt {
	private RealmArt() {}

	static final int OVERWORLD = 0, NETHER = 1, END = 2;

	/** Portal von dunkel nach hell. */
	private static final int[][] PORTAL = {
			{0xFF041D45, 0xFF07356F, 0xFF0A4F9C, 0xFF1570C6, 0xFF3F9FE8, 0xFF9CD8FB, 0xFFE4F7FF},
			{0xFF12042E, 0xFF240858, 0xFF3D0F8E, 0xFF5E1ABF, 0xFF8B36E8, 0xFFC583FF, 0xFFF3DCFF},
			{0xFF02161A, 0xFF052C31, 0xFF08474B, 0xFF0F6A6A, 0xFF2F978A, 0xFF8FD3B4, 0xFFE3FBE4}};
	/** Metall und Stein der Rahmen von dunkel nach hell. */
	private static final int[][] FRAME = {
			{0xFF4E200D, 0xFF84401B, 0xFFB9652E, 0xFFE09248, 0xFFF8C376, 0xFFFFEDB4},
			{0xFF050309, 0xFF0F0919, 0xFF1D122E, 0xFF312049, 0xFF533677, 0xFF9468C9},
			{0xFF050709, 0xFF0E1215, 0xFF1C2327, 0xFF313C40, 0xFF55666A, 0xFFA3BDB6}};
	/** Stein in den Fassungen: Rand, Koerper, Licht. */
	static final int[][] GEM = {
			{0xFF14592A, 0xFF3FB650, 0xFFC5F59A},
			{0xFF8A2708, 0xFFFF7A1C, 0xFFFFE08A},
			{0xFF0E4F3A, 0xFF4FC08D, 0xFFE9F7A6}};
	static final int[] RUNE = {0xFFF2FBFF, 0xFFFBF1FF, 0xFFF0FFF8};

	static final int STEPS = 20;
	private static final int[][] TONES = new int[3][STEPS];

	static {
		for (int r = 0; r < 3; r++) {
			for (int i = 0; i < STEPS; i++) {
				TONES[r][i] = ramp(PORTAL[r], i / (STEPS - 1f));
			}
		}
	}

	static int ramp(int[] c, float k) {
		float x = Math.max(0, Math.min(0.9999f, k)) * (c.length - 1);
		int i = (int) x;
		return WingShapes.mix(c[i], c[i + 1], x - i);
	}

	static int tone(int realm, float k) {
		return TONES[realm][Math.max(0, Math.min(STEPS - 1, (int) (k * STEPS)))];
	}

	static int metal(int realm, float k) {
		return ramp(FRAME[realm], Math.round(k * 11) / 11f);
	}

	// ---------- Bild ----------

	static final class Pic {
		final int w, h;
		/** Feste Farbe, 0 = leer, 1 = Portal. */
		final int[] col;
		final float[] shade, amp, phase;
		/** Dicke nach aussen und innen in Modell-Pixeln. */
		final float[] out, in;
		final boolean[] glow;

		Pic(int w, int h) {
			this.w = w;
			this.h = h;
			int n = w * h;
			col = new int[n];
			shade = new float[n];
			amp = new float[n];
			phase = new float[n];
			out = new float[n];
			in = new float[n];
			glow = new boolean[n];
		}

		boolean filled(int x, int y) {
			return x >= 0 && y >= 0 && x < w && y < h && col[y * w + x] != 0;
		}

		void set(int i, int argb, float o, float n, boolean g) {
			col[i] = argb;
			out[i] = o;
			in[i] = n;
			glow[i] = g;
		}

		void portal(int i, float sh, float am, float ph, float o, float n) {
			set(i, 1, o, n, true);
			shade[i] = sh;
			amp[i] = am;
			phase[i] = ph;
		}

		/** Farbe von Pixel i zur Zeit t; die Bewegung wiederholt sich alle 60 Ticks. */
		int at(int realm, int i, float t) {
			return col[i] != 1 ? col[i] : tone(realm, shade[i] + amp[i] * strand(phase[i] - t / 60f));
		}
	}

	/** Eine Straehne: langsam heller, dann eine helle Kante und schnell wieder dunkel (-1..1). */
	static float strand(float p) {
		float f = p - (float) Math.floor(p);
		float k = f < 0.72f ? f / 0.72f : (1 - f) / 0.28f;
		return k * k * (3 - 2 * k) * 2 - 1;
	}

	/** Lage in den Straehnen eines Wirbels mit zwei Armen um (0, 0); {Phase, Abstand}. */
	private static float swirl(float dx, float dy, float twist, float seed) {
		float r = (float) Math.sqrt(dx * dx + dy * dy), a = (float) Math.atan2(dy, dx);
		float n = WingShapes.noise(dx * 0.16f + seed, dy * 0.16f + seed * 2);
		return a / (float) Math.PI + twist * (float) Math.log(r + 1.2f) + n * 0.35f;
	}

	/** Feine, ruhige Linien innerhalb der Straehnen. */
	private static float fine(float phase, float r, float seed) {
		return (WingShapes.noise(phase * 7 + seed, r * 0.22f) - 0.5f) * 0.26f;
	}

	// ---------- Runen ----------

	/** Eigene, duenne Zeichen (5 x 5). */
	private static final String[] GLYPHS = {
			"####....#....#....#......", "#....#....#....#....####.", "..#...#.#.#...#..........", "#...#....#....#....#...#.",
			"..#....#..#####..........", "#####......###...........", ".#.#...........#.#.......", "...#...#...#..#....#.....",
			"####.#....#....####......", ".###.#....#....#....#....", "..#..............#....#..", "#.#..#.#..#.#..#.#.......",
			"#####..#....#....#.......", "...#....#.#..#..#.#......", "#..#.#..#.####...........", "#....##....#....#....##.."};

	/** Runen ohne Punkte, gut lesbar auf bewegtem Grund. */
	static final int[] CLEAR = {0, 1, 3, 4, 7, 8, 9, 12, 14, 2};

	static boolean lit(int glyph, int x, int y) {
		return x >= 0 && y >= 0 && x < 5 && y < 5 && GLYPHS[Math.floorMod(glyph, GLYPHS.length)].charAt(y * 5 + x) == '#';
	}

	// ---------- Fluegel ----------

	static final float CELL = 0.5f, WU = -0.5f, WV = -16f;
	private static final int WW = 33, WH = 62;
	private static final Pic[] WING = new Pic[3], SHIELD = new Pic[3];

	/** Fluegel nach aussen (x) und unten (y); Pixel x liegt bei WU + x * CELL. */
	static Pic wing(int realm) {
		if (WING[realm] == null) {
			WING[realm] = paintWing(realm);
		}
		return WING[realm];
	}

	static Pic shield(int realm) {
		if (SHIELD[realm] == null) {
			SHIELD[realm] = paintShield(realm);
		}
		return SHIELD[realm];
	}

	private static float hitT, hitD;

	/**
	 * Punkt in einer geschwungenen Form entlang einer Kurve? k = {x0,y0, x1,y1, x2,y2}, Breite je Seite aus w (gleichmaessig
	 * verteilt). Setzt hitT (Lage 0..1) und hitD (-1 = oben/aussen, 1 = unten/innen).
	 */
	private static boolean stroke(float[] k, float[] w, float u, float v) {
		float best = 1e9f, bt = 0, side = 0;
		float px = k[0], py = k[1];
		int n = 28;
		for (int i = 1; i <= n; i++) {
			float s = i / (float) n, r = 1 - s;
			float x = r * r * k[0] + 2 * r * s * k[2] + s * s * k[4], y = r * r * k[1] + 2 * r * s * k[3] + s * s * k[5];
			float dx = x - px, dy = y - py, l = dx * dx + dy * dy;
			float q = WingShapes.clamp01(((u - px) * dx + (v - py) * dy) / l);
			float ex = u - px - dx * q, ey = v - py - dy * q, d = ex * ex + ey * ey;
			if (d < best) {
				best = d;
				bt = (i - 1 + q) / n;
				side = dx * ey - dy * ex;
			}
			px = x;
			py = y;
		}
		float at = bt * (w.length - 1);
		int i = Math.min(w.length - 2, (int) at);
		float half = w[i] + (w[i + 1] - w[i]) * (at - i), d = (float) Math.sqrt(best);
		if (d > half) {
			return false;
		}
		hitT = bt;
		hitD = half < 0.01f ? 0 : Math.signum(side) * d / half;
		return true;
	}

	// Rahmen: Arm vom Ansatz zur Spitze und von dort die Klinge nach unten
	private static final float[][][] ARM = {
			{{0.4f, 1.6f, 4.4f, -7.6f, 12f, -12.6f}, {14.2f, -15.2f, 14.6f, -9.4f, 14.3f, -4.4f}},
			{{0.4f, 1.6f, 4.8f, -8.4f, 11.6f, -12.8f}, {13.4f, -16f, 15f, -10f, 14.2f, -3.6f}},
			{{0.4f, 1.6f, 4.2f, -6.8f, 12f, -12.4f}, {14f, -15f, 15.2f, -9.8f, 13.9f, -5f}}};
	private static final float[] ARM_W = {0.75f, 1f, 1.25f, 1.6f, 2f, 2.1f}, BLADE_W = {0.4f, 1.7f, 1.8f, 1.35f, 0.85f, 0.2f};

	/** Federn von oben nach unten: Kurve und Breite. */
	private static final float[][][] FEATHER = {
			{{1f, 1f, 7.6f, -6.4f, 14.4f, -3.4f}, {1.2f, 3f, 4f, 3.5f, 2.2f, 1.1f, 0.1f}},
			{{1f, 1.6f, 7.8f, -2.6f, 14.6f, 0.4f}, {1.2f, 2.2f, 2.6f, 2.2f, 1.5f, 0.8f, 0.1f}},
			{{1f, 2.2f, 7f, 0.8f, 12.6f, 3.4f}, {1.2f, 2f, 2.2f, 1.8f, 1.2f, 0.7f, 0.1f}}};
	/** Flaeche zwischen Rahmen und oberster Feder. */
	private static final float[] PANEL = {1, 0, 4, -6, 8, -10, 12, -12, 14, -11, 14.2f, -5, 12, -4, 6, -2};

	private static boolean inside(float[] p, float x, float y) {
		boolean in = false;
		for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
			if (p[i + 1] > y != p[j + 1] > y && x < (p[j] - p[i]) * (y - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) {
				in = !in;
			}
		}
		return in;
	}

	private static float lobe(int realm, float a) {
		// a: 0 = aussen, 90 = unten; Grundform ist ein Ei, dazu je Welt ein eigener Rand
		float base = 6.1f + 0.5f * (float) Math.cos(a - 0.5f) + 0.5f * (float) Math.cos(2 * (a - 0.9f));
		if (realm == OVERWORLD) {
			float f = a / (float) (Math.PI * 2) * 6 + 0.1f; // runde Wellen mit Kerben
			return base - 0.55f + 1.1f * (float) Math.sqrt(Math.abs(Math.sin(f * Math.PI)));
		}
		float f = a / (float) (Math.PI * 2) * (realm == NETHER ? 8 : 7) + 0.3f;
		f -= (float) Math.floor(f);
		// Nether: Flammen, die sich im Uhrzeigersinn neigen; End: Zipfel mit Boegen dazwischen
		float k = Math.abs(f * 2 - 1);
		return base - 0.7f + (realm == NETHER ? 2.2f * (f < 0.8f ? f * f * 1.56f : (1 - f) * 5) : 2.2f * k * k * k - 0.2f);
	}

	private static Pic paintWing(int realm) {
		Pic p = new Pic(WW, WH);
		float cx = 7.4f, cy = 7.6f;
		for (int j = 0; j < WH; j++) {
			for (int i = 0; i < WW; i++) {
				float u = WU + (i + 0.5f) * CELL, v = WV + (j + 0.5f) * CELL;
				int o = j * WW + i;
				float r = WingShapes.rnd(i * 71 + j * 389 + realm * 17);
				if (curl(p, realm, o, u, v, r)) {
					continue;
				}
				// Rahmen
				if (stroke(ARM[realm][1], BLADE_W, u, v)) {
					bar(p, realm, o, 0.62f + hitT * 0.38f, hitD > 0.3f && hitT < 0.4f ? 0.3f : hitD, r, u, v);
					continue;
				}
				if (stroke(ARM[realm][0], ARM_W, u, v)) {
					bar(p, realm, o, hitT * 0.62f, hitD, r, u, v);
					continue;
				}
				if (spike(realm, u, v)) {
					p.set(o, metal(realm, 0.3f + 0.4f * r), 0.55f, 0.2f, false);
					continue;
				}
				// Rune im oberen Feld
				if (lit(new int[] {1, 8, 9}[realm], (int) Math.floor((u - 9.5f) / CELL), (int) Math.floor((v + 8f) / CELL))) {
					p.set(o, RUNE[realm], 0.55f, 0.35f, true);
					continue;
				}
				boolean done = false;
				for (int f = 0; f < 3 && !done; f++) {
					if (!stroke(FEATHER[f][0], FEATHER[f][1], u, v)) {
						continue;
					}
					done = true;
					float d = hitD, t = hitT;
					float ph = d * 1.15f + t * 0.55f + f * 0.37f + WingShapes.noise(u * 0.3f + f * 9, v * 0.3f) * 0.3f;
					float sh = 0.42f + 0.1f * t - 0.12f * d - f * 0.03f + fine(d * 0.7f, t * 14, f * 5 + realm);
					float under = f == 0 ? shadowOfArm(realm, u, v) : 0;
					if (d > 0.78f) {
						sh = 0.72f; // helle Kante unten, trennt die Federn
						p.portal(o, sh, 0.1f, ph, 0.3f - f * 0.06f, 0.3f - f * 0.06f);
					} else {
						if (f > 0 && d < -0.35f) {
							under = 0.2f; // Schatten der Feder darueber
						}
						p.portal(o, sh - under, 0.17f, ph, 0.25f - f * 0.06f, 0.25f - f * 0.06f);
					}
				}
				if (!done && inside(PANEL, u, v)) {
					// Straehnen, die unter dem Rahmen nach aussen laufen
					float ph = (v + 0.75f * u) * 0.2f + WingShapes.noise(u * 0.25f, v * 0.25f + realm) * 0.5f;
					p.portal(o, 0.34f - shadowOfArm(realm, u, v) + fine(ph, u, realm + 40), 0.15f, ph, 0.18f, 0.18f);
					done = true;
				}
				if (done) {
					continue;
				}
				// unterer Fluegel
				float dx = u - cx, dy = v - cy, dist = (float) Math.sqrt(dx * dx + dy * dy), a = (float) Math.atan2(dy, dx);
				float rim = lobe(realm, a);
				boolean neck = stroke(new float[] {0.8f, 2.4f, 2.4f, 5f, 6f, 6.4f}, new float[] {1.4f, 2.2f, 3.2f, 3.4f}, u, v);
				if (dist > rim && !neck) {
					continue;
				}
				float ph = swirl(dx, dy, 1.25f, realm * 3 + 2);
				float edge = neck ? 9 : rim - dist;
				float sh = 0.36f + 0.022f * Math.min(6, dist) - (neck && dist > rim ? 0.1f : 0) + fine(ph, dist, realm * 3) - (v < 4.2f ? 0.12f : 0);
				if (edge < 0.5f) {
					p.portal(o, 0.2f, 0.05f, ph, 0.12f, 0.12f);
				} else if (edge < 1.05f) {
					p.portal(o, 0.66f + 0.12f * (float) Math.cos(a - 0.6f), 0.1f, ph, 0.2f, 0.2f);
				} else {
					p.portal(o, sh, 0.25f, ph, 0.2f, 0.2f);
				}
			}
		}
		outline(p, realm);
		return p;
	}

	/** Dunkle Kante, wo der Rahmen auf dem Fluegel liegt. */
	private static float shadowOfArm(int realm, float u, float v) {
		return stroke(ARM[realm][0], ARM_W, u - 0.3f, v - 1f) || stroke(ARM[realm][1], BLADE_W, u + 0.9f, v - 0.3f) ? 0.24f : 0;
	}

	/** Rahmen: oben Licht, unten Schatten, am Ansatz hell, zur Spitze satter; dazu das Muster der Welt. */
	private static void bar(Pic p, int realm, int o, float s, float d, float r, float u, float v) {
		float k;
		if (realm == OVERWORLD) {
			k = 0.62f - 0.3f * d + 0.2f * (1 - s) * (1 - s) - 0.12f * s + (r - 0.5f) * 0.14f;
			float seg = (s * 9) % 1; // Glieder, wie geschmiedet
			if (seg < 0.07f) {
				k -= 0.2f;
			} else if (seg < 0.16f) {
				k += 0.1f;
			}
		} else {
			// gebrochener Stein: Facetten
			float q = facet(u, v, realm == NETHER ? 0.62f : 0.5f, realm);
			k = 0.18f + q * 0.42f - 0.16f * d + (r > 0.965f ? 0.25f : 0) + 0.1f * (1 - s);
			if (realm == NETHER && q > 0.9f && Math.abs(d) < 0.8f) {
				p.set(o, tone(realm, 0.42f + r * 0.25f), 0.6f, 0.45f, true);
				return;
			}
		}
		if (d < -0.72f) {
			k = realm == OVERWORLD ? Math.max(k, 0.86f - 0.2f * s) : Math.max(k, 0.62f);
		} else if (d > 0.74f) {
			k = realm == OVERWORLD ? 0.12f : 0.05f;
		}
		float body = 0.62f - 0.18f * Math.abs(d);
		p.set(o, metal(realm, k), body, body - 0.1f, false);
	}

	/** Eckige Flecken wie auf Obsidian (0..1). */
	private static float facet(float u, float v, float f, int seed) {
		float best = 99, val = 0;
		int cx = (int) Math.floor(u * f), cy = (int) Math.floor(v * f);
		for (int y = cy - 1; y <= cy + 1; y++) {
			for (int x = cx - 1; x <= cx + 1; x++) {
				int id = x * 977 + y * 3181 + seed * 77;
				float dx = Math.abs(x + WingShapes.rnd(id) - u * f), dy = Math.abs(y + WingShapes.rnd(id + 5) - v * f), d = dx + dy;
				if (d < best) {
					best = d;
					val = WingShapes.rnd(id + 9);
				}
			}
		}
		return val;
	}

	/** Dornen (Nether) und Splitter (End) an der Vorderkante. */
	private static boolean spike(int realm, float u, float v) {
		if (realm == NETHER) {
			return stroke(new float[] {4f, -7f, 3.2f, -9.2f, 3.4f, -11.6f}, new float[] {1.1f, 0.7f, 0.1f}, u, v)
					|| stroke(new float[] {8f, -11f, 7.6f, -13f, 8.6f, -15.4f}, new float[] {1.3f, 0.8f, 0.1f}, u, v);
		}
		return realm == END && stroke(new float[] {6f, -8.6f, 5f, -10.6f, 6f, -13f}, new float[] {1.2f, 0.7f, 0.1f}, u, v);
	}

	/** Schmuck am Ansatz: Ranke (Overworld), Horn mit Glut (Nether), gefasstes Auge (End). */
	private static boolean curl(Pic p, int realm, int o, float u, float v, float r) {
		float cx = realm == OVERWORLD ? 4.4f : 3.6f, cy = realm == OVERWORLD ? 4f : 3.6f, dx = u - cx, dy = v - cy, d = (float) Math.sqrt(dx * dx + dy * dy);
		if (realm == END) {
			float q = Math.abs(dx) + Math.abs(dy);
			if (q > 2.9f) {
				return false;
			}
			if (q > 1.75f) {
				p.set(o, metal(realm, dy + dx < 0 ? 0.74f : 0.3f), 0.95f, 0.6f, false);
			} else {
				p.set(o, Math.abs(dx) < 0.3f ? 0xFF06231F : GEM[realm][q > 1.2f ? 0 : dy < 0 ? 2 : 1], 1.05f, 0.7f, Math.abs(dx) >= 0.3f);
			}
			return true;
		}
		if (realm == NETHER) {
			float q = Math.max(Math.abs(dx) * 0.9f + Math.abs(dy) * 0.45f, Math.abs(dy));
			if (q < 1.2f) { // Glut
				p.set(o, GEM[realm][q > 0.75f ? 0 : dx + dy < -0.2f ? 2 : 1], 1.05f, 0.7f, true);
				return true;
			}
			if (q < 1.9f) {
				p.set(o, metal(realm, dx + dy < 0 ? 0.86f : 0.42f), 0.95f, 0.6f, false);
				return true;
			}
			// zwei Hoerner, die sich um die Glut legen
			if (stroke(new float[] {4.4f, 1.8f, 7f, 1.4f, 7.2f, 4.6f}, new float[] {0.9f, 0.8f, 0.55f, 0.1f}, u, v)
					|| stroke(new float[] {3f, 5f, 3.6f, 7.8f, 6.4f, 7.6f}, new float[] {0.9f, 0.8f, 0.55f, 0.1f}, u, v)) {
				p.set(o, metal(realm, 0.5f - 0.36f * hitD + (r - 0.5f) * 0.1f), 0.8f, 0.5f, false);
				return true;
			}
			return false;
		}
		// Schnecke: vom Rahmen her im Uhrzeigersinn nach innen, dabei immer schmaler
		if (d > 4.1f) {
			return false;
		}
		float turn = ((float) Math.atan2(dy, dx) + 2.5f) / (float) (Math.PI * 2);
		turn -= (float) Math.floor(turn);
		for (float at = turn; at < 1.75f; at++) {
			float ring = d - (3.5f - 1.85f * at), half = 0.62f - 0.12f * at;
			if (Math.abs(ring) < half) {
				p.set(o, metal(realm, 0.62f + 0.32f * (ring / half) * (dy < 0 ? 1 : -0.6f) - dy * 0.05f + (r - 0.5f) * 0.08f), 0.95f, 0.6f, false);
				return true;
			}
		}
		if (d < 2.9f) {
			p.portal(o, 0.1f, 0.03f, 0, 0.2f, 0.2f); // dunkler Grund zwischen den Windungen
			return true;
		}
		return false;
	}

	/** Aussenkante des Portals dunkler, damit die Form auch vor hellem Himmel klar ist. */
	private static void outline(Pic p, int realm) {
		for (int y = 0; y < p.h; y++) {
			for (int x = 0; x < p.w; x++) {
				int i = y * p.w + x;
				if (p.col[i] == 1 && (!p.filled(x + 1, y) || !p.filled(x, y + 1) || !p.filled(x, y - 1) || x > 2 && !p.filled(x - 1, y))) {
					p.shade[i] = 0.16f;
					p.amp[i] = 0.04f;
				}
			}
		}
	}

	// ---------- Schild ----------

	static final float SZ = -7f, SY = -11.5f;

	/** Raute: x = nach vorne/hinten, y = unten. */
	private static Pic paintShield(int realm) {
		int w = 28, h = 46;
		Pic p = new Pic(w, h);
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				float x = SZ + (i + 0.5f) * CELL, y = SY + (j + 0.5f) * CELL, ax = Math.abs(x), ay = Math.abs(y);
				int o = j * w + i;
				float d = ax / 6.8f + ay / 11.2f, r = WingShapes.rnd(i * 71 + j * 389 + realm * 31);
				// Fassungen oben und unten, kleine Steine links und rechts
				float gy = Math.abs(ay - 8.6f), q = Math.max(ax, gy);
				if (q < 1.9f) {
					if (q < 0.95f) {
						p.set(o, GEM[realm][x + (y > 0 ? y - 8.6f : y + 8.6f) < -0.4f ? 2 : q > 0.5f ? 0 : 1], 2.7f, 0.2f, true);
					} else {
						p.set(o, metal(realm, q > 1.45f ? (y - Math.signum(y) * 8.6f + x < 0 ? 0.95f : 0.5f) : 0.14f), q > 1.45f ? 2.6f : 2.3f, 0.2f, false);
					}
					continue;
				}
				float g2 = Math.abs(ax - 5.1f) + ay;
				if (g2 < 1.3f) {
					p.set(o, g2 < 0.75f ? GEM[realm][1] : metal(realm, 0.9f), 2.5f, 0.2f, g2 < 0.75f);
					continue;
				}
				if (d > 1) {
					continue;
				}
				if (d > 0.6f) {
					float s = (1 - d) / 0.4f; // 0 = aussen, 1 = innen
					float lightSide = y < 0 ? 0.16f : -0.12f;
					// eingelegte Streifen quer zur Kante
					float along = ay / 11.2f, band = (along * 7.5f + 0.25f) % 1;
					if (s > 0.24f && s < 0.8f && band < 0.3f && along > 0.12f && along < 0.62f) {
						p.portal(o, band < 0.12f ? 0.2f : 0.62f, 0.12f, along * 2 + s, 1.75f, 0.2f);
						continue;
					}
					float k = realm == OVERWORLD ? 0.56f + lightSide + (r - 0.5f) * 0.16f : 0.14f + facet(x, y, 0.55f, realm + 5) * 0.4f + lightSide * 0.6f;
					if (s < 0.2f) {
						k = realm == OVERWORLD ? 0.74f + lightSide : 0.55f + lightSide;
					} else if (s > 0.8f) {
						k = realm == OVERWORLD ? 0.14f : 0.03f;
					}
					p.set(o, metal(realm, k), s < 0.2f ? 1.5f : s > 0.8f ? 1.3f : 2f, 0.2f, false);
				} else {
					float ph = swirl(x, y * 0.72f, 1.5f, realm * 5 + 1), dist = (float) Math.sqrt(x * x + y * y * 0.5f);
					p.portal(o, (d > 0.52f ? 0.18f : 0.4f) + fine(ph, dist, realm * 7), d > 0.52f ? 0.08f : 0.3f, ph, 0.8f, 0.4f);
				}
			}
		}
		return p;
	}

	// ---------- Umhang ----------

	static boolean glow;

	private static final Pic[] CAPE = new Pic[3];

	private static Pic capePic(int realm) {
		if (CAPE[realm] == null) {
			Pic p = new Pic(20, 32);
			for (int y = 0; y < 32; y++) {
				for (int x = 0; x < 20; x++) {
					int o = y * 20 + x, ex = Math.min(x, 19 - x), ey = Math.min(y, 31 - y);
					float r = WingShapes.rnd(x * 71 + y * 389 + realm * 13);
					boolean corner = ex + ey < 4 || ex < 2 && ey < 5 || ey < 2 && ex < 5;
					if (ex == 0 || ey == 0 || corner) {
						float k = realm == OVERWORLD ? 0.62f + (r - 0.5f) * 0.2f : 0.16f + facet(x * 0.6f, y * 0.6f, 0.6f, realm + 9) * 0.4f;
						k += y < 3 ? 0.14f : y > 28 ? -0.1f : 0;
						if (corner && (ex == 1 && ey > 1 || ey == 1 && ex > 1)) {
							k -= 0.28f;
						}
						p.set(o, metal(realm, k), 0, 0, false);
						continue;
					}
					float dx = x - 9.6f, dy = (y - 14f) * 0.8f, ph = swirl(dx * 0.75f, dy * 0.75f, 1.45f, realm * 7 + 3), d = (float) Math.sqrt(dx * dx + dy * dy);
					boolean shadow = ex == 1 || ey == 1 || ex + ey == 4;
					p.portal(o, shadow ? 0.14f : 0.42f + fine(ph, d, realm * 11), shadow ? 0.05f : 0.3f, ph, 0, 0);
				}
			}
			CAPE[realm] = p;
		}
		return CAPE[realm];
	}

	/** Ein Pixel des Umhangs (20 x 32). */
	static int cape(int realm, int x, int y, float t) {
		Pic p = capePic(realm);
		int o = y * 20 + x;
		int c = p.at(realm, o, t);
		glow = p.glow[o];
		// Runen untereinander: jede wechselt langsam und blendet dabei weich ueber
		int row = y - 4, slot = row / 6;
		if (x >= 8 && x < 13 && row >= 0 && row < 24 && row % 6 < 5) {
			float beat = t / 60f + slot * 0.29f;
			float k = beat - (float) Math.floor(beat), show = Math.min(1, Math.min(k, 1 - k) * 8);
			if (lit(CLEAR[Math.floorMod((int) Math.floor(beat) * 3 + slot * 3 + realm, CLEAR.length)], x - 8, row % 6)) {
				return WingShapes.mix(c, RUNE[realm], 0.95f * show);
			}
		}
		return c;
	}
}
