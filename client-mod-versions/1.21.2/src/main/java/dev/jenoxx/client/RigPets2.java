package dev.jenoxx.client;

import static dev.jenoxx.client.RigPets.*;

import java.util.Map;

/** Zweiter Teil der Haustiere: alles, was huepft, schwebt und summt. */
final class RigPets2 {
	private RigPets2() {}

	/** Durchscheinend: fester Anteil Deckkraft. */
	private static Rig.Paint see(Rig.Paint c, int alpha) {
		return (s, x, y, w, h) -> {
			int v = c.at(s, x, y, w, h);
			return v == 0 ? 0 : v & 0xFFFFFF | alpha << 24;
		};
	}

	/** Runde Scheibe aus Vierecken: n Stuecke, innen ri, aussen ra. */
	private static void disc(Pet p, Rig.Bone b, int n, float ri, float ra, float y0, float y1, Rig.Paint c) {
		float w = (float) Math.tan(Math.PI / n) * ra;
		for (int i = 0; i < n; i++) {
			int q = i;
			p.rig.box(p.rig.bone(b, 0, 0, 0, 0, i * 360f / n, 0), -w, y0, -ra, w, y1, -ri, (s, x, y, iw, ih) -> s == Rig.S ? 0 : c.at(s, x + q * 3, y, iw, ih));
		}
	}

	static boolean build(String id, Pet p) {
		Rig r = p.rig;
		Rig.Bone o = p.root;
		switch (id) {
			case "axolotl" -> {
				size(p, 0.6f);
				Rig.Bone body = r.bone(o, 0, 0, 0);
				Rig.Paint skin = fur(PINK, 0.66f, 1);
				r.box(body, -2, -3.4f, -3.5f, 2, 0, 3.5f, RigPets.belly(skin, fur(PINK, 0.9f, 2), 2));
				r.box(body, -0.4f, -4.4f, -2, 0.4f, -3.4f, 3.5f, fur(PINK, 0.5f, 3));
				Rig.Bone head = r.bone(body, 0, -1.6f, -3);
				Map<Character, Integer> m = pal('k', INK, 's', SHINE, 'm', PINK[1], 'b', PINK[3]);
				r.box(head, -3.5f, -2.8f, -4, 3.5f, 1.6f, 0.6f, art(skin, Rig.N, m, ".......", "s.....s".replace("s.....s", "ks...sk"), "b.mmm.b", "......."));
				lids(p, head, -4, 1.5f, -2, 3.5f, -0.6f, PINK[4], 1);
				Rig.Img gill = Rig.Img.of(pal('a', RED[3], 'b', RED[4], 'c', PINK[3]), ".b.b", "caba", "ccab", "caba", ".b.b");
				for (int i = 0; i < 6; i++) {
					int s = i % 2 == 0 ? -1 : 1, q = i / 2;
					Rig.Img g = Rig.Img.of(pal('a', RED[3], 'b', RED[5], 'c', PINK[2]), "..b.b", "cacab", ".b.b.");
					Rig.Bone b = r.bone(head, s * 3.2f, -2.2f + q * 1.5f, 0);
					r.plate(b, s > 0 ? g : g.flipX(), null, s > 0 ? 0 : -5, -1.5f, 0, 0.5f, 1);
					p.moves.add(a -> {
						b.rz = s * (-34 + q * 30 + 9 * wave(a.t() * 0.13f + q * 0.9f));
						b.ry = s * (-18 + 10 * wave(a.t() * 0.11f + q));
					});
				}
				legs(p, body, 1.9f, -2.4f, 2.4f, 1, 1.2f, 40, fur(PINK, 0.52f, 4));
				Rig.Bone[] tail = chain(p, body, 4, 0, -1.9f, 3.2f, 0, 0, 2);
				for (int i = 0; i < 4; i++) {
					int q = i;
					float h = 1.2f - i * 0.25f;
					r.box(tail[i], -h * 0.7f, -h, -0.2f, h * 0.7f, h, 2.2f, fur(PINK, 0.62f, 5 + i));
					r.box(tail[i], -0.2f, -h - 1.2f + i * 0.1f, -0.1f, 0.2f, h + 0.7f, 2.1f, fur(PINK, 0.46f, 5 + i));
					p.moves.add(a -> tail[q].ry = 15 * wave(a.t() * 0.13f - q * 0.8f) + a.tz() * 0.2f);
				}
				p.moves.add(a -> {
					body.ry = 3 * wave(a.t() * 0.13f + 1);
					head.ry = 14 * wave(a.t() * 0.027f);
					head.rx = 4 * wave(a.t() * 0.08f);
					head.rz = 7 * wave(a.t() * 0.034f);
				});
			}
			case "forest_frog" -> {
				size(p, 0.62f);
				Rig.Bone body = r.bone(o, 0, -0.9f, 0);
				Rig.Paint skin = (s, x, y, w, h) -> tone(LEAF, 0.55f + RigWear.lit(s, x, y, w, h, 1) + (rnd(x / 2, y / 2, 4 + s) > 0.78f ? -0.2f : 0));
				r.box(body, -3, -3.4f, -2.5f, 3, 0.4f, 3.5f, RigPets.belly(skin, fur(CREAM, 0.72f, 2), 2));
				Rig.Bone head = r.bone(body, 0, -2.6f, -1.6f);
				r.box(head, -3, -1.8f, -2.5f, 3, 1.2f, 1.6f, art(skin, Rig.N, pal('m', LEAF[0], 'p', PINK[3]), "......", "p....p", "mmmmmm"));
				Rig.Bone sack = r.bone(head, 0, 1.3f, -1.6f);
				r.box(sack, -1.6f, -0.3f, -1, 1.6f, 1.3f, 1, fur(CREAM, 0.84f, 3));
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					r.box(head, s * 2 - 1.1f, -3.6f, -2, s * 2 + 1.1f, -1.5f, 0.2f, art(skin, Rig.N, pal('k', INK, 'y', glow(0xFFFFE070)), "yk", "kk"));
					Rig.Bone lid = r.bone(head, 0, 0, 0);
					r.box(lid, s * 2 - 1.15f, -3.65f, -2.07f, s * 2 + 1.15f, -1.45f, -1.6f, fur(LEAF, 0.5f, 5));
					p.moves.add(a -> lid.hidden = (a.t() + 30) % 92 >= 5);
					Rig.Bone thigh = r.bone(body, s * 2.9f, -1, 2), foot = r.bone(thigh, s * 0.3f, 1.4f, 0.4f);
					r.box(thigh, -1, -1.2f, -2.6f, 1, 1.4f, 1.6f, skin);
					r.box(foot, -1.1f, -0.2f, -3.4f, 1.1f, 0.5f, 0.4f, fur(LEAF, 0.68f, 6));
					Rig.Bone arm = r.bone(body, s * 2.3f, -0.6f, -2);
					r.box(arm, -0.6f, 0, -0.7f, 0.6f, 1.5f, 0.7f, fur(LEAF, 0.5f, 7));
					p.moves.add(a -> {
						float hop = Math.max(0, wave(a.step())) * a.move();
						thigh.rx = 46 * hop;
						foot.rx = 24 * hop;
						arm.rx = -40 * hop;
					});
				}
				// Blatt als Schirm
				Rig.Bone stem = r.bone(body, 1.2f, -2.6f, 1.6f);
				r.box(stem, -0.3f, -8, -0.3f, 0.3f, 0, 0.3f, fur(GREEN, 0.5f, 8));
				Rig.Bone top = r.bone(stem, -0.6f, -8, -0.8f);
				r.box(top, -4, -0.7f, -3.5f, 4, 0, 3.5f, (s, x, y, w, h) -> {
					if (s < 4) {
						return LEAF[1];
					}
					float cx = Math.abs(x - 3.5f), cy = Math.abs(y - 3);
					return cx + cy > 5.4f || y == 0 && cx < 1 ? 0 : cx < 0.6f || Math.abs(cx - cy) < 0.6f ? LEAF[5] : tone(GREEN, s == Rig.D ? 0.34f : 0.56f + (rnd(x, y, 9) - 0.5f) * 0.2f);
				});
				p.moves.add(a -> {
					float croak = ease(wave(a.t() * 0.045f) * 5 - 3.4f);
					body.y = -0.9f - 1.6f * Math.max(0, wave(a.step())) * a.move();
					sack.scale = 0.4f + croak * (1 + 0.25f * wave(a.t() * 0.9f));
					head.rx = -5 * croak;
					stem.rz = 5 * wave(a.t() * 0.06f) + a.tz() * 0.3f;
					stem.rx = -7 + a.tx() * 0.3f;
					top.rx = 6 * wave(a.t() * 0.07f) + 5;
				});
			}
			case "bee" -> {
				size(p, 0.6f);
				Rig.Bone body = r.bone(o, 0, -3, 0);
				r.box(body, -2.5f, -5, -3.5f, 2.5f, 0, 3.5f, art((s, x, y, w, h) -> {
					int along = s == Rig.W ? x : s == Rig.E ? w - 1 - x : s == Rig.U ? y : s == Rig.D ? h - 1 - y : s == Rig.N ? 0 : 6;
					return along == 2 || along == 3 || along == 6 ? tone(BLACK, 0.5f + RigWear.lit(s, x, y, w, h, 1)) : tone(YELLOW, 0.58f + RigWear.lit(s, x, y, w, h, 2));
				}, Rig.N, pal('k', INK, 'e', glow(0xFF7FF0FF), 'f', glow(0xFFE0FDFF), 'd', STEEL[2], 'g', STEEL[3]), ".ddd.", "fkdkf", "ekgke", "ddgdd", ".ddd."));
				r.box(body, -0.5f, -3, 3.5f, 0.5f, -2, 5, fur(STEEL, 0.7f, 3));
				r.box(body, -0.25f, -2.75f, 5, 0.25f, -2.25f, 6, (s, x, y, w, h) -> glow(0xFFFF5A3A));
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone[] an = chain(p, body, 2, s * 1.2f, -4.8f, -3, 0, -1.6f, 0);
					r.box(an[0], -0.25f, -1.7f, -0.25f, 0.25f, 0, 0.25f, fur(STEEL, 0.4f, 4));
					r.box(an[1], -0.5f, -1, -0.5f, 0.5f, 0, 0.5f, (d, x, y, w, h) -> glow(0xFF7FF0FF));
					Rig.Img wi = Rig.Img.of(pal('a', 0xB0E6FAFF, 'b', 0xC8BFEFFF, 'e', glow(0xFF9AF0FF)), ".eeee", "eabab", "ababa", "babae", ".eee.");
					Rig.Bone wing = r.bone(body, s * 1, -5, -0.4f), flat = r.bone(wing, 0, 0, 0, 90, 0, 0);
					r.plate(flat, s > 0 ? wi : wi.flipX(), null, s > 0 ? 0 : -5, -1.5f, 0, 0.2f, 1);
					for (int i = 0; i < 3; i++) {
						r.box(r.bone(body, s * 1.4f, 0, -2 + i * 1.8f, 12, 0, -s * 8), -0.3f, 0, -0.3f, 0.3f, 1.4f, 0.3f, fur(STEEL, 0.4f, 5));
					}
					p.moves.add(a -> {
						an[0].rx = 24 + 7 * wave(a.t() * 0.2f + q);
						an[1].rx = 18 + a.tx() * 0.3f;
						wing.rz = q * (-26 + 34 * wave(a.t() * 2.1f));
						wing.ry = q * -14;
					});
				}
				p.moves.add(a -> {
					body.x = 1.1f * wave(a.t() * 0.13f);
					body.y = -3 + 0.8f * wave(a.t() * 0.21f);
					body.rx = 5 * wave(a.t() * 0.09f);
					body.rz = -6 * wave(a.t() * 0.13f + 1.5f);
				});
			}
			case "morpho", "sun_moth" -> {
				boolean moth = id.equals("sun_moth");
				size(p, moth ? 0.6f : 0.62f);
				Rig.Bone body = r.bone(o, 0, -4, 0);
				int[] c = moth ? CREAM : BLACK;
				if (moth) {
					r.box(body, -2, -4, -3, 2, 0, 1, art(fur(CREAM, 0.74f, 1), Rig.N, pal('k', INK, 's', SHINE, 'p', PINK[4]), "....", "s..s", "k..k", "p..p"));
					r.box(body, -2.6f, -2.8f, -1.4f, 2.6f, 0.4f, 1.6f, fur(CREAM, 0.88f, 2));
					r.box(body, -1.6f, -2.6f, 1, 1.6f, 0.2f, 4.6f, (s, x, y, w, h) -> (s == Rig.U ? y : s == Rig.W ? x : s == Rig.E ? w - 1 - x : 3) % 2 == 1 ? ORANGE[4] : tone(CREAM, 0.7f + RigWear.lit(s, x, y, w, h, 3)));
					lids(p, body, -3, 1, -3, 2, -1, CREAM[4], 2);
				} else {
					r.box(body, -1, -2, -3.4f, 1, 0, -1.4f, (s, x, y, w, h) -> s == Rig.N && y == 0 ? glow(0xFF8AE0FF) : tone(BLACK, 0.45f));
					r.box(body, -0.7f, -1.8f, -1.4f, 0.7f, -0.2f, 3.6f, fur(BLACK, 0.4f, 2));
				}
				Map<Character, Integer> e = moth ? pal('k', BROWN[2], 'o', ORANGE[3], 'p', ORANGE[5], 'c', CREAM[5], 'd', CREAM[3], 'g', glow(0xFFFFE07A), 'b', BROWN[1])
						: pal('k', 0xFF0A1230, 'o', BLUE[2], 'p', BLUE[3], 'c', glow(0xFF4EB4FF), 'd', BLUE[4], 'g', glow(0xFFD6F4FF), 'b', 0xFF101C48);
				Rig.Img up = Rig.Img.of(e, "...kkkk.", ".kkdpppk", "kdcddppk", "kcccdgpk", "kccdoopk", "kcdopk..".replace('.', 'k').substring(0, 6) + "..", "kkkkk..."), low = Rig.Img.of(e, "kkkkk.", "kcddpk", "kcgdpk", "kddopk", ".kopk.", "..kk..");
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone wing = r.bone(body, s * (moth ? 1.6f : 0.6f), moth ? -2.2f : -1.8f, 0);
					Rig.Bone a1 = r.bone(wing, 0, 0, -0.6f, 90, 0, 0), a2 = r.bone(wing, 0, 0.12f, 1.4f, 90, 0, 0);
					// Bild flach gelegt: Zeile 0 zeigt nach vorn
					r.plate(a1, s > 0 ? up : up.flipX(), null, s > 0 ? 0 : -8, -4, 0, 0.35f, 1);
					r.plate(a2, s > 0 ? low : low.flipX(), null, s > 0 ? 0 : -6, 0, 0, 0.35f, 1);
					Rig.Bone[] an = chain(p, body, 3, s * (moth ? 1 : 0.5f), moth ? -3.8f : -1.9f, moth ? -2.4f : -3, 0, -1.3f, 0);
					for (int i = 0; i < 3; i++) {
						int k = i;
						if (moth) {
							Rig.Img f = Rig.Img.of(pal('a', BROWN[4], 'b', CREAM[3]), i == 2 ? ".a." : "bab", "bab".substring(0, 3));
							r.plate(an[i], f, null, -1.5f, -2, 0, 0.3f, 1);
						} else {
							r.box(an[i], -0.2f, -1.4f, -0.2f, 0.2f, 0, 0.2f, (d, x, y, w, h) -> k == 2 ? glow(0xFF9AE4FF) : BLACK[3]);
						}
						p.moves.add(a -> {
							an[k].rx = (k == 0 ? 20 : 15) + 5 * wave(a.t() * 0.15f - k) + a.tx() * 0.3f;
							an[k].rz = q * (k == 0 ? 22 : 8);
						});
					}
					p.moves.add(a -> {
						float beat = wave(a.t() * (moth ? 0.5f : 0.42f));
						wing.rz = q * (-20 - 42 * beat);
						a1.rz = q * (-6 + 5 * beat);
						a2.rx = 90 - 6 * wave(a.t() * 0.42f - 0.7f);
					});
				}
				p.moves.add(a -> {
					body.y = -4 + 0.9f * wave(a.t() * (moth ? 0.5f : 0.42f) + 0.6f);
					body.rx = -14 + 4 * wave(a.t() * 0.08f);
					body.rz = 5 * wave(a.t() * 0.05f);
				});
				bits(p, body, 5, new float[]{0, 0, 2}, new float[]{0, 6, 4}, 3.5f, 0.6f, 0.014f, true, moth ? 0xFFFFE08A : 0xFF7ACBFF, moth ? 0xFFFFB84A : 0xFFD0F2FF);
			}
			case "ghost" -> {
				size(p, 0.6f);
				Rig.Bone body = r.bone(o, 0, -3, 0);
				Rig.Paint veil = (s, x, y, w, h) -> tone(WHITE, 0.82f + RigWear.lit(s, x, y, w, h, 1) * 0.7f);
				r.box(body, -3, -6.5f, -3, 3, 0, 3, art(veil, Rig.N, pal('k', INK, 's', SHINE, 'p', PINK[4], 'm', 0xFF4A3A55), "......", "......", ".s..s.".replace('s', 'k'), ".k..k.", "p.mm.p", "..mm.."));
				lids(p, body, -3, 1, -4.5f, 2, -2.5f, WHITE[5], 3);
				r.box(body, -2.2f, -7.4f, -2.2f, 2.2f, -6.5f, 2.2f, veil);
				// Saum: einzelne Zipfel wehen
				for (int i = 0; i < 12; i++) {
					int side = i / 3, n = i % 3, q = i;
					Rig.Bone f = r.bone(body, 0, 0, 0, 0, side * 90, 0), t = r.bone(f, -2 + n * 2, -0.1f, -2.9f), t2 = r.bone(t, 0, 1.6f, 0);
					r.box(t, -1, 0, -0.1f, 1, 1.7f, 0.5f, see(veil, 255));
					r.box(t2, -0.6f, 0, -0.1f, 0.6f, n == 1 ? 1.6f : 0.9f, 0.4f, fur(WHITE, 0.66f, 4));
					p.moves.add(a -> {
						t.rx = 10 * wave(a.t() * 0.15f + q * 1.1f) + 4;
						t2.rx = 16 * wave(a.t() * 0.15f + q * 1.1f - 0.9f);
					});
				}
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone arm = r.bone(body, s * 3, -3.2f, -0.6f);
					r.box(arm, s > 0 ? -0.2f : -1.9f, -0.7f, -0.8f, s > 0 ? 1.9f : 0.2f, 0.7f, 0.8f, veil);
					p.moves.add(a -> arm.rz = q * (-20 - 34 * ease(wave(a.t() * 0.05f) * 5 - 3.4f) * (1 + 0.5f * wave(a.t() * 0.7f)) + 8 * wave(a.t() * 0.09f)));
				}
				p.moves.add(a -> {
					body.y = -3 + 0.5f * wave(a.t() * 0.11f);
					body.rz = 5 * wave(a.t() * 0.06f);
					body.rx = a.move() * 12;
				});
			}
			case "jellyfish" -> {
				size(p, 0.6f);
				Rig.Bone body = r.bone(o, 0, -6.5f, 0), dome = r.bone(body, 0, 0, 0);
				Rig.Paint c = (s, x, y, w, h) -> tone(PURPLE, 0.66f + RigWear.lit(s, x, y, w, h, 1)), lit = (s, x, y, w, h) -> (x + y * 2) % 5 == 0 ? glow(0xFFFFC8F8) : glow(y == h - 1 && s < 4 ? 0xFFF08AF0 : (x + y) % 2 == 0 ? 0xFFB070F0 : 0xFFBE80F6);
				r.box(dome, -3.5f, -3, -3.5f, 3.5f, 0, 3.5f, lit);
				r.box(dome, -2.5f, -4.4f, -2.5f, 2.5f, -3, 2.5f, (s, x, y, w, h) -> glow((x * 3 + y) % 7 == 0 ? 0xFFFFE0FC : 0xFFC88CF8));
				Map<Character, Integer> fr = pal('a', glow(0xFFF08AF0), 'b', glow(0xFFD070EC));
				for (int i = 0; i < 4; i++) {
					Rig.Img f = Rig.Img.of(fr, "abababa", "b.b.b.b");
					Rig.Bone q = r.bone(dome, 0, 0, 0, 0, i * 90, 0), w = r.bone(q, 0, 0, -3.4f);
					r.plate(w, f, null, -3.5f, 0, 0, 0.3f, 1);
					p.moves.add(a -> w.rx = 14 + 18 * wave(a.t() * 0.17f + 1));
				}
				r.box(dome, -2, -1.6f, -3.58f, 2, 0.4f, -3.5f, (s, x, y, w, h) -> s == Rig.N && y == 0 && (x == 0 || x == w - 1) ? INK : s == Rig.N && y == 1 && (x == 0 || x == w - 1) ? INK : 0);
				for (int i = 0; i < 7; i++) {
					double an = i * Math.PI * 2 / 7;
					int q = i, n = i % 2 == 0 ? 5 : 4;
					Rig.Bone[] t = chain(p, body, n, (float) Math.cos(an) * 2, 0, (float) Math.sin(an) * 2, 0, 1.8f, 0);
					for (int k = 0; k < n; k++) {
						int kk = k;
						float h = q % 2 == 0 ? 0.55f - 0.06f * k : 0.35f;
						r.box(t[k], -h, 0, -h, h, 1.9f, h, (s, x, y, w, hh) -> glow(kk % 2 == 0 ? 0xFFE08CF4 : 0xFFA86CEC));
						p.moves.add(a -> {
							t[kk].rx = 11 * wave(a.t() * 0.17f - kk * 0.75f + q) + a.tx() * 0.3f;
							t[kk].rz = 9 * wave(a.t() * 0.13f - kk * 0.7f + q * 2) + a.tz() * 0.3f;
						});
					}
				}
				p.moves.add(a -> {
					float k = wave(a.t() * 0.17f);
					dome.scale = 1 + 0.07f * k;
					body.y = -6.5f - 1.1f * wave(a.t() * 0.17f - 1);
					body.rz = 5 * wave(a.t() * 0.05f);
				});
			}
			case "spirit" -> {
				size(p, 0.6f);
				Rig.Bone body = r.bone(o, 0, -4, 0);
				int[][] ramp = {{0xFFD83A12, 0xFFF0641A}, {0xFFFF8A22, 0xFFFFA83A}, {0xFFFFD25A, 0xFFFFF0A8}};
				for (int i = 0; i < 4; i++) {
					int q = i;
					float h = new float[]{2.5f, 2, 1.4f, 0.8f}[i];
					Rig.Bone b = r.bone(body, 0, -i * 2.1f, 0);
					r.box(b, -h, -2.4f, -h, h, i == 0 ? 1.6f : 0.4f, h, art((s, x, y, w, hh) -> {
						int k = Math.max(0, Math.min(2, 2 - q + (y >= hh - 2 ? 0 : -1) + (rnd(x, y, 3 + s) > 0.66f ? 1 : 0)));
						return glow(ramp[k][(x + y) % 2]);
					}, Rig.N, q == 0 ? pal('k', INK, 'm', 0xFF6B161B) : pal(), ".....", "k...k", "k...k", "..m.."));
					p.moves.add(a -> {
						b.rz = q * 5 * wave(a.t() * 0.22f - q * 0.8f) + a.tz() * 0.2f * q;
						b.rx = q * 4 * wave(a.t() * 0.18f - q * 0.7f + 1) + a.tx() * 0.2f * q;
						b.scale = 1 + 0.07f * wave(a.t() * 0.5f + q);
					});
				}
				for (int i = 0; i < 4; i++) {
					int q = i;
					Rig.Bone orb = r.bone(body, 0, 0, 0), b = r.bone(orb, 4.6f, 0, 0);
					r.box(b, -0.7f, -0.7f, -0.7f, 0.7f, 0.7f, 0.7f, (s, x, y, w, h) -> glow(0xFFFFC04A));
					p.moves.add(a -> {
						orb.ry = a.t() * 5 + q * 90;
						b.y = -2 + 1.8f * wave(a.t() * 0.1f + q * 1.57f);
						b.rz = a.t() * 7;
					});
				}
				bits(p, body, 8, new float[]{0, -4, 0}, new float[]{0, -13, 0}, 1.6f, 0.8f, 0.03f, true, 0xFFFFE07A, 0xFFFF9A2A, 0xFFE8501A);
				p.moves.add(a -> body.y = -4 + 0.6f * wave(a.t() * 0.12f));
			}
			case "moon_pet" -> {
				size(p, 0.62f);
				Rig.Bone b = r.bone(o, 0, -5, 0);
				String[] moon = {"...aaaa.", "..abbbb.", ".abbc...", "abbc....", "abbc....", "abbd....", "abbd....", ".abbd..c", "..abbbbc", "...dddd."};
				Map<Character, Integer> m = pal('a', YELLOW[6], 'b', YELLOW[5], 'c', YELLOW[4], 'd', YELLOW[3], 'k', INK, 'p', PINK[3], 'e', glow(0xFFFFF4C0));
				Rig.Img im = Rig.Img.of(m, moon);
				Rig.Img face = Rig.Img.of(m, moon);
				for (int x = 1; x < 3; x++) {
					face.set(x, 5, INK);
				}
				face.set(2, 7, INK);
				face.set(1, 6, PINK[3]);
				r.plate(b, im.flipX(), face, -4, -5, 0, 2.2f, 1);
				// Schlafmuetze
				Rig.Bone[] cap = chain(p, b, 4, -1, -4.6f, 0, 1.3f, -0.9f, 0);
				for (int i = 0; i < 4; i++) {
					int q = i;
					float h = 1.9f - i * 0.4f;
					r.box(cap[i], -1, -1.6f, -h, 1, 0.5f, h, (s, x, y, w, hh) -> q == 0 && y == hh - 1 && s < 4 ? WHITE[5] : tone(BLUE, 0.5f + 0.1f * (q % 2) + RigWear.lit(s, x, y, w, hh, q)));
					p.moves.add(a -> cap[q].rz = (q == 0 ? -24 : 30) + 5 * wave(a.t() * 0.08f - q * 0.7f) + a.tz() * 0.3f);
				}
				r.box(r.bone(cap[3], 1.4f, -0.6f, 0), -0.9f, -0.9f, -0.9f, 0.9f, 0.9f, 0.9f, fur(WHITE, 0.9f, 4));
				Rig.Img st = Rig.Img.of(pal('a', glow(0xFFFFE88A), 'b', glow(0xFFFFFAE0)), ".a.", "aba", ".a.");
				for (int i = 0; i < 3; i++) {
					int q = i;
					Rig.Bone orb = r.bone(b, 0, 0, 0), s = r.bone(orb, 6.2f, 0, 0);
					r.plate(s, st, null, -1.5f, -1.5f, 0, 0.6f, 0.8f);
					p.moves.add(a -> {
						orb.ry = a.t() * 2.2f + q * 120;
						orb.rz = 16;
						s.ry = -orb.ry;
						s.scale = 0.9f + 0.25f * wave(a.t() * 0.2f + q * 2);
					});
				}
				p.moves.add(a -> {
					b.rz = 9 * wave(a.t() * 0.06f);
					b.ry = 24 * wave(a.t() * 0.03f);
					b.y = -5 + 0.7f * wave(a.t() * 0.08f);
				});
			}
			case "planet_pet" -> {
				size(p, 0.62f);
				Rig.Bone b = r.bone(o, 0, -4.5f, 0), ball = r.bone(b, 0, 0, 0);
				int[] sea = BLUE, land = GREEN;
				Rig.Paint earth = (s, x, y, w, h) -> {
					float n = rnd(x / 2 + s * 5, y / 2, 11) * 0.6f + rnd(x / 3 + s * 5, y / 3, 12) * 0.5f;
					return s == Rig.U && x > 0 && y > 0 && x < w - 1 && y < h - 1 ? WHITE[5] : n > 0.62f ? tone(land, 0.56f + RigWear.lit(s, x, y, w, h, 3)) : tone(sea, 0.52f + RigWear.lit(s, x, y, w, h, 4));
				};
				r.box(ball, -3.5f, -3.5f, -3.5f, 3.5f, 3.5f, 3.5f, earth);
				r.box(ball, -2.5f, -4.2f, -2.5f, 2.5f, 4.2f, 2.5f, earth);
				r.box(ball, -4.2f, -2.5f, -2.5f, 4.2f, 2.5f, 2.5f, earth);
				r.box(ball, -2.5f, -2.5f, -4.2f, 2.5f, 2.5f, 4.2f, earth);
				// Gesicht bleibt vorn
				Rig.Img f = Rig.Img.of(pal('k', INK, 'p', PINK[3], 'm', 0xFF0E2350, 's', SHINE), "s...s", "k...k", "p...p", ".m.m.", "..m..");
				r.plate(r.bone(b, 0, 0, -4.35f), f, null, -2.5f, -2.2f, 0, 0.1f, 1);
				lids(p, b, -4.4f, 1.5f, -2.2f, 2.5f, -0.2f, BLUE[4], 5);
				for (int i = 0; i < 4; i++) {
					int q = i;
					Rig.Bone orb = r.bone(b, 0, 0, 0), c = r.bone(orb, 0, -2.6f + i * 1.7f, 4.9f);
					r.box(c, -1.6f, -0.4f, -0.3f, 1.6f, 0.5f, 0.3f, (s, x, y, w, h) -> WHITE[6] & 0xFFFFFF | 0xE0000000);
					r.box(c, -0.8f, -1, -0.3f, 1, -0.3f, 0.3f, (s, x, y, w, h) -> WHITE[6] & 0xFFFFFF | 0xE0000000);
					p.moves.add(a -> orb.ry = a.t() * (1 + q * 0.3f) + q * 100);
				}
				Rig.Bone orb = r.bone(b, 0, 0, 0), mo = r.bone(orb, 7, 0, 0);
				r.box(mo, -1.2f, -1.2f, -1.2f, 1.2f, 1.2f, 1.2f, (s, x, y, w, h) -> tone(STEEL, rnd(x, y, s) > 0.7f ? 0.5f : 0.8f));
				p.moves.add(a -> {
					ball.ry = a.t() * 0.8f;
					orb.ry = a.t() * 2.4f;
					orb.rz = 14;
					b.rz = 8 * wave(a.t() * 0.05f);
					b.y = -4.5f + 0.6f * wave(a.t() * 0.09f);
				});
			}
			case "cube" -> {
				size(p, 0.62f);
				Rig.Bone b = r.bone(o, 0, 0, 0);
				Map<Character, Integer> m = pal('k', INK, 's', SHINE, 'p', PINK[3], 'm', PURPLE[0]);
				r.box(b, -4, -8, -4, 4, 0, 4, art((s, x, y, w, h) -> {
					boolean rim = x == 0 || y == 0 || x == w - 1 || y == h - 1;
					return rim ? glow((x + y) % 3 == 0 ? 0xFFE2B8FF : 0xFFB46CFF) : tone(PURPLE, 0.44f + RigWear.lit(s, x, y, w, h, 2) + ((x + y) % 4 == 0 ? 0.08f : 0));
				}, Rig.N, m, "........", "........", "........", ".sk..sk.", ".kk..kk.", ".p.mm.p.", "........"));
				lids(p, b, -4, 1, -5, 3, -3, PURPLE[3], 6);
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone arm = r.bone(b, s * 4, -3, 0), leg = r.bone(b, s * 2, 0, 0);
					r.box(arm, s > 0 ? 0 : -1.6f, -0.8f, -0.8f, s > 0 ? 1.6f : 0, 0.8f, 0.8f, fur(PURPLE, 0.6f, 3));
					r.box(leg, -1, 0, -1.2f, 1, 1.2f, 1, fur(PURPLE, 0.26f, 3));
					p.moves.add(a -> {
						arm.rz = q * (30 - 62 * Math.abs(wave(a.t() * 0.16f)) * (1 - a.move()));
						leg.rx = 40 * a.move() * wave(a.step() + (q > 0 ? 0 : (float) Math.PI));
					});
				}
				p.moves.add(a -> {
					float hop = Math.abs(wave(a.t() * 0.16f)) * (1 - a.move());
					b.y = -1.2f - 2.2f * hop;
					b.rz = 5 * wave(a.t() * 0.16f) + 6 * a.move() * wave(a.step());
					b.ry = 16 * wave(a.t() * 0.04f);
				});
			}
			case "slime_pet" -> {
				size(p, 0.62f);
				Rig.Bone b = r.bone(o, 0, 0, 0), in = r.bone(b, 0, -3.6f, 0);
				r.box(in, -2.5f, -2.5f, -2.5f, 2.5f, 2.5f, 2.5f, art(fur(GREEN, 0.56f, 1), Rig.N, pal('k', INK, 's', SHINE, 'm', GREEN[0], 'p', PINK[3]), ".....", "sk.sk", "kk.kk", "p...p".replace('p', '.'), "..m.."));
				Rig.Paint gel = (s, x, y, w, h) -> {
					boolean rim = x == 0 || y == 0 || x == w - 1 || y == h - 1;
					int c = rim ? GREEN[5] : s == Rig.N && y == 1 && x < 3 ? 0xFFF0FFE8 : GREEN[4];
					return c & 0xFFFFFF | (rim ? 0xC0 : s == Rig.N && y == 1 && x < 3 ? 0xD0 : 0x58) << 24;
				};
				r.box(b, -4, -7.5f, -4, 4, 0, 4, gel);
				Map<Character, Integer> lf = pal('a', LEAF[4], 'b', LEAF[3], 'c', LEAF[5]);
				Rig.Bone sp = r.bone(b, 0, -7.4f, 0);
				r.box(sp, -0.3f, -1.8f, -0.3f, 0.3f, 0, 0.3f, fur(LEAF, 0.4f, 2));
				Rig.Img leaf = Rig.Img.of(lf, ".cc.", "caab", "abb.");
				r.plate(r.bone(sp, 0, -1.6f, 0, 0, 0, -14), leaf, null, 0, -2, 0, 0.5f, 1);
				r.plate(r.bone(sp, 0, -1.6f, 0, 0, 0, 14), leaf.flipX(), null, -4, -2, 0, 0.5f, 1);
				p.moves.add(a -> {
					float k = wave(a.t() * 0.2f);
					b.scale = 1 + 0.05f * k;
					b.y = -Math.max(0, k) * 1.8f;
					in.y = -3.6f + 0.5f * wave(a.t() * 0.2f - 1);
					in.ry = 10 * wave(a.t() * 0.05f);
					sp.rz = 12 * wave(a.t() * 0.2f - 0.8f) + a.tz() * 0.5f;
					sp.rx = a.tx() * 0.5f;
				});
			}
			case "balloon_pet" -> {
				size(p, 0.58f);
				Rig.Paint rub = (s, x, y, w, h) -> s == Rig.U && y == 0 || s < 4 && y == 0 && x == 1 ? 0xFFFFE8EE : tone(RED, 0.66f + (s == Rig.U ? 0.2f : s == Rig.D ? -0.25f : 0) + (s < 4 ? y == h - 1 ? -0.16f : 0 : 0));
				Rig.Bone b = r.bone(o, 0, -3.8f, 0);
				r.box(b, -1.5f, -2.8f, -3, 1.5f, 0.2f, 3, rub);
				for (int i = 0; i < 4; i++) {
					int s = i % 2 == 0 ? -1 : 1, q = i;
					Rig.Bone l = r.bone(b, s * 1.4f, -0.8f, i < 2 ? -2.6f : 2.6f);
					r.box(l, -1.3f, 0, -1.3f, 1.3f, 4.6f, 1.3f, rub);
					r.box(l, -0.7f, -0.6f, -0.7f, 0.7f, 0, 0.7f, fur(RED, 0.3f, 2));
					p.moves.add(a -> {
						l.rx = 30 * a.move() * wave(a.step() + (q == 0 || q == 3 ? 0 : (float) Math.PI));
						l.rz = -s * 6;
					});
				}
				Rig.Bone neck = r.bone(b, 0, -2.2f, -2.8f), head = r.bone(neck, 0, -4, 0);
				r.box(neck, -1.3f, -4, -1.3f, 1.3f, 0.4f, 1.3f, rub);
				r.box(head, -1.5f, -2, -4.6f, 1.5f, 1, 0.6f, rub);
				r.box(head, -0.5f, -0.9f, -5.6f, 0.5f, 0.1f, -4.6f, fur(RED, 0.24f, 3));
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone ear = r.bone(head, s * 1.1f, -1.6f, 0.4f);
					r.box(ear, -1.1f, -3.8f, -1.1f, 1.1f, 0.2f, 1.1f, rub);
					p.moves.add(a -> ear.rz = q * (17 + 5 * wave(a.t() * 0.2f + q)));
				}
				Rig.Bone tail = r.bone(b, 0, -2.2f, 2.8f);
				r.box(tail, -0.9f, -3.8f, -0.9f, 0.9f, 0.2f, 0.9f, rub);
				r.box(tail, -0.4f, -4.8f, -0.4f, 0.4f, -3.8f, 0.4f, fur(RED, 0.24f, 3));
				p.moves.add(a -> {
					neck.rx = -6 + 4 * wave(a.t() * 0.12f);
					head.rx = 6 * wave(a.t() * 0.12f - 0.7f);
					head.ry = 16 * wave(a.t() * 0.03f);
					tail.rx = -20;
					tail.rz = 18 * wave(a.t() * 0.5f);
					b.y = -3.8f - 0.7f * Math.abs(wave(a.t() * 0.12f)) - 0.6f * a.move() * Math.abs(wave(a.step()));
				});
			}
			case "paper_crane" -> {
				size(p, 0.66f);
				Rig.Bone b = r.bone(o, 0, -3.5f, 0);
				Map<Character, Integer> m = pal('a', WHITE[6], 'b', WHITE[4], 'c', WHITE[3], 'd', WHITE[2], 'r', RED[3], 's', RED[4]);
				r.plate(r.bone(b, 0, 0, 0, 0, 90, 0), Rig.Img.of(m, "aaaaaaaa", ".abbbba.", "..abca..", "...bc..."), null, -4, -2.4f, 0, 1.6f, 1);
				Rig.Bone neck = r.bone(b, 0, -1.6f, -3, 0, 0, 0), q1 = r.bone(neck, 0, 0, 0, 0, 90, 0);
				r.plate(q1, Rig.Img.of(m, ".aa..", "sabb.", "..abb", "...ab", "....b"), null, -4.5f, -4.4f, 0, 0.9f, 1);
				Rig.Bone tail = r.bone(b, 0, -1.6f, 3), q2 = r.bone(tail, 0, 0, 0, 0, 90, 0);
				r.plate(q2, Rig.Img.of(m, "....a", "...ab", "..abb", ".abb.", "abb.."), null, 0, -4.2f, 0, 0.7f, 1);
				Rig.Img in = Rig.Img.of(m, "aaaa", "abab", "bbac", "abcc", "bccd", "ccdd"), out = Rig.Img.of(m, "aaaaaa.", "babsbaa", "cbabss.", "ccbab..", "dccb...", "dd.....");
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone w1 = r.bone(b, s * 0.6f, -2.2f, -0.2f), w2 = r.bone(w1, s * 4, 0, 0);
					r.plate(r.bone(w1, 0, 0, 0, 90, 0, 0), s > 0 ? in : in.flipX(), null, s > 0 ? 0 : -4, -3, 0, 0.3f, 1);
					r.plate(r.bone(w2, 0, 0, 0, 90, 0, 0), s > 0 ? out : out.flipX(), null, s > 0 ? 0 : -7, -3, 0, 0.3f, 1);
					p.moves.add(a -> {
						w1.rz = -q * (12 + 30 * wave(a.t() * 0.2f));
						w2.rz = -q * (4 + 28 * wave(a.t() * 0.2f - 0.8f));
					});
				}
				p.moves.add(a -> {
					b.y = -3.5f + 0.7f * wave(a.t() * 0.2f + 0.8f);
					b.rx = 4 * wave(a.t() * 0.07f);
					neck.rx = 8 * wave(a.t() * 0.2f - 0.6f);
					tail.rx = 7 * wave(a.t() * 0.2f - 1.2f) + a.tx() * 0.2f;
				});
			}
			case "drone_pet" -> {
				size(p, 0.6f);
				Rig.Bone b = r.bone(o, 0, -4, 0);
				r.box(b, -2.5f, -2, -2.5f, 2.5f, 1.5f, 2.5f, fur(WHITE, 0.72f, 1));
				r.box(b, -1.5f, -2.8f, -1.5f, 1.5f, -2, 1.5f, (s, x, y, w, h) -> s == Rig.U && x == 1 && y == 1 ? glow(0xFFFF4A3A) : tone(STEEL, 0.34f));
				Rig.Bone eye = r.bone(b, 0, -0.1f, -2.5f);
				r.box(eye, -1.5f, -1.5f, -1, 1.5f, 1.5f, 0, art(fur(BLACK, 0.42f, 2), Rig.N, pal('a', glow(0xFF38D8FF), 'b', glow(0xFFD8FAFF), 'c', glow(0xFF1A8AD0)), ".a.", "abc", ".c."));
				for (int i = 0; i < 4; i++) {
					int q = i;
					Rig.Bone arm = r.bone(b, 0, -1, 0, 0, 45 + i * 90, 0);
					r.box(arm, -0.4f, -0.4f, -6, 0.4f, 0.4f, -2.5f, fur(STEEL, 0.4f, 3));
					r.box(arm, -0.8f, -1.2f, -6.6f, 0.8f, 0.6f, -5, fur(BLACK, 0.5f, 4));
					r.box(arm, -0.3f, 0.6f, -6.1f, 0.3f, 1, -5.5f, (s, x, y, w, h) -> glow(q < 2 ? 0xFF5AFF8A : 0xFFFF5A4A));
					Rig.Bone rot = r.bone(arm, 0, -1.5f, -5.8f);
					r.box(rot, -3.2f, -0.1f, -0.5f, 3.2f, 0.1f, 0.5f, (s, x, y, w, h) -> x == 0 || x == w - 1 ? RED[4] : 0xE0B8C0CC);
					p.moves.add(a -> rot.ry = a.t() * (q % 2 == 0 ? 67 : -67) + q * 20);
				}
				for (int s = -1; s <= 1; s += 2) {
					r.box(b, s * 2 - 0.3f, 1.5f, -1.8f, s * 2 + 0.3f, 3, -1.2f, fur(STEEL, 0.3f, 5));
					r.box(b, s * 2 - 0.3f, 1.5f, 1.2f, s * 2 + 0.3f, 3, 1.8f, fur(STEEL, 0.3f, 5));
					r.box(b, s * 2 - 0.4f, 3, -3, s * 2 + 0.4f, 3.6f, 3, fur(STEEL, 0.3f, 5));
				}
				p.moves.add(a -> {
					b.y = -4 + 0.5f * wave(a.t() * 0.17f);
					b.rx = 6 * wave(a.t() * 0.05f) + 10 * a.move();
					b.rz = 6 * wave(a.t() * 0.07f);
					eye.ry = 26 * wave(a.t() * 0.045f);
					eye.rx = 12 * wave(a.t() * 0.06f);
				});
			}
			case "ufo" -> {
				size(p, 0.6f);
				Rig.Bone b = r.bone(o, 0, -4.4f, 0), spin = r.bone(b, 0, 0, 0);
				disc(p, spin, 8, 0, 5, -0.8f, 0.8f, (s, x, y, w, h) -> s == Rig.N && y == 0 && x % 2 == 0 ? glow(new int[]{0xFFFF5A8A, 0xFFFFD84A, 0xFF5AF0A0, 0xFF5AB8FF}[(x / 2) % 4]) : tone(STEEL, 0.66f + RigWear.lit(s, x, y, w, h, 1)));
				disc(p, spin, 8, 0, 3.4f, -1.6f, -0.8f, fur(STEEL, 0.8f, 2));
				disc(p, spin, 8, 0, 3, 0.8f, 1.6f, (s, x, y, w, h) -> s == Rig.D ? glow(0xFF8AFFC8) : tone(STEEL, 0.4f));
				Rig.Bone pi = r.bone(b, 0, -1.6f, 0);
				r.box(pi, -1.5f, -3, -1.5f, 1.5f, 0, 1.5f, art(fur(GREEN, 0.66f, 3), Rig.N, pal('k', INK, 'm', GREEN[1]), "...", "k.k", ".m."));
				for (int s = -1; s <= 1; s += 2) {
					Rig.Bone an = r.bone(pi, s * 0.8f, -2.9f, 0, 0, 0, s * 16);
					r.box(an, -0.2f, -1.2f, -0.2f, 0.2f, 0, 0.2f, fur(GREEN, 0.5f, 4));
					r.box(an, -0.45f, -1.9f, -0.45f, 0.45f, -1.1f, 0.45f, (d, x, y, w, h) -> glow(0xFFD0FF8A));
				}
				r.box(b, -2.5f, -5.9f, -2.5f, 2.5f, -1.4f, 2.5f, (s, x, y, w, h) -> s == Rig.D ? 0 : x == 0 || y == 0 && s < 4 || x == w - 1 ? 0xB0C8F0FF : s == Rig.N && x + y == 3 ? 0xC0FFFFFF : 0x38BEE8FF);
				Rig.Bone ray = r.bone(b, 0, 1.6f, 0);
				r.box(ray, -1.6f, 0, -1.6f, 1.6f, 3, 1.6f, (s, x, y, w, h) -> s > 3 ? 0 : 0x508AFFC8 - (y * 0x10 << 24));
				p.moves.add(a -> {
					spin.ry = a.t() * 4;
					b.rz = 9 * wave(a.t() * 0.07f);
					b.rx = 7 * wave(a.t() * 0.06f + 1) + 10 * a.move();
					b.y = -4.4f + 0.6f * wave(a.t() * 0.1f);
					pi.ry = 40 * wave(a.t() * 0.04f);
					ray.hidden = wave(a.t() * 0.035f) < 0.2f;
				});
			}
			case "soul_imp" -> {
				size(p, 0.58f);
				int[] c = {0xFF0C1A26, 0xFF142A3A, 0xFF1E4054, 0xFF2C5C72, 0xFF3E7E94, 0xFF5CA4B8, 0xFF8CCEDC};
				int soul = glow(0xFF4AE8FF), hot = glow(0xFFD8FCFF);
				Rig.Bone b = r.bone(o, 0, -3.4f, 0);
				r.box(b, -2, -3.6f, -1.5f, 2, 0, 1.5f, (s, x, y, w, h) -> s == Rig.N && y == 1 && x > 0 && x < w - 1 ? soul : tone(c, 0.46f + RigWear.lit(s, x, y, w, h, 1)));
				Rig.Bone head = r.bone(b, 0, -3.4f, 0);
				r.box(head, -3, -5, -2.6f, 3, 0.2f, 2.4f, art(fur(c, 0.56f, 2), Rig.N, pal('e', soul, 'h', hot, 'k', c[0], 'f', BONE[5]), "......", "e....e", "he..eh", "......", "kfkfkk".substring(0, 6)));
				lids(p, head, -2.6f, 1, -4, 3, -1.8f, c[4], 4);
				for (int s = -1; s <= 1; s += 2) {
					int q = s;
					Rig.Bone[] h = chain(p, head, 3, s * 2, -4.6f, 0.2f, 0, -1.5f, 0);
					for (int i = 0; i < 3; i++) {
						int k = i;
						float d = 0.9f - i * 0.25f;
						r.box(h[i], -d, -1.7f, -d, d, 0.1f, d, fur(BONE, 0.34f + k * 0.26f, 3));
						h[i].rz = s * (i == 0 ? 36 : -24);
					}
					Rig.Img ear = Rig.Img.of(pal('a', c[3], 'b', c[4], 'p', c[5]), "..aa", "abpa", "aaa.");
					Rig.Bone e = r.bone(head, s * 3, -2.4f, 0.4f);
					r.plate(e, s > 0 ? ear : ear.flipX(), null, s > 0 ? 0 : -4, -1.5f, 0, 0.6f, 1);
					Rig.Img wi = Rig.Img.of(pal('a', c[1], 'b', c[3], 'c', c[2], 'g', soul), "aaaa.", "gbcba", "acbcb", ".a.ba", "....a");
					Rig.Bone w = r.bone(b, s * 1, -3, 1.6f);
					r.plate(w, s > 0 ? wi : wi.flipX(), null, s > 0 ? 0 : -5, -2, 0, 0.5f, 1);
					Rig.Bone leg = r.bone(b, s * 1, 0, 0);
					r.box(leg, -0.7f, 0, -0.7f, 0.7f, 2.4f, 0.7f, fur(c, 0.4f, 5));
					r.box(leg, -0.8f, 2.2f, -1.6f, 0.8f, 2.9f, 0.7f, fur(c, 0.2f, 5));
					p.moves.add(a -> {
						e.rz = q * (-14 + 8 * wave(a.t() * 0.1f + q));
						w.ry = q * (-26 + 34 * wave(a.t() * 0.5f));
						leg.rx = 14 + 8 * wave(a.t() * 0.14f + q) + 26 * a.move() * wave(a.step() + (q > 0 ? 0 : 3.14f));
					});
				}
				Rig.Bone armL = r.bone(b, 2, -3, 0), armR = r.bone(b, -2, -3, 0);
				r.box(armL, -0.2f, -0.6f, -0.7f, 1.2f, 3.2f, 0.7f, fur(c, 0.44f, 6));
				r.box(armR, -1.2f, -0.6f, -0.7f, 0.2f, 3.2f, 0.7f, fur(c, 0.44f, 6));
				Rig.Bone lan = r.bone(armR, -0.5f, 3.2f, 0);
				r.box(lan, -0.3f, 0, -0.3f, 0.3f, 1, 0.3f, fur(STEEL, 0.3f, 7));
				r.box(lan, -1.5f, 1, -1.5f, 1.5f, 1.8f, 1.5f, fur(STEEL, 0.34f, 7));
				r.box(lan, -1.2f, 1.8f, -1.2f, 1.2f, 4.2f, 1.2f, (s, x, y, w, h) -> x == 1 || w < 3 ? hot : soul);
				r.box(lan, -1.5f, 4.2f, -1.5f, 1.5f, 4.9f, 1.5f, fur(STEEL, 0.28f, 7));
				bits(p, lan, 5, new float[]{0, 2, 0}, new float[]{0, -7, 0}, 1, 0.6f, 0.025f, true, 0xFF4AE8FF, 0xFFD8FCFF, 0xFF1AA0D0);
				Rig.Bone[] tail = chain(p, b, 4, 0, -0.4f, 1.2f, 0, 0, 1.6f);
				for (int i = 0; i < 4; i++) {
					int q = i;
					r.box(tail[i], -0.4f, -0.4f, -0.1f, 0.4f, 0.4f, 1.7f, fur(c, 0.44f, 8));
					p.moves.add(a -> {
						tail[q].rx = (q == 0 ? -20 : 18) + 6 * wave(a.t() * 0.1f - q * 0.7f);
						tail[q].ry = 12 * wave(a.t() * 0.12f - q * 0.7f) + a.tz() * 0.3f;
					});
				}
				Rig.Img tip = Rig.Img.of(pal('s', soul, 'h', hot), ".s.", "shs", "s.s");
				r.plate(r.bone(tail[3], 0, 0, 1.6f, 90, 0, 0), tip.flipX(), null, -1.5f, 0, 0, 0.5f, 1);
				p.moves.add(a -> {
					b.y = -3.4f + 0.7f * wave(a.t() * 0.14f);
					head.ry = 24 * wave(a.t() * 0.024f);
					head.rz = 8 * wave(a.t() * 0.035f);
					armR.rx = -66 + 7 * wave(a.t() * 0.08f);
					armR.rz = 10;
					lan.rx = 66 - 7 * wave(a.t() * 0.08f) + 8 * wave(a.t() * 0.14f - 1) + a.tx() * 0.4f;
					lan.rz = -10 + 8 * wave(a.t() * 0.11f) + a.tz() * 0.4f;
					armL.rz = -18 + 10 * wave(a.t() * 0.1f);
				});
			}
			default -> {
				return false;
			}
		}
		return true;
	}
}
