package dev.jenoxx.client;

/**
 * Fluegel und Umhaenge vom Fire Dragon, Ice Dragon und Sunwing Set, reines Java ohne Minecraft-Klassen.
 * Einheiten wie in {@link WingShapes} (u nach aussen, v nach unten) und {@link CapeArt} (20 x 32).
 */
final class WingsMyth {
	private WingsMyth() {}

	static final int K_DRAKE = 14, K_RIME = 15, K_SUN = 16;

	private static final int[] FIRE = {0xFF160B12, 0xFF2A0F1C, 0xFF4E1420, 0xFF94221C, 0xFFDE4A14, 0xFFFF8E22, 0xFFFFC64A, 0xFFFFF0AE};
	private static final int[] ICE = {0xFF0B1024, 0xFF13204A, 0xFF1D3C7C, 0xFF2A6CB4, 0xFF3EA6DE, 0xFF7AD8F4, 0xFFBDF2FF, 0xFFF6FFFF};

	static int ramp(boolean ice, float f) {
		int[] c = ice ? ICE : FIRE;
		f = WingShapes.clamp01(f) * (c.length - 1);
		int i = Math.min(c.length - 2, (int) f);
		return WingShapes.mix(c[i], c[i + 1], f - i);
	}

	private static float sin(double x) {
		return (float) Math.sin(x);
	}

	// ---- Drachenfluegel: hoch aufgerichtet, aus zerfetzten Schwingen, innen glueht es ----

	/** Je Schwinge: Ansatz auf dem Arm 0..1, Winkel (0 = unten, 90 = aussen, 180 = oben), Laenge, halbe Breite, Biegung. */
	private static final float[][] BLADES = {
			{0.08f, 2, 13.5f, 2f, -1.4f}, {0.2f, 15, 16f, 2.3f, -2f}, {0.33f, 31, 17f, 2.5f, -2.6f}, {0.46f, 49, 16.6f, 2.6f, -3.2f},
			{0.59f, 69, 15.4f, 2.6f, -3.6f}, {0.72f, 91, 14.4f, 2.5f, -3.8f}, {0.84f, 114, 13.8f, 2.3f, -3.4f}, {0.94f, 136, 13.4f, 2f, -2.6f}, {1f, 157, 12.4f, 1.6f, -1.4f},
			{0.14f, 20, 8.8f, 1.7f, -1f}, {0.32f, 42, 9.6f, 1.9f, -1.4f}, {0.5f, 67, 9.2f, 1.9f, -1.8f}, {0.68f, 94, 8.6f, 1.8f, -1.8f}, {0.86f, 124, 7.8f, 1.5f, -1.4f}};
	private static final float[] ARM = {0, 0, 1.2f, -8.5f, 7.4f, -12.5f};

	static WingShapes.Sprite dragon(boolean ice) {
		float[][] c = new float[BLADES.length][];
		for (int i = 0; i < c.length; i++) {
			float[] b = BLADES[i];
			float x = WingShapes.bz(ARM[0], ARM[2], ARM[4], b[0]), y = WingShapes.bz(ARM[1], ARM[3], ARM[5], b[0]), dx = sin(Math.toRadians(b[1])), dy = (float) Math.cos(Math.toRadians(b[1]));
			// Biegung zeigt nach aussen-oben: die Spitzen ziehen nach oben weg
			c[i] = new float[]{x, y, x + dx * b[2] * 0.52f - dy * b[4] * -0.5f, y + dy * b[2] * 0.52f - dx * b[4] * 0.5f, x + dx * b[2], y + dy * b[2] + b[4] * 0.9f};
		}
		return WingShapes.paint(-1.5f, -25, 20, 17, 0.5f, (u, v) -> {
			// Kralle und Dornen
			float[][] claw = {{7.2f, -12.4f, 5.4f, -17.2f, 1f}, {2.2f, -6.4f, 0f, -9.4f, 0.75f}, {4.3f, -10f, 2.2f, -13.4f, 0.8f}};
			for (float[] k : claw) {
				float d = WingShapes.seg(u, v, k[0], k[1], k[2], k[3]), f = WingShapes.segT, r = k[4] * (1 - f * 0.93f);
				if (d < r) {
					return WingShapes.px(ice ? WingShapes.mix(0xFF6FC4EA, 0xFFF4FFFF, f) : WingShapes.mix(0xFF5A3A34, 0xFFF6DFB4, f), 3, ice && f > 0.6f, 0);
				}
			}
			// Arm mit Schuppen
			float a = WingShapes.curve(ARM, u, v), s = WingShapes.curveS, ar = 1.35f - 0.55f * s;
			if (a < ar) {
				float ring = s * 9 - (float) Math.floor(s * 9), up = (u - v) * 0.3f;
				float k = a > ar - 0.3f ? 0.06f : 0.2f + 0.14f * (1 - a / ar) + (ring < 0.22f ? -0.1f : 0.06f * sin(up));
				return WingShapes.px(ramp(ice, ice ? k + 0.12f : k), 3, false, 0);
			}
			for (int i = c.length - 1; i >= 0; i--) {
				float[] q = BLADES[i];
				float d = WingShapes.curve(c[i], u, v), f = WingShapes.curveS;
				float px = WingShapes.bz(c[i][0], c[i][2], c[i][4], f), py = WingShapes.bz(c[i][1], c[i][3], c[i][5], f);
				float tx = WingShapes.bz(c[i][0], c[i][2], c[i][4], Math.min(1, f + 0.03f)) - WingShapes.bz(c[i][0], c[i][2], c[i][4], f - 0.03f), ty = WingShapes.bz(c[i][1], c[i][3], c[i][5], Math.min(1, f + 0.03f)) - WingShapes.bz(c[i][1], c[i][3], c[i][5], f - 0.03f);
				float side = (u - px) * ty - (v - py) * tx > 0 ? 1 : -1;
				float len = q[2], teeth = f * len * (ice ? 0.42f : 0.56f) + (side > 0 ? 0.4f : 0) + i * 0.37f, saw = teeth - (float) Math.floor(teeth);
				float body = q[3] * (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.12f + 0.88f * Math.pow(f, 0.8))), ice ? 0.75 : 0.62);
				// Zacken: nach aussen gezogen, dann tief eingerissen
				float tooth = !ice && side < 0 ? 0.86f : ice ? (saw < 0.75f ? 0.62f + 0.5f * saw / 0.75f : 1.12f - 2f * (saw - 0.75f)) : 0.5f + 0.72f * (float) Math.pow(saw, 1.4);
				float wide = body * (1 - 0.1f + (tooth - 0.9f) * (0.35f + (ice ? 0.9f : 1.35f) * f)) + (ice ? 0 : (WingShapes.fbm(u * 1.1f + i * 9, v * 1.1f) - 0.5f) * 1.2f * f);
				if (d > wide || wide < 0.12f) {
					continue;
				}
				int lay = i < 9 ? i % 2 : 2;
				float e = d / wide, heat;
				if (d < 0.2f * (1.2f - f)) { // Kiel
					return WingShapes.param(0xFF, ice ? 0.16f : 0.06f, lay, false, ice ? K_RIME : K_DRAKE);
				}
				if (ice) { // geschliffene Flaechen
					float facet = f * len * 0.42f + side * 0.3f, cut = facet - (float) Math.floor(facet);
					heat = 0.36f + 0.26f * (side > 0 ? 1 : 0) + 0.3f * cut * (1 - e * 0.5f) + 0.3f * f * f - (lay == 0 ? 0.13f : lay == 2 ? -0.05f : 0.04f) - (i % 3) * 0.04f;
					if (wide - d < 0.24f) {
						heat = f > 0.5f ? 0.98f : 0.8f;
					} else if (cut < 0.1f) {
						heat -= 0.24f;
					}
				} else { // Glut sitzt in Flecken in der Mitte, Rand und Spitze sind verkohlt
					float spot = WingShapes.fbm(u * 0.42f + i * 5.3f, v * 0.42f + i * 2.7f), band = sin(Math.PI * WingShapes.clamp01((f - 0.06f) / 0.86f));
					heat = 0.1f + band * (1.25f - e * 0.95f) * WingShapes.clamp01((spot - 0.28f) * 2.6f) * (lay == 2 ? 0.88f : 1.05f);
					float vein = f * len * 0.55f - side * d * 0.8f;
					if (vein - (float) Math.floor(vein) < 0.2f) {
						heat *= 0.58f;
					}
					if (wide - d < 0.28f) {
						heat = 0.03f;
					}
				}
				return WingShapes.param(0xFF, heat, lay, false, ice ? K_RIME : K_DRAKE);
			}
			return 0;
		});
	}

	// ---- Sunwing: heller Schmetterling mit Honig-Zellen und eingerollten Spitzen ----

	private static final float[] UPPER = loop(0.1f, 0.6f, 0.4f, -3.4f, 2.4f, -8.2f, 5.6f, -12.2f, 9.6f, -15f, 12.8f, -16.2f, 14f, -18.2f, 15.6f, -19.6f, 17.2f, -19f, 17f, -17.6f, 15.9f, -17.2f, 16f, -15.8f, 17.8f, -13f, 18.6f, -8.8f, 17.8f, -4.4f, 15f, -1f, 10.6f, 0.9f, 5f, 1.4f);
	private static final float[] LOWER = loop(0f, -0.4f, 5f, -0.4f, 10f, 0.6f, 13.6f, 3f, 14.8f, 6.6f, 13.2f, 10f, 11.6f, 11.4f, 11.6f, 13.4f, 10f, 14.2f, 8.8f, 12.8f, 8.6f, 11.8f, 5f, 11.6f, 2f, 9f, 0.3f, 4.6f);

	/** Weicher Umriss durch die Punkte (Catmull-Rom). */
	private static float[] loop(float... p) {
		int n = p.length / 2, k = 8;
		float[] r = new float[n * k * 2];
		for (int i = 0; i < n; i++) {
			for (int j = 0; j < k; j++) {
				float t = j / (float) k, t2 = t * t, t3 = t2 * t;
				for (int q = 0; q < 2; q++) {
					float a = p[(i + n - 1) % n * 2 + q], b = p[i * 2 + q], c = p[(i + 1) % n * 2 + q], d = p[(i + 2) % n * 2 + q];
					r[(i * k + j) * 2 + q] = 0.5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (3 * b - a - 3 * c + d) * t3);
				}
			}
		}
		return r;
	}

	private static float rim(float[] p, float u, float v) {
		float best = 99;
		for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
			best = Math.min(best, WingShapes.seg(u, v, p[j], p[j + 1], p[i], p[i + 1]));
		}
		return best;
	}

	/** Farbe des Sunwing-Fluegels an (u, v) oder 0. */
	static long sunAt(float u, float v) {
		boolean up = WingShapes.inPoly(u, v, UPPER);
		if (!up && !WingShapes.inPoly(u, v, LOWER)) {
			return 0;
		}
		float d = rim(up ? UPPER : LOWER, u, v), r = (float) Math.sqrt(u * u + v * v), ang = (float) Math.toDegrees(Math.atan2(u + 0.6f, v + (up ? 1.2f : 0.8f)));
		float scallop = 0.18f * Math.abs(sin(ang * 0.26));
		if (d < scallop && r > 5) {
			return 0;
		}
		int lay = up ? 1 : 0;
		float f = r / (r + d * 1.15f); // 0 am Koerper, 1 am Rand
		if (d < 0.34f + scallop) {
			return WingShapes.px(0xFFA8683A, lay, false, 0);
		}
		// Adern teilen den Fluegel in Zellen
		float w = up ? 17.5f : 19f, cell = (ang + (up ? 3 : 8) + 2.4f * sin(r * 0.32)) / w, k = (float) Math.floor(cell), l = Math.abs(cell - k - 0.5f) * 2, edge = (1 - l) * w * 0.5f * (float) Math.PI / 180 * r;
		if (edge < 0.15f && r > 4.2f) {
			return WingShapes.px(0xFFB87A42, lay, false, 0);
		}
		int id = (int) k + (up ? 40 : 90);
		float from = 0.34f + 0.12f * WingShapes.rnd(id), to = 0.63f + 0.13f * WingShapes.rnd(id + 7);
		float c = f;
		if (f > from && f < to && edge > 0.34f) { // Honig-Zelle
			float in = WingShapes.clamp01((f - from) / (to - from));
			if (Math.min(in, 1 - in) < 0.1f || edge < 0.5f) {
				return WingShapes.px(0xFFD9652E, lay, false, 0);
			}
			return WingShapes.param(0xFF, 0.05f + 0.9f * in, lay, false, K_SUN);
		}
		float q = (f - 0.79f - 0.03f * WingShapes.rnd(id + 3)) / 0.05f, side = (1 - edge / Math.max(0.3f, w * 0.5f * (float) Math.PI / 180 * r)) * 1.05f;
		if (q * q + side * side < 1 && r > 6) { // Tropfen vor dem Rand
			return WingShapes.px(0xFFFFFFFF, lay, true, WingShapes.K_BLOSSOM);
		}
		int base = c < 0.3f ? WingShapes.mix(0xFFFFC878, 0xFFFFE2A8, c / 0.3f) : c < 0.72f ? WingShapes.mix(0xFFFFE8B8, 0xFFFFF6DC, (c - 0.3f) / 0.42f) : WingShapes.mix(0xFFFFF0CC, 0xFFF2B98C, (c - 0.72f) / 0.24f);
		return WingShapes.px(up ? base : WingShapes.mix(base, 0xFFFFD9B0, 0.25f), lay, false, WingShapes.K_SHEEN);
	}

	static WingShapes.Sprite sun() {
		return WingShapes.paint(-1f, -21, 19.5f, 15, 0.5f, WingsMyth::sunAt);
	}

	/** Animierte Farben; setzt WingShapes.glow. */
	static int animate(int kind, int base, float u, float v, float t) {
		float p = (base & 0xFF) / 255f;
		if (kind == K_SUN) {
			float s = 0.5f + 0.5f * sin(t * 0.07f - u * 0.4f + v * 0.15f);
			WingShapes.glow = s > 0.55f;
			return WingShapes.mix(WingShapes.mix(0xFFF26A32, 0xFFFFB23E, p), 0xFFFFE08A, s * 0.45f);
		}
		if (kind == K_RIME) {
			float s = sin(u * 0.33f - v * 0.24f - t * 0.06f), h = p + (s > 0.86f ? (s - 0.86f) * 2.4f : 0);
			WingShapes.glow = h > 0.72f;
			return ramp(true, h);
		}
		float n = WingShapes.fbm(u * 0.3f, v * 0.3f + t * 0.055f), h = p < 0.12f ? p : p + (n - 0.5f) * 0.55f * WingShapes.clamp01(p * 2.2f);
		WingShapes.glow = h > 0.46f;
		return ramp(false, h);
	}
}
