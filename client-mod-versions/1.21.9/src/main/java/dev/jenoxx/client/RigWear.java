package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Huete, Stirnbaender, Hals- und Armschmuck im Pixel-Stil als Modelle mit Knochen ({@link Rig}).
 * Kopf: x -4..4, y -8..0, z -4..4 (vorn = -z). Arm: Mitte x = -1, y -2..10. Koerper: y 0..12. Reines Java ohne Minecraft-Klassen.
 */
final class RigWear {
	/** Bewegung: t in Ticks, tx/tz = Spitzen haengen nach (vor/seitlich), hx/hz = Kopfneigung im Fahrtwind, alles in Grad. */
	record Act(float t, float tx, float tz, float hx, float hz) {}

	interface Move {
		void to(Act a);
	}

	static final class Wear {
		final Rig rig = new Rig();
		final List<Move> moves = new ArrayList<>();

		void pose(Act a) {
			for (Move m : moves) {
				m.to(a);
			}
		}
	}

	private RigWear() {}

	private static final Map<String, Wear> DONE = new HashMap<>();
	private static final Wear NONE = new Wear();

	static Wear get(String id) {
		Wear w = DONE.computeIfAbsent(id, k -> {
			Wear n = new Wear();
			if (!build(k, n)) {
				return NONE;
			}
			n.rig.done();
			return n;
		});
		return w == NONE ? null : w;
	}

	// ---------- Farben (dunkel nach hell) ----------

	static final int[] GOLD = {0xFF6B3A10, 0xFF96591A, 0xFFC07F24, 0xFFE0A534, 0xFFF3C552, 0xFFFFE07E, 0xFFFFF2B8};
	static final int[] BLACK = {0xFF0A090E, 0xFF131218, 0xFF1D1B24, 0xFF292631, 0xFF373340, 0xFF4B4653, 0xFF656070};
	static final int[] WHITE = {0xFF7C8096, 0xFF9EA2B4, 0xFFBDC0CD, 0xFFD5D7DF, 0xFFE8E9ED, 0xFFF5F5F6, 0xFFFFFFFF};
	static final int[] RED = {0xFF3E0A12, 0xFF65101A, 0xFF8E1822, 0xFFB5242A, 0xFFD43A36, 0xFFEC5C4E, 0xFFFF8B76};
	static final int[] PINK = {0xFF7A2C4C, 0xFFA84469, 0xFFCF6488, 0xFFE889A6, 0xFFF6AEC2, 0xFFFFCFDC, 0xFFFFEAF0};
	static final int[] BLUE = {0xFF0E1C40, 0xFF15305F, 0xFF1E4884, 0xFF2B65AC, 0xFF4286CE, 0xFF69A9E6, 0xFFA3D0F8};
	static final int[] GREEN = {0xFF16240F, 0xFF223A15, 0xFF32541C, 0xFF477124, 0xFF62902F, 0xFF85B042, 0xFFB0D065};
	static final int[] STRAW = {0xFF6E4A1C, 0xFF91682A, 0xFFB3883C, 0xFFCFA652, 0xFFE2BF6E, 0xFFF0D590, 0xFFFBE9B8};
	static final int[] PURPLE = {0xFF160C28, 0xFF251443, 0xFF381E62, 0xFF4F2C85, 0xFF6B41AA, 0xFF8F64CC, 0xFFBC98EA};
	static final int[] ICE = {0xFF234C8C, 0xFF3374B8, 0xFF4FA3DA, 0xFF84CFF0, 0xFFBCECFB, 0xFFE2F8FE, 0xFFFFFFFF};
	static final int[] STEEL = {0xFF1E2128, 0xFF343841, 0xFF4B505B, 0xFF686E7A, 0xFF8D94A0, 0xFFB4BBC6, 0xFFE2E6EC};
	static final int[] YELLOW = {0xFF8A5A08, 0xFFB67E0E, 0xFFDBA11C, 0xFFF3C233, 0xFFFCD957, 0xFFFFEA8A, 0xFFFFF6C6};
	static final int[] SKY = {0xFF11507A, 0xFF1A77AC, 0xFF289FD8, 0xFF4CC2F2, 0xFF86DDFC, 0xFFBDEFFF, 0xFFE9FBFF};

	static int tone(int[] c, float l) {
		if (Rig.subX >= 0) { // feine Flaechen: auch die halben Farbstufen
			float k = Math.max(0, Math.min(1, l)) * (c.length - 1);
			int a = (int) k;
			float f = k - a;
			return a >= c.length - 1 || f < 0.25f ? c[a] : f > 0.75f ? c[a + 1] : RigWings.blend(c[a], c[a + 1], 0.5f);
		}
		return c[Math.max(0, Math.min(c.length - 1, Math.round(l * (c.length - 1))))];
	}

	static int glow(int c) {
		return c & 0xFFFFFF | Rig.GLOW << 24;
	}

	static float rnd(int x, int y, int s) {
		int h = x * 374761393 + y * 668265263 + s * 1274126177;
		h = (h ^ h >>> 15) * 0x2C1B3C6D;
		h = (h ^ h >>> 12) * 0x297A2D39;
		return ((h ^ h >>> 15) & 0xFFFF) / 65535f;
	}

	static float wave(float x) {
		return (float) Math.sin(x);
	}

	/** Licht einer Seite: oben hell, unten dunkel, Kanten oben heller und unten dunkler, etwas Korn. */
	static float lit(int side, int x, int y, int w, int h, int seed) {
		if (Rig.subX >= 0) {
			x = x * 2 + Rig.subX;
			y = y * 2 + Rig.subY;
			w *= 2;
			h *= 2;
		}
		float l = side == Rig.U ? 0.14f : side == Rig.D ? -0.26f : side == Rig.W || side == Rig.E ? -0.07f : 0;
		if (side != Rig.U && side != Rig.D && h > 1) {
			l += y == 0 ? 0.14f : y == h - 1 ? -0.16f : 0.05f - 0.1f * y / h;
		}
		if (w > 2 && (x == 0 || x == w - 1)) {
			l -= 0.06f;
		}
		return l + (rnd(x + side * 31, y, seed) - 0.5f) * 0.1f + (rnd(x / 2 + side * 31, y / 3, seed + 5) - 0.5f) * 0.1f;
	}

	static Rig.Paint cloth(int[] c, float base, int seed) {
		return (s, x, y, w, h) -> tone(c, base + lit(s, x, y, w, h, seed));
	}

	/** Strick: senkrechte Maschen. */
	static Rig.Paint knit(int[] c, float base, int seed) {
		return (s, x, y, w, h) -> tone(c, base + lit(s, x, y, w, h, seed) * 0.8f + (Rig.subX < 0 ? x % 2 == 0 ? 0.1f : -0.1f : Rig.subX == Rig.subY ? 0.1f : -0.12f) + ((x / 2 + y) % 2 == 0 ? 0.04f : -0.04f));
	}

	/** Ring aus vier Platten um den Kopf, jede mit demselben Bild (vorn = Bild 0, falls mehrere). */
	static void ring(Wear w, Rig.Bone b, float rx, float rz, float y0, float thick, float cell, Rig.Img... im) {
		for (int i = 0; i < 4; i++) {
			Rig.Img m = im[Math.min(i, im.length - 1)];
			Rig.Bone q = w.rig.bone(b, 0, 0, 0, 0, i * 90, 0);
			float r = i % 2 == 0 ? rz : rx;
			w.rig.plate(q, m, m, -m.w * cell / 2, y0, -r, thick, cell);
		}
	}

	static Rig.Img band(int w, int h, Rig.Paint p) {
		Rig.Img m = new Rig.Img(w, h);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				m.set(x, y, p.at(Rig.N, x, y, w, h));
			}
		}
		return m;
	}

	/** Schwebende Teilchen: kleine Wuerfel, die aufsteigen und dabei kleiner werden. */
	static void bits(Wear w, int n, float rx, float rz, float y0, float y1, float size, float speed, int... colors) {
		for (int i = 0; i < n; i++) {
			int c = glow(colors[i % colors.length]);
			Rig.Bone b = w.rig.bone(null, 0, 0, 0);
			w.rig.box(b, -size / 2, -size / 2, -size / 2, size / 2, size / 2, size / 2, (s, x, y, iw, ih) -> c);
			float a = rnd(i, 1, 7) * 6.28f, r = 0.55f + 0.45f * rnd(i, 2, 7), at = rnd(i, 3, 7);
			w.moves.add(p -> {
				float life = (p.t * speed + at) % 1;
				b.x = (float) Math.cos(a + life) * rx * r;
				b.z = (float) Math.sin(a + life) * rz * r;
				b.y = y0 + (y1 - y0) * life;
				b.scale = (float) Math.sin(Math.PI * Math.min(1, life * 1.06f)) + 0.01f;
				b.ry = p.t * 6 + i(a);
			});
		}
	}

	private static float i(float a) {
		return a * 57;
	}

	/** Kette aus Knochen: jedes Stueck haengt am vorigen und biegt sich mit (Stoffzipfel, Ohren, Fuehler). */
	static Rig.Bone[] chain(Wear w, Rig.Bone up, int n, float x, float y, float z, float dx, float dy, float dz) {
		Rig.Bone[] b = new Rig.Bone[n];
		for (int i = 0; i < n; i++) {
			b[i] = i == 0 ? w.rig.bone(up, x, y, z) : w.rig.bone(b[i - 1], dx, dy, dz);
		}
		return b;
	}

	static Map<Character, Integer> pal(Object... kv) {
		Map<Character, Integer> m = new HashMap<>();
		for (int i = 0; i < kv.length; i += 2) {
			m.put((Character) kv[i], (Integer) kv[i + 1]);
		}
		return m;
	}

	/** Blume, 5x5 oder 4x4. */
	static Rig.Img flower(int[] c, int mid, int i) {
		Map<Character, Integer> m = pal('a', tone(c, 0.45f), 'b', tone(c, 0.66f), 'c', tone(c, 0.86f), 'd', tone(c, 0.3f), 'y', mid, 'o', tone(GOLD, 0.35f));
		return i % 2 == 0 ? Rig.Img.of(m, ".bcb.", "bcbcb", "cbybc", "abcba", ".dad.") : Rig.Img.of(m, ".cb.", "byyc", "aoyb", ".ad.");
	}

	private static boolean build(String id, Wear w) {
		Rig r = w.rig;
		switch (id) {
			// ---------- Huete ----------
			case "cat_ears" -> {
				Map<Character, Integer> m = pal('k', BLACK[1], 'b', BLACK[2], 'c', BLACK[3], 'd', BLACK[4], 'p', PINK[3], 'q', PINK[2], 'r', PINK[4]);
				Rig.Img front = Rig.Img.of(m, "..d..", ".cdb.", ".cpb.", "crpqb", "crpqb", "cbbbk"), back = Rig.Img.of(m, "..d..", ".dcb.", ".dcb.", "dccbb", "dcbbk", "cbbkk");
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone b = r.bone(null, s * 2.5f, -7.7f, 0.2f);
					r.plate(b, s < 0 ? back : back.flipX(), s < 0 ? front : front.flipX(), -2.75f, -6.3f, 0, 1.7f, 1.1f);
					int q = s;
					w.moves.add(a -> {
						float tw = Math.max(0, wave(a.t * 0.045f + q * 0.4f) - 0.93f) * 14;
						b.rz = q * (9 + 26 * tw) + a.hz * 0.4f;
						b.ry = -q * 14;
						b.rx = a.hx * 0.55f - 4;
					});
				}
			}
			case "bunny_ears" -> {
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone[] b = chain(w, null, 4, s * 1.9f, -7.8f, 0.3f, 0, -2.6f, 0);
					for (int i = 0; i < 4; i++) {
						int wi = i == 3 ? 2 : 3, q = i, side = s;
						Rig.Img back = band(wi, 3, (d, x, y, iw, ih) -> tone(WHITE, 0.72f + 0.05f * q + (x == 0 ? 0.1f : x == iw - 1 ? -0.2f : 0) + (rnd(x, y + q * 3, 4) - 0.5f) * 0.14f));
						Rig.Img front = band(wi, 3, (d, x, y, iw, ih) -> x == 1 && q < 3 && iw == 3 ? tone(PINK, 0.42f + 0.1f * q + 0.05f * y) : back.get(x, y));
						r.plate(b[i], back, front, -wi / 2f, -2.8f, 0, 1.1f, 1);
						w.moves.add(a -> {
							float fold = side > 0 ? q == 2 ? -74 : q == 1 ? -12 : 0 : 2.5f * wave(a.t * 0.13f - q * 0.6f);
							b[q].rx = (q == 0 ? -8 - 3 * wave(a.t * 0.08f + side) + a.hx * 0.7f : fold) + a.tx * 0.3f;
							b[q].rz = (q == 0 ? side * 9 : side * 1.5f) + a.tz * 0.3f;
						});
					}
				}
			}
			case "crown", "dark_crown", "frost_crown" -> {
				boolean dark = id.equals("dark_crown"), ice = id.equals("frost_crown");
				int[] c = dark ? BLACK : ice ? ICE : GOLD;
				int gem = dark ? glow(0xFFB45CFF) : ice ? glow(0xFF7CE8FF) : 0xFFE8364A, gem2 = dark ? glow(0xFF7A2CE0) : ice ? glow(0xFF3FB8F0) : 0xFF2E8BE8;
				Map<Character, Integer> m = pal('h', c[6], 'g', c[5], 'f', c[4], 'e', c[3], 'd', c[2], 'c', c[1], 'r', gem, 'b', gem2, 'w', dark || ice ? glow(0xFFFFFFFF) : 0xFFFFC0C8);
				Rig.Img im = dark ? Rig.Img.of(m, "....h....", "h...g...h", "g...f...g", "f.h.f.h.f", "fegerefef", "eeferbeee", "dcdcdcdcd", "cdcccccdc")
						: ice ? Rig.Img.of(m, "....h....", "....g....", "h..hg..h.", "g..gf..gh", "gh.gfh.gf", "gfhgfghff", "fgfwrbgfg", "edeebbeed")
						: Rig.Img.of(m, "w...w...w", "h...h...h", "gh.ghg.hg", "ghghgfghf", "gfgwrgfgf", "febrrebfe", "dededdede");
				ring(w, null, 4.75f, 4.75f, -7.6f - im.h * 1.05f + 1.6f, 0.9f, 1.05f, im);
				// Boden innen, damit man nicht auf die Rueckwand schaut
				if (dark) {
					bits(w, 8, 5, 5, -9, -17, 0.7f, 0.016f, 0xFFB45CFF, 0xFF7A2CE0);
				} else if (ice) {
					bits(w, 7, 5.5f, 5.5f, -17, -9, 0.55f, 0.012f, 0xFFFFFFFF, 0xFF9AE8FF);
				}
			}
			case "flower_crown" -> {
				ring(w, null, 4.7f, 4.7f, -8.2f, 1, 1, band(10, 2, (s, x, y, iw, ih) -> rnd(x, y, 5) > 0.82f && y == 0 ? 0 : tone(GREEN, 0.5f + (rnd(x, y, 6) - 0.5f) * 0.6f)));
				int[][] cs = {PINK, WHITE, PURPLE, YELLOW, RED, SKY};
				for (int i = 0; i < 12; i++) {
					double a = i * Math.PI / 6 + 0.12;
					float k = 5.15f / (float) Math.max(Math.abs(Math.sin(a)), Math.abs(Math.cos(a)));
					Rig.Bone b = r.bone(null, (float) Math.sin(a) * k * 0.93f, -8 - (i % 3) * 0.35f, -(float) Math.cos(a) * k * 0.93f, 0, -(float) Math.toDegrees(a), 0), f = r.bone(b, 0, 0, 0);
					Rig.Img im = flower(cs[i * 5 % 6], i * 5 % 6 == 3 ? tone(GOLD, 0.3f) : 0xFFFFD24A, i);
					r.plate(f, im, im, -im.w * 0.35f, -im.h * 0.35f, 0, 0.55f, 0.7f);
					int q = i;
					w.moves.add(p -> {
						f.rx = -14 + 4 * wave(p.t * 0.09f + q);
						f.rz = q * 40 + 5 * wave(p.t * 0.07f + q * 2);
					});
				}
			}
			case "horns" -> {
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone[] b = chain(w, null, 5, s * 2.9f, -7.4f, -1.2f, 0, -1.7f, 0);
					float[] sz = {2.4f, 2.1f, 1.7f, 1.3f, 0.8f};
					int[] c = {0xFF1C0508, 0xFF3A0A10, 0xFF64121A, 0xFF941E22, 0xFFC23A2C, 0xFFE8743E, 0xFFFFC07A};
					for (int i = 0; i < 5; i++) {
						int q = i, side = s;
						float h = sz[i] / 2;
						r.box(b[i], -h, -1.9f, -h, h, 0.2f, h, 0.85f, (d, x, y, iw, ih) -> tone(c, 0.14f + q * 0.17f + (y == ih - 1 ? -0.14f : 0.06f) + lit(d, x, y, iw, ih, q) * 0.7f));
						b[i].rz = s * (i == 0 ? 34 : i == 1 ? 14 : -24);
						b[i].rx = i == 0 ? -6 : 4;
					}
				}
			}
			case "headphones" -> {
				Rig.Paint bow = (s, x, y, iw, ih) -> tone(STEEL, 0.12f + lit(s, x, y, iw, ih, 2) + (s == Rig.U && (y == 1) ? 0.1f : 0));
				r.box(null0(w), -4.9f, -9.6f, -1.1f, 4.9f, -8.5f, 1.1f, bow);
				r.box(null0(w), -5.6f, -9f, -1, -4.6f, -4.6f, 1, bow);
				r.box(null0(w), 4.6f, -9f, -1, 5.6f, -4.6f, 1, bow);
				int[] hue = {glow(0xFFFF4FA0), glow(0xFFB45CFF), glow(0xFF4FA8FF), glow(0xFF3FF0D0)};
				for (int s = -1; s <= 1; s += 2) {
					float a = s < 0 ? -6.6f : 4.5f;
					r.box(null0(w), s < 0 ? -5 : 4.2f, -6.4f, -2.2f, s < 0 ? -4.2f : 5, -1.8f, 2.2f, cloth(BLACK, 0.5f, 8));
					r.box(null0(w), a + (s < 0 ? 0.6f : 0), -6.6f, -2.5f, a + (s < 0 ? 2.1f : 1.5f), -1.6f, 2.5f, (d, x, y, iw, ih) -> {
						if (d == Rig.W || d == Rig.E) {
							boolean rim = (x == 0 || x == iw - 1) != (y == 0 || y == ih - 1), corner = (x == 0 || x == iw - 1) && (y == 0 || y == ih - 1);
							return corner ? tone(STEEL, 0.1f) : rim ? hue[(x + y) % 4] : tone(STEEL, x == 2 && y == 2 ? 0.75f : 0.3f);
						}
						return tone(STEEL, 0.22f + lit(d, x, y, iw, ih, 3));
					});
				}
			}
			case "butterfly_clip" -> {
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone[] b = chain(w, null, 5, s * 1.5f, -7.7f, -1.6f, 0, -1.35f, 0);
					for (int i = 0; i < 5; i++) {
						int q = i, side = s;
						r.box(b[i], -0.35f, -1.5f, -0.35f, 0.35f, 0.1f, 0.35f, 0.7f, (d, x, y, iw, ih) -> q == 4 ? BLUE[3] : tone(BLACK, 0.35f + 0.05f * q + lit(d, x, y, iw, ih, q)));
						w.moves.add(a -> {
							b[q].rz = side * (7 + 4 * wave(a.t * 0.18f - q * 0.6f + side)) + a.tz * 0.35f;
							b[q].rx = -6 + a.tx * 0.35f;
						});
					}
					Rig.Bone top = r.bone(b[4], 0, -2.1f, 0);
					r.box(top, -0.9f, -0.9f, -0.9f, 0.9f, 0.9f, 0.9f, 0.9f, (d, x, y, iw, ih) -> glow(x + y == 0 ? 0xFFE8FAFF : x + y == 1 ? 0xFF8AD6FF : 0xFF3A9CF4));
					w.moves.add(a -> top.scale = 1 + 0.12f * wave(a.t * 0.15f));
				}
				// kleiner Schmetterling als Spange
				Map<Character, Integer> m = pal('k', 0xFF0B1740, 'b', 0xFF1E7BE0, 'c', glow(0xFF5CC0FF), 'd', glow(0xFFC8F0FF), 'n', 0xFF10307A);
				Rig.Img wing = Rig.Img.of(m, ".kkk.", "kcdck", "kbcbk", ".kbnk", ".kck.", ".kk..");
				Rig.Bone c = r.bone(null, 3.3f, -7.2f, -4.7f, 0, 14, 14);
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone h = r.bone(c, 0, 0, 0);
					int q = s;
					r.plate(h, q > 0 ? wing : wing.flipX(), q > 0 ? wing : wing.flipX(), q > 0 ? 0 : -3, -1.8f, 0, 0.25f, 0.6f);
					w.moves.add(a -> h.ry = q * (26 + 24 * wave(a.t * 0.2f)));
				}
			}
			case "party_hat" -> {
				Rig.Bone b = r.bone(null, 0, -7.7f, 0, 0, 0, 5);
				int[][] cs = {SKY, PINK, YELLOW};
				float[] half = {3.9f, 3.2f, 2.5f, 1.8f, 1.1f};
				for (int i = 0; i < 5; i++) {
					int q = i;
					r.box(b, -half[i], -2 * (i + 1) - 0.2f, -half[i], half[i], -2 * i, half[i], (s, x, y, iw, ih) -> {
						int k = Math.floorMod(x + (q * 2 + 1 - y) + (s * 2), 6) / 2;
						return tone(cs[k], 0.56f + lit(s, x, y, iw, ih, q));
					});
				}
				ring(w, b, 4.1f, 4.1f, -0.8f, 0.8f, 0.9f, band(9, 2, (s, x, y, iw, ih) -> y == 1 && x % 2 == 0 ? 0 : tone(WHITE, 0.9f - 0.2f * y)));
				Rig.Bone pom = r.bone(b, 0, -10.4f, 0);
				r.box(pom, -1.3f, -1.9f, -1.3f, 1.3f, 0.7f, 1.3f, 0.87f, (s, x, y, iw, ih) -> tone(cs[(x + y + s) % 3], 0.75f));
				w.moves.add(a -> {
					pom.rz = a.tz * 0.6f + 6 * wave(a.t * 0.12f);
					pom.rx = a.tx * 0.6f;
				});
			}
			case "santa_hat" -> {
				r.box(null0(w), -5, -9.2f, -5, 5, -6.8f, 5, (s, x, y, iw, ih) -> tone(WHITE, 0.8f + lit(s, x, y, iw, ih, 1) * 0.8f + (rnd(x / 2, y, 9) - 0.5f) * 0.3f));
				Rig.Bone[] b = chain(w, null, 5, 0, -9, 0, 0, -2.1f, 0);
				float[] sz = {4.3f, 3.6f, 2.8f, 2.1f, 1.4f};
				for (int i = 0; i < 5; i++) {
					int q = i;
					r.box(b[i], -sz[i], -2.4f, -sz[i], sz[i], 0.2f, sz[i], (s, x, y, iw, ih) -> tone(RED, 0.5f + lit(s, x, y, iw, ih, q) - ((x + y * 2 + q) % 5 == 0 ? 0.14f : 0)));
					w.moves.add(a -> {
						b[q].rz = (q == 0 ? 5 : q == 1 ? 15 : q == 2 ? 26 : 34) + a.tz * 0.35f + 1.5f * wave(a.t * 0.1f - q);
						b[q].rx = (q == 0 ? -4 : 2) + a.tx * 0.35f;
					});
				}
				Rig.Bone pom = r.bone(b[4], 0, -3.4f, 0);
				r.box(pom, -1.7f, -1.7f, -1.7f, 1.7f, 1.7f, 1.7f, (s, x, y, iw, ih) -> tone(WHITE, 0.82f + lit(s, x, y, iw, ih, 12)));
			}
			case "beanie" -> {
				r.box(null0(w), -4.6f, -12, -4.6f, 4.6f, -8.4f, 4.6f, knit(BLUE, 0.5f, 3));
				r.box(null0(w), -3.7f, -13.2f, -3.7f, 3.7f, -12, 3.7f, knit(BLUE, 0.56f, 4));
				Rig.Paint fold = knit(BLUE, 0.42f, 5);
				r.box(null0(w), -5, -9.6f, -5, 5, -6.4f, 5, (s, x, y, iw, ih) -> s != Rig.U && s != Rig.D && y == 1 ? tone(WHITE, 0.82f + (x % 2 == 0 ? 0.1f : -0.1f)) : fold.at(s, x, y, iw, ih));
				Rig.Bone pom = r.bone(null, 0, -13.2f, 0);
				r.box(pom, -1.6f, -2.8f, -1.6f, 1.6f, 0.3f, 1.6f, (s, x, y, iw, ih) -> tone(WHITE, 0.74f + lit(s, x, y, iw, ih, 6) + (rnd(x, y, s + 9) - 0.5f) * 0.3f));
				r.box(pom, -2, -2.3f, -1, 2, -0.2f, 1, (s, x, y, iw, ih) -> tone(WHITE, 0.78f + (rnd(x, y, s + 3) - 0.5f) * 0.4f));
				w.moves.add(a -> {
					pom.rz = a.tz * 0.7f;
					pom.rx = a.tx * 0.7f;
				});
			}
			case "straw_hat" -> {
				Rig.Paint weave = (s, x, y, iw, ih) -> tone(STRAW, 0.5f + lit(s, x, y, iw, ih, 2) * 0.8f + ((x + y) % 2 == 0 ? 0.11f : -0.1f) + ((x - y & 3) == 0 ? 0.06f : 0));
				Rig.Bone rim = r.bone(null, 0, 0, 0);
				r.box(rim, -8, -8.9f, -6, 8, -8, 6, weave);
				r.box(rim, -6, -8.9f, -8, 6, -8, 8, weave);
				r.box(rim, -4.7f, -11.8f, -4.7f, 4.7f, -8.8f, 4.7f, weave);
				r.box(rim, -3.8f, -12.8f, -3.8f, 3.8f, -11.8f, 3.8f, weave);
				ring(w, rim, 4.9f, 4.9f, -10.4f, 0.5f, 1, band(10, 2, (s, x, y, iw, ih) -> tone(RED, 0.6f - 0.2f * y + (rnd(x, y, 4) - 0.5f) * 0.14f)));
				// Halme, die am Rand abstehen
				for (int i = 0; i < 10; i++) {
					double a = i * 0.63 + 0.2;
					Rig.Bone b = r.bone(rim, (float) Math.sin(a) * 8.1f, -8.5f, (float) Math.cos(a) * 8.1f, 0, (float) Math.toDegrees(a), 0);
					r.box(b, -0.3f, -0.3f, 0, 0.3f, 0.2f, 1.1f + rnd(i, 1, 2), 0.6f, cloth(STRAW, 0.7f, i));
				}
				Rig.Img im = flower(WHITE, 0xFFFFC83A, 0);
				r.plate(r.bone(rim, 2.8f, -9.8f, -5.4f), im, im, -2, -2, 0, 0.5f, 0.8f);
				w.moves.add(a -> rim.rx = -3 + a.hx * 0.15f);
			}
			case "top_hat" -> {
				Rig.Paint silk = (s, x, y, iw, ih) -> tone(BLACK, 0.3f + lit(s, x, y, iw, ih, 2) + (s != Rig.U && (x == 2 || x == 3) ? 0.2f : 0));
				Rig.Bone b = r.bone(null, 0, -8, 0, 0, 0, 4);
				r.box(b, -6.6f, -1, -5.4f, 6.6f, 0, 5.4f, silk);
				r.box(b, -5.4f, -1, -6.6f, 5.4f, 0, 6.6f, silk);
				r.box(b, -4.3f, -8.4f, -4.3f, 4.3f, -0.9f, 4.3f, silk);
				r.box(b, -4.7f, -9.4f, -4.7f, 4.7f, -8.4f, 4.7f, silk);
				ring(w, b, 4.5f, 4.5f, -3.1f, 0.5f, 1, band(9, 2, (s, x, y, iw, ih) -> tone(RED, 0.58f - 0.18f * y + (rnd(x, y, 4) - 0.5f) * 0.14f)));
				Map<Character, Integer> m = pal('g', GOLD[4], 'h', GOLD[6], 'd', GOLD[2], 'k', BLACK[1]);
				r.plate(r.bone(b, 0, -2.1f, -4.9f), Rig.Img.of(m, "hgg", "gkd", "gdd"), -1.5f, -1.5f, 0, 0.5f);
				// Spielkarte im Band
				Map<Character, Integer> c = pal('w', 0xFFF6F3EA, 's', 0xFFD8D2C4, 'r', 0xFFD02838);
				Rig.Img card = Rig.Img.of(c, "www", "wrw", "rrr", "wrw", "wws");
				r.plate(r.bone(b, 3.4f, -4.6f, -4.7f, 0, 0, 16), card, card, -1.2f, -2, 0, 0.3f, 0.85f);
			}
			case "witch_hat" -> {
				Rig.Paint felt = (s, x, y, iw, ih) -> tone(PURPLE, 0.36f + lit(s, x, y, iw, ih, 3) + (rnd(x / 2, y / 2, 8) > 0.86f ? -0.14f : 0));
				Rig.Bone b = r.bone(null, 0, -7.9f, 0);
				r.box(b, -8, -1, -6, 8, 0, 6, felt);
				r.box(b, -6, -1, -8, 6, 0, 8, felt);
				Rig.Bone[] t = chain(w, b, 5, 0, -0.9f, 0, 0, -2.5f, 0);
				float[] sz = {4.4f, 3.5f, 2.6f, 1.8f, 1};
				for (int i = 0; i < 5; i++) {
					int q = i;
					r.box(t[i], -sz[i], -2.7f, -sz[i], sz[i], 0.2f, sz[i], felt);
					w.moves.add(a -> {
						t[q].rz = (q == 0 ? 2 : q == 1 ? -4 : q == 2 ? 14 : 22) + a.tz * 0.3f + 1.2f * wave(a.t * 0.09f - q);
						t[q].rx = (q < 2 ? -2 : -7) + a.tx * 0.3f;
					});
				}
				ring(w, t[0], 4.55f, 4.55f, -1.9f, 0.5f, 1, band(9, 2, (s, x, y, iw, ih) -> tone(GREEN, 0.66f - 0.2f * y + (rnd(x, y, 4) - 0.5f) * 0.16f)));
				Map<Character, Integer> m = pal('g', GOLD[4], 'h', GOLD[6], 'd', GOLD[2]);
				r.plate(r.bone(t[0], 0, -0.9f, -5), Rig.Img.of(m, "hggg", "g..d", "gddd"), -2, -1.5f, 0, 0.5f);
				Map<Character, Integer> n = pal('y', glow(0xFFFFE27A), 'w', glow(0xFFFFF8D0));
				Rig.Bone star = r.bone(t[4], 0, -3.6f, 0);
				Rig.Img im = Rig.Img.of(n, "..w..", ".wyw.", "wyyyw", ".yyy.", ".y.y.");
				r.plate(star, im, im, -1.5f, -1.5f, 0, 0.5f, 0.6f);
				w.moves.add(a -> star.ry = a.t * 4);
				bits(w, 5, 7, 7, -8, -20, 0.5f, 0.01f, 0xFFFFE27A, 0xFFC49BFF);
			}
			case "duck_hat" -> {
				Rig.Bone b = r.bone(null, 0, -7.8f, 0);
				Rig.Paint down = (s, x, y, iw, ih) -> tone(YELLOW, 0.62f + lit(s, x, y, iw, ih, 3) * 0.9f);
				r.box(b, -4, -5, -4.4f, 4, 0, 4.4f, down);
				r.box(b, -3, -5.6f, 2.4f, 3, -2.6f, 6, down);
				Rig.Bone tail = r.bone(b, 0, -5, 5.4f, 26, 0, 0), head = r.bone(b, 0, -4.8f, -1.6f);
				r.box(tail, -1.6f, -0.9f, -0.5f, 1.6f, 0.7f, 2, down);
				r.box(head, -3, -5.6f, -3, 3, 0.2f, 3, (s, x, y, iw, ih) -> s == Rig.N && y == 2 && (x == 0 || x == iw - 1) ? 0xFF14110E : s == Rig.N && y == 1 && (x == 0 || x == iw - 1) ? 0xFFFFFFFF : s == Rig.N && y == 4 && (x == 0 || x == iw - 1) ? 0xFFFFA890 : down.at(s, x, y, iw, ih));
				int[] bill = {0xFF8A3A08, 0xFFB8500C, 0xFFDE6C14, 0xFFF5882A, 0xFFFFA650};
				r.box(head, -2, -2.9f, -5, 2, -2, -2.8f, cloth(bill, 0.72f, 2));
				Rig.Bone jaw = r.bone(head, 0, -2, -2.9f);
				r.box(jaw, -1.5f, 0, -1.7f, 1.5f, 0.7f, 0.2f, cloth(bill, 0.4f, 3));
				Map<Character, Integer> tu = pal('y', YELLOW[4], 'l', YELLOW[5]);
				r.plate(r.bone(head, 0, -5.4f, 0), Rig.Img.of(tu, "l.y", ".yl", ".y."), -1.5f, -2.8f, 0, 0.8f);
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone wing = r.bone(b, s * 4, -3.8f, -0.6f);
					int q = s;
					r.box(wing, q > 0 ? 0 : -0.9f, -0.4f, -1.6f, q > 0 ? 0.9f : 0, 2.6f, 3.4f, cloth(YELLOW, 0.5f, 7));
					w.moves.add(a -> wing.rz = -q * (12 + 12 * Math.max(0, wave(a.t * 0.35f)) * Math.max(0, wave(a.t * 0.04f)) * 3));
				}
				w.moves.add(a -> {
					head.rx = 5 * wave(a.t * 0.09f) + a.tx * 0.4f;
					head.rz = a.tz * 0.6f + 4 * wave(a.t * 0.06f);
					jaw.rx = Math.max(0, wave(a.t * 0.3f) * wave(a.t * 0.037f)) * 24;
					tail.ry = 14 * wave(a.t * 0.25f);
				});
			}
			case "propeller_cap" -> {
				int[][] cs = {RED, YELLOW, BLUE, GREEN};
				Rig.Paint pan = (s, x, y, iw, ih) -> {
					int k = s == Rig.U ? (x < iw / 2 ? 0 : 1) + (y < ih / 2 ? 0 : 2) : x < iw / 2 ? s == Rig.N ? 3 : s == Rig.S ? 0 : 1 : s == Rig.N ? 2 : s == Rig.S ? 1 : 0;
					return tone(cs[k], 0.58f + lit(s, x, y, iw, ih, k));
				};
				r.box(null0(w), -4.6f, -11, -4.6f, 4.6f, -7.2f, 4.6f, pan);
				r.box(null0(w), -3.6f, -12.2f, -3.6f, 3.6f, -11, 3.6f, pan);
				r.box(null0(w), -3.6f, -8.2f, -7.4f, 3.6f, -7.2f, -4.4f, cloth(BLUE, 0.56f, 3));
				Rig.Bone pr = r.bone(null, 0, -12.2f, 0);
				r.box(pr, -0.5f, -1.8f, -0.5f, 0.5f, 0.2f, 0.5f, cloth(STEEL, 0.6f, 2));
				Rig.Bone[] bl = {r.bone(pr, 0, -1.6f, 0, 18, 0, 0), r.bone(pr, 0, -1.6f, 0, -18, 180, 0)};
				for (int i = 0; i < 2; i++) {
					int[] c = i == 0 ? RED : YELLOW;
					r.box(bl[i], 0.3f, -0.25f, -0.9f, 4.6f, 0.25f, 0.9f, cloth(c, 0.66f, i));
				}
				r.box(pr, -0.7f, -2.4f, -0.7f, 0.7f, -1, 0.7f, 0.7f, cloth(GOLD, 0.7f, 1));
				w.moves.add(a -> pr.ry = -a.t * (14 + Math.min(30, Math.abs(a.tx) * 2)));
			}
			// ---------- Stirnbaender ----------
			case "sport", "rainbow_head", "ninja" -> {
				int[] hue = {0xFFF0445A, 0xFFF98A32, 0xFFFFD43A, 0xFF57CF58, 0xFF3CA6F5, 0xFF8C5CF0, 0xFFE85CC8};
				Map<Character, Integer> m = pal('w', WHITE[6], 'v', WHITE[4], 'u', WHITE[3], 'r', RED[4], 's', RED[3], 'b', BLUE[3], 'c', BLUE[2], 'k', BLACK[2], 'l', BLACK[3], 'j', BLACK[1], 'm', STEEL[5], 'n', STEEL[6], 'o', STEEL[3]);
				Rig.Img front, rest;
				if (id.equals("sport")) {
					front = Rig.Img.of(m, "wvwwwvwwvw", "rrrrwwrrrr", "bbbwbbwbbb", "uvuuvuuvuu");
					rest = Rig.Img.of(m, "wvwwwvwwvw", "rrsrrrrsrr", "bcbbbbcbbb", "uvuuvuuvuu");
				} else if (id.equals("ninja")) {
					front = Rig.Img.of(m, "srnnmmmors", "ssmmommoss", "srmoomkosr", "jsooooojss");
					rest = Rig.Img.of(m, "rsrrrsrrrr", "srrsrrrsrs", "ssrrssrrss", "jsssjsssjs");
				} else {
					front = band(10, 3, (s, x, y, iw, ih) -> y == 1 ? glow(hue[x * 7 / 10]) : hue[x * 7 / 10]);
					rest = front.flipX();
				}
				ring(w, null, 4.85f, 4.85f, -7.7f, 0.6f, 0.98f, front, rest, id.equals("rainbow_head") ? front : rest, rest);
				if (id.equals("ninja")) {
					r.box(null0(w), -1.1f, -7.5f, 4.9f, 1.1f, -5.3f, 6, cloth(RED, 0.5f, 4));
					for (int s = -1; s <= 1; s += 2) {
						Rig.Bone[] b = chain(w, null, 5, s * 0.5f, -6.3f, 5.8f, 0, 2, 0);
						for (int i = 0; i < 5; i++) {
							int q = i, side = s;
							r.plate(b[i], band(2, i == 4 ? 2 : 3, (d, x, y, iw, ih) -> q == 4 && y == 1 && x == 0 ? 0 : tone(RED, 0.56f - 0.06f * q + (x == 0 ? 0.08f : -0.1f) + (rnd(x, y, q) - 0.5f) * 0.14f)), -1, -0.3f, 0, 0.35f);
							w.moves.add(a -> {
								b[q].rx = (q == 0 ? 34 : -3) + a.tx * -0.25f + 9 * wave(a.t * 0.16f - q * 0.9f + side);
								b[q].rz = (q == 0 ? -side * 14 : 0) + a.tz * 0.35f + 4 * wave(a.t * 0.11f - q + side * 2);
							});
						}
					}
				}
			}
			case "halo", "seraph_halo", "broken_halo" -> {
				boolean holy = id.equals("seraph_halo"), dead = id.equals("broken_halo");
				Rig.Bone b = r.bone(null, 0, -12.5f, 0), spin = r.bone(b, 0, 0, 0);
				int n = 16;
				float rad = holy ? 4.6f : 4.9f;
				int[] c = dead ? BLACK : GOLD;
				for (int i = 0; i < n; i++) {
					if (dead && (i == 5 || i == 6)) {
						continue; // Bruchstelle
					}
					float a = i * 360f / n;
					int q = i;
					Rig.Bone s = r.bone(spin, (float) Math.sin(Math.toRadians(a)) * rad, 0, (float) Math.cos(Math.toRadians(a)) * rad, 0, a, 0);
					float half = rad * (float) Math.tan(Math.PI / n) + 0.12f;
					r.box(s, -half, -0.6f, -0.7f, half, 0.6f, 0.7f, 0.7f, (d, x, y, iw, ih) -> dead ? rnd(x + q * 3, y + d, 3) > 0.74f ? glow(0xFFFF4A2A) : tone(c, 0.3f + lit(d, x, y, iw, ih, q)) : glow(tone(GOLD, 0.82f + (d == Rig.U ? 0.15f : d == Rig.D ? -0.2f : 0) + (q % 4 == 0 ? 0.15f : 0))));
					if (dead) {
						s.y = (i == 4 ? -0.5f : i == 7 ? 0.6f : 0);
						s.rz = i == 4 ? 12 : i == 7 ? -14 : 0;
					}
				}
				if (holy) {
					Map<Character, Integer> m = pal('a', glow(0xFFFFF6C8), 'b', glow(0xFFFFE07E), 'c', glow(0xFFF3C552));
					Rig.Img big = Rig.Img.of(m, ".b.", "bab", "bab", ".a.", ".b.", ".c."), sm = Rig.Img.of(m, "b", "a", "c");
					Rig.Bone rays = r.bone(b, 0, 0, 0);
					for (int i = 0; i < 12; i++) {
						Rig.Img im = i % 3 == 0 ? big : sm;
						Rig.Bone s = r.bone(rays, 0, 0, 0, 0, i * 30, 0), f = r.bone(s, 0, 0, 5.4f, 90, 0, 0);
						r.plate(f, im, im, -im.w * 0.4f, 0, 0, 0.5f, 0.8f);
					}
					w.moves.add(a -> rays.ry = -a.t * 1.6f);
				}
				if (dead) {
					bits(w, 7, 5, 5, -12, -17, 0.5f, 0.014f, 0xFFFF5A2A, 0xFFFFA04A);
				}
				w.moves.add(a -> {
					b.y = -12.5f + 0.4f * wave(a.t * 0.08f);
					b.rx = (dead ? 8 : 0) + a.hx * 0.3f;
					b.rz = (dead ? 11 : 0) + a.hz * 0.3f;
					spin.ry = dead ? 20 : a.t * 1.2f;
				});
			}
			case "celestial_halo" -> {
				Rig.Bone b = r.bone(null, 0, -12.5f, 0);
				for (int i = 0; i < 24; i++) {
					float a = i * 15;
					int col = glow(i % 2 == 0 ? 0xFFB8C4FF : 0xFF7C8CF0);
					Rig.Bone s = r.bone(b, (float) Math.sin(Math.toRadians(a)) * 5.4f, 0, (float) Math.cos(Math.toRadians(a)) * 5.4f, 0, a, 0);
					r.box(s, -0.5f, -0.2f, -0.2f, 0.5f, 0.2f, 0.2f, 0.5f, (d, x, y, iw, ih) -> col);
				}
				int[][] ps = {{0xFF8A4A18, 0xFFC4782E, 0xFFEBAA5A, 0xFFFFD898}, {0xFF1E4E9C, 0xFF2F7BD0, 0xFF5CB4F0, 0xFFB8ECFF}, {0xFF6A2C7E, 0xFF9C4CB0, 0xFFD07CDC, 0xFFF6BDF8}};
				float[] sz = {1.6f, 1.2f, 1};
				for (int i = 0; i < 3; i++) {
					int q = i;
					Rig.Bone o = r.bone(b, 0, 0, 0), p = r.bone(o, 0, 0, 5.4f);
					r.box(p, -sz[i], -sz[i], -sz[i], sz[i], sz[i], sz[i], 0.8f, (d, x, y, iw, ih) -> tone(ps[q], 0.55f + lit(d, x, y, iw, ih, q) * 1.6f + (y % 2 == 0 ? 0.14f : -0.1f)));
					if (i == 0) {
						Map<Character, Integer> m = pal('a', 0xFFF3D9A4, 'b', 0xFFC99A58);
						Rig.Img rg = Rig.Img.of(m, ".bbbb.", "ba..ab", "b....b", "b....b", "ba..ab", ".bbbb.");
						r.plate(r.bone(p, 0, 0, 0, 78, 0, 12), rg, rg, -2.7f, -2.7f, 0, 0.3f, 0.9f);
					}
					w.moves.add(a -> {
						o.ry = q * 120 + a.t * (2.2f + q * 0.5f);
						p.ry = a.t * 3;
					});
				}
				Map<Character, Integer> m = pal('y', glow(0xFFFFE9A0), 'w', glow(0xFFFFFFFF));
				Rig.Img st = Rig.Img.of(m, "..w..", "..y..", "wywyw", "..y..", "..w..");
				Rig.Bone star = r.bone(b, 0, 0, 0);
				r.plate(star, st, st, -1.7f, -1.7f, 0, 0.4f, 0.68f);
				w.moves.add(a -> {
					b.rx = 12 + a.hx * 0.3f;
					b.rz = 8 + a.hz * 0.3f;
					star.ry = a.t * 3;
					star.scale = 1 + 0.14f * wave(a.t * 0.2f);
				});
			}
			// ---------- Hals ----------
			case "scarf", "crimson_scarf" -> {
				boolean red = id.equals("crimson_scarf");
				int[] c = red ? RED : WHITE, d2 = red ? GOLD : BLUE;
				Rig.Paint wool = (s, x, y, iw, ih) -> tone(c, (red ? 0.5f : 0.74f) + lit(s, x, y, iw, ih, 3) * 0.8f + (x % 2 == 0 ? 0.08f : -0.09f));
				Rig.Bone b = r.bone(null, 0, 0, 0);
				r.box(b, -4.7f, -1.3f, -3, 4.7f, 0.9f, 3, wool);
				r.box(b, -4.3f, 0.5f, -3.5f, 4.3f, 2.2f, 3.3f, wool);
				r.box(b, 1, 0.4f, -4.2f, 3.6f, 2.9f, -3, wool);
				float[][] at = {{2.2f, 2.4f, -3.5f}, {-2, 1.6f, 3.5f}};
				for (int k = 0; k < 2; k++) {
					int n = k == 0 ? 3 : 4, kk = k;
					Rig.Bone[] t = chain(w, b, n, at[k][0], at[k][1], at[k][2], 0, 2.7f, 0);
					for (int i = 0; i < n; i++) {
						int q = i;
						r.plate(t[i], band(3, i == n - 1 ? 4 : 3, (s, x, y, iw, ih) -> ih == 4 && y == 3 ? x == 1 ? 0 : tone(d2, 0.7f) : ih == 4 && y == 1 ? tone(d2, 0.66f) : tone(c, (red ? 0.5f : 0.74f) + (x == 0 ? 0.1f : x == 2 ? -0.12f : 0) + ((y + q * 3) % 2 == 0 ? 0.05f : -0.05f))), -1.5f, -0.2f, 0, 0.9f);
						w.moves.add(a -> {
							t[q].rx = (kk == 0 ? q == 0 ? -4 : 1 : q == 0 ? 10 : 2) + (kk == 0 ? -1 : 1) * Math.max(0, kk == 0 ? -a.tx : a.tx) * 0.5f + 3 * wave(a.t * 0.1f - q);
							t[q].rz = (q == 0 ? kk == 0 ? -6 : 5 : 0) + a.tz * 0.4f + 2 * wave(a.t * 0.08f - q);
						});
					}
				}
			}
			case "star_chain", "glass_medallion", "jingle_bell" -> {
				Rig.Bone b = r.bone(null, 0, 0, -2.75f);
				boolean bell = id.equals("jingle_bell"), glass = id.equals("glass_medallion");
				Map<Character, Integer> m = pal('a', glass ? STEEL[5] : GOLD[5], 'b', glass ? STEEL[3] : GOLD[3], 'r', RED[4], 's', RED[2], 't', RED[5]);
				Rig.Img ch = bell ? Rig.Img.of(m, "rstr..rtsr", ".rrsttsrr.", "...rssr...") : Rig.Img.of(m, "a........a", "b........b", ".a......a.", ".b......b.", "..ab..ba..", "...a..a...", "....ba....");
				r.plate(b, ch, ch, -5 * 0.8f, 0, 0, 0.5f, 0.8f);
				if (!bell) {
					for (int s = -1; s <= 1; s += 2) {
						r.box(null0(w), s * 3.7f - 0.4f, -0.4f, -2.8f, s * 3.7f + 0.4f, 0.4f, 2.7f, 0.8f, (d, x, y, iw, ih) -> x % 2 == 0 ? m.get('a') : m.get('b'));
					}
				}
				Rig.Bone p = r.bone(b, 0, bell ? 1.8f : 5, 0);
				if (bell) {
					for (int s = -1; s <= 1; s += 2) {
						Rig.Img bow = Rig.Img.of(m, ".rrr", "rtrr", "strr", ".ssr");
						r.plate(r.bone(p, 0, -0.4f, -0.4f, 0, s * 16, s * 8), s < 0 ? bow : bow.flipX(), s < 0 ? bow : bow.flipX(), s < 0 ? -3.6f : 0, -1.8f, 0, 0.9f, 0.9f);
						r.plate(r.bone(p, s * 0.6f, 0.8f, -0.2f, 0, 0, -s * 22), band(2, 3, (d, x, y, iw, ih) -> tone(RED, 0.6f - 0.14f * y)), null, -0.9f, 0, 0, 0.5f, 0.9f);
					}
					r.box(p, -1.5f, 0, -1.9f, 1.5f, 2.8f, 0.9f, (d, x, y, iw, ih) -> d != Rig.U && d != Rig.D && y == ih - 1 ? tone(GOLD, 0.12f) : tone(GOLD, 0.66f + lit(d, x, y, iw, ih, 1)));
					r.box(p, -0.9f, 2.6f, -1.3f, 0.9f, 3.3f, 0.3f, cloth(GOLD, 0.3f, 3));
				} else if (glass) {
					Map<Character, Integer> g = pal('k', STEEL[2], 'm', STEEL[5], 'n', STEEL[6], 'i', 0xFF8FC4DC, 'j', 0xFFC8EAF6, 'w', glow(0xFFFFFFFF), 'x', 0xFF6DA6C4);
					Rig.Img me = Rig.Img.of(g, ".mnnm.", "mjjwim", "njwwin", "mjiixm", "kiixxk", ".kmmk.");
					r.plate(p, me, me, -2.7f, -0.3f, 0, 1.1f, 0.9f);
				} else {
					Map<Character, Integer> g = pal('a', GOLD[6], 'b', GOLD[5], 'c', GOLD[4], 'd', GOLD[2], 'w', glow(0xFFBFF0FF));
					Rig.Img st = Rig.Img.of(g, "...a...", "...b...", "aabwbcc", ".bwwwc.", "..bwc..", ".bc.cd.", ".c...d.");
					r.plate(p, st, st, -2.6f, -0.6f, 0, 0.9f, 0.75f);
				}
				w.moves.add(a -> {
					p.rz = a.tz * 0.9f + 3 * wave(a.t * 0.07f);
					p.rx = Math.min(0, -Math.abs(a.tx) * 0.9f);
				});
			}
			// ---------- Arm ----------
			case "glow", "gold", "rainbow_band", "red", "spikes" -> {
				Rig.Bone b = r.bone(null, -1, 0, 0);
				int[] hue = {0xFFF0445A, 0xFFF98A32, 0xFFFFD43A, 0xFF57CF58, 0xFF3CA6F5, 0xFF8C5CF0};
				Map<Character, Integer> m = pal('a', GOLD[6], 'b', GOLD[5], 'c', GOLD[4], 'd', GOLD[3], 'e', GOLD[2], 'x', glow(0xFF7CF0FF), 'y', glow(0xFFE0FFFF), 'r', RED[4], 's', RED[3], 't', RED[5], 'w', WHITE[6], 'v', WHITE[4], 'k', BLACK[2], 'l', BLACK[3], 'j', BLACK[1], 'm', STEEL[5], 'n', STEEL[3], 'o', glow(0xFF3AB8FF), 'p', glow(0xFFA8ECFF), 'q', glow(0xFF1A7CE0));
				Rig.Img im = switch (id) {
					case "glow" -> Rig.Img.of(m, "jkkjk", "ppopp", "oqoqo", "ppopp", "kjkkj");
					case "gold" -> Rig.Img.of(m, "abbab", "cdydc", "bxyxb", "dcxce", "edded");
					case "red" -> Rig.Img.of(m, "wvwwv", "trrts", "rwwwr", "srrss", "vwvvw");
					case "spikes" -> Rig.Img.of(m, "kljkl", "lkklk", "jkljk", "klkkj");
					default -> band(5, 6, (s, x, y, iw, ih) -> x % 2 == 0 ? hue[y] : glow(hue[y]));
				};
				ring(w, b, 2.6f, 2.6f, 5.4f, 0.6f, 1.06f, im);
				if (id.equals("spikes")) {
					for (int i = 0; i < 4; i++) {
						for (int j = 0; j < 2; j++) {
							for (int k = 0; k < 2; k++) {
								Rig.Bone q = r.bone(b, 0, 0, 0, 0, i * 90, 0);
								float x = -1.5f + j * 2 + (k == 0 ? 0 : 1), y = 6.5f + k * 2;
								r.box(q, x - 0.5f, y - 0.5f, -3.7f, x + 0.5f, y + 0.5f, -2.8f, 0.5f, cloth(STEEL, 0.6f, i + j));
								r.box(q, x - 0.25f, y - 0.25f, -4.5f, x + 0.25f, y + 0.25f, -3.6f, 0.5f, cloth(STEEL, 0.9f, i + j));
							}
						}
					}
				}
			}
			default -> {
				return shoes(id, w) || back(id, w) || RigGear.build(id, w) || RigAura.build(id, w);
			}
		}
		return true;
	}

	// ---------- Schuhe: Bein x -2..2, y bis 12, z -2..2; aussen = -x (rechtes Bein, das linke ist gespiegelt) ----------

	/** Schaft, Spitze und Sohle; top = Oberkante des Schafts. */
	static void boot(Wear w, float top, Rig.Paint shaft, Rig.Paint toe, Rig.Paint sole) {
		Rig.Bone b = null0(w);
		w.rig.box(b, -2.35f, top, -2.35f, 2.35f, 11.2f, 2.4f, shaft);
		w.rig.box(b, -2.3f, 9.3f, -3.7f, 2.3f, 11.2f, -2.2f, toe);
		w.rig.box(b, -2.5f, 11.1f, -3.9f, 2.5f, 12.1f, 2.6f, sole);
	}

	private static boolean shoes(String id, Wear w) {
		Rig r = w.rig;
		Rig.Bone o = null0(w);
		switch (id) {
			case "dark_boots" -> {
				Rig.Paint hide = (s, x, y, iw, ih) -> s != Rig.U && y == 1 && ih > 3 ? tone(PURPLE, 0.62f) : tone(BLACK, 0.34f + lit(s, x, y, iw, ih, 4) * 1.3f);
				boot(w, 5.8f, hide, (s, x, y, iw, ih) -> tone(BLACK, 0.44f + lit(s, x, y, iw, ih, 5)), (s, x, y, iw, ih) -> (x + s) % 3 == 1 ? glow(0xFF9A4CFF) : tone(BLACK, 0.12f));
				Map<Character, Integer> m = pal('m', STEEL[5], 'n', STEEL[6], 'o', STEEL[3], 'g', glow(0xFFC48CFF), 'h', glow(0xFF7A2CE0));
				r.plate(r.bone(o, 0, 7.2f, -2.6f), Rig.Img.of(m, "nmmm", "m..o", "mooo"), -2, -1.5f, 0, 0.6f);
				r.plate(r.bone(o, 0, 9.2f, -2.7f), Rig.Img.of(m, ".g.", "ghg", ".h."), null, -1.5f, -1, 0, 0.5f, 0.7f);
				for (int i = 0; i < 3; i++) { // Stacheln aussen
					r.box(r.bone(o, -2.3f, 7 + i * 1.5f, 0.4f, 0, 0, -18), -1.5f, -0.35f, -0.35f, 0.2f, 0.35f, 0.35f, 0.7f, cloth(PURPLE, 0.6f + 0.1f * i, i));
				}
			}
			case "santa_boots" -> {
				boot(w, 6.4f, (s, x, y, iw, ih) -> tone(BLACK, 0.34f + lit(s, x, y, iw, ih, 4) * 1.2f + (x == 1 && s == Rig.N ? 0.16f : 0)), (s, x, y, iw, ih) -> tone(BLACK, 0.5f + lit(s, x, y, iw, ih, 5) * 1.3f), cloth(BLACK, 0.12f, 6));
				r.box(o, -3, 4.6f, -3, 3, 6.9f, 3, (s, x, y, iw, ih) -> tone(WHITE, 0.78f + lit(s, x, y, iw, ih, 1) + (rnd(x / 2, y, s) - 0.5f) * 0.28f));
				int[] belt = {0xFF2C1A10, 0xFF4A2C1A, 0xFF6B4026, 0xFF8A5734};
				r.box(o, -2.6f, 8, -2.6f, 2.6f, 9, 2.65f, cloth(belt, 0.6f, 2));
				Map<Character, Integer> m = pal('g', GOLD[5], 'h', GOLD[6], 'd', GOLD[2]);
				r.plate(r.bone(o, 0, 8.5f, -2.8f), Rig.Img.of(m, "hgg", "g.d", "gdd"), null, -1.35f, -1.35f, 0, 0.5f, 0.9f);
			}
			case "frost_boots" -> {
				boot(w, 6, (s, x, y, iw, ih) -> tone(ICE, 0.46f + lit(s, x, y, iw, ih, 4) * 1.3f + (x + y & 3) * 0.05f), cloth(ICE, 0.62f, 5), (s, x, y, iw, ih) -> glow(x % 2 == 0 ? 0xFF7CE0FF : 0xFFC8F6FF));
				r.box(o, -2.8f, 5, -2.8f, 2.8f, 6.3f, 2.8f, cloth(WHITE, 0.86f, 1));
				float[][] q = {{-2.2f, 9.6f, 1, 62, 3}, {-2.3f, 8.2f, -0.6f, 48, 3.6f}, {-2, 7, 1.2f, 34, 2.8f}, {-1.2f, 10, -3, 30, 2}};
				for (int i = 0; i < q.length; i++) {
					int k = i;
					Rig.Bone b = r.bone(o, q[i][0], q[i][1], q[i][2], i == 3 ? -40 : 0, 0, -q[i][3]);
					r.box(b, -0.55f, -q[i][4], -0.55f, 0.55f, 0.3f, 0.55f, 0.8f, (s, x, y, iw, ih) -> y == 0 ? glow(0xFFFFFFFF) : tone(ICE, 0.86f - 0.14f * y + 0.05f * k));
				}
				bits(w, 4, 3.5f, 3.5f, 6, 12, 0.5f, 0.012f, 0xFFFFFFFF, 0xFFA8ECFF);
			}
			case "rocket_boots" -> {
				boot(w, 6.2f, (s, x, y, iw, ih) -> ih > 3 && y == 1 && s != Rig.U ? 0xFFF08A2A : ih > 3 && y == 3 && s == Rig.N ? glow(0xFF6CE4FF) : tone(STEEL, 0.72f + lit(s, x, y, iw, ih, 4) - (x == 0 || x == iw - 1 ? 0.1f : 0)), (s, x, y, iw, ih) -> tone(STEEL, 0.86f + lit(s, x, y, iw, ih, 5)), cloth(STEEL, 0.14f, 3));
				r.box(o, -2.6f, 5.4f, -2.6f, 2.6f, 6.5f, 2.6f, cloth(BLACK, 0.4f, 1));
				float[][] at = {{-3.2f, 0.4f}, {0, 3.2f}};
				for (float[] p : at) {
					r.box(o, p[0] - 0.9f, 6.8f, p[1] - 0.9f, p[0] + 0.9f, 10, p[1] + 0.9f, (s, x, y, iw, ih) -> y == 1 ? 0xFFF08A2A : tone(STEEL, 0.66f + lit(s, x, y, iw, ih, 7)));
					r.box(o, p[0] - 0.6f, 10, p[1] - 0.6f, p[0] + 0.6f, 10.7f, p[1] + 0.6f, 0.6f, cloth(STEEL, 0.2f, 2));
					Rig.Bone f = r.bone(o, p[0], 10.6f, p[1]);
					RigFx.jet(w, f, 0, 0, 0, 7, 13, 0.3f, 0xFFD83A12, 0xFFFF7A1A, 0xFFFFC04A, 0xFFFFF6D8);
					w.moves.add(a -> {
						f.scale = 0.8f + 0.25f * wave(a.t * 1.1f + p[0]) * wave(a.t * 0.7f);
						f.ry = a.t * 9;
					});
				}
			}
			case "butterfly_sneakers", "glass_sneakers" -> {
				boolean fly = id.startsWith("b");
				int[] c = fly ? BLUE : WHITE;
				Rig.Paint mesh = (s, x, y, iw, ih) -> ih > 1 && y == ih - 1 && s != Rig.U ? tone(WHITE, 0.9f) : (fly || s != Rig.N) && s != Rig.U && (x + y) % 3 == 0 ? tone(fly ? SKY : STEEL, fly ? 0.7f : 0.6f) : tone(c, (fly ? 0.5f : 0.84f) + lit(s, x, y, iw, ih, 4));
				boot(w, 8.6f, mesh, (s, x, y, iw, ih) -> tone(WHITE, 0.86f + lit(s, x, y, iw, ih, 5)), (s, x, y, iw, ih) -> fly ? x % 3 == 0 ? glow(0xFF5CC8FF) : tone(WHITE, 0.94f) : glow(x % 2 == 0 ? 0xFFE4FBFF : 0xFFA4E2FF));
				r.box(o, -2, 7.8f, -2.1f, 2, 8.8f, 2.2f, cloth(fly ? WHITE : BLACK, fly ? 0.84f : 0.36f, 2));
				// Zunge und Schnuersenkel
				r.box(r.bone(o, 0, 8.9f, -2.5f, 24, 0, 0), -1.3f, -1.9f, -0.35f, 1.3f, 1, 0.35f, cloth(fly ? SKY : STEEL, 0.55f, 1));
				for (int i = 0; i < 2; i++) {
					r.box(o, -1.6f, 9 + i * 0.95f - 0.25f, -2.95f - i * 0.5f, 1.6f, 9 + i * 0.95f + 0.25f, -2.5f - i * 0.5f, 0.8f, cloth(fly ? WHITE : BLACK, fly ? 0.95f : 0.4f, 3));
				}
				if (fly) {
					Map<Character, Integer> m = pal('k', 0xFF0B1740, 'b', 0xFF1E7BE0, 'c', glow(0xFF5CC0FF), 'd', glow(0xFFC8F0FF));
					Rig.Img wing = Rig.Img.of(m, "..kkk", ".kcdk", "kbccb", ".kbbk", "..kck", "...k.");
					for (int i = 0; i < 2; i++) {
						Rig.Bone b = r.bone(o, -2.5f, 9.3f, 0.6f + i * 0.4f);
						int q = i;
						r.plate(b, wing.flipX(), wing.flipX(), 0, -3.4f, 0, 0.2f, 0.7f);
						w.moves.add(a -> b.ry = 130 + q * 50 + (q == 0 ? 1 : -1) * 22 * wave(a.t * 0.3f));
					}
				} else {
					Map<Character, Integer> m = pal('w', glow(0xFFF0FDFF), 'b', glow(0xFF9ADCFF));
					Rig.Img st = Rig.Img.of(m, ".w.", "wbw", "b.b");
					r.plate(r.bone(o, -2.5f, 9.8f, 0.3f, 0, 90, 0), st, st, -1.2f, -1.2f, 0, 0.4f, 0.8f);
				}
			}
			case "duck_slippers" -> {
				Rig.Paint down = (s, x, y, iw, ih) -> tone(YELLOW, 0.6f + lit(s, x, y, iw, ih, 3));
				boot(w, 9.2f, down, down, cloth(new int[]{0xFF8A3A08, 0xFFB8500C, 0xFFDE6C14, 0xFFF5882A, 0xFFFFA650}, 0.55f, 2));
				r.box(o, -2.1f, 7.6f, -5.4f, 2.1f, 11.1f, -2, (s, x, y, iw, ih) -> s == Rig.N && y == 1 && (x == 0 || x == iw - 1) ? 0xFF14110E : s == Rig.N && y == 0 && (x == 0 || x == iw - 1) ? 0xFFFFFFFF : down.at(s, x, y, iw, ih));
				r.box(o, -1.5f, 9.6f, -7, 1.5f, 10.4f, -5.2f, cloth(new int[]{0xFFB8500C, 0xFFDE6C14, 0xFFF5882A, 0xFFFFA650}, 0.7f, 4));
				Rig.Bone jaw = r.bone(o, 0, 10.4f, -5.3f);
				r.box(jaw, -1.2f, 0, -1.4f, 1.2f, 0.6f, 0.2f, cloth(new int[]{0xFF8A3A08, 0xFFB8500C, 0xFFDE6C14}, 0.6f, 4));
				w.moves.add(a -> jaw.rx = 12 + 12 * wave(a.t * 0.2f));
				Map<Character, Integer> t = pal('y', YELLOW[4], 'l', YELLOW[5]);
				r.plate(r.bone(o, 0, 7.7f, -3.8f), Rig.Img.of(t, "l.y", ".yl", ".y."), null, -1.2f, -2, 0, 0.7f, 0.8f);
				r.box(r.bone(o, 0, 9.4f, 2.3f, 30, 0, 0), -1, -0.8f, 0, 1, 0.6f, 1.7f, down);
			}
			case "sakura_slippers" -> {
				boot(w, 9, (s, x, y, iw, ih) -> tone(PINK, 0.72f + lit(s, x, y, iw, ih, 3)), (s, x, y, iw, ih) -> tone(PINK, 0.86f + lit(s, x, y, iw, ih, 5)), cloth(new int[]{0xFF5A3322, 0xFF7A4A30, 0xFF9A6644, 0xFFB98660}, 0.62f, 2));
				r.box(o, -2.6f, 8.3f, -2.5f, 2.6f, 9.4f, 2.7f, cloth(WHITE, 0.9f, 1));
				Rig.Img big = flower(PINK, 0xFFFFD86A, 0), sm = flower(PINK, 0xFFFFD86A, 1);
				r.plate(r.bone(o, 0.2f, 9.6f, -3.7f, -22, 0, 10), big, big, -2, -2, 0, 0.6f, 0.8f);
				r.plate(r.bone(o, -2.6f, 9.9f, 0.5f, 0, 90, 0), sm, sm, -1.5f, -1.5f, 0, 0.5f, 0.75f);
				bits(w, 4, 3.6f, 3.6f, 7, 12, 0.6f, 0.01f, 0xFFF6AEC2, 0xFFFFDCE6);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ---------- Ruecken ----------

	private static boolean back(String id, Wear w) {
		Rig r = w.rig;
		switch (id) {
			case "kitsune_tails" -> {
				int n = 5;
				float[] wide = {0.8f, 1.2f, 1.7f, 2, 1.8f, 1.2f, 0.6f};
				for (int k = 0; k < n; k++) {
					float f = k - (n - 1) / 2f;
					Rig.Bone[] b = chain(w, null, 7, f * 0.5f, 10.6f, 2 + (k % 2) * 0.4f, 0, 0, 2.7f);
					for (int i = 0; i < 7; i++) {
						int q = i, kk = k;
						float h = wide[i];
						r.box(b[i], -h, -h, -0.4f, h, h, 2.8f, (s, x, y, iw, ih) -> tone(q >= 5 ? RED : WHITE, (q >= 5 ? 0.62f - 0.14f * (q - 5) : 0.94f - 0.05f * q) + lit(s, x, y, iw, ih, q + kk * 7) - (q == 4 && rnd(x, y, s + kk) > 0.6f ? 0.3f : 0)));
						w.moves.add(a -> {
							float go = wave(a.t * 0.075f - q * 0.75f + kk * 0.9f);
							b[q].rx = (q == 0 ? 48 - Math.abs(f) * 3 : q < 4 ? 9 : -14) + 4 * go + a.tx * 0.25f;
							b[q].rz = q == 0 ? f * 33 : 0;
							b[q].ry = f * 2 + 5 * wave(a.t * 0.06f - q * 0.6f + kk) + a.tz * 0.3f;
						});
					}
				}
			}
			case "duck_ring" -> {
				Rig.Bone b = r.bone(null, 0, 9.4f, 0);
				int n = 12;
				for (int i = 0; i < n; i++) {
					double a = i * Math.PI * 2 / n;
					int q = i;
					Rig.Bone s = r.bone(b, (float) Math.sin(a) * 6.3f, 0, (float) Math.cos(a) * 5.2f, 0, (float) Math.toDegrees(Math.atan2(Math.sin(a) * 5.2f, Math.cos(a) * 6.3f)), 0);
					r.box(s, -1.8f, -1.6f, -1.3f, 1.8f, 1.6f, 1.3f, (d, x, y, iw, ih) -> tone(q % 3 == 0 ? WHITE : YELLOW, (q % 3 == 0 ? 0.9f : 0.64f) + lit(d, x, y, iw, ih, q)));
				}
				Rig.Bone neck = r.bone(b, 0, -1.4f, -6.2f), head = r.bone(neck, 0, -2.6f, -0.2f);
				r.box(neck, -1.3f, -2.6f, -1.2f, 1.3f, 0.6f, 1.2f, cloth(YELLOW, 0.62f, 2));
				r.box(head, -2, -3.4f, -2.2f, 2, 0.4f, 1.8f, (d, x, y, iw, ih) -> (d == Rig.W || d == Rig.E) && y == 1 && (d == Rig.W ? x == 1 : x == iw - 2) || d == Rig.N && y == 1 && (x == 0 || x == iw - 1) ? 0xFF14110E : tone(YELLOW, 0.66f + lit(d, x, y, iw, ih, 4)));
				r.box(head, -1.4f, -1.6f, -4, 1.4f, -0.5f, -2, cloth(new int[]{0xFFB8500C, 0xFFDE6C14, 0xFFF5882A, 0xFFFFA650}, 0.66f, 4));
				r.box(r.bone(b, 0, -1.2f, 6.2f, 34, 0, 0), -1.2f, -0.8f, -0.4f, 1.2f, 0.6f, 2, cloth(YELLOW, 0.7f, 3));
				w.moves.add(a -> {
					b.rx = 2.5f * wave(a.t * 0.07f) + a.tx * 0.15f;
					b.rz = 2.5f * wave(a.t * 0.09f + 1) + a.tz * 0.15f;
					head.ry = 9 * wave(a.t * 0.05f);
					head.rx = a.tx * 0.3f;
				});
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Fester Knochen im Ursprung (einer je Modell genuegt). */
	static Rig.Bone null0(Wear w) {
		for (Rig.Bone b : w.rig.bones) {
			if (b.up == null && b.i == 77) {
				return b;
			}
		}
		Rig.Bone b = w.rig.bone(null, 0, 0, 0);
		b.i = 77;
		return b;
	}
}
