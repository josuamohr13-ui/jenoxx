package dev.jenoxx.client;

/**
 * Pixel-Stil der Cosmetics: macht aus einem feinen Bild eines aus grossen Pixeln (etwa so gross wie beim Skin), wie von
 * Hand gemalt: wenige klare Farbstufen, kuehle Schatten, warme Lichter, harte Kanten und dunkle Linien zwischen Federn.
 */
final class PixelArt {
	/** Groesse eines Pixels auf Fluegeln, in Modell-Pixeln. */
	static final float CELL = 0.9f;
	private static final int STEPS = 6;

	private PixelArt() {}

	/** Farbe k Stufen dunkler (k &lt; 0, leicht blaeulich) oder heller (k &gt; 0, leicht warm). */
	static int tone(int argb, float k) {
		float r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
		if (k < 0) {
			r *= Math.max(0.1f, 1 + 0.15f * k);
			g *= Math.max(0.1f, 1 + 0.155f * k);
			b *= Math.max(0.1f, 1 + 0.115f * k);
		} else {
			float m = Math.min(0.8f, 0.14f * k);
			r += (255 - r) * m;
			g += (248 - g) * m;
			b += (226 - b) * m * 0.9f;
		}
		return argb & 0xFF000000 | c(r) << 16 | c(g) << 8 | c(b);
	}

	private static int c(float v) {
		return Math.max(0, Math.min(255, Math.round(v)));
	}

	static float luma(int c) {
		return ((c >> 16 & 255) * 0.3f + (c >> 8 & 255) * 0.59f + (c & 255) * 0.11f) / 255;
	}

	/** Feste Koernung je Pixel, -0.5..0.5. */
	static float grain(int x, int y) {
		int h = x * 374761393 + y * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65535f - 0.5f;
	}

	/**
	 * fa/fb = feines Bild und seine leuchtenden Teile (fw x fh), a/b = Ergebnis (w x h). cut = Form mit Rand (Fluegel),
	 * sonst ein volles Bild (Umhang). range merkt sich Hell/Dunkel des ersten Bildes, damit spaeter nichts flackert;
	 * mit drittem Wert bleiben auch auf einem Umhang dunkle Linien stehen (klares Motiv).
	 */
	static void shrink(int[] fa, int[] fb, int fw, int fh, int[] a, int[] b, int w, int h, boolean cut, float[] range) {
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int x0 = x * fw / w, x1 = Math.max(x0 + 1, (x + 1) * fw / w), y0 = y * fh / h, y1 = Math.max(y0 + 1, (y + 1) * fh / h);
				a[y * w + x] = pick(fa, fw, x0, y0, x1, y1, cut ? 0.4f : 0.5f, true, cut || range.length > 2);
				int l = pick(fb, fw, x0, y0, x1, y1, 0.34f, false, false);
				b[y * w + x] = l;
				if (cut && l >>> 24 > 150) {
					a[y * w + x] = l | 0xFF000000 & a[y * w + x];
				}
			}
		}
		if (!cut) { // Umhang: volle Farben, nur in klaren Stufen
			for (int i = 0; i < w * h; i++) {
				float l = luma(a[i]), to = (float) Math.round(l * 13 + grain(i % w, i / w) * 0.3f) / 13, f = to / Math.max(0.02f, l);
				if (b[i] >>> 24 < 100 && a[i] >>> 24 != 0) {
					f = Math.max(0.6f, Math.min(1.5f, f));
					a[i] = a[i] & 0xFF000000 | c((a[i] >> 16 & 255) * f) << 16 | c((a[i] >> 8 & 255) * f) << 8 | c((a[i] & 255) * f);
				}
			}
			return;
		}
		if (Float.isNaN(range[0])) {
			int[] many = new int[101];
			int all = 0;
			for (int i = 0; i < w * h; i++) {
				if (a[i] >>> 24 > 40 && b[i] == 0) {
					many[(int) (luma(a[i]) * 100)]++;
					all++;
				}
			}
			float lo = 0, hi = 1;
			for (int i = 0, n = 0; i <= 100; i++) {
				n += many[i];
				if (n <= all * 0.04f) {
					lo = i / 100f;
				}
				if (n <= all * 0.97f) {
					hi = i / 100f;
				}
			}
			range[0] = lo;
			range[1] = Math.max(lo + 0.06f, hi);
		}
		float lo = range[0], span = range[1] - lo, top = Math.min(1, range[1] * 1.12f + 0.04f), low = lo * 0.7f;
		int[] out = new int[w * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int i = y * w + x, c = a[i];
				if (c >>> 24 == 0 || b[i] != 0) {
					out[i] = c;
					continue;
				}
				float l = luma(c), k = Math.max(0, Math.min(0.999f, (l - lo) / span));
				float lev = (float) Math.floor(Math.max(0, Math.min(STEPS - 0.01f, k * STEPS + grain(x, y) * 0.9f)));
				// Licht von oben, Schatten an der unteren Kante
				if (y == 0 || a[i - w] >>> 24 == 0) {
					lev += 1;
				}
				if (y == h - 1 || a[i + w] >>> 24 == 0) {
					lev -= 1.5f;
				}
				float want = low + (top - low) * Math.max(0, Math.min(1, lev / (STEPS - 1))), f = want / Math.max(0.02f, l);
				int q = c & 0xFF000000 | c((c >> 16 & 255) * f) << 16 | c((c >> 8 & 255) * f) << 8 | c((c & 255) * f);
				out[i] = tone(q, lev < 2 ? (lev - 2) * 0.35f : lev > 3.5f ? 0.35f : 0);
			}
		}
		System.arraycopy(out, 0, a, 0, out.length);
	}

	/** Farbe eines grossen Pixels: nicht einfach der Durchschnitt, dunkle Linien (Federkanten, Adern) bleiben stehen. */
	private static int pick(int[] px, int w, int x0, int y0, int x1, int y1, float need, boolean hard, boolean lines) {
		int n = (x1 - x0) * (y1 - y0), seen = 0, al = 0;
		float sum = 0;
		for (int y = y0; y < y1; y++) {
			for (int x = x0; x < x1; x++) {
				int c = px[y * w + x];
				if (c >>> 24 > 24) {
					seen++;
					al += c >>> 24;
					sum += luma(c);
				}
			}
		}
		if (seen < n * need) {
			return 0;
		}
		float mid = sum / seen, r = 0, g = 0, b = 0, dr = 0, dg = 0, db = 0;
		int dark = 0;
		for (int y = y0; y < y1; y++) {
			for (int x = x0; x < x1; x++) {
				int c = px[y * w + x];
				if (c >>> 24 <= 24) {
					continue;
				}
				if (luma(c) < mid - 0.06f) {
					dark++;
					dr += c >> 16 & 255;
					dg += c >> 8 & 255;
					db += c & 255;
				} else {
					r += c >> 16 & 255;
					g += c >> 8 & 255;
					b += c & 255;
				}
			}
		}
		if (!lines) {
			r = (r + dr) / seen;
			g = (g + dg) / seen;
			b = (b + db) / seen;
		} else if (dark > seen * 0.3f || dark == seen) {
			r = dr / dark;
			g = dg / dark;
			b = db / dark;
		} else {
			r /= seen - dark;
			g /= seen - dark;
			b /= seen - dark;
		}
		al /= seen;
		return (hard && al > 170 ? 255 : Math.max(60, al / 32 * 32)) << 24 | c(r) << 16 | c(g) << 8 | c(b);
	}
}
