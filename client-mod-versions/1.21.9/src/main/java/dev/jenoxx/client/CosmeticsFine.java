package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Runde, glatte Fassungen der klassischen Huete, Stirnbaender und Auren. */
final class CosmeticsFine {
	private static final float PX = 1f / 16f, TAU = (float) (Math.PI * 2);

	private CosmeticsFine() {}

	private static float wave(float t, float speed) {
		return (float) Math.sin(t * speed);
	}

	private static float cos(float a) {
		return (float) Math.cos(a);
	}

	private static float sin(float a) {
		return (float) Math.sin(a);
	}

	private static float rnd(int i) {
		return Cosmetics.rnd(i);
	}

	private static float fract(float v) {
		return v - (float) Math.floor(v);
	}

	// ---- Huete ----

	static boolean hat(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		switch (id) {
			case "crown" -> royal(pose, sink, t, light, 0xFFFFE58A, 0xFFE9B02C, 0xFF9A6614, new int[]{0xFFFF3358, 0xFF3D7BFF, 0xFF2FD67A, 0xFFC04BFF}, 2.4f, 1.5f);
			case "dark_crown" -> royal(pose, sink, t, light, 0xFF5B4A78, 0xFF2A2236, 0xFF0E0B14, new int[]{0xFFB06CFF}, 3.7f, 2f);
			case "frost_crown" -> frost(pose, sink, t, light);
			case "flower_crown" -> flowers(pose, sink, t, light);
			case "top_hat" -> {
				int k = 0xFF17171D, hi = 0xFF33333F;
				new Soft(light)
						.lathe(0, 0, new float[]{0, 5.1f, 5.55f, 5.6f, 5.1f, 3.7f}, new float[]{-8, -8, -8.25f, -8.75f, -8.72f, -8.55f}, new int[]{k, k, hi, hi, k, k}, 32, false)
						.lathe(0, 0, new float[]{3.72f, 3.72f}, new float[]{-8.5f, -10.2f}, new int[]{0xFF8E1620, 0xFFD23340}, 32, false)
						.lathe(0, 0, new float[]{3.55f, 3.42f, 3.62f, 3.85f, 3.7f, 3.4f, 0}, new float[]{-10.1f, -12, -14.4f, -15.9f, -16.15f, -16.2f, -16.2f}, new int[]{k, 0xFF22222B, 0xFF22222B, hi, hi, k, k}, 32, false)
						.submit(sink, pose);
			}
			case "party_hat" -> party(mo, pose, sink, t, light);
			case "witch_hat" -> witch(mo, pose, sink, t, light);
			case "horns" -> horns(pose, sink, t, light);
			case "beanie" -> beanie(mo, pose, sink, light);
			case "straw_hat" -> straw(pose, sink, light);
			case "viking" -> viking(pose, sink, light);
			case "butterfly_clip" -> feelers(mo, pose, sink, t, light);
			default -> {
				return false;
			}
		}
		return true;
	}

	private interface Paint {
		/** Farbe an Hoehe k (0 = unten) und Winkel a. */
		int at(float k, float a);
	}

	/** Weiche Haube um den eckigen Kopf: Hoehe, halbe Breite und Eckigkeit (2 = rund, 5 = fast eckig) je Punkt; bump woelbt die Rippen. */
	private static void shell(Soft m, float[] y, float[] r, float[] e, int around, float ribs, float bump, Paint paint) {
		if (ribs <= 1) {
			around = Soft.fine(around, 20);
		}
		int n = y.length - 1;
		float[][][] p = new float[n + 1][around][];
		for (int j = 0; j <= n; j++) {
			for (int i = 0; i < around; i++) {
				float a = i * TAU / around, c = cos(a), s = sin(a), q = r[j] + bump * Math.min(1, r[j] / 3) * cos(a * ribs), w = 2 / e[j];
				p[j][i] = new float[]{Math.signum(c) * (float) Math.pow(Math.abs(c), w) * q, y[j], Math.signum(s) * (float) Math.pow(Math.abs(s), w) * q};
			}
		}
		float[][][] nn = new float[n + 1][around][];
		for (int j = 0; j <= n; j++) {
			for (int i = 0; i < around; i++) {
				float[] a = p[j][(i + 1) % around], b = p[j][(i + around - 1) % around], c = p[Math.min(n, j + 1)][i], d = p[Math.max(0, j - 1)][i];
				float ux = a[0] - b[0], uz = a[2] - b[2], vx = c[0] - d[0], vy = c[1] - d[1], vz = c[2] - d[2];
				float nx = -uz * vy, ny = uz * vx - ux * vz, nz = ux * vy, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
				float o = nx * p[j][i][0] + nz * p[j][i][2] < 0 ? -1 : 1;
				nn[j][i] = l < 1e-5f ? new float[]{0, -1, 0} : new float[]{nx / l * o, ny / l * o, nz / l * o};
			}
		}
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < around; i++) {
				for (int k = 0; k < 4; k++) {
					int ii = (i + (k == 1 || k == 2 ? 1 : 0)) % around, jj = j + (k >= 2 ? 1 : 0);
					float[] v = p[jj][ii], w = nn[jj][ii];
					m.corner(v[0], v[1], v[2], w[0], w[1], w[2], paint.at(jj / (float) n, ii * TAU / around), false);
				}
			}
		}
	}

	private static void beanie(Motion mo, PoseStack pose, Cosmetics.Sink sink, int light) {
		Soft m = new Soft(light);
		Paint wool = (k, a) -> Cosmetics.mix(Cosmetics.mix(0xFF1B3E82, 0xFF3C74D0, 0.5f + 0.5f * cos(a * 24)), 0xFF16305F, k > 0.95f ? 0.5f : 0);
		shell(m, new float[]{-6.9f, -8, -9.2f, -10.3f, -11.1f, -11.6f, -11.8f}, new float[]{4.75f, 4.95f, 4.85f, 4.35f, 3.3f, 1.8f, 0.01f}, new float[]{5, 4.6f, 3.8f, 3, 2.4f, 2, 2}, 96, 24, 0.1f, wool);
		shell(m, new float[]{-6.2f, -6.3f, -7, -7.8f, -8.1f, -8.1f}, new float[]{4.6f, 5.05f, 5.25f, 5.15f, 4.95f, 4.6f}, new float[]{5, 5, 5, 5, 5, 5}, 96, 24, 0.12f, (k, a) -> Cosmetics.mix(0xFFC9D2E2, 0xFFFFFFFF, 0.5f + 0.5f * cos(a * 24)));
		float x = mo.tipZ * 0.035f, z = -mo.tipX * 0.035f;
		for (int i = 0; i < 90; i++) { // Bommel aus vielen Faeden
			float a = i * 2.39996f, up = 1 - 2 * (i + 0.5f) / 90, r = (float) Math.sqrt(1 - up * up), l = 1.5f + 0.25f * rnd(i);
			m.tube(new float[]{x, -12.7f, z, x + cos(a) * r * l, -12.7f - up * l, z + sin(a) * r * l}, new float[]{0.3f, 0.12f}, new int[]{0xFF9FB0CC, i % 4 == 0 ? 0xFFDCE6F6 : 0xFFFFFFFF}, 4, false);
		}
		m.submit(sink, pose);
	}

	private static void straw(PoseStack pose, Cosmetics.Sink sink, int light) {
		Soft m = new Soft(light);
		// Geflecht: abwechselnd helle und dunkle Halme, je Reihe versetzt
		Paint weave = (k, a) -> Cosmetics.mix(0xFFC99A45, 0xFFF3D788, 0.5f + 0.5f * sin(a * 36 + (Math.round(k * 12) % 2) * (float) Math.PI));
		int n = 12;
		float[] y = new float[n + 1], r = new float[n + 1], e = new float[n + 1], y2 = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			float k = i / (float) n;
			r[i] = 4.3f + 4.3f * k;
			y[i] = -7.7f - 0.5f * sin(k * 2.6f) + 0.75f * k * k;
			y2[i] = y[i] + 0.22f;
			e[i] = 4 - 2 * Math.min(1, k * 2);
		}
		shell(m, y, r, e, 72, 1, 0, weave);
		shell(m, y2, r, e, 72, 1, 0, (k, a) -> 0xFFA87B32);
		shell(m, new float[]{-7.6f, -8.6f, -9.6f, -10.6f, -11.2f, -11.45f, -11.5f}, new float[]{4.5f, 4.4f, 4.25f, 4, 3.5f, 2.2f, 0.01f}, new float[]{4, 3.6f, 3.2f, 2.8f, 2.4f, 2, 2}, 72, 1, 0, weave);
		shell(m, new float[]{-7.75f, -8, -9, -9.2f}, new float[]{4.55f, 4.66f, 4.5f, 4.3f}, new float[]{4, 3.8f, 3.4f, 3.4f}, 72, 1, 0, (k, a) -> k < 0.2f || k > 0.8f ? 0xFF8C1420 : 0xFFD42B3C);
		m.submit(sink, pose);
	}

	private static void viking(PoseStack pose, Cosmetics.Sink sink, int light) {
		Soft m = new Soft(light);
		shell(m, new float[]{-6.6f, -8, -9.4f, -10.6f, -11.5f, -12, -12.15f}, new float[]{4.75f, 4.8f, 4.6f, 4, 2.9f, 1.5f, 0.01f}, new float[]{5, 4.4f, 3.6f, 2.8f, 2.2f, 2, 2}, 56, 1, 0,
				(k, a) -> Cosmetics.mix(0xFF6E7782, 0xFFC3CCD6, 0.5f + 0.5f * sin(a * 2 + k * 3)));
		shell(m, new float[]{-6.2f, -6.3f, -7.3f, -7.4f}, new float[]{4.7f, 5.05f, 5.05f, 4.7f}, new float[]{5, 5, 5, 5}, 56, 1, 0, (k, a) -> k < 0.2f || k > 0.8f ? 0xFF7A5A22 : 0xFFD9A94A);
		float[] ys = {-6.2f, -8, -9.4f, -10.6f, -11.5f, -12.1f}, rs = {4.95f, 4.95f, 4.75f, 4.15f, 3.05f, 0.4f};
		for (int s = 0; s < 4; s++) { // Spangen ueber die Haube
			float a = s * TAU / 4;
			float[] pts = new float[18], rad = new float[6];
			int[] col = new int[6];
			for (int i = 0; i < 6; i++) {
				pts[i * 3] = cos(a) * rs[i];
				pts[i * 3 + 1] = ys[i];
				pts[i * 3 + 2] = sin(a) * rs[i];
				rad[i] = 0.36f;
				col[i] = 0xFFC8963A;
			}
			m.tube(pts, rad, col, 8, false);
		}
		for (int i = 0; i < 24; i++) { // Nieten auf dem Reif
			float a = i * TAU / 24, c = cos(a), q = sin(a), x = Math.signum(c) * (float) Math.pow(Math.abs(c), 0.4) * 5.05f, z = Math.signum(q) * (float) Math.pow(Math.abs(q), 0.4) * 5.05f;
			m.ball(x, -6.8f, z, 0.24f, 0.24f, 0.24f, 6, 4, false, (u, v) -> Cosmetics.mix(0xFFFFFFFF, 0xFF8A7038, v));
		}
		m.rounded(new float[]{-0.5f, -6.6f, -5.4f}, new float[]{0.5f, -3.5f, -4.75f}, 0.22f, 0x3F, 0x3F, false, v -> 0xFFC8963A); // Nasenschutz
		for (int s = -1; s <= 1; s += 2) {
			int n = 18;
			float[] pts = new float[(n + 1) * 3], rad = new float[n + 1];
			int[] col = new int[n + 1];
			for (int i = 0; i <= n; i++) {
				float w = i / (float) n, a = w * 1.9f;
				pts[i * 3] = s * (4.3f + 4.9f * sin(a));
				pts[i * 3 + 1] = -8.4f - 6.2f * (1 - cos(a)) * 0.82f;
				pts[i * 3 + 2] = -0.4f - 1.4f * w * w;
				rad[i] = 1.25f * (float) Math.pow(1 - w, 0.7) + 0.04f + (i > 1 && i < 12 && i % 2 == 0 ? 0.06f : 0);
				col[i] = w < 0.12f ? 0xFFC8963A : Cosmetics.mix(0xFFB09A74, 0xFFFFF6E0, Math.min(1, w * 1.3f));
			}
			m.tube(pts, rad, col, 14, false);
		}
		m.submit(sink, pose);
	}

	/** Fuehler mit leuchtenden Spitzen, die nachwippen. */
	private static void feelers(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		Cosmetics.Mesh fx = new Cosmetics.Mesh(light);
		for (int s = -1; s <= 1; s += 2) {
			int n = 14;
			float[] pts = new float[(n + 1) * 3], rad = new float[n + 1];
			int[] col = new int[n + 1];
			float x = s * 1.6f, y = -7.9f, z = -1.5f, a = 0.1f, b = -0.14f;
			for (int i = 0; i <= n; i++) {
				float w = i / (float) n;
				pts[i * 3] = x;
				pts[i * 3 + 1] = y;
				pts[i * 3 + 2] = z;
				rad[i] = 0.24f - 0.13f * w;
				col[i] = Cosmetics.mix(0xFF101626, 0xFF2F6FC0, w * w);
				a += 0.075f * (1 + w) + 0.02f * sin(t * 0.18f - w * 2.4f + s);
				b -= 0.02f - mo.tipX * 0.002f;
				x += s * sin(a + s * mo.tipZ * 0.012f * w) * 0.46f;
				y -= cos(a) * 0.46f;
				z += sin(b) * 0.46f;
			}
			m.tube(pts, rad, col, 7, false);
			float pulse = 0.5f + 0.5f * sin(t * 0.15f + s);
			m.ball(x, y, z, 0.5f, 0.5f, 0.5f, 10, 8, true, (u, v) -> Cosmetics.mix(0xFFFFFFFF, 0xFF2FA8FF, v));
			fx.sprite(Art.GLOW, x, y, z, 2.2f + pulse, 0, 1, 0x903FB8FF);
		}
		m.submit(sink, pose);
		fx.submit(sink, pose);
	}

	/** Krone: polierter Reif mit Perlenrand, Zacken mit Kugeln und Edelsteinen. */
	private static void royal(PoseStack pose, Cosmetics.Sink sink, float t, int light, int hi, int mid, int low, int[] gems, float tall, float small) {
		Soft m = new Soft(light);
		float r = 4.45f;
		m.lathe(0, 0, new float[]{r - 0.35f, r + 0.12f, r + 0.2f, r + 0.05f, r + 0.05f, r + 0.2f, r + 0.12f, r - 0.35f},
				new float[]{-8, -8, -8.25f, -8.5f, -9.5f, -9.7f, -9.95f, -9.95f}, new int[]{low, mid, hi, mid, mid, hi, mid, low}, 32, false);
		m.lathe(0, 0, new float[]{r - 0.35f, r - 0.35f}, new float[]{-9.95f, -8}, new int[]{low}, 32, false);
		int n = 10;
		for (int i = 0; i < n; i++) {
			float a = i * TAU / n, h = i % 2 == 0 ? tall : small, x = cos(a) * (r - 0.1f), z = sin(a) * (r - 0.1f), lean = 1 + 0.07f * h;
			float w = i % 2 == 0 ? 1.15f : 0.8f, tx = -sin(a) * w, tz = cos(a) * w, ox = cos(a) * 0.22f, oz = sin(a) * 0.22f, top = -9.9f - h;
			float[] l = {x - tx, -9.85f, z - tz}, q = {x + tx, -9.85f, z + tz}, p = {x * lean, top, z * lean};
			for (int s = -1; s <= 1; s += 2) { // vorn und hinten
				float[] c = {x + s * ox, -9.85f, z + s * oz}, e = {x * lean + s * ox * 0.3f, top, z * lean + s * oz * 0.3f};
				m.quad(l, c, e, p, mid, hi, hi, mid, false).quad(c, q, p, e, hi, low, mid, hi, false);
			}
			float ball = i % 2 == 0 ? 0.42f : 0.3f;
			m.ball(p[0], top - ball * 0.5f, p[2], ball, ball, ball, 8, 6, false, (u, v) -> Cosmetics.mix(0xFFFFFFFF, mid, Math.min(1, v * 1.7f)));
			if (i % 2 == 0) {
				int gem = gems[i / 2 % gems.length];
				float sh = 0.5f + 0.5f * wave(t + i * 9, 0.09f), gx = cos(a) * (r + 0.1f), gz = sin(a) * (r + 0.1f);
				m.ball(gx, -8.98f, gz, 0.4f, 0.46f, 0.4f, 8, 6, true, (u, v) -> Cosmetics.mix(Cosmetics.mix(0xFFFFFFFF, gem, 0.35f + 0.4f * (1 - sh)), Cosmetics.mix(gem, 0xFF000000, 0.45f), v));
			}
		}
		m.submit(sink, pose);
		Cosmetics.Mesh fx = new Cosmetics.Mesh(light);
		for (int i = 0; i < 4; i++) { // Glitzern an wechselnden Zacken, bei der dunklen Krone steigen Funken auf
			float life = fract(t * 0.022f + i * 0.25f), a = (float) Math.floor(rnd((int) (t * 0.022f + i * 0.25f) * 13 + i) * n) * TAU / n;
			if (gems.length > 1) {
				fx.sprite(Art.SPARK, cos(a) * 4.7f, -10.6f - tall * 0.6f, sin(a) * 4.7f, 1.5f * sin(life * (float) Math.PI), life * 60, 1, 0xFFFFFBE6);
			} else {
				fx.sprite(Art.GLOW, cos(a + life) * 3.8f, -11 - life * 6, sin(a + life) * 3.8f, 0.9f * (1 - life * 0.5f), 0, 1, Cosmetics.alpha(0xFFC08AFF, 1 - life));
			}
		}
		fx.submit(sink, pose);
	}

	private static void frost(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		m.lathe(0, 0, new float[]{4.1f, 4.6f, 4.75f, 4.55f, 4.1f}, new float[]{-8, -8, -8.6f, -9.5f, -9.5f}, new int[]{0xF08FC4EA, 0xF0BFE4FF, 0xF0FFFFFF, 0xF0D6F0FF, 0xF08FC4EA}, 32, false);
		for (int i = 0; i < 14; i++) { // Eiskristalle: sechseckig, spitz, leicht nach aussen geneigt
			float a = i * TAU / 14, h = i % 7 == 0 ? 5.6f : i % 2 == 0 ? 3.7f : 2.3f, w = i % 2 == 0 ? 0.62f : 0.46f;
			float sh = 0.5f + 0.5f * sin(t * 0.09f + i * 1.3f), x = cos(a) * 4.35f, z = sin(a) * 4.35f, k = 0.11f * h / 4;
			int base = Cosmetics.mix(0xD86FB9F2, 0xE8B8E4FF, sh), tip = Cosmetics.mix(0xF0DDF4FF, 0xFFFFFFFF, sh);
			for (int s = 0; s < 6; s++) {
				float b = a + s * TAU / 6, c = b + TAU / 6, up = -9.3f - h * 0.68f;
				float[] p = {x + cos(b) * w * 0.8f, -9.3f, z + sin(b) * w * 0.8f}, q = {x + cos(c) * w * 0.8f, -9.3f, z + sin(c) * w * 0.8f};
				float[] p2 = {x * (1 + k) + cos(b) * w, up, z * (1 + k) + sin(b) * w}, q2 = {x * (1 + k) + cos(c) * w, up, z * (1 + k) + sin(c) * w}, e = {x * (1 + k * 1.5f), -9.3f - h, z * (1 + k * 1.5f)};
				int f = Cosmetics.mix(base, 0xFFFFFFFF, s % 2 * 0.28f);
				m.quad(p, q, q2, p2, base, base, f, f, true).quad(p2, q2, e, e, f, f, tip, tip, true);
			}
		}
		m.ball(0, -8.8f, -4.75f, 0.62f, 0.72f, 0.4f, 10, 8, true, (u, v) -> Cosmetics.mix(0xFFFFFFFF, 0xFF3FA9F5, v));
		m.submit(sink, pose);
		Cosmetics.Mesh fx = new Cosmetics.Mesh(light);
		for (int i = 0; i < 9; i++) {
			float life = fract(t * (0.009f + rnd(i) * 0.005f) + rnd(i + 5)), a = rnd(i + 9) * TAU + life * 1.5f;
			fx.sprite(Art.FLAKE, cos(a) * (4.6f + life * 1.6f), -13.5f + life * 11, sin(a) * (4.6f + life * 1.6f), 0.95f, t * 2 + i * 40, 1, Cosmetics.alpha(0xFFFFFFFF, Math.min(1, (1 - life) * 2)));
		}
		fx.submit(sink, pose);
	}

	private static void flowers(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		int n = 40;
		for (int s = 0; s < 2; s++) { // zwei verdrehte Ranken
			float[] pts = new float[(n + 1) * 3], rad = new float[n + 1];
			int[] col = new int[n + 1];
			for (int i = 0; i <= n; i++) {
				float a = i * TAU / n, w = a * 9 + s * (float) Math.PI;
				pts[i * 3] = cos(a) * (4.5f + 0.2f * cos(w));
				pts[i * 3 + 1] = -8.35f + 0.2f * sin(w);
				pts[i * 3 + 2] = sin(a) * (4.5f + 0.2f * cos(w));
				rad[i] = 0.19f;
				col[i] = s == 0 ? 0xFF4F7F34 : 0xFF6B9A45;
			}
			m.tube(pts, rad, col, 6, false);
		}
		for (int i = 0; i < 20; i++) { // Blaetter
			float a = i * TAU / 20 + 0.12f, up = i % 2 == 0 ? -0.75f : 0.45f, r = 4.6f;
			leaf(m, cos(a) * r, -8.35f, sin(a) * r, a, up, 1.25f, i % 3 == 0 ? 0xFF7DB356 : 0xFF4E8A3B);
		}
		int[] outer = {0xFFFFFFFF, 0xFFFFB3CF, 0xFFF27BAA, 0xFFFFD9A0, 0xFFD5B8FF};
		for (int i = 0; i < 9; i++) {
			float a = i * TAU / 9 + 0.2f, size = i % 3 == 0 ? 1.25f : 0.9f, r = 4.85f, tilt = 0.05f * sin(t * 0.06f + i);
			bloom(m, cos(a) * r, -8.6f + (i % 2) * 0.28f, sin(a) * r, a + tilt, size, outer[i % outer.length]);
		}
		m.submit(sink, pose);
		Cosmetics.Mesh fx = new Cosmetics.Mesh(light);
		for (int i = 0; i < 4; i++) {
			float life = fract(t * 0.006f + i * 0.25f), a = i * 1.9f + life * 2;
			fx.sprite(Art.PETAL, cos(a) * (5 + life * 2), -8.5f + life * 13, sin(a) * (5 + life * 2), 0.8f, t * 3 + i * 70, 0.6f + 0.4f * sin(t * 0.1f + i), Cosmetics.alpha(i % 2 == 0 ? 0xFFFFC2D8 : 0xFFFFFFFF, Math.min(1, (1 - life) * 3)));
		}
		fx.submit(sink, pose);
	}

	private static void leaf(Soft m, float x, float y, float z, float a, float up, float len, int col) {
		float dx = cos(a) * 0.55f - sin(a) * 0.6f, dz = sin(a) * 0.55f + cos(a) * 0.6f, sx = -dz * 0.32f, sz = dx * 0.32f;
		float[] p = {x, y, z}, e = {x + dx * len, y + up * len, z + dz * len};
		float mx = x + dx * len * 0.5f, my = y + up * len * 0.35f, mz = z + dz * len * 0.5f;
		m.quad(p, new float[]{mx + sx * len, my, mz + sz * len}, e, new float[]{mx - sx * len, my, mz - sz * len}, Cosmetics.mix(col, 0xFF000000, 0.3f), col, Cosmetics.mix(col, 0xFFFFFFFF, 0.25f), col, false);
	}

	/** Bluete, die nach aussen (Richtung a) schaut: zwei Lagen gewoelbter Blaetter. */
	private static void bloom(Soft m, float x, float y, float z, float a, float size, int col) {
		float ox = cos(a), oz = sin(a), tx = -oz, tz = ox;
		for (int ring = 0; ring < 2; ring++) {
			float len = size * (ring == 0 ? 1 : 0.62f), lift = ring == 0 ? 0.18f : 0.42f;
			int in = Cosmetics.mix(col, 0xFFB23A6A, ring == 0 ? 0.3f : 0.12f), out = ring == 0 ? col : Cosmetics.mix(col, 0xFFFFFFFF, 0.45f);
			for (int k = 0; k < 5; k++) {
				float b = (k + ring * 0.5f) * TAU / 5, c = cos(b), s = sin(b), w = 0.52f;
				float[][] p = new float[4][];
				float[][] at = {{0, 0, 0.05f}, {0.62f, -w, lift}, {1, 0, lift * 0.8f}, {0.62f, w, lift}};
				for (int q = 0; q < 4; q++) {
					float u = (at[q][0] * c - at[q][1] * s) * len, v = (at[q][0] * s + at[q][1] * c) * len, d = at[q][2] * size + 0.1f;
					p[q] = new float[]{x + tx * u + ox * d, y - v, z + tz * u + oz * d};
				}
				m.quad(p[0], p[1], p[2], p[3], in, out, Cosmetics.mix(out, 0xFFFFFFFF, 0.35f), out, false);
			}
		}
		m.ball(x + ox * size * 0.38f, y, z + oz * size * 0.38f, size * 0.23f, size * 0.23f, size * 0.23f, 8, 6, false, (u, v) -> Cosmetics.mix(0xFFFFE98C, 0xFFE09A22, v));
	}

	private static void party(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int rows = 14, around = 32;
		Soft m = new Soft(light);
		int accent = Ui.blue(0xFF);
		for (int j = 0; j < rows; j++) { // gewickelte Streifen
			for (int i = 0; i < around; i++) {
				float[][] p = new float[4][];
				for (int k = 0; k < 4; k++) {
					float w = (j + (k >= 2 ? 1 : 0)) / (float) rows, a = (i + (k == 1 || k == 2 ? 1 : 0)) * TAU / around, r = 3.9f * (1 - w) + 0.06f;
					p[k] = new float[]{cos(a) * r, -8.1f - w * 8.4f, sin(a) * r};
				}
				float s = fract(i / (float) around * 2 + j / (float) rows * 1.7f - t * 0.004f);
				int c = s < 0.5f ? accent : 0xFFFFD54A;
				c = Cosmetics.mix(c, 0xFFFFFFFF, 0.25f * j / rows);
				m.quad(p[0], p[1], p[2], p[3], c, c, c, c, false);
			}
		}
		for (int i = 0; i < 22; i++) { // Pueschelrand
			float a = i * TAU / 22;
			m.ball(cos(a) * 3.95f, -8.1f, sin(a) * 3.95f, 0.62f, 0.55f, 0.62f, 6, 5, false, (u, v) -> Cosmetics.mix(0xFFFF9CC0, 0xFFE83E7C, v));
		}
		float px = mo.tipZ * 0.03f, pz = -mo.tipX * 0.03f;
		for (int i = 0; i < 26; i++) { // Bommel aus Lametta
			float a = i * 2.39996f, up = 1 - 2 * (i + 0.5f) / 26, r = (float) Math.sqrt(1 - up * up), l = 1.35f + 0.25f * rnd(i);
			int c = i % 3 == 0 ? 0xFFFFE07A : i % 3 == 1 ? 0xFFFF7FB0 : 0xFFFFFFFF;
			m.tube(new float[]{px, -16.6f, pz, px * 1.3f + cos(a) * r * l, -16.6f - up * l, pz * 1.3f + sin(a) * r * l}, new float[]{0.16f, 0.03f}, new int[]{Cosmetics.mix(c, 0xFF000000, 0.2f), c}, 4, false);
		}
		m.submit(sink, pose);
	}

	private static void witch(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int dark = 0xFF2A1644, mid = 0xFF4A2A6E, hi = 0xFF6E45A0;
		Soft m = new Soft(light);
		int n = 36;
		for (int i = 0; i < n; i++) { // gewellte Krempe
			float[][] p = new float[4][], q = new float[4][];
			for (int k = 0; k < 4; k++) {
				float a = (i + (k == 1 || k == 2 ? 1 : 0)) * TAU / n, r = k >= 2 ? 6.6f : 3.4f, dip = k >= 2 ? 0.55f * sin(a * 3 + 0.6f) + 0.12f * sin(t * 0.07f + a * 2) - 0.1f : 0;
				p[k] = new float[]{cos(a) * r, -8.6f + dip, sin(a) * r};
				q[k] = new float[]{cos(a) * r, -8.25f + dip, sin(a) * r};
			}
			m.quad(p[0], p[1], p[2], p[3], mid, mid, hi, hi, false).quad(q[0], q[1], q[2], q[3], dark, dark, dark, dark, false).quad(p[3], p[2], q[2], q[3], hi, hi, dark, dark, false);
		}
		// Kegel, der sich nach hinten biegt; die Spitze schwingt nach
		int rows = 12;
		float[] pts = new float[(rows + 1) * 3], rad = new float[rows + 1];
		int[] col = new int[rows + 1];
		float x = 0, y = -8.4f, z = 0, bx = 0, bz = 0.06f;
		for (int j = 0; j <= rows; j++) {
			float w = j / (float) rows;
			pts[j * 3] = x;
			pts[j * 3 + 1] = y;
			pts[j * 3 + 2] = z;
			rad[j] = 3.85f * (float) Math.pow(1 - w, 0.82) + 0.12f + (j == 4 || j == 7 ? 0.16f : 0);
			col[j] = j % 3 == 1 ? hi : j == 0 ? dark : mid;
			float f = w * w * 0.085f;
			bx += f * (0.3f * sin(t * 0.08f) + mo.tipZ * 0.05f);
			bz += f * (3.4f + 0.5f * sin(t * 0.11f) - mo.tipX * 0.05f);
			float l = (float) Math.sqrt(bx * bx + bz * bz + 1), step = 1.02f;
			x += bx / l * step;
			y -= step / l;
			z += bz / l * step;
		}
		m.tube(pts, rad, col, 28, false);
		m.lathe(0, 0, new float[]{4, 4, 3.75f, 3.7f}, new float[]{-8.55f, -8.9f, -9.95f, -10.05f}, new int[]{0xFF256B33, 0xFF4CC262, 0xFF3FA34D, 0xFF256B33}, 32, false);
		for (int s = 0; s < 4; s++) { // Schnalle
			float w = s % 2 == 0 ? 0.95f : 0.2f, h = s % 2 == 0 ? 0.2f : 0.95f, cx = s == 1 ? 0.8f : s == 3 ? -0.8f : 0, cy = s == 0 ? -10.1f : s == 2 ? -8.6f : -9.35f;
			m.rounded(new float[]{cx - w, cy - h, -4.2f}, new float[]{cx + w, cy + h, -3.8f}, 0.1f, 0x3F, 0x3F, false, v -> 0xFFF2C84A);
		}
		m.submit(sink, pose);
		Cosmetics.Mesh fx = new Cosmetics.Mesh(light);
		float bob = 0.5f + 0.5f * wave(t, 0.12f);
		fx.sprite(Art.STAR, x, y + 0.1f, z, 2.1f, 14 * sin(t * 0.07f), 1, 0xFFFFE45C);
		fx.sprite(Art.GLOW, x, y + 0.1f, z, 3f + bob, 0, 1, 0x60FFE45C);
		for (int i = 0; i < 5; i++) {
			float life = fract(t * 0.012f + i * 0.2f), a = i * 2.4f + life * 4;
			fx.sprite(Art.SPARK, cos(a) * (5 - life * 2), -9 - life * 9, sin(a) * (5 - life * 2), 1.1f * sin(life * (float) Math.PI), life * 90, 1, i % 2 == 0 ? 0xFF9CFFB0 : 0xFFD6A8FF);
		}
		fx.submit(sink, pose);
	}

	private static void horns(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		for (int s = -1; s <= 1; s += 2) {
			int n = 14;
			float[] pts = new float[(n + 1) * 3], rad = new float[n + 1];
			int[] col = new int[n + 1];
			for (int i = 0; i <= n; i++) {
				float w = i / (float) n, a = w * 1.9f;
				pts[i * 3] = s * (2.3f + 2.6f * sin(a) * 0.9f);
				pts[i * 3 + 1] = -7.7f - 5.2f * w * (1 - 0.12f * w);
				pts[i * 3 + 2] = -1.6f - 1.5f * sin(w * 2.6f) + w * 1.6f;
				rad[i] = 1.05f * (float) Math.pow(1 - w, 0.72) + 0.05f + (i % 2 == 0 && i < n - 1 ? 0.07f : 0);
				col[i] = Cosmetics.mix(Cosmetics.mix(0xFF4A0A12, 0xFFE0323E, Math.min(1, w * 1.8f)), 0xFFFFD0B0, Math.max(0, w - 0.72f) * 2.6f);
			}
			m.tube(pts, rad, col, 12, false);
		}
		m.submit(sink, pose);
	}

	// ---- Heiligenschein und Orbit ----

	static boolean headband(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		if (id.equals("halo")) {
			float bob = wave(t, 0.08f) * 0.45f;
			torus(new Soft(light), 4.3f, 0.34f, -11.3f + bob, t, 0xFFFFC94A, 0xFFFFFBE2).submit(sink, pose);
			Cosmetics.Mesh fx = new Cosmetics.Mesh(light);
			for (int i = 0; i < 12; i++) {
				float a = i * TAU / 12 + t * 0.02f;
				fx.sprite(Art.GLOW, cos(a) * 4.3f, -11.3f + bob, sin(a) * 4.3f, 2.7f, 0, 1, 0x38FFE08A);
			}
			for (int i = 0; i < 4; i++) {
				float life = fract(t * 0.014f + i * 0.25f), a = i * 2.1f + t * 0.01f;
				fx.sprite(Art.SPARK, cos(a) * 4.4f, -11.6f + bob - life * 2.5f, sin(a) * 4.4f, 1.2f * sin(life * (float) Math.PI), life * 80, 1, 0xFFFFF4C0);
			}
			fx.submit(sink, pose);
			return true;
		}
		if (!id.equals("celestial_halo")) {
			return false;
		}
		pose.pushPose();
		pose.translate(0, -10.8f * PX, 0);
		pose.mulPose(Axis.ZP.rotationDegrees(14));
		pose.mulPose(Axis.XP.rotationDegrees(10 * wave(t, 0.03f)));
		Soft m = new Soft(light);
		torus(m, 5.7f, 0.07f, 0, t, 0xFF6F86E8, 0xFFDCE4FF);
		torus(m, 4.5f, 0.05f, 0, -t, 0xFF8A6AE8, 0xFFE8DCFF);
		Cosmetics.Mesh fx = new Cosmetics.Mesh(light);
		int[] hi = {0xFFFFE9B0, 0xFFB8F2FF, 0xFFF6C8FF}, lo = {0xFFC2702A, 0xFF1F6FC0, 0xFF8A2FC0};
		float[] size = {0.95f, 0.7f, 0.55f};
		for (int i = 0; i < 3; i++) {
			float a = t * (0.05f - i * 0.012f) + i * 2.1f, r = i == 2 ? 4.5f : 5.7f, x = cos(a) * r, z = sin(a) * r;
			int h = hi[i], l = lo[i], q = i;
			m.ball(x, 0, z, size[i], size[i], size[i], 14, 10, true, (u, v) -> Cosmetics.mix(Cosmetics.mix(h, l, v), h, 0.35f * (0.5f + 0.5f * sin(v * 22 + q * 2 + sin(u * TAU) * 1.2f))));
			if (i == 0) { // Ring wie beim Saturn
				for (int k = 0; k < 24; k++) {
					float b = k * TAU / 24, c = b + TAU / 24;
					m.quad(new float[]{x + cos(b) * 1.25f, sin(b) * 0.3f, z + sin(b) * 1.25f}, new float[]{x + cos(c) * 1.25f, sin(c) * 0.3f, z + sin(c) * 1.25f}, new float[]{x + cos(c) * 1.85f, sin(c) * 0.45f, z + sin(c) * 1.85f}, new float[]{x + cos(b) * 1.85f, sin(b) * 0.45f, z + sin(b) * 1.85f}, 0xE0FFE6B0, 0xE0FFE6B0, 0x90C99A5A, 0x90C99A5A, true);
				}
			}
			for (int k = 1; k < 9; k++) { // Schweif auf der Bahn
				float b = a - k * 0.075f;
				fx.sprite(Art.GLOW, cos(b) * r, 0, sin(b) * r, size[i] * (1.9f - k * 0.17f), 0, 1, Cosmetics.alpha(h, 0.5f * (1 - k / 9f)));
			}
			fx.sprite(Art.GLOW, x, 0, z, size[i] * 4, 0, 1, Cosmetics.alpha(h, 0.28f));
		}
		m.submit(sink, pose);
		fx.submit(sink, pose);
		pose.popPose();
		return true;
	}

	/** Leuchtender Ring um den Kopf; ein Glanz laeuft herum. */
	private static Soft torus(Soft m, float r, float thick, float y, float t, int col, int shine) {
		int n = 48;
		float[] pts = new float[(n + 1) * 3], rad = new float[n + 1];
		int[] c = new int[n + 1];
		for (int i = 0; i <= n; i++) {
			float a = i * TAU / n;
			pts[i * 3] = cos(a) * r;
			pts[i * 3 + 1] = y;
			pts[i * 3 + 2] = sin(a) * r;
			rad[i] = thick;
			c[i] = Cosmetics.mix(col, shine, (float) Math.pow(0.5f + 0.5f * cos(a * 2 - t * 0.09f), 2.5));
		}
		return m.tube(pts, rad, c, 10, true);
	}

	// ---- Auren ----

	static void aura(String id, PoseStack pose, Cosmetics.Sink sink, float t) {
		Cosmetics.Mesh m = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
		switch (id) {
			case "hearts" -> {
				for (int i = 0; i < 9; i++) {
					float life = fract(t * (0.0065f + rnd(i) * 0.003f) + rnd(i + 3)), a = i * TAU / 9 + t * 0.02f, r = 8.5f + rnd(i + 6) * 2.5f;
					float beat = 1 + 0.16f * (float) Math.pow(Math.max(0, sin(t * 0.32f + i)), 6), fade = Math.min(1, Math.min(life * 6, (1 - life) * 3));
					float x = cos(a) * r, z = sin(a) * r, y = 19 - life * 25;
					m.sprite(Art.GLOW, x, y, z, 4.6f, 0, 1, Cosmetics.alpha(0x50FF4A86, fade));
					m.sprite(Art.HEART, x, y, z, (2.1f + rnd(i + 9) * 1.1f) * beat, 12 * sin(t * 0.08f + i * 2), 1, Cosmetics.alpha(i % 3 == 0 ? 0xFFFF9CC0 : 0xFFFF3F74, fade));
				}
			}
			case "sparkles" -> {
				for (int i = 0; i < 18; i++) {
					float k = t * 0.045f + rnd(i) * 7, life = fract(k);
					int gen = (int) k, h = i * 31 + gen * 7;
					float s = sin(life * (float) Math.PI), x = (rnd(h) - 0.5f) * 21, y = rnd(h + 1) * 26 - 7, z = (rnd(h + 2) - 0.5f) * 21;
					int c = i % 3 == 0 ? 0xFFFFE28A : i % 3 == 1 ? 0xFFFFFFFF : 0xFFCFE2FF;
					m.sprite(Art.SPARK, x, y, z, (1.6f + rnd(h + 3) * 1.8f) * s, life * 50 + i * 20, 1, c);
					m.sprite(Art.GLOW, x, y, z, 2.2f * s, 0, 1, Cosmetics.alpha(c, 0.35f));
				}
			}
			case "snow", "frost_aura" -> {
				boolean frost = id.equals("frost_aura");
				for (int i = 0; i < 24; i++) {
					float a = rnd(i) * TAU + t * (frost ? 0.006f : 0.002f), r = 6 + rnd(i + 50) * 6.5f, fall = fract(t * (0.0028f + rnd(i + 3) * 0.003f) + rnd(i + 99));
					float x = cos(a) * r + wave(t + i * 30, 0.045f) * 1.6f, z = sin(a) * r, fade = Math.min(1, Math.min(fall, 1 - fall) * 9);
					boolean big = i % 3 == 0 || frost && i % 2 == 0;
					m.sprite(big ? Art.FLAKE : Art.GLOW, x, -13 + fall * 36, z, big ? 1.4f + rnd(i + 7) * 1.1f : 0.8f, t * (1 + rnd(i) * 2) + i * 30, 1, Cosmetics.alpha(frost && i % 4 == 0 ? 0xFFBFE8FF : 0xFFFFFFFF, fade));
				}
				for (int i = 0; frost && i < 12; i++) { // kalter Nebel am Boden
					float a = i * TAU / 12 + t * 0.008f, r = 5 + 2.5f * sin(t * 0.02f + i * 1.7f);
					m.sprite(Art.SMOKE, cos(a) * r, 22.4f - rnd(i) * 1.6f, sin(a) * r, 6.5f + sin(t * 0.04f + i), i * 50 + t * 0.4f, 1, 0x38D6EEFF);
				}
			}
			case "fireflies" -> {
				for (int i = 0; i < 12; i++) {
					float k = 0.5f + 0.5f * wave(t + i * 13, 0.13f), glow = 0.25f + 0.75f * k * k;
					for (int j = 0; j < 6; j++) { // kurze Leuchtspur
						float q = t - j * 1.6f, x = sin(q * 0.021f * (1 + rnd(i)) + i * 1.7f) * 11, z = cos(q * 0.017f * (1 + rnd(i + 3)) + i * 2.3f) * 11, y = 3 + sin(q * 0.03f + i) * 8;
						m.sprite(Art.GLOW, x, y, z, (j == 0 ? 1.5f : 0.95f) * (1 - j * 0.12f), 0, 1, Cosmetics.alpha(j == 0 ? 0xFFF6FFB0 : 0xFFD8F25A, glow * (j == 0 ? 1 : 0.42f * (1 - j / 6f))));
						if (j == 0) {
							m.sprite(Art.GLOW, x, y, z, 4.2f, 0, 1, Cosmetics.alpha(0xFFE2FF5A, 0.28f * glow));
						}
					}
				}
			}
			case "butterflies" -> {
				for (int i = 0; i < 8; i++) {
					float a = t * (0.022f + i * 0.0028f) + i * TAU / 8, r = 9 + i % 3 * 1.4f + sin(t * 0.03f + i);
					float x = cos(a) * r, z = sin(a) * r, y = 3 + sin(t * 0.06f + i * 1.3f) * 7;
					int c = i % 4 == 0 ? 0xFFE3B8FF : i % 2 == 0 ? 0xFF4FB4FF : 0xFF8CE6FF;
					m.sprite(Art.GLOW, x, y, z, 3.6f, 0, 1, Cosmetics.alpha(c, 0.26f));
					m.sprite(Art.BUTTERFLY, x, y, z, 2.7f + i % 2 * 0.6f, 16 * sin(t * 0.05f + i), 0.22f + 0.78f * Math.abs(sin(t * 0.33f + i * 1.1f)), c);
				}
			}
			case "petals" -> {
				for (int i = 0; i < 30; i++) {
					float life = fract(t * (0.0042f + rnd(i) * 0.003f) + rnd(i + 5)), a = rnd(i + 11) * TAU + life * 5, r = 6.5f + rnd(i + 17) * 5.5f;
					int c = i % 3 == 0 ? 0xFFFFF2F7 : i % 3 == 1 ? 0xFFFFC2D8 : 0xFFF58AB6;
					m.sprite(Art.PETAL, cos(a) * r, -14 + life * 37, sin(a) * r, 1.3f + rnd(i + 2) * 0.7f, t * (2 + rnd(i) * 3) + i * 47, 0.35f + 0.65f * Math.abs(sin(t * 0.09f + i)), Cosmetics.alpha(c, Math.min(1, Math.min(life * 8, (1 - life) * 4))));
				}
			}
			case "shadow" -> {
				for (int i = 0; i < 22; i++) { // Rauch
					float life = fract(t * (0.0075f + rnd(i) * 0.004f) + rnd(i + 1)), a = rnd(i + 3) * TAU + life * 1.4f, r = 5 + rnd(i + 7) * 4 - life * 1.5f;
					m.sprite(Art.SMOKE, cos(a) * r, 23 - life * 29, sin(a) * r, 5 + life * 5.5f, i * 77 + t * (rnd(i) - 0.5f) * 3, 1, Cosmetics.alpha(i % 4 == 0 ? 0xC0462468 : 0xD0130E1C, Math.min(1, Math.min(life * 5, (1 - life) * 1.6f))));
				}
				for (int i = 0; i < 14; i++) { // violette Glut
					float life = fract(t * 0.014f + rnd(i + 30)), a = rnd(i + 33) * TAU + life * 2.4f;
					m.sprite(Art.GLOW, cos(a) * 7, 21 - life * 29, sin(a) * 7, 1.2f * (1 - life * 0.6f), 0, 1, Cosmetics.alpha(0xFFC88CFF, 1 - life));
				}
			}
			case "bubble_aura" -> {
				for (int i = 0; i < 16; i++) {
					float life = fract(t * (0.0055f + rnd(i) * 0.004f) + rnd(i + 9)), a = rnd(i + 21) * TAU, r = 7 + rnd(i + 33) * 5, s = 1.7f + rnd(i + 5) * 2.4f;
					float x = cos(a) * r + wave(t + i * 40, 0.05f) * 1.4f, z = sin(a) * r, y = 22 - life * 36, pop = Math.max(0, (life - 0.95f) / 0.05f);
					m.sprite(Art.BUBBLE, x, y, z, s * (1 + pop * 0.5f), 8 * sin(t * 0.1f + i), 1 + 0.06f * wave(t + i * 11, 0.35f), Cosmetics.alpha(WingShapes.mix(0xFFFFFFFF, WingShapes.hsv(rnd(i) + t * 0.003f, 0.5f, 1, 255), 0.45f), Math.min(1, life * 8) * (1 - pop)));
				}
			}
			case "celestial_aura" -> {
				for (int i = 0; i < 6; i++) { // Sternschnuppen
					float life = fract(t * 0.013f + rnd(i)), a = rnd(i + 13) * TAU, r = 6 + rnd(i + 7) * 6;
					float x = cos(a) * r + (1 - life) * 7, z = sin(a) * r, y = -18 + life * 40, fade = Math.min(1, (1 - life) * 4);
					for (int k = 0; k < 14; k++) {
						float f = 1 - k / 14f;
						m.sprite(Art.GLOW, x + k * 0.32f, y - k * 0.52f, z, 1.5f * f, 0, 1, Cosmetics.alpha(k < 2 ? 0xFFFFFFFF : 0xFF9FB4FF, f * f * fade));
					}
					m.sprite(Art.SPARK, x, y, z, 2.6f, t * 3, 1, Cosmetics.alpha(0xFFFFFFFF, fade));
				}
				for (int i = 0; i < 14; i++) {
					float a = rnd(i + 60) * TAU + t * 0.006f, tw = 0.5f + 0.5f * wave(t + i * 17, 0.12f);
					m.sprite(Art.STAR, cos(a) * 11, -8 + rnd(i + 70) * 29, sin(a) * 11, 0.7f + 0.6f * tw, t + i * 40, 1, Cosmetics.alpha(i % 2 == 0 ? 0xFFFFE9A8 : 0xFFC4D0FF, 0.35f + 0.65f * tw));
				}
				Soft moons = new Soft(Cosmetics.FULL_BRIGHT);
				for (int i = 0; i < 2; i++) {
					float a = t * (i == 0 ? 0.03f : -0.022f) + i * (float) Math.PI, x = cos(a) * 11, z = sin(a) * 11, s = 1.25f - i * 0.4f;
					int q = i;
					moons.ball(x, 2 + i * 8, z, s, s, s, 16, 12, true, (u, v) -> Cosmetics.mix(q == 0 ? 0xFFFFF8DC : 0xFFD5DEFF, q == 0 ? 0xFFB89A5C : 0xFF5468C0, v * 0.75f + 0.35f * Cosmetics.noise(sin(u * TAU) * 3 + 5, v * 7)));
					m.sprite(Art.GLOW, x, 2 + i * 8, z, s * 4.4f, 0, 1, i == 0 ? 0x50FFF0C0 : 0x509FB4FF);
				}
				moons.submit(sink, pose);
			}
			default -> { // rings: zwei Lichtringe, um die Funken laufen
				Soft s = new Soft(Cosmetics.FULL_BRIGHT);
				for (int q = 0; q < 2; q++) {
					float tilt = (float) Math.toRadians(q == 0 ? 25 : -25), dir = q == 0 ? 1 : -1;
					int n = 64, col = q == 0 ? 0xFF2FD8FF : 0xFFFF4FD8;
					float[] pts = new float[(n + 1) * 3], rad = new float[n + 1];
					int[] c = new int[n + 1];
					for (int i = 0; i <= n; i++) {
						float a = i * TAU / n, z = sin(a) * 11;
						pts[i * 3] = cos(a) * 11;
						pts[i * 3 + 1] = 6 + z * sin(tilt);
						pts[i * 3 + 2] = z * cos(tilt);
						float k = (float) Math.pow(0.5f + 0.5f * cos(a * 3 - dir * t * 0.12f), 3);
						rad[i] = 0.12f + 0.2f * k;
						c[i] = Cosmetics.mix(Cosmetics.alpha(col, 0.55f), 0xFFFFFFFF, k * 0.75f);
					}
					s.tube(pts, rad, c, 7, true);
					for (int i = 0; i < 3; i++) {
						float a = (i * TAU / 3 + dir * t * 0.04f), z = sin(a) * 11;
						m.sprite(Art.GLOW, cos(a) * 11, 6 + z * sin(tilt), z * cos(tilt), 3.4f, 0, 1, Cosmetics.alpha(col, 0.7f));
						m.sprite(Art.SPARK, cos(a) * 11, 6 + z * sin(tilt), z * cos(tilt), 2, t * 4, 1, 0xFFFFFFFF);
					}
				}
				s.submit(sink, pose);
			}
		}
		m.submit(sink, pose);
	}
}
