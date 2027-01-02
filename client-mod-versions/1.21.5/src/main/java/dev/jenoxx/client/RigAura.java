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
		Rig.Img im = new Rig.Img(11, 15);
		for (int y = 0; y < 15; y++) { // oben grosser, unten kleiner Fluegel mit Adern und hellen Randpunkten
			for (int x = 0; x < 11; x++) {
				float a = (float) Math.hypot((x - 4.6f) / 6, (y - 4.4f) / 4.7f), c = (float) Math.hypot((x - 3.6f) / 4.5f, (y - 10.8f) / 4);
				float e = Math.min(a, c);
				if (e < 1) {
					im.set(x, y, e > 0.8f ? (x + y) % 3 == 0 && x > 5 ? shine : edge : e > 0.58f ? dark : (x * 2 + y) % 5 == 0 ? dark : e < 0.3f ? shine : main);
				}
			}
		}
		Rig.Bone b = w.rig.bone(null, 0, 0, 0);
		w.rig.box(b, -0.25f, -0.25f, -1.4f, 0.25f, 0.25f, 1.4f, (s, x, y, iw, ih) -> edge);
		for (int s = -1; s <= 1; s += 2) {
			int q = s;
			Rig.Bone wing = w.rig.bone(b, 0, 0, -1.2f), f = w.rig.bone(wing, 0, 0, 0, 90, 0, 0);
			w.rig.plate(f, s > 0 ? im : im.flipX(), s > 0 ? im : im.flipX(), s > 0 ? 0 : -11 * 0.34f, -0.8f, 0, 0.02f, 0.34f);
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

	private static Rig.Bone null0(Wear w, float y) {
		return w.rig.bone(null, 0, y, 0);
	}

	static boolean build(String id, Wear w) {
		Rig r = w.rig;
		switch (id) {
			case "hearts" -> {
				Rig.Img[] im = {RigFx.heart(13, 0xFF7A0E34, 0xFFF0386A, 0xFFFF9AB6, false), RigFx.heart(11, 0xFFB0406C, 0xFFFF86AC, 0xFFFFD8E6, false), RigFx.heart(9, 0xFF8A1240, 0xFFFF4E7E, 0xFFFFB4CC, false)};
				orbit(w, im, 9, 10.5f, 5, 3.6f, 0.035f, 0, 0.9f, RigFx.F);
				fall(w, new Rig.Img[]{RigFx.heart(7, 0xFFE83A6E, 0xFFFF6A94, 0xFFFFD0DC, true), RigFx.dot2(0xFFFF8AB0, 0xFFFFE4EE)}, 16, 4, 11, 21, -13, 0.008f, 1.2f, 0, 0.3f, 0.35f);
			}
			case "sparkles" -> {
				Rig.Img a = RigFx.star(11, 0xFFFFFFFF, 0xFFFFF0B0, 0xFFFFC04A), b = RigFx.star(7, 0xFFFFFFFF, 0xFFFFE07A, 0xFFFFA83A), c = RigFx.star(7, 0xFFFFFFFF, 0xFFD8F0FF, 0xFF9AD0FF);
				twinkle(w, new Rig.Img[]{a, b, c, b}, 20, 6, 12, -10, 22, 0.03f, RigFx.F);
				fall(w, new Rig.Img[]{RigFx.dot(0xFFFFF4C8), RigFx.dot(0xFFFFD870), RigFx.dot2(0xFFFFE08A, 0xFFFFFFFF), RigFx.dot(0xFFFFFFFF)}, 34, 4, 12, 22, -12, 0.006f, 1.6f, 4, 0.35f, 0.35f);
				RigFx.floor(w, null0(w, FLOOR), RigFx.pool(60, 4, 0xFFC88A2A, 0xFFFFE8A0, 0.5f, 0.72f, false), RigFx.F);
			}
			case "snow" -> {
				fall(w, new Rig.Img[]{RigFx.flake(9, 0xFFFFFFFF, 0xFFD6EAFC, 2), RigFx.dot2(0xFFF2F8FF, 0xFFFFFFFF), RigFx.flake(7, 0xFFFFFFFF, 0xFFE6F2FF, 1), RigFx.dot(0xFFFFFFFF), RigFx.dot2(0xFFE2EEFC, 0xFFFFFFFF)}, 46, 3, 13, -15, 23, 0.0075f, 1.6f, 2, 0.12f, 0.35f);
				RigFx.floor(w, null0(w, FLOOR), RigFx.pool(70, 7, 0xFFC8DCF0, 0xFFFFFFFF, 1, 0, false), RigFx.F);
				ground(w, 14, 8.6f, FLOOR, 2.4f, 0.6f, 0, (s, x, y, iw, ih) -> rnd(x / 3, 1, 2) > 0.45f ? tone(WHITE, 0.78f + rnd(x, y, s) * 0.22f) : 0);
			}
			case "frost_aura" -> {
				orbit(w, new Rig.Img[]{RigFx.flake(17, 0xFFFFFFFF, 0xFF7AD2FF, 2), RigFx.flake(13, 0xFFF0FCFF, 0xFF9AE0FF, 1)}, 7, 11, 5, 4, 0.028f, 2.4f, 0.25f, RigFx.F);
				fall(w, new Rig.Img[]{RigFx.dot(0xFFE8FAFF), RigFx.dot2(0xFF9AE0FF, 0xFFFFFFFF), RigFx.flake(7, 0xFFFFFFFF, 0xFF9AE0FF, 1)}, 28, 5, 13, -13, 23, 0.008f, 1.4f, 3, 0.12f, 0.35f);
				RigFx.floor(w, null0(w, FLOOR), RigFx.round(64, 5, (d, an, p, n, x, y) -> { // gefrorener Boden mit Rissen
					float k = an * 14 + 0.5f * wave(p * 0.5f), c = Math.abs(k - Math.round(k)) * p * 0.45f, q = RigWings.cloud(x * 0.2f, y * 0.2f, 3);
					return d + (q - 0.5f) * 0.5f > 0.95f ? 0 : c < 0.5f && d > 0.15f ? RigFx.see(0xFFF4FCFF, 0.9f) : RigFx.see(tone(ICE, 0.35f + q * 0.5f), 0.62f);
				}), RigFx.F);
				for (int i = 0; i < 13; i++) { // Eiskristalle wachsen aus dem Boden
					int q = i;
					int h = 9 + (int) (rnd(i, 1, 1) * 9);
					Rig.Bone b = r.bone(null, wave(i * TAU / 13) * 9.4f, FLOOR + 0.3f, cos(i * TAU / 13) * 9.4f, 0, i * 27.7f, 0);
					for (int k = 0; k < 3; k++) {
						Rig.Bone one = r.bone(b, (k - 1) * 0.9f, 0, 0, 0, k * 60, (k - 1) * 20);
						Rig.Img im = RigWings.quill(5, k == 1 ? h : h * 2 / 3, 0, RigWings.SHARD, 0.5f, i * 3 + k, RigWings.gem(ICE, 0.9f)), up = new Rig.Img(im.w, im.h);
						for (int y = 0; y < im.h; y++) {
							System.arraycopy(im.p, y * im.w, up.p, (im.h - 1 - y) * im.w, im.w);
						}
						RigFx.cross(w, one, up, -up.h * RigFx.F, RigFx.F);
					}
					w.moves.add(a -> b.scale = 0.9f + 0.16f * wave(a.t() * 0.06f + q * 1.9f));
				}
			}
			case "fireflies" -> {
				for (int i = 0; i < 18; i++) {
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0), lit = r.bone(b, 0, 0, 0.5f);
					r.box(b, -0.25f, -0.25f, -0.7f, 0.25f, 0.25f, 0.4f, 0.4f, (s, x, y, iw, ih) -> y == 0 ? 0xFF6A4A22 : BLACK[3]);
					r.box(lit, -0.4f, -0.4f, 0, 0.4f, 0.4f, 0.9f, 0.4f, (s, x, y, iw, ih) -> glow(x + y == 0 ? 0xFFFFFFF0 : 0xFFEEFF7A));
					RigFx.center(w, r.bone(lit, 0, 0, 0.5f), RigFx.round(9, 1, (d, an, p, n, x, y) -> RigFx.see(0xFFEEFF7A, 0.5f * (1 - d))), 0.02f, 0.4f);
					Rig.Img wi = Rig.Img.of(pal('a', 0xA0E8F4FF, 'b', 0x70C8DCF0), ".aa", "aba", "ab.");
					Rig.Bone l = r.bone(b, 0.2f, -0.4f, 0), k = r.bone(b, -0.2f, -0.4f, 0);
					r.plate(l, wi, wi, 0, -1, 0, 0.02f, 0.33f);
					r.plate(k, wi.flipX(), wi.flipX(), -1, -1, 0, 0.02f, 0.33f);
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
				for (int i = 0; i < 3; i++) {
					int q = i, size = 62 - i * 9;
					Rig.Bone tilt = r.bone(null, 0, 6, 0), b = r.bone(tilt, 0, 0, 0);
					int main = new int[]{0xFF38C8FF, 0xFFB46CFF, 0xFF4AF0C8}[i], light = new int[]{0xFFE0FAFF, 0xFFF0DCFF, 0xFFE0FFF6}[i];
					float mid = size / 2f;
					RigFx.floor(w, b, RigFx.round(size, i, (d, an, p, n, x, y) -> {
						float e = mid - p, k = an * 24, in = k - (float) Math.floor(k);
						if (e < 1) {
							return glow((int) k % 6 == 0 ? light : main);
						}
						if (e < 2 || e > 4 && e < 5) {
							return in < 0.7f ? glow(main) : 0;
						}
						return e < 4 ? (int) k % 3 == 0 && in > 0.3f && in < 0.7f ? glow(light) : RigFx.see(main, 0.3f) : 0;
					}), 0.42f);
					Rig.Bone orb = r.bone(b, 0, 0, -mid * 0.42f + 0.8f);
					r.box(orb, -0.9f, -0.9f, -0.9f, 0.9f, 0.9f, 0.9f, 0.45f, (s, x, y, iw, ih) -> glow(x + y < 2 ? 0xFFFFFFFF : x + y < 4 ? light : main));
					w.moves.add(a -> {
						b.ry = a.t() * (q == 0 ? 3 : q == 1 ? -2.4f : 4);
						tilt.rz = (q == 0 ? 24 : q == 1 ? -26 : 4) + 5 * wave(a.t() * 0.04f + q);
						tilt.rx = (q == 2 ? 14 : 8) * wave(a.t() * 0.05f + q * 2);
						orb.rz = a.t() * 6;
					});
				}
				twinkle(w, new Rig.Img[]{RigFx.star(5, 0xFFFFFFFF, 0xFFBFF4FF, 0xFF7AC8FF), RigFx.star(5, 0xFFFFFFFF, 0xFFE8CCFF, 0xFFB46CFF)}, 12, 8, 13, -4, 16, 0.04f, 0.35f);
			}
			case "butterflies" -> {
				int[][] c = {{0xFF0B1740, 0xFF1E6AD0, glow(0xFF4EB4FF), glow(0xFFD6F4FF)}, {0xFF2A0E40, 0xFF7A3AD0, glow(0xFFB87CFF), glow(0xFFF0DCFF)}, {0xFF4A1420, 0xFFE0508A, glow(0xFFFF8ABC), glow(0xFFFFE0EC)}};
				for (int i = 0; i < 9; i++) {
					int[] k = c[i % 3];
					butterfly(w, i, 9, 10.5f, 5, k[0], k[1], k[2], k[3]);
				}
			}
			case "petals" -> {
				fall(w, new Rig.Img[]{RigFx.petal(PINK, 1), RigFx.petal(PINK, 2), RigFx.petal(new int[]{PINK[1], PINK[2], PINK[3], PINK[4]}, 3)}, 34, 5, 13.5f, -14, 23, 0.0072f, 2.2f, 5, 0.04f, 0.32f);
				orbit(w, new Rig.Img[]{RigWings.blossom(0), RigWings.blossom(1), RigWings.blossom(3)}, 7, 10.4f, 6, 4, 0.036f, 3, 0.04f, 0.42f);
				RigFx.floor(w, null0(w, FLOOR), RigFx.round(70, 11, (d, an, p, n, x, y) -> rnd(x / 3, y / 2, 4) > 0.8f + 0.18f * Math.abs(d - 0.7f) && d > 0.3f ? tone(PINK, 0.5f + 0.5f * rnd(x, y, 2)) : 0), RigFx.F);
			}
			case "shadow" -> {
				Rig.Bone disc = null0(w, FLOOR);
				RigFx.floor(w, disc, RigFx.circle(72, 5, 3, 0xFFB45CFF, 0xFFEAC8FF, 0xFF4A1A80), 0.36f);
				w.moves.add(a -> disc.ry = a.t() * 1.2f);
				Rig.Img[] gl = new Rig.Img[5];
				for (int i = 0; i < 5; i++) { // Runen, links und rechts gleich
					gl[i] = new Rig.Img(7, 9);
					for (int y = 0; y < 9; y++) {
						for (int x = 0; x < 4; x++) {
							if (rnd(x, y / 2, i + 20) > 0.5f || x == 3 && y % 4 != 1) {
								gl[i].set(x, y, glow(y < 3 ? 0xFFEAC8FF : 0xFFB45CFF)).set(6 - x, y, glow(y < 3 ? 0xFFEAC8FF : 0xFFB45CFF));
							}
						}
					}
				}
				orbit(w, gl, 7, 11, 4, 4, -0.03f, 0, 0.3f, RigFx.F);
				for (int i = 0; i < 22; i++) { // Nebel quillt um die Fuesse und steigt auf
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					Rig.Img m = RigFx.puff(13 + i % 3 * 3, i % 5, 0xFF08040E, i % 3 == 0 ? 0xFF5A2C86 : 0xFF2C1A42, 0.85f);
					RigFx.cross(w, b, m, -m.h * 0.25f, 0.5f);
					float at = i / 22f, k = i * 2.4f;
					boolean low = i % 3 != 0;
					w.moves.add(a -> {
						float u = (a.t() * (low ? 0.006f : 0.009f) + at) % 1;
						b.x = cos(k + u * 2) * (low ? 5 + 6 * u : 9 - 3 * u);
						b.z = wave(k + u * 2) * (low ? 5 + 6 * u : 9 - 3 * u);
						b.y = low ? 21.5f - 4 * u : 20 - 25 * u;
						b.scale = (low ? 1.15f : 0.9f) * (float) Math.sin(Math.PI * Math.min(1, u * 1.02f)) + 0.01f;
						b.ry = a.t() * (q % 2 == 0 ? 1 : -1) + q * 30;
					});
				}
				fall(w, new Rig.Img[]{RigFx.dot(0xFFC88CFF), RigFx.dot2(0xFFB45CFF, 0xFFF4E2FF)}, 16, 5, 12, 22, -12, 0.009f, 1.4f, 4, 0.3f, 0.35f);
			}
			case "celestial_aura" -> {
				Rig.Img st = RigFx.star(13, 0xFFFFFFFF, 0xFFFFE99A, 0xFFFFB03A);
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
					RigFx.center(w, head, st, 0.4f, RigFx.F);
					RigFx.center(w, r.bone(head, 0, 0, 0, 0, 90, 0), st, 0.4f, RigFx.F);
					w.moves.add(a -> head.rz = a.t() * 7);
				}
				for (int i = 0; i < 2; i++) {
					int q = i;
					Rig.Img mo = RigFx.moon(15, YELLOW);
					Rig.Bone b = r.bone(null, 0, 0, 0);
					RigFx.center(w, b, mo, 0.9f, RigFx.F);
					w.moves.add(a -> {
						float k = a.t() * 0.02f + q * (float) Math.PI;
						b.x = cos(k) * 13;
						b.z = wave(k) * 13;
						b.y = -7 + wave(a.t() * 0.05f + q);
						b.ry = 90 - (float) Math.toDegrees(k);
						b.rz = 12 * wave(a.t() * 0.06f);
					});
				}
				twinkle(w, new Rig.Img[]{RigFx.star(7, 0xFFFFFFFF, 0xFFE0ECFF, 0xFF9AC0FF), RigFx.star(5, 0xFFFFFFFF, 0xFFFFE8B0, 0xFFFFC06A)}, 18, 7, 13, -10, 21, 0.03f, 0.38f);
				for (int i = 0; i < 10; i++) { // Sternennebel
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					Rig.Img m = RigFx.puff(17, i % 4 + 3, i % 2 == 0 ? 0xFF1B1F6A : 0xFF4A1E7A, i % 2 == 0 ? 0xFF5A6AE0 : 0xFFC05ACB, 0.5f);
					RigFx.cross(w, b, m, -m.h * 0.24f, 0.48f);
					w.moves.add(a -> {
						float k = a.t() * 0.014f + q * TAU / 10;
						b.x = cos(k) * 10.5f;
						b.z = wave(k) * 10.5f;
						b.y = 20 - q % 5 * 2.2f + 1.5f * wave(a.t() * 0.04f + q);
						b.ry = a.t() * 0.6f + q * 36;
						b.scale = 1.05f + 0.15f * wave(a.t() * 0.05f + q);
					});
				}
			}
			case "bubble_aura" -> {
				for (int i = 0; i < 20; i++) {
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					Rig.Img m = RigFx.bubble(5 + i % 4 * 3, i % 3);
					float at = i / 20f, k = i * 2.4f, rad = 6 + 6 * rnd(i, 1, 2);
					for (int s = 0; s < 3; s++) { // drei Kreise uebereinander wirken rund
						RigFx.center(w, r.bone(b, 0, 0, 0, 0, s * 60, 0), m, 0.02f, RigFx.F);
					}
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
				fall(w, new Rig.Img[]{RigFx.dot(0xFFD8F4FF), RigFx.dot(0xFFFFFFFF)}, 16, 4, 11, 23, -10, 0.01f, 1, 0, 0.3f, 0.3f);
			}
			case "music_aura" -> {
				for (int i = 0; i < 20; i++) { // Balken aus Stufen
					int q = i;
					Rig.Bone b = r.bone(null, 0, FLOOR, 0, 0, i * 18, 0);
					for (int k = 0; k < 7; k++) {
						int kk = k, c = glow(k < 3 ? 0xFF4AF08A : k < 5 ? 0xFFFFE04A : k < 6 ? 0xFFFF9A3A : 0xFFFF4A6A);
						Rig.Bone s = r.bone(b, 0, -k * 1.5f, -11);
						r.box(s, -1.2f, -1.2f, -0.4f, 1.2f, 0, 0.4f, 0.4f, (d, x, y, iw, ih) -> y == 0 ? glow(RigWings.blend(c, 0xFFFFFFFF, 0.55f)) : y == ih - 1 ? glow(RigWings.blend(c, 0xFF000000, 0.35f)) : c);
						w.moves.add(a -> s.hidden = kk > 3.4f + 2 * wave(a.t() * 0.31f + q * 0.9f) + 1.9f * wave(a.t() * 0.47f + q * 2.3f));
					}
				}
				orbit(w, new Rig.Img[]{RigFx.note(true, 0xFF6AC8FF, 0xFFE4F8FF), RigFx.note(false, 0xFFFF7ACB, 0xFFFFE0F4), RigFx.note(true, 0xFFB48CFF, 0xFFF0E4FF), RigFx.note(false, 0xFFFFD85A, 0xFFFFF8D8)}, 8, 10, 0, 5, 0.035f, 0, 0.35f, RigFx.F);
				fall(w, new Rig.Img[]{RigFx.dot(0xFF8AD8FF), RigFx.dot(0xFFFF9AD8), RigFx.dot(0xFFFFE89A)}, 14, 5, 12, 20, -13, 0.01f, 1.4f, 0, 0.3f, 0.35f);
			}
			case "storm_aura" -> {
				int[] grey = {0xFF1A1F2C, 0xFF2A3040, 0xFF3A4356, 0xFF4E586E, 0xFF667188, 0xFF828DA4, 0xFFA2ACC0};
				for (int i = 0; i < 11; i++) { // Gewitterwolken: viele Ballen, unten dunkel
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					for (int k = 0; k < 5; k++) {
						float wx = 1 + 1.2f * rnd(i, k, 1), hy = 0.8f + 0.8f * rnd(i, k, 2), ox = (k - 2) * 1.35f, oy = (rnd(i, k, 3) - 0.5f) * 1.4f - (k == 2 ? 0.7f : 0);
						int kk = k;
						r.box(b, ox - wx, oy - hy, -wx * 0.9f, ox + wx, oy + hy, wx * 0.9f, 0.5f, (s, x, y, iw, ih) -> tone(grey, (s == Rig.U ? 0.96f : s == Rig.D ? 0.08f : 0.82f - 0.66f * y / ih) + (rnd(x / 2, y, s + q * 5 + kk) - 0.5f) * 0.16f));
					}
					w.moves.add(a -> {
						float k = a.t() * 0.02f + q * TAU / 11;
						b.x = cos(k) * (9.6f + q % 2 * 1.6f);
						b.z = wave(k) * (9.6f + q % 2 * 1.6f);
						b.y = -10 + wave(a.t() * 0.06f + q * 2) - q % 3 * 0.8f;
						b.ry = -(float) Math.toDegrees(k) + 90;
					});
				}
				for (int i = 0; i < 9; i++) { // Blitze schlagen von den Wolken in den Boden
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0);
					Rig.Img m = RigFx.bolt(35, 126, i * 7 + 1, 7, 0xFFFFFFFF, 0xFF8AD0FF, 0xFF4A90F0);
					r.plate(b, m, null, -17.5f * 0.26f, 0, 0, 0.02f, 0.26f);
					w.moves.add(a -> {
						float u = a.t() * 0.02f + q * 0.37f;
						int g = (int) u;
						float f = u - g;
						b.hidden = !(f < 0.06f || f > 0.09f && f < 0.13f || f > 0.15f && f < 0.17f);
						float k = rnd(q, g, 6) * TAU;
						b.x = cos(k) * 9.4f;
						b.z = wave(k) * 9.4f;
						b.y = -9;
						b.ry = 90 - (float) Math.toDegrees(k) + 30 * (rnd(q, g, 8) - 0.5f);
					});
				}
				for (int i = 0; i < 10; i++) { // kleine Funken springen um den Koerper
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0), in = r.bone(b, 0, 0, 0);
					Rig.Img m = RigFx.bolt(13, 30, i * 5 + 90, 3, 0xFFFFFFFF, 0xFF9ADCFF, 0xFF5AA0F8);
					r.plate(in, m, null, -6.5f * 0.25f, -15 * 0.25f, 0, 0.02f, 0.25f);
					w.moves.add(a -> {
						float u = a.t() * 0.055f + q * 0.31f;
						int g = (int) u;
						b.hidden = u - g > 0.34f;
						float k = rnd(q, g, 2) * TAU;
						b.x = cos(k) * 6.5f;
						b.z = wave(k) * 5.5f;
						b.y = -4 + 26 * rnd(q, g, 3);
						b.ry = 90 - (float) Math.toDegrees(k);
						in.rz = 360 * rnd(q, g, 4);
					});
				}
				Rig.Img drop = new Rig.Img(1, 4).set(0, 0, 0x70BEE6FF).set(0, 1, 0xA09ADCFF).set(0, 2, 0xD86AB8F4).set(0, 3, 0xFFD8F2FF);
				fall(w, new Rig.Img[]{drop}, 40, 6, 13, -8, 23, 0.036f, 0, 0, 0.3f, 0.35f);
				RigFx.floor(w, null0(w, FLOOR), RigFx.pool(60, 9, 0xFF2A5AA8, 0xFFAEE0FF, 0.55f, 0.66f, false), RigFx.F);
			}
			case "solar_system" -> {
				int[][] c = {{0xFF7A4A2A, 0xFFB07A4A, 0xFFD8A870, 0xFFF0CC98}, {0xFF8A2A1A, 0xFFC04A2A, 0xFFE8743A, 0xFFFFA468}, {0xFF1E4884, 0xFF2B8AD0, 0xFF3AA05A, 0xFFBFE8FF}, {0xFF8A6A3A, 0xFFC09A5A, 0xFFE0C07E, 0xFFF6E0AC}};
				float[] rad = {1.3f, 1.7f, 2.1f, 2.6f}, dist = {8.5f, 10.5f, 12.5f, 15}, sp = {0.07f, 0.05f, 0.035f, 0.024f};
				for (int i = 0; i < 4; i++) {
					int q = i;
					float d = rad[i], e = d * 0.72f;
					Rig.Bone b = r.bone(null, 0, 0, 0), ball = r.bone(b, 0, 0, 0);
					Rig.Paint p = (s, x, y, iw, ih) -> {
						float l = q == 3 ? 0.5f + 0.5f * wave(y * 1.1f + 0.6f * wave(x * 0.5f)) : RigWings.cloud(x * 0.55f + s * 9, y * 0.55f, q + 2);
						return q == 2 ? l > 0.56f ? c[2][2] : l > 0.5f ? 0xFFE0D08A : l < 0.2f ? 0xFFEAF6FF : tone(new int[]{c[2][0], c[2][1]}, l * 2) : tone(c[q], l * 1.05f);
					};
					r.box(ball, -d, -e, -e, d, e, e, 0.4f, p);
					r.box(ball, -e, -d, -e, e, d, e, 0.4f, p);
					r.box(ball, -e, -e, -d, e, e, d, 0.4f, p);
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
						r.box(b[k], -d[k] * 0.72f, -d[k], -1.05f, d[k] * 0.72f, d[k], 1.05f, 0.42f, (s, x, y, iw, ih) -> {
							if (kk == 0 && (s == Rig.W ? x == 1 : s == Rig.E && x == iw - 2) && y == 2) {
								return q == 0 ? 0xFF15121C : 0xFFFFD84A;
							}
							float l = (s == Rig.U ? 0.9f : s == Rig.D ? 0.5f : 0.88f - 0.3f * y / ih) + ((x + y % 2) % 2 == 0 ? -0.07f : 0.03f); // Schuppen
							float c = RigWings.cloud((kk * 5 + (s == Rig.E ? iw - x : x)) * 0.17f + q * 7, (s == Rig.U ? 0 : y) * 0.3f + (s == Rig.E ? 9 : 0), 4);
							return c > 0.56f && s != Rig.D ? tone(spot, l * (q == 0 ? 0.85f : 1)) : tone(base, q == 0 ? l : l * 0.55f);
						});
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
					r.box(b[i], -d, -d, -1.15f, d, d, 1.15f, 0.46f, (s, x, y, iw, ih) -> {
						if (s == Rig.D || s > 1 && s < 4 && y > ih - 3) {
							return tone(belly, 0.5f + 0.2f * (x % 3) / 2f);
						}
						int k = Math.floorMod(x + (y / 2 % 2) * 2, 4); // versetzte Schuppen
						return tone(c, (s == Rig.U ? 0.78f : 0.74f - 0.4f * y / ih) + (y % 2 == 1 ? -0.14f : 0) + (k == 0 ? -0.16f : k == 1 ? 0.1f : 0));
					});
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
				Rig.Bone end = r.bone(b[n - 1], 0, 0, 0.6f, -90, 0, 0);
				for (int i = 0; i < 2; i++) {
					RigFx.fire(w, end, 0, 0, 0, i * 90, 13, 20, RigFx.F, 1, fire ? new int[]{0xFF8A1A12, 0xFFE8501A, 0xFFFFA02A, 0xFFFFF0B0} : new int[]{0xFF1A5AB0, 0xFF3AA8F0, 0xFF8AE4FF, 0xFFFFFFFF});
				}
				fall(w, new Rig.Img[]{RigFx.dot2(fire ? 0xFFFFA02A : 0xFF6CDCFF, 0xFFFFFFFF), RigFx.dot(fire ? 0xFFFFE89A : 0xFFF0FCFF), fire ? RigFx.dot(0xFFFF6A2A) : RigFx.flake(7, 0xFFFFFFFF, 0xFF9AE0FF, 1)}, 34, 6, 13, fire ? 22 : -12, fire ? -12 : 22, 0.011f, 1.4f, 4, 0.2f, 0.36f);
				RigFx.floor(w, null0(w, FLOOR), RigFx.pool(66, 5, fire ? 0xFF6A1410 : 0xFF2A6AB0, fire ? 0xFFFFA84A : 0xFFD8F6FF, 0.7f, 0.72f, fire), RigFx.F);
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
				fall(w, new Rig.Img[]{RigFx.dot(0xFFFFE08A), RigFx.star(7, 0xFFFFFFFF, 0xFFFFF0B0, 0xFFFFC04A), RigFx.dot2(0xFFFFD470, 0xFFFFFFFF), RigFx.dot(0xFFFFF6D0)}, 34, 4, 13, 22, -13, 0.007f, 1.6f, 2, 0.2f, 0.35f);
			}
			case "soul_wisps" -> {
				int s0 = 0xFF0E5E86, s1 = 0xFF1A9CC8, s2 = 0xFF3CE4FF, s3 = 0xFFD6FCFF;
				RigFx.floor(w, null0(w, FLOOR), RigFx.pool(66, 2, 0xFF0A4A6A, 0xFF5AE8FF, 0.7f, 0.74f, true), RigFx.F);
				for (int i = 0; i < 18; i++) { // Feuerkreis, jede Flamme ein kleiner Film
					int q = i;
					Rig.Bone b = RigFx.fire(w, null, wave(i * TAU / 18) * 10, FLOOR + 0.3f, cos(i * TAU / 18) * 10, i * 20 + 30 * rnd(i, 1, 1), 11, 15 + i % 3 * 4, RigFx.F, i, s0, s1, s2, s3);
					w.moves.add(a -> b.scale = 0.85f + 0.2f * wave(a.t() * 0.2f + q * 2.3f));
				}
				java.util.Map<Character, Integer> m = pal('a', glow(s1), 'b', glow(s2), 'c', glow(s3), 'k', 0xFF06202E);
				Rig.Img face = Rig.Img.of(m, "...bbbbb...", "..bcccccb..", ".bcccccccb.", "bcccccccccb", "bckkccckkcb", "bckkkckkkcb", "bcckcccckcb".replace("cccck", "ccckc"), "abccckcccba", ".abcccccba.", ".abckckcba.", "..abcbcba..", "...ab.ba...");
				Rig.Img[] tail = {RigFx.flame(11, 24, 0, 1, s0, s1, s2), RigFx.flame(11, 24, 0.33f, 1, s0, s1, s2), RigFx.flame(11, 24, 0.66f, 1, s0, s1, s2)};
				for (int i = 0; i < 7; i++) { // Seelen mit Totenkopf und langem Schweif
					int q = i;
					Rig.Bone b = r.bone(null, 0, 0, 0), t = r.bone(b, 0, 1, 0.4f);
					RigFx.center(w, b, face, 0.9f, RigFx.F);
					for (int k = 0; k < 3; k++) {
						Rig.Bone one = r.bone(t, 0, 0, 0);
						Rig.Img down = new Rig.Img(11, 24);
						for (int y = 0; y < 24; y++) {
							System.arraycopy(tail[k].p, y * 11, down.p, (23 - y) * 11, 11);
						}
						RigFx.cross(w, one, down, 0, RigFx.F);
						int kk = k;
						w.moves.add(a -> one.hidden = ((int) (a.t() * 0.25f) + q) % 3 != kk);
					}
					float at = i / 7f;
					w.moves.add(a -> {
						float u = (a.t() * 0.006f + at) % 1, k = a.t() * 0.02f + q * 2.4f;
						b.x = cos(k) * (11 - 2 * u);
						b.z = wave(k) * (11 - 2 * u);
						b.y = 20 - 34 * u;
						b.ry = 90 - (float) Math.toDegrees(k) + 20 * wave(a.t() * 0.05f + q);
						b.scale = Math.min(1, Math.min(u, 1 - u) * 6) + 0.01f;
						t.rx = 24 + 12 * wave(a.t() * 0.13f + q);
						t.rz = 14 * wave(a.t() * 0.1f + q);
					});
				}
				fall(w, new Rig.Img[]{RigFx.dot(s2), RigFx.dot(s3), RigFx.dot2(s1, s3)}, 22, 5, 12, 23, -13, 0.01f, 1.5f, 4, 0.3f, 0.35f);
			}
			case "forest_glade" -> {
				Map<Character, Integer> m = pal('a', MOSS[5], 'b', MOSS[4], 'c', MOSS[3], 'd', MOSS[2]);
				Rig.Img[] gr = {RigFx.grass(13, 14, 1, MOSS), RigFx.grass(13, 11, 2, MOSS), RigFx.grass(13, 16, 3, GREEN)};
				for (int i = 0; i < 18; i++) {
					int q = i;
					float rr = 9 + 2.4f * rnd(i, 1, 1);
					Rig.Bone b = r.bone(null, wave(i * TAU / 18) * rr, FLOOR + 0.3f, cos(i * TAU / 18) * rr, 0, i * 20 + 30 * rnd(i, 2, 1), 0), g = r.bone(b, 0, 0, 0);
					RigFx.cross(w, g, gr[i % 3], -gr[i % 3].h * RigFx.F, RigFx.F);
					w.moves.add(a -> g.rz = 7 * wave(a.t() * 0.07f + q * 0.7f));
					if (i % 4 == 0) {
						Rig.Img f = RigWings.blossom(i % 8 == 0 ? 1 : 3);
						RigFx.center(w, r.bone(g, 0.6f, -5.4f, 0, -40, 0, 0), f, 0.04f, 0.42f);
					} else if (i % 4 == 2) {
						r.box(b, 1.5f, -2, -0.5f, 2.5f, 0, 0.5f, cloth(WHITE, 0.7f, 1));
						r.box(b, 0.7f, -3.6f, -1.3f, 3.3f, -2, 1.3f, (s, x, y, iw, ih) -> rnd(x, y, s + q) > 0.7f ? WHITE[6] : tone(RED, 0.58f + lit(s, x, y, iw, ih, 2)));
					}
				}
				fall(w, new Rig.Img[]{RigFx.leaf(MOSS, 1), RigFx.leaf(ORANGE, 2), RigFx.leaf(GREEN, 3)}, 12, 6, 12, -13, 22, 0.006f, 2.2f, 4, 0.04f, 0.36f);
				RigFx.floor(w, null0(w, FLOOR), RigFx.pool(70, 6, 0xFF2A4A18, 0xFF6A9A38, 0.95f, 0, false), RigFx.F);
				fall(w, new Rig.Img[]{RigFx.dot2(0xFFEEFF7A, 0xFFFFFFE0), RigFx.dot(0xFFFBFFC8)}, 22, 5, 13, 20, -10, 0.005f, 2, 3, 0.4f, 0.4f);
			}
			case "ash_fall" -> {
				int a0 = 0xFF6A0E12, a1 = 0xFFE0301E, a2 = 0xFFFF9A3A, a3 = 0xFFFFE8A0;
				Rig.Bone disc = null0(w, FLOOR);
				RigFx.floor(w, disc, RigFx.circle(72, 6, 8, 0xFFFF4A2A, 0xFFFFC87A, 0xFF7A1018), 0.36f);
				w.moves.add(a -> disc.ry = -a.t() * 0.9f);
				for (int i = 0; i < 14; i++) {
					RigFx.fire(w, null, wave(i * TAU / 14) * 12.4f, FLOOR + 0.3f, cos(i * TAU / 14) * 12.4f, i * 25.7f, 9, 11 + i % 3 * 3, RigFx.F, i, a0, a1, a2, a3);
				}
				fall(w, new Rig.Img[]{RigFx.feather(BLACK, 17, 1), RigFx.feather(new int[]{BLACK[1], BLACK[2], BLACK[3], PURPLE[2], PURPLE[3]}, 14, 2), RigFx.feather(new int[]{BLACK[0], BLACK[2], 0xFF4A1620, 0xFF7A2030}, 15, 3)}, 15, 5, 12.5f, -15, 22, 0.0062f, 2.4f, 0.8f, 0.04f, RigFx.F);
				fall(w, new Rig.Img[]{RigFx.dot(a1), RigFx.dot(a2), RigFx.dot2(a2, a3), RigFx.dot(a3)}, 34, 5, 12.5f, 23, -12, 0.011f, 1.8f, 6, 0.3f, 0.35f);
			}
			case "feather_fall" -> {
				Rig.Bone h = null0(w, FLOOR);
				RigFx.floor(w, h, RigFx.circle(68, 8, 5, 0xFFFFD25A, 0xFFFFFFFF, 0xFFFFE8B0), 0.36f);
				w.moves.add(a -> h.ry = a.t() * 0.5f);
				Rig.Img ray = new Rig.Img(5, 34);
				for (int y = 0; y < 34; y++) {
					for (int x = 0; x < 5; x++) {
						ray.set(x, y, RigFx.see(0xFFFFF2C0, (0.03f + 0.42f * y / 34) * (x == 2 ? 1 : x == 0 || x == 4 ? 0.35f : 0.7f)));
					}
				}
				for (int i = 0; i < 10; i++) { // Lichtstrahlen
					int q = i;
					Rig.Bone b = r.bone(h, 0, 0, 0, 0, i * 36, 0), k = r.bone(b, 0, 0, -10.6f);
					r.plate(k, ray, ray, -1, -34 * RigFx.F, 0, 0.01f, RigFx.F);
					w.moves.add(a -> k.scale = 0.8f + 0.5f * (0.5f + 0.5f * wave(a.t() * 0.06f + q * 2)));
				}
				fall(w, new Rig.Img[]{RigFx.feather(WHITE, 17, 1), RigFx.feather(new int[]{0xFF9A8A6A, 0xFFD8C8A0, 0xFFF2E6C8, 0xFFFFFFFF, GOLD[5]}, 15, 2), RigFx.feather(WHITE, 13, 3)}, 19, 4.5f, 12.5f, -15, 22, 0.006f, 2.6f, 0.7f, 0.04f, RigFx.F);
				twinkle(w, new Rig.Img[]{RigFx.star(9, 0xFFFFFFFF, 0xFFFFF4C8, 0xFFFFD25A), RigFx.star(5, 0xFFFFFFFF, 0xFFFFF4C8, 0xFFFFE08A)}, 14, 6, 12, -9, 20, 0.03f, 0.35f);
			}
			default -> {
				return false;
			}
		}
		return true;
	}
}
