package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Fire Dragon und Ice Dragon Set (gleiche Formen, andere Farben und Teilchen) und Sunwing Set: Kopf, Schuhe, Aura, Begleiter.
 * Fluegel und Umhaenge malt {@link WingsMyth}. Einheit: Pixel, y zeigt nach unten, vorn ist -z.
 */
final class CosmeticsMyth {
	private static final int ALL = 63;
	private static final int CREAM = 0xFFFFF3D6, HONEY = 0xFFFFB84A, CORAL = 0xFFE9683C, GOLD = 0xFFF0BC4E, BROWN = 0xFF7A4A2C;

	private CosmeticsMyth() {}

	/** Farben eines Drachen: Haut dunkel/mittel/hell, Bauch, Horn unten/oben, Glut dunkel/mittel/hell. */
	private record Pal(boolean ice, int dark, int skin, int lit, int belly, int horn, int tip, int deep, int glow, int hot) {}

	private static final Pal FIRE = new Pal(false, 0xFF2A0F18, 0xFF6E1F22, 0xFFA8362A, 0xFFF0A04A, 0xFF3A2026, 0xFFF3D9AE, 0xFF9A2410, 0xFFFF7A1E, 0xFFFFE89A);
	private static final Pal ICE = new Pal(true, 0xFF12234E, 0xFF2C66AE, 0xFF62B4E6, 0xFFDDF6FF, 0xFF2A5C9C, 0xFFF2FFFF, 0xFF1C5AA0, 0xFF5CCDF4, 0xFFF2FFFF);

	private static Pal pal(String id) {
		return id.startsWith("ice_") ? ICE : FIRE;
	}

	static boolean mine(String id) {
		return id.startsWith("fire_") || id.startsWith("ice_") || id.startsWith("sun_");
	}

	private static float s(double x) {
		return (float) Math.sin(x);
	}

	private static float c(double x) {
		return (float) Math.cos(x);
	}

	private static float c01(float x) {
		return Math.max(0, Math.min(1, x));
	}

	private static float rnd(int i) {
		return WingShapes.rnd(i);
	}

	private static int mix(int a, int b, float f) {
		return Cosmetics.mix(a, b, c01(f));
	}

	private static final Map<String, Soft> FIXED = new HashMap<>();

	private static Soft fixed(String key, Supplier<Soft> build) {
		return FIXED.computeIfAbsent(Cosmetics.tag(key), k -> build.get());
	}

	/** Zweiseitiges Viereck; das Licht faellt auf beiden Seiten von oben ein, sonst wirken duenne Flaechen grau. */
	private static void sheet(Soft m, float[] a, float[] b, float[] q, float[] d, int ca, int cb, int cc, int cd, boolean glow) {
		lit(m, a, b, q, d, ca, cb, cc, cd, glow);
		lit(m, d, q, b, a, cd, cc, cb, ca, glow);
	}

	private static void lit(Soft m, float[] a, float[] b, float[] q, float[] d, int ca, int cb, int cc, int cd, boolean glow) {
		float ux = q[0] - a[0], uy = q[1] - a[1], uz = q[2] - a[2], wx = d[0] - b[0], wy = d[1] - b[1], wz = d[2] - b[2];
		float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (l < 1e-6f) {
			return;
		}
		nx /= l;
		ny /= l;
		nz /= l;
		float ox = nx * 0.04f, oy = ny * 0.04f, oz = nz * 0.04f; // beide Seiten liegen nicht genau aufeinander
		ny -= 1;
		l = Math.max(0.01f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
		nx /= l;
		ny /= l;
		nz /= l;
		m.corner(a[0] + ox, a[1] + oy, a[2] + oz, nx, ny, nz, ca, glow).corner(b[0] + ox, b[1] + oy, b[2] + oz, nx, ny, nz, cb, glow).corner(q[0] + ox, q[1] + oy, q[2] + oz, nx, ny, nz, cc, glow).corner(d[0] + ox, d[1] + oy, d[2] + oz, nx, ny, nz, cd, glow);
	}

	/** Funke oder Schneeflocke. */
	private static void spark(Soft m, Pal p, float x, float y, float z, float k, float life) {
		if (k > 0.02f) {
			m.ball(x, y, z, k, p.ice ? k * 0.75f : k * 1.3f, k, 5, 4, true, (u, v) -> mix(p.hot, p.glow, life));
		}
	}

	// ---------- Kopf (y -8..0, x/z -4..4) ----------

	static boolean hat(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		switch (id) {
			case "fire_horns", "ice_horns" -> {
				Pal p = pal(id);
				fixed(id, () -> horns(p)).submit(sink, pose, light);
				mo.mesh(id, () -> {
					Soft m = new Soft(Cosmetics.FULL_BRIGHT);
					for (int sd = -1; sd <= 1; sd += 2) {
						for (int i = 0; i < 4; i++) { // Glut weht von den Hornspitzen, Eis rieselt
							float life = (t * 0.035f + i / 4f + sd * 0.13f + 1) % 1f, k = 0.3f * s(life * Math.PI);
							spark(m, p, sd * (5.6f + 0.6f * s(t * 0.1 + i * 2)) + mo.windX * life, p.ice ? -16.5f + life * 9 : -17f - life * 5, 2.2f + life * 1.5f + mo.windZ * life, k, life);
						}
					}
					return m;
				}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
			}
			case "sun_tiara" -> {
				fixed(id, CosmeticsMyth::tiara).submit(sink, pose, light);
				mo.mesh(id, () -> {
					Soft m = new Soft(light);
					float flap = 0.42f + 0.3f * s(t * 0.16) + 0.12f * s(t * 0.05);
					for (int sd = -1; sd <= 1; sd += 2) {
						petalWing(m, sd * 3.9f, -8.7f, -1.6f, sd, flap, 1f, false);
						float w = 0.35f * s(t * 0.09 + sd) + mo.windZ * 0.5f; // Fuehler wippen
						m.tube(new float[]{sd * 0.8f, -8.9f, -4.6f, sd * 1.5f, -11.6f, -5.3f + w * 0.3f, sd * 2.7f, -13.6f, -5f + w * 0.7f, sd * 3.9f, -13.9f, -4.6f + w}, new float[]{0.17f, 0.15f, 0.13f, 0.1f}, new int[]{BROWN, BROWN, 0xFFA56B3C, GOLD}, 5, false);
						m.ball(sd * 4.05f, -13.8f, -4.5f + w, 0.42f, 0.42f, 0.42f, 8, 6, true, (u, v) -> mix(0xFFFFF6D8, HONEY, v));
					}
					return m;
				}).submit(sink, pose, light);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Zwei grosse Hoerner, Kamm aus Stacheln, Stirnplatte und gefaecherte Ohren. */
	private static Soft horns(Pal p) {
		Soft m = new Soft(0);
		// Stirnplatte: ueberlappende Schuppen, umlaufend
		for (int r = 0; r < 2; r++) {
			int n = 18;
			for (int i = 0; i < n; i++) {
				double a = (i + r * 0.5) * Math.PI * 2 / n;
				float q = (4.75f + 0.12f * r) / (float) Math.pow(Math.pow(Math.abs(c(a)), 5) + Math.pow(Math.abs(s(a)), 5), 0.2);
				int k = i;
				m.ball(c(a) * q, -7.1f - r * 0.95f, s(a) * q, 0.95f, 0.82f, 0.95f, 8, 6, false, (u, v) -> mix(mix(p.lit, p.skin, rnd(k) * 0.8f), p.dark, v * 1.1f - 0.1f));
			}
		}
		m.rounded(new float[]{-4.5f, -8.9f, -4.5f}, new float[]{4.5f, -7.9f, 4.5f}, 0.5f, ALL, ALL, false, y -> p.dark);
		for (int i = 0; i < 5; i++) { // Kamm von der Stirn nach hinten
			float z = -4.2f + i * 2.1f, h = i == 1 || i == 2 ? 3.2f : 2.3f;
			m.tube(new float[]{0, -8.4f, z, 0, -8.8f - h * 0.55f, z + 0.5f, 0, -8.8f - h, z + 1.6f}, new float[]{0.75f, 0.5f, 0.05f}, new int[]{p.skin, p.ice ? p.glow : p.deep, p.ice ? p.tip : p.glow}, 7, false);
		}
		// Juwel auf der Stirn
		m.ball(0, -7.9f, -5.25f, 0.95f, 1.15f, 0.5f, 10, 8, false, (u, v) -> mix(0xFFE8C46A, 0xFF9A6A24, v));
		m.ball(0, -7.9f, -5.55f, 0.62f, 0.8f, 0.42f, 10, 8, true, (u, v) -> mix(p.hot, p.glow, v * 1.3f));
		for (int sd = -1; sd <= 1; sd += 2) {
			// Hoerner: nach hinten, aussen, hoch
			m.tube(new float[]{sd * 3f, -8.6f, -1.8f, sd * 4.6f, -10.8f, -0.6f, sd * 6.1f, -12.6f, 1.6f, sd * 6.4f, -14.8f, 3f, sd * 5.4f, -17.4f, 2.6f}, new float[]{1.3f, 1.18f, 0.95f, 0.62f, 0.06f},
					new int[]{p.horn, p.horn, mix(p.horn, p.tip, 0.25f), mix(p.horn, p.tip, 0.6f), p.tip}, 10, false);
			for (int k = 0; k < 4; k++) { // gluehende Ringe
				float f = k / 3f, x = 3.9f + 2.3f * f, y = -9.9f - 3.2f * f, z = -1.2f + 3.2f * f, r = 1.3f - 0.36f * f;
				m.tube(new float[]{sd * (x - 0.1f), y + 0.1f, z - 0.05f, sd * (x + 0.1f), y - 0.1f, z + 0.1f}, new float[]{r, r}, new int[]{p.glow, p.glow}, 10, true);
			}
			m.tube(new float[]{sd * 4.2f, -8.3f, 0.6f, sd * 6f, -9f, 2.4f, sd * 6.6f, -10.4f, 4.4f}, new float[]{0.75f, 0.5f, 0.05f}, new int[]{p.horn, mix(p.horn, p.tip, 0.4f), p.tip}, 8, false);
			// Ohrfaecher: drei Strahlen mit Haut
			float[] base = {sd * 4.5f, -6.3f, -0.4f};
			float[][] ray = {{sd * 7.6f, -8f, 1.6f}, {sd * 8.4f, -5.8f, 2.2f}, {sd * 7f, -3.9f, 2f}};
			for (int k = 0; k < 2; k++) {
				float[] a = ray[k], b = ray[k + 1], mid = {(a[0] + b[0]) / 2 - sd * 0.7f, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2 - 0.2f};
				int in = p.ice ? p.skin : p.deep, out = p.ice ? p.hot : p.glow;
				sheet(m, base, a, mid, base, in, out, out, in, false);
				sheet(m, base, mid, b, base, in, out, out, in, false);
			}
			for (float[] q : ray) {
				m.tube(new float[]{base[0], base[1], base[2], q[0], q[1], q[2]}, new float[]{0.3f, 0.06f}, new int[]{p.dark, p.tip}, 6, false);
			}
		}
		if (p.ice) { // Eiskristalle wachsen zwischen den Hoernern
			for (int i = 0; i < 6; i++) {
				float x = (i - 2.5f) * 1.25f, h = 1.6f + 1.5f * rnd(i + 3), z = -2.6f + 4 * rnd(i + 8);
				m.tube(new float[]{x, -8.6f, z, x * 1.1f, -8.6f - h * 0.6f, z, x * 1.25f, -8.6f - h, z}, new float[]{0.5f, 0.42f, 0.04f}, new int[]{0xFF4E9ED8, 0xFFA9E6FA, 0xFFFFFFFF}, 5, false);
			}
		}
		return m;
	}

	private static Soft tiara() {
		Soft m = new Soft(0);
		int n = 28;
		float[] p = new float[(n + 1) * 3], r = new float[n + 1];
		int[] col = new int[n + 1];
		for (int i = 0; i <= n; i++) {
			double a = i * Math.PI * 2 / n;
			float q = 4.65f / (float) Math.pow(Math.pow(Math.abs(c(a)), 5) + Math.pow(Math.abs(s(a)), 5), 0.2), front = c01(-s(a));
			p[i * 3] = c(a) * q;
			p[i * 3 + 1] = -7.1f - 1.5f * front * front;
			p[i * 3 + 2] = s(a) * q;
			r[i] = 0.3f;
			col[i] = i % 2 == 0 ? 0xFFFFDE86 : 0xFFC98D2E;
		}
		m.tube(p, r, col, 7, false);
		for (int i = -3; i <= 3; i++) { // Strahlen wie eine aufgehende Sonne
			float h = 3.1f - 0.55f * Math.abs(i), x = i * 0.95f, tx = i * 1.5f;
			m.tube(new float[]{x, -8.3f + Math.abs(i) * 0.14f, -4.75f, tx, -8.5f - h, -4.9f}, new float[]{0.3f, 0.05f}, new int[]{GOLD, 0xFFFFEDB0}, 6, false);
		}
		m.dome(0, -8.1f, -4.85f, 1.15f, 1.15f, 0.5f, 12, 5, 0.5f, false, (u, v) -> mix(0xFFFFE9A6, GOLD, v));
		m.ball(0, -8.35f, -5.25f, 0.68f, 0.68f, 0.4f, 10, 8, true, (u, v) -> mix(0xFFFFE0A0, CORAL, v * 1.2f));
		for (int sd = -1; sd <= 1; sd += 2) {
			for (int k = 0; k < 3; k++) { // kleine Blueten am Reif
				float x = sd * (2.6f + k * 1.05f), y = -7.9f + k * 0.35f, z = k == 2 ? -3.9f : -4.95f;
				for (int b = 0; b < 5; b++) {
					double a = b * Math.PI * 2 / 5 + k;
					m.ball(x + c(a) * 0.46f, y + s(a) * 0.46f, z, 0.34f, 0.34f, 0.2f, 6, 5, false, (u, v) -> mix(0xFFFFFFFF, 0xFFFFD9B0, v));
				}
				m.ball(x, y, z - 0.16f, 0.24f, 0.24f, 0.18f, 6, 5, false, (u, v) -> CORAL);
			}
		}
		return m;
	}

	/** Kleiner Sunwing-Fluegel aus Flaechen: Ansatz (x, y, z), Seite, Oeffnung in Bogenmass, Groesse. */
	private static void petalWing(Soft m, float x, float y, float z, int sd, float open, float size, boolean glow) {
		float ux = sd * c(open), uz = s(open);
		float[][] up = {{0, 0}, {0.6f, -2.6f}, {2.6f, -4.9f}, {4.6f, -5.6f}, {5.2f, -3.8f}, {4.4f, -1.6f}, {2.2f, -0.2f}}, lo = {{0, 0}, {2.4f, -0.1f}, {3.9f, 1.1f}, {3.7f, 2.8f}, {2.4f, 3.5f}, {1f, 2.3f}};
		for (int w = 0; w < 2; w++) {
			float[][] p = w == 0 ? up : lo;
			float cx = 0, cy = 0;
			for (float[] q : p) {
				cx += q[0] / p.length;
				cy += q[1] / p.length;
			}
			for (int ring = 0; ring < 3; ring++) { // Rand, Creme, Honig-Zelle
				float k = ring == 0 ? 1 : ring == 1 ? 0.84f : 0.48f, off = 0.05f * ring;
				int a = ring == 0 ? 0xFFB0703C : ring == 1 ? 0xFFFFF0CC : CORAL, b = ring == 0 ? 0xFFB0703C : ring == 1 ? CREAM : HONEY;
				for (int i = 0; i < p.length; i++) {
					float[] q = p[i], n = p[(i + 1) % p.length];
					for (int f = -1; f <= 1; f += 2) {
						float[] o = at(x, y, z, ux, uz, size, cx, cy, f * off), e = at(x, y, z, ux, uz, size, cx + (q[0] - cx) * k, cy + (q[1] - cy) * k, f * off), g = at(x, y, z, ux, uz, size, cx + (n[0] - cx) * k, cy + (n[1] - cy) * k, f * off);
						float nx = -uz * f * 0.7f, nz = ux * f * 0.7f; // zur jeweiligen Seite und nach oben
						m.corner(o[0], o[1], o[2], nx, -0.71f, nz, b, glow).corner(e[0], e[1], e[2], nx, -0.71f, nz, a, glow).corner(g[0], g[1], g[2], nx, -0.71f, nz, a, glow).corner(o[0], o[1], o[2], nx, -0.71f, nz, b, glow);
					}
				}
			}
		}
	}

	private static float[] at(float x, float y, float z, float ux, float uz, float k, float u, float v, float off) {
		return new float[]{x + ux * u * k - uz * off, y + v * k, z + uz * u * k + ux * off};
	}

	// ---------- Schuhe (Bein: y 0..12) ----------

	static boolean shoe(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light, int side) {
		switch (id) {
			case "fire_claws", "ice_claws" -> {
				Pal p = pal(id);
				fixed(id, () -> claws(p)).submit(sink, pose, light);
				Soft m = new Soft(Cosmetics.FULL_BRIGHT);
				for (int i = 0; i < 6; i++) {
					double a = i * Math.PI / 3 + 0.4;
					if (p.ice) { // Reif kriecht ueber den Boden
						float h = 0.9f + 0.5f * rnd(i) + 0.15f * s(t * 0.08 + i);
						m.tube(new float[]{c(a) * 2.5f, 12.1f, s(a) * 2.8f - 0.4f, c(a) * 3.3f, 12.1f - h, s(a) * 3.6f - 0.4f}, new float[]{0.42f, 0.04f}, new int[]{p.glow, p.hot}, 5, true);
					} else {
						float h = 1.1f + 0.8f * Math.abs(s(t * 0.2 + i * 2.4 + side));
						m.tube(new float[]{c(a) * 2.7f, 12f, s(a) * 3f - 0.4f, c(a) * 2.9f, 12f - h * 0.55f, s(a) * 3.2f - 0.4f, c(a) * 2.8f + 0.2f * s(t * 0.3 + i), 12f - h * 1.3f, s(a) * 3f - 0.4f}, new float[]{0.5f, 0.36f, 0.04f}, new int[]{p.deep, p.glow, p.hot}, 6, true);
					}
				}
				m.submit(sink, pose, Cosmetics.FULL_BRIGHT);
			}
			case "sun_boots" -> {
				fixed(id, CosmeticsMyth::sunBoot).submit(sink, pose, light);
				Soft m = new Soft(light);
				petalWing(m, side * -2.6f, 8.6f, 0.9f, -side, 0.75f + 0.3f * s(t * 0.18), 0.52f, false);
				m.submit(sink, pose, light);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private static Soft claws(Pal p) {
		Soft m = new Soft(0);
		m.rounded(new float[]{-2.35f, 5.6f, -2.35f}, new float[]{2.35f, 11.6f, 2.35f}, 0.5f, ALL, ALL, false, y -> mix(p.skin, p.dark, (float) (y - 5.6) / 5));
		m.rounded(new float[]{-2.6f, 9.9f, -3.5f}, new float[]{2.6f, 12.2f, 2.6f}, 0.7f, ALL, ALL, false, y -> mix(p.skin, p.dark, (float) (y - 9.9) / 2.2f));
		for (int r = 0; r < 4; r++) { // Schuppenreihen, vorn heller
			for (int i = 0; i < 10; i++) {
				double a = (i + (r % 2) * 0.5) * Math.PI * 2 / 10;
				float q = 2.5f / (float) Math.pow(Math.pow(Math.abs(c(a)), 4) + Math.pow(Math.abs(s(a)), 4), 0.25);
				int k = i + r * 10;
				m.ball(c(a) * q, 6.2f + r * 1.05f, s(a) * q, 0.85f, 0.75f, 0.85f, 7, 5, false, (u, v) -> mix(mix(p.lit, p.skin, rnd(k)), p.dark, v * 1.1f - 0.1f));
			}
		}
		for (int k = 0; k < 2; k++) { // Stacheln hinten
			m.tube(new float[]{0, 6.6f + k * 2.3f, 2.5f, 0, 6.3f + k * 2.3f, 3.6f, 0, 5.3f + k * 2.3f, 4.6f}, new float[]{0.6f, 0.4f, 0.05f}, new int[]{p.horn, mix(p.horn, p.tip, 0.4f), p.tip}, 7, false);
		}
		for (int k = -1; k <= 1; k++) { // Zehen mit Krallen
			m.ball(k * 1.6f, 11.2f, -3.3f, 0.95f, 0.85f, 1.1f, 9, 7, false, (u, v) -> mix(p.lit, p.dark, v));
			m.tube(new float[]{k * 1.65f, 11f, -4.1f, k * 1.75f, 11.1f, -5f, k * 1.75f, 12.1f, -5.8f}, new float[]{0.5f, 0.4f, 0.05f}, new int[]{p.horn, mix(p.horn, p.tip, 0.5f), p.tip}, 7, false);
		}
		for (int k = 0; k < 3; k++) { // glimmende Risse
			m.tube(new float[]{-0.7f + k * 0.7f, 9.7f, -3.1f - k * 0.05f, -0.4f + k * 0.5f, 10.5f, -3.55f}, new float[]{0.16f, 0.1f}, new int[]{p.glow, p.hot}, 5, true);
		}
		return m;
	}

	private static Soft sunBoot() {
		Soft m = new Soft(0);
		m.rounded(new float[]{-2.35f, 6.4f, -2.35f}, new float[]{2.35f, 11.4f, 2.35f}, 0.5f, ALL, ALL, false, y -> mix(CREAM, 0xFFF2C893, (float) (y - 6.4) / 5));
		m.rounded(new float[]{-2.5f, 9.8f, -3.5f}, new float[]{2.5f, 11.7f, 2.5f}, 0.6f, ALL, ALL, false, y -> mix(0xFFFFEBC6, 0xFFE9A86A, (float) (y - 9.8) / 2));
		m.rounded(new float[]{-2.65f, 11.5f, -3.65f}, new float[]{2.65f, 12.25f, 2.65f}, 0.25f, ALL, ALL, false, y -> 0xFFC9842E);
		for (int i = 0; i < 10; i++) { // Kragen aus Blaettern
			double a = i * Math.PI / 5;
			float x = c(a) * 2.5f, z = s(a) * 2.5f;
			int leaf = i % 2 == 0 ? HONEY : 0xFFFFF0CC;
			m.ball(x * 1.08f, 6.5f, z * 1.08f, 0.85f, 1.15f, 0.85f, 8, 6, false, (u, v) -> mix(leaf, CORAL, v * 0.9f - 0.1f));
		}
		m.tube(new float[]{-1.7f, 8.3f, -2.5f, 0, 8.9f, -2.75f, 1.7f, 8.3f, -2.5f}, new float[]{0.2f, 0.22f, 0.2f}, new int[]{GOLD, 0xFFFFE7A0, GOLD}, 6, false);
		m.ball(0, 9f, -2.85f, 0.6f, 0.6f, 0.35f, 9, 7, true, (u, v) -> mix(0xFFFFE0A0, CORAL, v * 1.2f));
		return m;
	}

	// ---------- Auren (Koerpermitte y = 6, Boden y = 24) ----------

	static boolean aura(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		Supplier<Soft> made = switch (id) {
			case "fire_serpent", "ice_serpent" -> () -> serpent(pal(id), t);
			case "sun_dust" -> () -> dust(t);
			default -> null;
		};
		if (made == null) {
			return false;
		}
		mo.mesh(id, made).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		return true;
	}

	/** Bahn des Schlangendrachen: er windet sich um den Spieler und steigt dabei auf und ab. */
	private static float[] path(double a) {
		float r = 12.2f + 1.2f * s(a * 2.3);
		return new float[]{c(a) * r, 7 + 8.5f * s(a * 0.5) + 1.1f * s(a * 3), s(a) * r};
	}

	private static Soft serpent(Pal p, float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		double head = t * 0.055;
		int n = Cosmetics.blocky ? 26 : 40;
		float[] q = new float[(n + 1) * 3], r = new float[n + 1];
		int[] col = new int[n + 1];
		for (int i = 0; i <= n; i++) {
			float f = i / (float) n;
			float[] a = path(head - f * 4.6);
			System.arraycopy(a, 0, q, i * 3, 3);
			r[i] = 1.15f * (0.72f + 0.45f * s(Math.min(1, f * 5) * 1.6)) * (1 - 0.93f * f * f);
			float pulse = 0.5f + 0.5f * s(i * 0.75 - t * 0.28);
			col[i] = Cosmetics.alpha(mix(mix(i % 2 == 0 ? p.dark : p.lit, p.glow, 0.1f + 0.75f * pulse), p.hot, pulse * pulse * pulse * 0.6f), 1 - 0.55f * f * f);
		}
		m.tube(q, r, col, 9, true);
		float[] low = q.clone(), thin = r.clone();
		int[] under = new int[n + 1];
		for (int i = 0; i <= n; i++) { // dunkler Bauch: so wirkt der Koerper rund
			low[i * 3 + 1] += r[i] * 0.34f;
			thin[i] = r[i] * 0.84f;
			under[i] = mix(col[i], p.dark, i % 2 == 0 ? 0.75f : 0.5f) & 0xFFFFFF | col[i] & 0xFF000000;
		}
		m.tube(low, thin, under, 8, true);
		for (int i = 2; i < n - 2; i += 2) { // Rueckenkamm
			float x = q[i * 3], y = q[i * 3 + 1], z = q[i * 3 + 2], h = r[i] + 1.3f * (1 - i / (float) n), bx = q[i * 3 + 3], by = q[i * 3 + 4], bz = q[i * 3 + 5];
			m.tube(new float[]{x, y - r[i] * 0.7f, z, x + (bx - x) * 0.8f, y - h + (by - y) * 0.8f, z + (bz - z) * 0.8f}, new float[]{0.42f, 0.04f}, new int[]{p.glow, p.hot}, 5, true);
		}
		// Kopf schaut die Bahn entlang
		float[] h = path(head), o = path(head + 0.12);
		float fx = o[0] - h[0], fy = o[1] - h[1], fz = o[2] - h[2], l = Math.max(0.01f, (float) Math.sqrt(fx * fx + fy * fy + fz * fz));
		fx /= l;
		fy /= l;
		fz /= l;
		float sl = Math.max(0.01f, (float) Math.hypot(fx, fz)), sx = -fz / sl, sz = fx / sl, jaw = 0.35f + 0.35f * Math.max(0, s(t * 0.09));
		m.ball(h[0] + fx * 0.5f, h[1] + fy * 0.5f, h[2] + fz * 0.5f, 1.65f, 1.4f, 1.65f, 12, 9, true, (u, v) -> mix(mix(p.glow, p.hot, 0.35f), p.deep, v));
		m.tube(new float[]{h[0] + fx, h[1] + fy - 0.1f, h[2] + fz, h[0] + fx * 3.6f, h[1] + fy * 3.6f - 0.15f, h[2] + fz * 3.6f}, new float[]{1.05f, 0.5f}, new int[]{mix(p.glow, p.skin, 0.3f), p.glow}, 8, true);
		m.tube(new float[]{h[0] + fx, h[1] + fy + 0.6f, h[2] + fz, h[0] + fx * 3f, h[1] + fy * 3f + 0.6f + jaw, h[2] + fz * 3f}, new float[]{0.7f, 0.32f}, new int[]{p.deep, p.skin}, 7, true);
		for (int sd = -1; sd <= 1; sd += 2) {
			m.ball(h[0] + fx * 1.2f + sx * sd * 1.15f, h[1] + fy * 1.2f - 0.55f, h[2] + fz * 1.2f + sz * sd * 1.15f, 0.42f, 0.42f, 0.42f, 7, 5, true, (u, v) -> p.ice ? 0xFF0A1C40 : 0xFF1C0608);
			m.ball(h[0] + fx * 1.45f + sx * sd * 1.35f, h[1] + fy * 1.45f - 0.62f, h[2] + fz * 1.45f + sz * sd * 1.35f, 0.2f, 0.2f, 0.2f, 6, 5, true, (u, v) -> 0xFFFFFFFF);
			m.tube(new float[]{h[0] + sx * sd * 0.9f, h[1] - 1f, h[2] + sz * sd * 0.9f, h[0] - fx * 1.8f + sx * sd * 1.6f, h[1] - 2.2f, h[2] - fz * 1.8f + sz * sd * 1.6f, h[0] - fx * 3.2f + sx * sd * 1.5f, h[1] - 3.3f, h[2] - fz * 3.2f + sz * sd * 1.5f}, new float[]{0.5f, 0.34f, 0.04f}, new int[]{p.horn, p.tip, p.hot}, 7, true);
			float w = 0.5f * s(t * 0.15 + sd); // Barthaare wehen
			m.tube(new float[]{h[0] + fx * 3.2f + sx * sd * 0.4f, h[1] + fy * 3.2f, h[2] + fz * 3.2f + sz * sd * 0.4f, h[0] + fx * 1.4f + sx * sd * 2.4f, h[1] + 0.5f + w, h[2] + fz * 1.4f + sz * sd * 2.4f, h[0] - fx * 2f + sx * sd * 2.9f, h[1] + 0.9f - w, h[2] - fz * 2f + sz * sd * 2.9f}, new float[]{0.16f, 0.12f, 0.03f}, new int[]{p.hot, p.glow, p.glow}, 5, true);
		}
		for (int i = 0; i < 18; i++) { // Atem und Spur
			float life = (t * (0.02f + 0.012f * rnd(i)) + rnd(i + 30)) % 1f;
			float[] a = path(head - (i % 3 == 0 ? -0.35 - life * 0.25 : rnd(i + 9) * 4.4));
			spark(m, p, a[0] + (rnd(i + 50) - 0.5f) * 2.4f, a[1] + (p.ice ? life * 5 : -life * 5), a[2] + (rnd(i + 70) - 0.5f) * 2.4f, 0.34f * s(life * Math.PI), life);
		}
		if (p.ice) { // Reif-Stern am Boden
			for (int i = 0; i < 6; i++) {
				double a = i * Math.PI / 3 + t * 0.004;
				arm(m, a, 0, 10.5f, p);
				for (int k = 1; k <= 3; k++) {
					for (int sd = -1; sd <= 1; sd += 2) {
						float d = 2.6f + k * 2.1f, x = c(a) * d, z = s(a) * d, e = 2.4f - k * 0.35f;
						m.tube(new float[]{x, 23.75f, z, x + c(a + sd * 1.05) * e, 23.75f, z + s(a + sd * 1.05) * e}, new float[]{0.15f, 0.04f}, new int[]{Cosmetics.alpha(p.glow, 0.75f), Cosmetics.alpha(p.hot, 0.9f)}, 4, true);
					}
				}
			}
		} else { // Glutring mit kleinen Flammen
			for (int i = 0; i < 18; i++) {
				double a = i * Math.PI / 9 - t * 0.01;
				float h2 = 1f + 1.9f * (float) Math.pow(0.5 + 0.5 * s(t * 0.16 + i * 2.7), 2), x = c(a) * 10.5f, z = s(a) * 10.5f;
				m.tube(new float[]{x, 23.9f, z, x, 23.9f - h2 * 0.5f, z, x * 0.97f, 23.9f - h2 * 1.2f, z * 0.97f}, new float[]{0.66f, 0.46f, 0.05f}, new int[]{Cosmetics.alpha(p.deep, 0.85f), p.glow, p.hot}, 6, true);
			}
		}
		return m;
	}

	private static void arm(Soft m, double a, float from, float to, Pal p) {
		m.tube(new float[]{c(a) * from, 23.75f, s(a) * from, c(a) * to, 23.75f, s(a) * to}, new float[]{0.24f, 0.05f}, new int[]{Cosmetics.alpha(p.glow, 0.8f), p.hot}, 5, true);
	}

	/** Zwei Baender aus Goldstaub drehen sich um den Spieler, kleine Sunwings tanzen dazwischen. */
	private static Soft dust(float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int b = 0; b < 2; b++) {
			int col = b == 0 ? HONEY : CORAL;
			for (int i = 0; i < 44; i++) {
				float f = i / 44f, y = 23 - f * 30, r = 10.8f + 1.3f * s(f * 9 + t * 0.03), tw = 0.55f + 0.45f * s(t * 0.18 + i * 1.7);
				double a = f * 7.5 + b * Math.PI + t * 0.028;
				float k = (0.16f + 0.2f * tw) * s(f * Math.PI), j = 0.7f * (rnd(i + b * 50) - 0.5f);
				if (k > 0.03f) {
					m.ball(c(a) * (r + j), y + j, s(a) * (r + j), k, k, k, 5, 4, true, (u, v) -> mix(0xFFFFF8DC, col, 0.2f + 0.6f * f));
				}
			}
		}
		for (int i = 0; i < 6; i++) { // Falter
			double a = i * Math.PI / 3 - t * (0.014 + 0.004 * (i % 3));
			float r = 11.5f + 2 * s(t * 0.03 + i * 2), y = 1 + 15 * rnd(i + 4) + 2.2f * s(t * 0.05 + i * 1.9), x = c(a) * r, z = s(a) * r, flap = 0.25f + 0.95f * Math.abs(s(t * 0.28 + i * 1.3)), size = 0.42f + 0.1f * rnd(i);
			for (int sd = -1; sd <= 1; sd += 2) {
				petalWing(m, x + sd * 0.1f, y, z, sd, flap, size, true);
			}
			m.tube(new float[]{x, y - 0.9f, z, x, y + 1f, z}, new float[]{0.16f, 0.1f}, new int[]{BROWN, BROWN}, 5, true);
		}
		int n = 24;
		for (int i = 0; i < n; i++) { // Sonnenkreis am Boden
			double a = i * Math.PI * 2 / n + t * 0.006;
			float in = 8.6f, out = i % 2 == 0 ? 11.6f + 0.5f * s(t * 0.1 + i) : 10f;
			m.tube(new float[]{c(a) * in, 23.75f, s(a) * in, c(a) * out, 23.75f, s(a) * out}, new float[]{0.34f, 0.05f}, new int[]{Cosmetics.alpha(HONEY, 0.8f), Cosmetics.alpha(0xFFFFF0B8, 0.9f)}, 5, true);
			double e = a + Math.PI * 2 / n;
			m.tube(new float[]{c(a) * 8.2f, 23.75f, s(a) * 8.2f, c(e) * 8.2f, 23.75f, s(e) * 8.2f}, new float[]{0.16f, 0.16f}, new int[]{Cosmetics.alpha(0xFFFFE6A0, 0.8f), Cosmetics.alpha(0xFFFFE6A0, 0.8f)}, 4, true);
		}
		return m;
	}

	// ---------- Begleiter (stehen bei y = 0, schauen nach -z) ----------

	static boolean pet(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		float move = c01(Math.abs(mo.windZ) * 0.35f + Math.abs(mo.windX) * 0.3f);
		switch (id) {
			case "fire_whelp", "ice_whelp" -> whelp(pal(id), pose, sink, t, light, move);
			case "sun_moth" -> moth(pose, sink, t, light, move);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Drachenbaby: grosser Kopf, runder Bauch, schlagende Fluegel; speit ab und zu Feuer oder Eis. */
	private static void whelp(Pal p, PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		Soft m = new Soft(light), g = new Soft(Cosmetics.FULL_BRIGHT);
		float y = -3.6f + 0.35f * s(t * 0.16), lean = 0.9f * move, turn = 0.35f * s(t * 0.045), cyc = t % 170, blow = cyc > 130 ? s((cyc - 130) / 40 * Math.PI) : 0;
		Soft.Colour hide = (u, v) -> mix(mix(p.lit, p.skin, v * 1.5f), p.dark, v * 1.5f - 0.75f);
		m.ball(0, y, 0.6f, 1.6f, 1.75f, 1.8f, 14, 10, false, hide);
		m.ball(0, y + 0.15f, -0.25f, 1.2f, 1.4f, 1.2f, 12, 9, false, (u, v) -> mix(p.belly, mix(p.belly, p.skin, 0.45f), v));
		m.tube(new float[]{0, y - 0.8f, 0.1f, 0, y - 1.9f, -0.5f - lean * 0.3f}, new float[]{1f, 0.95f}, new int[]{p.skin, p.lit}, 9, false);
		float hx = turn, hy = y - 3f, hz = -0.9f - lean * 0.5f;
		m.ball(hx, hy, hz, 1.95f, 1.75f, 1.85f, 16, 11, false, hide);
		m.ball(hx + turn * 0.4f, hy + 0.55f, hz - 1.5f, 1.15f, 0.8f, 1.05f, 12, 9, false, (u, v) -> mix(p.lit, p.belly, v * 1.3f - 0.2f)); // Schnauze
		if (blow > 0.05f) {
			m.ball(hx + turn * 0.5f, hy + 1.1f, hz - 1.9f, 0.55f, 0.5f * blow, 0.5f, 8, 6, false, (u, v) -> p.dark);
		}
		boolean blink = t % 88 < 4 || blow > 0.6f;
		for (int sd = -1; sd <= 1; sd += 2) {
			float ex = hx + sd * 1.08f + turn * 0.3f;
			m.ball(ex, hy - 0.2f, hz - 1.38f, 0.62f, blink ? 0.1f : 0.7f, 0.4f, 10, 8, false, (u, v) -> blink ? p.dark : 0xFFFFFFFF);
			if (!blink) {
				g.ball(ex + turn * 0.25f, hy - 0.15f, hz - 1.62f, 0.44f, 0.54f, 0.26f, 9, 7, true, (u, v) -> mix(p.glow, p.hot, v));
				m.ball(ex + turn * 0.3f, hy - 0.15f, hz - 1.84f, 0.17f, 0.46f, 0.12f, 7, 6, false, (u, v) -> 0xFF120A10);
				m.ball(ex + turn * 0.3f - 0.17f, hy - 0.42f, hz - 1.9f, 0.13f, 0.13f, 0.08f, 5, 4, true, (u, v) -> 0xFFFFFFFF);
			}
			m.ball(hx + sd * 0.35f + turn * 0.5f, hy + 0.3f, hz - 2.45f, 0.13f, 0.1f, 0.1f, 5, 4, false, (u, v) -> p.dark);
			m.tube(new float[]{hx + sd * 1f, hy - 1.2f, hz + 0.3f, hx + sd * 1.5f, hy - 2.3f, hz + 1f, hx + sd * 1.4f, hy - 3.2f, hz + 1.9f}, new float[]{0.45f, 0.33f, 0.05f}, new int[]{p.horn, mix(p.horn, p.tip, 0.5f), p.tip}, 7, false);
			sheet(m, new float[]{hx + sd * 1.7f, hy - 0.5f, hz + 0.3f}, new float[]{hx + sd * 3.1f, hy - 1.3f, hz + 1.1f}, new float[]{hx + sd * 3f, hy - 0.1f, hz + 1.2f}, new float[]{hx + sd * 1.8f, hy + 0.4f, hz + 0.4f}, p.skin, p.glow, p.glow, p.skin, false);
			// Beine und Arme baumeln
			float sw = 0.3f * s(t * 0.16 + sd) + lean;
			m.ball(sd * 1.05f, y + 1.35f, 0.8f + sw * 0.4f, 0.65f, 0.85f, 0.75f, 9, 7, false, hide);
			m.ball(sd * 1.1f, y + 2.05f, 0.35f + sw * 0.6f, 0.52f, 0.36f, 0.8f, 9, 6, false, hide);
			m.tube(new float[]{sd * 1.2f, y - 0.5f, -0.5f, sd * 1.5f, y + 0.25f, -1.25f + sw * 0.3f}, new float[]{0.42f, 0.34f}, new int[]{p.skin, p.lit}, 7, false);
			for (int k = -1; k <= 1; k++) {
				m.ball(sd * 1.1f + k * 0.32f, y + 2.15f, -0.45f + sw * 0.6f, 0.12f, 0.12f, 0.24f, 5, 4, false, (u, v) -> p.tip);
			}
			// Fluegel: Arm, drei Finger, Haut dazwischen
			float a = 0.25f + 0.75f * s(t * (0.32 + 0.12 * move)), up = s(a), out = c(a);
			float[] b = {sd * 0.8f, y - 1f, 1.5f}, w = {sd * (0.8f + 2.5f * out), y - 1f - 2.5f * up - 0.8f, 1.9f};
			float[][] f = {{w[0] + sd * 2.9f * out, w[1] - 2.6f * up + 0.1f, 2.3f}, {w[0] + sd * 2.3f * out, w[1] - 1.2f * up + 1.9f, 2.7f}, {w[0] + sd * 0.4f * out, w[1] + 2.5f, 2.8f}, {sd * 0.7f, y + 0.5f, 2.2f}};
			for (int k = 0; k < 3; k++) {
				float[] q = f[k], r = f[k + 1], mid = {(q[0] + r[0]) / 2 * 0.86f + w[0] * 0.14f, (q[1] + r[1]) / 2 * 0.82f + w[1] * 0.18f, (q[2] + r[2]) / 2};
				int edge = p.ice ? p.hot : p.glow, in = p.ice ? p.skin : p.deep;
				sheet(m, w, q, mid, w, in, edge, mix(edge, in, 0.4f), in, false);
				sheet(m, w, mid, r, w, in, mix(edge, in, 0.4f), k == 2 ? in : edge, in, false);
			}
			sheet(m, b, w, f[3], b, p.skin, p.ice ? p.skin : p.deep, p.skin, p.skin, false);
			m.tube(new float[]{b[0], b[1], b[2], w[0], w[1], w[2]}, new float[]{0.4f, 0.28f}, new int[]{p.skin, p.lit}, 7, false);
			for (int k = 0; k < 3; k++) {
				m.tube(new float[]{w[0], w[1], w[2], f[k][0], f[k][1], f[k][2]}, new float[]{0.22f, 0.05f}, new int[]{p.lit, p.tip}, 5, false);
			}
		}
		for (int i = 0; i < 5; i++) { // Kamm
			float f = i / 4f, z = i < 2 ? hz + 0.2f + i * 0.9f : 0.6f + i * 0.45f, top = i < 2 ? hy - 1.65f + i * 0.25f : y - 1.75f + (i - 2) * 0.35f;
			m.tube(new float[]{i < 2 ? hx : 0, top + 0.3f, z, i < 2 ? hx : 0, top - 0.85f + f * 0.3f, z + 0.6f}, new float[]{0.34f, 0.04f}, new int[]{p.deep, p.glow}, 5, false);
		}
		int n = 7; // Schwanz schlaengelt
		float[] q = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			float f = i / (float) (n - 1);
			q[i * 3] = 1.5f * f * s(t * 0.13 - f * 3);
			q[i * 3 + 1] = y + 0.7f + 1.3f * s(f * 2.4) - f * 1.2f;
			q[i * 3 + 2] = 1.9f + f * (4.2f + lean);
			r[i] = 0.85f * (1 - f * 0.82f);
			col[i] = mix(p.skin, p.lit, f);
		}
		m.tube(q, r, col, 8, false);
		float tx = q[n * 3 - 3], ty = q[n * 3 - 2], tz = q[n * 3 - 1], fl = 0.85f + 0.15f * s(t * 0.5);
		if (p.ice) {
			for (int i = 0; i < 5; i++) { // Eisstern am Schwanz
				double a = i * Math.PI * 2 / 5 + t * 0.03;
				g.tube(new float[]{tx, ty, tz, tx + c(a) * 1.15f, ty + s(a) * 1.15f, tz + 0.35f}, new float[]{0.32f, 0.03f}, new int[]{p.glow, p.hot}, 5, true);
			}
		} else {
			g.tube(new float[]{tx, ty + 0.2f, tz, tx, ty - 0.7f * fl, tz + 0.2f, tx + 0.25f * s(t * 0.4), ty - 1.9f * fl, tz + 0.35f}, new float[]{0.55f, 0.5f, 0.04f}, new int[]{p.deep, p.glow, p.hot}, 8, true);
		}
		for (int i = 0; i < 9 && blow > 0.05f; i++) { // Atem
			float life = (t * 0.06f + i / 9f) % 1f, k = (0.2f + 0.5f * life) * s(life * Math.PI) * blow;
			spark(g, p, hx + turn * (0.5f + life * 2) + (rnd(i) - 0.5f) * 1.6f * life, hy + 0.8f + (rnd(i + 5) - 0.5f) * 1.6f * life, hz - 2.4f - life * 4.5f, k, life);
		}
		m.submit(sink, pose);
		g.submit(sink, pose);
	}

	/** Flauschiger Falter mit grossen Augen und Sunwing-Fluegeln. */
	private static void moth(PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		Soft m = new Soft(light), g = new Soft(Cosmetics.FULL_BRIGHT);
		float y = -3.8f + 0.5f * s(t * 0.12), turn = 0.25f * s(t * 0.05), flap = 0.1f + 0.85f * (0.5f + 0.5f * s(t * (0.34 + 0.15 * move)));
		for (int i = 0; i < 4; i++) { // Hinterleib, geringelt
			float f = i / 3f, k = 1.15f - 0.55f * f;
			int q = i;
			m.ball(0, y + 0.5f + f * 1.1f + move * f * -0.4f, 1f + f * 2.4f, k, k, 0.95f, 11, 8, false, (u, v) -> mix(q % 2 == 0 ? CREAM : HONEY, 0xFFD98A4A, v * 1.2f - 0.3f));
		}
		m.ball(0, y, 0f, 1.45f, 1.4f, 1.35f, 14, 10, false, (u, v) -> mix(0xFFFFFAEC, 0xFFF1CFA0, v));
		for (int i = 0; i < 14; i++) { // Pelzkragen
			double a = i * Math.PI * 2 / 14;
			float k = 0.62f + 0.16f * rnd(i);
			m.ball(c(a) * 1.25f, y - 0.35f + s(a) * 1.15f, -0.75f, k, k, 0.55f, 7, 5, false, (u, v) -> mix(0xFFFFFFFF, 0xFFFFDDB0, v));
		}
		float hy = y - 1.3f, hz = -1.35f;
		m.ball(turn, hy, hz, 1.6f, 1.45f, 1.4f, 14, 10, false, (u, v) -> mix(0xFFFFFBF0, 0xFFF6D8AC, v));
		boolean blink = t % 82 < 4;
		for (int sd = -1; sd <= 1; sd += 2) {
			float ex = turn * 1.3f + sd * 0.82f;
			m.ball(ex, hy, hz - 1.05f, 0.58f, blink ? 0.08f : 0.68f, 0.4f, 11, 8, false, (u, v) -> mix(0xFF3A1E18, 0xFF6E3A22, v));
			if (!blink) {
				m.ball(ex - 0.18f, hy - 0.26f, hz - 1.42f, 0.2f, 0.22f, 0.1f, 6, 5, true, (u, v) -> 0xFFFFFFFF);
				m.ball(ex + 0.16f, hy + 0.25f, hz - 1.4f, 0.1f, 0.1f, 0.08f, 5, 4, true, (u, v) -> 0xFFFFE2B0);
			}
			m.ball(turn * 1.3f + sd * 1.28f, hy + 0.62f, hz - 0.85f, 0.3f, 0.19f, 0.16f, 7, 5, false, (u, v) -> 0xFFFF9E84);
			float w = 0.25f * s(t * 0.14 + sd); // gefiederte Fuehler
			float[] an = {turn + sd * 0.55f, hy - 1.2f, hz - 0.3f, turn + sd * 1.25f, hy - 2.7f, hz - 0.8f + w * 0.4f, turn + sd * 2.5f, hy - 3.5f, hz - 0.9f + w};
			m.tube(an, new float[]{0.16f, 0.14f, 0.06f}, new int[]{0xFFB0703C, 0xFFC98D4E, GOLD}, 5, false);
			for (int k = 1; k <= 4; k++) {
				float f = k / 4f, ax = an[3] + (an[6] - an[3]) * f, ay = an[4] + (an[7] - an[4]) * f, az = an[5] + (an[8] - an[5]) * f;
				m.tube(new float[]{ax, ay, az, ax + sd * 0.25f, ay - 0.75f * (1.1f - f * 0.5f), az}, new float[]{0.1f, 0.03f}, new int[]{0xFFC98D4E, GOLD}, 4, false);
				m.tube(new float[]{ax, ay, az, ax + sd * 0.45f, ay + 0.6f * (1.1f - f * 0.5f), az}, new float[]{0.1f, 0.03f}, new int[]{0xFFC98D4E, GOLD}, 4, false);
			}
			petalWing(m, sd * 0.9f, y - 0.6f, 0.5f, sd, flap, 0.95f, false);
			for (int k = 0; k < 2; k++) {
				m.tube(new float[]{sd * 0.7f, y + 0.9f, -0.5f + k * 0.8f, sd * 1f, y + 1.75f, -0.9f + k * 0.9f + 0.2f * s(t * 0.15 + k)}, new float[]{0.2f, 0.16f}, new int[]{0xFFE8B988, BROWN}, 5, false);
			}
		}
		for (int i = 0; i < 8; i++) { // Goldstaub rieselt
			float life = (t * 0.02f + i / 8f) % 1f, k = 0.17f * s(life * Math.PI);
			g.ball((rnd(i) - 0.5f) * 7, y + life * 4.5f, 0.8f + (rnd(i + 9) - 0.5f) * 3 + move * life * 3, k, k, k, 5, 4, true, (u, v) -> mix(0xFFFFF8DC, HONEY, life));
		}
		m.submit(sink, pose);
		g.submit(sink, pose);
	}
}
