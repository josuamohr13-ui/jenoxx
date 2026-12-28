package dev.jenoxx.client;

import static dev.jenoxx.client.Cosmetics.fbm;
import static dev.jenoxx.client.Cosmetics.noise;
import static dev.jenoxx.client.Cosmetics.rnd;
import static dev.jenoxx.client.Cosmetics.smooth;
import static dev.jenoxx.client.CustomSky.mix;

/** Gemalte Landschaften fuer die Live-Vorschau: jede hat Himmel, vier Ebenen und (meist) Wasser, das alles spiegelt. */
final class SceneArt {
	/** Bewegte Teilchen davor. */
	enum Fx { STARS, SNOW, PETALS, EMBERS, DUST, NONE }

	/** Eine Landschaft: Himmel oben/Mitte/Horizont, Farben der vier Ebenen (hinten nach vorn), Hoehe der Wasserlinie. */
	record Scene(String name, int top, int mid, int low, int[] land, float water, Fx fx) {}

	static final int LAKE = 0, SUNSET = 1, CHERRY = 2, MEADOW = 3, WINTER = 4, DESERT = 5, CITY = 6, NETHER = 7, END = 8;
	static final Scene[] ALL = {
			new Scene("Northern Lights", 0x0A0F2C, 0x2B2466, 0xF08A7A, new int[] {0x4C5488, 0x343C62, 0x17203A, 0x080D18}, 0.8f, Fx.STARS),
			new Scene("Sunset Sea", 0x27316E, 0xD9628A, 0xFFC27A, new int[] {0xC9708A, 0x7E4470, 0x40264E, 0x170F22}, 0.6f, Fx.DUST),
			new Scene("Cherry Valley", 0x7FB4F2, 0xBBD3FA, 0xFFE1E8, new int[] {0xA9B9DC, 0x86A6B4, 0x6F9E6C, 0x4E7F4B}, 0.84f, Fx.PETALS),
			new Scene("Sunny Peaks", 0x3E8BE6, 0x8CC2F7, 0xE4F3FF, new int[] {0x93A9C9, 0x6F8E93, 0x4F8E50, 0x2F6A38}, 0.8f, Fx.NONE),
			new Scene("Winter", 0x6F87AE, 0xA9BAD3, 0xE9EDF4, new int[] {0xC3CEE0, 0xA7B5CD, 0x8395B1, 0x43566F}, 0.86f, Fx.SNOW),
			new Scene("Desert", 0x4478C2, 0xF0B27C, 0xFFE0AE, new int[] {0xD29A78, 0xDFA067, 0xC9803F, 0xA8602C}, 2f, Fx.DUST),
			new Scene("Neon City", 0x0B0A22, 0x35185E, 0xE0509A, new int[] {0x48286E, 0x2B1B52, 0x171136, 0x0A081C}, 0.8f, Fx.STARS),
			new Scene("Nether", 0x1B0407, 0x5A1010, 0xD2431A, new int[] {0x6E1C17, 0x481113, 0x2C0B10, 0x14060A}, 0.82f, Fx.EMBERS),
			new Scene("The End", 0x07050F, 0x150D2A, 0x3A2160, new int[] {0x8E8A74, 0xA9A585, 0xCFCB9F, 0xE2DFB2}, 2f, Fx.STARS)};

	private SceneArt() {}

	static String[] names() {
		String[] n = new String[ALL.length];
		for (int i = 0; i < n.length; i++) {
			n[i] = ALL[i].name;
		}
		return n;
	}

	/** Bild in ARGB, ohne runde Ecken; bright = Helligkeit (1 = normal). */
	static int[] paint(int scene, int w, int h, float bright) {
		Scene s = ALL[scene];
		int[] out = new int[w * h];
		float asp = w / (float) h;
		float[][] ridge = ridges(scene, w, h);
		float depth = 1 - s.water, squash = s.water < 1 ? s.water / depth * 0.65f : 1;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				float v = (y + 0.5f) / h, u = x / (float) h;
				int c;
				if (v < s.water) {
					c = above(scene, s, u, v, x, w, asp, ridge);
				} else if (scene == NETHER) {
					c = lava(u, (v - s.water) / depth);
				} else {
					float d = (v - s.water) / depth;
					float wave = (float) (Math.sin(v * 210 + Math.sin(u * 9) * 2) * 0.5 + Math.sin(v * 95 - u * 14) * 0.5);
					int rx = Math.max(0, Math.min(w - 1, Math.round(x + wave * (1.5f + 9 * d) * w / 520f)));
					c = above(scene, s, rx / (float) h, Math.max(0, s.water - (v - s.water) * squash + wave * 0.004f), rx, w, asp, ridge);
					c = mix(c, mix(0x04070F, s.top, scene == CHERRY || scene == MEADOW || scene == WINTER ? 0.75f : 0.35f), 0.22f + 0.3f * d);
					c = mix(c, mix(s.low, 0xFFFFFF, 0.5f), Math.max(0, wave - 0.72f) * (1 - d * 0.6f));
				}
				if (bright != 1) {
					c = bright < 1 ? mix(0, c, bright) : mix(c, 0xFFFFFF, (bright - 1) * 0.5f);
				}
				// leichte Abdunklung am Rand, damit HUDs in der Mitte gut stehen
				float ex = x / (float) w - 0.5f, ey = v - 0.5f;
				out[y * w + x] = 0xFF000000 | mix(c, 0x000000, Math.min(0.3f, (ex * ex + ey * ey) * 0.55f));
			}
		}
		return out;
	}

	private static float peak(float x) {
		float a = 1 - Math.abs(2 * (x * 0.8f - (float) Math.floor(x * 0.8f)) - 1), b = 1 - Math.abs(2 * (x * 1.9f + 0.3f - (float) Math.floor(x * 1.9f + 0.3f)) - 1);
		return a * 0.62f + b * 0.24f + 0.2f * noise(x * 6, 2.5f);
	}

	/** Oberkante der vier Ebenen je Spalte (0 = oben, 1 = unten). */
	private static float[][] ridges(int scene, int w, int h) {
		float[][] r = new float[4][w + 3];
		for (int x = 0; x < w + 3; x++) {
			float u = x / (float) h;
			switch (scene) {
				case SUNSET -> {
					r[0][x] = 0.585f - 0.07f * smooth(fbm(u * 1.7f + 4, 3.5f) * 3 - 1.35f) - 0.006f * noise(u * 30, 1);
					r[1][x] = 0.6f - 0.12f * smooth(fbm(u * 1.3f + 21, 8.5f) * 4 - 2.3f) - 0.008f * noise(u * 36, 4);
					r[2][x] = r[3][x] = 2;
				}
				case DESERT -> {
					r[0][x] = 0.57f - 0.12f * mesa(u * 1.25f + 0.35f) - 0.006f * noise(u * 40, 3);
					r[1][x] = 0.66f - 0.05f * (float) Math.sin(u * 3.1f + 0.6f) - 0.02f * (float) Math.sin(u * 7.3f);
					r[2][x] = 0.76f - 0.055f * (float) Math.sin(u * 2.3f + 2.6f) - 0.012f * (float) Math.sin(u * 9.1f);
					r[3][x] = 0.89f - 0.05f * (float) Math.sin(u * 1.9f + 4.4f);
				}
				case CITY -> {
					for (int k = 0; k < 4; k++) {
						r[k][x] = tower(u, k);
					}
				}
				case NETHER -> {
					r[0][x] = 0.56f - 0.2f * column(u * 7 + 2.2f, 3) - 0.05f * fbm(u * 8, 2.5f);
					r[1][x] = 0.7f - 0.26f * column(u * 5 + 7.4f, 9) - 0.05f * fbm(u * 11, 5.5f);
					r[2][x] = 0.8f - 0.12f * fbm(u * 5, 9.5f);
					r[3][x] = 0.9f - 0.2f * fbm(u * 3.1f + 5, 14.5f);
				}
				case END -> r[0][x] = r[1][x] = r[2][x] = r[3][x] = 2;
				default -> {
					r[0][x] = 0.5f - 0.2f * peak(u * 1.5f + 3.1f) - 0.05f * fbm(u * 9, 1.5f);
					r[1][x] = 0.62f - 0.17f * peak(u * 1.9f + 7.7f) - 0.04f * fbm(u * 12, 6.5f);
					r[2][x] = 0.735f - 0.11f * fbm(u * 2.6f, 11.5f) - 0.012f * noise(u * 40, 3);
					r[3][x] = 0.79f - 0.05f * fbm(u * 2.2f + 9, 17.5f);
					if (scene != CHERRY) {
						r[3][x] -= firs(u);
					}
				}
			}
		}
		return r;
	}

	/** Tannen: Hoehe an dieser Stelle. */
	private static float firs(float u) {
		float best = 0;
		int i0 = (int) (u * 26);
		for (int i = i0 - 1; i <= i0 + 1; i++) {
			if (rnd(i * 13 + 7) < 0.2f) {
				continue;
			}
			float at = (i + 0.2f + 0.6f * rnd(i * 31)) / 26f, tall = 0.05f + 0.075f * rnd(i * 7 + 2), d = Math.abs(u - at) / (tall * 0.3f);
			if (d < 1) {
				best = Math.max(best, tall * (1 - d) + tall * 0.1f * (d * 5 % 1));
			}
		}
		return best;
	}

	/** Tafelberge mit steilen Kanten. */
	private static float mesa(float x) {
		int i = (int) Math.floor(x);
		float f = x - i, half = 0.16f + 0.2f * rnd(i * 5 + 2), d = Math.abs(f - 0.5f);
		return rnd(i * 9 + 1) < 0.25f ? 0 : smooth((half - d) * 14 + 0.5f) * (0.55f + 0.45f * rnd(i * 3 + 8));
	}

	private static float column(float x, int seed) {
		int i = (int) Math.floor(x);
		return rnd(i * 17 + seed) > 0.45f ? rnd(i * 7 + seed) * smooth((0.5f - Math.abs(x - i - 0.5f)) * 9) : 0;
	}

	private static float tower(float u, int k) {
		float cell = 15 - 2.2f * k, x = u * cell + k * 3.7f;
		int i = (int) Math.floor(x);
		float f = x - i, tall = new float[] {0.42f, 0.34f, 0.24f, 0.1f}[k] * (0.35f + 0.65f * rnd(i * 23 + k * 71)), gap = 0.08f;
		if (f < gap * (k == 0 ? 0 : 1)) {
			tall *= 0.3f;
		} else if (rnd(i * 11 + k) > 0.6f && Math.abs(f - 0.55f) < 0.24f) {
			tall += 0.03f; // Aufbau auf dem Dach
		} else if (k > 0 && rnd(i * 29 + k) > 0.8f && Math.abs(f - 0.55f) < 0.03f) {
			tall += 0.075f; // Antenne
		}
		return 0.8f - tall;
	}

	/** Farbe ueber dem Wasser. u in Bildhoehen, v = 0 oben. */
	private static int above(int scene, Scene s, float u, float v, int x, int w, float asp, float[][] ridge) {
		if (scene == CHERRY) {
			int c = cherry(u, v, ridge[3][x], asp);
			if (c != 0) {
				return c;
			}
		}
		if (scene == END) {
			int c = islands(s, u, v, asp);
			if (c != 0) {
				return c;
			}
		}
		if (scene == NETHER) {
			float drip = 0.03f + 0.13f * fbm(u * 4.2f, 31.5f) + 0.16f * column(u * 6 + 1.3f, 41);
			if (v < drip) {
				return mix(0x16060A, 0x5A1814, smooth(1 - (drip - v) * 14) * 0.7f + 0.2f * fbm(u * 24, v * 24));
			}
		}
		for (int k = 3; k >= 0; k--) {
			float top = ridge[k][x];
			if (v >= top) {
				return land(scene, s, u, v, x, w, k, v - top, ridge);
			}
		}
		return sky(scene, s, u, v, asp);
	}

	private static int land(int scene, Scene s, float u, float v, int x, int w, int k, float depth, float[][] ridge) {
		int c = s.land[k], haze = mix(s.low, s.top, 0.2f);
		float hazy = new float[] {0.42f, 0.26f, 0.1f, 0}[k];
		switch (scene) {
			case CITY -> {
				float cell = 15 - 2.2f * k, tx = u * cell + k * 3.7f;
				int i = (int) Math.floor(tx), col = (int) ((tx - i) * (9 - k)), row = (int) (v * (120 - 16 * k));
				float inX = (tx - i) * (9 - k) - col, inY = v * (120 - 16 * k) - row;
				boolean pane = inX > 0.28f && inX < 0.8f && inY > 0.3f && inY < 0.8f && tx - i > 0.12f && depth > 0.012f && k < 3;
				if (pane && rnd(i * 91 + col * 13 + row * 57 + k * 7) > 0.58f) {
					float hue = rnd(i * 41 + k * 3);
					c = mix(c, hue < 0.5f ? 0xFFD88A : hue < 0.78f ? 0x6FE8FF : 0xFF6FC8, 0.55f + 0.4f * rnd(row * 3 + col));
				} else if (depth < 0.006f && k > 0 && k < 3 && rnd(i * 5 + k * 9) > 0.45f) {
					c = rnd(i * 77) > 0.5f ? 0x48E6FF : 0xFF4FB4; // Leuchtkante auf dem Dach
				}
				return 0xFF000000 | mix(c, s.low, hazy * 0.55f + Math.min(0.35f, depth * 0.5f) * (3 - k) / 3f);
			}
			case DESERT -> {
				float slope = (ridge[k][Math.min(w + 2, x + 3)] - ridge[k][Math.max(0, x - 1)]) * 90;
				if (k == 0) {
					c = mix(c, 0x9A5B3E, 0.5f * smooth((float) Math.sin(v * 160 + noise(u * 9, 2) * 2) * 0.5f + 0.5f)); // Gesteinsschichten
				} else {
					float rip = (float) Math.sin((v * (150 - 25 * k) + fbm(u * 5, v * 6 + k) * 11));
					c = mix(c, 0xFFE9BE, Math.max(0, rip) * 0.16f + smooth(1 - depth * 22) * 0.35f);
				}
				c = mix(c, 0x6E3A22, Math.max(0, Math.min(0.4f, slope * 0.5f)));
				return 0xFF000000 | mix(c, haze, hazy);
			}
			case NETHER -> {
				c = mix(c, 0x090307, fbm(u * 26, v * 26) * 0.6f);
				c = mix(c, 0xFF7A2A, smooth(1 - (0.86f - v) * 6) * (k == 3 ? 0.18f : 0.3f)); // Licht der Lava von unten
				if (k > 0 && noise(u * 60, v * 60) > 0.83f && k < 3) {
					c = mix(c, 0xFFB04A, 0.5f);
				}
				return 0xFF000000 | mix(c, 0xA02C14, hazy);
			}
			case SUNSET -> {
				return 0xFF000000 | mix(c, s.low, hazy * 0.5f + smooth(depth * 9) * 0.2f);
			}
			default -> { }
		}
		if (k < 2) {
			// Licht von rechts oben, Schnee auf den Gipfeln
			float slope = (ridge[k][Math.min(w + 2, x + 2)] - ridge[k][Math.max(0, x - 1)]) * 110;
			float side = Math.max(-1, Math.min(1, slope * 0.9f + (fbm(u * 26, v * 30) - 0.5f) * 1.5f));
			float line = scene == WINTER ? 0.4f : 0.085f - 0.03f * k;
			float snow = smooth((line - depth + (fbm(u * 34, v * 22) - 0.5f) * 0.09f) * 26);
			c = mix(c, scene == LAKE ? 0xB8C2EA : 0xF6F9FF, snow * 0.85f);
			c = mix(c, side > 0 ? mix(s.low, 0xFFFFFF, 0.35f) : mix(s.top, 0x0A1024, 0.55f), Math.abs(side) * (side > 0 ? 0.3f : 0.36f));
		} else if (scene == WINTER) {
			c = k == 2 ? mix(c, 0xF4F8FF, smooth(1.2f - depth * 7 + (fbm(u * 30, v * 30) - 0.5f)) * 0.8f) : mix(c, 0xF7FAFF, smooth(1 - depth * 46) * 0.85f + 0.3f * smooth(fbm(u * 40, v * 70) * 4 - 1.9f));
		} else if (scene != LAKE) {
			c = mix(c, 0x173F22, fbm(u * 44, v * 60) * 0.45f);
			c = mix(c, 0xE8FF9A, smooth(1 - depth * 26) * 0.18f);
		}
		return 0xFF000000 | mix(c, haze, hazy + Math.min(0.3f, depth * 1.4f) * (3 - k) / 3f * (k == 3 ? 0 : 1));
	}

	/** Kirschbaeume vorn: Stamm und runde Blueten-Kronen. 0 = nichts hier. */
	private static int cherry(float u, float v, float ground, float asp) {
		for (int i = 0; i < 5; i++) {
			float at = asp * (0.05f + 0.235f * i + 0.05f * rnd(i * 7)), size = 0.12f + 0.07f * rnd(i * 5 + 1), cy = 0.66f - size * 0.9f - 0.05f * rnd(i * 3);
			float best = -1, lit = 0;
			for (int b = 0; b < 9; b++) {
				float bx = at + (rnd(i * 50 + b) - 0.5f) * size * 2.1f, by = cy + (rnd(i * 70 + b) - 0.5f) * size * 0.9f, r = size * (0.34f + 0.26f * rnd(i * 30 + b));
				float dx = (u - bx) / r, dy = (v - by) / r, d = 1 - (float) Math.sqrt(dx * dx + dy * dy) + (fbm(u * 60, v * 60) - 0.5f) * 0.55f;
				if (d > best) {
					best = d;
					lit = -dy * 0.7f + dx * 0.35f;
				}
			}
			if (best > 0) {
				float k = 0.5f + 0.42f * lit + (noise(u * 95, v * 95) - 0.5f) * 0.5f;
				return 0xFF000000 | (k < 0.5f ? mix(0xB4588C, 0xF090B8, k * 2) : mix(0xF090B8, 0xFFE6F0, k * 2 - 1));
			}
			float trunk = Math.abs(u - at - 0.02f * (float) Math.sin(v * 14 + i)), wide = 0.008f + 0.006f * smooth((v - 0.6f) * 6);
			if (v > cy && v < ground + 0.03f && trunk < wide) {
				return 0xFF000000 | mix(0x3A2230, 0x7A4C50, 0.5f + 0.5f * (u - at) / wide);
			}
		}
		return 0;
	}

	/** Schwebende Endstein-Inseln mit Obsidian-Saeulen und Kristallen. */
	private static int islands(Scene s, float u, float v, float asp) {
		for (int i = 6; i >= 0; i--) {
			boolean main = i == 6;
			float at = main ? asp * 0.5f : asp * (0.06f + 0.175f * i), top = main ? 0.76f : 0.3f + 0.34f * rnd(i * 13 + 5), half = main ? asp * 0.6f : 0.07f + 0.09f * rnd(i * 5 + 3), d = Math.abs(u - at) / half;
			float near = main ? 1 : 0.35f + 0.4f * rnd(i * 9);
			if (main || i % 2 == 0) { // Saeulen
				for (int p = 0; p < (main ? 6 : 1); p++) {
					float px = main ? asp * (0.1f + 0.165f * p) : at, tall = main ? 0.16f + 0.2f * rnd(p * 7 + 2) : 0.1f, wide = main ? 0.026f : 0.012f;
					if (Math.abs(u - px) < wide && v < top + 0.01f && v > top - tall) {
						float k = (u - px) / wide;
						return 0xFF000000 | mix(mix(0x0C0914, 0x3A2A58, 0.5f + 0.5f * k), 0x6A4C9A, noise(u * 90, v * 50) > 0.75f ? 0.35f : 0);
					}
					float gx = u - px, gy = v - (top - tall - 0.022f), g = (float) Math.sqrt(gx * gx + gy * gy);
					if (Math.abs(gx) + Math.abs(gy) < 0.014f) {
						return 0xFFFFE4FF;
					}
					if (g < 0.05f) {
						return 0xFF000000 | mix(sky(END, s, u, v, asp), 0xF07CFF, (1 - g / 0.05f) * 0.7f);
					}
				}
			}
			if (d < 1) {
				float edge = top + 0.012f * noise(u * 22, i), deep = (main ? 0.6f : half * 0.75f) * (1 - d * d) * (0.65f + 0.5f * fbm(u * 16, i + 0.5f));
				if (v > edge && v < edge + deep) {
					float k = (v - edge) / Math.max(0.01f, deep), n = fbm(u * 34, v * 34);
					int c = mix(mix(0xE9E6B4, 0x8C8566, smooth(k * 1.2f)), 0x5A5070, n * 0.45f + k * 0.25f);
					c = mix(c, 0xFFFFE0, smooth(1 - (v - edge) * 60) * 0.35f);
					return 0xFF000000 | mix(s.mid, c, near);
				}
			}
		}
		return 0;
	}

	private static int lava(float u, float d) {
		float f = fbm(u * 7 + d * 2, d * 9), crust = smooth(fbm(u * 13 + 4, d * 16) * 3.2f - 1.35f);
		int c = mix(0xFFC23A, 0xF0561A, smooth(f * 1.7f - 0.2f));
		c = mix(c, 0x5A140C, crust * (0.35f + 0.5f * d));
		return 0xFF000000 | mix(c, 0xFFF0A0, smooth(1 - d * 9) * 0.6f);
	}

	private static int sky(int scene, Scene s, float u, float v, float asp) {
		float k = Math.min(1, v / (scene == SUNSET ? 0.6f : 0.62f));
		int c = k < 0.5f ? mix(s.top, s.mid, smooth(k * 2)) : mix(s.mid, s.low, smooth(k * 2 - 1));
		if (scene == LAKE || scene == CITY || scene == END) {
			c = stars(c, u, v, k, scene == END ? 0.4f : 1);
		}
		switch (scene) {
			case LAKE -> c = moon(aurora(c, u, v), u - asp * 0.8f, v - 0.17f, 0.05f, 0xF7F9FF, 0xC3CCE6);
			case CITY -> c = moon(c, u - asp * 0.22f, v - 0.24f, 0.075f, 0xFFD6F2, 0xE79BD0);
			case SUNSET -> {
				float dx = u - asp * 0.5f, dy = v - 0.5f, d = (float) Math.sqrt(dx * dx + dy * dy);
				c = mix(c, 0xFFE9A8, (float) Math.exp(-d * 5.5f) * 0.75f);
				c = mix(c, 0xFFFBE2, smooth((0.085f - d) * 90));
			}
			case MEADOW, DESERT -> {
				float dx = u - asp * 0.78f, dy = v - (scene == DESERT ? 0.3f : 0.17f), d = (float) Math.sqrt(dx * dx + dy * dy);
				c = mix(c, 0xFFF6D0, (float) Math.exp(-d * 7) * 0.7f);
				c = mix(c, 0xFFFFF4, smooth((0.05f - d) * 110));
			}
			case NETHER -> {
				float f = fbm(u * 3 + 2, v * 7);
				return 0xFF000000 | mix(c, 0xFF6A2A, smooth(f * 2.2f - 0.9f) * 0.35f * k);
			}
			case END -> {
				float neb = smooth(fbm(u * 2.1f + 3, v * 3.2f) * 2.6f - 1.1f);
				return 0xFF000000 | mix(c, mix(0x7A3CC8, 0x2C8FC0, fbm(u * 3 + 9, v * 2)), neb * 0.5f);
			}
			default -> { }
		}
		// Wolken: am Tag weiche Haufen, sonst duenne Streifen ueber dem Horizont
		boolean day = scene == CHERRY || scene == MEADOW;
		float cloud = day ? smooth((fbm(u * 3.1f + 3, v * 8.5f) - 0.5f) * 6.5f) * smooth(k * 3) * 0.85f
				: smooth((fbm(u * 2.6f + 3, v * 17) - 0.52f) * 5) * smooth(k * 1.7f - 0.55f) * (scene == SUNSET ? 0.6f : 0.42f);
		int white = day ? mix(0xFFFFFF, s.top, 0.35f * smooth(fbm(u * 3.1f + 3, v * 8.5f - 0.3f) * 3 - 1.2f)) : mix(s.low, 0xFFFFFF, scene == WINTER ? 0.7f : 0.2f);
		return 0xFF000000 | mix(c, white, cloud);
	}

	private static int stars(int c, float u, float v, float k, float fade) {
		int gx = (int) (u * 120), gy = (int) (v * 120);
		float star = rnd(gx * 7919 + gy * 104729);
		if (star > 0.985f && k * fade < 0.75f) {
			float fx = u * 120 - gx - 0.5f, fy = v * 120 - gy - 0.5f;
			return mix(c, 0xFFFFFF, Math.min(1, Math.max(0, 1 - 3.4f * (float) Math.sqrt(fx * fx + fy * fy)) * (1 - k * fade) * (star - 0.985f) * 90));
		}
		return c;
	}

	private static int moon(int c, float mx, float my, float r, int light, int dark) {
		float d = (float) Math.sqrt(mx * mx + my * my);
		c = mix(c, light, 0.5f * (float) Math.exp(-d * 0.65f / r));
		return d < r ? mix(c, mix(light, dark, smooth(fbm(mx * 46 + 9, my * 46 + 4) * 2.4f - 0.9f)), Math.min(1, (r - d) * 260)) : c;
	}

	/** Zwei Vorhaenge aus Licht: unten scharf, nach oben auslaufend. */
	private static int aurora(int c, float u, float v) {
		for (int i = 0; i < 2; i++) {
			float base = 0.33f - 0.1f * i + 0.055f * (float) Math.sin(u * (3.1f + i) + i * 2.2f) + 0.02f * (float) Math.sin(u * 9.3f + i), up = base - v;
			float ray = 0.45f + 0.55f * noise(u * (34 - 9 * i), i * 5 + 0.5f), fade = smooth(0.25f + 1.1f * noise(u * 2.3f + i * 4, 8.5f));
			float glow = up < 0 ? (float) Math.exp(up * 60) : (float) Math.exp(-up * 8.5f / (0.5f + ray));
			c = mix(c, mix(0x4FFFC0, 0xA06BFF, Math.max(0, Math.min(1, up * 5.5f + 0.15f * i))), glow * ray * fade * (0.62f - 0.2f * i));
		}
		return c;
	}
}
