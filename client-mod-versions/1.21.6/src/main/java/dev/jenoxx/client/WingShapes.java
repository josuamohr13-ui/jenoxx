package dev.jenoxx.client;

import java.util.HashMap;
import java.util.Map;

/**
 * Fluegel als feine Pixelbilder (reines Java, keine Minecraft-Klassen). Jede Form wird einmal berechnet und gecacht;
 * beim Zeichnen werden nur noch die animierten Farben neu bestimmt.
 * Koordinaten in Modell-Pixeln: u nach aussen (0 = Ansatz am Ruecken), v nach unten (0 = Ansatz, 2 px unter der
 * Schulter).
 */
final class WingShapes {
	private WingShapes() {
	}

	// Animations-Arten (pro Pixel gespeichert)
	static final int K_STATIC = 0, K_SHIMMER = 1, K_HUE = 2, K_FIRE = 3, K_SPARKLE = 4, K_PULSE = 5, K_TIP = 6,
			K_EMBER = 7, K_GOLD = 8, K_BLOSSOM = 9, K_SHEEN = 10, K_STARRY = 11, K_IRIDESCENT = 12, K_SOUL = 13;

	/** Wird von animate() gesetzt: soll das Pixel leuchten? */
	static boolean glow;

	static final class Sprite {
		final float u0, v0, cell, maxU;
		final int w, h;
		final int[] argb;
		String id;
		boolean drawn;
		float[] shade;
		final byte[] info; // Bits 0-1 Ebene, Bit 2 leuchtet, Bits 3-7 Animations-Art

		Sprite(float u0, float v0, float cell, int w, int h, int[] argb, byte[] info, float maxU) {
			this.u0 = u0;
			this.v0 = v0;
			this.cell = cell;
			this.w = w;
			this.h = h;
			this.argb = argb;
			this.info = info;
			this.maxU = maxU;
		}

		boolean filled(int i, int j) {
			return i >= 0 && j >= 0 && i < w && j < h && (argb[j * w + i] >>> 24) != 0;
		}

		int layer(int idx) {
			return info[idx] & 3;
		}

		boolean glow(int idx) {
			return (info[idx] & 4) != 0;
		}

		int kind(int idx) {
			return (info[idx] & 0xFF) >>> 3;
		}
	}

	interface Painter {
		/** Farbe + Infos an (u, v), 0 = leer. */
		long at(float u, float v);
	}

	static long px(int argb, int layer, boolean glow, int kind) {
		return ((long) ((layer & 3) | (glow ? 4 : 0) | (kind << 3)) << 32) | (argb & 0xFFFFFFFFL);
	}

	/** Animierte Pixel: Alpha + ein Parameter 0..1 im untersten Byte. */
	static long param(int alpha, float p, int layer, boolean glow, int kind) {
		return px((alpha << 24) | Math.round(clamp01(p) * 255), layer, glow, kind);
	}

	static Sprite paint(float u0, float v0, float u1, float v1, float cell, Painter p) {
		cell = cellSize > 0 ? cellSize : cell;
		int w = Math.round((u1 - u0) / cell), h = Math.round((v1 - v0) / cell);
		int[] a = new int[w * h];
		byte[] in = new byte[w * h];
		float maxU = 1;
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				long r = p.at(u0 + (i + 0.5f) * cell, v0 + (j + 0.5f) * cell);
				if (((int) r >>> 24) == 0) {
					continue;
				}
				a[j * w + i] = (int) r;
				in[j * w + i] = (byte) (r >>> 32);
				maxU = Math.max(maxU, u0 + (i + 1) * cell);
			}
		}
		return new Sprite(u0, v0, cell, w, h, a, in, maxU);
	}

	private static final Map<String, Sprite> CACHE = new HashMap<>(), FINE = new HashMap<>();
	/** Pixelgroesse beim Malen: 0 = die Vorgabe der Form. */
	private static float cellSize;
	private static final Object LOCK = new Object();

	/** Feine Fassung fuer die Textur, bereit fuer {@link #paintFrame}; null = gibt es nicht. */
	static Sprite fine(String id) {
		Sprite s = FINE.get(id);
		if (s == null && !FINE.containsKey(id)) {
			float[] b = BOUNDS.get(id);
			if (b != null) {
				// die Pixel selbst werden erst im Mal-Thread berechnet
				int w = Math.round((b[2] - b[0]) / DETAIL), h = Math.round((b[3] - b[1]) / DETAIL);
				s = new Sprite(b[0], b[1], DETAIL, w, h, new int[w * h], new byte[w * h], b[4]);
				s.id = id;
			}
			FINE.put(id, s);
		}
		return s;
	}

	private static final float DETAIL = 0.15625f;
	/** Rahmen der Formen: u0, v0, u1, v1 und wie weit sie nach aussen reichen. */
	private static final Map<String, float[]> BOUNDS = new HashMap<>();

	static {
		for (String id : new String[]{"angel", "sakura_wings", "dark_wings", "phoenix", "celestial_wings"}) {
			BOUNDS.put(id, new float[]{-1.5f, -16, 25, 19, 23});
		}
		for (String id : new String[]{"dragon", "bat"}) {
			BOUNDS.put(id, new float[]{-1, -14, 21.5f, 13, id.equals("bat") ? 15 : 20.5f});
		}
		BOUNDS.put("butterfly", new float[]{-1, -14, 18, 15, 16.5f});
		BOUNDS.put("blue_morpho", new float[]{-1, -10, 14.5f, 13, 13.6f});
		BOUNDS.put("fairy_wings", new float[]{-1, -17, 17.5f, 14, 14});
		BOUNDS.put("crystal", new float[]{-1, -16, 19, 13, 18});
		BOUNDS.put("soul_wings", new float[]{-1.5f, -19, 24, 17, 22.5f});
		BOUNDS.put("forest_wings", new float[]{-2, -19, 24.5f, 19, 23});
		BOUNDS.put("fire_wings", new float[]{-1.5f, -25, 20, 17, 18});
		BOUNDS.put("ice_wings", new float[]{-1.5f, -25, 20, 17, 18});
		BOUNDS.put("sun_wings", new float[]{-1, -21, 19.5f, 15, 18});
		BOUNDS.put("mecha", new float[]{-1, -16, 19, 13, 18.5f});
	}

	/** Ein Bild der Animation (nur im Mal-Thread): base = Farben, light = leuchtende Teile. */
	static void paintFrame(Sprite s, float t, int[] base, int[] light) {
		synchronized (LOCK) {
			if (!s.drawn) {
				cellSize = DETAIL;
				Sprite f;
				try {
					f = shape(s.id);
				} finally {
					cellSize = 0;
				}
				System.arraycopy(f.argb, 0, s.argb, 0, Math.min(s.argb.length, f.argb.length));
				System.arraycopy(f.info, 0, s.info, 0, Math.min(s.info.length, f.info.length));
				relief(s);
				s.drawn = true;
			}
			for (int j = 0, i = 0; j < s.h; j++) {
				for (int k = 0; k < s.w; k++, i++) {
					int c = s.argb[i];
					if (c >>> 24 == 0) {
						base[i] = light[i] = 0;
						continue;
					}
					int kind = s.kind(i);
					glow = s.glow(i);
					if (kind != K_STATIC) {
						c = animate(kind, c, s.u0 + (k + 0.5f) * DETAIL, s.v0 + (j + 0.5f) * DETAIL, t);
					}
					float sh = s.shade[i];
					if (sh < 1 && !glow) {
						c = c & 0xFF000000 | Math.round((c >> 16 & 255) * sh) << 16 | Math.round((c >> 8 & 255) * sh) << 8 | Math.round((c & 255) * sh);
					}
					base[i] = c;
					light[i] = glow ? c : 0;
				}
			}
		}
	}

	/** Tiefe: untere Ebenen liegen im Schatten der oberen, die Form bekommt eine weiche dunkle Kante. */
	private static void relief(Sprite s) {
		s.shade = new float[s.w * s.h];
		for (int j = 0; j < s.h; j++) {
			for (int i = 0; i < s.w; i++) {
				float k = 1;
				if (s.filled(i, j)) {
					int l = s.layer(j * s.w + i);
					for (int d = 1; d <= 7; d++) {
						if (s.filled(i, j - d) && s.layer((j - d) * s.w + i) > l) {
							k = Math.min(k, 0.62f + 0.05f * d);
							break;
						}
					}
				}
				s.shade[j * s.w + i] = k;
			}
		}
	}

	/** Pixelbild fuer einen Fluegel oder null. */
	static Sprite get(String id) {
		if (CACHE.containsKey(id)) {
			return CACHE.get(id);
		}
		Sprite s;
		synchronized (LOCK) {
			s = shape(id);
		}
		CACHE.put(id, s);
		return s;
	}

	private static Sprite shape(String id) {
		return switch (id) {
			case "angel" -> plume(0);
			case "sakura_wings" -> plume(1);
			case "dark_wings" -> plume(2);
			case "phoenix" -> plume(3);
			case "dragon" -> membrane(false);
			case "bat" -> membrane(true);
			case "butterfly" -> butterfly();
			case "blue_morpho" -> morpho();
			case "crystal" -> crystal();
			case "mecha" -> mecha();
			case "celestial_wings" -> plume(4);
			case "fairy_wings" -> fairy();
			case "soul_wings" -> soul();
			case "forest_wings" -> leaves();
			case "fire_wings" -> WingsMyth.dragon(false);
			case "ice_wings" -> WingsMyth.dragon(true);
			case "sun_wings" -> WingsMyth.sun();
			default -> null;
		};
	}

	// ---- Hilfen ----

	static float clamp01(float x) {
		return x < 0 ? 0 : x > 1 ? 1 : x;
	}

	private static float sq(float x) {
		return x * x;
	}

	static int mix(int a, int b, float f) {
		f = clamp01(f);
		int r = 0;
		for (int sh = 0; sh <= 24; sh += 8) {
			int ca = (a >>> sh) & 0xFF;
			int cb = (b >>> sh) & 0xFF;
			r |= (Math.round(ca + (cb - ca) * f) & 0xFF) << sh;
		}
		return r;
	}

	static int hsv(float h, float s, float v, int alpha) {
		h = (h - (float) Math.floor(h)) * 6f;
		int i = (int) h;
		float f = h - i;
		float p = v * (1 - s), q = v * (1 - s * f), u = v * (1 - s * (1 - f));
		float r, g, b;
		switch (i % 6) {
			case 0 -> { r = v; g = u; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = u; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = u; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		return (alpha << 24) | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
	}

	static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	private static float rnd2(int x, int y) {
		return rnd(x * 73856093 ^ y * 19349663);
	}

	private static float smooth(float x) {
		x = clamp01(x);
		return x * x * (3 - 2 * x);
	}

	static float noise(float x, float y) {
		int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
		float fx = smooth(x - x0), fy = smooth(y - y0);
		float a = rnd2(x0, y0), b = rnd2(x0 + 1, y0), c = rnd2(x0, y0 + 1), d = rnd2(x0 + 1, y0 + 1);
		float top = a + (b - a) * fx;
		return top + ((c + (d - c) * fx) - top) * fy;
	}

	static float fbm(float x, float y) {
		return noise(x, y) * 0.55f + noise(x * 2.1f, y * 2.1f) * 0.3f + noise(x * 4.3f, y * 4.3f) * 0.15f;
	}

	/** Runde Tupfen auf einem lockeren Raster. */
	private static boolean spot(float u, float v, float size, float share, float r) {
		int cu = (int) Math.floor(u / size), cv = (int) Math.floor(v / size), h = cu * 977 + cv * 131;
		return rnd(h) < share && sq(u - (cu + 0.35f + 0.3f * rnd(h + 1)) * size) + sq(v - (cv + 0.35f + 0.3f * rnd(h + 2)) * size) < r * r * (0.5f + 0.5f * rnd(h + 3));
	}

	static float segT;

	/** Abstand Punkt-Strecke; segT = Lage entlang der Strecke 0..1. */
	static float seg(float px, float py, float ax, float ay, float bx, float by) {
		float dx = bx - ax, dy = by - ay;
		float l2 = dx * dx + dy * dy;
		float t = l2 == 0 ? 0 : clamp01(((px - ax) * dx + (py - ay) * dy) / l2);
		segT = t;
		float qx = ax + dx * t - px, qy = ay + dy * t - py;
		return (float) Math.sqrt(qx * qx + qy * qy);
	}

	static boolean inPoly(float x, float y, float[] p) {
		boolean in = false;
		for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
			float xi = p[i], yi = p[i + 1], xj = p[j], yj = p[j + 1];
			if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
				in = !in;
			}
		}
		return in;
	}

	static float bz(float a, float b, float c, float s) {
		float r = 1 - s;
		return r * r * a + 2 * r * s * b + s * s * c;
	}

	static float curveS;

	/** Abstand zu einer quadratischen Bezier-Kurve {x0,y0,x1,y1,x2,y2}; curveS = Lage 0..1. */
	static float curve(float[] c, float u, float v) {
		float best = 1e9f;
		int n = 24;
		float px = c[0], py = c[1];
		for (int i = 1; i <= n; i++) {
			float s = i / (float) n;
			float x = bz(c[0], c[2], c[4], s), y = bz(c[1], c[3], c[5], s);
			float d = seg(u, v, px, py, x, y);
			if (d < best) {
				best = d;
				curveS = (i - 1 + segT) / n;
			}
			px = x;
			py = y;
		}
		return best;
	}

	private static float sample(float[] prof, float f) {
		float x = clamp01(f) * (prof.length - 1);
		int i = Math.min(prof.length - 2, (int) x);
		return prof[i] + (prof[i + 1] - prof[i]) * (x - i);
	}

	// ---- Federn ----

	private static float hitT, hitD, hitSide;

	/** Eine Reihe Federn, die entlang eines Bogens ansetzen und auffaechern. */
	private static final class Row {
		final int n;
		final float[] ax, ay, dx, dy, len;
		final float wid;

		Row(float[] arc, int n, float s0, float s1, float a0, float a1, float[] lens, float wid, float drop) {
			this.n = n;
			this.wid = wid;
			ax = new float[n];
			ay = new float[n];
			dx = new float[n];
			dy = new float[n];
			len = new float[n];
			for (int k = 0; k < n; k++) {
				float f = n == 1 ? 0 : k / (n - 1f);
				float s = s0 + (s1 - s0) * f;
				ax[k] = bz(arc[0], arc[2], arc[4], s);
				ay[k] = bz(arc[1], arc[3], arc[5], s) + drop;
				double a = Math.toRadians(a0 + (a1 - a0) * f); // 0 = nach unten, positiv = nach aussen
				dx[k] = (float) Math.sin(a);
				dy[k] = (float) Math.cos(a);
				len[k] = sample(lens, f);
			}
		}

		/**
		 * Index der obersten Feder an (u, v) oder -1. sharp = wie spitz das Ende ist, wave = Wellen im Kiel,
		 * tatter = ausgefranste Kanten (0 = glatt).
		 */
		int hit(float u, float v, float sharp, float wave, float tatter, float widScale) {
			for (int k = 0; k < n; k++) {
				float ru = u - ax[k], rv = v - ay[k];
				float along = ru * dx[k] + rv * dy[k];
				float across = ru * dy[k] - rv * dx[k];
				float l = len[k];
				if (along < -wid * 2 || along > l + wid * 2) {
					continue;
				}
				if (wave != 0) {
					across += wave * (float) Math.sin(along * 0.75f + k * 1.7f) * clamp01(along / l + 0.2f);
				}
				float tc = clamp01(along / l);
				float r = wid * widScale * (tc < 0.5f ? 0.8f + 0.2f * tc / 0.5f : 1 - (tc - 0.5f) / 0.5f * sharp);
				float d = (float) Math.sqrt(sq(along - tc * l) + across * across);
				if (d > r) {
					continue;
				}
				if (tatter > 0 && tc > 0.45f && d / r > 0.3f && rnd(k * 31 + (int) (tc * 15) * 7 + (across > 0 ? 1 : 0)) < tatter) {
					continue;
				}
				hitT = tc;
				hitD = r <= 0 ? 1 : d / r;
				hitSide = r <= 0 ? 0 : across / r;
				return k;
			}
			return -1;
		}
	}

	/**
	 * Federfluegel mit Armknochen, zwei Reihen Deckfedern und langen Schwungfedern.
	 * style: 0 Engel, 1 Sakura, 2 Dark (zerfetzt, spitz), 3 Phoenix (Flammenfedern).
	 */
	private static Sprite plume(int style) {
		float[] arc = switch (style) {
			case 2 -> new float[]{0.5f, -0.5f, 3.5f, -14.5f, 15.5f, -10f};
			case 3, 4 -> new float[]{0.5f, -0.5f, 2.5f, -13.5f, 15f, -12f};
			default -> new float[]{0.5f, -0.5f, 2.5f, -12.5f, 14f, -11f};
		};
		float sharp = style == 2 ? 0.95f : style == 3 ? 0.9f : 0.55f;
		float tatter = style == 2 ? 0.45f : 0;
		float wave = style == 3 ? 0.55f : 0;
		Row small = new Row(arc, 11, 0.06f, 0.97f, 8, 74, new float[]{2.6f, 3f, 3f, 2.6f}, 1.45f, 0.2f);
		Row cov = new Row(arc, 10, 0.08f, 0.97f, 4, 76, new float[]{5.5f, 6.5f, 6.5f, 5.5f, 4f}, 1.75f, 0.6f);
		float[] flLen = style == 3 || style == 4 ? new float[]{16, 17.5f, 18, 17, 15, 12, 9}
				: style == 2 ? new float[]{14, 16, 17, 16.5f, 14.5f, 11.5f, 8}
				: new float[]{14, 15.5f, 16, 15, 13, 10.5f, 7.5f};
		Row fl = new Row(arc, 12, 0.07f, 1f, -6, 80, flLen, style == 3 ? 1.45f : 1.8f, 0.9f);
		// Phoenix: Flammensaum um die Federn (flackert spaeter durch Transparenz)
		Row halo = style == 3 ? new Row(arc, 12, 0.07f, 1f, -6, 80, new float[]{19, 21, 21.5f, 20, 18, 14.5f, 11}, 1.9f, 0.9f) : null;
		// Sakura: Blueten auf den Deckfedern
		float[][] blossoms = {{3.2f, -6.5f}, {6.8f, -8.6f}, {10.6f, -8.4f}, {5.2f, -4.2f}, {9f, -5.6f}, {13.4f, -7.2f}};
		return paint(-1.5f, -16f, 25f, 19f, 0.5f, (u, v) -> {
			// Armknochen (oberer Rand)
			float d = curve(arc, u, v);
			float s = curveS;
			float thick = 1.15f - 0.45f * s;
			if (style == 2 && d < 2.6f && v < bz(arc[1], arc[3], arc[5], s)) {
				// Dornen oben auf dem Arm
				for (float sp : new float[]{0.18f, 0.42f, 0.66f, 0.9f}) {
					float bx = bz(arc[0], arc[2], arc[4], sp), by = bz(arc[1], arc[3], arc[5], sp);
					float dd = seg(u, v, bx, by, bx + 0.8f, by - 2.4f);
					if (dd < 0.55f - segT * 0.45f) {
						return px(segT > 0.7f ? 0xFF6A2ACF : 0xFF120E18, 2, segT > 0.7f, segT > 0.7f ? K_TIP : K_STATIC);
					}
				}
			}
			if (d < thick) {
				int c = switch (style) {
					case 1 -> d < thick * 0.4f ? 0xFFFFF4F8 : 0xFFF3C6D7;
					case 2 -> d < thick * 0.4f ? 0xFF2A2236 : 0xFF100C16;
					case 3 -> 0;
					case 4 -> d < thick * 0.4f ? 0xFFFFFFFF : 0xFFC6D2FF;
					default -> d < thick * 0.4f ? 0xFFFFFFFF : 0xFFDCE3EE;
				};
				if (style == 3) {
					return param(0xFF, 0.95f, 2, true, K_FIRE);
				}
				return px(c, 2, false, K_STATIC);
			}
			// Sakura-Blueten
			if (style == 1) {
				for (int b = 0; b < blossoms.length; b++) {
					float bu = blossoms[b][0], bv = blossoms[b][1];
					float r = (float) Math.sqrt(sq(u - bu) + sq(v - bv));
					if (r < 1.5f) {
						double ang = Math.atan2(v - bv, u - bu) + b;
						float lobe = 0.9f + 0.6f * (float) Math.cos(ang * 5);
						if (r < 0.45f) {
							return px(0xFFFFD35C, 2, false, K_BLOSSOM);
						}
						if (r < lobe) {
							return px(r > lobe - 0.4f ? 0xFFF28AB4 : 0xFFFFF0F6, 2, false, K_BLOSSOM);
						}
					}
				}
			}
			int k = small.hit(u, v, 0.5f, 0, 0, 1);
			if (k >= 0) {
				return feather(style, 1, k, hitT, hitD, hitSide);
			}
			k = cov.hit(u, v, style == 2 ? 0.8f : 0.5f, 0, tatter * 0.5f, 1);
			if (k >= 0) {
				return feather(style, 1, k, hitT, hitD, hitSide);
			}
			k = fl.hit(u, v, sharp, wave, tatter, 1);
			if (k >= 0) {
				return feather(style, 0, k, hitT, hitD, hitSide);
			}
			if (halo != null && halo.hit(u, v, 0.95f, 0.9f, 0, 1) >= 0) {
				return param(0xFF, 0.32f - hitT * 0.18f, 0, true, K_FIRE);
			}
			return 0;
		});
	}

	/** Farbe einer Feder. row 0 = Schwungfeder, 1 = Deckfeder. */
	private static long feather(int style, int row, int k, float t, float d, float side) {
		boolean edge = d > (cellSize > 0 ? 0.87f : 0.78f);
		boolean shaft = Math.abs(side) < (cellSize > 0 ? 0.08f : 0.16f) && t > 0.04f && t < 0.88f && row == 0;
		float barb = cellSize > 0 ? 0.075f * (float) Math.pow(0.5f + 0.5f * Math.sin((t * (row == 0 ? 15 : 7) - Math.abs(side) * 1.1f) * Math.PI * 2), 3) : 0;
		float shade = Math.max(0, -side) * 0.22f + (k % 2) * 0.05f + barb;
		int layer = row == 0 ? 0 : 1;
		switch (style) {
			case 1 -> { // Sakura
				if (edge) {
					return px(row == 0 ? 0xFFC9507C : 0xFFE08AA9, layer, false, K_STATIC);
				}
				int c = row == 0 ? mix(0xFFFFE1EB, 0xFFEA6D96, t * 0.95f) : mix(0xFFFFF3F7, 0xFFFFC3D6, t);
				c = mix(c, 0xFFB8476E, shade);
				if (shaft) {
					c = mix(c, 0xFFFFFFFF, 0.45f);
				}
				return px(c, layer, false, row == 0 ? K_SHEEN : K_STATIC);
			}
			case 2 -> { // Dark
				if (row == 0 && t > 0.84f) {
					return param(0xFF, t, layer, true, K_TIP);
				}
				if (edge) {
					return row == 0 && t > 0.45f ? param(0xFF, t, layer, true, K_TIP) : px(0xFF07060A, layer, false, K_STATIC);
				}
				int c = row == 0 ? mix(0xFF1E1829, 0xFF342750, t) : mix(0xFF19141F, 0xFF261D33, t);
				c = mix(c, 0xFF050407, shade * 1.5f);
				if (shaft) {
					c = 0xFF3E2E5C;
				}
				return px(c, layer, false, K_STATIC);
			}
			case 3 -> { // Phoenix: Hitze nimmt zur Spitze ab
				float heat = 1f - t * 0.62f - d * 0.18f + (row == 1 ? 0.12f : 0);
				if (shaft) {
					heat = Math.min(1, heat + 0.2f);
				}
				return param(0xFF, heat, layer, true, K_FIRE);
			}
			case 4 -> { // Celestial: Nachthimmel mit funkelnden Sternen, leuchtender Saum
				if (edge) {
					return px(row == 0 ? 0xFF9FB4FF : 0xFFC4D0FF, layer, true, K_STATIC);
				}
				int c = row == 0 ? mix(0xFF0B1033, 0xFF4B2FA0, t * 0.95f) : mix(0xFF101A48, 0xFF2D3F9A, t);
				c = mix(c, 0xFF04050F, shade * 1.3f);
				if (shaft) {
					c = mix(c, 0xFFB8C6FF, 0.35f);
				}
				return px(c, layer, false, K_STARRY);
			}
			default -> { // Engel
				if (edge) {
					return px(row == 0 ? 0xFFAAB5CB : 0xFFC0CADB, layer, false, K_STATIC);
				}
				int c = row == 0 ? mix(0xFFFFFFFF, 0xFFD5DEEE, t * 0.95f) : mix(0xFFFFFFFF, 0xFFEEF2F9, t);
				c = mix(c, 0xFF8E9BB6, shade);
				if (shaft) {
					c = 0xFFF4F7FC;
				}
				return px(c, layer, false, row == 0 ? K_SHEEN : K_STATIC);
			}
		}
	}

	// ---- Feen-Fluegel: zwei schmale, durchsichtige Fluegelpaare mit Adern, schillern in allen Farben ----

	private static Sprite fairy() {
		return paint(-1f, -17f, 17.5f, 14f, 0.5f, (u, v) -> {
			float up = ell(u, v, 7.2f, -8.4f, 8.6f, 2.5f, -40);
			float lo = ell(u, v, 5.4f, 4.6f, 6.4f, 1.9f, 32);
			float e = Math.min(up, lo);
			if (e > 1) {
				return 0;
			}
			boolean upper = up <= lo;
			if (e > 0.78f) {
				return px(0xF0F4FAFF, 1, true, K_STATIC); // heller Rand
			}
			// Adern: Mittelader + feines Netz
			double ang = upper ? Math.toRadians(-40) : Math.toRadians(32);
			float cx = upper ? 7.2f : 5.4f, cy = upper ? -8.4f : 4.6f;
			float along = (float) ((u - cx) * Math.cos(ang) + (v - cy) * Math.sin(ang));
			float across = (float) (-(u - cx) * Math.sin(ang) + (v - cy) * Math.cos(ang));
			if (Math.abs(across) < 0.28f || Math.abs((along * 0.9f + across * 2.2f) % 2.4f) < 0.22f) {
				return px(0xC8E8F4FF, 1, false, K_STATIC);
			}
			return param(0x78, e, 0, false, K_IRIDESCENT);
		});
	}

	// ---- Hautfluegel (Drache, Fledermaus) ----

	private static Sprite membrane(boolean bat) {
		float[] wrist = bat ? new float[]{5f, -8.5f} : new float[]{7f, -11f};
		float[][] tips = bat
				? new float[][]{{13.5f, -8f}, {14.5f, -0.5f}, {10.5f, 6f}, {4.5f, 8.5f}}
				: new float[][]{{19f, -10.5f}, {20f, -1.5f}, {15f, 7f}, {7.5f, 11.5f}};
		float[] end = bat ? new float[]{0f, 7f} : new float[]{0f, 9.5f};
		float[] poly = {0, -1, wrist[0], wrist[1], tips[0][0], tips[0][1], tips[1][0], tips[1][1], tips[2][0], tips[2][1],
				tips[3][0], tips[3][1], end[0], end[1]};
		// Boegen zwischen den Fingerspitzen (die Haut haengt dazwischen durch)
		float[][] edge = {tips[0], tips[1], tips[2], tips[3], end};
		float depth = bat ? 0.72f : 0.62f;
		float[][] arcs = new float[4][3];
		for (int i = 0; i < 4; i++) {
			float ax = edge[i][0], ay = edge[i][1], bx = edge[i + 1][0], by = edge[i + 1][1];
			float mx = (ax + bx) / 2, my = (ay + by) / 2;
			float ex = bx - ax, ey = by - ay;
			float l = (float) Math.sqrt(ex * ex + ey * ey);
			float nx = ey / l, ny = -ex / l;
			if (nx * (mx - wrist[0]) + ny * (my - wrist[1]) < 0) {
				nx = -nx;
				ny = -ny;
			}
			float r = l * depth;
			float off = (float) Math.sqrt(Math.max(0, r * r - l * l / 4)) + l * (bat ? 0.12f : 0.1f);
			arcs[i] = new float[]{mx + nx * off, my + ny * off, r};
		}
		int bone = bat ? 0xFF16121C : 0xFF2B1B2E, boneHi = bat ? 0xFF2E2638 : 0xFF4A3346;
		int skinIn = bat ? 0xE8392C4A : 0xE8B02A40, skinOut = bat ? 0xE8141018 : 0xE8560E1E;
		int claw = bat ? 0xFFB9A9C9 : 0xFFE8DCC8;
		return paint(-1f, -14f, 21.5f, 13f, 0.5f, (u, v) -> {
			// Kralle am Handgelenk
			float cd = seg(u, v, wrist[0], wrist[1], wrist[0] - 0.9f, wrist[1] - 2.2f);
			if (cd < 0.55f - segT * 0.4f) {
				return px(claw, 2, false, K_STATIC);
			}
			// Oberarm + Finger
			float d = seg(u, v, 0, -0.5f, wrist[0], wrist[1]);
			if (d < (bat ? 0.8f : 1.05f)) {
				return px(d < 0.35f ? boneHi : bone, 2, false, K_STATIC);
			}
			for (float[] tip : tips) {
				d = seg(u, v, wrist[0], wrist[1], tip[0], tip[1]);
				if (d < 0.6f - segT * 0.3f) {
					if (segT > 0.94f) {
						return px(claw, 2, false, K_STATIC);
					}
					return px(d < 0.2f ? boneHi : bone, 2, false, K_STATIC);
				}
			}
			if (!inPoly(u, v, poly)) {
				return 0;
			}
			for (float[] a : arcs) {
				float r = (float) Math.sqrt(sq(u - a[0]) + sq(v - a[1]));
				if (r < a[2]) {
					return 0;
				}
				if (r < a[2] + 0.5f) { // dunkler Saum
					return px(bat ? 0xF00A080D : 0xF0300810, 1, false, K_STATIC);
				}
			}
			// Adern vom Handgelenk in die Haut
			float dist = (float) Math.sqrt(sq(u - wrist[0]) + sq(v - wrist[1]));
			for (int i = 0; i < 4; i++) {
				float[] a = edge[i], b = edge[i + 1];
				float vx = (a[0] + b[0]) / 2, vy = (a[1] + b[1]) / 2;
				float vd = seg(u, v, wrist[0], wrist[1], wrist[0] + (vx - wrist[0]) * 0.8f, wrist[1] + (vy - wrist[1]) * 0.8f);
				if (vd < 0.22f && segT > 0.12f) {
					return px(bat ? 0xE8221A2C : 0xE8701526, 1, false, K_STATIC);
				}
			}
			int c = mix(skinIn, skinOut, dist / (bat ? 13f : 18f));
			return px(c, 1, false, bat ? K_STATIC : K_EMBER);
		});
	}

	// ---- Knochen mit Seelenfeuer ----

	/** Skelettfluegel: Arm und fuenf Finger aus Knochen, dazwischen brennt blaues Feuer statt Haut. */
	private static Sprite soul() {
		float[] elbow = {3.4f, -7.5f}, wrist = {8.6f, -13.2f};
		float[][] tips = {{20.5f, -15.5f}, {22f, -5.5f}, {18.5f, 4.5f}, {11.8f, 11.5f}, {4.6f, 13.5f}};
		float[][] knee = {{15f, -16.6f}, {16.6f, -10.4f}, {14.9f, -3.2f}, {10.8f, 2.4f}, {5.6f, 3.4f}};
		float[] poly = {0, -1, elbow[0], elbow[1], wrist[0], wrist[1], knee[0][0], knee[0][1], tips[0][0], tips[0][1], tips[1][0], tips[1][1], tips[2][0], tips[2][1], tips[3][0], tips[3][1], tips[4][0], tips[4][1], 0, 8};
		float[][] edge = {tips[0], tips[1], tips[2], tips[3], tips[4], {0, 8}};
		int lit = 0xFFF1EBD8, bone = 0xFFD6CDB2, dark = 0xFF6E664F;
		return paint(-1.5f, -19, 24, 17, 0.5f, (u, v) -> {
			// Dornen auf dem Arm
			float[][] thorn = {{1.8f, -4.6f, -0.7f, -6.9f}, {5.6f, -10.2f, 3.8f, -13.3f}, {wrist[0], wrist[1], 7.9f, -18.4f}};
			for (float[] h : thorn) {
				float d = seg(u, v, h[0], h[1], h[2], h[3]), r = 0.95f * (1 - segT * 0.92f);
				if (d < r) {
					return px(segT > 0.8f ? 0xFFBDF6FF : d > r - 0.25f ? dark : mix(bone, lit, segT), 3, segT > 0.8f, K_STATIC);
				}
			}
			// Arm aus zwei Knochen, an den Gelenken dicker
			for (int k = 0; k < 2; k++) {
				float[] a = k == 0 ? new float[]{0, 0} : elbow, b = k == 0 ? elbow : wrist;
				float d = seg(u, v, a[0], a[1], b[0], b[1]), m = 2 * Math.abs(segT - 0.5f), r = 0.72f + 0.75f * m * m * m;
				if (d < r) {
					return px(d > r - 0.28f ? dark : d < r * 0.45f ? lit : bone, 3, false, K_STATIC);
				}
			}
			for (int i = 0; i < 5; i++) {
				for (int k = 0; k < 2; k++) {
					float[] a = k == 0 ? wrist : knee[i], b = k == 0 ? knee[i] : tips[i];
					float d = seg(u, v, a[0], a[1], b[0], b[1]), m = 2 * Math.abs(segT - 0.5f), r = k == 0 ? 0.44f + 0.4f * m * m * m : (0.5f + 0.3f * (1 - segT) * (1 - segT)) * (1 - 0.75f * segT);
					if (d < r) {
						return px(k == 1 && segT > 0.86f ? 0xFFBDF6FF : d > r - 0.22f ? dark : d < r * 0.4f ? lit : bone, 2, k == 1 && segT > 0.86f, K_STATIC);
					}
				}
			}
			if (!inPoly(u, v, poly)) {
				return 0;
			}
			// Feuer: am Knochen hell, zum zerfransten Rand hin duenner
			float rim = 99, near = 99;
			for (int i = 0; i < 5; i++) {
				float d = seg(u, v, edge[i][0], edge[i][1], edge[i + 1][0], edge[i + 1][1]), sag = (float) Math.sin(segT * Math.PI) * (i == 0 ? 2.4f : 3.2f);
				rim = Math.min(rim, d - sag);
				near = Math.min(near, Math.min(seg(u, v, wrist[0], wrist[1], knee[i][0], knee[i][1]), seg(u, v, knee[i][0], knee[i][1], tips[i][0], tips[i][1])));
			}
			rim += (fbm(u * 0.9f + 30, v * 0.9f) - 0.5f) * 3.4f;
			if (rim < 0) {
				return 0;
			}
			float heat = clamp01(0.95f - near * 0.17f) * clamp01(0.35f + rim * 0.22f);
			return param(0xF0, heat, 1, false, K_SOUL);
		});
	}

	/** Blaues Feuer: 0 = tiefes Blau, 1 = fast weiss. */
	private static int soulFire(float h) {
		h = clamp01(h);
		if (h < 0.35f) {
			return mix(0xFF06202F, 0xFF0B5E86, h / 0.35f);
		}
		if (h < 0.7f) {
			return mix(0xFF0B5E86, 0xFF35D6EE, (h - 0.35f) / 0.35f);
		}
		return mix(0xFF35D6EE, 0xFFDCFFFF, (h - 0.7f) / 0.3f);
	}

	// ---- Blaetter ----

	/** Blattfluegel: drei Lagen grosser Blaetter an einem Ast, goldene Adern, Blueten am Ansatz. */
	private static Sprite leaves() {
		float[][] l = new float[21][]; // x, y, Winkel (0 = unten, + = aussen), Laenge, halbe Breite, Lage, Farbton
		int n = 0;
		float[] arc = {0.3f, -0.5f, 3f, -14f, 14.5f, -12.5f};
		for (int k = 0; k < 8; k++) {
			float f = k / 7f, s = 0.14f + 0.86f * f;
			l[n++] = new float[]{bz(arc[0], arc[2], arc[4], s), bz(arc[1], arc[3], arc[5], s), 8 + 104 * f, 13.5f + 4f * (float) Math.sin(f * 2.6f) - 4.5f * f * f, 3.3f, 0, rnd(k + 3)};
		}
		for (int k = 0; k < 7; k++) {
			float f = k / 6f, s = 0.12f + 0.8f * f;
			l[n++] = new float[]{bz(arc[0], arc[2], arc[4], s), bz(arc[1], arc[3], arc[5], s) - 0.3f, 14 + 96 * f, 9.4f - 1.8f * f, 2.8f, 1, rnd(k + 33)};
		}
		for (int k = 0; k < 6; k++) {
			float f = k / 5f, s = 0.1f + 0.74f * f;
			l[n++] = new float[]{bz(arc[0], arc[2], arc[4], s), bz(arc[1], arc[3], arc[5], s) - 0.6f, 20 + 92 * f, 5.6f - 0.9f * f, 2.1f, 2, rnd(k + 63)};
		}
		float[] bloom = {1.6f, -4.6f, 1.55f, 3.9f, -8.9f, 1.3f, 8.1f, -12f, 1.1f};
		return paint(-2, -19, 24.5f, 19, 0.5f, (u, v) -> {
			for (int q = 0; q < 3; q++) {
				float x = u - bloom[q * 3], y = v - bloom[q * 3 + 1], r = bloom[q * 3 + 2], d = (float) Math.sqrt(x * x + y * y), a = (float) Math.atan2(y, x);
				if (d < r * 0.34f) {
					return px(0xFFFFD65C, 3, false, K_STATIC);
				}
				float petal = r * (0.66f + 0.34f * Math.abs((float) Math.cos(a * 2.5f + q)));
				if (d < petal) {
					return px(mix(0xFFF58FB2, 0xFFFFEAF2, clamp01(d / petal * 1.2f - 0.1f)), 3, false, K_BLOSSOM);
				}
			}
			for (int k = 0; k <= 24; k++) { // Ast
				float s = k / 24f, x = u - bz(arc[0], arc[2], arc[4], s), y = v - bz(arc[1], arc[3], arc[5], s), r = 1.05f - 0.6f * s, d = (float) Math.sqrt(x * x + y * y);
				if (d < r) {
					return px(y < -r * 0.25f ? 0xFF9A6F45 : y > r * 0.4f ? 0xFF3D291B : 0xFF6B4A2E, 3, false, K_STATIC);
				}
			}
			for (int i = l.length - 1; i >= 0; i--) {
				float[] b = l[i];
				double a = Math.toRadians(b[2]);
				float dx = (float) Math.sin(a), dy = (float) Math.cos(a), rx = u - b[0], ry = v - b[1], along = (rx * dx + ry * dy) / b[3], across = rx * dy - ry * dx;
				if (along < 0 || along > 1) {
					continue;
				}
				across += 0.9f * b[4] * 0.35f * (float) Math.sin(along * 3.1f); // leicht geschwungen
				float side = Math.abs(across), wide = b[4] * (float) Math.sin(Math.PI * Math.pow(along, 0.72)) * (1 - 0.1f * ((along * 7) % 1f)); // gezackter Rand
				if (side > wide) {
					continue;
				}
				int lay = (int) b[5], deep = lay == 0 ? 0xFF1E4A2A : lay == 1 ? 0xFF2F6E33 : 0xFF4C933B, high = lay == 0 ? 0xFF3F8A3C : lay == 1 ? 0xFF68B044 : 0xFFA6DB5E;
				if (side < 0.17f * (1.25f - along * 0.7f)) {
					return px(0xFFE9C65A, lay, false, K_GOLD);
				}
				if (wide - side < 0.2f) {
					return px(mix(deep, 0xFF0F2A18, 0.55f), lay, false, K_STATIC);
				}
				float vein = (along * b[3] - side * 0.85f) * 0.62f;
				int c = mix(mix(deep, high, clamp01(0.2f + along * 0.55f + b[6] * 0.3f)), across > 0 ? high : deep, 0.28f);
				if (vein - (float) Math.floor(vein) < 0.16f) {
					c = mix(c, 0xFFD8EE8C, 0.42f);
				}
				return px(c, lay, false, K_SHEEN);
			}
			return 0;
		});
	}

	// ---- Schmetterlinge ----

	private static float ell(float u, float v, float cx, float cy, float a, float b, float rotDeg) {
		double r = Math.toRadians(rotDeg);
		float c = (float) Math.cos(r), s = (float) Math.sin(r);
		float x = (u - cx) * c + (v - cy) * s;
		float y = -(u - cx) * s + (v - cy) * c;
		return sq(x / a) + sq(y / b);
	}

	/** Abstand zu einer Spirale um (cx, cy): Radius waechst von r0 um k je Umdrehung, bis zum Winkel max. */
	private static float spiral(float u, float v, float cx, float cy, float r0, float k, float max, float rot) {
		float r = (float) Math.sqrt(sq(u - cx) + sq(v - cy));
		float th = (float) Math.atan2(v - cy, u - cx) - rot;
		th = (float) ((th % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI));
		float best = 1e9f;
		for (int n = 0; n < 3; n++) {
			float a = th + n * (float) (2 * Math.PI);
			if (a > max) {
				break;
			}
			best = Math.min(best, Math.abs(r - (r0 + k * a / (float) (2 * Math.PI))));
		}
		return best;
	}

	/** Verzierter Schmetterling: Schnoerkel oben, Schwanz unten, Farbverlauf und Goldrand. */
	private static Sprite butterfly() {
		return paint(-1f, -14f, 18f, 15f, 0.5f, (u, v) -> {
			// Schnoerkel an der oberen Spitze und am Schwanz
			if (spiral(u, v, 13.3f, -10.3f, 0.4f, 1.25f, 12f, 2.6f) < 0.42f && sq(u - 13.3f) + sq(v + 10.3f) < 9.5f) {
				return param(0xFF, 0.5f, 2, true, K_GOLD);
			}
			if (spiral(u, v, 9.6f, 12.4f, 0.3f, 0.9f, 9f, -0.8f) < 0.35f && sq(u - 9.6f) + sq(v - 12.4f) < 4.2f) {
				return param(0xFF, 0.5f, 2, true, K_GOLD);
			}
			float up = ell(u, v, 7f, -4.6f, 7.4f, 5.1f, -30);
			float lo = ell(u, v, 4.6f, 4.3f, 5.2f, 3.9f, 38);
			float tail = seg(u, v, 6.2f, 7.4f, 9f, 11.6f);
			boolean inTail = tail < 1.15f - segT * 0.6f;
			if (up > 1 && lo > 1 && !inTail) {
				return 0;
			}
			float e = Math.min(up, lo);
			if (inTail && e > 1) {
				return px(tail > 0.75f - segT * 0.4f ? 0xF0141420 : 0xF0E0B040, 1, false, K_STATIC);
			}
			if (e > 0.88f) {
				return px(0xF0141420, 0, false, K_STATIC);
			}
			if (e > 0.7f && e < 0.79f) {
				return param(0xFF, e, 1, true, K_GOLD);
			}
			if (e >= 0.79f && (cellSize > 0 ? spot(u, v, 1.05f, 0.5f, 0.27f) : rnd((int) (u * 2) * 131 + (int) (v * 2) * 7) > 0.78f)) {
				return px(0xF0FFFFFF, 1, false, K_STATIC);
			}
			// Adern vom Koerper aus
			double ang = Math.atan2(v, u + 0.5f);
			if (Math.abs(Math.sin(ang * 6)) < 0.07f && e > 0.12f && e < 0.7f) {
				return px(0xE0202848, 0, false, K_STATIC);
			}
			return param(0xEE, e * 0.8f + (up <= 1 ? 0 : 0.2f), 0, false, K_HUE);
		});
	}

	/** Blue Morpho: schillerndes Blau, schwarzer Rand mit weissen Punkten, Adern, kleiner Schwanz. */
	private static Sprite morpho() {
		return paint(-1f, -10f, 14.5f, 13f, 0.5f, (u, v) -> {
			float up = sq((u - 6.8f) / 6.8f) + sq((v + 3) / 6.3f);
			float lo = sq((u - 4.8f) / 4.8f) + sq((v - 4.6f) / 4.6f);
			float tail = seg(u, v, 6f, 7.6f, 7.3f, 11.4f);
			if (up > 1f && lo > 1f) {
				if (tail < 0.9f - segT * 0.5f) {
					return px(0xF0101626, 1, false, K_STATIC);
				}
				return 0;
			}
			if (u < 1 && v > -2.5f && v < 6.5f) {
				return px(0xFF101626, 2, false, K_STATIC); // Koerper
			}
			float e = up <= 1f ? up : lo;
			double ang = Math.atan2(v, u);
			if (e > 0.8f) {
				if ((cellSize > 0 ? spot(u, v, 0.95f, 0.62f, 0.25f) : rnd((int) (u * 4) * 31 + (int) (v * 4)) > 0.82f) && e < 0.95f) {
					return px(0xF0F4F8FF, 0, false, K_STATIC);
				}
				return px(0xF0101626, 0, false, K_STATIC);
			}
			if (Math.abs(Math.sin(ang * 7)) < 0.09f && e > 0.15f) {
				return px(0xF0102040, 0, false, K_STATIC);
			}
			return param(0xF0, e, 0, false, K_SHIMMER);
		});
	}

	// ---- Kristall und Metall ----

	private static final float[][] SHARDS = {
			// Ansatz u, v, Winkel (0 = nach unten, 90 = nach aussen, >90 nach oben), Laenge, halbe Breite
			{0.8f, 1.5f, 18, 9, 1.5f}, {1.2f, 0.5f, 42, 12.5f, 1.9f}, {1.4f, -0.5f, 68, 15.5f, 2.2f},
			{1.2f, -1.5f, 94, 16.5f, 2.3f}, {1f, -2.5f, 118, 14f, 2.1f}, {0.8f, -3.2f, 142, 10f, 1.7f},
			{0.6f, 2.5f, -4, 6.5f, 1.2f}};

	private static Sprite crystal() {
		return paint(-1f, -16f, 19f, 13f, 0.5f, (u, v) -> {
			for (int k = 0; k < SHARDS.length; k++) {
				float[] s = SHARDS[k];
				double a = Math.toRadians(s[2]);
				float dx = (float) Math.sin(a), dy = (float) Math.cos(a);
				float ru = u - s[0], rv = v - s[1];
				float along = ru * dx + rv * dy, across = ru * dy - rv * dx;
				float l = s[3], w = s[4];
				if (along < 0 || along > l) {
					continue;
				}
				float waist = 0.28f * l;
				float half = along < waist ? w * along / waist : w * (l - along) / (l - waist);
				if (Math.abs(across) > half) {
					continue;
				}
				float hue = 0.64f + k * 0.022f;
				boolean rim = half - Math.abs(across) < 0.45f;
				boolean ridge = Math.abs(across) < 0.22f;
				int layer = k % 2;
				if (rim || ridge) {
					return px(hsv(hue, 0.35f, 1f, 0xF0), layer, true, K_SPARKLE);
				}
				float face = across > 0 ? 0.95f : 0.68f;
				// Facetten: zweite Kante quer durch den Splitter
				if (along > waist && Math.abs(along - waist - Math.abs(across) * 1.4f) < 0.25f) {
					return px(hsv(hue, 0.35f, 1f, 0xE0), layer, true, K_SPARKLE);
				}
				return px(hsv(hue, 0.82f - (along / l) * 0.25f, face * 0.85f, 0xD0), layer, true, K_SPARKLE);
			}
			return 0;
		});
	}

	private static final float[][] BLADES = {
			// Ansatz u, v, Winkel, Laenge, Breite am Ansatz
			{2f, -5.5f, 128, 13f, 1.6f}, {2.2f, -3f, 104, 16f, 1.8f}, {2.2f, -0.5f, 82, 16.5f, 1.8f},
			{2.2f, 2f, 62, 14f, 1.7f}, {2f, 4.5f, 40, 10.5f, 1.5f}};

	private static Sprite mecha() {
		return paint(-1f, -16f, 19f, 13f, 0.5f, (u, v) -> {
			// Gelenk-Platte am Ruecken mit Lampe
			if (u >= -0.5f && u <= 3.5f && v >= -7.5f && v <= 7f) {
				boolean edgeP = u < 0 || u > 3 || v < -7 || v > 6.5f;
				if (sq(u - 1.5f) + sq(v + 5.6f) < 0.8f) {
					return px(0xFFFF4A4A, 2, true, K_STATIC);
				}
				if (Math.abs(u - 1.5f) < 0.3f && v > -4 && v < 5.5f) {
					return param(0xFF, 0.5f, 2, true, K_PULSE);
				}
				return px(edgeP ? 0xFF16191F : (((int) Math.floor(v / 3)) % 2 == 0 ? 0xFF2E333D : 0xFF353B47), 2, false, K_STATIC);
			}
			for (int k = 0; k < BLADES.length; k++) {
				float[] b = BLADES[k];
				double a = Math.toRadians(b[2]);
				float dx = (float) Math.sin(a), dy = (float) Math.cos(a);
				float ru = u - b[0], rv = v - b[1];
				float along = ru * dx + rv * dy, across = ru * dy - rv * dx;
				float l = b[3];
				// schraeg abgeschnittene Spitze
				if (along < 0 || along > l - across * 0.9f) {
					continue;
				}
				float half = b[4] * (1 - 0.35f * along / l);
				if (Math.abs(across) > half) {
					continue;
				}
				int layer = k % 2;
				boolean edge = half - Math.abs(across) < 0.4f || along > l - across * 0.9f - 0.45f;
				if (edge) {
					return px(0xFF1C2028, layer, false, K_STATIC);
				}
				if (Math.abs(across) < 0.3f && along > 1.2f && along < l - 2f) {
					return param(0xFF, along / l, layer, true, K_PULSE);
				}
				if (along % 4f < 0.45f && along > 1) {
					return px(0xFF3A404C, layer, false, K_STATIC); // Plattenfuge
				}
				int metal = across > 0 ? 0xFF7A8496 : 0xFF5A6273;
				return px(mix(metal, 0xFF454C59, along / l * 0.6f), layer, false, K_STATIC);
			}
			return 0;
		});
	}

	// ---- Animation ----

	private static int fire(float h) {
		h = clamp01(h);
		if (h < 0.3f) {
			return mix(0xFF5A0A06, 0xFFD5260E, h / 0.3f);
		}
		if (h < 0.6f) {
			return mix(0xFFD5260E, 0xFFFF8A1A, (h - 0.3f) / 0.3f);
		}
		if (h < 0.85f) {
			return mix(0xFFFF8A1A, 0xFFFFD84A, (h - 0.6f) / 0.25f);
		}
		return mix(0xFFFFD84A, 0xFFFFF6C8, (h - 0.85f) / 0.15f);
	}

	/** Funkelnde Sterne mit vier feinen Strahlen. */
	private static int twinkle(int c, float u, float v, float t, float size, float share) {
		int cu = (int) Math.floor(u / size), cv = (int) Math.floor(v / size), h = cu * 977 + cv * 131;
		if (rnd(h) > share) {
			return c;
		}
		float tw = 0.5f + 0.5f * (float) Math.sin(t * (0.09f + 0.12f * rnd(h + 3)) + rnd(h + 7) * 20);
		float x = Math.abs(u - (cu + 0.35f + 0.3f * rnd(h + 1)) * size), y = Math.abs(v - (cv + 0.35f + 0.3f * rnd(h + 2)) * size);
		float k = Math.max(clamp01(1.5f - (float) Math.sqrt(x * x + y * y) / 0.13f), clamp01(1 - (x + y * 6) / (size * 0.34f)) + clamp01(1 - (y + x * 6) / (size * 0.34f))) * tw;
		glow |= k > 0.45f;
		return k <= 0 ? c : mix(c, c & 0xFF000000 | 0xFFFFFF, k);
	}

	/** Farbe eines animierten Pixels zur Zeit t; setzt glow. */
	static int animate(int kind, int base, float u, float v, float t) {
		float p = (base & 0xFF) / 255f;
		int alpha = base >>> 24;
		switch (kind) {
			case WingsMyth.K_DRAKE, WingsMyth.K_RIME, WingsMyth.K_SUN -> {
				return WingsMyth.animate(kind, base, u, v, t);
			}
			case K_SHIMMER -> {
				float sh = 0.5f + 0.5f * (float) Math.sin(t * 0.12f - u * 0.35f + v * 0.2f);
				glow = sh > 0.86f;
				return (alpha << 24) | (mix(0xFF1E5ACF, 0xFF6AD8FF, (1 - p) * 0.6f + sh * 0.4f) & 0xFFFFFF);
			}
			case K_HUE -> {
				float h = 0.50f + p * 0.16f + (float) Math.sin(t * 0.03f) * 0.06f + t * 0.002f;
				float sh = 0.5f + 0.5f * (float) Math.sin(t * 0.1f - u * 0.4f - v * 0.15f);
				glow = sh > 0.9f;
				return hsv(h, 0.78f - sh * 0.2f, 0.75f + 0.25f * (1 - p * 0.6f), alpha);
			}
			case K_FIRE -> {
				float n = fbm(u * 0.32f, v * 0.32f + t * 0.11f);
				float h = p + (n - 0.5f) * 0.65f;
				glow = true;
				if (h < 0.12f) {
					return 0; // Flamme flackert weg
				}
				return fire(h);
			}
			case K_SOUL -> {
				float n = fbm(u * 0.34f, v * 0.3f + t * 0.1f), h = p * 0.8f + (n - 0.42f) * 0.9f;
				if (h < 0.05f) {
					return 0xB0041520;
				}
				glow = h > 0.34f;
				return alpha << 24 | soulFire(h) & 0xFFFFFF;
			}
			case K_SPARKLE -> {
				float sweep = (float) Math.sin(u * 0.45f - v * 0.3f - t * 0.13f);
				int c = base;
				if (sweep > 0.9f) {
					c = mix(base, 0xFFFFFFFF, (sweep - 0.9f) * 7);
				}
				return twinkle(c, u, v, t, 1.7f, 0.3f);
			}
			case K_PULSE -> {
				float pu = 0.5f + 0.5f * (float) Math.sin(t * 0.25f - u * 0.55f - Math.abs(v) * 0.2f);
				return mix(0xFF1F6FFF, 0xFF8FF0FF, pu);
			}
			case K_TIP -> {
				float pu = 0.5f + 0.5f * (float) Math.sin(t * 0.18f - u * 0.35f + v * 0.1f);
				return mix(0xFF4A1C96, 0xFFC890FF, pu);
			}
			case K_EMBER -> {
				float w = 0.5f + 0.5f * (float) Math.sin(t * 0.1f - u * 0.4f - v * 0.12f);
				return mix(base, (base & 0xFF000000) | 0xD8402E, w * w * 0.3f);
			}
			case K_GOLD -> {
				float g = 0.5f + 0.5f * (float) Math.sin(t * 0.15f - u * 0.6f + v * 0.4f);
				glow = g > 0.7f;
				return mix(0xFFB8862A, 0xFFFFE69A, g);
			}
			case K_BLOSSOM -> {
				float f = 0.5f + 0.5f * (float) Math.sin(t * 0.09f + u * 1.3f + v);
				glow = f > 0.93f;
				return mix(base, 0xFFFFFFFF, f * 0.3f);
			}
			case K_STARRY -> {
				int c = base;
				// langsamer Nebel-Schimmer
				float neb = fbm(u * 0.25f + t * 0.004f, v * 0.25f);
				c = mix(c, 0xFF6A3AC8, Math.max(0, neb - 0.55f) * 1.4f);
				// Sterne funkeln an festen Stellen
				return twinkle(c, u, v, t, 1.25f, 0.6f);
			}
			case K_IRIDESCENT -> {
				float h = 0.5f + 0.22f * (float) Math.sin(t * 0.05f + u * 0.35f - v * 0.25f) + p * 0.1f;
				float sh = 0.5f + 0.5f * (float) Math.sin(t * 0.14f - u * 0.5f + v * 0.2f);
				glow = sh > 0.92f;
				return hsv(h, 0.35f + 0.2f * (1 - sh), 1f, Math.min(255, alpha + (int) (sh * 60)));
			}
			case K_SHEEN -> {
				float s = (float) Math.sin(u * 0.3f + v * 0.1f - t * 0.07f);
				return s > 0.88f ? mix(base, 0xFFFFFFFF, (s - 0.88f) * 5) : base;
			}
			default -> {
				return base;
			}
		}
	}
}
