package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Soul Set (Knochen und blaues Seelenfeuer) und Forest Set (Blaetter, Moos, Gold): Kopf, Schuhe, Aura und Begleiter.
 * Die Fluegel malt {@link WingShapes}, die Umhaenge {@link CapeArt}. Einheit: Pixel, y zeigt nach unten, vorn ist -z.
 */
final class CosmeticsWild {
	private static final float PX = 1f / 16f;
	static final int BONE = 0xFFE9E2CC, BONE_DARK = 0xFF9C927A, SOUL = 0xFF35D6EE, SOUL_HOT = 0xFFD8FFFF, SOUL_DEEP = 0xFF0B5E86, COAL = 0xFF191C24;
	static final int LEAF = 0xFF4E9B3A, LEAF_DARK = 0xFF24562B, LEAF_HI = 0xFF9CD65A, BARK = 0xFF6B4A2E, BARK_DARK = 0xFF3D291B, GOLD = 0xFFF2C14E, BLOOM = 0xFFFFC9DC, FLY = 0xFFFFF08A;
	private static final int ALL = 63;

	private CosmeticsWild() {}

	private static float s(double x) {
		return (float) Math.sin(x);
	}

	private static float c(double x) {
		return (float) Math.cos(x);
	}

	private static float clamp01(float x) {
		return Math.max(0, Math.min(1, x));
	}

	private static float rnd(int i) {
		return WingShapes.rnd(i);
	}

	private static final Map<String, Soft> FIXED = new HashMap<>();

	private static Soft fixed(String key, Supplier<Soft> build) {
		return FIXED.computeIfAbsent(Cosmetics.tag(key), k -> build.get());
	}

	// ---------- Kopf (y -8..0, x/z -4..4) ----------

	static boolean hat(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		switch (id) {
			case "soul_skull" -> {
				fixed(id, CosmeticsWild::skull).submit(sink, pose, light);
				mo.mesh(id, () -> {
					Soft m = new Soft(Cosmetics.FULL_BRIGHT);
					for (int sd = -1; sd <= 1; sd += 2) { // Feuer in den Augen, zieht nach oben weg
						float f = 0.85f + 0.15f * s(t * 0.35 + sd);
						m.ball(sd * 1.9f, -9.1f, -5.15f, 0.72f * f, 0.66f * f, 0.3f, 8, 6, true, (u, v) -> Cosmetics.mix(SOUL_HOT, SOUL, v));
						for (int i = 0; i < 3; i++) {
							float life = (t * 0.05f + i / 3f + sd * 0.2f + 1) % 1f, k = (1 - life) * 0.34f;
							m.ball(sd * (2.1f + life * 0.9f), -9.5f - life * 3.4f, -5f + life * 1.4f + mo.windZ * life, k, k * 1.6f, k, 5, 4, true, (u, v) -> Cosmetics.mix(SOUL, SOUL_DEEP, life));
						}
					}
					return m;
				}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
			}
			case "antler_crown" -> {
				fixed(id, CosmeticsWild::antlers).submit(sink, pose, light);
				mo.mesh(id, () -> {
					Soft m = new Soft(Cosmetics.FULL_BRIGHT);
					for (int i = 0; i < 4; i++) { // zwei, drei Gluehwuermchen wohnen im Geweih
						double a = t * (0.02 + 0.008 * i) + i * 1.7;
						float k = 0.24f * clamp01(0.4f + 0.9f * s(t * 0.12 + i * 2.1));
						m.ball(c(a) * (5 + i * 0.7f), -12.5f - i * 1.1f + s(a * 2.3) * 1.2f, s(a) * 4, k, k, k, 6, 5, true, (u, v) -> FLY);
					}
					return m;
				}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Gehoernter Schaedel, sitzt wie ein Helm auf dem Kopf. */
	private static Soft skull() {
		Soft m = new Soft(0);
		java.util.function.DoubleToIntFunction bone = y -> Cosmetics.mix(BONE, 0xFFC4BA9E, clamp01((float) (y + 13) / 7));
		m.rounded(new float[]{-4.5f, -12.6f, -4.8f}, new float[]{4.5f, -7.4f, 4.5f}, 1.1f, ALL, ALL, false, bone);
		m.rounded(new float[]{-3.1f, -8f, -5.4f}, new float[]{3.1f, -5.9f, -3.9f}, 0.45f, ALL, ALL, false, bone); // Oberkiefer
		for (int i = 0; i < 5; i++) { // Zaehne
			float x = -2.4f + i * 1.2f;
			m.rounded(new float[]{x - 0.42f, -6.1f, -5.3f}, new float[]{x + 0.42f, -5f + (i % 2) * 0.35f, -4.6f}, 0.14f, ALL, ALL, false, y -> 0xFFF7F2E2);
		}
		for (int sd = -1; sd <= 1; sd += 2) {
			m.ball(sd * 1.9f, -9.1f, -4.75f, 1.25f, 1.15f, 0.42f, 10, 8, false, (u, v) -> 0xFF12151C); // Augenhoehlen
			m.ball(sd * 0.42f, -7.7f, -5.35f, 0.34f, 0.5f, 0.22f, 7, 5, false, (u, v) -> 0xFF1A1D26);
			m.rounded(new float[]{sd * 2f - 1.5f, -10.9f, -5.25f}, new float[]{sd * 2f + 1.5f, -10.1f, -4.3f}, 0.3f, ALL, ALL, false, y -> BONE); // Brauen
			// Hoerner: nach aussen, hoch und wieder nach innen
			m.tube(new float[]{sd * 3.9f, -11.2f, -0.4f, sd * 6.2f, -11.9f, -0.2f, sd * 7.7f, -14.1f, -0.7f, sd * 7.5f, -16.8f, -1.5f, sd * 6.3f, -19f, -2.2f},
					new float[]{1.35f, 1.2f, 0.92f, 0.56f, 0.08f}, new int[]{0xFF2A2D38, 0xFF363A48, 0xFF4A5063, 0xFF4F8CA4, SOUL}, 9, false);
			for (int k = 0; k < 3; k++) { // Ringe auf dem Horn leuchten
				float f = k / 2f, x = 5.5f + 1.7f * f, y = -11.7f - 2.6f * f;
				m.ball(sd * x, y, -0.35f, 1.28f - 0.26f * f, 0.17f, 1.28f - 0.26f * f, 10, 4, true, (u, v) -> SOUL);
			}
		}
		// Riss ueber der Stirn
		m.tube(new float[]{0.6f, -12.5f, -4.7f, -0.3f, -11.7f, -4.92f, 0.5f, -10.9f, -4.95f, -0.1f, -10f, -4.95f}, new float[]{0.16f, 0.2f, 0.16f, 0.05f}, new int[]{SOUL, SOUL_HOT, SOUL, SOUL_DEEP}, 5, true);
		return m;
	}

	/** Geweih mit Moos, Blaettern und Blueten. */
	private static Soft antlers() {
		Soft m = new Soft(0);
		int n = 24;
		float[] p = new float[(n + 1) * 3], r = new float[n + 1];
		int[] col = new int[n + 1];
		for (int i = 0; i <= n; i++) { // Kranz aus Zweigen
			double a = i * Math.PI * 2 / n;
			float q = 4.75f / (float) Math.pow(Math.pow(Math.abs(c(a)), 5) + Math.pow(Math.abs(s(a)), 5), 0.2);
			p[i * 3] = c(a) * q;
			p[i * 3 + 1] = -7.5f + 0.22f * s(a * 5);
			p[i * 3 + 2] = s(a) * q;
			r[i] = 0.5f;
			col[i] = i % 3 == 0 ? BARK : BARK_DARK;
		}
		m.tube(p, r, col, 7, false);
		for (int i = 0; i < 22; i++) { // Blaetter rundum, aussen gekippt
			double a = i * Math.PI * 2 / 22 + 0.1;
			float q = 4.95f / (float) Math.pow(Math.pow(Math.abs(c(a)), 5) + Math.pow(Math.abs(s(a)), 5), 0.2);
			leaf(m, c(a) * q, -7.5f, s(a) * q, a + (i % 2 == 0 ? 0.9 : -0.9), i % 3 == 0 ? -1.15 : 0.35, 2f + rnd(i) * 0.7f, i, false);
		}
		for (int i = 0; i < 5; i++) { // Blueten vorn
			float x = -3.4f + i * 1.7f, y = -7.9f - (i % 2) * 0.5f, z = -5.15f, k = i == 2 ? 1.15f : 0.85f;
			for (int b = 0; b < 5; b++) {
				double a = b * Math.PI * 2 / 5 + i;
				m.ball(x + c(a) * 0.62f * k, y + s(a) * 0.62f * k, z, 0.48f * k, 0.48f * k, 0.22f, 7, 5, false, (u, v) -> Cosmetics.mix(0xFFFFEFF5, BLOOM, v));
			}
			m.ball(x, y, z - 0.18f, 0.34f * k, 0.34f * k, 0.24f, 7, 5, false, (u, v) -> GOLD);
		}
		for (int sd = -1; sd <= 1; sd += 2) {
			int[] bark = {BARK_DARK, BARK, 0xFF8B6440, 0xFFB98F5F, 0xFFE2C79A};
			m.tube(new float[]{sd * 2.6f, -7.6f, 0, sd * 3.6f, -10.2f, 0.5f, sd * 5.6f, -12.4f, 0.9f, sd * 6.5f, -15.2f, 0.3f, sd * 5.8f, -18f, -0.8f}, new float[]{0.8f, 0.72f, 0.6f, 0.42f, 0.08f}, bark, 8, false);
			m.tube(new float[]{sd * 3.7f, -10.4f, 0.5f, sd * 3.4f, -12.2f, -1.4f, sd * 3.7f, -14.2f, -2.2f}, new float[]{0.5f, 0.38f, 0.06f}, new int[]{BARK, 0xFF8B6440, 0xFFE2C79A}, 7, false);
			m.tube(new float[]{sd * 5.6f, -12.5f, 0.9f, sd * 7.8f, -13.6f, 0.6f, sd * 8.9f, -15.6f, 0}, new float[]{0.46f, 0.34f, 0.06f}, new int[]{BARK, 0xFF8B6440, 0xFFE2C79A}, 7, false);
			m.tube(new float[]{sd * 6.4f, -14.9f, 0.4f, sd * 4.5f, -16.4f, 0.3f, sd * 4f, -17.9f, 0}, new float[]{0.36f, 0.26f, 0.05f}, new int[]{0xFF8B6440, 0xFFB98F5F, 0xFFE2C79A}, 6, false);
			m.ball(sd * 3.2f, -9.2f, 0.25f, 1.05f, 0.75f, 1f, 9, 6, false, (u, v) -> Cosmetics.mix(LEAF_HI, LEAF_DARK, v)); // Moos
			leaf(m, sd * 4.7f, -11.4f, 0.7f, sd > 0 ? 0.5 : 2.6, 0.9, 2.1f, 3, false);
			leaf(m, sd * 6.3f, -13.8f, 0.5f, sd > 0 ? -0.4 : 3.5, 0.7, 1.8f, 5, false);
		}
		return m;
	}

	/** Ein Blatt: um yaw gedreht, um tilt nach unten gekippt, in der Mitte geknickt, mit heller Ader. */
	private static void leaf(Soft m, float x, float y, float z, double yaw, double tilt, float len, int seed, boolean glow) {
		float ux = c(yaw) * c(tilt), uy = s(tilt), uz = s(yaw) * c(tilt), qx = -s(yaw), qz = c(yaw), wide = len * 0.27f;
		int hi = Cosmetics.mix(LEAF, LEAF_HI, rnd(seed + 7)), lo = Cosmetics.mix(LEAF_DARK, LEAF, rnd(seed + 3) * 0.6f);
		float[] at = {0, 0.32f, 0.68f, 1}, w = Cosmetics.blocky ? new float[]{0.55f, 1, 0.6f, 0.6f} : new float[]{0.1f, 1, 0.72f, 0};
		for (int k = 0; k < 3; k++) {
			float a = at[k] * len, b = at[k + 1] * len, da = 0.16f * len * at[k] * at[k], db = 0.16f * len * at[k + 1] * at[k + 1];
			float[] p = {x + ux * a, y + uy * a + da, z + uz * a}, q = {x + ux * b, y + uy * b + db, z + uz * b};
			for (int sd = -1; sd <= 1; sd += 2) {
				float i = wide * w[k] * sd, j = Cosmetics.blocky ? i : wide * w[k + 1] * sd;
				int cc = sd > 0 ? hi : lo;
				m.quad(p, new float[]{p[0] + qx * i, p[1] - Math.abs(i) * 0.35f, p[2] + qz * i}, new float[]{q[0] + qx * j, q[1] - Math.abs(j) * 0.35f, q[2] + qz * j}, q, hi, cc, cc, hi, glow);
				m.quad(q, new float[]{q[0] + qx * j, q[1] - Math.abs(j) * 0.35f + 0.03f, q[2] + qz * j}, new float[]{p[0] + qx * i, p[1] - Math.abs(i) * 0.35f + 0.03f, p[2] + qz * i}, p, lo, lo, lo, lo, glow);
			}
		}
		if (!Cosmetics.blocky) {
			m.tube(new float[]{x, y - 0.03f, z, x + ux * len * 0.9f, y + uy * len * 0.9f + 0.11f * len, z + uz * len * 0.9f}, new float[]{0.07f, 0.03f}, new int[]{0xFFD9E98A, 0xFFD9E98A}, 4, glow);
		}
	}

	// ---------- Schuhe (Bein: y 0..12) ----------

	static boolean shoe(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light, int side) {
		switch (id) {
			case "soul_boots" -> {
				fixed(id, CosmeticsWild::boneBoot).submit(sink, pose, light);
				Soft m = new Soft(Cosmetics.FULL_BRIGHT);
				for (int i = 0; i < 7; i++) { // Flammen lecken um die Sohle
					double a = i * Math.PI * 2 / 7 + 0.3;
					float h = 1.1f + 0.8f * Math.abs(s(t * 0.21 + i * 2.4 + side)), x = c(a) * 2.75f, z = s(a) * 3f - 0.4f;
					m.tube(new float[]{x, 12f, z, x * 1.06f, 12f - h * 0.55f, z * 1.05f, x * 1.02f + 0.2f * s(t * 0.3 + i), 12f - h * 1.35f, z}, new float[]{0.5f, 0.36f, 0.04f}, new int[]{SOUL_DEEP, SOUL, SOUL_HOT}, 6, true);
				}
				m.submit(sink, pose, Cosmetics.FULL_BRIGHT);
			}
			case "moss_boots" -> fixed(id + (side > 0 ? "r" : "l"), () -> mossBoot(side)).submit(sink, pose, light);
			default -> {
				return false;
			}
		}
		return true;
	}

	private static Soft boneBoot() {
		Soft m = new Soft(0);
		m.rounded(new float[]{-2.45f, 6f, -2.45f}, new float[]{2.45f, 11.4f, 2.45f}, 0.5f, ALL, ALL, false, y -> Cosmetics.mix(0xFF2B303C, COAL, clamp01((float) (y - 6) / 5)));
		m.rounded(new float[]{-2.6f, 9.8f, -3.6f}, new float[]{2.6f, 12.2f, 2.6f}, 0.6f, ALL, ALL, false, y -> Cosmetics.mix(0xFF343A48, 0xFF14171E, clamp01((float) (y - 9.8) / 2.4f)));
		for (int k = 0; k < 3; k++) { // Rippen ueber dem Schienbein
			float y = 6.9f + k * 1.25f;
			for (int sd = -1; sd <= 1; sd += 2) {
				m.tube(new float[]{sd * 0.3f, y, -2.75f, sd * 1.7f, y - 0.25f, -2.8f, sd * 2.75f, y + 0.25f, -1.6f, sd * 2.7f, y + 0.7f, 0.4f}, new float[]{0.3f, 0.34f, 0.3f, 0.1f}, new int[]{BONE, BONE, 0xFFCFC6AC, BONE_DARK}, 6, false);
			}
		}
		m.tube(new float[]{0, 6.3f, -2.8f, 0, 10f, -2.85f}, new float[]{0.34f, 0.3f}, new int[]{BONE, 0xFFCFC6AC}, 6, false);
		for (int k = -1; k <= 1; k++) { // Krallen
			m.tube(new float[]{k * 1.5f, 11.2f, -3.3f, k * 1.6f, 11.3f, -4.2f, k * 1.65f, 12.1f, -4.9f}, new float[]{0.55f, 0.42f, 0.06f}, new int[]{BONE, BONE, 0xFFF7F2E2}, 7, false);
		}
		m.ball(0, 6.3f, -2.85f, 0.62f, 0.62f, 0.4f, 9, 7, true, (u, v) -> Cosmetics.mix(SOUL_HOT, SOUL, v));
		return m;
	}

	private static Soft mossBoot(int side) {
		Soft m = new Soft(0);
		m.rounded(new float[]{-2.4f, 7f, -2.4f}, new float[]{2.4f, 11.4f, 2.4f}, 0.5f, ALL, ALL, false, y -> Cosmetics.mix(0xFF8A6138, 0xFF5E3F26, clamp01((float) (y - 7) / 4.4f)));
		m.rounded(new float[]{-2.55f, 9.8f, -3.6f}, new float[]{2.55f, 11.7f, 2.55f}, 0.6f, ALL, ALL, false, y -> Cosmetics.mix(0xFF946A3F, 0xFF5A3C24, clamp01((float) (y - 9.8) / 1.9f)));
		m.rounded(new float[]{-2.7f, 11.5f, -3.75f}, new float[]{2.7f, 12.25f, 2.7f}, 0.25f, ALL, ALL, false, y -> BARK_DARK);
		for (int i = 0; i < 12; i++) { // Mooskragen
			double a = i * Math.PI * 2 / 12;
			float q = 2.45f / (float) Math.pow(Math.pow(Math.abs(c(a)), 4) + Math.pow(Math.abs(s(a)), 4), 0.25), k = 0.75f + 0.25f * rnd(i);
			m.ball(c(a) * q, 7.1f + 0.3f * rnd(i + 20), s(a) * q, 0.85f * k, 0.8f * k, 0.85f * k, 8, 6, false, (u, v) -> Cosmetics.mix(LEAF_HI, LEAF_DARK, v));
		}
		for (int k = 0; k < 3; k++) { // Schnuerung
			m.tube(new float[]{-0.9f, 8.5f + k * 0.8f, -2.6f - k * 0.1f, 0.9f, 8.9f + k * 0.8f, -2.6f - k * 0.1f}, new float[]{0.14f, 0.14f}, new int[]{GOLD, GOLD}, 5, false);
		}
		float x = side * -2.35f; // kleiner Pilz aussen
		m.tube(new float[]{x, 10.3f, -0.6f, x * 1.25f, 9.3f, -0.6f}, new float[]{0.34f, 0.28f}, new int[]{0xFFF4EAD2, 0xFFF4EAD2}, 7, false);
		m.dome(x * 1.28f, 9.35f, -0.6f, 1.15f, 0.95f, 1.15f, 12, 5, 0.5f, false, (u, v) -> Cosmetics.mix(0xFFF0523F, 0xFFB92B25, v));
		for (int i = 0; i < 4; i++) {
			double a = i * Math.PI / 2 + 0.5;
			m.ball(x * 1.28f + c(a) * 0.72f, 8.75f, -0.6f + s(a) * 0.72f, 0.2f, 0.16f, 0.2f, 5, 4, false, (u, v) -> 0xFFFFF7EA);
		}
		leaf(m, side * -1.2f, 11f, -3.2f, side > 0 ? -2.2 : -0.9, 0.2, 1.9f, 4, false);
		return m;
	}

	// ---------- Auren (Koerpermitte y = 6, Boden y = 24) ----------

	static boolean aura(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		if (!id.equals("soul_wisps") && !id.equals("forest_glade")) {
			return false;
		}
		mo.mesh(id, () -> id.equals("soul_wisps") ? souls(t) : glade(t)).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		return true;
	}

	/** Seelen steigen in einer Spirale auf, am Boden brennt ein blauer Ring. */
	private static Soft souls(float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 6; i++) {
			float life = (t * (0.0052f + 0.0016f * rnd(i)) + i / 6f) % 1f, show = clamp01(Math.min(life * 6, (1 - life) * 4)), y = 21 - life * 29;
			double a = i * Math.PI / 3 + t * 0.03 + life * 3;
			float r = 10.5f + 1.5f * s(life * 7 + i), k = 1.15f * show;
			if (k < 0.05f) {
				continue;
			}
			float x = c(a) * r, z = s(a) * r, ox = c(a), oz = s(a), qx = -oz, qz = ox;
			int body = Cosmetics.alpha(0xFF9AF2FF, 0.82f), end = Cosmetics.alpha(SOUL_DEEP, 0.15f);
			m.ball(x, y, z, k, k * 1.08f, k, 10, 8, true, (u, v) -> Cosmetics.mix(Cosmetics.alpha(SOUL_HOT, 0.9f), body, v));
			float[] p = new float[15], rr = new float[5];
			int[] cc = new int[5];
			for (int q = 0; q < 5; q++) { // Schweif haengt nach
				double b = a - q * 0.13;
				p[q * 3] = c(b) * r;
				p[q * 3 + 1] = y + q * 1.05f * show + 0.25f * s(t * 0.2 + q + i);
				p[q * 3 + 2] = s(b) * r;
				rr[q] = k * (0.86f - q * 0.2f);
				cc[q] = Cosmetics.mix(body, end, q / 4f);
			}
			m.tube(p, rr, cc, 7, true);
			for (int sd = -1; sd <= 1; sd += 2) { // Gesicht schaut nach aussen
				m.ball(x + ox * k * 0.86f + qx * sd * 0.4f * k, y - 0.1f * k, z + oz * k * 0.86f + qz * sd * 0.4f * k, 0.24f * k, 0.32f * k, 0.24f * k, 6, 5, true, (u, v) -> 0xFF083247);
			}
			m.ball(x + ox * k * 0.9f, y + 0.5f * k, z + oz * k * 0.9f, 0.2f * k, 0.3f * k, 0.2f * k, 6, 5, true, (u, v) -> 0xFF083247);
		}
		int n = 20;
		for (int i = 0; i < n; i++) { // Flammenring
			double a = i * Math.PI * 2 / n + t * 0.006;
			float h = 1.2f + 2.1f * (float) Math.pow(0.5f + 0.5f * s(t * 0.17 + i * 2.7), 2), x = c(a) * 12, z = s(a) * 12, sway = 0.5f * s(t * 0.12 + i);
			m.tube(new float[]{x, 23.9f, z, x * 0.99f + sway * 0.3f, 23.9f - h * 0.5f, z * 0.99f, x * 0.96f + sway, 23.9f - h * 1.3f, z * 0.96f}, new float[]{0.72f, 0.5f, 0.05f}, new int[]{Cosmetics.alpha(SOUL_DEEP, 0.85f), Cosmetics.alpha(SOUL, 0.9f), SOUL_HOT}, 6, true);
		}
		for (int i = 0; i < 40; i++) {
			double a = i * Math.PI * 2 / 40, b = a + Math.PI * 2 / 40;
			flat(m, c(a) * 9.4f, s(a) * 9.4f, c(b) * 9.4f, s(b) * 9.4f, 23.7f, 0.15f, Cosmetics.alpha(SOUL, 0.5f + 0.3f * s(t * 0.08 + i * 0.47)));
		}
		for (int i = 0; i < 16; i++) { // Funken
			float life = (t * (0.011f + 0.007f * rnd(i + 60)) + rnd(i + 80)) % 1f, k = 0.22f * s(life * Math.PI);
			double a = rnd(i + 40) * Math.PI * 2 + life;
			m.ball(c(a) * (11 - life * 3), 23 - life * 24, s(a) * (11 - life * 3), k, k, k, 5, 4, true, (u, v) -> Cosmetics.mix(SOUL_HOT, SOUL, life));
		}
		return m;
	}

	/** Lichtung: Gluehwuermchen blinken, Blaetter fallen, um die Fuesse waechst Gras mit Blumen. */
	private static Soft glade(float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 16; i++) {
			double a = i * 2.4 + t * 0.008 * (i % 2 == 0 ? 1 : -1) + 0.5 * s(t * 0.02 + i), blink = Math.pow(Math.max(0, s(t * (0.05 + 0.03 * rnd(i)) + i * 1.9)), 0.7);
			float r = 7.5f + 6 * rnd(i + 11), y = -8 + 28 * rnd(i + 21) + 1.6f * s(t * 0.035 + i * 2), k = (float) blink;
			float x = c(a) * r, z = s(a) * r;
			if (k > 0.03f) {
				m.ball(x, y, z, 0.26f * k, 0.26f * k, 0.26f * k, 6, 5, true, (u, v) -> 0xFFFFFBD0);
				if (!Cosmetics.blocky) {
					m.ball(x, y, z, 0.75f * k, 0.75f * k, 0.75f * k, 8, 6, true, (u, v) -> Cosmetics.alpha(FLY, 0.22f));
				}
			}
		}
		for (int i = 0; i < 9; i++) {
			float life = (t * (0.0045f + 0.002f * rnd(i + 5)) + rnd(i + 31)) % 1f, show = clamp01(Math.min(life, 1 - life) * 9);
			double a = i * 2.1 + 1.2 * s(life * 8 + i);
			float r = 9 + 4 * rnd(i + 44);
			if (show > 0.03f) {
				leaf(m, c(a) * r, -9 + 32.5f * life, s(a) * r, a + life * 7, 0.9 * s(life * 10 + i), 2.5f * show, i * 3, true);
			}
		}
		for (int i = 0; i < 26; i++) { // Gras und Blumen im Kreis, wachsen auf und ab
			double a = i * Math.PI * 2 / 26;
			float r = 10.5f + 1.6f * rnd(i + 90), x = c(a) * r, z = s(a) * r, h = (1.6f + 1.9f * rnd(i + 70)) * (0.8f + 0.2f * s(t * 0.05 + i)), sway = 0.45f * s(t * 0.07 + i * 0.8);
			m.tube(new float[]{x, 24, z, x + sway * 0.4f, 24 - h * 0.6f, z, x + sway, 24 - h, z + sway * 0.5f}, new float[]{0.24f, 0.18f, 0.03f}, new int[]{LEAF_DARK, LEAF, LEAF_HI}, 5, true);
			if (i % 4 == 0) {
				int col = i % 8 == 0 ? BLOOM : 0xFFFFF4C8;
				for (int b = 0; b < 5; b++) {
					double q = b * Math.PI * 2 / 5;
					m.ball(x + sway + c(q) * 0.5f, 24 - h - 0.1f, z + sway * 0.5f + s(q) * 0.5f, 0.4f, 0.2f, 0.4f, 6, 4, true, (u, v) -> col);
				}
				m.ball(x + sway, 24 - h - 0.25f, z + sway * 0.5f, 0.3f, 0.24f, 0.3f, 6, 4, true, (u, v) -> GOLD);
			}
		}
		return m;
	}

	private static void flat(Soft m, float x0, float z0, float x1, float z1, float y, float half, int col) {
		float dx = x1 - x0, dz = z1 - z0, l = Math.max(0.01f, (float) Math.hypot(dx, dz)), nx = -dz / l * half, nz = dx / l * half;
		m.quad(new float[]{x0 + nx, y, z0 + nz}, new float[]{x1 + nx, y, z1 + nz}, new float[]{x1 - nx, y, z1 - nz}, new float[]{x0 - nx, y, z0 - nz}, col, col, col, col, true);
	}

	// ---------- Begleiter (stehen bei y = 0, schauen nach -z) ----------

	static boolean pet(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		float move = clamp01(Math.abs(mo.windZ) * 0.35f + Math.abs(mo.windX) * 0.3f);
		switch (id) {
			case "soul_imp" -> imp(pose, sink, t, light, move);
			case "forest_frog" -> frog(pose, sink, t, light, move);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Kleiner Geist mit Schaedel, traegt eine Seelenlaterne. */
	private static void imp(PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		Soft m = new Soft(light), g = new Soft(Cosmetics.FULL_BRIGHT);
		float y = -4.6f + 0.45f * s(t * 0.09), lean = 0.6f * move, tilt = 0.25f * s(t * 0.05);
		int n = 7; // Kutte, unten zerfranst
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n;
			float ex = c(a) * (1.75f + 0.25f * s(t * 0.13 + k)), ez = s(a) * (1.75f + 0.2f * s(t * 0.11 + k)) + lean * 1.4f;
			m.tube(new float[]{c(a) * 0.5f, y - 1.1f, s(a) * 0.5f, c(a) * 1.05f, y + 0.6f, s(a) * 1.05f + lean * 0.5f, ex, y + 2.9f + 0.35f * (k % 2), ez}, new float[]{0.85f, 0.95f, 0.16f}, new int[]{0xFF343B4D, 0xFF262B38, 0xFF12394C}, 7, false);
		}
		m.ball(0, y + 0.2f, lean * 0.3f, 1.3f, 1.7f, 1.25f, 12, 9, false, (u, v) -> Cosmetics.mix(0xFF3B4356, 0xFF1D212B, v));
		float hy = y - 2.5f;
		m.ball(tilt * 0.3f, hy - 0.1f, 0.3f, 1.95f, 1.9f, 1.9f, 14, 10, false, (u, v) -> Cosmetics.mix(0xFF3B4356, 0xFF20242F, v)); // Kapuze
		m.ball(tilt * 0.5f, hy, -0.55f, 1.5f, 1.45f, 1.3f, 14, 10, false, (u, v) -> Cosmetics.mix(BONE, 0xFFC4BA9E, v));
		m.rounded(new float[]{tilt * 0.5f - 0.8f, hy + 0.8f, -1.65f}, new float[]{tilt * 0.5f + 0.8f, hy + 1.5f, -0.6f}, 0.2f, ALL, ALL, false, q -> BONE);
		boolean blink = t % 95 < 4;
		for (int sd = -1; sd <= 1; sd += 2) {
			float ex = sd * 0.66f + tilt * 0.6f;
			m.ball(ex, hy - 0.05f, -1.62f, 0.5f, blink ? 0.12f : 0.52f, 0.28f, 8, 6, false, (u, v) -> 0xFF12151C);
			if (!blink) {
				g.ball(ex + tilt * 0.2f, hy - 0.02f, -1.84f, 0.26f, 0.28f, 0.14f, 7, 5, true, (u, v) -> Cosmetics.mix(SOUL_HOT, SOUL, v));
			}
			m.tube(new float[]{sd * 1.15f + tilt * 0.4f, hy - 1.3f, 0, sd * 1.75f + tilt * 0.3f, hy - 2.2f, -0.1f, sd * 1.5f + tilt * 0.3f, hy - 3f, -0.4f}, new float[]{0.42f, 0.32f, 0.05f}, new int[]{0xFF363A48, 0xFF4A5063, SOUL}, 7, false);
		}
		// Arm mit Laterne, sie pendelt
		double sw = 0.35 * s(t * 0.1) + move * 0.5;
		float ax = 2.7f, ay = y - 0.5f, az = -1f, lx = ax + 0.1f, ly = ay + 1.9f * c(sw), lz = az + 1.9f * s(sw);
		m.tube(new float[]{1.1f, y - 0.5f, -0.1f, 2f, y - 0.1f, -0.7f, ax, ay, az}, new float[]{0.52f, 0.44f, 0.34f}, new int[]{0xFF343B4D, 0xFF2B303C, BONE}, 7, false);
		m.tube(new float[]{ax, ay, az, lx, ly - 0.9f, lz}, new float[]{0.09f, 0.09f}, new int[]{0xFF6A7182, 0xFF6A7182}, 4, false);
		m.rounded(new float[]{lx - 0.72f, ly - 1f, lz - 0.72f}, new float[]{lx + 0.72f, ly - 0.65f, lz + 0.72f}, 0.12f, ALL, ALL, false, q -> 0xFF4A5063);
		m.rounded(new float[]{lx - 0.72f, ly + 0.65f, lz - 0.72f}, new float[]{lx + 0.72f, ly + 0.95f, lz + 0.72f}, 0.12f, ALL, ALL, false, q -> 0xFF4A5063);
		for (int k = 0; k < 4; k++) {
			float ex = lx + (k % 2 == 0 ? -0.58f : 0.58f), ez = lz + (k < 2 ? -0.58f : 0.58f);
			m.tube(new float[]{ex, ly - 0.7f, ez, ex, ly + 0.7f, ez}, new float[]{0.1f, 0.1f}, new int[]{0xFF4A5063, 0xFF363A48}, 4, false);
		}
		float f = 0.9f + 0.1f * s(t * 0.4);
		g.ball(lx, ly + 0.1f, lz, 0.46f * f, 0.56f * f, 0.46f * f, 8, 6, true, (u, v) -> Cosmetics.mix(SOUL_HOT, SOUL, v));
		for (int i = 0; i < 6; i++) {
			float life = (t * 0.022f + i / 6f) % 1f, k = 0.26f * (1 - life);
			g.ball((rnd(i) - 0.5f) * 2.4f, y + 2.6f + life * 1.6f, (rnd(i + 9) - 0.5f) * 1.6f + lean * 2 + life * move * 3, k, k, k, 5, 4, true, (u, v) -> Cosmetics.mix(SOUL, SOUL_DEEP, life));
		}
		m.submit(sink, pose);
		g.submit(sink, pose);
	}

	/** Frosch mit Blatt als Schirm; huepft beim Laufen und blaeht beim Stehen die Backen auf. */
	private static void frog(PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		Soft m = new Soft(light);
		float step = Cosmetics.petStep(t), air = Math.max(0, s(step)) * move, hop = air * 1.9f, y = -1.9f - hop, puff = move < 0.2f ? (float) Math.pow(Math.max(0, s(t * 0.13)), 2) : 0;
		Soft.Colour skin = (u, v) -> Cosmetics.mix(Cosmetics.mix(0xFF8ED04C, 0xFF4F9E37, clamp01(v * 1.6f)), 0xFFEAF0B4, clamp01((v - 0.62f) * 4));
		m.ball(0, y, 0.3f, 2.2f, 1.6f, 2.3f, 16, 11, false, skin);
		m.ball(0, y - 1f, -1f, 2.05f, 1.35f, 1.65f, 16, 11, false, skin);
		for (int i = 0; i < 6; i++) { // Flecken auf dem Ruecken
			double a = i * 1.1 + 0.4;
			m.ball(c(a) * 1.15f, y - 1.2f + 0.12f * (i % 3), 0.9f + s(a) * 0.95f, 0.36f, 0.22f, 0.36f, 7, 5, false, (u, v) -> 0xFF3A7F2D);
		}
		for (int sd = -1; sd <= 1; sd += 2) {
			m.ball(sd * 1.15f, y - 2.2f, -1.35f, 0.82f, 0.82f, 0.78f, 12, 9, false, (u, v) -> Cosmetics.mix(0xFF8ED04C, 0xFF5AA83C, v)); // Augen sitzen oben
			boolean blink = t % 76 < 4;
			m.ball(sd * 1.2f, y - 2.25f, -1.95f, 0.5f, blink ? 0.08f : 0.52f, 0.28f, 9, 7, false, (u, v) -> blink ? 0xFF3A7F2D : GOLD);
			if (!blink) {
				m.ball(sd * 1.2f, y - 2.25f, -2.17f, 0.3f, 0.36f, 0.14f, 8, 6, false, (u, v) -> 0xFF15171A);
				m.ball(sd * 1.2f - 0.12f, y - 2.42f, -2.3f, 0.11f, 0.11f, 0.06f, 5, 4, true, (u, v) -> 0xFFFFFFFF);
			}
			m.ball(sd * 1.25f, y - 0.65f, -2.2f, 0.32f, 0.2f, 0.16f, 7, 5, false, (u, v) -> 0xFFF2A08E); // Backen
			float back = air * 1.7f; // Hinterbeine strecken sich im Sprung
			m.ball(sd * 1.95f, y + 0.55f, 1.2f + back * 0.4f, 0.85f, 1.05f, 1.25f, 10, 7, false, skin);
			m.tube(new float[]{sd * 2.2f, y + 1.1f, 1.7f + back * 0.6f, sd * 2.4f, -0.3f - hop * 0.6f, 1.3f + back, sd * 2.5f, -0.22f - hop * 0.55f, 0.1f + back}, new float[]{0.5f, 0.42f, 0.3f}, new int[]{0xFF5AA83C, 0xFF5AA83C, 0xFF8ED04C}, 7, false);
			m.tube(new float[]{sd * 1.35f, y + 0.5f, -1.2f, sd * 1.65f, -0.55f - hop * 0.8f, -1.5f - air * 0.7f, sd * 1.7f, -0.2f - hop * 0.8f, -2.1f - air * 0.7f}, new float[]{0.45f, 0.36f, 0.34f}, new int[]{0xFF5AA83C, 0xFF6DB945, 0xFF8ED04C}, 7, false);
		}
		m.tube(new float[]{-1.35f, y - 0.95f, -2.25f, 0, y - 0.62f, -2.68f, 1.35f, y - 0.95f, -2.25f}, new float[]{0.08f, 0.1f, 0.08f}, new int[]{0xFF2F6B28, 0xFF2F6B28, 0xFF2F6B28}, 5, false);
		if (puff > 0.05f) {
			m.ball(0, y + 0.15f, -2.1f, 1.25f * puff, 1.05f * puff, 0.95f * puff, 12, 9, false, (u, v) -> Cosmetics.mix(0xFFF6F8D6, 0xFFDDE7A0, v));
		}
		// Blatt-Schirm
		float bx = 2.5f, top = y - 5.1f + 0.15f * s(t * 0.08), sway = 0.25f * s(t * 0.07) + move * 0.5f;
		m.tube(new float[]{1.75f, y - 0.1f, -1.6f, bx, y - 2.4f, -1.2f, 1.2f + sway, top, -0.5f + sway}, new float[]{0.17f, 0.16f, 0.13f}, new int[]{LEAF_DARK, LEAF, LEAF_HI}, 6, false);
		for (int i = 0; i < 9; i++) {
			double a = i * Math.PI * 2 / 9 + 0.35;
			if (i != 0) { // Kerbe wie beim Seerosenblatt
				leaf(m, 1.2f + sway, top, -0.5f + sway, a, 0.16 + 0.05 * s(t * 0.1 + i), 3.5f, i * 2 + 1, false);
			}
		}
		m.ball(1.2f + sway, top - 0.15f, -0.5f + sway, 0.4f, 0.3f, 0.4f, 7, 5, false, (u, v) -> BLOOM);
		m.submit(sink, pose);
		{ // zwei Gluehwuermchen
			Soft g = new Soft(Cosmetics.FULL_BRIGHT);
			for (int i = 0; i < 2; i++) {
				double a = t * 0.05 + i * Math.PI;
				float k = 0.22f * clamp01(0.5f + 0.8f * s(t * 0.15 + i * 2));
				g.ball(c(a) * 3.6f, y - 3 + s(a * 1.7) * 1.2f, s(a) * 3.4f, k, k, k, 6, 5, true, (u, v) -> FLY);
			}
			g.submit(sink, pose);
		}
	}
}
