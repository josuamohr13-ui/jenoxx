package dev.jenoxx.client;

import static dev.jenoxx.client.RigWear.*;

import java.util.HashMap;
import java.util.Map;

/** Sachen zu den Emotes im Pixel-Stil (Amboss, Klavier, UFO ...). Jedes Teil liegt so im Raum, wie es das Emote hinstellt: y nach unten. */
final class RigProps {
	private RigProps() {}

	private static final Map<String, Wear> DONE = new HashMap<>();
	private static final int[] BROWN = {0xFF2C1A0E, 0xFF432813, 0xFF5E3A1C, 0xFF7C5028, 0xFF9C6A38, 0xFFBC8A52, 0xFFDAB07C};
	private static final int[] STONE = {0xFF3A3C42, 0xFF4E5158, 0xFF666A72, 0xFF80858E, 0xFF9CA1AA, 0xFFB8BDC5, 0xFFD6DAE0};
	private static final int[] ORANGE = {0xFF6A2A0A, 0xFF96420E, 0xFFC26014, 0xFFE2802A, 0xFFF49C46, 0xFFFFB86C, 0xFFFFD69E};
	private static final int[] MINT = {0xFF12402E, 0xFF1C6A4A, 0xFF2C9A6A, 0xFF4CCB90, 0xFF86EBB6, 0xFFC0FBDA, 0xFFF0FFF8};
	private static final int[] PAPER = {0xFF8A7A5A, 0xFFB0A080, 0xFFD0C2A0, 0xFFE6DABC, 0xFFF2EAD4, 0xFFFAF5E8, 0xFFFFFFFF};

	static Wear get(String id) {
		return DONE.computeIfAbsent(id, k -> {
			Wear w = new Wear();
			build(k, w);
			w.rig.done();
			return w;
		});
	}

	/** Runder Koerper aus gestapelten Scheiben (achteckig). rad = Radius je Scheibe, von oben nach unten. */
	private static void stack(Rig r, Rig.Bone b, float y0, float h, float[] rad, Rig.Paint p) {
		for (int i = 0; i < rad.length; i++) {
			float a = rad[i], c = a * 0.62f, y = y0 + i * h;
			int q = i;
			Rig.Paint k = (s, x, yy, iw, ih) -> p.at(s, x, s == Rig.U || s == Rig.D ? yy : q, iw, rad.length);
			r.box(b, -a, y, -c, a, y + h, c, k);
			r.box(b, -c, y, -a, c, y + h, a, k);
			if (a > 3) {
				float e = a * 0.84f;
				r.box(b, -e, y, -e, e, y + h, e, k);
			}
		}
	}

	private static void legs(Rig r, Rig.Bone b, float x, float z, float y0, float y1, float d, Rig.Paint p) {
		for (int i = 0; i < 4; i++) {
			float a = i % 2 == 0 ? -x : x, c = i < 2 ? -z : z;
			r.box(b, a - d, y0, c - d, a + d, y1, c + d, p);
		}
	}

	/** Bild mit Rand: o = Rand, c = Farbe, h = Glanz oben links. */
	private static Rig.Img sign(int[] c, int edge, String... rows) {
		Rig.Img m = new Rig.Img(rows[0].length() + 2, rows.length + 2);
		for (int y = 0; y < m.h; y++) {
			for (int x = 0; x < m.w; x++) {
				if (on(rows, x - 1, y - 1)) {
					boolean top = !on(rows, x - 1, y - 2), low = !on(rows, x - 1, y);
					m.set(x, y, glow(tone(c, top ? 1 : low ? 0.42f : 0.78f - 0.26f * y / m.h)));
				} else if (on(rows, x - 2, y - 1) || on(rows, x, y - 1) || on(rows, x - 1, y - 2) || on(rows, x - 1, y)) {
					m.set(x, y, edge);
				}
			}
		}
		return m;
	}

	private static boolean on(String[] r, int x, int y) {
		return y >= 0 && y < r.length && x >= 0 && x < r[y].length() && r[y].charAt(x) == 'X';
	}

	private static void middle(Rig r, Rig.Bone b, Rig.Img m, float thick, float cell) {
		r.plate(b, m, m.flipX(), -m.w * cell / 2, -m.h * cell / 2, 0, thick, cell);
	}

	private static void build(String id, Wear w) {
		Rig r = w.rig;
		Rig.Bone b = r.bone(null, 0, 0, 0);
		String[] key = id.split(":");
		switch (key[0]) {
			case "anvil" -> {
				Rig.Paint body = cloth(STEEL, 0.4f, 3), top = (s, x, y, iw, ih) -> tone(STEEL, (s == Rig.U ? rnd(x, y, 9) > 0.86f ? 0.5f : 0.78f : 0.62f) + lit(s, x, y, iw, ih, 5) * 0.7f);
				r.box(b, -6, -2, -5, 6, 0, 5, body);
				r.box(b, -5, -3, -4, 5, -2, 4, cloth(STEEL, 0.5f, 4));
				r.box(b, -3, -6, -2, 3, -3, 2, cloth(STEEL, 0.34f, 6));
				r.box(b, -4, -7, -3, 4, -6, 3, cloth(STEEL, 0.44f, 6));
				r.box(b, -8, -11, -3, 7, -7, 3, top);
				r.box(b, 7, -10.5f, -2, 9, -7.6f, 2, top);
				r.box(b, 9, -10.3f, -1, 11, -8.5f, 1, top);
				r.box(b, -6.8f, -11.05f, -0.8f, -5.2f, -10.95f, 0.8f, (s, x, y, iw, ih) -> BLACK[1]);
			}
			case "fire" -> { // Steine, Scheite, Flammen, Glut; Boden bei y = 0
				for (int i = 0; i < 10; i++) {
					int q = i;
					float h = 2 + (int) (rnd(i, 1, 2) * 3) * 0.5f, d = 1.5f + rnd(i, 2, 2) * 0.5f;
					r.box(r.bone(b, wave(i * 0.628f) * 7.6f, 0, (float) Math.cos(i * 0.628f) * 7.6f, 0, i * 36 + 14 * rnd(i, 3, 3), 0), -d, -h, -d, d, 0, d, cloth(STONE, 0.45f + 0.2f * rnd(q, 5, 1), q));
				}
				r.box(b, -4.5f, -0.5f, -4.5f, 4.5f, 0, 4.5f, (s, x, y, iw, ih) -> rnd(x, y, 3) > 0.62f ? glow(rnd(y, x, 4) > 0.5f ? 0xFFFF7A2A : 0xFFFFC04A) : BLACK[2]);
				for (int i = 0; i < 4; i++) {
					Rig.Bone l = r.bone(r.bone(b, 0, -0.8f, 0, 0, i * 90 + 25, 0), 0, 0, 0, 0, 0, 34);
					r.box(l, -6, -1, -1, 1.6f, 1, 1, (s, x, y, iw, ih) -> s == Rig.W ? (x + y == 1 ? BROWN[5] : BROWN[6]) : x > iw - 3 && (s == Rig.N || s == Rig.S || s == Rig.U) && rnd(x, y, 8) > 0.45f ? glow(0xFFFF8A32) : tone(BROWN, 0.42f + lit(s, x, y, iw, ih, 7) + (y % 2 == 0 ? 0.1f : 0)));
				}
				for (int i = 0; i < 3; i++) { // grosse Flammen ueber Kreuz, kleine aussen herum
					RigFx.fire(w, b, 0, -0.6f, 0, i * 60 + 10, 27, 34, 0.42f, i, 0xFFC02A10, 0xFFE8481A, 0xFFFF8A2A, 0xFFFFC84A, 0xFFFFF4C0);
				}
				for (int i = 0; i < 6; i++) {
					RigFx.fire(w, b, wave(i * 1.047f) * 3.6f, -0.6f, (float) Math.cos(i * 1.047f) * 3.6f, i * 60, 13, 16 + i % 3 * 3, 0.42f, i, 0xFFC02A10, 0xFFE8481A, 0xFFFF8A2A, 0xFFFFC84A);
				}
				for (int i = 0; i < 5; i++) { // Rauch
					int q = i;
					Rig.Bone s = r.bone(b, 0, 0, 0);
					Rig.Img sm = RigFx.puff(15, i, 0xFF2A2A30, 0xFF7A7A84, 0.5f);
					RigFx.cross(w, s, sm, -sm.h * 0.25f, 0.5f);
					w.moves.add(a -> {
						float u = (a.t() * 0.006f + q / 5f) % 1;
						s.y = -12 - 26 * u;
						s.x = 2.5f * wave(u * 5 + q * 2);
						s.z = 2 * wave(u * 4 + q);
						s.scale = (0.5f + 1.1f * u) * Math.min(1, (1 - u) * 3) + 0.01f;
						s.ry = a.t() + q * 50;
					});
				}
				bits(w, 20, 3.5f, 3.5f, -4, -36, 0.4f, 0.014f, 0xFFFFC04A, 0xFFFF7A2A, 0xFFFFF0B0);
			}
			case "jet" -> { // Raketenflamme nach unten
				RigFx.jet(w, b, 0, 0, 0, 15, 30, 0.42f, 0xFFC02A10, 0xFFE8481A, 0xFFFF8A2A, 0xFFFFC84A, 0xFFFFF4C0);
				RigFx.jet(w, b, 0, 0, 0, 7, 14, 0.4f, 0xFF7AD0FF, 0xFFD8F4FF, 0xFFFFFFFF);
			}
			case "puff" -> {
				Rig.Img sm = RigFx.puff(17, Integer.parseInt(key[1]), 0xFF8A8C96, 0xFFF0F1F5, 0.8f);
				RigFx.cross(w, b, sm, -sm.h * 0.2f, 0.4f);
			}
			case "zen" -> RigFx.floor(w, b, RigFx.circle(76, 8, 12, 0xFFBFD4FF, 0xFFFFFFFF, 0xFF8AA8FF), 0.34f);
			case "marsh" -> r.box(b, -1.5f, -1.4f, -1.9f, 1.5f, 1.4f, 1.6f, (s, x, y, iw, ih) -> {
				float k = Integer.parseInt(key[1]) / 5f;
				return tone(k > 0.1f ? ORANGE : PAPER, k > 0.1f ? 1 - 0.8f * k * (0.5f + 0.5f * rnd(x, y, s)) : 0.9f + lit(s, x, y, iw, ih, 1));
			});
			case "hat" -> { // Zylinder mit der Oeffnung nach oben, Mitte am Rand oben
				Rig.Paint f = cloth(BLACK, 0.5f, 2), red = cloth(RED, 0.56f, 3);
				r.box(b, -5, 0, -5, 5, 1, -3, f);
				r.box(b, -5, 0, 3, 5, 1, 5, f);
				r.box(b, -5, 0, -3, -3, 1, 3, f);
				r.box(b, 3, 0, -3, 5, 1, 3, f);
				r.box(b, -4, 1, -4, 4, 7, -3, (s, x, y, iw, ih) -> y < 2 ? red.at(s, x, y, iw, ih) : f.at(s, x, y, iw, ih));
				r.box(b, -4, 1, 3, 4, 7, 4, (s, x, y, iw, ih) -> y < 2 ? red.at(s, x, y, iw, ih) : f.at(s, x, y, iw, ih));
				r.box(b, -4, 1, -3, -3, 7, 3, (s, x, y, iw, ih) -> y < 2 ? red.at(s, x, y, iw, ih) : f.at(s, x, y, iw, ih));
				r.box(b, 3, 1, -3, 4, 7, 3, (s, x, y, iw, ih) -> y < 2 ? red.at(s, x, y, iw, ih) : f.at(s, x, y, iw, ih));
				r.box(b, -3, 2, -3, 3, 7, 3, (s, x, y, iw, ih) -> s == Rig.U ? 0xFF050407 : s == Rig.D ? f.at(s, x, y, iw, ih) : 0);
			}
			case "wand" -> {
				r.box(b, -0.5f, -0.5f, -7, 0.5f, 0.5f, 1.5f, cloth(BLACK, 0.56f, 1));
				r.box(b, -0.6f, -0.6f, -9, 0.6f, 0.6f, -7, (s, x, y, iw, ih) -> glow(0xFFFFF6D8));
				r.box(b, -0.6f, -0.6f, 1.5f, 0.6f, 0.6f, 2.6f, cloth(WHITE, 0.8f, 1));
			}
			case "rabbit" -> {
				Rig.Paint f = cloth(WHITE, 0.82f, 4);
				r.box(b, -2, 0, -1.5f, 2, 6, 1.5f, (s, x, y, iw, ih) -> s == Rig.N && x > 0 && x < 3 ? WHITE[6] : f.at(s, x, y, iw, ih));
				Rig.Bone h = r.bone(b, 0, 0, 0);
				r.box(h, -2.5f, -4, -2.5f, 2.5f, 0, 2, (s, x, y, iw, ih) -> s == Rig.N && y == 1 && (x == 0 || x == iw - 1) ? 0xFF2A1A1E : s == Rig.N && y == 2 && (x == 0 || x == iw - 1) ? PINK[5] : f.at(s, x, y, iw, ih));
				r.box(h, -1, -2, -3.1f, 1, -0.4f, -2.5f, (s, x, y, iw, ih) -> s == Rig.N && y == 0 ? PINK[3] : WHITE[5]);
				r.box(h, -0.5f, -0.5f, -2.9f, 0.5f, 0.5f, -2.4f, (s, x, y, iw, ih) -> WHITE[6]);
				r.box(b, -2.8f, 0.9f, -3, -1.2f, 2.4f, -1, f);
				r.box(b, 1.2f, 0.9f, -3, 2.8f, 2.4f, -1, f);
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone e = r.bone(h, s * 1.3f, -3.9f, 0.3f), e2 = r.bone(e, 0, -3, 0);
					Rig.Paint p = (d, x, y, iw, ih) -> d == Rig.N && x == (iw - 1) / 2 ? PINK[4] : f.at(d, x, y, iw, ih);
					r.box(e, -1, -3, -0.5f, 1, 0.2f, 0.5f, p);
					r.box(e2, -0.8f, -2.6f, -0.45f, 0.8f, 0, 0.45f, p);
					w.moves.add(a -> {
						e.rz = q * (8 + 8 * Math.max(0, wave(a.t() * 0.21f + q)));
						e2.rz = q * 14 * Math.max(0, wave(a.t() * 0.21f - 0.7f + q));
						e.rx = -8 * wave(a.t() * 0.17f + q);
					});
				}
				w.moves.add(a -> h.rx = 5 * wave(a.t() * 0.2f));
			}
			case "hilt" -> {
				r.box(b, -0.8f, -0.8f, -2.4f, 0.8f, 0.8f, 3.4f, 0.8f, (s, x, y, iw, ih) -> x % 3 == 1 && s != Rig.N && s != Rig.S ? BLACK[2] : tone(STEEL, 0.7f + lit(s, x, y, iw, ih, 2)));
				r.box(b, -1.1f, -1.1f, -3.4f, 1.1f, 1.1f, -2.4f, 0.8f, cloth(STEEL, 0.4f, 3));
				r.box(b, -1, -1, 3.4f, 1, 1, 4.2f, 0.8f, cloth(STEEL, 0.44f, 3));
				r.box(b, -0.3f, -1.15f, -1, 0.3f, -0.8f, 0, (s, x, y, iw, ih) -> glow(0xFFFF5A5A));
			}
			case "beam" -> { // Klinge, 1 lang, wird in die Laenge gezogen
				r.box(b, -0.55f, -0.55f, -24, 0.55f, 0.55f, 0, (s, x, y, iw, ih) -> glow(0xFFFFFFFF));
				r.box(b, -1, -1, -24.6f, 1, 1, 0, (s, x, y, iw, ih) -> 0x8C6FC0FF);
				r.box(b, -1.5f, -1.5f, -25.2f, 1.5f, 1.5f, 0, (s, x, y, iw, ih) -> 0x386FB4FF);
			}
			case "ball" -> { // Basketball (Radius 3,5)
				Rig.Paint p = (s, x, y, iw, ih) -> x == iw / 2 || (s == Rig.U || s == Rig.D ? y == ih / 2 : y == ih / 2) ? 0xFF2E1A10 : tone(ORANGE, 0.52f + lit(s, x, y, iw, ih, 4) * 0.9f + ((x + y) % 2 == 0 ? 0.04f : -0.04f));
				r.box(b, -3.5f, -2.5f, -2.5f, 3.5f, 2.5f, 2.5f, p);
				r.box(b, -2.5f, -3.5f, -2.5f, 2.5f, 3.5f, 2.5f, p);
				r.box(b, -2.5f, -2.5f, -3.5f, 2.5f, 2.5f, 3.5f, p);
			}
			case "toy" -> { // Jonglierball in drei Farben
				int[] c = switch (key[1]) {
					case "0" -> RED;
					case "1" -> BLUE;
					default -> YELLOW;
				};
				Rig.Paint p = (s, x, y, iw, ih) -> (s + x + y) % 2 == 0 ? tone(c, 0.6f + lit(s, x, y, iw, ih, 1)) : tone(WHITE, 0.8f + lit(s, x, y, iw, ih, 1));
				r.box(b, -2, -1.4f, -1.4f, 2, 1.4f, 1.4f, p);
				r.box(b, -1.4f, -2, -1.4f, 1.4f, 2, 1.4f, p);
				r.box(b, -1.4f, -1.4f, -2, 1.4f, 1.4f, 2, p);
			}
			case "throne" -> { // Boden bei y = 24 wie der Spieler
				Rig.Paint g = cloth(GOLD, 0.6f, 3), gd = cloth(GOLD, 0.42f, 4), gl = cloth(GOLD, 0.84f, 5), red = (s, x, y, iw, ih) -> tone(RED, 0.5f + lit(s, x, y, iw, ih, 6));
				r.box(b, -12, 22, -14, 12, 24, 8, (s, x, y, iw, ih) -> s == Rig.U && x > iw / 2 - 6 && x < iw / 2 + 5 ? x == iw / 2 - 5 || x == iw / 2 + 4 ? GOLD[4] : tone(RED, 0.44f + (rnd(x, y, 2) - 0.5f) * 0.1f) : s != Rig.U && y == 0 ? GOLD[3] : tone(PURPLE, 0.24f + lit(s, x, y, iw, ih, 2) * 0.7f));
				r.box(b, -5, 22.1f, -14.3f, 5, 24, -14, (s, x, y, iw, ih) -> y == ih - 1 && x % 2 == 0 ? GOLD[5] : RED[3]);
				r.box(b, -8, 15, -8, 8, 22, 4, (s, x, y, iw, ih) -> y == 0 || x % 5 == 2 ? g.at(s, x, y, iw, ih) : gd.at(s, x, y, iw, ih));
				r.box(b, -7, 13.5f, -8.4f, 7, 15, 3, red);
				r.box(b, -8, -9, 3, 8, 22, 6, (s, x, y, iw, ih) -> s == Rig.S && (x + y) % 6 == 0 ? GOLD[5] : g.at(s, x, y, iw, ih));
				r.box(b, -6, -7, 2.4f, 6, 14, 3.2f, (s, x, y, iw, ih) -> s == Rig.N && x % 4 == 2 && y % 5 == 2 ? GOLD[5] : s == Rig.N && ((x + y) % 5 == 0 || (x - y + 60) % 5 == 0) ? RED[2] : red.at(s, x, y, iw, ih));
				for (int s = -1; s <= 1; s += 2) {
					r.box(b, s * 8.5f - 1.5f, 8, -9, s * 8.5f + 1.5f, 10, 4, g);
					r.box(b, s * 8.5f - 1.2f, 10, -8.4f, s * 8.5f + 1.2f, 22, -6, (d, x, y, iw, ih) -> y % 4 == 1 ? GOLD[5] : gd.at(d, x, y, iw, ih));
					r.box(b, s * 8.5f - 2, 7, -10, s * 8.5f + 2, 10.4f, -7.4f, gl); // Loewenkopf
					r.box(b, s * 8.5f - 1, 8.4f, -11, s * 8.5f + 1, 10, -10, gl);
					r.box(b, s * 8.5f - 1.4f, 7.8f, -10.06f, s * 8.5f + 1.4f, 8.5f, -10, (d, x, y, iw, ih) -> d == Rig.N && x != 1 ? RED[5] : 0);
					r.box(b, s * 8 - 1.5f, -12, 2.6f, s * 8 + 1.5f, 22, 6.4f, gd);
					r.box(b, s * 8 - 2, -13, 2.2f, s * 8 + 2, -12, 6.8f, gl);
					r.box(b, s * 8 - 1.3f, -15.6f, 3.1f, s * 8 + 1.3f, -13, 5.7f, (d, x, y, iw, ih) -> x + y == 0 ? GOLD[6] : tone(GOLD, 0.72f + lit(d, x, y, iw, ih, 2)));
				}
				Rig.Img crown = Rig.Img.of(pal('g', GOLD[4], 'h', GOLD[6], 'd', GOLD[2], 'r', glow(0xFFFF4A66), 'b', glow(0xFF6CC8FF)), "......h......", ".....hgd.....", "h....hgd....h", "gh..hgggd..hd", "ggh.hgrgd.hgd", "gggggrrrggggd", "gbgggggggggbd", "ggggdddddgggd", "ddddddddddddd");
				r.plate(b, crown, crown, -6.5f, -18, 4.5f, 2);
			}
			case "pond" -> {
				for (int i = 0; i < 2; i++) {
					Rig.Img m = new Rig.Img(26, 20);
					for (int y = 0; y < 20; y++) {
						for (int x = 0; x < 26; x++) {
							double d = Math.hypot((x - 12.5) / 13, (y - 9.5) / 10) + (rnd(x, y, 1) - 0.5) * 0.06;
							m.set(x, y, d > 1 ? 0 : d > 0.88 ? tone(STRAW, 0.6f + rnd(x, y, 2) * 0.3f) : d > 0.78 ? SKY[4] : (x + y * 3 + i * 7 + (int) (rnd(y, i, 3) * 9)) % 17 == 0 ? SKY[5] : tone(SKY, 0.5f - (float) d * 0.1f + rnd(x / 2, y, 5 + i) * 0.1f));
						}
					}
					Rig.Bone k = r.bone(b, 0, -i * 0.01f, 0, 90, 0, 0);
					int q = i;
					r.plate(k, m, m, -13, -10, 0, 0.3f);
					w.moves.add(a -> k.hidden = (int) (a.t() * 0.07f) % 2 != q);
				}
				Rig.Img pad = Rig.Img.of(pal('a', GREEN[4], 'b', GREEN[5], 'd', GREEN[3]), ".aba.", "abbad", "bba..", "abadd", ".add."), fl = flower(PINK, GOLD[5], 1);
				for (int i = 0; i < 3; i++) {
					r.plate(r.bone(b, i * 7 - 8, -0.35f, i == 1 ? 6 : -4, 90, i * 50, 0), pad, pad, -2.5f, -2.5f, 0, 0.3f);
				}
				r.plate(r.bone(b, -8, -0.9f, -4, 70, 0, 0), fl, fl, -fl.w / 2f, -fl.h / 2f, 0, 0.6f);
				for (int i = 0; i < 5; i++) { // Schilf
					float x = (i < 3 ? 11.6f : -12) + i % 3, z = -3 + i * 2.1f - (i > 2 ? 7 : 0), h = 6 + 3 * rnd(i, 1, 1);
					Rig.Bone k = r.bone(b, x, 0, z);
					int q = i;
					r.box(k, -0.3f, -h, -0.3f, 0.3f, 0, 0.3f, cloth(GREEN, 0.56f, i));
					r.box(k, -0.7f, -h - 2.4f, -0.7f, 0.7f, -h + 0.2f, 0.7f, cloth(BROWN, 0.44f, i));
					w.moves.add(a -> k.rz = 5 * wave(a.t() * 0.06f + q));
				}
			}
			case "bobber" -> {
				r.box(b, -1, -1, -1, 1, 0, 1, cloth(RED, 0.66f, 1));
				r.box(b, -1, 0, -1, 1, 1, 1, cloth(WHITE, 0.9f, 1));
				r.box(b, -0.3f, -2, -0.3f, 0.3f, -1, 0.3f, cloth(WHITE, 0.9f, 1));
			}
			case "fish" -> { // schaut nach -z, Koerper 0..6
				Rig.Paint p = (s, x, y, iw, ih) -> tone(ORANGE, 0.62f + lit(s, x, y, iw, ih, 2));
				r.box(b, -1, -1.6f, 0, 1, 1.6f, 6, (s, x, y, iw, ih) -> {
					int z = s == Rig.W ? x : s == Rig.E ? iw - 1 - x : -1;
					return z == 0 && y == 1 ? BLACK[1] : z == 2 || z == 5 ? WHITE[6] : p.at(s, x, y, iw, ih);
				});
				r.box(b, -0.3f, -3, 2, 0.3f, -1.6f, 5, p);
				Rig.Bone t = r.bone(b, 0, 0, 6);
				Rig.Img m = Rig.Img.of(pal('a', ORANGE[4], 'b', ORANGE[5]), "..a", ".ab", "aab", "aa.", "aab", ".ab", "..a");
				r.plate(r.bone(t, 0, 0, 0, 0, -90, 0), m, m, 0, -3.5f, 0, 0.5f);
				w.moves.add(a -> t.ry = 36 * wave(a.t() * 1.5f));
			}
			case "book" -> {
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone h = r.bone(b, 0, 0, 0, 0, 0, s * -11);
					float a = s < 0 ? -6 : 0, c = s < 0 ? 0 : 6;
					int q = s;
					r.box(h, a, 0.6f, -4, c, 1.2f, 4, (d, x, y, iw, ih) -> (x == (q < 0 ? 0 : iw - 1)) && (y == 0 || y == ih - 1) && (d == Rig.U || d == Rig.D) ? GOLD[5] : tone(RED, 0.4f + lit(d, x, y, iw, ih, 3)));
					r.box(h, s < 0 ? -5.5f : 0, -0.4f, -3.5f, s < 0 ? 0 : 5.5f, 0.6f, 3.5f, 0.5f, (d, x, y, iw, ih) -> d != Rig.U ? PAPER[(x + y) % 2 == 0 ? 3 : 4]
							: q < 0 && y > 1 && y < 7 && x > 1 && x < 9 ? y == 6 ? GREEN[4] : (x - 5) * (x - 5) + (y - 4) * (y - 4) < 4 ? ORANGE[4] : SKY[4]
							: x > 1 && x < iw - 2 && y > 1 && y < ih - 1 && y % 2 == 0 && rnd(x / 2, y, q) > 0.2f ? 0xFF8E8270 : x == (q < 0 ? iw - 1 : 0) ? PAPER[3] : PAPER[5]);
				}
				r.box(b, 1, 0.9f, 3.9f, 2, 1.1f, 6.4f, (d, x, y, iw, ih) -> RED[5]);
			}
			case "page" -> r.box(b, 0, -0.1f, -3.5f, 5.4f, 0.1f, 3.5f, 0.5f, (d, x, y, iw, ih) -> y > 1 && y < ih - 1 && y % 2 == 0 && x > 1 && x < iw - 2 ? 0xFF9A8E7A : PAPER[5]);
			case "six" -> middle(r, b, sign(SKY, 0xFF12224A, "..XXX", ".XX..", "XX...", "XXXX.", "XX.XX", "XX.XX", ".XXX."), 1.6f, 0.95f);
			case "seven" -> middle(r, b, sign(ORANGE, 0xFF4A1408, "XXXXX", "XXXXX", "...XX", "..XX.", "..XX.", ".XX..", ".XX.."), 1.6f, 0.95f);
			case "ufo" -> {
				stack(r, b, -3.4f, 1, new float[]{9, 12, 15, 17.5f, 18, 15}, (s, x, y, iw, ih) -> s == Rig.U || s == Rig.D ? tone(STEEL, 0.72f + ((x / 4 + y / 4) % 2 == 0 ? 0.08f : -0.02f) + (rnd(x, y, 3) - 0.5f) * 0.08f) : y == 4 ? STEEL[2] : tone(STEEL, 0.8f - 0.09f * y + (x % 5 == 0 ? -0.1f : 0)));
				stack(r, b, 2.6f, 1, new float[]{11, 8, 6}, (s, x, y, iw, ih) -> tone(STEEL, 0.36f - 0.06f * y + (rnd(x, y, 3) - 0.5f) * 0.1f));
				stack(r, b, 5.6f, 0.8f, new float[]{4.6f}, (s, x, y, iw, ih) -> glow(s == Rig.D || s == Rig.U ? 0xFFE8FFF2 : 0xFF8AFFC4));
				for (int i = 0; i < 12; i++) {
					int q = i, c = glow(i % 2 == 0 ? 0xFF7DFFC0 : 0xFFFFE27A);
					Rig.Bone k = r.bone(b, 0, 0, 0, 0, i * 30, 0), on = r.bone(k, 0, 0, 0);
					r.box(k, -1, 0.4f, -18.6f, 1, 2.1f, -16, (s, x, y, iw, ih) -> tone(q % 2 == 0 ? MINT : GOLD, 0.24f));
					r.box(on, -1.1f, 0.3f, -18.8f, 1.1f, 2.2f, -16.6f, (s, x, y, iw, ih) -> x + y == 0 ? glow(0xFFFFFFFF) : c);
					w.moves.add(a -> on.hidden = wave(a.t() * 0.35f - q * 1.05f) < 0.1f);
				}
				// Pilot
				Rig.Bone p = r.bone(b, 0, -3.4f, 0);
				Rig.Paint g = cloth(MINT, 0.56f, 2);
				r.box(p, -1.4f, -2, -1, 1.4f, 0, 1, g);
				Rig.Bone h = r.bone(p, 0, -1.8f, 0);
				r.box(h, -2.5f, -4, -2, 2.5f, 0, 2, (s, x, y, iw, ih) -> s == Rig.N && (y == 1 || y == 2) && x != iw / 2 ? y == 1 && x % 3 == 0 ? 0xFFFFFFFF : 0xFF101418 : g.at(s, x, y, iw, ih));
				r.box(h, -0.2f, -5.6f, -0.2f, 0.2f, -4, 0.2f, g);
				r.box(h, -0.6f, -6.6f, -0.6f, 0.6f, -5.5f, 0.6f, (s, x, y, iw, ih) -> glow(0xFFFFE27A));
				w.moves.add(a -> {
					h.rz = 9 * wave(a.t() * 0.12f);
					h.ry = 24 * wave(a.t() * 0.05f);
				});
				Rig.Paint glass = (s, x, y, iw, ih) -> x + y == 2 || x == 1 && y == 2 ? 0xC0FFFFFF : 0x3CA8E4FF;
				r.box(b, -6, -9, -6, 6, -3.4f, 6, glass);
				r.box(b, -4.6f, -11, -4.6f, 4.6f, -9, 4.6f, glass);
			}
			case "board" -> {
				Rig.Img m = new Rig.Img(28, 8);
				for (int y = 0; y < 8; y++) {
					for (int x = 0; x < 28; x++) {
						int e = Math.min(x, 27 - x), k = y == 0 || y == 7 ? 3 : y == 1 || y == 6 ? 1 : 0;
						m.set(x, y, e < k ? 0 : y == 0 || y == 7 || e == k ? glow(x < 14 ? 0xFF59D7FF : 0xFFB06BFF) : x > 5 && x < 10 || x > 17 && x < 22 ? (x + y) % 2 == 0 ? STEEL[3] : STEEL[2] : Math.abs(x - 13.5f) + Math.abs(y - 3.5f) < 3 ? glow(0xFFEFFAFF) : tone(BLACK, 0.5f + rnd(x, y, 2) * 0.16f));
					}
				}
				r.plate(r.bone(b, 0, 0, 0, 90, 0, 0), m, m, -14, -4, 0, 1.6f);
				for (int s = -1; s <= 1; s += 2) {
					int c = glow(s < 0 ? 0xFF59D7FF : 0xFFB06BFF), q = s;
					r.box(b, s * 8 - 2.5f, 0.8f, -2.5f, s * 8 + 2.5f, 2, 2.5f, (d, x, y, iw, ih) -> d == Rig.D && x > 0 && y > 0 && x < iw - 1 && y < ih - 1 ? glow(0xFFFFFFFF) : d == Rig.D ? c : tone(STEEL, 0.4f + lit(d, x, y, iw, ih, 2)));
					for (int k = 0; k < 3; k++) { // Luftkissen
						Rig.Bone f = r.bone(b, s * 8, 2.4f, 0);
						int kk = k;
						Rig.Img ring = Rig.Img.of(pal('a', c), ".aaa.", "a...a", "a...a", "a...a", ".aaa.");
						r.plate(r.bone(f, 0, 0, 0, 90, 0, 0), ring, ring, -2.5f, -2.5f, 0, 0.4f);
						w.moves.add(a -> {
							float u = (a.t() * 0.05f + kk / 3f) % 1;
							f.y = 2.4f + u * 5;
							f.scale = (0.7f + u * 0.9f) * Math.min(1, (1 - u) * 3) + 0.01f;
							f.ry = q * a.t() * 3;
						});
					}
				}
			}
			case "piano" -> piano(w, r, b);
			case "lid" -> {
				for (int i = 0; i < 12; i++) {
					r.box(b, 0, -1, -20 - i * 2, wide(i) + 13, 0, -18 - i * 2, (s, x, y, iw, ih) -> tone(BLACK, (s == Rig.U ? 0.72f : s == Rig.D ? 0.5f : 0.6f) + (x + y * 2) % 9 * 0.012f));
				}
			}
			case "balloon" -> {
				int[][] all = {RED, YELLOW, BLUE, GREEN, PURPLE, PINK, WHITE, SKY, ORANGE};
				int[] c = all[Integer.parseInt(key[1])];
				Rig.Paint p = (s, x, y, iw, ih) -> (s == Rig.N || s == Rig.W) && x == 1 && y == 1 ? WHITE[6] : tone(c, 0.64f + lit(s, x, y, iw, ih, 3) - 0.16f * y / ih);
				r.box(b, -4, -3, -3, 4, 2.6f, 3, p);
				r.box(b, -3, -3, -4, 3, 2.6f, 4, p);
				r.box(b, -3, -4.6f, -3, 3, -3, 3, p);
				r.box(b, -3, 2.6f, -2.4f, 3, 3.8f, 2.4f, p);
				r.box(b, -1.6f, 3.8f, -1.6f, 1.6f, 4.7f, 1.6f, p);
				r.box(b, -0.8f, 4.7f, -0.8f, 0.8f, 5.6f, 0.8f, p);
			}
			case "cup" -> {
				Rig.Paint g = (s, x, y, iw, ih) -> tone(GOLD, 0.66f + lit(s, x, y, iw, ih, 2) + (x == 1 && s != Rig.U ? 0.3f : 0)), d = cloth(GOLD, 0.4f, 3);
				r.box(b, -4, 0.4f, -4, 4, 3.4f, 4, (s, x, y, iw, ih) -> (s == Rig.N || s == Rig.S) && x > 1 && x < iw - 2 && y == 1 ? GOLD[5] : tone(BROWN, 0.24f + lit(s, x, y, iw, ih, 4)));
				r.box(b, -3, -0.6f, -3, 3, 0.4f, 3, g);
				r.box(b, -1.5f, -1.6f, -1.5f, 1.5f, -0.6f, 1.5f, d);
				r.box(b, -1, -4.6f, -1, 1, -1.6f, 1, g);
				r.box(b, -1.6f, -3.6f, -1.6f, 1.6f, -2.6f, 1.6f, g);
				r.box(b, -3, -6.6f, -3, 3, -4.6f, 3, g);
				r.box(b, -5, -13, -4, 5, -6.6f, 4, g);
				r.box(b, -4, -13, -5, 4, -6.6f, 5, g);
				r.box(b, -6, -14, -5, 6, -13, 5, (s, x, y, iw, ih) -> s == Rig.U && x > 1 && y > 1 && x < iw - 2 && y < ih - 2 ? GOLD[1] : GOLD[s == Rig.U ? 6 : 5]);
				Rig.Img h = Rig.Img.of(pal('a', GOLD[4], 'b', GOLD[5], 'c', GOLD[2]), ".bbb.", "ba.ab", "...ab", "...ac", "..aac", "aaac."), st = Rig.Img.of(pal('a', glow(0xFFFFFFFF), 'b', glow(0xFFFFF0B8)), "..a..", ".aaa.", "aaaab", ".aab.", ".b.b.");
				r.plate(b, h, h, 4.6f, -12.6f, 0, 1.4f);
				r.plate(b, h.flipX(), h.flipX(), -9.6f, -12.6f, 0, 1.4f);
				r.plate(b, st, st, -2.5f, -12, -5.2f, 0.4f);
				r.plate(b, st, st, -2.5f, -12, 5.2f, 0.4f);
			}
			case "easel" -> {
				Rig.Paint wood = (s, x, y, iw, ih) -> tone(BROWN, 0.62f + lit(s, x, y, iw, ih, 2) + (rnd(x, y / 3, 5) - 0.5f) * 0.16f), dark = cloth(BROWN, 0.42f, 3);
				r.box(b, -8.7f, -30, -1.6f, -7.3f, 0, -0.5f, wood);
				r.box(b, 7.3f, -30, -1.6f, 8.7f, 0, -0.5f, wood);
				r.box(b, -0.7f, -33, -1.9f, 0.7f, -7, -0.8f, dark);
				r.box(b, -10, -10.4f, -1.4f, 10, -9.2f, 1.7f, wood);
				r.box(b, -10.4f, -25.8f, -0.5f, 10.4f, -10.4f, 0.4f, (s, x, y, iw, ih) -> x == 0 || y == 0 || x == iw - 1 || y == ih - 1 ? PAPER[3] : rnd(x, y, 1) > 0.8f ? PAPER[4] : PAPER[5]);
				r.box(r.bone(b, 0, -30, -1.5f, -24, 0, 0), -0.7f, 0, -0.6f, 0.7f, 32, 0.6f, dark);
			}
			case "palette" -> {
				Rig.Img m = Rig.Img.of(pal('a', BROWN[5], 'b', BROWN[6], 'c', BROWN[4], '1', 0xFF1B2352, '2', 0xFF7A3F8E, '3', 0xFFE0705E, '4', 0xFFFFF0B8, '5', 0xFF3B7A4E, '6', 0xFFF2F5FA), "..bbbbb...", ".b11b22bb.", "bb11b22b3b", "b66bbbbb3b", "b66b...b4a", "bbbb..bb4a", ".bb55bbaa.", "..a55aac..");
				r.plate(r.bone(b, 0, 0, 0, 90, 0, 0), m, m, -5, -4, 0, 0.9f);
			}
			case "brush" -> {
				r.box(b, -0.4f, -0.4f, -4.6f, 0.4f, 0.4f, 2, cloth(BROWN, 0.8f, 1));
				r.box(b, -0.5f, -0.5f, -5.6f, 0.5f, 0.5f, -4.6f, cloth(STEEL, 0.8f, 1));
			}
			case "axe" -> { // E-Gitarre, Saiten nach vorn (-z), Hals nach +x
				Map<Character, Integer> m = pal('a', RED[3], 'b', RED[4], 'c', RED[5], 'd', RED[2], 'w', WHITE[6], 'v', WHITE[4], 'k', BLACK[2], 'g', GOLD[5], 's', STEEL[5]);
				Rig.Img f = Rig.Img.of(m, "..ccc....cc.", ".cbbbbccbbb.", "cbwwwwwwbb..", "bbwwkwkwwb..", "bswwkwkwwwa.", "bswwkwkwwwa.", "bbwwkwkwwb..", "abwwwwwwbb..", "abbgbgbbbbb.", ".abbbbaabbb.", "..ddd....dd.");
				Rig.Img back = new Rig.Img(f.w, f.h);
				for (int y = 0; y < f.h; y++) {
					for (int x = 0; x < f.w; x++) {
						back.set(x, y, f.on(x, y) ? tone(RED, 0.42f + rnd(x, y, 1) * 0.1f) : 0);
					}
				}
				r.plate(b, back, f, -6.5f, -4.8f, 0, 1.6f, 0.85f);
				r.box(b, 2.2f, -0.9f, -1.3f, 14, 0.7f, 0, (s, x, y, iw, ih) -> s == Rig.N && x % 3 == 1 ? STEEL[5] : tone(BROWN, 0.3f + lit(s, x, y, iw, ih, 2)));
				Rig.Img h = Rig.Img.of(m, "s.s.s.", "bbbbbb", "bbwwbb", "aaaaa.");
				r.plate(b, h, h, 14, -2, -0.5f, 1.1f);
				for (int i = 0; i < 4; i++) {
					r.box(b, -5, -0.75f + i * 0.4f, -1.55f, 14.4f, -0.62f + i * 0.4f, -1.4f, (s, x, y, iw, ih) -> glow(0xFFF6F8FF));
				}
			}
			case "deck" -> { // Tischplatte oben bei y = 0
				Rig.Paint p = cloth(BLACK, 0.44f, 2);
				r.box(b, -10, 0, -4, 10, 2, 4, (s, x, y, iw, ih) -> s == Rig.U && y == ih - 1 && x % 2 == 0 ? glow(x % 4 == 0 ? 0xFF59D7FF : 0xFFFF5FB0) : p.at(s, x, y, iw, ih));
				r.box(b, -9, 2, -3, 9, 13.4f, 3, (s, x, y, iw, ih) -> s == Rig.N && (x == 0 || x == iw - 1 || y == ih - 1) ? STEEL[2] : p.at(s, x, y, iw, ih));
				for (int i = 0; i < 9; i++) { // Pegel
					for (int k = 0; k < 7; k++) {
						int q = i, kk = k, c = glow(k < 3 ? 0xFF4AF08A : k < 5 ? 0xFFFFE04A : 0xFFFF4A6A);
						Rig.Bone e = r.bone(b, -6.8f + i * 1.7f, 12 - k * 1.3f, -3.1f);
						r.box(e, -0.6f, -1, -0.2f, 0.6f, 0, 0.2f, (s, x, y, iw, ih) -> c);
						w.moves.add(a -> e.hidden = kk > 0.5f + 6 * Math.abs(wave(a.t() * (0.31f + q * 0.037f) + q * 1.9f)));
					}
				}
				Rig.Img disc = new Rig.Img(13, 13);
				for (int y = 0; y < 13; y++) {
					for (int x = 0; x < 13; x++) {
						float d = (float) Math.hypot(x - 6, y - 6);
						disc.set(x, y, d > 6.4f ? 0 : d < 0.6f ? WHITE[6] : d < 2.5f ? glow(x > 6 ? 0xFFFF5FB0 : 0xFFFF8AC8) : Math.abs(x - y) < 2 ? BLACK[5] : (int) d % 2 == 0 ? BLACK[1] : BLACK[2]);
					}
				}
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone k = r.bone(b, s * 5.8f, -0.4f, 0), e = r.bone(k, 0, 0, 0, 90, 0, 0);
					int q = s;
					r.plate(e, disc, disc, -3.25f, -3.25f, 0, 0.5f, 0.5f);
					r.box(b, s * 5.8f + 2.6f, -1.4f, -3.4f, s * 5.8f + 3.4f, 0, -2.6f, cloth(STEEL, 0.7f, 1));
					r.box(r.bone(b, s * 5.8f + 3, -1.2f, -3, 0, 26, 0), -0.25f, -0.2f, 0, 0.25f, 0.2f, 4, cloth(STEEL, 0.8f, 1));
					w.moves.add(a -> k.ry = q < 0 ? a.t() * 11 : 90 * wave(a.t() * 0.4f));
				}
				for (int i = 0; i < 3; i++) {
					int q = i;
					Rig.Bone k = r.bone(b, -1.2f + i * 1.2f, 0, 0);
					r.box(b, -1.35f + i * 1.2f, -0.06f, -2.4f, -1.05f + i * 1.2f, 0.05f, 2.4f, (s, x, y, iw, ih) -> BLACK[0]);
					r.box(k, -0.4f, -0.7f, -0.5f, 0.4f, 0, 0.5f, cloth(WHITE, 0.9f, 1));
					w.moves.add(a -> k.z = 1.6f * wave(a.t() * 0.11f + q * 2));
				}
			}
			case "mirror" -> { // Discokugel
				int[] l = {0xFFFFFFFF, 0xFFD8E4FF, 0xFFFFD6F0, 0xFFC8F4FF, 0xFF8A93A8, 0xFF6F7788, 0xFFAAB4C8};
				for (int f = 0; f < 2; f++) {
					int q = f;
					Rig.Bone k = r.bone(b, 0, 0, 0);
					Rig.Paint p = (s, x, y, iw, ih) -> {
						int c = l[(int) (rnd(x + s * 9, y, 3 + q) * 6.99f)];
						return c == 0xFFFFFFFF ? glow(c) : c;
					};
					r.box(k, -4, -2.8f, -2.8f, 4, 2.8f, 2.8f, p);
					r.box(k, -2.8f, -4, -2.8f, 2.8f, 4, 2.8f, p);
					r.box(k, -2.8f, -2.8f, -4, 2.8f, 2.8f, 4, p);
					w.moves.add(a -> {
						k.hidden = (int) (a.t() * 0.22f) % 2 != q;
						k.ry = a.t() * 2.4f;
					});
				}
				r.box(b, -0.9f, -5, -0.9f, 0.9f, -4, 0.9f, cloth(STEEL, 0.5f, 1));
				r.box(b, -0.15f, -11, -0.15f, 0.15f, -5, 0.15f, cloth(STEEL, 0.8f, 1));
			}
			case "bench" -> bench(w, r, b, key[1].equals("small"));
			case "cane" -> { // Zuckerstange: Stab nach oben, Haken nach vorn
				Rig.Paint p = (s, x, y, iw, ih) -> ((x + (s == Rig.N || s == Rig.S ? 0 : 1) + y) / 2) % 2 == 0 ? tone(RED, 0.62f + lit(s, x, y, iw, ih, 1)) : tone(WHITE, 0.84f + lit(s, x, y, iw, ih, 1));
				r.box(b, -1, -8, -1, 1, 5, 1, p);
				r.box(b, -1, -10, -2, 1, -8, 0.6f, p);
				r.box(b, -1, -11, -5, 1, -9, -1, p);
				r.box(b, -1, -10, -6.6f, 1, -7, -4.6f, p);
				r.box(b, -1.3f, -6, -1.3f, 1.3f, -5, 1.3f, cloth(GREEN, 0.6f, 2));
				Rig.Img bow = Rig.Img.of(pal('a', GREEN[4], 'b', GREEN[5], 'g', GOLD[5]), "bb...bb", "babgbab", "ba.g.ab", ".b...b.");
				r.plate(b, bow, bow, -3.5f, -7.4f, -1.7f, 0.7f);
			}
			case "baton" -> {
				r.box(b, -0.3f, -0.3f, -5, 0.3f, 0.3f, 0.6f, cloth(WHITE, 0.94f, 1));
				r.box(b, -0.7f, -0.7f, -0.3f, 0.7f, 0.7f, 1.5f, cloth(BROWN, 0.3f, 1));
			}
			case "heart" -> middle(r, b, Rig.Img.of(pal('a', glow(0xFFC01E48), 'b', glow(0xFFFF4A70), 'h', glow(0xFFFFD0DA), 'k', 0xFF5A0A20), "..kkk.kkk..", ".kbbbkbbbk.", "kbhhbbbbbak", "kbhbbbbbbak", "kbbbbbbbbak", ".kbbbbbbak.", "..kbbbbak..", "...kbbak...", "....kak....", ".....k....."), 1.6f, 0.62f);
			case "zed" -> middle(r, b, sign(SKY, 0xFF2F6FB8, "XXXXX", "XXXXX", "...XX", "..XX.", ".XX..", "XXXXX", "XXXXX"), 1.3f, 0.6f);
			case "note" -> {
				int[] c = switch (key[2]) {
					case "0" -> WHITE;
					case "1" -> SKY;
					case "2" -> PINK;
					default -> YELLOW;
				};
				middle(r, b, key[1].equals("0") ? sign(c, 0xFF3D4468, "..XX..", "..XXX.", "..X.XX", "..X..X", "..X...", "XXX...", "XXX...", "XX....") : sign(c, 0xFF3D4468, ".XXXXXX", ".XXXXXX", ".X....X", ".X....X", ".X....X", "XX...XX", "XX...XX"), 1.3f, 0.55f);
			}
			default -> { }
		}
	}

	/** Breite des Fluegels auf Streifen i von 12: links gerade, rechts geschwungen. */
	private static int wide(int i) {
		return new int[]{13, 13, 12, 10, 8, 5, 3, 1, 0, 0, -1, -4}[i];
	}

	private static void piano(Wear w, Rig r, Rig.Bone b) { // Boden bei y = 0
		Rig.Paint blk = (s, x, y, iw, ih) -> tone(BLACK, 0.46f + lit(s, x, y, iw, ih, 2) * 0.8f + (s != Rig.U && s != Rig.D && y == 0 ? 0.16f : 0)), gold = cloth(GOLD, 0.7f, 3);
		r.box(b, -5.5f, -11.6f, -3.4f, 5.5f, -9.4f, 4.6f, (s, x, y, iw, ih) -> s == Rig.U && x % 3 == 1 && y % 3 == 1 ? GOLD[4] : tone(RED, 0.42f + lit(s, x, y, iw, ih, 5)));
		r.box(b, -5.2f, -9.4f, -3, 5.2f, -8.6f, 4.2f, blk);
		for (int i = 0; i < 4; i++) {
			float x = i % 2 == 0 ? -4.6f : 3.6f, z = i < 2 ? -2.6f : 2.8f;
			r.box(b, x, -8.6f, z, x + 1, 0, z + 1, (s, xx, y, iw, ih) -> y == ih - 1 ? GOLD[4] : blk.at(s, xx, y, iw, ih));
		}
		r.box(b, -13, -14.6f, -16.4f, 13, -12.6f, -10.2f, blk);
		r.box(b, -13, -17.4f, -16.8f, -11.4f, -12.6f, -10, blk);
		r.box(b, 11.4f, -17.4f, -16.8f, 13, -12.6f, -10, blk);
		for (int i = 0; i < 19; i++) {
			int q = i;
			float x = -11.3f + i * 1.193f;
			Rig.Bone k = r.bone(b, x, -14.6f, -15.8f);
			r.box(k, 0, -0.7f, 0, 1.1f, 0.2f, 5.4f, (s, xx, y, iw, ih) -> s == Rig.S || y == ih - 1 ? WHITE[4] : WHITE[6]);
			w.moves.add(a -> {
				float t = a.t();
				boolean down = q == 13 + Math.round(-2.6f * wave(t * 0.11f)) && wave(t * 0.75f) < 0 || q == 5 + Math.round(-2.4f * wave(t * 0.083f + 1)) && wave(t * 0.5f + 1.4f) < 0;
				k.rx = down ? -5 : 0;
			});
			if (i % 7 != 2 && i % 7 != 6 && i < 18) {
				r.box(b, x + 0.8f, -15.9f, -15.8f, x + 1.5f, -14.8f, -12.4f, (s, xx, y, iw, ih) -> s == Rig.U ? BLACK[4] : BLACK[1]);
			}
		}
		r.box(b, -13, -19.4f, -18, 13, -12.6f, -16.4f, (s, x, y, iw, ih) -> s == Rig.S && y == 2 && x > iw / 2 - 5 && x < iw / 2 + 4 ? GOLD[5] : blk.at(s, x, y, iw, ih));
		r.box(b, -5.5f, -24, -18.4f, 5.5f, -18.2f, -17.8f, blk);
		r.box(b, -4.5f, -23.6f, -17.8f, 4.5f, -18.4f, -17.5f, 0.5f, (s, x, y, iw, ih) -> x == iw / 2 ? PAPER[2] : y > 1 && y < ih - 1 && y % 2 == 0 && x > 1 && x < iw - 2 ? rnd(x, y, 3) > 0.7f ? 0xFF2A2C34 : 0xFF9A9CA4 : PAPER[5]);
		for (int i = 0; i < 12; i++) {
			int q = i, x1 = wide(i), n = i == 11 ? x1 : Math.min(x1, wide(i + 1));
			float z = -18 - i * 2;
			r.box(b, -13, -18.6f, z - 2, x1, -12.8f, z, (s, x, y, iw, ih) -> {
				if (s == Rig.U) {
					boolean edge = x == 0 || x >= n + 12 || q == 11 && y == 0;
					return edge ? GOLD[4] : x % 3 == 1 ? GOLD[6] : tone(BROWN, 0.62f + (rnd(x, y + q * 2, 3) - 0.5f) * 0.14f);
				}
				return blk.at(s, x, y, iw, ih);
			});
		}
		for (float[] l : new float[][]{{-10.7f, -14.7f}, {10.7f, -14.7f}, {-7.1f, -38}}) {
			r.box(b, l[0] - 1.2f, -12.8f, l[1] - 1.2f, l[0] + 1.2f, -10, l[1] + 1.2f, blk);
			r.box(b, l[0] - 0.8f, -10, l[1] - 0.8f, l[0] + 0.8f, -1, l[1] + 0.8f, blk);
			r.box(b, l[0] - 0.9f, -1, l[1] - 0.9f, l[0] + 0.9f, 0, l[1] + 0.9f, gold);
		}
		r.box(b, -1.6f, -12.8f, -19, 1.6f, -1.4f, -18.2f, blk);
		for (int i = -1; i <= 1; i++) {
			r.box(b, i * 1.1f - 0.4f, -1.2f, -18.2f, i * 1.1f + 0.4f, -0.7f, -15.6f, gold);
		}
	}

	private static void bench(Wear w, Rig r, Rig.Bone b, boolean small) { // Boden bei y = 24
		float half = small ? 9.5f : 13 * 2.5f + 1;
		Rig.Paint iron = cloth(BLACK, 0.5f, 3), ironL = cloth(STEEL, 0.34f, 4);
		for (int i = 0; i < 8; i++) {
			int q = i;
			Rig.Paint wood = (s, x, y, iw, ih) -> tone(BROWN, 0.6f + 0.06f * (q % 3) + lit(s, x % 16, y, 16, ih, q) + (rnd(x / 5, y, q) - 0.5f) * 0.16f - (rnd(x, y, q + 9) > 0.965f ? 0.3f : 0));
			if (i < 4) {
				r.box(b, -half, 16.6f, -8.8f + i * 3, half, 17.7f, -6.2f + i * 3, wood);
			} else {
				r.box(r.bone(b, 0, 6.2f + (i - 4) * 2.6f, 3.6f - (i - 4) * 0.3f, -6, 0, 0), -half, 0, 0, half, 2.1f, 1, wood);
			}
		}
		int frames = small ? 2 : 4;
		for (int i = 0; i < frames; i++) {
			float x = -half + 1.6f + i * (2 * half - 3.2f) / (frames - 1);
			r.box(b, x - 0.7f, 17.6f, -7.7f, x + 0.7f, 24, -6.3f, iron);
			r.box(b, x - 0.7f, 17.6f, 1.7f, x + 0.7f, 24, 3.1f, iron);
			r.box(b, x - 1.1f, 23, -8.6f, x + 1.1f, 24, -5.6f, ironL);
			r.box(b, x - 1.1f, 23, 1, x + 1.1f, 24, 4, ironL);
			r.box(b, x - 0.6f, 17.6f, -8.4f, x + 0.6f, 18.6f, 3.4f, iron);
			r.box(b, x - 0.6f, 5.4f, 4, x + 0.6f, 18, 5, iron);
			if (i == 0 || i == frames - 1) {
				r.box(b, x - 1, 11.4f, -8, x + 1, 12.6f, 4.6f, cloth(BROWN, 0.5f, 2));
				Rig.Img curl = Rig.Img.of(pal('a', BLACK[4], 'b', BLACK[3]), "aaaa.", "a..ba", "ab..b", ".bb.b", "...ab");
				r.plate(r.bone(b, x, 12.6f, -7.4f, 0, 90, 0), curl, curl, -4.6f, 0, 0, 1);
			}
		}
		if (small) {
			return;
		}
		float lx = half + 7;
		Rig.Bone l = r.bone(b, lx, 24, 2.8f);
		r.box(l, -2, -1.6f, -2, 2, 0, 2, ironL);
		r.box(l, -1.3f, -3, -1.3f, 1.3f, -1.6f, 1.3f, iron);
		r.box(l, -0.7f, -34, -0.7f, 0.7f, -3, 0.7f, (s, x, y, iw, ih) -> y % 9 == 4 ? STEEL[3] : iron.at(s, x, y, iw, ih));
		r.box(l, -2.4f, -35, -2.4f, 2.4f, -34, 2.4f, ironL);
		r.box(l, -3, -42.4f, -3, 3, -41.2f, 3, ironL);
		r.box(l, -2, -43.6f, -2, 2, -42.4f, 2, iron);
		r.box(l, -0.6f, -45, -0.6f, 0.6f, -43.6f, 0.6f, ironL);
		for (int i = 0; i < 2; i++) {
			int q = i;
			Rig.Bone k = r.bone(l, 0, 0, 0);
			r.box(k, -2, -41.2f, -2, 2, -35, 2, (s, x, y, iw, ih) -> x == 0 && s != Rig.U ? BLACK[3] : glow(y > 3 ? 0xFFFFC04A : rnd(x, y, s + q) > 0.5f ? 0xFFFFF0C0 : 0xFFFFDC84));
			w.moves.add(a -> k.hidden = (wave(a.t() * 0.9f) + wave(a.t() * 2.3f) > 0.9f) == (q == 0));
		}
	}
}
