package dev.jenoxx.client;

import static dev.jenoxx.client.RigWear.*;

import java.util.Map;

/** Auren im Pixel-Stil: kleine Modelle, die um den Koerper kreisen, fallen und aufsteigen. Koerpermitte y = 6, Fuesse y = 24. */
final class RigAura {
	private RigAura() {}

	private static final float TAU = (float) (Math.PI * 2), FLOOR = 23.7f;
	private static final int[] ORANGE = {0xFF8A3A08, 0xFFB4500C, 0xFFDA6C14, 0xFFF38A28, 0xFFFFA84C, 0xFFFFC47C, 0xFFFFE0B0};
	private static final int[] MOSS = {0xFF1E3A12, 0xFF2F561A, 0xFF447524, 0xFF5F9630, 0xFF80B542, 0xFFA6D05E, 0xFFCDE88A};

	private interface Path {
		/** Ort (x, y, z) zur Zeit u. */
		void at(float u, float[] p);
	}

	private static float cos(float x) {
		return (float) Math.cos(x);
	}

	/** Bilder kreisen um den Koerper, wippen und drehen sich dabei. */
	private static void orbit(Wear w, Rig.Img[] im, int n, float r, float y0, float bob, float speed, float spin, float thick, float cell) {
		for (int i = 0; i < n; i++) {
			int q = i;
			Rig.Img m = im[i % im.length];
			Rig.Bone b = w.rig.bone(null, 0, 0, 0);
			w.rig.plate(b, m, m, -m.w * cell / 2, -m.h * cell / 2, 0, thick, cell);
			w.moves.add(a -> {
				float k = a.t() * speed + q * TAU / n;
				b.x = cos(k) * r;
				b.z = wave(k) * r;
				b.y = y0 + bob * wave(a.t() * 0.07f + q * 1.7f) + (q % 3 - 1) * bob;
				b.ry = spin == 0 ? 90 - (float) Math.toDegrees(k) : a.t() * spin + q * 50;
				b.rz = 10 * wave(a.t() * 0.09f + q);
				b.scale = 0.92f + 0.14f * wave(a.t() * 0.16f + q * 2);
			});
		}
	}

	/** Bilder fallen (y0 &lt; y1) oder steigen (y0 &gt; y1) und taumeln dabei. */
	private static void fall(Wear w, Rig.Img[] im, int n, float r0, float r1, float y0, float y1, float speed, float swing, float tumble, float thick, float cell) {
		for (int i = 0; i < n; i++) {
			int q = i;
			Rig.Img m = im[i % im.length];
			Rig.Bone b = w.rig.bone(null, 0, 0, 0);
			w.rig.plate(b, m, m, -m.w * cell / 2, -m.h * cell / 2, 0, thick, cell);
			float at = (i + rnd(i, 1, 5) * 0.6f) / n, ang = i * 2.4f + rnd(i, 2, 5), r = r0 + (r1 - r0) * rnd(i, 3, 5), v = speed * (0.8f + 0.4f * rnd(i, 4, 5));
			w.moves.add(a -> {
				float u = (a.t() * v + at) % 1, s = wave(a.t() * 0.08f + q * 2);
				b.x = cos(ang + u * 1.2f) * r + swing * s;
				b.z = wave(ang + u * 1.2f) * r + swing * 0.6f * wave(a.t() * 0.065f + q);
				b.y = y0 + (y1 - y0) * u;
				b.rz = 34 * s * Math.min(1, swing);
				b.ry = a.t() * tumble * 0.6f + q * 70;
				b.rx = a.t() * tumble + q * 40;
				b.scale = Math.min(1, Math.min(u, 1 - u) * 7) + 0.01f;
			});
		}
	}

	/** Sterne blitzen an wechselnden Stellen auf. */
	private static void twinkle(Wear w, Rig.Img[] im, int n, float r0, float r1, float y0, float y1, float speed, float cell) {
		for (int i = 0; i < n; i++) {
			int q = i;
			Rig.Img m = im[i % im.length];
			Rig.Bone b = w.rig.bone(null, 0, 0, 0), b2 = w.rig.bone(b, 0, 0, 0, 0, 90, 0);
			w.rig.plate(b, m, m, -m.w * cell / 2, -m.h * cell / 2, 0, 0.35f, cell);
			w.rig.plate(b2, m, m, -m.w * cell / 2, -m.h * cell / 2, 0, 0.35f, cell);
			w.moves.add(a -> {
				float life = a.t() * speed + rnd(q, 9, 1) * 9;
				int g = (int) life;
				float u = life - g, k = rnd(q, g, 2) * TAU, r = r0 + (r1 - r0) * rnd(q, g, 3);
				b.x = cos(k) * r;
				b.z = wave(k) * r;
				b.y = y0 + (y1 - y0) * rnd(q, g, 4) - u * 2;
				b.scale = (float) Math.sin(u * Math.PI) + 0.01f;
				b.ry = a.t() * 4 + q * 30;
			});
		}
	}

	/** Ring aus Stuecken auf dem Boden oder in der Luft. */
	private static Rig.Bone ground(Wear w, int n, float r, float y, float wide, float high, float speed, Rig.Paint c) {
		Rig.Bone b = w.rig.bone(null, 0, y, 0);
		for (int i = 0; i < n; i++) {
			int q = i;
			w.rig.box(w.rig.bone(b, 0, 0, 0, 0, i * 360f / n, 0), -wide / 2, -high, -r - 0.5f, wide / 2, 0, -r + 0.5f, (s, x, yy, iw, ih) -> c.at(s, x + q * 7, yy, iw, ih));
		}
		w.moves.add(a -> b.ry = a.t() * speed);
		return b;
	}

	/** Kette aus n Gliedern auf einem Weg; Glied 0 ist vorn und schaut nach -z. */
	private static Rig.Bone[] follow(Wear w, int n, float gap, float speed, Path path) {
		Rig.Bone[] b = new Rig.Bone[n];
		float[] p = new float[3], q = new float[3];
		for (int i = 0; i < n; i++) {
			b[i] = w.rig.bone(null, 0, 0, 0);
			int k = i;
			w.moves.add(a -> {
				float u = a.t() * speed - k * gap;
				path.at(u, p);
				path.at(u + 0.02f, q);
				float dx = q[0] - p[0], dy = q[1] - p[1], dz = q[2] - p[2], l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-5f;
				b[k].x = p[0];
				b[k].y = p[1];
				b[k].z = p[2];
				b[k].ry = (float) Math.toDegrees(Math.atan2(-dx, -dz));
				b[k].rx = (float) Math.toDegrees(Math.asin(dy / l));
			});
		}
		return b;
	}

	private static void butterfly(Wear w, int i, int n, float r, float y0, int edge, int dark, int main, int shine) {
		Rig.Img im = Rig.Img.of(pal('k', edge, 'a', dark, 'b', main, 'c', shine), ".kkk", "kbck", "kabk", ".kk.", "kbk.", ".k..");
		Rig.Bone b = w.rig.bone(null, 0, 0, 0);
		w.rig.box(b, -0.25f, -0.25f, -1.4f, 0.25f, 0.25f, 1.4f, (s, x, y, iw, ih) -> edge);
		for (int s = -1; s <= 1; s += 2) {
			int q = s;
			Rig.Bone wing = w.rig.bone(b, 0, 0, -1.2f), f = w.rig.bone(wing, 0, 0, 0, 90, 0, 0);
			w.rig.plate(f, s > 0 ? im : im.flipX(), s > 0 ? im : im.flipX(), s > 0 ? 0 : -2.8f, -0.6f, 0, 0.25f, 0.7f);
			w.moves.add(a -> wing.rz = -q * (22 + 48 * wave(a.t() * 0.6f + i * 1.9f)));
		}
		w.moves.add(a -> {
			float k = a.t() * (0.03f + 0.004f * (i % 3)) + i * TAU / n;
			b.x = cos(k) * (r + 2 * wave(a.t() * 0.05f + i));
			b.z = wave(k) * (r + 2 * wave(a.t() * 0.05f + i));
			b.y = y0 + 5.5f * wave(a.t() * 0.045f + i * 2.1f) + 0.7f * wave(a.t() * 0.6f + i * 1.9f);
			b.ry = -(float) Math.toDegrees(k) + 180;
			b.rx = -16;
		});
	}

	private static Rig.Img heart(int a, int b, int c, int h) {
		return Rig.Img.of(pal('a', a, 'b', b, 'c', c, 'h', h), ".bb.bb.", "bhhbbba", "bhbbbba", "bbbbbba", ".bbbba.", "..bba..", "...a...");
	}

	private static Rig.Img feather(int a, int b, int c, int q) {
		return Rig.Img.of(pal('a', a, 'b', b, 'c', c, 'q', q), "...aa", "..aqa", ".aaqb", ".abqb", "aaqbb", "abqb.", "bbqc.", ".bqc.", "..q..");
	}

	private static Rig.Img flake(int a, int b) {
		return Rig.Img.of(pal('a', glow(a), 'b', glow(b)), "a..a..a", ".a.b.a.", "..aba..", "abbabba", "..aba..", ".a.b.a.", "a..a..a");
	}

	static boolean build(String id, Wear w) {
		Rig r = w.rig;
		switch (id) {
			case "hearts" -> {
				orbit(w, new Rig.Img[]{heart(0xFFB01848, 0xFFF0386A, 0, 0xFFFFC2D2), heart(0xFFD0507C, 0xFFFF86AC, 0, 0xFFFFFFFF)}, 7, 10.5f, 5, 3.4f, 0.035f, 0, 1.3f, 0.75f);
				fall(w, new Rig.Img[]{Rig.Img.of(pal('a', glow(0xFFFF6A94), 'h', glow(0xFFFFD0DC)), "a.a", "aha", ".a.")}, 8, 5, 11, 20, -12, 0.008f, 1, 0, 0.4f, 0.7f);
			}
			case "sparkles" -> {
				Map<Character, Integer> m = pal('w', glow(0xFFFFFFFF), 'y', glow(0xFFFFE07A), 'o', glow(0xFFFFB84A));
				twinkle(w, new Rig.Img[]{Rig.Img.of(m, "...w...", "...y...", "..yyy..", "wyywyyw", "..yyy..", "...y...", "...w..."), Rig.Img.of(m, "..y..", ".yoy.", "yowoy", ".yoy.", "..y.."), Rig.Img.of(m, ".w.", "wyw", ".w.")}, 18, 6, 12, -9, 20, 0.032f, 0.62f);
			}
			case "snow" -> {
				Map<Character, Integer> m = pal('w', 0xFFFFFFFF, 'b', 0xFFDCEBFA);
				fall(w, new Rig.Img[]{Rig.Img.of(m, ".w.", "wbw", ".w."), Rig.Img.of(m, "ww", "wb"), Rig.Img.of(m, "w.w", ".w.", "w.w")}, 30, 4, 13, -14, 23, 0.0075f, 1.2f, 2, 0.5f, 0.6f);
				ground(w, 16, 9, FLOOR, 3, 0.7f, 0, (s, x, y, iw, ih) -> tone(WHITE, 0.78f + rnd(x, y, s) * 0.22f));
			}
			case "frost_aura" -> {
				orbit(w, new Rig.Img[]{flake(0xFF8ADCFF, 0xFFFFFFFF), flake(0xFFD8F4FF, 0xFF6CC8FF)}, 6, 11, 5, 4, 0.028f, 2.4f, 0.6f, 0.8f);
				fall(w, new Rig.Img[]{Rig.Img.of(pal('a', glow(0xFFE8FAFF)), "a"), Rig.Img.of(pal('a', glow(0xFF9AE0FF)), ".a.", "aaa", ".a.")}, 18, 5, 13, -12, 23, 0.008f, 1.4f, 3, 0.4f, 0.6f);
				for (int i = 0; i < 12; i++) { // Eiszapfen wachsen aus dem Boden
					int q = i;
					float h = 2 + rnd(i, 1, 1) * 3.4f;
					Rig.Bone b = r.bone(null, wave(i * TAU / 12) * 9, FLOOR, cos(i * TAU / 12) * 9, 0, i * 30, 0);
					r.box(b, -0.9f, -h, -0.9f, 0.9f, 0.3f, 0.9f, (s, x, y, iw, ih) -> y == 0 ? glow(0xFFF0FCFF) : tone(ICE, 0.84f - 0.1f * y));
					r.box(r.bone(b, 1, 0, 0, 0, 0, 24), -0.5f, -h * 0.6f, -0.5f, 0.5f, 0, 0.5f, cloth(ICE, 0.74f, i));
					w.moves.add(a -> b.scale = 0.9f + 0.16f * wave(a.t() * 0.06f + q * 1.9f));
				}
			}
			case "fireflies" -> {
				for (int i = 0; i < 12; i++) {
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0), lit = r.bone(b, 0, 0, 0.9f);
					r.box(b, -0.4f, -0.4f, -1, 0.4f, 0.4f, 0.4f, (s, x, y, iw, ih) -> BLACK[3]);
					r.box(lit, -0.6f, -0.6f, 0, 0.6f, 0.6f, 1.3f, (s, x, y, iw, ih) -> glow(0xFFEEFF7A));
					Rig.Img wi = Rig.Img.of(pal('a', 0xA0E8F4FF), "aa", "aa");
					Rig.Bone l = r.bone(b, 0.2f, -0.4f, 0), k = r.bone(b, -0.2f, -0.4f, 0);
					r.plate(l, wi, wi, 0, -1.2f, 0, 0.02f, 0.7f);
					r.plate(k, wi, wi, -1.4f, -1.2f, 0, 0.02f, 0.7f);
					w.moves.add(a -> {
						float t = a.t(), u = t * 0.02f * (1 + rnd(q, 1, 1) * 0.5f) + q * 1.7f;
						b.x = wave(u) * 11 + 2 * wave(t * 0.07f + q);
						b.z = cos(u * 0.83f + q) * 11;
						b.y = 5 + 11 * wave(t * 0.023f + q * 2.3f);
						b.ry = t * 2 + q * 60;
						lit.scale = 0.25f + 0.95f * Math.max(0, wave(t * 0.12f + q * 2));
						l.rz = -20 + 40 * wave(t * 1.6f + q);
						k.rz = -l.rz;
					});
				}
			}
			case "rings" -> {
				for (int i = 0; i < 2; i++) {
					int q = i;
					Rig.Bone tilt = r.bone(null, 0, 6, 0), b = r.bone(tilt, 0, 0, 0);
					int[] c = i == 0 ? new int[]{0xFF38D8FF, 0xFFBFF4FF, 0xFF1A8AE0} : new int[]{0xFFB46CFF, 0xFFE8CCFF, 0xFF6A2CD0};
					for (int k = 0; k < 18; k++) {
						int kk = k;
						r.box(r.bone(b, 0, 0, 0, 0, k * 20, 0), -1.7f, -0.5f, -11.6f - i, 1.7f, 0.5f, -10.6f - i, (s, x, y, iw, ih) -> glow(c[kk % 6 == 0 ? 1 : (kk + x) % 2 == 0 ? 0 : 2]));
					}
					Rig.Bone orb = r.bone(b, 0, 0, -11.1f - i);
					r.box(orb, -1.3f, -1.3f, -1.3f, 1.3f, 1.3f, 1.3f, (s, x, y, iw, ih) -> glow(x + y == 0 ? 0xFFFFFFFF : c[1]));
					w.moves.add(a -> {
						b.ry = a.t() * (q == 0 ? 3 : -2.4f);
						tilt.rz = (q == 0 ? 24 : -24) + 5 * wave(a.t() * 0.04f);
						tilt.rx = 8 * wave(a.t() * 0.05f + q * 2);
						orb.rz = a.t() * 6;
					});
				}
			}
			case "butterflies" -> {
				int[][] c = {{0xFF0B1740, 0xFF1E6AD0, glow(0xFF4EB4FF), glow(0xFFD6F4FF)}, {0xFF2A0E40, 0xFF7A3AD0, glow(0xFFB87CFF), glow(0xFFF0DCFF)}, {0xFF4A1420, 0xFFE0508A, glow(0xFFFF8ABC), glow(0xFFFFE0EC)}};
				for (int i = 0; i < 9; i++) {
					int[] k = c[i % 3];
					butterfly(w, i, 9, 10.5f, 5, k[0], k[1], k[2], k[3]);
				}
			}
			case "petals" -> {
				Map<Character, Integer> m = pal('a', PINK[5], 'b', PINK[4], 'c', PINK[3], 'd', PINK[2]);
				fall(w, new Rig.Img[]{Rig.Img.of(m, "a.a", "aba", "bcb", ".d."), Rig.Img.of(m, ".ab", "abc", "bd."), Rig.Img.of(m, "ab", "bc")}, 24, 6, 13, -13, 23, 0.0075f, 2, 5, 0.3f, 0.75f);
				orbit(w, new Rig.Img[]{flower(PINK, 0xFFFFD86A, 0), flower(WHITE, 0xFFFFC83A, 1)}, 5, 10, 6, 4, 0.04f, 3, 0.5f, 0.7f);
			}
			case "shadow" -> {
				int g = glow(0xFFB45CFF), h = glow(0xFFEAC8FF);
				ground(w, 20, 9.5f, FLOOR, 2, 0.4f, 1.2f, (s, x, y, iw, ih) -> x % 3 == 0 ? h : g);
				Map<Character, Integer> m = pal('g', g, 'h', h);
				orbit(w, new Rig.Img[]{Rig.Img.of(m, "g.g", "ghg", ".g.", "ggg"), Rig.Img.of(m, "gg.", ".h.", ".gg", "g.."), Rig.Img.of(m, ".g.", "g.g", "ghg", "g.g"), Rig.Img.of(m, "ggg", "..h", ".g.", "g..")}, 8, 10.5f, 6, 4, -0.03f, 0, 0.4f, 0.85f);
				for (int i = 0; i < 16; i++) { // Rauch
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					r.box(b, -1.3f, -1.3f, -1.3f, 1.3f, 1.3f, 1.3f, (s, x, y, iw, ih) -> tone(q % 2 == 0 ? BLACK : PURPLE, 0.14f + rnd(x, y, s + q) * 0.3f));
					float at = i / 16f, k = i * 2.4f;
					w.moves.add(a -> {
						float u = (a.t() * 0.009f + at) % 1;
						b.x = cos(k + u * 2) * (9 - 3 * u);
						b.z = wave(k + u * 2) * (9 - 3 * u);
						b.y = 23 - 26 * u;
						b.scale = 1.1f * (1 - u) * Math.min(1, u * 8) + 0.01f;
						b.ry = a.t() * 2 + q * 30;
						b.rx = a.t() * 1.4f;
					});
				}
			}
			case "celestial_aura" -> {
				Rig.Img st = Rig.Img.of(pal('a', glow(0xFFFFE07A), 'w', glow(0xFFFFFFFF), 'o', glow(0xFFFFB03A)), "...a...", "...a...", "aawwwaa", ".awwwa.", "..awa..", ".aaoaa.", ".o...o.");
				for (int i = 0; i < 4; i++) { // Sternschnuppen mit Schweif
					int q = i;
					Rig.Bone[] b = follow(w, 7, 0.085f, 0.075f, (u, p) -> {
						float k = u * (q % 2 == 0 ? 1 : -1) + q * TAU / 4;
						p[0] = cos(k) * 11.5f;
						p[2] = wave(k) * 11.5f;
						p[1] = 4 + (q - 1.5f) * 4 + 4 * wave(u * 0.9f + q);
					});
					for (int k = 1; k < 7; k++) {
						float d = 0.95f - 0.13f * k;
						int c = glow(k < 3 ? 0xFFFFF0B0 : k < 5 ? 0xFF9AC8FF : 0xFF6A7CF0);
						r.box(b[k], -d, -d, -0.5f, d, d, 0.5f, (s, x, y, iw, ih) -> c);
					}
					Rig.Bone head = r.bone(b[0], 0, 0, 0);
					r.plate(head, st, st, -2.6f, -2.6f, 0, 1, 0.75f);
					w.moves.add(a -> head.rz = a.t() * 7);
				}
				for (int i = 0; i < 2; i++) {
					int q = i;
					Rig.Img mo = Rig.Img.of(pal('a', YELLOW[6], 'b', YELLOW[5], 'c', YELLOW[4]), ".aab.", "ab...", "ab...", "bb...", ".bcc.");
					Rig.Bone b = r.bone(null, 0, 0, 0);
					r.plate(b, mo, mo, -2.5f, -2.5f, 0, 1.2f);
					w.moves.add(a -> {
						float k = a.t() * 0.02f + q * (float) Math.PI;
						b.x = cos(k) * 13;
						b.z = wave(k) * 13;
						b.y = -7 + wave(a.t() * 0.05f + q);
						b.ry = 90 - (float) Math.toDegrees(k);
						b.rz = 12 * wave(a.t() * 0.06f);
					});
				}
				twinkle(w, new Rig.Img[]{Rig.Img.of(pal('w', glow(0xFFE0ECFF)), ".w.", "www", ".w.")}, 10, 7, 13, -8, 20, 0.03f, 0.5f);
			}
			case "bubble_aura" -> {
				for (int i = 0; i < 18; i++) {
					int q = i, n = 2 + i % 3;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					float d = 0.8f + 0.5f * (i % 3), at = i / 18f, k = i * 2.4f, rad = 6 + 6 * rnd(i, 1, 2);
					r.box(b, -d, -d, -d, d, d, d, d * 2 / (n + 1), (s, x, y, iw, ih) -> x == 1 && y == 1 ? 0xF0FFFFFF : x == 0 || y == 0 || x == iw - 1 || y == ih - 1 ? new int[]{0xB08ADFFF, 0xB0E0A8FF, 0xB0A8FFE0}[(x + y + q) % 3] : 0x30D0F4FF);
					w.moves.add(a -> {
						float u = (a.t() * 0.0075f * (1 + 0.3f * rnd(q, 2, 2)) + at) % 1;
						b.x = cos(k) * rad + 1.4f * wave(a.t() * 0.07f + q);
						b.z = wave(k) * rad + 1.4f * wave(a.t() * 0.06f + q * 2);
						b.y = 23 - 36 * u;
						b.scale = u > 0.96f ? 1 + (u - 0.96f) * 18 : Math.min(1, u * 9) + 0.01f + 0.05f * wave(a.t() * 0.3f + q);
						b.hidden = u > 0.985f;
						b.ry = a.t() + q * 30;
					});
				}
			}
			case "music_aura" -> {
				for (int i = 0; i < 20; i++) { // Balken aus Stufen
					int q = i;
					Rig.Bone b = r.bone(null, 0, FLOOR, 0, 0, i * 18, 0);
					for (int k = 0; k < 7; k++) {
						int kk = k, c = glow(k < 3 ? 0xFF4AF08A : k < 5 ? 0xFFFFE04A : k < 6 ? 0xFFFF9A3A : 0xFFFF4A6A);
						Rig.Bone s = r.bone(b, 0, -k * 1.5f, -11);
						r.box(s, -1.2f, -1.15f, -0.6f, 1.2f, 0, 0.6f, (d, x, y, iw, ih) -> c);
						w.moves.add(a -> s.hidden = kk > 3.4f + 2 * wave(a.t() * 0.31f + q * 0.9f) + 1.9f * wave(a.t() * 0.47f + q * 2.3f));
					}
				}
				Map<Character, Integer> m = pal('a', glow(0xFFFFFFFF), 'b', glow(0xFF8AD8FF)), m2 = pal('a', glow(0xFFFFD0F0), 'b', glow(0xFFFF7ACB));
				orbit(w, new Rig.Img[]{Rig.Img.of(m, "..aaaa", "..a..a", "..a..a", ".ba.ba", "bbabba", ".b..b.".replace(".b..b.", "bb.bb.")), Rig.Img.of(m2, "..aa", "..aba".substring(0, 4), "..a.", ".ba.", "bba.", "bb..")}, 6, 10, 0, 3, 0.035f, 0, 0.7f, 0.75f);
			}
			case "storm_aura" -> {
				int[] grey = {0xFF2A3040, 0xFF3A4356, 0xFF4E586E, 0xFF667188, 0xFF828DA4, 0xFFA2ACC0, 0xFFC6CEDC};
				for (int i = 0; i < 9; i++) {
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					r.box(b, -3, -1.2f, -1.8f, 3, 1.2f, 1.8f, (s, x, y, iw, ih) -> tone(grey, (s == Rig.U ? 0.8f : 0.6f - 0.3f * y / ih) + (rnd(x, y, s + q) - 0.5f) * 0.2f));
					r.box(b, -1.6f, -2.3f, -1.3f, 1.2f, -1.2f, 1.3f, (s, x, y, iw, ih) -> tone(grey, 0.84f + (rnd(x, y, s + q) - 0.5f) * 0.2f));
					w.moves.add(a -> {
						float k = a.t() * 0.02f + q * TAU / 9;
						b.x = cos(k) * 10.5f;
						b.z = wave(k) * 10.5f;
						b.y = -10 + wave(a.t() * 0.06f + q * 2);
						b.ry = -(float) Math.toDegrees(k) + 90;
					});
				}
				Map<Character, Integer> m = pal('w', glow(0xFFFFFFFF), 'b', glow(0xFF9AD8FF), 'c', glow(0xFF4AA0FF));
				Rig.Img bolt = Rig.Img.of(m, "....bb", "...bwc", "..bwc.", ".bwwbb", "...bwc", "..bwc.", ".bwc..", "bwwbb.", "..bwc.", ".bwc..", ".bc...", "bc....", "c.....");
				for (int i = 0; i < 5; i++) {
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0), b2 = r.bone(b, 0, 0, 0, 0, 90, 0);
					r.plate(b, bolt, bolt, -4, 0, 0, 0.7f, 1.35f);
					w.moves.add(a -> {
						float u = a.t() * 0.021f + q * 0.37f;
						int g = (int) u;
						float f = u - g;
						b.hidden = !(f < 0.07f || f > 0.11f && f < 0.15f);
						float k = rnd(q, g, 6) * TAU;
						b.x = cos(k) * 10;
						b.z = wave(k) * 10;
						b.y = -8.5f;
						b.ry = 90 - (float) Math.toDegrees(k);
					});
				}
				fall(w, new Rig.Img[]{Rig.Img.of(pal('a', 0xFF9ADCFF, 'b', 0xFF4EA8F0), "a", "b", "b")}, 26, 7, 13, -8, 23, 0.035f, 0, 0, 0.3f, 0.6f);
			}
			case "solar_system" -> {
				int[][] c = {{0xFF7A4A2A, 0xFFB07A4A, 0xFFD8A870, 0xFFF0CC98}, {0xFF8A2A1A, 0xFFC04A2A, 0xFFE8743A, 0xFFFFA468}, {0xFF1E4884, 0xFF2B8AD0, 0xFF3AA05A, 0xFFBFE8FF}, {0xFF8A6A3A, 0xFFC09A5A, 0xFFE0C07E, 0xFFF6E0AC}};
				float[] rad = {1.3f, 1.7f, 2.1f, 2.6f}, dist = {8.5f, 10.5f, 12.5f, 15}, sp = {0.07f, 0.05f, 0.035f, 0.024f};
				for (int i = 0; i < 4; i++) {
					int q = i;
					float d = rad[i], e = d * 0.72f;
					Rig.Bone b = r.bone(null, 0, 0, 0), ball = r.bone(b, 0, 0, 0);
					Rig.Paint p = (s, x, y, iw, ih) -> c[q][Math.min(3, (int) (rnd(x / 2, q == 3 ? y : y / 2 + x, s + q) * 4))];
					r.box(ball, -d, -e, -e, d, e, e, 0.8f, p);
					r.box(ball, -e, -d, -e, e, d, e, 0.8f, p);
					r.box(ball, -e, -e, -d, e, e, d, 0.8f, p);
					if (i == 3) {
						Rig.Bone ri = r.bone(b, 0, 0, 0, 16, 0, 14);
						for (int k = 0; k < 10; k++) {
							int kk = k;
							r.box(r.bone(ri, 0, 0, 0, 0, k * 36, 0), -1.7f, -0.15f, -5, 1.7f, 0.15f, -3.5f, (s, x, y, iw, ih) -> tone(GOLD, 0.5f + 0.3f * ((y + kk) % 2)));
						}
					}
					if (i == 2) {
						Rig.Bone o = r.bone(b, 0, 0, 0);
						r.box(o, 3.2f, -0.5f, -0.5f, 4.2f, 0.5f, 0.5f, (s, x, y, iw, ih) -> STEEL[5]);
						w.moves.add(a -> o.ry = a.t() * 6);
					}
					w.moves.add(a -> {
						float k = a.t() * sp[q] + q * 2.1f;
						b.x = cos(k) * dist[q];
						b.z = wave(k) * dist[q];
						b.y = 4 + 4 * wave(k + q) * 0.8f + (q - 1.5f) * 2;
						ball.ry = a.t() * 3;
					});
				}
				twinkle(w, new Rig.Img[]{Rig.Img.of(pal('w', glow(0xFFFFF4D0)), ".w.", "www", ".w.")}, 12, 8, 15, -9, 20, 0.025f, 0.45f);
			}
			case "christmas_lights" -> {
				int[] c = {0xFFFF4A4A, 0xFF4AF07A, 0xFFFFD84A, 0xFF4AA8FF, 0xFFFF7ACB};
				int n = 40;
				for (int i = 0; i < n; i++) { // Lichterkette als Spirale
					int q = i;
					float k = i * TAU * 2.5f / n, y = 21 - i * 26f / n, rr = 9.2f - 1.6f * i / n;
					Rig.Bone b = r.bone(null, wave(k) * rr, y, cos(k) * rr, 0, (float) Math.toDegrees(k), 0);
					r.box(b, -0.95f, -0.2f, -0.2f, 0.95f, 0.2f, 0.2f, (s, x, yy, iw, ih) -> GREEN[2]);
					if (i % 2 == 0) {
						Rig.Bone on = r.bone(b, 0, 0.2f, 0), off = r.bone(b, 0, 0.2f, 0);
						int col = c[i / 2 % 5];
						r.box(b, -0.35f, 0, -0.35f, 0.35f, 0.5f, 0.35f, (s, x, yy, iw, ih) -> GREEN[1]);
						r.box(on, -0.6f, 0.3f, -0.6f, 0.6f, 1.7f, 0.6f, 0.7f, (s, x, yy, iw, ih) -> glow(x + yy == 0 ? 0xFFFFFFFF : col));
						r.box(off, -0.55f, 0.3f, -0.55f, 0.55f, 1.65f, 0.55f, (s, x, yy, iw, ih) -> 0xFF000000 | (col >> 17 & 127) << 16 | (col >> 9 & 127) << 8 | col >> 1 & 127);
						w.moves.add(a -> on.hidden = wave(a.t() * 0.12f + q * 1.4f) < -0.35f);
					}
				}
				int[][] g = {RED, GREEN, BLUE};
				for (int i = 0; i < 3; i++) { // Geschenke
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					r.box(b, -1.7f, -1.5f, -1.7f, 1.7f, 1.7f, 1.7f, (s, x, y, iw, ih) -> x == iw / 2 ? GOLD[5] : tone(g[q], 0.56f + lit(s, x, y, iw, ih, q)));
					r.box(b, -1.9f, -2.1f, -1.9f, 1.9f, -1.4f, 1.9f, (s, x, y, iw, ih) -> x == iw / 2 || s == Rig.U && y == ih / 2 ? GOLD[5] : tone(g[q], 0.7f));
					Rig.Img bow = Rig.Img.of(pal('a', GOLD[5], 'b', GOLD[3]), "aa.aa", "abbba", ".aba.");
					r.plate(r.bone(b, 0, -2.1f, 0), bow, bow, -2, -2.3f, 0, 0.6f, 0.8f);
					w.moves.add(a -> {
						float k = a.t() * 0.03f + q * TAU / 3;
						b.x = cos(k) * 13;
						b.z = wave(k) * 13;
						b.y = 2 + 3 * wave(a.t() * 0.06f + q * 2);
						b.ry = a.t() * 2;
						b.rz = 10 * wave(a.t() * 0.08f + q);
					});
				}
				fall(w, new Rig.Img[]{Rig.Img.of(pal('w', 0xFFFFFFFF), ".w.", "www", ".w."), Rig.Img.of(pal('w', 0xFFFFFFFF), "w")}, 14, 6, 14, -14, 23, 0.007f, 1.2f, 2, 0.4f, 0.5f);
			}
			case "koi" -> {
				for (int i = 0; i < 2; i++) {
					int q = i;
					int[] base = i == 0 ? WHITE : BLACK, spot = i == 0 ? ORANGE : WHITE;
					float[] d = {1.5f, 1.9f, 2, 1.7f, 1.2f, 0.8f, 0.45f};
					Rig.Bone[] b = follow(w, 8, 0.15f, 0.05f, (u, p) -> {
						float k = u + q * (float) Math.PI, rr = 10.5f + 0.5f * wave(u * 9);
						p[0] = cos(k) * rr;
						p[2] = wave(k) * rr;
						p[1] = 6 + 5 * wave(k * 2 + 0.6f);
					});
					for (int k = 0; k < 7; k++) {
						int kk = k;
						r.box(b[k], -d[k] * 0.72f, -d[k], -1, d[k] * 0.72f, d[k], 1, (s, x, y, iw, ih) -> kk == 0 && (s == Rig.W || s == Rig.E) && y == 1 && (s == Rig.W ? x == 0 : x == iw - 1) ? q == 0 ? 0xFF15121C : 0xFFFFD84A
								: rnd(x / 2 + kk, y / 2, s / 2 + q * 5) > 0.62f ? tone(spot, 0.56f) : tone(base, (q == 0 ? 0.86f : 0.44f) + lit(s, x, y, iw, ih, kk)));
					}
					Map<Character, Integer> m = pal('a', tone(spot, 0.6f), 'b', tone(base, q == 0 ? 0.8f : 0.6f), 'c', tone(spot, 0.8f));
					Rig.Img tail = Rig.Img.of(m, "..cab", ".cabb", "aab..", "aab..", ".cabb", "..cab"), fin = Rig.Img.of(m, ".ca", "cab", "ab."), top = Rig.Img.of(m, "..ca", ".cab", "aabb");
					Rig.Bone t1 = r.bone(b[7], 0, 0, -0.9f, 0, -90, 0);
					r.plate(t1, tail, tail, 0, -3, 0, 0.4f);
					r.plate(r.bone(b[2], 0, -2, 0, 0, -90, 0), top, top, -1.5f, -2.6f, 0, 0.4f);
					for (int s = -1; s <= 1; s += 2) {
						int e = s;
						Rig.Bone f = r.bone(b[1], s * 1.3f, 1, 0);
						r.plate(r.bone(f, 0, 0, 0, 90, 0, 0), s > 0 ? fin : fin.flipX(), s > 0 ? fin : fin.flipX(), s > 0 ? 0 : -3, -1, 0, 0.3f);
						w.moves.add(a -> f.rz = e * (24 + 20 * wave(a.t() * 0.2f + e)));
					}
					w.moves.add(a -> t1.ry = -90 + 22 * wave(a.t() * 0.3f + q * 2));
				}
				fall(w, new Rig.Img[]{Rig.Img.of(pal('a', 0xB0BFF0FF, 'w', 0xF0FFFFFF), "aa", "aw")}, 10, 6, 12, 22, -8, 0.008f, 1, 0, 0.9f, 0.5f);
			}
			case "fire_serpent", "ice_serpent" -> {
				boolean fire = id.startsWith("f");
				int[] c = fire ? new int[]{0xFF3A0A10, 0xFF6A1218, 0xFF9E1E1E, 0xFFCC3A22, 0xFFEC5E28, 0xFFFF8C3A, 0xFFFFBE6A} : ICE, belly = fire ? YELLOW : WHITE, horn = fire ? BLACK : WHITE;
				int g1 = glow(fire ? 0xFFFFA02A : 0xFF6CDCFF), g2 = glow(fire ? 0xFFFFE89A : 0xFFF0FCFF);
				int n = 26;
				Rig.Bone[] b = follow(w, n, 0.145f, 0.055f, (u, p) -> {
					float rr = 11 + 1.2f * wave(u * 2.3f);
					p[0] = cos(u) * rr;
					p[2] = wave(u) * rr;
					p[1] = 6 + 9 * wave(u * 0.37f) + 1.5f * wave(u * 1.7f);
				});
				for (int i = 1; i < n; i++) {
					int q = i;
					float d = i < 5 ? 1.5f + 0.12f * i : 2.1f * (1 - (i - 5) / 24f);
					r.box(b[i], -d, -d, -1.15f, d, d, 1.15f, (s, x, y, iw, ih) -> s == Rig.D ? tone(belly, 0.56f + 0.16f * (x % 2)) : (x + y + q) % 4 == 0 ? tone(c, 0.24f) : tone(c, 0.56f + lit(s, x, y, iw, ih, q)));
					if (i % 2 == 0 && i < n - 2) {
						Rig.Img sp = Rig.Img.of(pal('a', g1, 'b', g2, 'c', tone(horn, 0.6f)), "..b", ".ab", "cca");
						r.plate(r.bone(b[i], 0, -d, 0, 0, -90, 0), sp, sp, -1.2f, -2.3f, 0, 0.5f, 0.8f);
					}
				}
				Rig.Paint sc = (s, x, y, iw, ih) -> tone(c, 0.6f + lit(s, x, y, iw, ih, 3));
				Rig.Bone h = r.bone(b[0], 0, 0, 0);
				r.box(h, -2.2f, -2.2f, -2, 2.2f, 1, 2.2f, (s, x, y, iw, ih) -> y == 1 && (s == Rig.N && (x == 0 || x == iw - 1) || (s == Rig.W ? x == 0 : s == Rig.E && x == iw - 1)) ? g2 : sc.at(s, x, y, iw, ih));
				r.box(h, -1.5f, -1, -4.6f, 1.5f, 0.6f, -2, sc);
				Rig.Bone jaw = r.bone(h, 0, 0.6f, -1.6f);
				r.box(jaw, -1.3f, 0, -2.6f, 1.3f, 0.8f, 0.4f, cloth(belly, 0.5f, 2));
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone h1 = r.bone(h, s * 1.4f, -2, 1.4f, -56, 0, s * 18), h2 = r.bone(h1, 0, -2.2f, 0, 24, 0, 0);
					r.box(h1, -0.6f, -2.4f, -0.6f, 0.6f, 0.2f, 0.6f, cloth(horn, 0.5f, 1));
					r.box(h2, -0.4f, -2, -0.4f, 0.4f, 0.1f, 0.4f, cloth(horn, 0.9f, 1));
					Rig.Bone[] wh = chain(w, h, 4, s * 1.4f, 0, -4, 0, 0, 1.5f); // Barthaare
					for (int k = 0; k < 4; k++) {
						int kk = k, e = s;
						r.box(wh[k], -0.18f, -0.18f, 0, 0.18f, 0.18f, 1.6f, (d, x, y, iw, ih) -> g1);
						w.moves.add(a -> {
							wh[kk].ry = (kk == 0 ? e * 52 : -e * 10) + 8 * wave(a.t() * 0.14f - kk);
							wh[kk].rx = 7 * wave(a.t() * 0.11f - kk);
						});
					}
				}
				w.moves.add(a -> {
					jaw.rx = 10 + 12 * Math.max(0, wave(a.t() * 0.06f));
					h.rz = 8 * wave(a.t() * 0.05f);
				});
				Rig.Img fl = Rig.Img.of(pal('a', g1, 'b', g2, 'c', glow(fire ? 0xFFE8501A : 0xFF3AA8F0)), ".c..", "cac.", "abba", "cac.", ".c..");
				r.plate(r.bone(b[n - 1], 0, 0, 0.8f, 0, -90, 0), fl, fl, 0, -2.5f, 0, 0.5f);
				fall(w, new Rig.Img[]{Rig.Img.of(pal('a', g1), "a"), Rig.Img.of(pal('a', g2), "a")}, 16, 7, 13, fire ? 22 : -10, fire ? -10 : 22, 0.012f, 1.2f, 4, 0.6f, 0.7f);
			}
			case "sun_dust" -> {
				for (int i = 0; i < 2; i++) {
					int q = i;
					Rig.Bone[] b = follow(w, 22, 0.13f, 0.045f, (u, p) -> {
						float k = u * (q == 0 ? 1 : -1) + q * 2, rr = 9.5f + 1.6f * wave(u * 1.4f + q);
						p[0] = cos(k) * rr;
						p[2] = wave(k) * rr;
						p[1] = 6 + 8 * wave(u * 0.7f + q * 3);
					});
					for (int k = 0; k < 22; k++) {
						int kk = k;
						float h = 1.1f * (float) Math.sin(Math.PI * (k + 1.5f) / 24);
						r.box(b[k], -0.15f, -h, -0.85f, 0.15f, h, 0.85f, 0.7f, (s, x, y, iw, ih) -> glow((x + y + kk) % 5 == 0 ? 0xFFFFFBE0 : y == 0 ? 0xFFFFE89A : (kk + q) % 3 == 0 ? 0xFFFFC04A : 0xFFFFD470));
					}
				}
				for (int i = 0; i < 4; i++) {
					butterfly(w, i, 4, 11.5f, 3, 0xFF5A2A10, 0xFFE0862A, glow(0xFFFFB84A), glow(0xFFFFF2B8));
				}
				fall(w, new Rig.Img[]{Rig.Img.of(pal('a', glow(0xFFFFE08A)), "a"), Rig.Img.of(pal('a', glow(0xFFFFF6D0)), ".a.", "aaa", ".a.")}, 16, 5, 13, 22, -12, 0.007f, 1.4f, 2, 0.4f, 0.55f);
			}
			case "soul_wisps" -> {
				int s0 = glow(0xFF1A9CC8), s1 = glow(0xFF3CE4FF), s2 = glow(0xFFD6FCFF);
				Rig.Img fl = Rig.Img.of(pal('r', s0, 'o', s1, 'y', s2), "..r..", ".ro..", ".ror.", "royor", "oyyyo", ".oyo.");
				for (int i = 0; i < 16; i++) { // Feuerkreis
					int q = i;
					Rig.Bone b = r.bone(null, wave(i * TAU / 16) * 10, FLOOR + 0.2f, cos(i * TAU / 16) * 10, 0, i * 22.5f, 0);
					Rig.Img m = i % 2 == 0 ? fl : fl.flipX();
					r.plate(b, m, m, -2, -4.8f, 0, 0.5f, 0.8f);
					w.moves.add(a -> {
						b.scale = 0.75f + 0.28f * wave(a.t() * 0.34f + q * 2.3f);
						b.rx = 8 * wave(a.t() * 0.2f + q);
					});
				}
				for (int i = 0; i < 7; i++) {
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					r.box(b, -1.5f, -1.6f, -1.5f, 1.5f, 1.4f, 1.5f, (s, x, y, iw, ih) -> s == Rig.N && y == 1 && x != 1 || s == Rig.N && y == 2 && x == 1 ? 0xFF0A2030 : y == 0 ? s2 : s1);
					Rig.Bone[] t = chain(w, b, 3, 0, 1.2f, 0.3f, 0, 1.5f, 0);
					for (int k = 0; k < 3; k++) {
						int kk = k;
						float d = 1 - k * 0.3f;
						r.box(t[k], -d, 0, -d, d, 1.6f, d, (s, x, y, iw, ih) -> kk == 2 ? s0 : s1);
						w.moves.add(a -> {
							t[kk].rz = 16 * wave(a.t() * 0.16f - kk * 0.8f + q);
							t[kk].rx = 14 + 8 * wave(a.t() * 0.13f - kk + q);
						});
					}
					float at = i / 7f;
					w.moves.add(a -> {
						float u = (a.t() * 0.006f + at) % 1, k = a.t() * 0.02f + q * 2.4f;
						b.x = cos(k) * (11 - 2 * u);
						b.z = wave(k) * (11 - 2 * u);
						b.y = 20 - 34 * u;
						b.ry = -(float) Math.toDegrees(k) - 90 + 20 * wave(a.t() * 0.05f + q);
						b.scale = Math.min(1, Math.min(u, 1 - u) * 6) + 0.01f;
					});
				}
			}
			case "forest_glade" -> {
				Map<Character, Integer> m = pal('a', MOSS[5], 'b', MOSS[4], 'c', MOSS[3], 'd', MOSS[2]);
				Rig.Img[] gr = {Rig.Img.of(m, "a...b.", "a.a.b.", "ba.bcb", "cb.bcc", "cbccdc", "dcddcd"), Rig.Img.of(m, "..b..a", ".ab.b.", ".bcab.", "ccbbca", "dcbccb", "cddcdc")};
				for (int i = 0; i < 18; i++) {
					int q = i;
					float rr = 9 + 2.4f * rnd(i, 1, 1);
					Rig.Bone b = r.bone(null, wave(i * TAU / 18) * rr, FLOOR + 0.3f, cos(i * TAU / 18) * rr, 0, i * 20 + 30 * rnd(i, 2, 1), 0), g = r.bone(b, 0, 0, 0);
					Rig.Img im = gr[i % 2];
					r.plate(g, im, im, -2.4f, -4.8f, 0, 0.3f, 0.8f);
					r.plate(r.bone(g, 0, 0, 0, 0, 90, 0), im, im, -2.4f, -4.8f, 0, 0.3f, 0.8f);
					w.moves.add(a -> g.rz = 7 * wave(a.t() * 0.07f + q * 0.7f));
					if (i % 4 == 0) {
						Rig.Img f = flower(i % 8 == 0 ? PINK : WHITE, 0xFFFFD24A, 1);
						r.plate(r.bone(g, 0.6f, -5, 0, -30, 0, 0), f, f, -1.2f, -1.2f, 0, 0.5f, 0.8f);
					} else if (i % 4 == 2) {
						r.box(b, 1.5f, -2, -0.5f, 2.5f, 0, 0.5f, cloth(WHITE, 0.7f, 1));
						r.box(b, 0.7f, -3.6f, -1.3f, 3.3f, -2, 1.3f, (s, x, y, iw, ih) -> rnd(x, y, s + q) > 0.7f ? WHITE[6] : tone(RED, 0.58f + lit(s, x, y, iw, ih, 2)));
					}
				}
				fall(w, new Rig.Img[]{Rig.Img.of(m, ".ab", "abc", "bd."), Rig.Img.of(pal('a', ORANGE[4], 'b', ORANGE[3], 'd', ORANGE[1]), ".ab", "aba", "bd.")}, 9, 6, 12, -13, 22, 0.006f, 2.2f, 4, 0.3f, 0.8f);
				fall(w, new Rig.Img[]{Rig.Img.of(pal('a', glow(0xFFEEFF7A)), "a"), Rig.Img.of(pal('a', glow(0xFFFBFFC8)), "a")}, 14, 5, 13, 20, -10, 0.005f, 2, 3, 0.8f, 0.8f);
			}
			case "ash_fall" -> {
				int a1 = glow(0xFFFF3A2A), a2 = glow(0xFFFFB04A), a3 = glow(0xFFFFE8A0);
				ground(w, 24, 10, FLOOR + 0.1f, 2.4f, 0.5f, 0.8f, (s, x, y, iw, ih) -> x % 4 == 0 ? a3 : x % 2 == 0 ? a2 : a1);
				Rig.Bone in = ground(w, 5, 5.2f, FLOOR + 0.1f, 7, 0.4f, -0.8f, (s, x, y, iw, ih) -> x % 3 == 0 ? a2 : a1);
				fall(w, new Rig.Img[]{feather(BLACK[4], BLACK[3], BLACK[2], STEEL[2]), feather(BLACK[3], BLACK[2], PURPLE[1], 0xFF7A2030)}, 12, 6, 12.5f, -14, 22, 0.0065f, 2.4f, 0.8f, 0.3f, 0.7f);
				fall(w, new Rig.Img[]{Rig.Img.of(pal('a', a1), "a"), Rig.Img.of(pal('a', a2), "a"), Rig.Img.of(pal('a', a3), "a")}, 20, 6, 12, 23, -10, 0.011f, 1.6f, 6, 0.6f, 0.65f);
			}
			case "feather_fall" -> {
				Rig.Bone h = ground(w, 24, 10, FLOOR + 0.1f, 2.5f, 0.4f, 0.5f, (s, x, y, iw, ih) -> glow(x % 4 == 0 ? 0xFFFFFFFF : x % 2 == 0 ? 0xFFFFE89A : 0xFFFFD25A));
				Rig.Img ray = new Rig.Img(2, 12);
				for (int y = 0; y < 12; y++) {
					for (int x = 0; x < 2; x++) {
						ray.set(x, y, 0xFFF2C0 | (int) (6 + y * 7.5f) << 24);
					}
				}
				for (int i = 0; i < 8; i++) { // Lichtstrahlen
					int q = i;
					Rig.Bone b = r.bone(h, 0, 0, 0, 0, i * 45, 0), k = r.bone(b, 0, 0, -10);
					r.plate(k, ray, ray, -1, -12, 0, 0.01f, 1);
					w.moves.add(a -> k.scale = 0.8f + 0.5f * (0.5f + 0.5f * wave(a.t() * 0.06f + q * 2)));
				}
				fall(w, new Rig.Img[]{feather(WHITE[6], WHITE[5], WHITE[4], WHITE[3]), feather(WHITE[6], WHITE[5], GOLD[6], GOLD[5])}, 16, 5, 12.5f, -15, 22, 0.006f, 2.6f, 0.7f, 0.3f, 0.75f);
				twinkle(w, new Rig.Img[]{Rig.Img.of(pal('w', glow(0xFFFFF4C8)), ".w.", "www", ".w.")}, 8, 6, 12, -8, 18, 0.03f, 0.5f);
			}
			default -> {
				return false;
			}
		}
		return true;
	}
}
