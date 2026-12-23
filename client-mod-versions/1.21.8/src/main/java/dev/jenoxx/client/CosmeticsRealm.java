package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * Die drei Welten-Sets (Overworld, Nether, End): Fluegel, Umhang, Rauten-Schild und schwebende Runen. Bewusst grob
 * gepixelt wie Minecraft selbst; jede Welt hat eigene Farben, einen eigenen Rahmen und ein eigenes Zeichen.
 */
final class CosmeticsRealm {
	private CosmeticsRealm() {}

	/** Portal von dunkel nach hell (6 Stufen), Rahmen (4 Stufen), Zeichen, Runen. */
	private static final int[][] PORTAL = {
			{0xFF0B2F73, 0xFF12479E, 0xFF1C66C8, 0xFF2F8AE6, 0xFF62B6FA, 0xFFC4EBFF},
			{0xFF1A0540, 0xFF310A70, 0xFF5212A6, 0xFF7A24DC, 0xFFA850FF, 0xFFE9BCFF},
			{0xFF03211F, 0xFF063B3A, 0xFF0B5C59, 0xFF16857B, 0xFF43BFA6, 0xFFC6FFE2}};
	private static final int[][] FRAME = {
			{0xFF6E3820, 0xFF9C5733, 0xFFC97E4C, 0xFFF0C184},
			{0xFF0B0713, 0xFF171026, 0xFF271C3D, 0xFF44326A},
			{0xFF07080B, 0xFF12141A, 0xFF22262F, 0xFF434A57}};
	private static final int[] MARK = {0xFF8CDB52, 0xFFFF8A2A, 0xFFD6F27C};
	private static final int[] RUNE = {0xFFF4FBFF, 0xFFFBEFFF, 0xFFEFFFF8};

	/** Eigene Runen, 4 x 5 Pixel. */
	private static final String[] GLYPHS = {
			"#..#.##...#..#..##..", ".##.#......##....##.", "#.....#.###.#...#.#.", "####...#.##.#.......", ".#..###..#...#.##..#",
			"#..#...##.#.#...####", "..#..##.#.#...#...##", "#.#.....#.#.###...#.", ".###.#...#..##.#....", "#...##....#..##.#..#",
			"##.#.#...###...##...", "...##.#.#.#.#.....##"};

	static int realm(String id) {
		return id.startsWith("overworld_") ? 0 : id.startsWith("nether_") ? 1 : id.startsWith("end_") ? 2 : -1;
	}

	static boolean isShield(String id) {
		return id != null && id.endsWith("_shield") && realm(id) >= 0;
	}

	private static boolean lit(int glyph, int x, int y) {
		return x >= 0 && y >= 0 && x < 4 && y < 5 && GLYPHS[Math.floorMod(glyph, GLYPHS.length)].charAt(y * 4 + x) == '#';
	}

	/** Wirbel im Portal: 0..5. Fluss um eine Mitte, verzerrt durch Rauschen und in Stufen wie auf einer Minecraft-Textur. */
	static int level(float dx, float dy, float t) {
		float n = WingShapes.fbm(dx * 0.13f + 9, dy * 0.13f + t * 0.008f);
		float d = (float) Math.sqrt(dx * dx + dy * dy);
		float a = (float) Math.atan2(dy, dx);
		float s = 0.5f + 0.5f * (float) Math.sin(a * 2 + d * 0.5f - t * 0.045f + n * 4f);
		float v = s * 3.1f + n * 1.6f + (s > 0.94f ? 1 : 0) - 0.35f;
		return Math.max(0, Math.min(5, (int) v));
	}

	static int portal(int realm, float dx, float dy, float t) {
		return PORTAL[realm][level(dx, dy, t)];
	}

	private static int frame(int realm, int x, int y, float edge) {
		float r = Cosmetics.rnd(x * 71 + y * 389 + realm * 17);
		int i = (int) (edge * 2.4f + r * 1.7f);
		return FRAME[realm][Math.max(0, Math.min(3, i))];
	}

	/** Zeichen der Welt (5 x 5): Blatt, Flamme, Enderauge. 0 = leer, 1 = Rand, 2 = Farbe, 3 = hell. */
	private static final String[] SIGNS = {
			"..122.1223123311322.11...", "..1...12..1222.123211331.", ".111.122211323112221.111."};

	private static int sign(int realm, int x, int y) {
		if (x < 0 || y < 0 || x > 4 || y > 4) {
			return 0;
		}
		char c = SIGNS[realm].charAt(y * 5 + x);
		return c == '1' ? Cosmetics.mix(MARK[realm], 0xFF000000, 0.55f) : c == '2' ? MARK[realm] : c == '3' ? Cosmetics.mix(MARK[realm], 0xFFFFFFFF, 0.6f) : 0;
	}

	// ---------- Fluegel ----------

	private static final float[] UPPER = {0, 2, 0.5f, -1, 4, -5, 8, -10, 11.5f, -14.5f, 14.5f, -15.5f, 15.5f, -12.5f, 15, -8, 12.8f, -5.6f,
			14.6f, -4.4f, 13.6f, -1.6f, 11.2f, -0.8f, 12.4f, 1.2f, 9.5f, 2.6f, 5, 2.2f};
	private static final float[] LOWER = {0, 1, 5, 1.6f, 9.5f, 2.6f, 13, 4, 14.6f, 7, 14, 10.6f, 11, 13.2f, 7.5f, 13, 5.5f, 11.4f, 4, 8.5f, 2, 5.5f, 0.5f, 4};

	private static boolean inside(float[] p, float x, float y) {
		boolean in = false;
		for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
			if (p[i + 1] > y != p[j + 1] > y && x < (p[j] - p[i]) * (y - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) {
				in = !in;
			}
		}
		return in;
	}

	private static float edge(float[] p, int from, int to, float x, float y) {
		float best = 99;
		for (int i = from; i < to; i++) {
			int a = i * 2 % p.length, b = (i * 2 + 2) % p.length;
			float dx = p[b] - p[a], dy = p[b + 1] - p[a + 1];
			float k = WingShapes.clamp01(((x - p[a]) * dx + (y - p[a + 1]) * dy) / (dx * dx + dy * dy));
			best = Math.min(best, (float) Math.hypot(x - p[a] - dx * k, y - p[a + 1] - dy * k));
		}
		return best;
	}

	/** Bild eines Fluegels (Pixel fuer WingShapes); der Wirbel selbst wird beim Zeichnen gerechnet. */
	static long wing(int realm, float u, float v) {
		boolean up = inside(UPPER, u, v), low = inside(LOWER, u, v);
		if (!up && !low) {
			return 0;
		}
		int px = Math.round(u * 2), py = Math.round(v * 2);
		if (up) {
			float lead = edge(UPPER, 1, 6, u, v), wide = 1.1f + WingShapes.clamp01(u / 12) * 1.5f;
			if (lead < wide) { // Rahmen an der Vorderkante, zur Spitze hin breiter
				return WingShapes.px(frame(realm, px, py, lead / wide), 2, false, WingShapes.K_STATIC);
			}
			if (lead < wide + 0.5f) {
				return WingShapes.px(FRAME[realm][0], 1, false, WingShapes.K_STATIC);
			}
			int gx = (int) Math.floor(u - 9.5f), gy = (int) Math.floor(v + 7.5f);
			if (lit(3 + realm * 4, gx, gy)) { // Rune mit dunklem Hof, damit sie im Wirbel lesbar bleibt
				return WingShapes.px(Cosmetics.mix(RUNE[realm], PORTAL[realm][4], 0.35f), 1, true, WingShapes.K_STATIC);
			}
			if (lit(3 + realm * 4, gx - 1, gy) || lit(3 + realm * 4, gx + 1, gy) || lit(3 + realm * 4, gx, gy - 1) || lit(3 + realm * 4, gx, gy + 1)) {
				return WingShapes.px(PORTAL[realm][1], 0, false, WingShapes.K_STATIC);
			}
		} else {
			int sx = (int) Math.floor((u - 7f) / 0.9f), sy = (int) Math.floor((v - 5.2f) / 0.9f);
			int c = sign(realm, sx, sy);
			if (c != 0) {
				return WingShapes.px(c, 1, true, WingShapes.K_STATIC);
			}
			if (sx >= -1 && sy >= -1 && sx <= 5 && sy <= 5 && (sign(realm, sx - 1, sy) | sign(realm, sx + 1, sy) | sign(realm, sx, sy - 1) | sign(realm, sx, sy + 1)) != 0) {
				return WingShapes.px(PORTAL[realm][0], 0, false, WingShapes.K_STATIC);
			}
		}
		float rim = up && low ? 9 : up ? edge(UPPER, 0, UPPER.length / 2, u, v) : edge(LOWER, 0, LOWER.length / 2, u, v);
		if (rim < 0.55f) {
			return WingShapes.px(PORTAL[realm][1], 0, false, WingShapes.K_STATIC);
		}
		// feine Adern vom Ansatz aus
		if (Math.abs(Math.sin(Math.atan2(v - 1, u + 1) * 6.5)) < 0.1 && u > 2) {
			return WingShapes.px(PORTAL[realm][0], 0, false, WingShapes.K_STATIC);
		}
		return WingShapes.px(0xFF000000 | (up ? 0 : 1), 0, false, WingShapes.K_REALM + realm);
	}

	static int wingPixel(int realm, int base, float u, float v, float t) {
		boolean low = (base & 1) == 1;
		int l = level(u - (low ? 9 : 10), v - (low ? 7 : -5), low ? -t : t);
		WingShapes.glow = l >= 4;
		return PORTAL[realm][l];
	}

	// ---------- Umhang ----------

	static boolean glow;

	/** Ein Pixel des Umhangs (20 x 32). */
	static int cape(int realm, int x, int y, float t) {
		glow = false;
		int ex = Math.min(x, 19 - x), ey = Math.min(y, 31 - y);
		if (ex < 1 || ey < 1 || ex + ey < 5 || (ex < 2 && y % 8 > 4)) {
			return frame(realm, x, y, Math.min(1, (ex + ey) / 5f));
		}
		if (ex + ey == 5 || ex == 1 || ey == 1) {
			return FRAME[realm][0];
		}
		// Runen-Spalte: jede Rune wechselt ab und zu, ein Licht laeuft nach unten
		if (x >= 8 && x < 12 && y >= 4 && y < 28 && (y - 4) % 6 < 5) {
			int slot = (y - 4) / 6;
			float beat = t / 70f + slot * 0.31f;
			if (lit((int) beat * 5 + slot * 3 + realm, x - 8, (y - 4) % 6)) {
				float k = beat - (float) Math.floor(beat), fade = Math.min(1, Math.min(k, 1 - k) * 9);
				float run = Math.max(0, 1 - Math.abs((t * 0.35f) % 46 - y) / 7f);
				glow = fade > 0.3f;
				return Cosmetics.mix(portal(realm, x - 9.5f, y - 14, t), RUNE[realm], fade * (0.72f + 0.28f * run));
			}
		}
		int l = level((x - 9.5f) * 0.9f, (y - 14.5f) * 0.8f, t);
		glow = l >= 4;
		return PORTAL[realm][l];
	}

	// ---------- Schild ----------

	/** Raute aussen am linken Arm. */
	static void shield(int realm, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		float x0 = 3.6f;
		for (int j = 0; j < 22; j++) {
			int run = 0, start = 0;
			boolean runGlow = false, runFrame = false;
			for (int i = 0; i <= 14; i++) {
				int col = 0;
				boolean g = false, f = false;
				if (i < 14) {
					float z = i - 6.5f, y = j - 10.5f, d = Math.abs(z) / 7.2f + Math.abs(y) / 11.4f;
					if (d <= 1) {
						f = d > 0.62f;
						if (f) {
							// vier Steine im Rahmen, sonst Rahmen mit hellerer Innenkante
							boolean gem = Math.abs(z) < 1 && Math.abs(Math.abs(y) - 8) < 1.1f || Math.abs(y) < 1 && Math.abs(Math.abs(z) - 5) < 1.1f;
							col = gem ? Cosmetics.mix(MARK[realm], 0xFFFFFFFF, 0.25f + 0.25f * (float) Math.sin(t * 0.1f + j)) : frame(realm, i, j, d < 0.76f ? 1.1f : 0.5f);
							g = gem;
						} else if (lit((int) (t / 90) + realm * 5, i - 5, j - 8)) {
							col = RUNE[realm];
							g = true;
						} else {
							int l = level(z, y, t * 1.3f);
							col = PORTAL[realm][l];
							g = l >= 2;
						}
					}
				}
				if (col != run || g != runGlow || f != runFrame) {
					if (run != 0) {
						float a = start - 7, b = i - 7, y = j - 6;
						if (runGlow) {
							m.glow(runFrame ? x0 - 0.2f : x0 + 0.3f, y, a, x0 + (runFrame ? 1.7f : 0.9f), y + 1, b, run);
						} else {
							m.add(runFrame ? x0 : x0 + 0.3f, y, a, x0 + (runFrame ? 1.5f : 0.9f), y + 1, b, run);
						}
					}
					run = col;
					start = i;
					runGlow = g;
					runFrame = f;
				}
			}
		}
		m.add(2.9f, 3, -1.2f, x0 + 0.4f, 7, 1.2f, FRAME[realm][1]); // Halterung
		// zwei schwebende Splitter vor und hinter dem Schild
		for (int s = -1; s <= 1; s += 2) {
			float bob = (float) Math.sin(t * 0.08f + s) * 0.7f, z = s * (8.2f + 0.4f * (float) Math.sin(t * 0.05f));
			for (int k = 0; k < 5; k++) {
				float in = s * (k < 3 ? k : 4 - k) * 0.8f;
				m.glow(x0 + 0.3f, 2.4f + k * 1.1f + bob, z + in - 0.5f, x0 + 1.1f, 3.5f + k * 1.1f + bob, z + in + 0.5f, PORTAL[realm][k == 2 ? 4 : 3]);
			}
		}
		m.submit(sink, pose);
	}

	// ---------- Runen ----------

	/** Runen, die um den Spieler aufsteigen und beim Laufen zurueckbleiben. */
	static void runes(int realm, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		for (int i = 0; i < 16; i++) {
			float at = t * 0.011f + Cosmetics.rnd(i * 5 + 1);
			int gen = (int) at;
			float life = at - gen, show = Math.min(1, Math.min(life, 1 - life) * 6);
			if (show < 0.05f) {
				continue;
			}
			int seed = i * 31 + gen * 101;
			double a = Cosmetics.rnd(seed) * Math.PI * 2 + life * 0.5;
			float r = 9.5f + Cosmetics.rnd(seed + 3) * 7;
			float x = (float) Math.cos(a) * r, z = (float) Math.sin(a) * r, y = 20 - Cosmetics.rnd(seed + 9) * 26 - life * 7;
			float drift = life * 1.6f;
			pose.pushPose();
			pose.translate((x + mo.windX * drift) / 16, (y + mo.windY * drift) / 16, (z + mo.windZ * drift) / 16);
			pose.mulPose(Axis.YP.rotation((float) (Math.PI / 2 - a)));
			float s = 0.42f * (0.6f + 0.4f * show);
			int c = Cosmetics.alpha(i % 4 == 0 ? PORTAL[realm][4] : RUNE[realm], show);
			Cosmetics.Mesh m = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
			for (int gy = 0; gy < 5; gy++) {
				for (int gx = 0; gx < 4; gx++) {
					if (lit(seed, gx, gy)) {
						int end = gx;
						while (lit(seed, end + 1, gy)) {
							end++;
						}
						m.glow((gx - 2) * s, (gy - 2.5f) * s, -0.06f, (end - 1) * s, (gy - 1.5f) * s, 0.06f, c);
						gx = end;
					}
				}
			}
			m.submit(sink, pose);
			pose.popPose();
		}
	}

	/** Kleine Portal-Funken, die von den Fluegeln zum Ansatz gezogen werden. */
	static void spark(int realm, Cosmetics.Mesh fx, int i, float life) {
		float x0 = 5 + Cosmetics.rnd(i * 7 + realm) * 11, y0 = -13 + Cosmetics.rnd(i * 11) * 25, k = 1 - life * life;
		fx.dot(1 + x0 * k, 1 + y0 * k, 1.1f + (float) Math.sin(life * 3) * 1.5f, 0.3f * (1 - life * 0.6f), Cosmetics.alpha(PORTAL[realm][3 + i % 3], Math.min(1, life * 5) * (1 - life * 0.5f)), true);
	}
}
