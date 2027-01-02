package dev.jenoxx.client;

import static dev.jenoxx.client.RigWear.*;

/** Feine gemalte Bilder fuer Auren und Emotes: Blitze, Flammen, Rauch, Sterne, Kreise auf dem Boden. Ein Punkt ist kleiner als beim Skin. */
final class RigFx {
	private RigFx() {}

	/** Groesse eines Punktes in Skin-Pixeln. */
	static final float F = 0.4f;

	interface Dot {
		/** r 0 (Mitte) .. 1 (Rand), an 0..1 im Kreis, d = Punkte von der Mitte, n Rauschen -0.5..0.5. */
		int at(float r, float an, float d, float n, int x, int y);
	}

	private static int mix(int a, int b, float f) {
		return RigWings.blend(a, b, Math.max(0, Math.min(1, f)));
	}

	static int see(int c, float alpha) {
		int a = Math.max(0, Math.min(250, Math.round(alpha * 250)));
		return a < 14 ? 0 : c & 0xFFFFFF | a << 24;
	}

	static Rig.Img round(int size, int seed, Dot p) {
		Rig.Img m = new Rig.Img(size, size);
		float mid = size / 2f;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float dx = x + 0.5f - mid, dy = y + 0.5f - mid, d = (float) Math.sqrt(dx * dx + dy * dy);
				if (d <= mid) {
					m.set(x, y, p.at(d / mid, (float) (Math.atan2(dy, dx) / (Math.PI * 2) + 0.5), d, rnd(x, y, seed) - 0.5f, x, y));
				}
			}
		}
		return m;
	}

	/** Flaches Bild auf dem Boden (Mitte bei b). */
	static void floor(Wear w, Rig.Bone b, Rig.Img m, float cell) {
		w.rig.plate(w.rig.bone(b, 0, 0, 0, 90, 0, 0), m, m, -m.w * cell / 2, -m.h * cell / 2, 0, 0.14f, cell);
	}

	static void center(Wear w, Rig.Bone b, Rig.Img m, float thick, float cell) {
		w.rig.plate(b, m, null, -m.w * cell / 2, -m.h * cell / 2, 0, thick, cell);
	}

	/** Zwei gekreuzte Bilder: von allen Seiten zu sehen. */
	static void cross(Wear w, Rig.Bone b, Rig.Img m, float top, float cell) {
		w.rig.plate(b, m, null, -m.w * cell / 2, top, 0, 0.02f, cell);
		w.rig.plate(w.rig.bone(b, 0, 0, 0, 0, 90, 0), m, null, -m.w * cell / 2, top, 0, 0.02f, cell);
	}

	/** Funkelstern mit vier duennen Strahlen. */
	static Rig.Img star(int size, int core, int ray, int end) {
		Rig.Img m = new Rig.Img(size, size);
		int c = size / 2;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				int ax = Math.abs(x - c), ay = Math.abs(y - c), far = Math.max(ax, ay), near = Math.min(ax, ay);
				if (near == 0 || near == 1 && far <= size / 5 + 1 || far + near <= size / 5 + 1) {
					m.set(x, y, glow(far + near * 2 <= size / 6 ? core : far < size / 3f ? ray : end));
				}
			}
		}
		return m;
	}

	/** Blitz von oben nach unten mit Aesten: weisser Kern, farbiger Rand. */
	static Rig.Img bolt(int w, int h, int seed, int branches, int core, int edge, int dim) {
		Rig.Img m = new Rig.Img(w, h);
		float[] at = new float[h];
		float x = w / 2f, aim = x;
		for (int y = 0; y < h; y++) {
			if (y % 4 == 0) {
				aim = w * (0.28f + 0.44f * rnd(y, seed, 1));
			}
			x += Math.max(-1.3f, Math.min(1.3f, (aim - x) * 0.55f));
			at[y] = x;
		}
		for (int b = 0; b < branches; b++) {
			int from = Math.round(h * (0.12f + 0.66f * (b + rnd(b, seed, 2) * 0.8f) / branches)), len = Math.round(h * (0.14f + 0.18f * rnd(b, seed, 3))), dir = rnd(b, seed, 4) > 0.5f ? 1 : -1;
			float bx = at[Math.min(h - 1, from)];
			for (int i = 0; i < len && from + i < h; i++) {
				bx += dir * (rnd(i / 2, b, seed) > 0.35f ? 1 : -0.3f);
				streak(m, bx, from + i, i > len * 0.6f ? dim : edge, 0, 0, false);
			}
		}
		for (int y = 0; y < h; y++) {
			streak(m, at[y], y, core, edge, y + 1 < h ? Math.round(at[y + 1]) - Math.round(at[y]) : 0, true);
		}
		return m;
	}

	private static void streak(Rig.Img m, float x, int y, int c, int edge, int step, boolean thick) {
		int a = Math.round(x);
		m.set(a, y, glow(c));
		if (step != 0) {
			m.set(a + step, y, glow(c));
		}
		if (thick) {
			for (int s = -1; s <= 1; s += 2) {
				for (int q = a + s; ; q += s) {
					if (q < 0 || q >= m.w || m.get(q, y) != glow(c)) {
						if (!m.on(q, y)) {
							m.set(q, y, glow(edge));
						}
						break;
					}
				}
			}
		}
	}

	/** Eine Flamme; frame laesst sie zuengeln. c von aussen nach innen. */
	static Rig.Img flame(int w, int h, float frame, int seed, int... c) {
		Rig.Img m = new Rig.Img(w, h);
		for (int y = 0; y < h; y++) {
			float f = 1 - y / (float) h; // 0 unten .. 1 Spitze
			float wide = (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.22f + 0.78f * f)), 0.9) * w * 0.46f, sway = w * 0.2f * f * wave(frame * 6.283f + f * 5 + seed * 2.1f);
			for (int x = 0; x < w; x++) {
				float d = Math.abs(x + 0.5f - w / 2f - sway) / Math.max(0.6f, wide), q = RigWings.cloud(x * 0.5f + seed * 9, y * 0.42f + frame * 5, seed);
				float heat = 1.12f - d - 0.5f * f + (q - 0.5f) * 0.75f;
				if (d <= 1.05f && heat > 0.06f) {
					m.set(x, y, glow(c[Math.min(c.length - 1, (int) (heat * c.length * 1.1f))]));
				}
			}
		}
		return m;
	}

	/** Flamme als kleiner Film aus vier Bildern. */
	static Rig.Bone fire(Wear w, Rig.Bone up, float x, float y, float z, float turn, int fw, int fh, float cell, int seed, int... c) {
		Rig.Bone b = w.rig.bone(up, x, y, z, 0, turn, 0);
		for (int k = 0; k < 4; k++) {
			Rig.Bone one = w.rig.bone(b, 0, 0, 0);
			w.rig.plate(one, flame(fw, fh, k / 4f, seed % 3, c), null, -fw * cell / 2, -fh * cell, 0, 0.02f, cell);
			int q = k;
			w.moves.add(a -> one.hidden = ((int) (a.t() * 0.28f) + seed) % 4 != q);
		}
		return b;
	}

	/** Duesenflamme nach unten, aus drei gekreuzten Flammen. */
	static Rig.Bone jet(Wear w, Rig.Bone up, float x, float y, float z, int fw, int fh, float cell, int... c) {
		Rig.Bone b = w.rig.bone(up, x, y, z, 180, 0, 0);
		for (int i = 0; i < 3; i++) {
			fire(w, b, 0, 0, 0, i * 60, fw, fh, cell, i, c);
		}
		return b;
	}

	/** Rauchwolke: in der Mitte dicht, am Rand durchsichtig. */
	static Rig.Img puff(int size, int seed, int dark, int light, float alpha) {
		return round(size, seed, (r, an, d, n, x, y) -> {
			float q = RigWings.cloud(x * 0.34f, y * 0.34f, seed), a = (1.25f - r * 1.25f) + (q - 0.5f) * 1.1f;
			return a < 0.16f ? 0 : see(mix(dark, light, 1.1f - y / (float) size + (q - 0.5f) * 0.9f), Math.min(1, a * 1.3f) * alpha);
		});
	}

	static Rig.Img heart(int size, int dark, int main, int light, boolean lit) {
		Rig.Img m = new Rig.Img(size, size);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float a = (x + 0.5f) / size * 2.5f - 1.25f, b = 1.28f - (y + 0.5f) / size * 2.45f, q = a * a + b * b - 1, v = q * q * q - a * a * b * b * b;
				if (v > 0) {
					continue;
				}
				float shine = (float) Math.hypot(a + 0.52f, b - 0.52f);
				int c = shine < 0.2f ? 0xFFFFFFFF : mix(dark, mix(main, light, 0.9f - shine), 1 - Math.max(0, (a * 0.5f - b * 0.7f + 0.15f)) * 0.95f);
				m.set(x, y, lit ? glow(c) : c);
			}
		}
		return m;
	}

	/** Schneestern mit sechs Armen. */
	static Rig.Img flake(int size, int core, int arm, int seed) {
		return round(size, seed, (r, an, d, n, x, y) -> {
			double k = an * 6 - Math.floor(an * 6 + 0.5), side = Math.abs(Math.sin(k * Math.PI / 3) * d), along = Math.cos(k * Math.PI / 3) * d, max = size / 2f;
			boolean on = side < 0.55 || Math.abs(along - side * 0.6 - max * 0.5) < 0.55 && side < max * 0.3 || seed % 2 == 0 && Math.abs(along - side * 0.6 - max * 0.74) < 0.5 && side < max * 0.2 || d < max * 0.24;
			return on ? glow(mix(core, arm, r * 1.1f)) : 0;
		});
	}

	/** Leuchtender Zauberkreis: Ringe, Stern aus Linien und Zeichen am Rand. points = Zacken des Sterns. */
	static Rig.Img circle(int size, int points, int seed, int main, int light, int dim) {
		float mid = size / 2f;
		return round(size, seed, (r, an, d, n, x, y) -> {
			if (r > 0.965f || Math.abs(r - 0.76f) < 0.55f / mid) {
				return glow(light);
			}
			if (r > 0.8f && r < 0.94f) { // Zeichen
				float k = an * points * 4, in = k - (float) Math.floor(k);
				int col = (int) (in * 6), row = (int) ((r - 0.8f) / 0.14f * 5);
				return col > 0 && col < 5 && row < 5 && rnd(col > 2 ? 5 - col : col, row + (int) k % 7 * 11, seed) > 0.45f ? glow(main) : 0;
			}
			if (r < 0.76f) { // Sternlinien: Sehnen zwischen den Zacken
				double best = 9, px = Math.cos((an - 0.5) * 2 * Math.PI) * d, py = Math.sin((an - 0.5) * 2 * Math.PI) * d, big = mid * 0.75;
				int step = points > 4 ? 2 : 1;
				for (int i = 0; i < points; i++) {
					double a = i * 2 * Math.PI / points, b = (i + step) * 2 * Math.PI / points, ax = Math.cos(a) * big, ay = Math.sin(a) * big, bx = Math.cos(b) * big - ax, by = Math.sin(b) * big - ay;
					best = Math.min(best, Math.abs((px - ax) * by - (py - ay) * bx) / Math.hypot(bx, by));
				}
				if (best < 0.55) {
					return glow(main);
				}
				if (Math.abs(r - 0.3f) < 0.5f / mid) {
					return glow(light);
				}
				return see(dim, 0.2f * (1 - r));
			}
			return see(dim, 0.16f);
		});
	}

	/** Weicher Fleck auf dem Boden: dicht in der Mitte oder als Ring. */
	static Rig.Img pool(int size, int seed, int a, int b, float alpha, float ring, boolean lit) {
		return round(size, seed, (r, an, d, n, x, y) -> {
			float q = RigWings.cloud(x * 0.22f, y * 0.22f, seed), k = ring > 0 ? 1 - Math.abs(r - ring) * 4.2f : 1.1f - r;
			k += (q - 0.5f) * 0.9f;
			if (k < 0.18f) {
				return 0;
			}
			int c = mix(a, b, k);
			return lit && k > 0.62f ? glow(c) : see(c, Math.min(1, k) * alpha);
		});
	}

	static Rig.Img moon(int size, int[] c) {
		return round(size, 3, (r, an, d, n, x, y) -> {
			float cut = (float) Math.hypot(x + 0.5f - size * 0.72f, y + 0.5f - size * 0.42f) / size;
			return cut < 0.4f ? 0 : glow(tone(c, 0.55f + 0.5f * (1 - x / (float) size) + n * 0.1f - (RigWings.cloud(x * 0.6f, y * 0.6f, 5) > 0.66f ? 0.2f : 0)));
		});
	}

	static Rig.Img bubble(int size, int seed) {
		return round(size, seed, (r, an, d, n, x, y) -> {
			if ((float) Math.hypot(x - size * 0.3f, y - size * 0.27f) < size * 0.1f) {
				return 0xF4FFFFFF;
			}
			int c = mix(mix(0xFF7AD8FF, 0xFFE49CFF, 0.5f + 0.5f * wave(an * 6.28f + seed)), 0xFFA0FFE0, 0.5f + 0.5f * wave(an * 12.5f + seed * 2));
			return r > 0.84f ? see(c, 0.85f) : r > 0.62f ? see(c, 0.32f) : see(0xFFE8F8FF, 0.1f);
		});
	}

	/** Grasbueschel: einzelne gebogene Halme. */
	static Rig.Img grass(int w, int h, int seed, int[] c) {
		Rig.Img m = new Rig.Img(w, h);
		for (int i = 0; i < w / 2 + 2; i++) {
			float x = 1 + rnd(i, seed, 1) * (w - 2), tall = h * (0.45f + 0.55f * rnd(i, seed, 2)), bend = (rnd(i, seed, 3) - 0.5f) * 6, l = 0.3f + 0.4f * rnd(i, seed, 4);
			for (int y = 0; y < tall; y++) {
				float f = y / tall;
				m.set(Math.round(x + bend * f * f), h - 1 - y, tone(c, l + 0.35f * f));
				if (f < 0.4f) {
					m.set(Math.round(x + bend * f * f) + 1, h - 1 - y, tone(c, l - 0.1f));
				}
			}
		}
		return m;
	}

	static Rig.Img feather(int[] c, int len, int seed) {
		return RigWings.quill(6, len, 2.2f, RigWings.POINT, 0.5f, seed, RigWings.soft(c));
	}

	static Rig.Img petal(int[] c, int seed) {
		return RigWings.quill(7, 9, 0, RigWings.LEAFY, 0.5f, seed, p -> p.tip < 1 || p.tip == 1 && p.side == 0 ? 0 : tone(c, 0.44f + 0.5f * p.f + p.n * 0.1f - (p.side == 0 ? 0.12f : 0) - (p.back == 0 ? 0.14f : 0)));
	}

	static Rig.Img leaf(int[] c, int seed) {
		return RigWings.quill(7, 12, 0, RigWings.LEAFY, 0.5f, seed, p -> tone(c, p.side == 0 ? 0.3f : (p.side < 0 ? 0.5f : 0.72f) + p.n * 0.14f - (Math.floorMod(p.y - Math.abs(p.side), 3) == 0 ? 0.14f : 0)));
	}

	static Rig.Img dot(int c) {
		return new Rig.Img(1, 1).set(0, 0, glow(c));
	}

	static Rig.Img dot2(int c, int shine) {
		return new Rig.Img(2, 2).set(0, 0, glow(shine)).set(1, 0, glow(c)).set(0, 1, glow(c)).set(1, 1, glow(c));
	}

	/** Achtelnote mit rundem Kopf und Faehnchen; pair = zwei verbundene. */
	static Rig.Img note(boolean pair, int main, int light) {
		java.util.Map<Character, Integer> m = pal('a', glow(main), 'b', glow(light), 'c', glow(mix(main, 0xFF000000, 0.25f)));
		return pair ? Rig.Img.of(m, "....baaaaaa", "....aaaaaaa", "....accccca", "....a.....a", "....a.....a", "....a.....a", "....a.....a", ".bbaa..bbaa", "baaaa.baaaa", "aaaac.aaaac", ".ccc...ccc.")
				: Rig.Img.of(m, "...bb....", "...aaa...", "...acaa..", "...a..aa.", "...a...a.", "...a...a.", "...a..c..", ".bbaa....", "baaaa....", "aaaac....", ".ccc.....");
	}
}
