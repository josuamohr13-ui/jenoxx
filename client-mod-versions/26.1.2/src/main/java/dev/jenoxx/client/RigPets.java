package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Haustiere als kleine Pixel-Mobs mit Knochen ({@link Rig}): Boden bei y = 0, vorn = -z, gebaut im Mass der Minecraft-Tiere
 * (ein Bildpunkt je Modell-Pixel) und dann verkleinert. Reines Java ohne Minecraft-Klassen.
 */
final class RigPets {
	/** t in Ticks, step = Schrittphase, move = Tempo 0..1, tx/tz = was lose haengt, schwingt nach (Grad). */
	record Act(float t, float step, float move, float tx, float tz) {}

	interface Move {
		void to(Act a);
	}

	static final class Pet {
		final Rig rig = new Rig();
		final List<Move> moves = new ArrayList<>();
		/** Ganzes Tier; traegt die Groesse. */
		Rig.Bone root;

		void pose(Act a) {
			for (Move m : moves) {
				m.to(a);
			}
		}
	}

	private RigPets() {}

	private static final Map<String, Pet> DONE = new HashMap<>();
	private static final Pet NONE = new Pet();

	static Pet get(String id) {
		Pet p = DONE.computeIfAbsent(id, k -> {
			Pet n = new Pet();
			n.root = n.rig.bone(null, 0, 0, 0);
			if (!build(k, n)) {
				return NONE;
			}
			n.rig.done();
			return n;
		});
		return p == NONE ? null : p;
	}

	// ---------- Farben (dunkel nach hell) ----------

	static final int[] GOLD = {0xFF6B3A10, 0xFF96591A, 0xFFC07F24, 0xFFE0A534, 0xFFF3C552, 0xFFFFE07E, 0xFFFFF2B8};
	static final int[] BLACK = {0xFF0B0A10, 0xFF14131A, 0xFF1F1D27, 0xFF2B2834, 0xFF3A3644, 0xFF4E4958, 0xFF686274};
	static final int[] WHITE = {0xFF8288A0, 0xFFA3A8BB, 0xFFC1C5D1, 0xFFD8DAE2, 0xFFE9EAEE, 0xFFF6F6F7, 0xFFFFFFFF};
	static final int[] CREAM = {0xFF8C7460, 0xFFB29A80, 0xFFD2BD9F, 0xFFE8D8BD, 0xFFF4E9D4, 0xFFFBF5E8, 0xFFFFFFFA};
	static final int[] FOXY = {0xFF6A2E12, 0xFF93431A, 0xFFBC5C22, 0xFFDD7A2E, 0xFFF09A48, 0xFFF9B768, 0xFFFFD596};
	static final int[] RED = {0xFF4A0C16, 0xFF74121C, 0xFFA11D26, 0xFFC93230, 0xFFE5503E, 0xFFF67A5C, 0xFFFFA888};
	static final int[] PINK = {0xFF8A3A5C, 0xFFB45078, 0xFFD66E94, 0xFFEC92B0, 0xFFF8B4C8, 0xFFFFD2DE, 0xFFFFECF2};
	static final int[] BROWN = {0xFF2E1A10, 0xFF472A1A, 0xFF643E26, 0xFF825435, 0xFFA06D47, 0xFFBE8B60, 0xFFD9AC82};
	static final int[] YELLOW = {0xFF9A6408, 0xFFC4880E, 0xFFE5AC1E, 0xFFF8CA38, 0xFFFFDE5E, 0xFFFFEC92, 0xFFFFF8CC};
	static final int[] ORANGE = {0xFF8A3A08, 0xFFB4500C, 0xFFDA6C14, 0xFFF38A28, 0xFFFFA84C, 0xFFFFC47C, 0xFFFFE0B0};
	static final int[] GREEN = {0xFF17391A, 0xFF225526, 0xFF317534, 0xFF459844, 0xFF62B857, 0xFF8AD276, 0xFFB9E9A0};
	static final int[] LEAF = {0xFF1E3A12, 0xFF2F561A, 0xFF447524, 0xFF5F9630, 0xFF80B542, 0xFFA6D05E, 0xFFCDE88A};
	static final int[] BLUE = {0xFF0E2350, 0xFF163878, 0xFF2152A2, 0xFF3272C8, 0xFF4E95E4, 0xFF7CB8F6, 0xFFB2D9FF};
	static final int[] ICE = {0xFF2A5490, 0xFF3C7ABC, 0xFF5AA4DC, 0xFF86C8F0, 0xFFB2E2FA, 0xFFD8F3FE, 0xFFFFFFFF};
	static final int[] PURPLE = {0xFF22103E, 0xFF351A5E, 0xFF4D2882, 0xFF6A3AA8, 0xFF8A56CA, 0xFFAE7EE4, 0xFFD4B2F8};
	static final int[] STEEL = {0xFF23262E, 0xFF3A3F4A, 0xFF555B68, 0xFF747B89, 0xFF979EAB, 0xFFBCC2CC, 0xFFE4E8EE};
	static final int[] FIRE = {0xFF6B161B, 0xFFA82A1A, 0xFFDC5418, 0xFFF78B26, 0xFFFFC24E, 0xFFFFE28A, 0xFFFFF8D6};
	static final int[] EMBER = {0xFF1E0D12, 0xFF351318, 0xFF541C1E, 0xFF782A22, 0xFF9E3D28, 0xFFC55A32, 0xFFE88248};
	static final int[] BONE = {0xFF6E6352, 0xFF91866F, 0xFFB3A88C, 0xFFCFC6AA, 0xFFE4DDC6, 0xFFF3EFDF, 0xFFFFFDF4};
	static final int INK = 0xFF15121C, SHINE = 0xFFFFFFFF;

	static int tone(int[] c, float l) {
		return RigWear.tone(c, l);
	}

	static int glow(int c) {
		return RigWear.glow(c);
	}

	static float rnd(int x, int y, int s) {
		return RigWear.rnd(x, y, s);
	}

	static float wave(float x) {
		return (float) Math.sin(x);
	}

	private static float mix(float a, float b, float f) {
		return a + (b - a) * f;
	}

	/** Weicher Uebergang 0..1. */
	static float ease(float x) {
		x = Math.max(0, Math.min(1, x));
		return x * x * (3 - 2 * x);
	}

	// ---------- Malen ----------

	static Rig.Paint fur(int[] c, float base, int seed) {
		return (s, x, y, w, h) -> tone(c, base + RigWear.lit(s, x, y, w, h, seed));
	}

	/** Glatt: fast ohne Korn (Gummi, Metall, Glas). */
	static Rig.Paint flat(int[] c, float base) {
		return (s, x, y, w, h) -> tone(c, base + (s == Rig.U ? 0.15f : s == Rig.D ? -0.25f : s == Rig.W || s == Rig.E ? -0.06f : 0) + (s < 4 && h > 1 ? y == 0 ? 0.12f : y == h - 1 ? -0.14f : 0 : 0));
	}

	/** Oben eine Farbe, ab Zeile from (an den Seiten) und unten eine andere: heller Bauch. */
	static Rig.Paint belly(Rig.Paint top, Rig.Paint low, int from) {
		return (s, x, y, w, h) -> s == Rig.D || s < 4 && (y > from || y == from && (x + s) % 2 == 0) ? low.at(s, x, y, w, h) : top.at(s, x, y, w, h);
	}

	static Map<Character, Integer> pal(Object... kv) {
		Map<Character, Integer> m = new HashMap<>();
		for (int i = 0; i < kv.length; i += 2) {
			m.put((Character) kv[i], (Integer) kv[i + 1]);
		}
		return m;
	}

	/** Eine Seite von Hand gemalt; was nicht in der Palette steht, kommt von darunter. */
	static Rig.Paint art(Rig.Paint under, int side, Map<Character, Integer> m, String... rows) {
		return (s, x, y, w, h) -> {
			if (s == side && y < rows.length && x < rows[y].length()) {
				Integer c = m.get(rows[y].charAt(x));
				if (c != null) {
					return c;
				}
			}
			return under.at(s, x, y, w, h);
		};
	}

	// ---------- Bauteile ----------

	static void size(Pet p, float s) {
		p.root.scale = s;
	}

	/** Blinzeln: Lider liegen kurz ueber den Augen. Werte fuer das Auge bei +x, das andere ist gespiegelt. */
	static void lids(Pet p, Rig.Bone head, float z, float x0, float y0, float x1, float y1, int color, int seed) {
		Rig.Bone b = p.rig.bone(head, 0, 0, 0);
		Rig.Paint c = (s, x, y, w, h) -> s == Rig.N ? y == h - 1 ? dark(color) : color : 0;
		p.rig.box(b, x0, y0, z - 0.07f, x1, y1, z, c);
		p.rig.box(b, -x1, y0, z - 0.07f, -x0, y1, z, c);
		p.moves.add(a -> b.hidden = (a.t + seed * 13) % 84 >= 4);
	}

	static int dark(int c) {
		return c & 0xFF000000 | (c >> 16 & 255) * 7 / 10 << 16 | (c >> 8 & 255) * 7 / 10 << 8 | (c & 255) * 7 / 10;
	}

	/** Vier Beine, die im Trab ueber Kreuz laufen. */
	static Rig.Bone[] legs(Pet p, Rig.Bone up, float dx, float zf, float zb, float w, float len, float swing, Rig.Paint c) {
		Rig.Bone[] l = new Rig.Bone[4];
		for (int i = 0; i < 4; i++) {
			int s = i % 2 == 0 ? -1 : 1, q = i;
			boolean front = i < 2;
			l[i] = p.rig.bone(up, s * dx, -len, front ? zf : zb);
			p.rig.box(l[i], -w / 2, 0, -w / 2, w / 2, len, w / 2, c);
			p.moves.add(a -> l[q].rx = swing * a.move * wave(a.step + (front == s > 0 ? 0 : (float) Math.PI)));
		}
		return l;
	}

	static Rig.Bone[] chain(Pet p, Rig.Bone up, int n, float x, float y, float z, float dx, float dy, float dz) {
		Rig.Bone[] b = new Rig.Bone[n];
		for (int i = 0; i < n; i++) {
			b[i] = i == 0 ? p.rig.bone(up, x, y, z) : p.rig.bone(b[i - 1], dx, dy, dz);
		}
		return b;
	}

	/** Ausgeschnittenes Bild auf beiden Seiten des Tiers (rechts, links gespiegelt); gibt die zwei Knochen zurueck: 0 = -x, 1 = +x. */
	private static Rig.Bone[] pair(Pet p, Rig.Bone up, Rig.Img im, float x, float y, float z, float px, float py, float thick) {
		Rig.Bone[] b = new Rig.Bone[2];
		for (int i = 0; i < 2; i++) {
			int s = i == 0 ? -1 : 1;
			Rig.Img m = s > 0 ? im : im.flipX();
			b[i] = p.rig.bone(up, s * x, y, z);
			p.rig.plate(b[i], m, m, s > 0 ? px : -px - im.w, py, 0, thick, 1);
		}
		return b;
	}

	/** Kleine Wuerfel, die von (x, y, z) losfliegen und dabei vergehen. */
	static void bits(Pet p, Rig.Bone up, int n, float[] from, float[] to, float wide, float size, float speed, boolean lit, int... colors) {
		for (int i = 0; i < n; i++) {
			int c = lit ? glow(colors[i % colors.length]) : colors[i % colors.length];
			Rig.Bone b = p.rig.bone(up, 0, 0, 0);
			p.rig.box(b, -size / 2, -size / 2, -size / 2, size / 2, size / 2, size / 2, (s, x, y, w, h) -> c);
			float at = i / (float) n, sx = (rnd(i, 1, 3) - 0.5f) * 2 * wide, sy = (rnd(i, 2, 3) - 0.5f) * 2 * wide, sz = (rnd(i, 3, 3) - 0.5f) * 2 * wide;
			int q = i;
			p.moves.add(a -> {
				float life = (a.t * speed + at) % 1;
				b.x = mix(from[0], to[0], life) + sx * (0.3f + life) + 0.3f * wave(a.t * 0.1f + q);
				b.y = mix(from[1], to[1], life) + sy * 0.4f;
				b.z = mix(from[2], to[2], life) + sz * (0.3f + life);
				b.scale = 0.02f + (float) Math.sin(Math.PI * Math.min(1, life * 0.9f + 0.1f));
				b.ry = a.t * 7 + q * 40;
			});
		}
	}

	/** Atem aus dem Maul: alle paar Sekunden ein Stoss. Liefert 0..1, wie weit das Maul offen ist. */
	private static float puff(float t, int seed) {
		float k = (t + seed * 31) % 130;
		return k < 34 ? ease(Math.min(k / 5, (34 - k) / 6)) : 0;
	}

	private static void breath(Pet p, Rig.Bone mouth, int n, int seed, int... colors) {
		for (int i = 0; i < n; i++) {
			int c = glow(colors[Math.min(colors.length - 1, i * colors.length / n)]);
			Rig.Bone b = p.rig.bone(mouth, 0, 0, 0);
			p.rig.box(b, -0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, (s, x, y, w, h) -> c);
			float at = i / (float) n, sx = rnd(i, 5, 4) - 0.5f, sy = rnd(i, 6, 4) - 0.5f;
			p.moves.add(a -> {
				float k = puff(a.t, seed), life = (a.t * 0.09f + at) % 1;
				b.hidden = k < 0.3f;
				b.z = -1 - life * 8;
				b.x = sx * life * 5;
				b.y = sy * life * 5 + life;
				b.scale = (0.5f + 1.5f * life) * k * (1 - life * 0.7f);
				b.rz = a.t * 9 + at * 300;
			});
		}
	}

	// ---------- Tiere ----------

	private static boolean build(String id, Pet p) {
		Rig r = p.rig;
		Rig.Bone o = p.root;
		switch (id) {
			case "corgi" -> {
				size(p, 0.62f);
				Rig.Bone body = r.bone(o, 0, 0, 0);
				r.box(body, -2.5f, -6.5f, -4, 2.5f, -2, 5, belly(fur(FOXY, 0.55f, 1), fur(WHITE, 0.85f, 2), 3));
				r.box(body, -2, -6.2f, -4.6f, 2, -2.2f, -4, fur(WHITE, 0.88f, 3));
				r.box(body, -2.8f, -7.2f, -4.3f, 2.8f, -5.2f, -3, art(fur(RED, 0.5f, 4), Rig.N, pal('y', GOLD[5], 'g', GOLD[3]), "......", "..yg..")); // Halsband
				Rig.Bone[] l = legs(p, body, 1.6f, -2.6f, 3.6f, 1.9f, 2.6f, 38, belly(fur(FOXY, 0.5f, 5), fur(WHITE, 0.9f, 6), 1));
				Rig.Bone head = r.bone(body, 0, -6.6f, -3.8f);
				Map<Character, Integer> m = pal('k', INK, 'w', WHITE[5], 'v', WHITE[4], 's', SHINE, 'p', PINK[3], 'n', 0xFF2A1E22);
				r.box(head, -3, -4.6f, -3, 3, 0.4f, 2, art(fur(FOXY, 0.6f, 7), Rig.N, m, "..ww..", "..ww..", ".swws.", ".kwwk.", "wwwwww"));
				lids(p, head, -3, 1, -2.6f, 2, -0.6f, FOXY[4], 1);
				r.box(head, -1.5f, -1.6f, -5, 1.5f, 0.3f, -3, art(fur(WHITE, 0.9f, 8), Rig.N, m, ".nn", "vvv"));
				r.box(head, -0.75f, -2f, -5.25f, 0.75f, -1, -4.2f, (s, x, y, w, h) -> s == Rig.U ? 0xFF4A3C44 : 0xFF1E171C);
				Rig.Bone tongue = r.bone(head, 0, 0.1f, -4.2f);
				r.box(tongue, -0.6f, 0, -0.9f, 0.6f, 0.3f, 0.6f, fur(PINK, 0.5f, 1));
				Map<Character, Integer> e = pal('o', FOXY[3], 'd', FOXY[2], 'h', FOXY[4], 'p', PINK[3], 'q', PINK[4]);
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone ear = r.bone(head, s * 2.1f, -4.2f, -0.4f);
					Rig.Img f = Rig.Img.of(e, ".h.", "hqo", "hpo", "opd"), b = Rig.Img.of(e, ".h.", "hoo", "ood", "odd");
					r.plate(ear, s > 0 ? b : b.flipX(), s > 0 ? f : f.flipX(), -1.5f, -3.8f, 0, 1, 1);
					int q = s;
					p.moves.add(a -> {
						float tw = Math.max(0, wave(a.t * 0.06f + q) - 0.94f) * 16;
						ear.rz = q * (12 + 22 * tw);
						ear.rx = -4 + a.tx * 0.4f;
					});
				}
				Rig.Bone tail = r.bone(body, 0, -6, 4.8f);
				r.box(tail, -1, -2.6f, -0.4f, 1, 0.4f, 1.6f, art(fur(FOXY, 0.62f, 9), Rig.U, pal('w', WHITE[6]), "ww", "ww"));
				p.moves.add(a -> {
					float go = Math.abs(wave(a.step)) * a.move;
					body.y = -0.5f * go;
					body.rz = 2.5f * wave(a.step) * a.move;
					tail.ry = 34 * wave(a.t * 0.55f);
					tail.rx = -24;
					head.rx = 3 * wave(a.t * 0.09f) + 3 * wave(a.step * 2) * a.move;
					head.rz = 9 * ease(wave(a.t * 0.021f) * 3 - 1.6f);
					head.ry = 14 * ease(Math.abs(wave(a.t * 0.017f)) * 3 - 1.4f) * Math.signum(wave(a.t * 0.017f));
					tongue.rx = 20 + 14 * wave(a.t * 0.6f);
				});
			}
			case "sakura_fox", "void_cat" -> {
				boolean fox = id.equals("sakura_fox");
				size(p, 0.62f);
				int[] c = fox ? CREAM : BLACK, tip = fox ? PINK : PURPLE;
				float base = fox ? 0.68f : 0.42f;
				Rig.Bone body = r.bone(o, 0, 0, 0);
				Rig.Paint coat = fur(c, base, 1);
				r.box(body, -2, -7, -3.5f, 2, -3, 4.5f, fox ? belly(coat, fur(WHITE, 0.9f, 2), 2) : (s, x, y, w, h) -> s != Rig.D && (x * 3 + y * 5 + s) % 17 == 0 ? glow(PURPLE[5]) : coat.at(s, x, y, w, h));
				r.box(body, -2.3f, -7.2f, -4.2f, 2.3f, -3.6f, -2, fox ? fur(WHITE, 0.92f, 3) : fur(BLACK, 0.55f, 3)); // Brustfell
				legs(p, body, 1.2f, -2.5f, 3.4f, 1.6f, 3.4f, 36, (s, x, y, w, h) -> y >= h - 1 ? fox ? tone(PINK, 0.45f) : glow(PURPLE[4]) : tone(c, base - 0.06f * y + RigWear.lit(s, x, y, w, h, 4)));
				Rig.Bone head = r.bone(body, 0, -7, -3.6f);
				Map<Character, Integer> m = pal('k', INK, 'w', WHITE[6], 's', SHINE, 'p', PINK[3], 'q', PINK[4], 'n', 0xFF3A2028, 'e', glow(0xFFC77DFF), 'f', glow(0xFFF0D8FF), 'r', 0xFFD8506E);
				r.box(head, -3, -4.4f, -3, 3, 0.6f, 2, fox ? art(coat, Rig.N, m, "..rr..", "......", ".s..s.", ".k..k.", "qwwwwq") : art(coat, Rig.N, m, "..ee..", "......", "ef..fe", "ek..ke", "......"));
				if (fox) {
					lids(p, head, -3, 1, -2.4f, 2, -0.4f, CREAM[4], 2);
					r.box(head, -1, -1.1f, -5.2f, 1, 0.5f, -3, art(fur(WHITE, 0.9f, 6), Rig.N, m, "nn", "ww"));
				} else {
					lids(p, head, -3, 1, -2.4f, 3, -0.4f, BLACK[3], 2);
					r.box(head, -1, -1.1f, -3.6f, 1, 0.4f, -3, art(fur(BLACK, 0.62f, 6), Rig.N, m, "pp", ".."));
				}
				Map<Character, Integer> e = pal('o', tone(c, base), 'd', tone(c, base - 0.2f), 'h', tone(c, base + 0.18f), 'p', tone(tip, 0.55f), 'q', tone(tip, 0.75f), 't', tone(tip, 0.4f));
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone ear = r.bone(head, s * 1.9f, -4, 0);
					Rig.Img f = Rig.Img.of(e, "..t", ".tt", "hqo", "hpo", "opd"), b = Rig.Img.of(e, "..t", ".tt", "hoo", "ood", "odd");
					if (!fox) {
						f = Rig.Img.of(e, ".h.", "hqo", "hpd");
						b = Rig.Img.of(e, ".h.", "hoo", "odd");
					}
					r.plate(ear, s > 0 ? b : b.flipX(), s > 0 ? f : f.flipX(), -1.5f, 0.3f - f.h, 0, 1, 1);
					int q = s;
					p.moves.add(a -> {
						float tw = Math.max(0, wave(a.t * 0.05f + q * 1.3f) - 0.94f) * 16;
						ear.rz = q * (8 + 24 * tw);
						ear.rx = -5 + a.tx * 0.4f;
					});
				}
				float[] w = fox ? new float[]{1, 1.7f, 2.1f, 1.9f, 1.2f} : new float[]{0.7f, 0.7f, 0.7f, 0.7f, 0.7f, 0.9f};
				Rig.Bone[] tail = chain(p, body, w.length, 0, -6, 4.2f, 0, 0, fox ? 2.3f : 1.9f);
				for (int i = 0; i < w.length; i++) {
					int q = i, n = w.length;
					r.box(tail[i], -w[i], -w[i], -0.2f, w[i], w[i], fox ? 2.5f : 2.1f, (s, x, y, iw, ih) -> q >= n - 2 ? fox ? tone(PINK, 0.72f - 0.12f * (q - n + 2) + RigWear.lit(s, x, y, iw, ih, q)) : q == n - 1 ? glow(PURPLE[5]) : tone(PURPLE, 0.5f)
							: tone(c, base + 0.1f + RigWear.lit(s, x, y, iw, ih, q)));
					p.moves.add(a -> {
						tail[q].rx = (fox ? q == 0 ? 34 : q < 3 ? 12 : -16 : q == 0 ? 52 : q < 4 ? 14 : -30) + 5 * wave(a.t * 0.08f - q * 0.7f) + a.tx * 0.2f;
						tail[q].ry = 9 * wave(a.t * 0.07f - q * 0.7f) + a.tz * 0.3f;
					});
				}
				if (!fox) {
					bits(p, body, 7, new float[]{0, -3, 1}, new float[]{0, -12, 2}, 3, 0.8f, 0.014f, true, PURPLE[4], PURPLE[3], PURPLE[5]);
				}
				p.moves.add(a -> {
					body.y = -0.5f * Math.abs(wave(a.step)) * a.move;
					head.rx = 3 * wave(a.t * 0.07f) + 3 * wave(a.step * 2) * a.move;
					head.rz = 8 * ease(wave(a.t * 0.024f) * 3 - 1.6f);
					head.ry = 18 * ease(Math.abs(wave(a.t * 0.015f)) * 3 - 1.4f) * Math.signum(wave(a.t * 0.015f));
				});
			}
			case "cloud_lamb" -> {
				size(p, 0.6f);
				Rig.Bone body = r.bone(o, 0, 0, 0);
				Rig.Paint wool = (s, x, y, w, h) -> tone(WHITE, 0.84f + RigWear.lit(s, x, y, w, h, 2) * 0.6f + ((x / 2 + y / 2) % 2 == 0 ? 0.07f : -0.07f) - ((x % 3 == 2 && y % 3 == 2) ? 0.16f : 0));
				r.box(body, -3.5f, -8.5f, -3.5f, 3.5f, -2.5f, 5.5f, wool);
				r.box(body, -2.5f, -9.4f, -2.5f, 2.5f, -8.4f, 4.5f, wool);
				r.box(body, -4.2f, -7.5f, -2, 4.2f, -3.6f, 4, wool);
				r.box(body, -2, -7, 5.4f, 2, -4, 6.6f, wool);
				legs(p, body, 1.8f, -2, 4, 1.6f, 2.8f, 32, (s, x, y, w, h) -> y == h - 1 ? 0xFF6A5A64 : tone(CREAM, 0.6f + RigWear.lit(s, x, y, w, h, 3)));
				Rig.Bone head = r.bone(body, 0, -7.4f, -3.4f);
				Map<Character, Integer> m = pal('k', INK, 's', SHINE, 'p', PINK[3], 'b', PINK[4], 'n', PINK[2]);
				r.box(head, -2.5f, -3, -3.6f, 2.5f, 2, 0.4f, art(fur(CREAM, 0.72f, 5), Rig.N, m, ".....", "s...s", "k...k", "b.n.b", "....."));
				lids(p, head, -3.6f, 1.5f, -2, 2.5f, 0, CREAM[4], 3);
				r.box(head, -3, -4.6f, -3, 3, -2.4f, 1.4f, wool);
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone ear = r.bone(head, s * 2.4f, -2, -1);
					r.box(ear, s > 0 ? 0 : -2.6f, -0.5f, -0.8f, s > 0 ? 2.6f : 0, 0.5f, 0.8f, (d, x, y, w, h) -> d == Rig.N ? PINK[3] : tone(CREAM, 0.66f));
					int q = s;
					p.moves.add(a -> ear.rz = q * (18 + 8 * wave(a.t * 0.1f + q) + 20 * Math.abs(wave(a.step)) * a.move));
				}
				// Heiligenschein
				Rig.Bone halo = r.bone(head, 0, -7, -1);
				for (int i = 0; i < 8; i++) {
					Rig.Bone q = r.bone(halo, 0, 0, 0, 0, i * 45, 0);
					r.box(q, -1.05f, -0.4f, 2, 1.05f, 0.4f, 2.8f, (s, x, y, w, h) -> glow(s == Rig.U ? 0xFFFFF6C8 : 0xFFFFDC6E));
				}
				Map<Character, Integer> f = pal('w', WHITE[6], 'v', WHITE[4], 'u', WHITE[3], 'g', GOLD[5]);
				Rig.Bone[] wing = pair(p, body, Rig.Img.of(f, ".wwww.", "wwvwww", "vwwvwg", ".uvwg.", "..ug.."), 3.6f, -7.6f, 1, 0, -2, 0.8f);
				p.moves.add(a -> {
					for (int i = 0; i < 2; i++) {
						wing[i].rz = (i == 0 ? 1 : -1) * (14 + 26 * wave(a.t * 0.38f));
						wing[i].ry = (i == 0 ? 1 : -1) * -22;
					}
					halo.y = -7 + 0.3f * wave(a.t * 0.1f);
					halo.rx = 8;
					halo.ry = a.t * 1.5f;
					body.y = -0.6f * Math.abs(wave(a.step)) * a.move;
					head.rx = 4 * wave(a.t * 0.06f);
					head.ry = 12 * wave(a.t * 0.021f);
				});
			}
			case "reindeer" -> {
				size(p, 0.56f);
				Rig.Bone body = r.bone(o, 0, 0, 0);
				r.box(body, -2.5f, -10, -4, 2.5f, -5, 5, belly(fur(BROWN, 0.55f, 1), fur(CREAM, 0.6f, 2), 3));
				r.box(body, -2.8f, -10.4f, -1.5f, 2.8f, -6, 3, (s, x, y, w, h) -> s == Rig.D ? 0 : y >= h - 1 && s != Rig.U ? (x % 2 == 0 ? GOLD[5] : GOLD[3]) : tone(RED, 0.5f + RigWear.lit(s, x, y, w, h, 3) + (x == 0 || x == w - 1 ? 0.25f : 0))); // Decke
				legs(p, body, 1.6f, -2.8f, 3.8f, 1.5f, 5.2f, 40, (s, x, y, w, h) -> y == h - 1 ? BLACK[2] : y == h - 2 ? CREAM[4] : tone(BROWN, 0.46f + RigWear.lit(s, x, y, w, h, 4)));
				Rig.Bone neck = r.bone(body, 0, -9, -3.4f);
				r.box(neck, -1.5f, -5, -1.6f, 1.5f, 1, 1.4f, fur(BROWN, 0.56f, 5));
				r.box(neck, -1.9f, -1.2f, -2.2f, 1.9f, 0.4f, 1.8f, (s, x, y, w, h) -> (x + s) % 3 == 1 ? GOLD[5] : tone(RED, 0.55f)); // Glocken
				Rig.Bone head = r.bone(neck, 0, -5, -0.4f);
				Map<Character, Integer> m = pal('k', INK, 's', SHINE);
				r.box(head, -2, -3.4f, -3, 2, 0.6f, 1.6f, art(fur(BROWN, 0.62f, 6), Rig.N, m, "....", "s..s", "k..k", "...."));
				lids(p, head, -3, 1, -2.4f, 2, -0.4f, BROWN[4], 4);
				r.box(head, -1.4f, -1.7f, -5.4f, 1.4f, 0.5f, -3, fur(CREAM, 0.62f, 7));
				Rig.Bone nose = r.bone(head, 0, -1.6f, -5.5f);
				r.box(nose, -0.9f, -0.9f, -0.8f, 0.9f, 0.9f, 0.6f, (s, x, y, w, h) -> glow(x + y == 0 ? 0xFFFFB0A0 : 0xFFFF3A30));
				Map<Character, Integer> g = pal('a', BONE[3], 'b', BONE[2], 'c', BONE[5]);
				Rig.Bone[] antler = pair(p, head, Rig.Img.of(g, "..c..c", "c.a..a", "a.a.ca", "aba.a.", ".baab.", "..ba..", ".ab..."), 1, -3, -0.6f, -1, -6.8f, 0.9f);
				antler[0].rz = -6;
				antler[1].rz = 6;
				antler[0].ry = -14;
				antler[1].ry = 14;
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone ear = r.bone(head, s * 1.9f, -2.6f, 0.4f);
					r.box(ear, s > 0 ? 0 : -2.4f, -0.6f, -0.4f, s > 0 ? 2.4f : 0, 0.6f, 0.4f, fur(BROWN, 0.6f, 8));
					int q = s;
					p.moves.add(a -> ear.rz = q * (-14 + 26 * Math.max(0, wave(a.t * 0.06f + q) - 0.8f)));
				}
				Rig.Bone tail = r.bone(body, 0, -9.6f, 5, -30, 0, 0);
				r.box(tail, -0.8f, -0.6f, 0, 0.8f, 0.8f, 1.8f, fur(CREAM, 0.8f, 9));
				p.moves.add(a -> {
					body.y = -1.1f * Math.abs(wave(a.step)) * a.move;
					body.rx = 5 * wave(a.step * 2) * a.move;
					neck.rx = 14 + 3 * wave(a.t * 0.06f);
					head.rx = -14 + 4 * wave(a.t * 0.08f);
					head.ry = 15 * wave(a.t * 0.019f);
					nose.scale = 1 + 0.1f * wave(a.t * 0.14f);
					tail.ry = 22 * wave(a.t * 0.3f);
				});
			}
			case "panda" -> {
				size(p, 0.58f);
				Rig.Bone body = r.bone(o, 0, -2, 0);
				r.box(body, -3.5f, -6.5f, -2.5f, 3.5f, 0.5f, 3, (s, x, y, w, h) -> s < 4 && y < 2 ? tone(BLACK, 0.5f + RigWear.lit(s, x, y, w, h, 1)) : tone(WHITE, 0.84f + RigWear.lit(s, x, y, w, h, 1)));
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone leg = r.bone(body, s * 2, 0, -0.4f);
					r.box(leg, -1.5f, -0.6f, -2.2f, 1.5f, 2, 1.6f, art(fur(BLACK, 0.5f, 2), Rig.N, pal('p', PINK[2]), "...", ".p."));
					int q = s;
					p.moves.add(a -> leg.rx = 34 * a.move * wave(a.step + (q > 0 ? 0 : (float) Math.PI)));
				}
				Rig.Bone head = r.bone(body, 0, -6.2f, -0.4f);
				Map<Character, Integer> m = pal('k', BLACK[1], 'b', BLACK[3], 's', SHINE, 'n', INK, 'p', PINK[4]);
				r.box(head, -4, -6, -3.5f, 4, 0.5f, 3, art(fur(WHITE, 0.86f, 3), Rig.N, m, "........", ".bb..bb.", "bks..skb", "bkk..kkb", ".b.nn.b.", "p......p"));
				lids(p, head, -3.5f, 1, -4, 3, -2, BLACK[3], 5);
				r.box(head, -1.5f, -2.2f, -4.3f, 1.5f, 0.1f, -3.5f, art(fur(WHITE, 0.92f, 4), Rig.N, m, ".n.", "..."));
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone ear = r.bone(head, s * 3, -5.6f, 0);
					r.box(ear, -1.3f, -2, -0.6f, 1.3f, 0.6f, 0.8f, fur(BLACK, 0.5f, 5));
					int q = s;
					p.moves.add(a -> ear.rz = q * (18 + 24 * Math.max(0, wave(a.t * 0.05f + q) - 0.85f)));
				}
				Rig.Bone armL = r.bone(body, 3.3f, -5.6f, -0.6f), armR = r.bone(body, -3.3f, -5.6f, -0.6f);
				r.box(armL, -1, -0.8f, -1.2f, 1.2f, 4.4f, 1.2f, fur(BLACK, 0.52f, 6));
				r.box(armR, -1.2f, -0.8f, -1.2f, 1, 4.4f, 1.2f, fur(BLACK, 0.52f, 6));
				Rig.Bone stick = r.bone(armR, 0.6f, 4, -0.8f, 0, 0, -52);
				r.box(stick, -0.6f, -5, -0.6f, 0.6f, 3, 0.6f, (s, x, y, w, h) -> y % 3 == 2 ? LEAF[1] : tone(LEAF, 0.6f + RigWear.lit(s, x, y, w, h, 7)));
				Rig.Img leaf = Rig.Img.of(pal('a', LEAF[4], 'b', LEAF[3], 'c', LEAF[5]), "..ca", ".cab", "aab.");
				r.plate(r.bone(stick, 0.4f, -3.4f, 0, 0, 20, 0), leaf, leaf, 0, -2.4f, 0, 0.3f, 1);
				r.plate(r.bone(stick, -0.4f, -1.4f, 0, 0, 160, 0), leaf, leaf, 0, -2.4f, 0, 0.3f, 1);
				p.moves.add(a -> {
					float eat = ease(wave(a.t * 0.035f) * 2.4f) * (1 - Math.min(1, a.move * 2));
					body.rz = 5 * a.move * wave(a.step) + 1.5f * wave(a.t * 0.06f);
					body.y = -2 - 0.5f * Math.abs(wave(a.step)) * a.move;
					head.rz = 4 * wave(a.t * 0.045f);
					head.rx = 4 * wave(a.t * 0.05f) + eat * 3 * wave(a.t * 0.9f);
					armR.rx = -62 - 44 * eat - 3 * wave(a.t * 0.9f) * eat;
					armR.ry = -24 * eat;
					armL.rx = -34 - 18 * eat + 22 * a.move * wave(a.step);
				});
			}
			case "dragonling" -> dragon(p, 0.56f, GREEN, YELLOW, ORANGE, BONE, glow(0xFFFFE04A), 0, 1, 0xFFFFF0A0, 0xFFFFA030, 0xFFE8501A);
			case "ember_dragon" -> dragon(p, 0.62f, EMBER, FIRE, FIRE, BLACK, glow(0xFFFFC040), 1, 2, 0xFFFFF0A0, 0xFFFF8A20, 0xFFD83A12);
			case "fire_whelp" -> dragon(p, 0.58f, RED, ORANGE, EMBER, BONE, glow(0xFFFFE070), 1, 3, 0xFFFFF6C0, 0xFFFFA030, 0xFFE8501A);
			case "ice_whelp" -> dragon(p, 0.58f, ICE, WHITE, BLUE, WHITE, glow(0xFF6AF0FF), 2, 4, 0xFFFFFFFF, 0xFFBDEEFF, 0xFF7AD0FF);
			case "parrot" -> {
				size(p, 0.6f);
				Rig.Bone body = r.bone(o, 0, -1, 0);
				r.box(body, -2, -6.5f, -1.8f, 2, 0, 2, (s, x, y, w, h) -> s == Rig.N && y > 1 && x > 0 && x < w - 1 ? tone(YELLOW, 0.66f + RigWear.lit(s, x, y, w, h, 1)) : tone(RED, 0.52f + RigWear.lit(s, x, y, w, h, 2)));
				Rig.Bone head = r.bone(body, 0, -6.2f, 0);
				Map<Character, Integer> m = pal('k', INK, 'w', WHITE[6], 'v', WHITE[4], 's', SHINE);
				Rig.Paint h1 = fur(RED, 0.6f, 3);
				r.box(head, -2.2f, -4, -2.2f, 2.2f, 0.4f, 2.2f, (s, x, y, w, h) -> (s == Rig.W || s == Rig.E) && y > 0 && y < 3 && (s == Rig.W ? x < 2 : x > w - 3) ? y == 1 && (s == Rig.W ? x == 1 : x == w - 2) ? INK : WHITE[5] : h1.at(s, x, y, w, h));
				r.box(head, -0.9f, -2.6f, -3.8f, 0.9f, -1, -2.2f, fur(BLACK, 0.55f, 4));
				r.box(head, -0.6f, -1.6f, -3.9f, 0.6f, 0.2f, -3, fur(BLACK, 0.36f, 5));
				Map<Character, Integer> c = pal('r', RED[4], 's', RED[3], 'y', YELLOW[4]);
				Rig.Img crest = Rig.Img.of(c, "r.y..", "sr.y.", ".srry", "..ssr");
				Rig.Bone cr = r.bone(head, 0, -3.6f, 0.2f, 0, 90, 0);
				r.plate(cr, crest.flipX(), crest.flipX(), -2.6f, -3.4f, 0, 0.8f, 1);
				Map<Character, Integer> f = pal('r', RED[3], 'y', YELLOW[4], 'b', BLUE[3], 'd', BLUE[2], 'g', GREEN[4]);
				Rig.Img wing = Rig.Img.of(f, "rrr.", "rryy", "yygb", "ggbb", "bbbd", "bbd.", ".dd.", ".d..");
				Rig.Bone[] w = new Rig.Bone[2];
				for (int i = 0; i < 2; i++) {
					int s = i == 0 ? -1 : 1;
					w[i] = r.bone(body, s * 2.1f, -6, -0.2f);
					Rig.Bone q = r.bone(w[i], 0, 0, 0, 0, 90, 0);
					r.plate(q, wing.flipX(), wing.flipX(), -2, 0, 0, 0.8f, 1);
				}
				Rig.Bone tail = r.bone(body, 0, -0.6f, 1.6f);
				Rig.Img t = Rig.Img.of(f, "rrr", "rbr", "rbr", "bdb", "bdb", ".d.", ".d.");
				r.plate(tail, t, t, -1.5f, 0, 0, 0.7f, 1);
				for (int s = -1; s <= 1; s += 2) {
					r.box(body, s * 1 - 0.5f, 0, -1.2f, s * 1 + 0.5f, 1, 0.4f, fur(STEEL, 0.4f, 8));
				}
				p.moves.add(a -> {
					float fl = ease(wave(a.t * 0.05f) * 6 - 5), look = wave(a.t * 0.023f);
					head.ry = 48 * ease(Math.abs(look) * 3 - 1) * Math.signum(look);
					head.rz = 14 * wave(a.t * 0.05f) * ease(wave(a.t * 0.031f) * 2);
					head.y = -6.2f - 0.5f * Math.max(0, wave(a.t * 0.25f)) * ease(wave(a.t * 0.013f) * 3);
					cr.rz = 8 * wave(a.t * 0.06f) - 12 * fl;
					for (int i = 0; i < 2; i++) {
						w[i].rz = (i == 0 ? 1 : -1) * (3 + fl * (46 + 34 * wave(a.t * 1.3f)) + a.move * (50 + 42 * wave(a.t * 1.1f)) * 0.6f);
					}
					tail.rx = 30 + 4 * wave(a.t * 0.1f) + a.tx * 0.3f;
					body.rx = 3 * wave(a.t * 0.07f);
				});
			}
			case "owl" -> {
				size(p, 0.58f);
				Rig.Bone body = r.bone(o, 0, -1, 0);
				r.box(body, -3, -7, -2.4f, 3, 0, 2.6f, (s, x, y, w, h) -> s == Rig.N && y > 0 && x > 0 && x < w - 1 ? (y + x % 2 * 2) % 4 == 1 ? BROWN[3] : tone(CREAM, 0.6f + RigWear.lit(s, x, y, w, h, 1)) : tone(BROWN, 0.5f + RigWear.lit(s, x, y, w, h, 2) + ((x + y * 2) % 5 == 0 ? 0.16f : 0)));
				Rig.Bone head = r.bone(body, 0, -6.8f, 0);
				Map<Character, Integer> m = pal('k', INK, 'y', glow(0xFFFFC83A), 'g', glow(0xFFFFE89A), 'c', CREAM[4], 'd', CREAM[3], 'b', BROWN[2], 's', SHINE);
				r.box(head, -3.5f, -5, -2.8f, 3.5f, 0.4f, 2.8f, art(fur(BROWN, 0.56f, 3), Rig.N, m, "b..b..b", "cgycgyc", "cykckyc", "ddcccdd", ".ddddd."));
				lids(p, head, -2.8f, 0.5f, -4, 2.5f, -2, CREAM[3], 6);
				r.box(head, -0.6f, -2.6f, -3.9f, 0.6f, -0.8f, -2.8f, fur(ORANGE, 0.6f, 4));
				Rig.Img tuft = Rig.Img.of(pal('b', BROWN[3], 'd', BROWN[2], 'h', BROWN[5]), "..b", ".bh", "bhd", "bdd");
				Rig.Bone[] e = pair(p, head, tuft, 1.4f, -4.6f, -0.6f, 0, -3, 1);
				e[0].rz = 6;
				e[1].rz = -6;
				Rig.Img wing = Rig.Img.of(pal('b', BROWN[3], 'd', BROWN[2], 'h', BROWN[5], 'c', CREAM[3]), ".bbb", "bbhb", "bhbb", "cbhb", "bcbd", "bbdd", ".bdd", "..dd");
				Rig.Bone[] w = new Rig.Bone[2];
				for (int i = 0; i < 2; i++) {
					w[i] = r.bone(body, (i == 0 ? -1 : 1) * 3.2f, -6.4f, 0);
					r.plate(r.bone(w[i], 0, 0, 0, 0, 90, 0), wing.flipX(), wing.flipX(), -2, 0, 0, 0.9f, 1);
					r.box(body, (i == 0 ? -1.4f : 1.4f) - 0.9f, 0, -2.2f, (i == 0 ? -1.4f : 1.4f) + 0.9f, 1, 0.4f, fur(ORANGE, 0.56f, 8));
				}
				p.moves.add(a -> {
					float look = wave(a.t * 0.018f);
					head.ry = 80 * ease(Math.abs(look) * 3.4f - 1.4f) * Math.signum(look);
					head.rz = 16 * ease(wave(a.t * 0.029f) * 4 - 2.6f);
					float fly = Math.max(a.move, ease(wave(a.t * 0.022f) * 8 - 7));
					for (int i = 0; i < 2; i++) {
						w[i].rz = (i == 0 ? 1 : -1) * (4 + fly * (52 + 44 * wave(a.t * 0.55f)));
					}
					body.rz = 4 * wave(a.step) * a.move;
					body.scale = 1 + 0.012f * wave(a.t * 0.09f);
				});
			}
			case "night_raven" -> {
				size(p, 0.62f);
				int[] c = {0xFF07080F, 0xFF0D1019, 0xFF151A28, 0xFF1F2739, 0xFF2D3950, 0xFF42536E, 0xFF62779A};
				Rig.Bone body = r.bone(o, 0, -2.6f, 0);
				Rig.Bone trunk = r.bone(body, 0, 0, 0, -14, 0, 0);
				r.box(trunk, -2, -4, -3.4f, 2, 0, 3.6f, (s, x, y, w, h) -> tone(c, 0.42f + RigWear.lit(s, x, y, w, h, 1) + ((x + y) % 3 == 0 ? 0.14f : 0)));
				Rig.Bone head = r.bone(body, 0, -3.8f, -2.8f);
				Map<Character, Integer> m = pal('e', glow(0xFFFF3A3A), 'f', glow(0xFFFFB0A0));
				Rig.Paint hp = fur(c, 0.5f, 2);
				r.box(head, -1.8f, -3.4f, -2.2f, 1.8f, 0.4f, 1.8f, (s, x, y, w, h) -> (s == Rig.W ? x == 1 : s == Rig.E ? x == w - 2 : s == Rig.N && (x == 0 || x == w - 1)) && y == 1 ? glow(0xFFFF4038) : hp.at(s, x, y, w, h));
				r.box(head, -0.8f, -2.2f, -4.8f, 0.8f, -1, -2.2f, fur(STEEL, 0.28f, 3));
				Rig.Bone jaw = r.bone(head, 0, -1, -2.2f);
				r.box(jaw, -0.6f, 0, -2.2f, 0.6f, 0.6f, 0, fur(STEEL, 0.18f, 3));
				Map<Character, Integer> f = pal('a', c[2], 'b', c[3], 'c', c[4], 'd', c[1], 'h', c[5]);
				Rig.Img in = Rig.Img.of(f, "hccc", "cbcb", "bcbc", "abab", "babd", "a.ad"), out = Rig.Img.of(f, "cchh....", "bcbcch..", "abcbcbch", "dabababc", "d.a.a.ba", "...d.a..");
				Rig.Bone[] w1 = new Rig.Bone[2], w2 = new Rig.Bone[2];
				for (int i = 0; i < 2; i++) {
					int s = i == 0 ? -1 : 1;
					w1[i] = r.bone(body, s * 1.9f, -3.8f, -2.2f);
					Rig.Bone a1 = r.bone(w1[i], 0, 0, 0, 90, 0, 0);
					r.plate(a1, s > 0 ? in : in.flipX(), null, s > 0 ? 0 : -4, 0, 0, 0.7f, 1);
					w2[i] = r.bone(w1[i], s * 4, 0, 0);
					Rig.Bone a2 = r.bone(w2[i], 0, 0, 0, 90, 0, 0);
					r.plate(a2, s > 0 ? out : out.flipX(), null, s > 0 ? 0 : -8, 0, 0, 0.6f, 1);
				}
				Rig.Bone tail = r.bone(body, 0, -2.4f, 3.2f, 0, 0, 0);
				Rig.Img tl = Rig.Img.of(f, "bcb", "cbc", "bcb", "bcb", "aba", "d.d");
				r.plate(r.bone(tail, 0, 0, 0, 90, 0, 0), tl, null, -1.5f, 0, 0, 0.6f, 1);
				for (int s = -1; s <= 1; s += 2) {
					r.box(body, s * 1 - 0.3f, 0, -0.6f, s * 1 + 0.3f, 2.4f, 0, fur(STEEL, 0.3f, 5));
					r.box(body, s * 1 - 0.6f, 2.2f, -1.6f, s * 1 + 0.6f, 2.6f, 0.4f, fur(STEEL, 0.3f, 5));
				}
				bits(p, body, 4, new float[]{0, -2, 2}, new float[]{0, 4, 6}, 3, 0.7f, 0.012f, true, 0xFFFF5038, 0xFF8A1A1A);
				p.moves.add(a -> {
					float beat = wave(a.t * 0.42f), caw = ease(wave(a.t * 0.04f) * 8 - 6.8f);
					for (int i = 0; i < 2; i++) {
						int q = i == 0 ? 1 : -1;
						w1[i].rz = q * (10 + 34 * beat);
						w2[i].rz = q * (4 + 30 * wave(a.t * 0.42f - 0.8f));
					}
					body.y = -2.6f - 0.6f * beat;
					head.ry = 34 * ease(Math.abs(wave(a.t * 0.02f)) * 3 - 1.2f) * Math.signum(wave(a.t * 0.02f));
					head.rx = 6 * wave(a.t * 0.09f) - 14 * caw;
					jaw.rx = 30 * caw * Math.abs(wave(a.t * 0.5f));
					tail.rx = -8 + 6 * wave(a.t * 0.42f - 1.4f) + a.tx * 0.3f;
				});
			}
			case "duckling" -> {
				size(p, 0.62f);
				Rig.Bone body = r.bone(o, 0, -1.6f, 0);
				r.box(body, -2.5f, -4, -2.5f, 2.5f, 0, 3.5f, fur(YELLOW, 0.62f, 1));
				r.box(r.bone(body, 0, -3.4f, 3.2f, 30, 0, 0), -1.2f, -0.8f, -0.4f, 1.2f, 1, 1.6f, fur(YELLOW, 0.7f, 2));
				Rig.Bone head = r.bone(body, 0, -3.8f, -1.6f);
				Map<Character, Integer> m = pal('k', INK, 's', SHINE, 'p', PINK[3]);
				r.box(head, -2.5f, -4.4f, -2.4f, 2.5f, 0.4f, 2, art(fur(YELLOW, 0.68f, 3), Rig.N, m, ".....", "s...s", "k...k", "p...p", "....."));
				lids(p, head, -2.4f, 1.5f, -3.4f, 2.5f, -1.4f, YELLOW[4], 7);
				r.box(head, -1.5f, -2, -4.4f, 1.5f, -1.1f, -2.4f, fur(ORANGE, 0.62f, 4));
				Rig.Bone jaw = r.bone(head, 0, -1.1f, -2.4f);
				r.box(jaw, -1.2f, 0, -1.6f, 1.2f, 0.6f, 0, fur(ORANGE, 0.4f, 4));
				Rig.Bone hair = r.bone(head, 0, -4.3f, 0);
				r.plate(r.bone(hair, 0, 0, 0, 0, 90, 0), Rig.Img.of(pal('y', YELLOW[5], 'd', YELLOW[3]), "y.y", "dy.", ".d."), null, -1.5f, -2.8f, 0, 0.6f, 1);
				Rig.Bone[] w = new Rig.Bone[2];
				for (int i = 0; i < 2; i++) {
					int s = i == 0 ? -1 : 1, q = i;
					w[i] = r.bone(body, s * 2.5f, -3.4f, -0.8f);
					r.box(w[i], s > 0 ? 0 : -0.8f, 0, -0.6f, s > 0 ? 0.8f : 0, 2.2f, 2.8f, fur(YELLOW, 0.5f, 5));
					Rig.Bone leg = r.bone(body, s * 1.3f, -0.1f, 0.4f);
					r.box(leg, -0.4f, 0, -0.4f, 0.4f, 1.4f, 0.4f, fur(ORANGE, 0.5f, 6));
					r.box(leg, -1, 1.1f, -2, 1, 1.7f, 0.5f, fur(ORANGE, 0.6f, 6));
					p.moves.add(a -> leg.rx = 36 * a.move * wave(a.step + (q == 0 ? 0 : (float) Math.PI)));
				}
				p.moves.add(a -> {
					float quack = ease(wave(a.t * 0.05f) * 7 - 5.6f);
					body.rz = 9 * a.move * wave(a.step);
					head.rz = -6 * a.move * wave(a.step) + 5 * wave(a.t * 0.04f);
					head.rx = -12 * quack;
					head.ry = 18 * wave(a.t * 0.025f);
					jaw.rx = 32 * quack * Math.abs(wave(a.t * 0.7f));
					hair.rx = 10 * wave(a.t * 0.16f) + a.tx * 0.5f;
					for (int i = 0; i < 2; i++) {
						w[i].rz = (i == 0 ? 1 : -1) * (4 + 40 * (quack + a.move * 0.3f) * (0.6f + 0.4f * wave(a.t * 1.2f)));
					}
				});
			}
			case "penguin" -> {
				size(p, 0.58f);
				Rig.Bone body = r.bone(o, 0, -0.8f, 0);
				r.box(body, -3, -7.4f, -2.5f, 3, 0, 2.5f, (s, x, y, w, h) -> s == Rig.N && x > 0 && x < w - 1 && y > 0 ? tone(WHITE, 0.9f + RigWear.lit(s, x, y, w, h, 1) * 0.7f) : tone(BLACK, 0.48f + RigWear.lit(s, x, y, w, h, 2)));
				Rig.Bone head = r.bone(body, 0, -7.2f, 0);
				Map<Character, Integer> m = pal('k', INK, 'w', WHITE[6], 's', SHINE, 'y', YELLOW[4], 'p', PINK[4]);
				r.box(head, -2.5f, -4.6f, -2.4f, 2.5f, 0.4f, 2.4f, art(fur(BLACK, 0.52f, 3), Rig.N, m, ".....", ".w.w.", "kw.wk", "kwwwk", "pwwwp"));
				lids(p, head, -2.4f, 1.5f, -2.6f, 2.5f, -0.6f, WHITE[4], 8);
				r.box(head, -0.7f, -2, -4, 0.7f, -0.9f, -2.4f, fur(ORANGE, 0.6f, 4));
				r.box(body, -3.3f, -8, -2.8f, 3.3f, -6.4f, 2.8f, (s, x, y, w, h) -> x % 3 == 0 ? WHITE[5] : tone(RED, 0.55f + RigWear.lit(s, x, y, w, h, 5))); // Schal
				Rig.Bone[] sc = chain(p, body, 2, 1.8f, -6.6f, -2.9f, 0, 2, 0);
				for (int i = 0; i < 2; i++) {
					int q = i;
					r.box(sc[i], -1, 0, -0.3f, 1, 2.1f, 0.3f, (s, x, y, w, h) -> q == 1 && y == h - 1 ? WHITE[5] : tone(RED, 0.5f));
					p.moves.add(a -> sc[q].rx = -5 - a.move * 18 + 6 * wave(a.t * 0.12f - q) + a.tx * 0.5f);
				}
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone fin = r.bone(body, s * 3, -6.2f, 0);
					r.box(fin, s > 0 ? 0 : -0.9f, 0, -1.4f, s > 0 ? 0.9f : 0, 4.8f, 1.4f, fur(BLACK, 0.42f, 6));
					Rig.Bone foot = r.bone(body, s * 1.6f, 0, 0);
					r.box(foot, -1.1f, -0.2f, -2.8f, 1.1f, 0.8f, 0.8f, fur(ORANGE, 0.58f, 7));
					p.moves.add(a -> {
						fin.rz = -q * (10 + 26 * a.move + 20 * ease(wave(a.t * 0.04f) * 5 - 3.8f) * (1 + wave(a.t * 0.9f)) + 3 * wave(a.t * 0.1f));
						foot.rx = 26 * a.move * wave(a.step + (q > 0 ? 0 : (float) Math.PI));
					});
				}
				p.moves.add(a -> {
					body.rz = 2 * wave(a.t * 0.06f) + 11 * a.move * wave(a.step);
					head.ry = 22 * wave(a.t * 0.022f);
					head.rz = -body.rz * 0.6f;
				});
			}
			default -> {
				return RigPets2.build(id, p);
			}
		}
		return true;
	}

	/** Kleiner Drache. end: 0 Zacke, 1 Flamme, 2 Eisstern am Schwanz. */
	private static void dragon(Pet p, float size, int[] c, int[] low, int[] skin, int[] horn, int eye, int end, int seed, int... fire) {
		Rig r = p.rig;
		size(p, size);
		Rig.Bone body = r.bone(p.root, 0, -3.4f, 0);
		Rig.Paint scale = (s, x, y, w, h) -> tone(c, 0.52f + RigWear.lit(s, x, y, w, h, seed) + ((x + y * 2 + (s > 1 ? 1 : 0)) % 4 == 0 ? -0.13f : 0)), under = (s, x, y, w, h) -> tone(low, (y % 2 == 0 ? 0.66f : 0.52f) + (rnd(x, y, seed) - 0.5f) * 0.08f);
		r.box(body, -2.5f, -4, -3, 2.5f, 1, 4, (s, x, y, w, h) -> s == Rig.D || s == Rig.N && x > 0 && x < w - 1 ? under.at(s, x, y, w, h) : scale.at(s, x, y, w, h));
		Rig.Bone neck = r.bone(body, 0, -3, -2.4f);
		r.box(neck, -1.5f, -3.6f, -1.6f, 1.5f, 1, 1.4f, (s, x, y, w, h) -> s == Rig.N && x == 1 ? under.at(s, x, y, w, h) : scale.at(s, x, y, w, h));
		Rig.Bone head = r.bone(neck, 0, -3.4f, -0.4f);
		Map<Character, Integer> m = pal('k', INK, 'e', eye, 's', SHINE);
		r.box(head, -2.5f, -3.6f, -2.8f, 2.5f, 0.4f, 2, art(scale, Rig.N, m, ".....", "s...s", "e...e", "e...e"));
		// Augen auch von der Seite
		for (int s = -1; s <= 1; s += 2) {
			r.box(head, s > 0 ? 2.5f : -2.56f, -2.6f, -2.8f, s > 0 ? 2.56f : -2.5f, -0.6f, -1.8f, (d, x, y, w, h) -> d == Rig.W || d == Rig.E ? y == 0 ? INK : eye : 0);
		}
		lids(p, head, -2.8f, 1.5f, -2.6f, 2.56f, 0.4f, tone(c, 0.56f), seed);
		r.box(head, -1.5f, -1.7f, -5.2f, 1.5f, 0, -2.8f, art(scale, Rig.N, pal('n', tone(c, 0.1f)), "n.n", "..."));
		Rig.Bone jaw = r.bone(head, 0, 0, -2.4f);
		r.box(jaw, -1.3f, 0, -2.6f, 1.3f, 0.8f, 0.4f, (s, x, y, w, h) -> s == Rig.U ? 0xFF8A2A3A : under.at(s, x, y, w, h));
		breath(p, r.bone(head, 0, 0.2f, -5), 9, seed, fire);
		for (int s = -1; s <= 1; s += 2) {
			Rig.Bone h1 = r.bone(head, s * 1.6f, -3.2f, 1, -52, 0, s * 16), h2 = r.bone(h1, 0, -2, 0, 26, 0, 0);
			r.box(h1, -0.7f, -2.1f, -0.7f, 0.7f, 0.2f, 0.7f, fur(horn, 0.44f, 3));
			r.box(h2, -0.45f, -1.9f, -0.45f, 0.45f, 0.1f, 0.45f, fur(horn, 0.76f, 3));
			Rig.Bone ear = r.bone(head, s * 2.4f, -2, 0.8f);
			Rig.Img fin = Rig.Img.of(pal('a', tone(c, 0.5f), 'b', tone(skin, 0.5f), 'c', tone(skin, 0.68f)), "..a", "aab", "abc", ".ab");
			r.plate(ear, s > 0 ? fin : fin.flipX(), null, s > 0 ? 0 : -3, -2, 0, 0.5f, 1);
			int q = s;
			p.moves.add(a -> ear.ry = q * (-34 + 10 * wave(a.t * 0.12f + q)));
		}
		// Zacken auf dem Ruecken
		for (int i = 0; i < 4; i++) {
			Rig.Img sp = Rig.Img.of(pal('a', tone(skin, 0.62f), 'b', tone(skin, 0.42f)), ".a", "ab");
			r.plate(r.bone(body, 0, -4, -1.8f + i * 1.7f, 0, 90, 0), sp, null, -1, -1.7f, 0, 0.7f, 1);
		}
		// Schwanz
		float[] tw = {1.5f, 1.2f, 0.9f, 0.7f, 0.5f};
		Rig.Bone[] tail = chain(p, body, 5, 0, -1.4f, 3.6f, 0, 0, 2.1f);
		for (int i = 0; i < 5; i++) {
			int q = i;
			r.box(tail[i], -tw[i], -tw[i], -0.3f, tw[i], tw[i], 2.3f, (s, x, y, w, h) -> s == Rig.D ? under.at(s, x, y, w, h) : scale.at(s, x, y + q, w, h));
			p.moves.add(a -> {
				tail[q].rx = (q == 0 ? -16 : q < 3 ? 7 : 15) + 4 * wave(a.t * 0.09f - q * 0.6f) + a.tx * 0.15f;
				tail[q].ry = 11 * wave(a.t * 0.1f - q * 0.7f) + a.tz * 0.25f;
			});
		}
		Rig.Bone tip = r.bone(tail[4], 0, 0, 2.2f);
		if (end == 0) {
			Rig.Img t = Rig.Img.of(pal('a', tone(skin, 0.62f), 'b', tone(skin, 0.42f)), "..a..", ".aba.", "abbba", ".b.b.");
			r.plate(r.bone(tip, 0, 0, 0, 90, 0, 0), t.flipX(), null, -2.5f, -0.5f, 0, 0.6f, 1);
		} else if (end == 1) {
			for (int i = 0; i < 3; i++) {
				int q = i, col = glow(new int[]{0xFFE8501A, 0xFFFF9A2A, 0xFFFFF0A0}[i]), edge = glow(new int[]{0xFFC83A12, 0xFFFF7A1E, 0xFFFFE070}[i]);
				float h = 1.1f - i * 0.3f;
				Rig.Bone f = r.bone(tip, 0, -0.2f - i * 0.9f, 0);
				r.box(f, -h, -h * 1.6f, -h, h, 0.5f, h, (s, x, y, w, hh) -> (x + y + q) % 2 == 0 ? edge : col);
				p.moves.add(a -> {
					f.scale = 1 + 0.16f * wave(a.t * 0.7f + q * 2);
					f.ry = a.t * (q % 2 == 0 ? 4 : -5);
				});
			}
			bits(p, tip, 5, new float[]{0, -2, 0}, new float[]{0, -8, 1}, 0.8f, 0.7f, 0.04f, true, 0xFFFFD060, 0xFFFF8A2A, 0xFFE8501A);
		} else {
			Rig.Img st = Rig.Img.of(pal('w', glow(0xFFFFFFFF), 'b', glow(0xFF9AE4FF), 'c', glow(0xFF5ABCF0)), "..w..", ".bwb.", "wwwww", ".bwb.", "..w..");
			for (int i = 0; i < 2; i++) {
				r.plate(r.bone(tip, 0, 0, 0.8f, 0, i * 90, 0), st, null, -2.5f, -2.5f, 0, 0.6f, 1);
			}
			p.moves.add(a -> tip.rz = a.t * 3);
			bits(p, tip, 4, new float[]{0, 0, 0}, new float[]{0, 6, 1}, 1.2f, 0.6f, 0.02f, true, 0xFFFFFFFF, 0xFFBDEEFF);
		}
		// Beine, im Flug angezogen
		for (int i = 0; i < 4; i++) {
			int s = i % 2 == 0 ? -1 : 1, q = i;
			Rig.Bone l = r.bone(body, s * 1.7f, 0, i < 2 ? -1.8f : 2.8f);
			r.box(l, -0.9f, 0, -0.9f, 0.9f, 3.4f, 0.9f, (d, x, y, w, h) -> y == h - 1 && d != Rig.U ? tone(horn, x % 2 == 0 ? 0.8f : 0.4f) : scale.at(d, x, y, w, h));
			p.moves.add(a -> l.rx = 34 * a.move * wave(a.step + (q == 0 || q == 3 ? 0 : (float) Math.PI)));
		}
		// Fluegel: zwei Glieder, Haut mit Fingern
		Map<Character, Integer> f = pal('b', tone(c, 0.3f), 'c', tone(c, 0.55f), 'm', tone(skin, 0.5f), 'n', tone(skin, 0.38f), 'l', tone(skin, 0.64f));
		Rig.Img in = Rig.Img.of(f, "cccc", "bmlm", "nbml", "mnbm", "mmnb", "nm.n"), out = Rig.Img.of(f, "ccccc..", "bmlmlc.", "mbmlmmc", "mmbnmlb", "nm.bmm.", "n...bn.", ".....b.");
		for (int i = 0; i < 2; i++) {
			int s = i == 0 ? -1 : 1, q = -s;
			Rig.Bone w1 = r.bone(body, s * 2.2f, -3.6f, -1.4f), w2 = r.bone(w1, s * 4, 0, 0);
			r.plate(r.bone(w1, 0, 0, 0, 74, 0, 0), s > 0 ? in : in.flipX(), null, s > 0 ? 0 : -4, 0, 0, 0.6f, 1);
			r.plate(r.bone(w2, 0, 0, 0, 74, 0, 0), s > 0 ? out : out.flipX(), null, s > 0 ? 0 : -7, 0, 0, 0.5f, 1);
			p.moves.add(a -> {
				w1.rz = q * (18 + 30 * wave(a.t * 0.34f));
				w2.rz = q * (-2 + 32 * wave(a.t * 0.34f - 0.9f));
				w1.ry = q * 10;
			});
		}
		p.moves.add(a -> {
			float k = puff(a.t, seed), look = wave(a.t * 0.02f + seed);
			body.y = -3.4f - 0.5f * wave(a.t * 0.34f + 1.2f);
			neck.rx = -16 + 5 * wave(a.t * 0.07f) + 16 * k;
			head.rx = 14 + 5 * wave(a.t * 0.08f - 0.8f) - 12 * k;
			head.ry = 26 * ease(Math.abs(look) * 3 - 1.3f) * Math.signum(look);
			head.rz = 8 * ease(wave(a.t * 0.027f + seed) * 3 - 1.8f);
			jaw.rx = 26 * k + 3;
		});
	}
}
