package dev.jenoxx.client;

import static dev.jenoxx.client.RigWear.*;

import java.util.Map;

/** Mehr Huete, Schuhe und alles fuer den Ruecken im Pixel-Stil (Masse wie in {@link RigWear}). */
final class RigGear {
	private RigGear() {}

	private static final int[] BROWN = {0xFF2A170D, 0xFF432716, 0xFF5E3A22, 0xFF7B4F30, 0xFF986842, 0xFFB5855A, 0xFFD2A77C};
	private static final int[] BONE = {0xFF6E6352, 0xFF91866F, 0xFFB3A88C, 0xFFCFC6AA, 0xFFE4DDC6, 0xFFF3EFDF, 0xFFFFFDF4};
	private static final int[] LAVA = {0xFF2A0A0E, 0xFF521016, 0xFF84181C, 0xFFB62A20, 0xFFDC4A26, 0xFFF47A34, 0xFFFFB45C};
	private static final int[] ORANGE = {0xFF8A3A08, 0xFFB4500C, 0xFFDA6C14, 0xFFF38A28, 0xFFFFA84C, 0xFFFFC47C, 0xFFFFE0B0};
	private static final int[] SOUL = {0xFF0A1620, 0xFF10242F, 0xFF183644, 0xFF234C5C, 0xFF336878, 0xFF4C8C9C, 0xFF7AB8C4};
	private static final int[] MOSS = {0xFF1E3A12, 0xFF2F561A, 0xFF447524, 0xFF5F9630, 0xFF80B542, 0xFFA6D05E, 0xFFCDE88A};
	private static final int[] WOOD = {0xFF5A2C10, 0xFF7E431A, 0xFFA65E28, 0xFFC97C38, 0xFFE29C52, 0xFFF2BB78, 0xFFFFD9A4};

	private static float ease(float x) {
		x = Math.max(0, Math.min(1, x));
		return x * x * (3 - 2 * x);
	}

	/** Gebogenes Horn: n Glieder, jedes duenner und um (bx, bz) weiter gedreht. */
	private static Rig.Bone[] horn(Wear w, Rig.Bone up, float x, float y, float z, float rx, float rz, int n, float len, float d0, float d1, float bx, float bz, Rig.Paint[] c) {
		Rig.Bone[] b = new Rig.Bone[n];
		for (int i = 0; i < n; i++) {
			b[i] = i == 0 ? w.rig.bone(up, x, y, z, rx, 0, rz) : w.rig.bone(b[i - 1], 0, -len, 0, bx, 0, bz);
			float d = d0 + (d1 - d0) * i / Math.max(1, n - 1);
			w.rig.box(b[i], -d, -len - 0.25f, -d, d, 0.25f, d, c[Math.min(i, c.length - 1)]);
		}
		return b;
	}

	private static Rig.Paint[] ramp(int[] c, int n, float from, float to, int seed) {
		Rig.Paint[] p = new Rig.Paint[n];
		for (int i = 0; i < n; i++) {
			float l = from + (to - from) * i / Math.max(1, n - 1);
			p[i] = cloth(c, l, seed + i);
		}
		return p;
	}

	/** Kleine Teilchen, die an einem Knochen entstehen und wegfliegen. */
	private static void sparks(Wear w, Rig.Bone up, int n, float wide, float dy, float dz, float size, float speed, int... colors) {
		for (int i = 0; i < n; i++) {
			int c = glow(colors[i % colors.length]);
			Rig.Bone b = w.rig.bone(up, 0, 0, 0);
			w.rig.box(b, -size / 2, -size / 2, -size / 2, size / 2, size / 2, size / 2, (s, x, y, iw, ih) -> c);
			float at = i / (float) n, sx = (rnd(i, 1, 8) - 0.5f) * 2 * wide, sz = (rnd(i, 2, 8) - 0.5f) * 2 * wide;
			w.moves.add(a -> {
				float life = (a.t() * speed + at) % 1;
				b.x = sx * (0.4f + life);
				b.z = sz * (0.4f + life) + dz * life;
				b.y = dy * life;
				b.scale = 0.02f + (float) Math.sin(Math.PI * Math.min(1, 0.15f + life * 0.85f));
				b.ry = a.t() * 8 + at * 300;
			});
		}
	}

	static boolean build(String id, Wear w) {
		return hat(id, w) || shoe(id, w) || back(id, w);
	}

	// ---------- Kopf ----------

	private static boolean hat(String id, Wear w) {
		Rig r = w.rig;
		Rig.Bone o = null0(w);
		switch (id) {
			case "fire_horns", "ice_horns" -> {
				boolean fire = id.startsWith("f");
				int[] c = fire ? LAVA : ICE, h = fire ? BLACK : WHITE;
				int g1 = glow(fire ? 0xFFFF8A2A : 0xFF6CDCFF), g2 = glow(fire ? 0xFFFFE08A : 0xFFE6FCFF);
				Rig.Paint scale = (s, x, y, iw, ih) -> tone(c, (fire ? 0.42f : 0.52f) + lit(s, x, y, iw, ih, 3) + ((x + y * 2) % 4 == 0 ? -0.16f : 0));
				r.box(o, -4.5f, -8.5f, -4.5f, 4.5f, -6, 4.5f, (s, x, y, iw, ih) -> s == Rig.D ? 0 : scale.at(s, x, y, iw, ih));
				r.box(o, -2, -9.3f, -4.8f, 2, -8.3f, 3, scale);
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone[] b = horn(w, o, s * 3, -8.2f, -1, -30, s * 58, 5, 2.4f, 1.5f, 0.4f, -10, -s * 15, ramp(h, 5, fire ? 0.3f : 0.62f, fire ? 0.66f : 1, 4));
					r.box(b[1], -1.45f, -0.6f, -1.45f, 1.45f, 0.1f, 1.45f, (d, x, y, iw, ih) -> x % 2 == 0 ? g1 : g2);
					r.box(b[3], -0.9f, -0.6f, -0.9f, 0.9f, 0, 0.9f, (d, x, y, iw, ih) -> g1);
					if (fire) {
						sparks(w, r.bone(b[4], 0, -2.2f, 0), 3, 0.4f, -3, 0.6f, 0.6f, 0.03f, 0xFFFFD060, 0xFFFF8A2A, 0xFFE8501A);
					} else {
						for (int i = 0; i < 3; i++) {
							r.box(r.bone(b[i], s * 0.9f, -1.2f, 0, 0, 0, s * (50 + i * 10)), -0.35f, -1.8f + i * 0.3f, -0.35f, 0.35f, 0, 0.35f, 0.6f, (d, x, y, iw, ih) -> y == 0 ? g2 : tone(ICE, 0.8f));
						}
					}
					Rig.Img ear = Rig.Img.of(pal('a', tone(c, 0.4f), 'b', tone(c, 0.6f), 'g', g1), "...a", ".aba", "abgb", ".abb", "..aa");
					Rig.Bone e = r.bone(o, s * 4.4f, -5.4f, 1);
					r.plate(e, s > 0 ? ear : ear.flipX(), s > 0 ? ear : ear.flipX(), s > 0 ? 0 : -4, -2.5f, 0, 0.7f);
					int q = s;
					w.moves.add(a -> {
						e.ry = -q * (30 + 8 * wave(a.t() * 0.1f));
						e.rz = -q * 14;
					});
				}
				for (int i = 0; i < 4; i++) { // Kamm
					Rig.Img sp = Rig.Img.of(pal('a', tone(h, 0.5f), 'b', tone(h, 0.8f), 'g', g1), "..b", ".ba", "baa", "gaa");
					r.plate(r.bone(o, 0, -9.1f, -2.4f + i * 2.2f, 0, 90, 0), sp.flipX(), sp.flipX(), -1.5f, -3.4f + i * 0.35f, 0, 0.8f);
				}
				Rig.Bone gem = r.bone(o, 0, -7.4f, -4.8f);
				r.plate(gem, Rig.Img.of(pal('a', tone(GOLD, 0.5f), 'b', tone(GOLD, 0.8f), 'g', g1, 'w', g2), ".bbb.", "bwgga", "bgggb", ".bgb.", "..a.."), null, -2.5f, -2, 0, 0.9f);
				w.moves.add(a -> gem.scale = 1 + 0.05f * wave(a.t() * 0.14f));
			}
			case "sun_tiara" -> {
				Map<Character, Integer> m = pal('a', GOLD[2], 'b', GOLD[3], 'c', GOLD[4], 'd', GOLD[5], 'e', GOLD[6], 'o', glow(0xFFFF9A3A), 'w', glow(0xFFFFF0B8));
				Rig.Img band = Rig.Img.of(m, "cdccedccdc", "babbobbaba");
				ring(w, r.bone(o, 0, -6.2f, 0), 4.6f, 4.6f, -1, 0.8f, 1, band);
				Rig.Img sun = Rig.Img.of(m, ".....d.....", "..d..d..d..", "d..d.e.d..d", ".d..ded..d.", "..dcdwdcd..", "ccdewowedcc", ".bbcdwdcbb.");
				Rig.Bone s1 = r.bone(o, 0, -6.4f, -4.9f, -10, 0, 0);
				r.plate(s1, sun, sun, -5.5f, -6.4f, 0, 0.9f);
				for (int s = -1; s <= 1; s += 2) {
					int dir = s;
					Rig.Bone[] f = chain(w, o, 4, s * 1.6f, -8, -3.6f, 0, -1.6f, 0);
					for (int i = 0; i < 4; i++) {
						int q = i;
						r.box(f[i], -0.3f, -1.7f, -0.3f, 0.3f, 0, 0.3f, cloth(BLACK, 0.4f, 1));
						w.moves.add(a -> {
							f[q].rz = dir * (q == 0 ? 16 : 12 + 3 * wave(a.t() * 0.12f - q));
							f[q].rx = (q == 0 ? -4 : -7) + 4 * wave(a.t() * 0.1f - q * 0.7f) + a.tx() * 0.3f;
						});
					}
					r.box(f[3], -0.8f, -2.9f, -0.8f, 0.8f, -1.5f, 0.8f, (d, x, y, iw, ih) -> glow(0xFFFFC85A));
					Map<Character, Integer> wi = pal('k', 0xFF5A2A10, 'o', ORANGE[3], 'p', ORANGE[5], 'y', glow(0xFFFFE08A));
					Rig.Img wing = Rig.Img.of(wi, "..kkk", ".kopk", "kopyk", "kpyok", ".kok.", "..k..");
					Rig.Bone b = r.bone(o, s * 4.7f, -6, 0.6f);
					r.plate(b, s > 0 ? wing : wing.flipX(), s > 0 ? wing : wing.flipX(), s > 0 ? 0 : -5, -4.2f, 0, 0.5f);
					w.moves.add(a -> b.ry = -dir * (42 + 26 * wave(a.t() * 0.28f)));
				}
				bits(w, 5, 6, 6, -6, -13, 0.6f, 0.012f, 0xFFFFE08A, 0xFFFFB84A);
			}
			case "soul_skull" -> {
				int soul = glow(0xFF3CE4FF), hot = glow(0xFFD6FCFF);
				Map<Character, Integer> m = pal('k', 0xFF16141C, 'e', soul, 'h', hot, 'n', BONE[0], 'c', BONE[1], '.', 0);
				Rig.Paint bone = (s, x, y, iw, ih) -> tone(BONE, 0.66f + lit(s, x, y, iw, ih, 5) - (rnd(x / 2, y / 2, s + 9) > 0.84f ? 0.2f : 0));
				String[] face = {"..........", "....c.....", ".kkk.ckkk.", ".keek.keek".substring(0, 10), ".khek.kehk".substring(0, 10), ".kkk..kkk."};
				r.box(o, -5, -10, -5, 5, -4, 5, (s, x, y, iw, ih) -> {
					if (s == Rig.D) {
						return 0;
					}
					if (s == Rig.N) {
						boolean eye = y >= 2 && y <= 4 && (x >= 1 && x <= 3 || x >= 6 && x <= 8), in = eye && y > 2 && (x == 2 || x == 3 || x == 6 || x == 7);
						if (in) {
							return x == 2 || x == 7 ? soul : hot;
						}
						if (eye) {
							return 0xFF16141C;
						}
						if (y == 5 && (x == 4 || x == 5)) {
							return 0xFF16141C;
						}
						if (x == 4 && y < 2 || x == 3 && y == 1) {
							return BONE[1];
						}
					}
					return bone.at(s, x, y, iw, ih);
				});
				r.box(o, -3, -4, -5.3f, 3, -2.6f, -3, (s, x, y, iw, ih) -> s == Rig.N || s == Rig.W || s == Rig.E ? x % 2 == 0 ? BONE[6] : BONE[2] : bone.at(s, x, y, iw, ih)); // Zaehne
				r.box(o, -5.2f, -5, -3.4f, -4.6f, -2.6f, 1, bone);
				r.box(o, 4.6f, -5, -3.4f, 5.2f, -2.6f, 1, bone);
				for (int s = -1; s <= 1; s += 2) {
					horn(w, o, s * 4, -8.8f, 0.6f, -10, s * 66, 5, 2.2f, 1.3f, 0.4f, -10, -s * 27, ramp(BONE, 5, 0.3f, 0.9f, 6));
				}
				Rig.Bone top = r.bone(o, 0, -10, 0);
				for (int i = 0; i < 3; i++) {
					int q = i;
					float h = 2.2f - i * 0.6f;
					Rig.Bone f = r.bone(top, 0, -i * 1.9f, 0);
					r.box(f, -h, -2.4f, -h, h, 0, h, (s, x, y, iw, ih) -> y == 0 && (x + s) % 2 == 0 && s < 4 ? 0 : q == 2 || rnd(x, y, s + q) > 0.72f ? hot : soul);
					w.moves.add(a -> {
						f.rz = 6 * wave(a.t() * 0.2f - q) + a.tz() * 0.3f;
						f.rx = 5 * wave(a.t() * 0.17f - q + 2) + a.tx() * 0.3f;
						f.scale = 1 + 0.08f * wave(a.t() * 0.45f + q * 2);
					});
				}
				sparks(w, top, 6, 2, -10, 1, 0.8f, 0.02f, 0xFF3CE4FF, 0xFFD6FCFF, 0xFF1A9CC8);
			}
			case "antler_crown" -> {
				ring(w, r.bone(o, 0, -6.6f, 0), 4.7f, 4.7f, -1.2f, 1.4f, 1, band(10, 2, (s, x, y, iw, ih) -> tone(MOSS, 0.42f + rnd(x, y, 3) * 0.4f)));
				Map<Character, Integer> m = pal('a', BROWN[4], 'b', BROWN[3], 'c', BROWN[5], 'd', BROWN[2], 'g', MOSS[3], 'h', MOSS[5]);
				Rig.Img an = Rig.Img.of(m, "......c...c", "..c..ca..ca", "..a..b..ca.", "..ac.a.ca..", "..ba.bcb...", "c..baab....", "ac.dab.....", ".babb......", "..dbg......", "..hg.......");
				Rig.Bone[] b = new Rig.Bone[2];
				for (int i = 0; i < 2; i++) {
					int s = i == 0 ? -1 : 1;
					b[i] = r.bone(o, s * 2.6f, -7, -0.6f, -8, s * -14, s * 6);
					r.plate(b[i], s > 0 ? an : an.flipX(), s > 0 ? an : an.flipX(), s > 0 ? -2 : -9, -9.6f, 0, 1.1f);
					Rig.Img leaf = Rig.Img.of(m, ".hh", "hgh", "gg.");
					for (int k = 0; k < 3; k++) { // haengende Ranken
						Rig.Bone[] v = chain(w, b[i], 2, s * (1.4f + k * 2.1f), -4.4f - k * 1.2f, 0, 0, 1.4f, 0);
						int q = k;
						r.box(v[0], -0.25f, 0, -0.25f, 0.25f, 1.5f, 0.25f, cloth(MOSS, 0.4f, k));
						r.plate(v[1], leaf, leaf, -1.5f, 0, 0, 0.4f, 0.7f);
						w.moves.add(a -> {
							v[0].rz = 12 * wave(a.t() * 0.1f + q * 2) + a.tz() * 0.8f;
							v[1].rz = 16 * wave(a.t() * 0.1f + q * 2 - 0.9f) + a.tz() * 0.5f;
							v[0].rx = a.tx() * 0.7f;
						});
					}
				}
				Rig.Img f1 = flower(PINK, 0xFFFFD86A, 0), f2 = flower(WHITE, 0xFFFFC83A, 1);
				float[][] at = {{0, 0, 0}, {-3, 0.3f, 1}, {3.2f, 0.2f, 1}};
				for (float[] p : at) {
					Rig.Img f = p[2] == 0 ? f1 : f2;
					r.plate(r.bone(o, p[0], -6.9f + p[1], -5.6f), f, f, -f.w / 2f, -f.h / 2f, 0, 0.6f, 0.9f);
				}
				r.box(o, -4.9f, -8.6f, 2.2f, -3.9f, -6.9f, 3.2f, cloth(BONE, 0.8f, 1)); // Pilz
				r.box(o, -5.6f, -9.8f, 1.5f, -3.2f, -8.5f, 3.9f, (s, x, y, iw, ih) -> rnd(x, y, s + 3) > 0.7f ? WHITE[6] : tone(RED, 0.6f + lit(s, x, y, iw, ih, 2)));
				bits(w, 4, 7, 7, -8, -14, 0.5f, 0.008f, 0xFFD8FF7A, 0xFFF6FFC0);
			}
			case "rain_cloud" -> {
				Rig.Bone c = r.bone(o, 0, -15.5f, 0);
				int[] grey = {0xFF3E4658, 0xFF535D72, 0xFF6C778E, 0xFF8A95AA, 0xFFA9B3C5, 0xFFC7CFDC, 0xFFE2E7EF};
				Rig.Paint puff = (s, x, y, iw, ih) -> tone(grey, (s == Rig.U ? 0.86f : s == Rig.D ? 0.16f : 0.78f - 0.5f * y / Math.max(1, ih)) + (rnd(x, y, s) - 0.5f) * 0.14f);
				r.box(c, -6, -2, -3.5f, 6, 1, 3.5f, puff);
				r.box(c, -3.5f, -4, -2.5f, 2, -2, 2.5f, puff);
				r.box(c, 0, -3.2f, -3, 4.6f, -1.6f, 2, puff);
				r.box(c, -4.5f, -1.4f, -4.6f, 3.5f, 0.6f, 4.6f, puff);
				r.box(c, -7, -1.2f, -2, 7, 0.4f, 2, puff);
				Rig.Img drop = Rig.Img.of(pal('a', glow(0xFF9ADCFF), 'b', glow(0xFF4EA8F0)), "a", "b", "b");
				for (int i = 0; i < 14; i++) {
					int q = i;
					float x = -5 + rnd(i, 1, 2) * 10, z = -3.4f + rnd(i, 2, 2) * 6.8f, at = rnd(i, 3, 2);
					Rig.Bone b = r.bone(c, x, 0, z);
					r.plate(b, drop, drop, -0.3f, 0, 0, 0.35f, 0.6f);
					w.moves.add(a -> {
						float l = (a.t() * 0.055f + at) % 1;
						b.y = 1 + l * l * 6.4f;
						b.ry = q * 40;
						b.scale = l > 0.92f ? 0.3f : 1;
					});
				}
				Rig.Img bolt = Rig.Img.of(pal('w', glow(0xFFFFFFFF), 'y', glow(0xFFFFE04A)), "..yy", ".yw.", "yww.", ".wwy", ".wy.", "wy..", "y...");
				Rig.Bone z1 = r.bone(c, 1.5f, 0.8f, -2), z2 = r.bone(c, -3, 0.8f, 1.6f);
				r.plate(z1, bolt, bolt, -2, 0, 0, 0.6f, 0.9f);
				r.plate(z2, bolt.flipX(), bolt.flipX(), -2, 0, 0, 0.6f, 0.8f);
				w.moves.add(a -> {
					float k = a.t() % 110;
					z1.hidden = !(k < 3 || k > 5 && k < 9);
					z2.hidden = !(k > 50 && k < 53 || k > 55 && k < 57);
					c.y = -15.5f + 0.5f * wave(a.t() * 0.07f);
					c.rz = 2 * wave(a.t() * 0.05f) + a.tz() * 0.3f;
					c.rx = a.tx() * 0.3f;
				});
			}
			case "viking" -> {
				Rig.Paint iron = (s, x, y, iw, ih) -> tone(STEEL, 0.6f + lit(s, x, y, iw, ih, 2) + ((x + y) % 5 == 0 ? -0.1f : 0));
				r.box(o, -4.6f, -9, -4.6f, 4.6f, -5.4f, 4.6f, (s, x, y, iw, ih) -> s == Rig.D ? 0 : y == ih - 1 && s < 4 ? x % 2 == 0 ? GOLD[5] : GOLD[2] : iron.at(s, x, y, iw, ih));
				r.box(o, -3.5f, -10.2f, -3.5f, 3.5f, -9, 3.5f, iron);
				r.box(o, -0.9f, -10.6f, -4.9f, 0.9f, -5.4f, 4.9f, (s, x, y, iw, ih) -> s == Rig.D ? 0 : tone(GOLD, 0.55f + lit(s, x, y, iw, ih, 3) + (y % 2 == 0 ? 0.12f : 0)));
				r.box(o, -4.9f, -6.3f, -4.9f, 4.9f, -5.2f, 4.9f, (s, x, y, iw, ih) -> s == Rig.D ? 0 : tone(GOLD, 0.5f + lit(s, x, y, iw, ih, 4) + (x % 3 == 1 ? 0.3f : 0)));
				r.box(o, -0.7f, -5.4f, -5, 0.7f, -2.6f, -4.3f, cloth(STEEL, 0.72f, 5));
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone[] b = horn(w, o, s * 4.4f, -7.4f, 0, 0, s * 78, 5, 2.1f, 1.5f, 0.4f, 0, -s * 24, ramp(BONE, 5, 0.58f, 0.96f, 7));
					r.box(b[0], -1.9f, -1, -1.9f, 1.9f, 0.3f, 1.9f, cloth(GOLD, 0.62f, 8));
					r.box(b[3], -0.95f, -0.6f, -0.95f, 0.95f, 0, 0.95f, cloth(GOLD, 0.7f, 8));
				}
			}
			case "kitsune_mask" -> {
				Map<Character, Integer> m = pal('a', WHITE[5], 'b', WHITE[4], 'c', WHITE[3], 'w', WHITE[6], 'r', RED[3], 's', RED[4], 'k', 0xFF1A1016, 'g', GOLD[4], 'n', 0xFF2A1218);
				String[] front = {"r......r", "ra....ar", "rsa..asr", "waarraaw", "abarraba", "rkkaakkr", "asagkasa".replace('k', 'g'), "basaasab", ".bannab.", "..brrb..", "...cc..."};
				Rig.Img f = Rig.Img.of(m, front), bk = new Rig.Img(f.w, f.h);
				for (int y = 0; y < f.h; y++) {
					for (int x = 0; x < f.w; x++) {
						boolean in = f.on(x - 1, y) && f.on(x + 1, y) && f.on(x, y - 1) && f.on(x, y + 1);
						bk.set(x, y, !f.on(x, y) ? 0 : in ? 0xFF5A4636 : WHITE[3]);
					}
				}
				Rig.Bone b = r.bone(o, -5.1f, -5.6f, -2.4f, 0, 52, 8);
				r.plate(b, bk, f, -4, -6, 0, 1.2f);
				r.box(b, -1, 1.6f, -1.8f, 1, 3.4f, -0.5f, (s, x, y, iw, ih) -> s == Rig.N && y == 0 ? 0xFF2A1218 : tone(WHITE, 0.86f + lit(s, x, y, iw, ih, 3)));
				ring(w, r.bone(o, 0, -5.2f, 0, 0, 0, 3), 4.35f, 4.35f, -0.5f, 0.5f, 1, band(9, 1, (s, x, y, iw, ih) -> RED[3]));
				for (int i = 0; i < 2; i++) {
					int q = i;
					Rig.Bone[] t = chain(w, o, 4, -3.4f + i * 1.3f, -5, 4.6f, 0, 1.7f, 0);
					for (int k = 0; k < 4; k++) {
						int kk = k;
						r.box(t[k], -0.35f, 0, -0.3f, 0.35f, 1.8f, 0.3f, cloth(RED, 0.5f + 0.06f * k, k));
						w.moves.add(a -> {
							t[kk].rx = (kk == 0 ? 8 : 0) + 5 * wave(a.t() * 0.1f - kk * 0.8f + q) + a.tx() * 0.5f;
							t[kk].rz = 4 * wave(a.t() * 0.08f - kk + q) + a.tz() * 0.5f;
						});
					}
					r.box(t[3], -0.8f, 1.6f, -0.8f, 0.8f, 3, 0.8f, cloth(GOLD, 0.66f, 9));
				}
			}
			case "astro_helmet" -> {
				Rig.Paint shell = (s, x, y, iw, ih) -> tone(WHITE, 0.82f + lit(s, x, y, iw, ih, 2));
				r.box(o, -5.6f, -0.9f, -5.6f, 5.6f, 0.7f, 5.6f, (s, x, y, iw, ih) -> s > 3 && x > 0 && y > 0 && x < iw - 1 && y < ih - 1 ? 0 : s < 4 && y == 0 && x % 4 == 1 ? ORANGE[3] : tone(STEEL, 0.62f + lit(s, x, y, iw, ih, 1)));
				r.box(o, -5.4f, -10, -5.4f, 5.4f, -0.8f, 5.4f, (s, x, y, iw, ih) -> {
					if (s == Rig.D) {
						return 0;
					}
					if (s == Rig.S || (s == Rig.U && y > 6) || (s == Rig.W ? x > 6 : s == Rig.E && x < iw - 7)) {
						return shell.at(s, x, y, iw, ih);
					}
					boolean rim = s != Rig.U && y == ih - 1 || x == 0 && s == Rig.N || x == iw - 1 && s == Rig.N;
					return rim ? 0x90CFEFFF : s == Rig.N && (x + y == 4 || x + y == 5) && y < 5 ? 0xB0FFFFFF : 0x3CA8DCFF;
				});
				for (int s = -1; s <= 1; s += 2) {
					r.box(o, s * 5.9f - 0.9f, -6.6f, -1.6f, s * 5.9f + 0.9f, -3.4f, 1.6f, (d, x, y, iw, ih) -> (d == Rig.W || d == Rig.E) && x == 1 && y == 1 ? glow(0xFF5AD8FF) : tone(ORANGE, 0.55f + lit(d, x, y, iw, ih, 3)));
				}
				Rig.Bone[] an = chain(w, o, 3, 5.4f, -6.8f, 0.6f, 0, -2, 0);
				for (int i = 0; i < 3; i++) {
					int q = i;
					r.box(an[i], -0.35f, -2.1f, -0.35f, 0.35f, 0, 0.35f, cloth(STEEL, 0.5f, i));
					w.moves.add(a -> {
						an[q].rx = 3 * wave(a.t() * 0.2f - q) + a.tx() * 0.4f;
						an[q].rz = (q == 0 ? 6 : 0) + 3 * wave(a.t() * 0.17f - q) + a.tz() * 0.4f;
					});
				}
				Rig.Bone led = r.bone(an[2], 0, -2.7f, 0), off = r.bone(an[2], 0, -2.7f, 0);
				r.box(led, -0.9f, -0.9f, -0.9f, 0.9f, 0.9f, 0.9f, (s, x, y, iw, ih) -> glow(x + y == 0 ? 0xFFFFC8C0 : 0xFFFF4636));
				r.box(off, -0.85f, -0.85f, -0.85f, 0.85f, 0.85f, 0.85f, (s, x, y, iw, ih) -> tone(RED, 0.4f));
				w.moves.add(a -> led.hidden = a.t() % 30 > 15);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ---------- Schuhe ----------

	private static boolean shoe(String id, Wear w) {
		Rig r = w.rig;
		Rig.Bone o = null0(w);
		switch (id) {
			case "winged_sandals" -> {
				Rig.Paint strap = (s, x, y, iw, ih) -> s > 3 ? 0 : (x + y) % 4 == 0 || (x - y + 8) % 4 == 0 ? tone(GOLD, 0.62f + lit(s, x, y, iw, ih, 2)) : 0;
				r.box(o, -2.3f, 4, -2.3f, 2.3f, 10, 2.3f, strap);
				r.box(o, -2.45f, 4, -2.45f, 2.45f, 5, 2.45f, cloth(GOLD, 0.7f, 3));
				r.box(o, -2.4f, 9.6f, -2.9f, 2.4f, 10.9f, 2.4f, cloth(GOLD, 0.56f, 4));
				r.box(o, -2.5f, 11.1f, -3.7f, 2.5f, 12.1f, 2.6f, cloth(BROWN, 0.55f, 5));
				r.box(o, -2.35f, 10.2f, -3.4f, 2.35f, 11.2f, -2.4f, cloth(GOLD, 0.66f, 6));
				Map<Character, Integer> m = pal('a', WHITE[6], 'b', WHITE[5], 'c', WHITE[4], 'd', WHITE[3], 'g', GOLD[5]);
				Rig.Img f1 = Rig.Img.of(m, ".aaab.", "gabbbaa", "gcbcbb."), up = Rig.Img.of(m, "...aabaa", ".aabbabb", "gabbcbb.", "gbccbc..", ".gdcd...");
				for (int i = 0; i < 2; i++) {
					int q = i;
					Rig.Bone b = r.bone(o, -2.5f, 7.4f - i * 0.4f, 0.4f + i * 0.5f);
					Rig.Img im = i == 0 ? up : Rig.Img.of(m, "..aaba", "gabbab", "gcbcb.", ".dcd..");
					r.plate(r.bone(b, 0, 0, 0, 0, -90, 0), im, im, 0, -3.5f + i, 0, 0.5f, 0.8f);
					w.moves.add(a -> {
						b.ry = -14 - q * 26 - 18 * wave(a.t() * 0.34f - q * 0.5f);
						b.rx = -16 + 8 * wave(a.t() * 0.34f - 0.6f);
					});
				}
				bits(w, 3, 3.4f, 3.4f, 12, 6, 0.5f, 0.012f, 0xFFFFF2C0, 0xFFFFD86A);
			}
			case "fire_claws", "ice_claws" -> {
				boolean fire = id.startsWith("f");
				int[] c = fire ? LAVA : ICE, cl = fire ? BLACK : WHITE;
				int g1 = glow(fire ? 0xFFFF7A22 : 0xFF74E0FF), g2 = glow(fire ? 0xFFFFD86A : 0xFFE8FDFF);
				Rig.Paint sc = (s, x, y, iw, ih) -> (x + y * 2) % 4 == 0 ? tone(c, 0.22f) : (x * 2 + y * 3) % 13 == 5 ? g1 : tone(c, (fire ? 0.5f : 0.6f) + lit(s, x, y, iw, ih, 3));
				boot(w, 5.6f, sc, sc, (s, x, y, iw, ih) -> tone(cl, fire ? 0.3f : 0.7f));
				r.box(o, -2.9f, 4.8f, -2.9f, 2.9f, 6.2f, 2.9f, (s, x, y, iw, ih) -> tone(c, (fire ? 0.3f : 0.84f) + lit(s, x, y, iw, ih, 4)));
				for (int i = 0; i < 3; i++) { // Krallen vorn
					Rig.Bone b = r.bone(o, -1.6f + i * 1.6f, 10.6f, -3.6f, 62, 0, 0), e = r.bone(b, 0, -1.5f, 0, 34, 0, 0);
					r.box(b, -0.6f, -1.7f, -0.6f, 0.6f, 0.3f, 0.6f, cloth(cl, fire ? 0.44f : 0.8f, i));
					r.box(e, -0.4f, -1.2f, -0.4f, 0.4f, 0.2f, 0.4f, cloth(cl, fire ? 0.8f : 1, i));
				}
				for (int i = 0; i < 3; i++) { // Zacken hinten
					Rig.Img sp = Rig.Img.of(pal('a', tone(cl, 0.5f), 'b', tone(cl, 0.85f), 'g', g1), "..b", ".ba", "gaa");
					r.plate(r.bone(o, 0, 5.6f + i * 1.9f, 2.3f, 0, -90, 0), sp, sp, 0, -2, 0, 0.8f, 0.9f - i * 0.12f);
				}
				if (fire) {
					for (int i = 0; i < 3; i++) {
						int q = i;
						Rig.Img fl = Rig.Img.of(pal('r', glow(0xFFE8501A), 'o', g1, 'y', g2), ".r..", ".or.", "royr", "oyyo", ".yy.");
						Rig.Bone b = r.bone(o, -2.7f, 9.6f, -1 + i * 1.5f);
						r.plate(r.bone(b, 0, 0, 0, 0, 90, 0), fl, fl, -2, -4.4f, 0, 0.3f, 0.7f);
						w.moves.add(a -> {
							b.scale = 0.85f + 0.2f * wave(a.t() * 0.6f + q * 2);
							b.rz = -12 + 6 * wave(a.t() * 0.3f + q);
						});
					}
					bits(w, 5, 3.2f, 3.2f, 11, 3, 0.6f, 0.02f, 0xFFFFD060, 0xFFFF8A2A, 0xFFE8501A);
				} else {
					for (int i = 0; i < 3; i++) {
						r.box(r.bone(o, -2.5f, 10.6f - i * 1.3f, -1 + i * 1.3f, 0, 0, -54 + i * 12), -0.5f, -2.6f, -0.5f, 0.5f, 0.3f, 0.5f, 0.8f, (s, x, y, iw, ih) -> y == 0 ? g2 : tone(ICE, 0.8f));
					}
					bits(w, 5, 3.6f, 3.6f, 6, 12, 0.6f, 0.01f, 0xFFFFFFFF, 0xFFA8ECFF);
				}
			}
			case "sun_boots" -> {
				boot(w, 6, (s, x, y, iw, ih) -> tone(ORANGE, 0.5f + lit(s, x, y, iw, ih, 2) + (s == Rig.N && x == iw / 2 ? 0.25f : 0)), cloth(GOLD, 0.66f, 3), (s, x, y, iw, ih) -> x % 3 == 0 ? glow(0xFFFFC84A) : tone(GOLD, 0.3f));
				Rig.Img pet = Rig.Img.of(pal('a', ORANGE[4], 'b', ORANGE[5], 'c', ORANGE[3], 'y', GOLD[6]), ".y.", "aba", "aba", "cac");
				for (int i = 0; i < 8; i++) {
					Rig.Bone q = r.bone(o, 0, 6.4f, 0, 0, i * 45, 0), b = r.bone(q, 0, 0, -2.4f);
					int k = i;
					r.plate(b, pet, pet, -1.5f, -3.6f, 0, 0.5f, 0.9f);
					w.moves.add(a -> b.rx = 26 + 5 * wave(a.t() * 0.1f + k));
				}
				r.box(o, -2.6f, 6, -2.6f, 2.6f, 7, 2.6f, cloth(GOLD, 0.74f, 4));
				Rig.Img gem = Rig.Img.of(pal('g', GOLD[4], 'h', GOLD[6], 'o', glow(0xFFFF9A3A), 'w', glow(0xFFFFF0B8)), ".h.", "hwg", "gog", ".g.");
				r.plate(r.bone(o, 0, 9, -3), gem, gem, -1.5f, -2, 0, 0.6f, 0.9f);
				Rig.Img wing = Rig.Img.of(pal('k', 0xFF5A2A10, 'o', ORANGE[3], 'p', ORANGE[5], 'y', glow(0xFFFFE08A)), "...kk", ".kkpk", "kopyk", "koyk.", ".kk..");
				Rig.Bone b = r.bone(o, -2.6f, 9, 1);
				r.plate(r.bone(b, 0, 0, 0, 0, -90, 0), wing, wing, 0, -3.5f, 0, 0.4f, 0.9f);
				w.moves.add(a -> b.ry = -30 - 24 * wave(a.t() * 0.3f));
			}
			case "soul_boots" -> {
				int soul = glow(0xFF3CE4FF), hot = glow(0xFFD6FCFF);
				boot(w, 5.6f, (s, x, y, iw, ih) -> ih > 3 && s < 4 && (x + y * 3) % 11 == 4 ? soul : tone(SOUL, 0.36f + lit(s, x, y, iw, ih, 2)), cloth(SOUL, 0.5f, 3), (s, x, y, iw, ih) -> x % 2 == 0 ? soul : tone(SOUL, 0.1f));
				for (int i = 0; i < 3; i++) { // Rippen
					r.box(o, -2.75f, 6 + i * 1.5f, -2.75f, 2.75f, 6.8f + i * 1.5f, 2, (s, x, y, iw, ih) -> s == Rig.S || s == Rig.N && (x == iw / 2 || x == iw / 2 - 1) ? 0 : tone(BONE, 0.7f + lit(s, x, y, iw, ih, 4)));
				}
				r.plate(r.bone(o, 0, 9.4f, -3.9f, -14, 0, 0), Rig.Img.of(pal('a', BONE[5], 'b', BONE[3], 'e', soul, 'k', 0xFF16141C), ".aaa.", "aaaab", "ekaek", "abkab", ".b.b."), null, -2.25f, -2.4f, 0, 0.8f, 0.9f);
				for (int i = 0; i < 3; i++) {
					r.box(r.bone(o, -1.5f + i * 1.5f, 11, -3.8f, 66, 0, 0), -0.45f, -1.8f, -0.45f, 0.45f, 0.2f, 0.45f, 0.8f, cloth(BONE, 0.86f, i));
				}
				for (int i = 0; i < 3; i++) {
					int q = i;
					Rig.Img fl = Rig.Img.of(pal('r', glow(0xFF1A9CC8), 'o', soul, 'y', hot), ".r..", ".or.", "royr", "oyyo", ".yy.");
					Rig.Bone b = r.bone(o, -2.8f, 11.8f, -2 + i * 2);
					r.plate(r.bone(b, 0, 0, 0, 0, 90, 0), fl, fl, -2, -4.6f, 0, 0.3f, 0.75f);
					w.moves.add(a -> b.scale = 0.8f + 0.25f * wave(a.t() * 0.5f + q * 2));
				}
				bits(w, 5, 3.4f, 3.4f, 12, 4, 0.6f, 0.015f, 0xFF3CE4FF, 0xFFD6FCFF);
			}
			case "moss_boots" -> {
				boot(w, 5.8f, (s, x, y, iw, ih) -> tone(BROWN, 0.5f + lit(s, x, y, iw, ih, 2) + (s == Rig.N && x % 2 == 1 && y > 0 && y < ih - 1 ? 0.2f : 0)), cloth(BROWN, 0.6f, 3), cloth(BROWN, 0.16f, 4));
				r.box(o, -2.8f, 4.9f, -2.8f, 2.8f, 6.5f, 2.8f, (s, x, y, iw, ih) -> s < 4 && y == ih - 1 && rnd(x, s, 5) > 0.55f ? 0 : tone(MOSS, 0.44f + rnd(x, y, s + 2) * 0.4f));
				r.box(o, -2.5f, 8.9f, -3.9f, 2.5f, 9.8f, -1.8f, (s, x, y, iw, ih) -> s < 4 && rnd(x, s, 7) > 0.5f ? 0 : tone(MOSS, 0.5f + rnd(x, y, s) * 0.35f));
				Rig.Bone m1 = r.bone(o, -2.8f, 8.2f, 0.4f, 0, 0, -22), m2 = r.bone(o, -2.6f, 9.8f, -1.2f, 0, 0, -38);
				r.box(m1, -0.5f, -2, -0.5f, 0.5f, 0.4f, 0.5f, cloth(BONE, 0.8f, 1));
				r.box(m1, -1.7f, -3.4f, -1.7f, 1.7f, -1.9f, 1.7f, (s, x, y, iw, ih) -> s == Rig.D ? BONE[4] : rnd(x, y, s + 3) > 0.68f ? WHITE[6] : tone(RED, 0.58f + lit(s, x, y, iw, ih, 2)));
				r.box(m2, -0.4f, -1.2f, -0.4f, 0.4f, 0.4f, 0.4f, 0.8f, cloth(BONE, 0.8f, 1));
				r.box(m2, -1.1f, -2.1f, -1.1f, 1.1f, -1.1f, 1.1f, (s, x, y, iw, ih) -> s == Rig.D ? BONE[4] : tone(RED, 0.66f + lit(s, x, y, iw, ih, 2)));
				Rig.Img fl = flower(WHITE, 0xFFFFC83A, 1);
				r.plate(r.bone(o, 1, 9.1f, -4, -40, 0, 0), fl, fl, -1.5f, -1.5f, 0, 0.5f, 0.7f);
				w.moves.add(a -> m1.rz = -22 + 5 * wave(a.t() * 0.09f));
				bits(w, 3, 3.6f, 3.6f, 10, 4, 0.4f, 0.008f, 0xFFD8FF7A, 0xFFF6FFC0);
			}
			case "fallen_boots" -> {
				int cr = glow(0xFFFF3A4A), ch = glow(0xFFFF9A8A);
				Rig.Paint plate = (s, x, y, iw, ih) -> {
					int k = (x * 5 + y * 3 + s * 2) % 12;
					return ih > 2 && s < 4 && (k == 0 || k == 5 && y > 1) ? k == 0 ? cr : ch : tone(BLACK, 0.34f + lit(s, x, y, iw, ih, 2) * 1.2f);
				};
				boot(w, 5, plate, cloth(BLACK, 0.48f, 3), (s, x, y, iw, ih) -> x % 3 == 0 ? cr : tone(BLACK, 0.08f));
				r.box(o, -2.8f, 6.4f, -3, 2.8f, 8, 0, (s, x, y, iw, ih) -> tone(STEEL, 0.26f + lit(s, x, y, iw, ih, 4)));
				r.plate(r.bone(o, 0, 6.2f, -3, 10, 0, 0), Rig.Img.of(pal('a', STEEL[2], 'b', STEEL[1], 'c', STEEL[4], 'r', cr), "..c..", ".cac.", "carab", ".bab.", "..b.."), null, -2.5f, -3, 0, 0.8f, 0.9f);
				for (int i = 0; i < 4; i++) { // Dornen
					Rig.Bone b = r.bone(o, -2.4f, 5.6f + i * 1.5f, (i % 2) * 1.6f - 0.8f, 0, 0, -58 - i * 5);
					r.box(b, -0.5f, -1.5f, -0.5f, 0.5f, 0.3f, 0.5f, cloth(BLACK, 0.5f, i));
					r.box(b, -0.28f, -2.6f, -0.28f, 0.28f, -1.4f, 0.28f, 0.6f, cloth(STEEL, 0.5f, i));
				}
				Rig.Img f = Rig.Img.of(pal('a', BLACK[3], 'b', BLACK[4], 'c', BLACK[2]), "..ab", ".abb", "abbc", "abc.", "ac..");
				Rig.Bone fe = r.bone(o, -2.5f, 6.6f, 1.6f);
				r.plate(r.bone(fe, 0, 0, 0, 0, -90, 0), f, f, 0, -4, 0, 0.4f, 0.9f);
				w.moves.add(a -> fe.ry = -24 - 12 * wave(a.t() * 0.14f));
				bits(w, 4, 3.4f, 3.4f, 11, 4, 0.5f, 0.014f, 0xFFFF3A4A, 0xFF8A1420);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	// ---------- Ruecken: Koerper y 0..12, Ruecken bei z = 2 ----------

	private static boolean back(String id, Wear w) {
		Rig r = w.rig;
		Rig.Bone o = null0(w);
		switch (id) {
			case "balloons" -> {
				int[][] cs = {RED, YELLOW, SKY, PINK, GREEN};
				r.box(o, -1, 3.4f, 2, 1, 5.2f, 3, cloth(GOLD, 0.6f, 1));
				for (int i = 0; i < 5; i++) {
					int q = i;
					int[] c = cs[i];
					float side = i - 2, len = 3.1f + (i % 2) * 0.7f;
					Rig.Bone[] s = chain(w, o, 5, side * 0.25f, 4.2f, 2.8f, 0, -len, 0);
					for (int k = 0; k < 5; k++) {
						int kk = k;
						r.box(s[k], -0.12f, -len, -0.12f, 0.12f, 0, 0.12f, (d, x, y, iw, ih) -> WHITE[4]);
						w.moves.add(a -> {
							s[kk].rz = (kk == 0 ? side * 20 : side * -2.5f) + 3.5f * wave(a.t() * 0.06f - kk * 0.5f + q * 1.3f) + a.tz() * 0.35f;
							s[kk].rx = (kk == 0 ? -20 - (q % 2) * 12 : 5) + 3 * wave(a.t() * 0.05f - kk * 0.5f + q * 2) + a.tx() * 0.35f;
						});
					}
					Rig.Bone b = r.bone(s[4], 0, -len, 0);
					Rig.Paint rub = (d, x, y, iw, ih) -> d == Rig.N && iw > 4 && ih > 4 && x == 1 && (y == 1 || y == 2) || d == Rig.W && iw > 4 && x == 1 && y == 1 ? 0xFFFFFFFF : tone(c, 0.64f + (d == Rig.U ? 0.14f : d == Rig.D ? -0.24f : 0) + (d < 4 ? 0.1f - 0.26f * y / Math.max(1, ih) : 0));
					r.box(b, -0.6f, -0.8f, -0.6f, 0.6f, 0, 0.6f, cloth(c, 0.3f, 2));
					r.box(b, -1.5f, -1.6f, -1.5f, 1.5f, -0.7f, 1.5f, rub);
					r.box(b, -2.5f, -7, -2.5f, 2.5f, -1.5f, 2.5f, rub);
					r.box(b, -1.8f, -7.7f, -1.8f, 1.8f, -7, 1.8f, rub);
					w.moves.add(a -> b.ry = 18 * wave(a.t() * 0.04f + q));
				}
			}
			case "teddy" -> {
				Rig.Paint fur = (s, x, y, iw, ih) -> tone(BROWN, 0.66f + lit(s, x, y, iw, ih, 2) + ((x + y) % 3 == 0 ? 0.06f : 0));
				Rig.Bone b = r.bone(o, 0, 3, 2.1f);
				r.box(b, -3, 0, 0, 3, 7, 3.6f, (s, x, y, iw, ih) -> s == Rig.S && x > 0 && x < iw - 1 && y > 1 && y < ih - 1 ? tone(BONE, 0.7f + lit(s, x, y, iw, ih, 3)) : fur.at(s, x, y, iw, ih));
				r.box(b, -1.6f, 3, 3.5f, 1.6f, 5.4f, 4.2f, (s, x, y, iw, ih) -> s == Rig.S && y == 0 ? GOLD[4] : tone(BROWN, 0.4f + lit(s, x, y, iw, ih, 4))); // Tasche
				Rig.Bone h = r.bone(b, 0, 0.4f, 1.8f);
				Map<Character, Integer> m = pal('k', 0xFF15121C, 's', 0xFFFFFFFF, 'p', PINK[3]);
				r.box(h, -3.5f, -5.6f, -2, 3.5f, 0, 3, (s, x, y, iw, ih) -> s == Rig.S && y == 2 && (x == 1 || x == iw - 2) ? 0xFF15121C : s == Rig.S && y == 1 && (x == 1 || x == iw - 2) ? 0xFFFFFFFF : s == Rig.S && y == 3 && (x == 0 || x == iw - 1) ? PINK[3] : fur.at(s, x, y, iw, ih));
				r.box(h, -1.5f, -2.9f, 3, 1.5f, -0.6f, 4, (s, x, y, iw, ih) -> s == Rig.S && y == 0 && x == 1 ? 0xFF2A1712 : tone(BONE, 0.74f + lit(s, x, y, iw, ih, 5)));
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					r.box(h, s * 3 - 1.3f, -7.2f, -0.4f, s * 3 + 1.3f, -4.8f, 1, (d, x, y, iw, ih) -> d == Rig.S && x == 1 && y > 0 ? PINK[3] : fur.at(d, x, y, iw, ih));
					Rig.Bone arm = r.bone(b, s * 3, 1, 1.4f);
					r.box(arm, -1.1f, -1, -3.6f, 1.1f, 1.2f, 1.2f, fur); // umarmt die Schultern
					r.box(o, s * 3.2f - 1, 2.4f, -2.6f, s * 3.2f + 1, 4.6f, -1.9f, (d, x, y, iw, ih) -> d == Rig.N ? y == 0 ? BROWN[4] : PINK[3] : fur.at(d, x, y, iw, ih));
					Rig.Bone leg = r.bone(b, s * 1.9f, 6.6f, 2.2f);
					r.box(leg, -1.3f, -0.6f, -1, 1.3f, 3, 1.6f, (d, x, y, iw, ih) -> d == Rig.D ? PINK[3] : fur.at(d, x, y, iw, ih));
					w.moves.add(a -> leg.rx = 24 + 8 * wave(a.t() * 0.12f + q) + a.tx() * 0.8f);
				}
				Rig.Img bow = Rig.Img.of(pal('a', RED[3], 'b', RED[4], 'c', RED[5]), "ba.ab", "bacab", "ba.ab");
				r.plate(r.bone(b, 0, 0.6f, 4.2f), bow, bow, -2.5f, -1.2f, 0, 0.6f);
				w.moves.add(a -> {
					h.rz = 5 * wave(a.t() * 0.05f) + a.tz() * 0.4f;
					h.rx = 3 * wave(a.t() * 0.07f) + a.tx() * 0.35f;
				});
			}
			case "explorer_pack" -> {
				Rig.Paint hide = (s, x, y, iw, ih) -> tone(BROWN, 0.58f + lit(s, x, y, iw, ih, 2));
				r.box(o, -4, 1.4f, 2.1f, 4, 10.6f, 6, hide);
				r.box(o, -4.3f, 0.8f, 2, 4.3f, 4.6f, 6.4f, (s, x, y, iw, ih) -> s < 4 && y == ih - 1 ? tone(BROWN, 0.28f) : tone(BROWN, 0.72f + lit(s, x, y, iw, ih, 3)));
				for (int s = -1; s <= 1; s += 2) {
					r.box(o, s * 2.2f - 0.5f, 3, 6.3f, s * 2.2f + 0.5f, 7, 6.9f, cloth(BROWN, 0.3f, 4));
					r.box(o, s * 2.2f - 0.7f, 5, 6.5f, s * 2.2f + 0.7f, 6.4f, 7.2f, cloth(GOLD, 0.7f, 5));
					r.box(o, s * 3 - 0.8f, -0.4f, -2.5f, s * 3 + 0.8f, 0.4f, 2.4f, cloth(BROWN, 0.36f, 6)); // Traeger
					r.box(o, s * 3 - 0.8f, 0.2f, -2.5f, s * 3 + 0.8f, 9, -2, (d, x, y, iw, ih) -> y == 4 ? GOLD[4] : tone(BROWN, 0.36f + lit(d, x, y, iw, ih, 6)));
				}
				r.box(o, -3, 7, 5.9f, 3, 10.2f, 7.2f, (s, x, y, iw, ih) -> s == Rig.S && y == 0 ? tone(BROWN, 0.3f) : tone(BROWN, 0.66f + lit(s, x, y, iw, ih, 7)));
				// Schlafsack
				Rig.Paint roll = (s, x, y, iw, ih) -> s == Rig.W || s == Rig.E ? (x == 0 || y == 0 || x == iw - 1 || y == ih - 1) ? GREEN[3] : (x + y) % 2 == 0 ? WHITE[4] : GREEN[2] : x == 2 || x == iw - 3 ? BROWN[1] : tone(GREEN, 0.56f + lit(s, x, y, iw, ih, 8));
				r.box(o, -5, -2.4f, 2.6f, 5, 0.9f, 5.9f, roll);
				r.box(o, -4.9f, -1.9f, 2.1f, 4.9f, 0.4f, 6.4f, roll);
				// Laterne und Flasche
				Rig.Bone lan = r.bone(o, -4.6f, 4.4f, 4.4f);
				r.box(lan, -0.2f, 0, -0.2f, 0.2f, 1.2f, 0.2f, cloth(STEEL, 0.3f, 1));
				r.box(lan, -1.2f, 1.2f, -1.2f, 1.2f, 1.9f, 1.2f, cloth(STEEL, 0.34f, 1));
				r.box(lan, -0.9f, 1.9f, -0.9f, 0.9f, 3.9f, 0.9f, (s, x, y, iw, ih) -> glow((x + y) % 2 == 0 ? 0xFFFFE08A : 0xFFFFB84A));
				r.box(lan, -1.2f, 3.9f, -1.2f, 1.2f, 4.6f, 1.2f, cloth(STEEL, 0.3f, 1));
				r.box(o, 4.2f, 5.4f, 3.2f, 6, 10, 5, (s, x, y, iw, ih) -> y == 0 ? STEEL[2] : y == 2 ? WHITE[5] : tone(SKY, 0.5f + lit(s, x, y, iw, ih, 2)));
				r.box(o, 4.6f, 4.5f, 3.6f, 5.6f, 5.4f, 4.6f, cloth(STEEL, 0.6f, 2));
				w.moves.add(a -> {
					lan.rz = 6 * wave(a.t() * 0.1f) + a.tz() * 1.2f;
					lan.rx = 5 * wave(a.t() * 0.09f + 1) + a.tx() * 1.2f;
				});
			}
			case "katana" -> {
				Rig.Bone b = r.bone(o, 0, 6, 3, 0, 0, -48);
				int[] lac = {0xFF16080C, 0xFF2A0C12, 0xFF4A1018, 0xFF74161F, 0xFFA0222A, 0xFFC93A3C, 0xFFF07A72};
				Rig.Paint sh = (s, x, y, iw, ih) -> tone(lac, 0.5f + (s == Rig.U ? 0.2f : s == Rig.D ? -0.2f : 0) + (x == 0 ? 0.24f : 0) + (y % 9 == 4 ? 0.14f : 0));
				Rig.Bone s1 = b, s2 = r.bone(s1, 0, 3, 0, 0, 0, 3), s3 = r.bone(s2, 0, 6, 0, 0, 0, 3);
				r.box(s1, -0.9f, -5, -0.6f, 0.9f, 3.1f, 0.6f, sh);
				r.box(s2, -0.9f, 0, -0.6f, 0.9f, 6.1f, 0.6f, sh);
				r.box(s3, -0.9f, 0, -0.6f, 0.9f, 4, 0.6f, sh);
				r.box(s3, -1, 3.4f, -0.75f, 1, 4.6f, 0.75f, cloth(GOLD, 0.66f, 1));
				r.box(b, -1.1f, -5.5f, -0.8f, 1.1f, -4.6f, 0.8f, cloth(GOLD, 0.72f, 2));
				r.box(b, -1.9f, -6.2f, -1.5f, 1.9f, -5.5f, 1.5f, (s, x, y, iw, ih) -> tone(GOLD, 0.5f + lit(s, x, y, iw, ih, 3) + ((x + y) % 2 == 0 ? 0.14f : 0)));
				r.box(b, -0.8f, -11.6f, -0.65f, 0.8f, -6.2f, 0.65f, (s, x, y, iw, ih) -> (x + y) % 2 == 0 ? tone(BLACK, 0.5f) : tone(WHITE, 0.8f));
				r.box(b, -0.95f, -12.4f, -0.8f, 0.95f, -11.5f, 0.8f, cloth(GOLD, 0.62f, 4));
				r.box(b, -1.1f, -2.4f, -0.8f, 1.1f, -1, 0.8f, cloth(BLACK, 0.5f, 5));
				Rig.Bone[] t = chain(w, b, 4, 0.6f, -1.6f, 0.9f, 0, 1.5f, 0);
				for (int i = 0; i < 4; i++) {
					int q = i;
					r.box(t[i], i == 3 ? -0.6f : -0.3f, 0, -0.3f, i == 3 ? 0.6f : 0.3f, i == 3 ? 2.2f : 1.6f, 0.3f, cloth(i == 3 ? GOLD : RED, 0.6f, i));
					w.moves.add(a -> {
						t[q].rz = (q == 0 ? 48 : 0) + 6 * wave(a.t() * 0.09f - q * 0.8f) + a.tz() * 0.6f;
						t[q].rx = 5 * wave(a.t() * 0.08f - q * 0.8f) + a.tx() * 0.6f;
					});
				}
			}
			case "rune_blade" -> {
				Rig.Bone b = r.bone(o, -0.6f, 6.6f, 3.4f, 0, 0, -140);
				b.scale = 0.84f;
				int g = glow(0xFFC07CFF), h = glow(0xFFF0DCFF);
				int[] nether = {0xFF1A1418, 0xFF2A2228, 0xFF3C3238, 0xFF51464C, 0xFF695C62, 0xFF867880, 0xFFACA0A6};
				String[] rune = {"g", "g", ".", "g", ".", "h", "g", ".", "g", "g", ".", "h", "."};
				Rig.Img blade = new Rig.Img(7, 22);
				for (int y = 0; y < 22; y++) {
					int half = y < 4 ? y : 3;
					for (int x = 3 - half; x <= 3 + half; x++) {
						boolean edge = x == 3 - half || x == 3 + half;
						blade.set(x, y, edge ? nether[5 + (y + x) % 2] : x == 3 && y > 3 ? rune[y % 13].equals(".") ? nether[1] : rune[y % 13].equals("h") ? h : g : (x == 2 || x == 4) && y > 4 && y % 5 == 1 ? g : nether[2 + (x > 3 ? 0 : 1)]);
					}
				}
				r.plate(b, blade, blade, -3.5f, -17, 0, 1.1f);
				Rig.Img guard = Rig.Img.of(pal('a', GOLD[3], 'b', GOLD[4], 'c', GOLD[5], 'd', GOLD[2], 'g', g, 'h', h), "c.........c", "bcbbcgcbbcb", ".dabghgbad.", "...dagad...");
				r.plate(b, guard, guard, -5.5f, 4, 0, 2);
				r.box(b, -0.9f, 7.6f, -0.8f, 0.9f, 13, 0.8f, (s, x, y, iw, ih) -> (x + y) % 3 == 0 ? BROWN[4] : tone(BROWN, 0.32f));
				r.box(b, -1.5f, 12.8f, -1.3f, 1.5f, 15, 1.3f, (s, x, y, iw, ih) -> s < 4 && x == 1 && y == 0 ? h : tone(GOLD, 0.56f + lit(s, x, y, iw, ih, 2)));
				r.box(o, -4.2f, 5.4f, 1.9f, 4.2f, 6.8f, 4, (s, x, y, iw, ih) -> x == 4 && s == Rig.S ? GOLD[5] : tone(BROWN, 0.4f + lit(s, x, y, iw, ih, 3)));
				Rig.Bone p = r.bone(b, 0, -6, 0);
				sparks(w, p, 7, 4, -7, 1.4f, 0.7f, 0.012f, 0xFFC07CFF, 0xFFF0DCFF, 0xFF7A3AD0);
			}
			case "jetpack" -> {
				Rig.Paint hull = (s, x, y, iw, ih) -> y == 2 && s < 4 ? ORANGE[3] : tone(WHITE, 0.78f + lit(s, x, y, iw, ih, 2) - (x == iw - 1 ? 0.14f : 0));
				r.box(o, -2, 2, 2, 2, 9, 4, (s, x, y, iw, ih) -> s == Rig.S && x > 0 && x < iw - 1 && y == 2 ? glow(x % 2 == 0 ? 0xFF5AF0A0 : 0xFF5AD8FF) : tone(STEEL, 0.4f + lit(s, x, y, iw, ih, 3)));
				for (int s = -1; s <= 1; s += 2) {
					float c = s * 3;
					r.box(o, c - 1.8f, 1, 2.1f, c + 1.8f, 9.4f, 5.7f, hull);
					r.box(o, c - 1.3f, -0.4f, 2.6f, c + 1.3f, 1, 5.2f, cloth(ORANGE, 0.56f, 4));
					r.box(o, c - 0.5f, -1.4f, 3.4f, c + 0.5f, -0.4f, 4.4f, cloth(STEEL, 0.6f, 4));
					r.box(o, c - 1.2f, 9.4f, 2.7f, c + 1.2f, 10.4f, 5.1f, cloth(STEEL, 0.3f, 5));
					r.box(o, c - 1.7f, 10.4f, 2.2f, c + 1.7f, 11.6f, 5.6f, cloth(STEEL, 0.5f, 6));
					Rig.Img fin = Rig.Img.of(pal('a', ORANGE[3], 'b', ORANGE[4], 'c', ORANGE[2]), "a..", "ba.", "bba", "cba", ".cc");
					r.plate(r.bone(o, s * 4.8f, 5, 3.9f), s > 0 ? fin : fin.flipX(), s > 0 ? fin : fin.flipX(), s > 0 ? 0 : -3, 0, 0, 0.8f);
					r.box(o, s * 3 - 0.7f, -0.4f, -2.5f, s * 3 + 0.7f, 0.3f, 2.6f, cloth(BLACK, 0.4f, 6));
					r.box(o, s * 3 - 0.7f, 0, -2.5f, s * 3 + 0.7f, 8, -2, cloth(BLACK, 0.44f, 6));
					Rig.Bone f = r.bone(o, c, 11.4f, 3.9f);
					int[][] col = {{0xFFFF6A1A, 0xFFFF9A2A}, {0xFFFFC84A, 0xFFFFE07A}, {0xFFFFFFFF, 0xFFD8F4FF}};
					for (int i = 0; i < 3; i++) {
						int q = i;
						float d = 1.5f - i * 0.45f, len = 5 - i * 1.3f;
						Rig.Bone b = r.bone(f, 0, 0, 0);
						r.box(b, -d, 0, -d, d, len, d, (e, x, y, iw, ih) -> q < 2 && y == ih - 1 && (x + e) % 2 == 0 ? 0 : glow(col[q][(x + y) % 2]) & (q == 0 ? 0xFFFFFFFF : -1));
						w.moves.add(a -> {
							b.scale = 0.86f + 0.16f * wave(a.t() * 1.3f + q * 2 + c);
							b.ry = a.t() * (q % 2 == 0 ? 11 : -9);
						});
					}
					sparks(w, f, 4, 0.9f, 10, 2, 0.8f, 0.045f, 0xFFFFC84A, 0xFFFF7A2A, 0xFF9AA0AA);
				}
			}
			case "guitar" -> {
				Rig.Bone b = r.bone(o, 0.6f, 7.4f, 3.4f, 0, 0, 34);
				Map<Character, Integer> m = pal('k', WOOD[0], 'a', WOOD[2], 'b', WOOD[3], 'c', WOOD[4], 'd', WOOD[5], 'h', 0xFF1E0F08, 'i', WOOD[1], 'w', WHITE[5], 'g', GOLD[5]);
				Rig.Img body = Rig.Img.of(m, "...kkkkk...", "..kdcccbk..", ".kdccccbak.", ".kdccccbak.", "..kcihicak..".substring(0, 11), "..kchhhbk..", ".kdcihicbak", "kddccccccbk".replace("kddccccccbk", "kdccccccbak"), "kdccccccbak", "kdcciiicbak", "kdccccccbak", ".kccccbbak.", "..kkkkkkk..");
				Rig.Img back = new Rig.Img(body.w, body.h);
				for (int y = 0; y < body.h; y++) {
					for (int x = 0; x < body.w; x++) {
						back.set(x, y, body.on(x, y) ? tone(WOOD, 0.2f + rnd(x, y / 3, 4) * 0.12f) : 0);
					}
				}
				r.plate(b, body, back, -5.5f, -6, 0, 2.2f);
				r.box(b, -1, -16, -0.1f, 1, -2, 1.5f, (s, x, y, iw, ih) -> s == Rig.S && y % 3 == 2 ? WHITE[3] : tone(BROWN, 0.26f + lit(s, x, y, iw, ih, 2)));
				Rig.Img head = Rig.Img.of(m, ".aba.", "gabag", ".aba.", "gabag", ".kak.");
				r.plate(b, head, head, -2.5f, -20.4f, 0.6f, 1.2f);
				for (int i = 0; i < 3; i++) {
					r.box(b, -0.65f + i * 0.5f, -16, 1.5f, -0.5f + i * 0.5f, 4, 1.72f, (s, x, y, iw, ih) -> WHITE[6]);
				}
				r.box(b, -1.6f, 3.6f, 1, 1.6f, 4.4f, 1.9f, cloth(BROWN, 0.2f, 3));
				Rig.Bone st = r.bone(o, 0, 5.6f, 0, 0, 0, 36);
				r.box(st, -0.8f, -6.4f, -2.55f, 0.8f, 6.4f, -2.05f, (s, x, y, iw, ih) -> y % 3 == 1 ? GOLD[4] : tone(RED, 0.46f + lit(s, x, y, iw, ih, 4)));
				r.box(st, -0.8f, -6.9f, -2.5f, 0.8f, -6.2f, 3, cloth(RED, 0.46f, 4));
				r.box(st, -0.8f, 6, -2.5f, 0.8f, 6.7f, 3, cloth(RED, 0.4f, 4));
				w.moves.add(a -> {
					b.rz = 34 + 1.5f * wave(a.t() * 0.07f) + a.tz() * 0.25f;
					b.rx = a.tx() * 0.2f;
				});
			}
			default -> {
				return false;
			}
		}
		return true;
	}
}
