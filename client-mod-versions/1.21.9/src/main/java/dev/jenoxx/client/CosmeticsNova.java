package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Weltraum-, Gewitter- und Enten-Set, Ballons, Teddy und neue Haustiere. Einheit: Pixel, y zeigt nach unten, vorn ist -z. */
final class CosmeticsNova {
	private static final float PX = 1f / 16f;
	private static final int DUCK = 0xFFFFD43B, DUCK_D = 0xFFF0A92A, BEAK = 0xFFFF8A2B, INK = 0xFF17171C, WHITE = 0xFFFFFFFF;

	private CosmeticsNova() {}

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
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	private static final Map<String, Soft> FIXED = new HashMap<>();

	/** Formen, die sich nie aendern: nur einmal bauen. */
	private static Soft fixed(String key, Supplier<Soft> build) {
		return FIXED.computeIfAbsent(Cosmetics.blocky ? key + "#b" : key, k -> build.get());
	}

	/** Glaenzende Oberflaeche (Gummi, Ballon): heller Fleck vorn oben links, unten dunkler. */
	private static Soft.Colour gloss(int base, float shine) {
		return (u, w) -> {
			float du = Math.abs(u - 0.66f), dw = w - 0.24f;
			float spot = clamp01(1 - (du * du * 34 + dw * dw * 46));
			int col = Cosmetics.mix(Cosmetics.mix(base, WHITE, 0.14f * (1 - w)), 0xFF000000 | (base & 0xFFFFFF) >> 1 & 0x7F7F7F, clamp01((w - 0.5f) * 0.55f));
			return Cosmetics.mix(col, base & 0xFF000000 | 0xFFFFFF, spot * shine);
		};
	}

	private static Soft.Colour flat(int col) {
		return (u, w) -> col;
	}

	// ---------- Fluegel ----------

	static boolean wings(String id, Motion mo, WingPhysics.State st, PoseStack pose, Cosmetics.Sink sink, float t, boolean hasCape, int light) {
		boolean raven = id.equals("raven_wings");
		if (!raven && !id.equals("aurora_wings")) {
			return false;
		}
		float spread = clamp01(st.spread);
		for (int side = -1; side <= 1; side += 2) {
			float open = st.back() - side * st.turn;
			pose.pushPose();
			pose.translate(side * (hasCape ? 4.4f : 1.2f) * PX, 2.6f * PX, (hasCape ? 3.4f : 2.6f) * PX);
			pose.mulPose(Axis.YP.rotationDegrees(-side * open));
			// die Nordlicht-Schwingen stehen von selbst schon hoch: sonst wuerden sich die Spitzen ueber dem Kopf kreuzen
			pose.mulPose(Axis.ZP.rotationDegrees(-side * (raven ? st.up() : st.up() * 0.8f - 16)));
			pose.scale(side, 1, 1);
			mo.mesh(id, () -> raven ? raven(st, spread, t) : aurora(st, spread, t)).submit(sink, pose, light);
			pose.popPose();
		}
		return true;
	}

	/** Knochen des Fluegels bei f = 0..1: erst schraeg nach oben, dann im Bogen nach aussen. */
	private static float[] bone(float f, float spread, float lag) {
		double a = Math.toRadians(-52 - 12 * spread + 74 * f);
		float r = 13.5f * f;
		return new float[]{0.6f + r * c(a * 0.82), r * s(a * 0.95) - 2.2f * s(f * Math.PI), lag * f * f};
	}

	private static Soft raven(WingPhysics.State st, float spread, float t) {
		Soft m = new Soft(0);
		float lag = 4.2f * st.amp * c(st.phase - 0.5f) + st.liftV * 0.7f;
		// drei Lagen: lange Schwungfedern hinten, Deckfedern davor, kleine Federn am Knochen
		for (int layer = 0; layer < 3; layer++) {
			int n = layer == 0 ? 11 : layer == 1 ? 10 : 9;
			for (int i = 0; i < n; i++) {
				float f = (i + 0.5f) / n;
				float[] b = bone(0.12f + 0.88f * f, spread, lag);
				double a = Math.toRadians(112 - (78 + 14 * spread) * Math.pow(f, 1.25) + layer * 5 + 5.5 * s(st.phase - f * 1.6) * st.amp);
				float len = (layer == 0 ? 10.5f + 6.5f * f - (f > 0.86f ? 2 : 0) : layer == 1 ? 6.6f + 2.6f * f : 3.3f + 0.8f * f);
				float wide = layer == 0 ? 1.25f : layer == 1 ? 1.15f : 0.95f;
				feather(m, b[0], b[1], b[2] + 0.34f - layer * 0.3f + 0.02f * i, c(a), s(a), len, wide, lag * 0.5f * (0.4f + f), layer, i, t);
			}
		}
		// Knochen
		int n = 9;
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			float f = i / (float) (n - 1);
			float[] b = bone(f, spread, lag);
			System.arraycopy(b, 0, p, i * 3, 3);
			r[i] = 0.95f - 0.5f * f;
			col[i] = Cosmetics.mix(0xFF1A1B22, 0xFF2C2F3C, f);
		}
		m.tube(p, r, col, 7, false);
		return m;
	}

	private static void feather(Soft m, float x, float y, float z, float dx, float dy, float len, float wide, float lag, int layer, int index, float t) {
		float[] at = {0, 0.25f, 0.55f, 0.82f, 1}, w = {0.45f, 0.95f, 1, 0.78f, 0};
		float qx = -dy, qy = dx;
		float sheen = 0.5f + 0.5f * s(t * 0.05 + index * 0.55 + layer);
		int root = 0xFF101117, tip = Cosmetics.mix(0xFF23263A, index % 2 == 0 ? 0xFF3B57A8 : 0xFF5A3F9C, 0.35f + 0.45f * sheen), edge = Cosmetics.mix(tip, 0xFFAFC0EA, 0.35f);
		if (Cosmetics.blocky) {
			// gerade Stufen statt einer runden Feder
			w = new float[]{0.62f, 0.62f, 1, 0.62f, 0.62f};
		}
		for (int k = 0; k < 4; k++) {
			float[] mid0 = {x + dx * len * at[k], y + dy * len * at[k], z + lag * at[k] * at[k] - 0.16f * w[k]}, mid1 = {x + dx * len * at[k + 1], y + dy * len * at[k + 1], z + lag * at[k + 1] * at[k + 1] - 0.16f * w[k + 1]};
			int c0 = Cosmetics.mix(root, tip, at[k]), c1 = Cosmetics.mix(root, tip, at[k + 1]), e0 = Cosmetics.mix(root, edge, at[k]), e1 = Cosmetics.mix(root, edge, at[k + 1]);
			for (int sd = -1; sd <= 1; sd += 2) {
				float a = wide * w[k] * sd * (sd < 0 ? 0.7f : 1), b = Cosmetics.blocky ? a : wide * w[k + 1] * sd * (sd < 0 ? 0.7f : 1);
				m.quad(mid0, new float[]{mid0[0] + qx * a, mid0[1] + qy * a, mid0[2] + 0.16f * w[k]}, new float[]{mid1[0] + qx * b, mid1[1] + qy * b, mid1[2] + 0.16f * w[k + 1]}, mid1, c0, e0, e1, c1, false);
			}
		}
	}

	/** Leuchtende Vorhaenge wie Polarlicht: Baender aus Licht, die durch die Schwinge laufen. */
	private static Soft aurora(WingPhysics.State st, float spread, float t) {
		Soft m = new Soft(0);
		float lag = 4.6f * st.amp * c(st.phase - 0.5f) + st.liftV;
		for (int b = 0; b < 5; b++) {
			int n = Cosmetics.blocky ? 6 : 16;
			double from = Math.toRadians(-64 + b * (24 + 5 * spread));
			float len = 19 - b * 2.3f;
			for (int i = 0; i < n; i++) {
				float[][] q = new float[4][];
				int[] col = new int[4];
				for (int k = 0; k < 4; k++) {
					float f = (i + (k == 1 || k == 2 ? 1 : 0)) / (float) n, in = k >= 2 ? 1 : 0;
					double a = from + 0.34 * f + 0.07 * s(t * 0.09 - f * 5 + b);
					float r = 1 + len * f, wave = 0.9f * s(t * 0.13 - f * 6 + b * 1.4) * f;
					float drop = (1.4f + 5.2f * s(Math.PI * Math.min(1, f * 1.08)) * (1 - 0.09f * b)) * in;
					q[k] = new float[]{0.8f + c(a) * r - s(a) * drop * 0.35f, s(a) * r + drop, lag * f * f + wave + 0.35f * b - in * wave * 0.6f};
					float hue = clamp01(f * 0.8f + 0.12f * b + 0.14f * s(t * 0.04 + b));
					int cc = hue < 0.5f ? Cosmetics.mix(0xFF5CFFB4, 0xFF48C8FF, hue * 2) : Cosmetics.mix(0xFF48C8FF, 0xFFB478FF, hue * 2 - 1);
					float ray = 0.62f + 0.38f * s(f * 34 - t * 0.12 + b * 2);
					col[k] = Cosmetics.alpha(in > 0 ? cc : Cosmetics.mix(cc, WHITE, 0.55f), (in > 0 ? 0.10f : 0.98f * (0.6f + 0.4f * ray)) * (1 - 0.66f * f * f));
				}
				m.quad(q[0], q[1], q[2], q[3], col[0], col[1], col[2], col[3], true);
			}
		}
		for (int i = 0; i < 9; i++) { // Sternenstaub
			float life = (t * 0.012f + rnd(i)) % 1f;
			double a = Math.toRadians(-60 + rnd(i + 9) * 110);
			float r = 5 + 15 * life, sz = 0.34f * s(life * Math.PI);
			m.ball(c(a) * r, s(a) * r, lag * life * life + 0.8f * s(t * 0.1 + i), sz, sz, sz, 5, 4, true, flat(0xFFF2FFFA));
		}
		return m;
	}

	// ---------- Umhaenge ----------

	static final int GX = 16, GY = 28;

	static boolean isCape(String id) {
		return id.equals("aurora_cape") || id.equals("chrome_cape");
	}

	static Soft cape(String id, float[] srf, float t) {
		Soft m = new Soft(0);
		int w = GX + 1;
		int[] col = new int[w * (GY + 1)];
		boolean[] glow = new boolean[col.length];
		boolean chrome = id.equals("chrome_cape");
		for (int j = 0; j <= GY; j++) {
			for (int i = 0; i < w; i++) {
				int k = j * w + i;
				float u = i / (float) GX, v = j / (float) GY, nx = srf[k * 6 + 3], ny = srf[k * 6 + 4];
				if (chrome) {
					// fluessiges Metall: spiegelt einen Horizont, der mit den Falten und der Zeit wandert
					float flow = Cosmetics.fbm(u * 2.4f + t * 0.012f, v * 3.2f - t * 0.018f) - 0.5f;
					float e = v * 1.5f + nx * 1.7f + ny * 1.1f + flow * 1.25f + 0.25f * s(t * 0.03);
					float band = 0.5f + 0.5f * s(e * 5.2);
					int cc = Cosmetics.mix(0xFF23262E, 0xFFD9DEE8, band * band * (3 - 2 * band));
					col[k] = Cosmetics.mix(cc, WHITE, clamp01((band - 0.86f) * 8));
				} else {
					int sky = Cosmetics.mix(0xFF070A1C, 0xFF14264A, v);
					float bend = 0.10f * s(u * 7 + t * 0.03) + 0.06f * s(u * 15 - t * 0.045);
					float a1 = clamp01(1 - Math.abs(v - 0.36f - bend) * (v < 0.36f + bend ? 3.2f : 9)), a2 = clamp01(1 - Math.abs(v - 0.55f + bend * 0.8f) * (v < 0.55f - bend * 0.8f ? 4.2f : 11));
					float ray = 0.55f + 0.45f * s(u * 31 + 3 * s(t * 0.02) + t * 0.05);
					int cc = Cosmetics.mix(sky, 0xFF46F2A6, a1 * (0.4f + 0.6f * ray));
					cc = Cosmetics.mix(cc, 0xFFA060FF, a2 * 0.75f * (1.25f - 0.6f * ray));
					glow[k] = a1 + a2 > 0.12f;
					if (rnd(k * 7) > 0.93f && v < 0.6f) {
						cc = Cosmetics.mix(cc, WHITE, 0.5f + 0.5f * s(t * 0.12 + k));
						glow[k] = true;
					}
					float hill = 0.80f - 0.10f * s(u * 5.2 + 0.6) - 0.05f * s(u * 13), hill2 = 0.9f - 0.05f * s(u * 8 + 2);
					float in = clamp01((v - hill) * 26 + 0.5f), snow = clamp01(1 - (v - hill - 0.03f) * 13);
					cc = Cosmetics.mix(cc, Cosmetics.mix(0xFF122036, 0xFFC4D6EA, snow), in); // Schnee auf den Gipfeln
					cc = Cosmetics.mix(cc, 0xFF05070F, clamp01((v - hill2) * 26 + 0.5f));
					glow[k] &= in < 0.5f;
					col[k] = cc;
				}
			}
		}
		float th = 0.26f;
		int in = chrome ? 0xFF1C1E25 : 0xFF0A0E1C;
		for (int j = 0; j < GY; j++) {
			for (int i = 0; i < GX; i++) {
				int k = j * w + i, d = k + w;
				m.at(srf, k, th, false, col[k], glow[k]).at(srf, d, th, false, col[d], glow[d]).at(srf, d + 1, th, false, col[d + 1], glow[d + 1]).at(srf, k + 1, th, false, col[k + 1], glow[k + 1]);
				m.at(srf, k, -th, true, in, false).at(srf, k + 1, -th, true, in, false).at(srf, d + 1, -th, true, in, false).at(srf, d, -th, true, in, false);
			}
		}
		CosmeticsGlass.borders(m, srf, GX, GY, th, chrome ? 0xFFEFF3FA : 0xFF1B2B4C, false);
		return m;
	}

	// ---------- Kopf ----------

	static boolean hat(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		switch (id) {
			case "duck_hat" -> {
				pose.pushPose();
				pose.translate(0, -8.1f * PX, 0.3f * PX);
				pose.mulPose(Axis.XP.rotationDegrees(mo.headX * 0.55f));
				pose.mulPose(Axis.ZP.rotationDegrees(mo.headZ * 0.55f));
				float q = 1 + 0.02f * s(t * 0.12);
				pose.scale(1.3f, 1.3f * q, 1.3f);
				fixed("duck", () -> duck(new Soft(0), true)).submit(sink, pose, light);
				pose.popPose();
			}
			case "propeller_cap" -> {
				fixed("cap", CosmeticsNova::cap).submit(sink, pose, light);
				pose.pushPose();
				pose.translate(0, -11.6f * PX, 0);
				pose.mulPose(Axis.XP.rotationDegrees(mo.headX * 0.3f));
				pose.mulPose(Axis.ZP.rotationDegrees(mo.headZ * 0.3f));
				pose.mulPose(Axis.YP.rotationDegrees(t * (11 + 9 * s(t * 0.021)) % 360));
				Soft b = fixed("prop", () -> {
					Soft m = new Soft(0);
					m.tube(new float[]{0, 0.9f, 0, 0, -1.3f, 0}, new float[]{0.24f, 0.24f}, new int[]{0xFFB8BCC8, 0xFFE9ECF2}, 8, false);
					for (int k = -1; k <= 1; k += 2) {
						int cc = k < 0 ? 0xFFFF4B5C : 0xFF3E9BFF;
						float[] a = {0, -1.25f, -0.35f * k}, e = {k * 5.4f, -1.55f, -1.1f}, f = {k * 5.4f, -1.0f, 1.1f}, d = {0, -0.95f, 0.35f * k};
						m.quad(a, e, f, d, cc, cc, Cosmetics.mix(cc, WHITE, 0.35f), cc, false);
						m.ball(k * 5.4f, -1.28f, 0, 0.7f, 0.12f, 1.1f, 10, 5, false, flat(cc));
					}
					m.ball(0, -1.4f, 0, 0.62f, 0.55f, 0.62f, 10, 7, false, gloss(0xFFFFD43B, 0.9f));
					return m;
				});
				b.submit(sink, pose, light);
				pose.popPose();
			}
			case "rain_cloud" -> rainCloud(mo, pose, sink, t, light);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Quietscheente; steht mit dem Bauch bei y = 0. */
	private static Soft duck(Soft m, boolean rubber) {
		m.ball(0, -1.9f, 0.4f, 2.5f, 2f, 3f, 22, 14, false, gloss(DUCK, rubber ? 0.75f : 0.2f));
		m.tube(new float[]{0, -2.4f, 2.4f, 0, -3.3f, 3.5f, 0, -4.1f, 4f}, new float[]{1.3f, 0.75f, 0.1f}, new int[]{DUCK, DUCK, DUCK_D}, 10, false); // Buerzel
		m.ball(0, -4.9f, -1.2f, 1.95f, 1.85f, 1.9f, 20, 14, false, gloss(DUCK, rubber ? 0.9f : 0.25f));
		m.ball(0, -4.55f, -3.2f, 1.15f, 0.36f, 1.05f, 14, 7, false, gloss(BEAK, 0.4f));
		m.ball(0, -4.2f, -2.95f, 0.85f, 0.28f, 0.8f, 12, 6, false, flat(0xFFE56E16));
		for (int k = -1; k <= 1; k += 2) {
			m.ball(k * 2.15f, -2.3f, 0.9f, 0.6f, 1.15f, 1.75f, 12, 8, false, flat(DUCK_D));
			m.ball(k * 1.02f, -5.4f, -2.65f, 0.36f, 0.46f, 0.3f, 10, 7, false, flat(INK));
			m.ball(k * 1.02f - 0.1f, -5.55f, -2.92f, 0.13f, 0.13f, 0.1f, 6, 4, true, flat(WHITE));
			m.ball(k * 1.5f, -4.65f, -2.45f, 0.34f, 0.2f, 0.2f, 8, 5, false, flat(0xFFFFA05A));
		}
		return m;
	}

	private static Soft cap() {
		Soft m = new Soft(0);
		int[] pan = {0xFFFF4B5C, 0xFFFFD43B, 0xFF3E9BFF, 0xFF3CC66B};
		m.dome(0, -7f, 0, 4.75f, 4f, 4.75f, 32, 9, 0.5f, false, (u, w) -> {
			float q = u * 8 % 1f;
			int cc = pan[(int) (u * 8 + 0.001f) % 4];
			return q < 0.04f || q > 0.96f ? Cosmetics.mix(cc, 0xFF000000, 0.22f) : cc;
		});
		int n = 25;
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) { // Bund
			double a = i * Math.PI * 2 / (n - 1);
			p[i * 3] = c(a) * 4.7f;
			p[i * 3 + 1] = -7f;
			p[i * 3 + 2] = s(a) * 4.7f;
			r[i] = 0.32f;
			col[i] = 0xFF2B6FC4;
		}
		m.tube(p, r, col, 6, false);
		int k = 14;
		for (int i = 0; i < k; i++) { // Schirm
			double a = Math.PI + i * Math.PI / k, b = Math.PI + (i + 1) * Math.PI / k;
			float[] a0 = {c(a) * 4.6f, -7.1f, s(a) * 4.6f}, b0 = {c(b) * 4.6f, -7.1f, s(b) * 4.6f};
			float[] a1 = {c(a) * 4.7f, -6.8f + 0.5f * s(a), s(a) * 7.6f}, b1 = {c(b) * 4.7f, -6.8f + 0.5f * s(b), s(b) * 7.6f};
			m.quad(a0, b0, b1, a1, 0xFF3E9BFF, 0xFF3E9BFF, 0xFF2B6FC4, 0xFF2B6FC4, false);
			for (float[] q : new float[][]{a0, b0, a1, b1}) {
				q[1] += 0.3f;
			}
			m.quad(a1, b1, b0, a0, 0xFF1F4F8C, 0xFF1F4F8C, 0xFF1F4F8C, 0xFF1F4F8C, false);
		}
		return m;
	}

	private static void rainCloud(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		float x = -mo.tipZ * 0.12f, z = -mo.tipX * 0.12f, y = -17.5f + 0.5f * s(t * 0.07);
		float beat = t % 130, flash = beat < 3 || beat > 6 && beat < 9 ? 1 : 0;
		pose.pushPose();
		pose.translate(x * PX, y * PX, z * PX);
		Soft cl = fixed(flash > 0 ? "cloud_f" : "cloud", () -> {
			Soft m = new Soft(0);
			int hi = flash > 0 ? 0xFFFFFFFF : 0xFFC9CEDA, lo = flash > 0 ? 0xFFC9D6FF : 0xFF5C6373;
			float[][] puff = {{0, 0, 0, 3.6f}, {-3.4f, 0.7f, 0.3f, 2.5f}, {3.5f, 0.6f, -0.2f, 2.6f}, {-1.6f, -1.5f, 0.6f, 2.6f}, {1.9f, -1.3f, -0.5f, 2.5f}, {-5.3f, 1.3f, 0, 1.6f}, {5.4f, 1.3f, 0.2f, 1.6f},
					{0.4f, 0.4f, -2.2f, 2.5f}, {-0.5f, 0.5f, 2.3f, 2.5f}};
			for (float[] q : puff) {
				m.ball(q[0], q[1], q[2], q[3], q[3] * 0.82f, q[3], 16, 10, flash > 0, (u, w) -> Cosmetics.mix(hi, lo, clamp01(w * 1.25f - 0.1f)));
			}
			return m;
		});
		cl.submit(sink, pose, light);
		mo.mesh("rain", () -> {
			Soft m = new Soft(0);
			for (int i = 0; i < 16; i++) {
				float life = (t * 0.075f + rnd(i)) % 1f;
				int g = (int) (t * 0.075f + rnd(i)) * 17 + i;
				float rx = (rnd(g) - 0.5f) * 10.5f, rz = (rnd(g + 5) - 0.5f) * 6, ry = 2 + life * 9;
				if (Math.abs(rx) < 5 && Math.abs(rz) < 5 && ry > 9.2f) { // Tropfen platzen auf dem Kopf
					float q = 1 - life;
					m.ball(rx, 9.2f, rz, 0.8f * (1 - q), 0.12f, 0.8f * (1 - q), 8, 4, true, flat(0xB0A9D4FF));
					continue;
				}
				m.tube(new float[]{rx, ry, rz, rx - mo.windX * 0.2f, ry + 1.5f, rz + mo.windZ * 0.15f}, new float[]{0.05f, 0.16f}, new int[]{0x808FC4FF, 0xE0A9D4FF}, 5, true);
			}
			if (beat < 9) { // Blitz neben dem Kopf
				int seed = (int) (t / 130);
				float bx = rnd(seed) > 0.5f ? 5.6f : -5.6f;
				bolt(m, bx * 0.6f, 2, -1, bx, 11.5f, -2, 0.34f, seed * 9 + (beat < 4 ? 0 : 4), 1 - beat / 11f);
			}
			return m;
		}).submit(sink, pose, light);
		pose.popPose();
	}

	/** Gezackter Blitz von a nach b mit Schein. */
	private static void bolt(Soft m, float ax, float ay, float az, float bx, float by, float bz, float r, int seed, float a) {
		int n = 7;
		float[] p = new float[n * 3], in = new float[n], out = new float[n];
		int[] ci = new int[n], co = new int[n];
		float jag = 0.16f * (float) Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
		for (int i = 0; i < n; i++) {
			float f = i / (float) (n - 1), k = i == 0 || i == n - 1 ? 0 : 1;
			p[i * 3] = ax + (bx - ax) * f + (rnd(seed + i * 3) - 0.5f) * 2 * jag * k;
			p[i * 3 + 1] = ay + (by - ay) * f + (rnd(seed + i * 3 + 1) - 0.5f) * jag * k;
			p[i * 3 + 2] = az + (bz - az) * f + (rnd(seed + i * 3 + 2) - 0.5f) * 2 * jag * k;
			in[i] = r * (1 - 0.6f * f);
			out[i] = r * 2.8f * (1 - 0.6f * f);
			ci[i] = Cosmetics.alpha(0xFFFFFFFF, a);
			co[i] = Cosmetics.alpha(0xFF7FB2FF, 0.3f * a);
		}
		m.tube(p, in, ci, 5, true);
		m.tube(p, out, co, 6, true);
	}

	// ---------- Hals ----------

	static boolean neck(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		if (!id.equals("star_chain")) {
			return false;
		}
		float push = 0.55f * mo.armor * 1.6f, sx = lim(mo.headZ * 0.05f, 1.6f), sz = Math.min(0, lim(mo.windZ * 0.12f, 1));
		Soft m = new Soft(0);
		int n = 27;
		for (int i = 0; i < n; i++) { // Glieder abwechselnd breit und schmal
			float f = i / (float) (n - 1), k = 2 * f - 1, drop = (float) Math.sqrt(1 - Math.min(1, k * k));
			float x = k * 3.5f + sx * drop, y = -0.1f + 5.2f * drop * drop * 0.9f, z = -2.35f - push - 0.25f * drop + (Math.abs(k) > 0.9f ? 1.2f * (Math.abs(k) - 0.9f) * 10 : 0) + sz * drop * 0.3f;
			boolean wide = i % 2 == 0;
			m.ball(x, y, z, wide ? 0.36f : 0.22f, wide ? 0.22f : 0.36f, 0.2f, 7, 5, false, gloss(0xFFF0C24B, 0.8f));
		}
		m.submit(sink, pose, light);
		pose.pushPose();
		pose.translate(sx * PX, 4.7f * PX, (-2.65f - push + sz * 0.3f) * PX);
		pose.mulPose(Axis.ZP.rotationDegrees(lim(-mo.headZ * 1.1f, 40)));
		pose.mulPose(Axis.YP.rotationDegrees(18 * s(t * 0.05) + lim(mo.windX * 10, 30)));
		fixed("star", () -> {
			Soft q = new Soft(0);
			q.tube(new float[]{0, -0.5f, 0, 0, 0.4f, 0}, new float[]{0.2f, 0.2f}, new int[]{0xFFD9A22E, 0xFFD9A22E}, 6, false);
			for (int f = -1; f <= 1; f += 2) {
				for (int i = 0; i < 10; i++) {
					double a = -Math.PI / 2 + i * Math.PI / 5, b = a + Math.PI / 5;
					float ra = i % 2 == 0 ? 1.75f : 0.78f, rb = i % 2 == 0 ? 0.78f : 1.75f;
					q.tri(new float[]{0, 2.1f, 0.5f * f}, new float[]{c(a) * ra, 2.1f + s(a) * ra, 0}, new float[]{c(b) * rb, 2.1f + s(b) * rb, 0}, i % 2 == 0 ? 0xFFFFE08A : 0xFFE3A932, false);
				}
			}
			q.ball(0, 2.1f, -0.42f, 0.42f, 0.42f, 0.24f, 10, 7, true, gloss(0xFFBFE6FF, 1));
			return q;
		}).submit(sink, pose, light);
		pose.popPose();
		return true;
	}

	private static float lim(float x, float m) {
		return Math.max(-m, Math.min(m, x));
	}

	// ---------- Schuhe (Bein: y 0..12) ----------

	static boolean shoe(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light, int side) {
		if (id.equals("duck_slippers")) {
			fixed("slipper", () -> {
				Soft m = new Soft(0);
				m.ball(0, 10.9f, -0.5f, 2.75f, 1.75f, 3.6f, 22, 14, false, gloss(DUCK, 0.35f));
				m.ball(0, 9.7f, 0.5f, 2.55f, 0.75f, 2.55f, 18, 8, false, flat(0xFFFFE680)); // Pluesch-Rand
				m.ball(0, 10.7f, -4f, 1.5f, 0.42f, 1.2f, 14, 7, false, gloss(BEAK, 0.4f));
				m.ball(0, 11.15f, -3.8f, 1.15f, 0.34f, 0.95f, 12, 6, false, flat(0xFFE56E16));
				for (int k = -1; k <= 1; k += 2) {
					m.ball(k * 1.1f, 9.75f, -3.15f, 0.42f, 0.52f, 0.36f, 10, 7, false, flat(INK));
					m.ball(k * 1.1f - 0.12f, 9.55f, -3.46f, 0.15f, 0.15f, 0.1f, 6, 4, true, flat(WHITE));
				}
				m.tube(new float[]{0, 9.6f, -2.6f, 0.1f, 8.6f, -2.5f, 0.7f, 8.1f, -2.2f}, new float[]{0.35f, 0.25f, 0.05f}, new int[]{DUCK, DUCK, DUCK_D}, 6, false); // Strubbel
				return m;
			}).submit(sink, pose, light);
			return true;
		}
		if (!id.equals("rocket_boots")) {
			return false;
		}
		Cosmetics.Mesh b = new Cosmetics.Mesh(light);
		b.add(-2.35f, 6.4f, -2.35f, 2.35f, 11.2f, 2.35f, 0xFFE9ECF3).add(-2.5f, 6f, -2.5f, 2.5f, 7f, 2.5f, 0xFF2A2D38);
		b.add(-2.4f, 9.6f, -3.4f, 2.4f, 11.4f, 2.4f, 0xFFD5DAE5).add(-2.5f, 11.2f, -3.5f, 2.5f, 12.2f, 2.5f, 0xFF2A2D38);
		b.add(-2.42f, 8f, -2.42f, 2.42f, 8.5f, 2.42f, 0xFFFF5A3C);
		b.add(-side * 2.3f - 0.75f, 7f, -1f, -side * 2.3f + 0.75f, 11.6f, 1f, 0xFF9AA2B4).add(-side * 2.3f - 0.9f, 6.6f, -1.15f, -side * 2.3f + 0.9f, 7.2f, 1.15f, 0xFFFF5A3C);
		b.glow(-1.2f, 9f, -2.5f, 1.2f, 9.4f, -2.3f, 0xFF6FE0FF);
		b.submit(sink, pose);
		float power = clamp01(0.32f + Math.abs(mo.windZ) * 0.2f + Math.abs(mo.windY) * 0.4f);
		Soft f = new Soft(Cosmetics.FULL_BRIGHT);
		for (int k = 0; k < 2; k++) { // Duese aussen und unter der Sohle
			float x = k == 0 ? -side * 2.3f : 0, y = k == 0 ? 11.6f : 12.2f, z = k == 0 ? 0 : 0.8f, r = k == 0 ? 0.7f : 1.2f;
			float len = (2 + 4.5f * power) * (0.85f + 0.2f * s(t * 2.1 + k * 2 + side));
			for (int in = 0; in < 2; in++) {
				float q = in == 0 ? 1 : 0.55f;
				f.tube(new float[]{x, y, z, x, y + len * 0.3f * q, z, x + 0.2f * s(t * 1.3), y + len * 0.7f * q, z, x, y + len * q, z}, new float[]{r * 0.7f * q, r * q, r * 0.6f * q, 0.03f},
						in == 0 ? new int[]{0xE0FFB03A, 0xC8FF8A2A, 0x90FF5A1E, 0x20FF3A10} : new int[]{0xFFFFFFFF, 0xFFE6F6FF, 0xF0FFE9A8, 0x80FFD060}, 8, true);
			}
		}
		f.submit(sink, pose);
		return true;
	}

	// ---------- Auren (Koerpermitte y = 6, Boden y = 24) ----------

	static boolean aura(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		switch (id) {
			case "storm_aura" -> mo.mesh(id, () -> storm(t)).submit(sink, pose, Cosmetics.FULL_BRIGHT);
			case "music_aura" -> mo.mesh(id, () -> music(t)).submit(sink, pose, Cosmetics.FULL_BRIGHT);
			case "solar_system" -> solar(mo, pose, sink, t);
			default -> {
				return false;
			}
		}
		return true;
	}

	private static Soft storm(float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 6; i++) { // Blitze zucken um den Koerper, jeder in seinem Takt
			float period = 17 + rnd(i) * 14, life = (t + rnd(i + 5) * 40) % period;
			int seed = (int) ((t + rnd(i + 5) * 40) / period) * 31 + i * 7;
			if (life > 6) {
				continue;
			}
			double a = rnd(seed) * 6.28, b = a + 0.7 + rnd(seed + 1);
			float y0 = -6 + rnd(seed + 2) * 18, y1 = y0 + 5 + rnd(seed + 3) * 10;
			bolt(m, c(a) * 8, y0, s(a) * 8, c(b) * 10.5f, y1, s(b) * 10.5f, 0.2f, seed + (int) (life / 2) * 50, 1 - life / 7f);
		}
		for (int i = 0; i < 16; i++) { // Gewitterwolken kreisen um die Fuesse
			double a = i * Math.PI / 8 + t * 0.022;
			float r = 9.5f + 1.6f * s(i * 2.1 + t * 0.03), sz = 1.9f + 0.9f * rnd(i), lit = Math.max(0, s(t * 0.21 + i * 1.7) * 6 - 5);
			m.ball(c(a) * r, 22 + 0.7f * s(t * 0.06 + i), s(a) * r, sz * 1.25f, sz * 0.7f, sz * 1.25f, 9, 6, false,
					(u, w) -> Cosmetics.alpha(Cosmetics.mix(Cosmetics.mix(0xFF9AA2B8, 0xFF3C4254, w * 1.2f), 0xFFDDE9FF, lit), 0.82f));
		}
		for (int i = 0; i < 14; i++) { // geladene Funken steigen auf
			float life = (t * 0.02f + rnd(i + 30)) % 1f;
			double a = rnd(i + 50) * 6.28 + life * 2;
			float sz = 0.24f * s(life * Math.PI);
			m.ball(c(a) * 9, 20 - life * 26, s(a) * 9, sz, sz * 1.8f, sz, 5, 4, true, flat(0xFFAFCBFF));
		}
		return m;
	}

	private static Soft music(float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		int n = 40;
		for (int i = 0; i < n; i++) { // Equalizer im Kreis
			double a = i * Math.PI * 2 / n, half = 0.055;
			float beat = (float) Math.exp(-(t % 10) * 0.22f), h = 0.7f + 3.4f * Math.abs(s(t * 0.19 + i * 1.7) * s(t * 0.113 + i * 0.61)) + 1.8f * beat * (0.4f + 0.6f * rnd(i));
			float r0 = 10.4f, r1 = 11.5f, y = 23.8f;
			float hue = 0.5f + 0.5f * s(a + t * 0.03);
			int lo = Cosmetics.mix(0xFF5B7CFF, 0xFFFF5FA8, hue), hi = Cosmetics.mix(lo, WHITE, 0.65f);
			float[][] b = {{c(a - half) * r0, 0, s(a - half) * r0}, {c(a + half) * r0, 0, s(a + half) * r0}, {c(a + half) * r1, 0, s(a + half) * r1}, {c(a - half) * r1, 0, s(a - half) * r1}};
			for (int k = 0; k < 4; k++) {
				float[] p = b[k], q = b[(k + 1) % 4];
				m.quad(new float[]{p[0], y, p[2]}, new float[]{q[0], y, q[2]}, new float[]{q[0], y - h, q[2]}, new float[]{p[0], y - h, p[2]}, Cosmetics.alpha(lo, 0.75f), Cosmetics.alpha(lo, 0.75f), hi, hi, true);
			}
			m.quad(new float[]{b[0][0], y - h, b[0][2]}, new float[]{b[1][0], y - h, b[1][2]}, new float[]{b[2][0], y - h, b[2][2]}, new float[]{b[3][0], y - h, b[3][2]}, WHITE, WHITE, WHITE, WHITE, true);
		}
		for (int i = 0; i < 7; i++) { // Noten steigen auf
			float life = (t * 0.011f + i / 7f) % 1f, k = s(life * Math.PI);
			double a = i * 2.4 + life * 2.2;
			float x = c(a) * 10.5f, z = s(a) * 10.5f, y = 19 - life * 26, q = 0.8f * k;
			int cc = i % 3 == 0 ? 0xFFFFFFFF : i % 3 == 1 ? 0xFFFF7DB8 : 0xFF86A6FF;
			float tx = -s(a), tz = c(a), w = 0.25f * s(t * 0.15 + i);
			m.ball(x, y, z, q * 0.85f, q * 0.62f, q * 0.85f, 9, 6, true, flat(cc));
			float sx = x + tx * q * 0.7f, sz = z + tz * q * 0.7f;
			m.tube(new float[]{sx, y, sz, sx + w * 0.4f, y - 3.4f * q, sz}, new float[]{0.17f * q + 0.01f, 0.17f * q + 0.01f}, new int[]{cc, cc}, 5, true);
			if (i % 2 == 0) {
				m.tube(new float[]{sx + w * 0.4f, y - 3.4f * q, sz, sx + tx * 1.1f * q, y - 2.7f * q, sz + tz * 1.1f * q, sx + tx * 1.4f * q, y - 1.7f * q, sz + tz * 1.4f * q}, new float[]{0.3f * q + 0.01f, 0.25f * q + 0.01f, 0.05f}, new int[]{cc, cc, cc}, 5, true);
			} else {
				float ex = sx + tx * 2.6f * q, ez = sz + tz * 2.6f * q;
				m.tube(new float[]{sx + w * 0.4f, y - 3.3f * q, sz, ex, y - 3.7f * q, ez}, new float[]{0.34f * q + 0.01f, 0.34f * q + 0.01f}, new int[]{cc, cc}, 5, true);
				m.tube(new float[]{ex, y - 3.7f * q, ez, ex, y - 0.3f * q, ez}, new float[]{0.17f * q + 0.01f, 0.17f * q + 0.01f}, new int[]{cc, cc}, 5, true);
				m.ball(ex - tx * q * 0.7f, y - 0.3f * q, ez - tz * q * 0.7f, q * 0.85f, q * 0.62f, q * 0.85f, 9, 6, true, flat(cc));
			}
		}
		return m;
	}

	private static void solar(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		float[] rad = {9.5f, 12f, 15f, 18.5f}, size = {0.8f, 1.35f, 2f, 1.7f}, speed = {0.05f, 0.034f, 0.021f, 0.014f};
		pose.pushPose();
		pose.translate(0, 7 * PX, 0);
		pose.mulPose(Axis.ZP.rotationDegrees(14));
		pose.mulPose(Axis.XP.rotationDegrees(-9 + 3 * s(t * 0.02)));
		fixed("orbits", () -> {
			Soft m = new Soft(0);
			for (float r : rad) {
				int n = 56;
				for (int i = 0; i < n; i++) {
					double a = i * Math.PI * 2 / n, b = (i + 1) * Math.PI * 2 / n;
					m.quad(new float[]{c(a) * (r - 0.05f), 0, s(a) * (r - 0.05f)}, new float[]{c(a) * (r + 0.05f), 0, s(a) * (r + 0.05f)}, new float[]{c(b) * (r + 0.05f), 0, s(b) * (r + 0.05f)},
							new float[]{c(b) * (r - 0.05f), 0, s(b) * (r - 0.05f)}, 0x60CFE0FF, 0x60CFE0FF, 0x60CFE0FF, 0x60CFE0FF, true);
				}
			}
			return m;
		}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 4; i++) {
			int k = i;
			double a = t * speed[i] + i * 1.9;
			pose.pushPose();
			pose.translate(c(a) * rad[i] * PX, 0, s(a) * rad[i] * PX);
			pose.mulPose(Axis.ZP.rotationDegrees(-18));
			pose.mulPose(Axis.YP.rotationDegrees(t * 2.4f + i * 70));
			fixed("planet" + i, () -> {
				Soft m = new Soft(0);
				float r = size[k];
				switch (k) {
					case 0 -> m.ball(0, 0, 0, r, r, r, 14, 9, true, (u, w) -> Cosmetics.mix(0xFFE9663A, 0xFF9C3216, Cosmetics.fbm(u * 5, w * 5)));
					case 1 -> earth(m, r);
					case 2 -> { // Saturn mit Ring
						m.ball(0, 0, 0, r, r * 0.92f, r, 20, 14, true, (u, w) -> Cosmetics.mix(0xFFF3DDA8, 0xFFC08F52, 0.5f + 0.5f * s(w * 26)));
						int n = 36;
						for (int j = 0; j < n; j++) {
							double x = j * Math.PI * 2 / n, y = (j + 1) * Math.PI * 2 / n;
							for (int g = 0; g < 2; g++) {
								float in = g == 0 ? 2.6f : 3.35f, out = g == 0 ? 3.25f : 3.9f;
								int cc = g == 0 ? 0xE8EAD3A6 : 0xB8B99C70;
								m.quad(new float[]{c(x) * in, 0, s(x) * in}, new float[]{c(x) * out, 0, s(x) * out}, new float[]{c(y) * out, 0, s(y) * out}, new float[]{c(y) * in, 0, s(y) * in}, cc, cc, cc, cc, true);
							}
						}
					}
					default -> m.ball(0, 0, 0, r, r, r, 18, 12, true, (u, w) -> Cosmetics.mix(Cosmetics.mix(0xFF7FE3FF, 0xFF2F6BE0, w), WHITE, clamp01(s(w * 19 + s(u * 12.56)) * 0.5f)));
				}
				return m;
			}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
			if (i == 1) { // Mond um die Erde
				double q = t * 0.12;
				Soft moon = new Soft(Cosmetics.FULL_BRIGHT);
				moon.ball(c(q) * 2.5f, 0.3f, s(q) * 2.5f, 0.4f, 0.4f, 0.4f, 8, 6, true, flat(0xFFD9DCE4));
				moon.submit(sink, pose);
			}
			pose.popPose();
		}
		mo.mesh("stars", () -> {
			Soft m = new Soft(0);
			for (int i = 0; i < 22; i++) {
				double a = rnd(i) * 6.28 + t * 0.004;
				float r = 8 + rnd(i + 30) * 12, sz = 0.14f + 0.16f * Math.max(0, s(t * 0.09 + i * 2.3));
				m.ball(c(a) * r, -13 + rnd(i + 60) * 26, s(a) * r, sz, sz, sz, 5, 4, true, flat(i % 4 == 0 ? 0xFFFFE9B0 : 0xFFEAF2FF));
			}
			return m;
		}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		pose.popPose();
	}

	/** Erde mit Kontinenten, Eis an den Polen und Wolken. */
	private static void earth(Soft m, float r) {
		m.ball(0, 0, 0, r, r, r, 40, 26, true, (u, w) -> {
			float x = s(w * Math.PI) * c(u * Math.PI * 2), y = -c(w * Math.PI), z = s(w * Math.PI) * s(u * Math.PI * 2);
			float land = Cosmetics.fbm(x * 1.7f + 5.3f + y * 0.6f, z * 1.7f + 8.1f + y * 1.3f), ice = Math.abs(y);
			int col = land > 0.53f ? Cosmetics.mix(0xFF5FC25A, 0xFFC9B26A, clamp01((land - 0.6f) * 7)) : Cosmetics.mix(0xFF2F86E8, 0xFF1B54B8, clamp01((0.53f - land) * 6));
			col = Cosmetics.mix(col, 0xFFF6FBFF, clamp01((ice - 0.84f) * 14));
			float cloud = Cosmetics.fbm(x * 3.1f + 21 + y, z * 3.1f + y * 2.4f);
			return Cosmetics.mix(col, WHITE, clamp01((cloud - 0.58f) * 7) * 0.85f);
		});
	}

	// ---------- Ruecken ----------

	static boolean back(String id, Motion mo, ModelPart root, ModelPart body, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		switch (id) {
			case "balloons" -> mo.mesh(id, () -> balloons(mo, root, body)).submit(sink, pose, light);
			case "teddy" -> teddy(mo, pose, sink, t, light);
			case "duck_ring" -> {
				pose.pushPose();
				pose.translate(0, (9.6f + 0.25f * s(t * 0.09)) * PX, 0);
				pose.mulPose(Axis.ZP.rotationDegrees(lim(mo.headZ * 0.35f, 9) + 1.5f * s(t * 0.07)));
				pose.mulPose(Axis.XP.rotationDegrees(lim(mo.headX * 0.35f, 9)));
				fixed("ring", CosmeticsNova::ring).submit(sink, pose, light);
				pose.popPose();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Fuenf Ballons an echten Schnueren: steigen nach oben, bleiben beim Laufen zurueck und stossen sich leicht ab. */
	private static Soft balloons(Motion mo, ModelPart root, ModelPart body) {
		Soft m = new Soft(0);
		int[] col = {0xF0FF4B5C, 0xF0FFD43B, 0xF03E9BFF, 0xF0F4F6FB, 0xF0B06BFF};
		org.joml.Quaternionf q = Motion.rotation(root, body);
		for (int k = 0; k < 5; k++) {
			int kk = k;
			Cloth rope = mo.cloth("balloon" + k, () -> {
				int n = 7;
				float[] r = new float[n * 3];
				double a = kk * Math.PI * 2 / 5;
				float len = 21 + (kk % 2) * 5.5f + kk * 0.8f;
				for (int i = 0; i < n; i++) {
					float f = i / (float) (n - 1);
					r[i * 3] = c(a) * 5f * f;
					r[i * 3 + 1] = 3 - len * f;
					r[i * 3 + 2] = 3.2f + (3 + s(a) * 4) * f;
				}
				return new Cloth(1, n, r, Cloth.Body.NONE);
			});
			rope.stiff = 0.05f;
			rope.gravity = -0.45f;
			rope.windScale = 1.7f;
			rope.flutter = 1.1f;
			rope.flutterSpeed = 0.3f + 0.06f * k;
			rope.drag = 0.2f;
			rope.update(mo, q, body.x, body.y, body.z);
			int n = 10;
			float[] srf = rope.surface(1, n - 1), p = new float[n * 3], r = new float[n];
			int[] line = new int[n];
			for (int i = 0; i < n; i++) {
				System.arraycopy(srf, i * 12, p, i * 3, 3);
				r[i] = 0.07f;
				line[i] = 0xFFE4E7EE;
			}
			m.tube(p, r, line, 4, false);
			float x = p[n * 3 - 3], y = p[n * 3 - 2], z = p[n * 3 - 1];
			m.ball(x, y - 3.4f, z, 2.85f, 3.5f, 2.85f, 20, 14, false, gloss(col[k], 0.95f));
			m.tube(new float[]{x, y - 0.35f, z, x, y + 0.25f, z}, new float[]{0.1f, 0.42f}, new int[]{col[k] | 0xFF000000, Cosmetics.mix(col[k] | 0xFF000000, 0xFF000000, 0.2f)}, 7, false);
		}
		// Schleife, die alles zusammenhaelt
		m.ball(0, 3, 2.9f, 0.6f, 0.6f, 0.6f, 9, 6, false, flat(0xFFFF4B5C));
		for (int sd = -1; sd <= 1; sd += 2) {
			m.ball(sd * 1.3f, 2.8f, 3f, 1f, 0.65f, 0.35f, 10, 6, false, flat(0xFFFF6B79));
			m.tube(new float[]{0, 3.2f, 3, sd * 0.7f, 4.6f, 3.1f, sd * 1.1f, 6.1f + mo.windY * 0.1f, 3.2f + Math.max(0, mo.windZ * 0.3f)}, new float[]{0.2f, 0.3f, 0.12f}, new int[]{0xFFFF4B5C, 0xFFFF4B5C, 0xFFD93647}, 5, false);
		}
		return m;
	}

	private static void teddy(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int fur = 0xFFB98652, furD = 0xFF9A6A3B, soft = 0xFFEBCFA4;
		float lx = lim(mo.headX * 0.9f, 32), lz = lim(mo.headZ * 0.8f, 26);
		fixed("teddy", () -> {
			Soft m = new Soft(0);
			m.ball(0, 5.6f, 4.3f, 2.9f, 3.2f, 2.3f, 20, 14, false, (u, w) -> Cosmetics.mix(fur, furD, w * 0.8f));
			m.ball(0, 5.9f, 5.7f, 1.8f, 2.1f, 1.1f, 16, 10, false, flat(soft));
			for (int sd = -1; sd <= 1; sd += 2) { // Arme um die Schultern, Traeger
				m.tube(new float[]{sd * 2.2f, 3.6f, 3.6f, sd * 3.7f, 2.2f, 2.6f, sd * 3.6f, 0.4f, 0.6f, sd * 3.3f, 1.5f, -2.2f}, new float[]{0.95f, 0.9f, 0.85f, 0.95f}, new int[]{fur, fur, fur, soft}, 10, false);
				m.ball(sd * 3.25f, 1.9f, -2.4f, 0.95f, 0.95f, 0.75f, 12, 8, false, flat(soft));
			}
			return m;
		}).submit(sink, pose, light);
		for (int sd = -1; sd <= 1; sd += 2) { // Beine baumeln
			pose.pushPose();
			pose.translate(sd * 1.8f * PX, 8 * PX, 4.6f * PX);
			pose.mulPose(Axis.XP.rotationDegrees(-lx * 0.9f + 3 * s(t * 0.08 + sd)));
			pose.mulPose(Axis.ZP.rotationDegrees(-sd * 14 + lz * 0.5f));
			fixed("teddyleg", () -> {
				Soft m = new Soft(0);
				m.tube(new float[]{0, -0.4f, 0, 0, 1.6f, 0.3f, 0, 2.8f, 0.7f}, new float[]{1.05f, 1.1f, 1.05f}, new int[]{fur, fur, furD}, 11, false);
				m.ball(0, 3.1f, 1f, 1.2f, 1.15f, 1.25f, 14, 9, false, flat(fur));
				m.ball(0, 3.1f, 1.95f, 0.75f, 0.75f, 0.42f, 12, 7, false, flat(soft));
				return m;
			}).submit(sink, pose, light);
			pose.popPose();
		}
		pose.pushPose(); // Kopf nickt nach
		pose.translate(0, 2.6f * PX, 4.3f * PX);
		pose.mulPose(Axis.XP.rotationDegrees(-lx * 0.6f));
		pose.mulPose(Axis.ZP.rotationDegrees(lz * 0.6f + 2 * s(t * 0.05)));
		fixed("teddyhead", () -> {
			Soft m = new Soft(0);
			m.ball(0, -2.3f, 0.2f, 2.7f, 2.5f, 2.4f, 20, 14, false, (u, w) -> Cosmetics.mix(0xFFC79660, fur, w * 1.6f));
			m.ball(0, -1.7f, 2.2f, 1.25f, 1f, 0.9f, 14, 9, false, flat(soft));
			m.ball(0, -2.1f, 3f, 0.5f, 0.38f, 0.34f, 9, 6, false, flat(0xFF2A1A12));
			for (int sd = -1; sd <= 1; sd += 2) {
				m.ball(sd * 2f, -4.4f, 0, 1.05f, 1.05f, 0.65f, 13, 9, false, flat(fur));
				m.ball(sd * 2f, -4.35f, 0.45f, 0.62f, 0.62f, 0.32f, 10, 7, false, flat(soft));
				m.ball(sd * 1.1f, -2.8f, 2.25f, 0.34f, 0.38f, 0.24f, 9, 6, false, flat(INK));
				m.ball(sd * 1.1f + 0.1f, -2.95f, 2.46f, 0.11f, 0.11f, 0.08f, 5, 4, true, flat(WHITE));
				m.ball(sd * 0.95f, 0.35f, 1.9f, 0.9f, 0.55f, 0.35f, 10, 6, false, flat(0xFFD93647)); // Fliege
			}
			m.ball(0, 0.35f, 2.1f, 0.4f, 0.4f, 0.35f, 8, 6, false, flat(0xFFFF6B79));
			return m;
		}).submit(sink, pose, light);
		pose.popPose();
	}

	/** Schwimmreifen mit Entenkopf vorn. */
	private static Soft ring() {
		Soft m = new Soft(0);
		int n = 49;
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / (n - 1) - Math.PI / 2;
			p[i * 3] = c(a) * 6.6f;
			p[i * 3 + 2] = s(a) * 5.2f;
			r[i] = 1.9f;
			col[i] = (i + 2) / 4 % 3 == 0 ? 0xFFFFFFFF : DUCK;
		}
		m.tube(p, r, col, 14, false);
		m.ball(0, -3.5f, -6.4f, 2.3f, 2.2f, 2.2f, 20, 14, false, gloss(DUCK, 0.9f));
		m.tube(new float[]{0, -0.6f, -5.8f, 0, -2.6f, -6.2f}, new float[]{1.5f, 1.4f}, new int[]{DUCK, DUCK}, 12, false);
		m.ball(0, -3.1f, -8.7f, 1.35f, 0.42f, 1.15f, 14, 7, false, gloss(BEAK, 0.4f));
		m.ball(0, -2.7f, -8.4f, 1f, 0.32f, 0.9f, 12, 6, false, flat(0xFFE56E16));
		for (int k = -1; k <= 1; k += 2) {
			m.ball(k * 1.2f, -4.1f, -8.1f, 0.42f, 0.54f, 0.32f, 10, 7, false, flat(INK));
			m.ball(k * 1.2f - 0.1f, -4.3f, -8.38f, 0.15f, 0.15f, 0.1f, 6, 4, true, flat(WHITE));
		}
		m.tube(new float[]{0, -0.4f, 5.6f, 0, -2f, 7.2f, 0, -3.1f, 7.8f}, new float[]{1.4f, 0.9f, 0.1f}, new int[]{DUCK, DUCK, DUCK_D}, 10, false);
		return m;
	}

	// ---------- Haustiere (stehen bei y = 0, schauen nach -z) ----------

	static boolean pet(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		float move = clamp01(Math.abs(mo.windZ) * 0.35f + Math.abs(mo.windX) * 0.3f);
		switch (id) {
			case "duckling" -> duckling(pose, sink, t, light, move);
			case "corgi" -> corgi(pose, sink, t, light, move);
			case "balloon_pet" -> balloonDog(mo, pose, sink, t, light, move);
			case "planet_pet" -> planet(pose, sink, t);
			case "drone_pet" -> drone(mo, pose, sink, t, light);
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void duckling(PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		float step = Cosmetics.petStep(t), flap = (t % 120) < 20 || move > 0.8f ? Math.abs(s(t * 1.1)) : 0.04f;
		Soft m = new Soft(light);
		for (int k = -1; k <= 1; k += 2) { // Fuesse patschen
			float lift = Math.max(0, s(step + (k > 0 ? Math.PI : 0))) * move, z = c(step + (k > 0 ? Math.PI : 0)) * 0.7f * move;
			m.tube(new float[]{k * 0.8f, -1.3f, 0.2f, k * 0.8f, -0.2f - lift, z}, new float[]{0.24f, 0.2f}, new int[]{BEAK, BEAK}, 6, false);
			m.ball(k * 0.8f, -0.14f - lift, z - 0.5f, 0.68f, 0.16f, 0.9f, 10, 5, false, flat(BEAK));
		}
		m.ball(0, -2.4f, 0.5f, 1.95f, 1.7f, 2.2f, 18, 12, false, (u, w) -> Cosmetics.mix(0xFFFFE680, 0xFFF7C93C, w));
		m.tube(new float[]{0, -2.9f, 2.2f, 0, -3.6f, 3.1f}, new float[]{0.7f, 0.1f}, new int[]{0xFFFFE070, DUCK_D}, 8, false);
		float ny = -5 + 0.12f * s(t * 0.14), nz = -0.9f + 0.25f * s(step * 2) * move, turn = 0.35f * s(t * 0.05);
		m.ball(turn * 0.4f, ny, nz, 1.55f, 1.5f, 1.5f, 18, 12, false, (u, w) -> Cosmetics.mix(0xFFFFEA92, 0xFFFFD84F, w));
		float open = (t % 90) < 12 ? 0.28f * Math.abs(s(t * 1.2)) : 0; // piept
		m.ball(turn, ny + 0.15f - open * 0.4f, nz - 1.65f, 0.72f, 0.22f, 0.75f, 10, 6, false, flat(BEAK));
		m.ball(turn, ny + 0.36f + open, nz - 1.5f, 0.55f, 0.17f, 0.58f, 10, 5, false, flat(0xFFE56E16));
		boolean blink = t % 80 < 3;
		for (int k = -1; k <= 1; k += 2) {
			m.ball(turn * 0.8f + k * 0.85f, ny - 0.3f, nz - 1.18f, 0.27f, blink ? 0.05f : 0.34f, 0.2f, 8, 6, false, flat(INK));
			if (!blink) {
				m.ball(turn * 0.8f + k * 0.85f - 0.08f, ny - 0.42f, nz - 1.36f, 0.1f, 0.1f, 0.07f, 5, 4, true, flat(WHITE));
			}
			m.tube(new float[]{k * 1.6f, -3.1f, 0.1f, k * (1.95f + flap), -2.5f - flap * 1.3f, 0.9f, k * (2.05f + flap * 1.7f), -2.1f - flap * 2, 1.9f}, new float[]{0.35f, 0.75f, 0.12f}, new int[]{0xFFFFE070, 0xFFF9CF45, DUCK_D}, 8, false);
		}
		for (int k = -1; k <= 1; k++) { // Flaum
			m.tube(new float[]{0, ny - 1.35f, nz, k * 0.35f, ny - 2.1f, nz + 0.35f + 0.1f * s(t * 0.2)}, new float[]{0.16f, 0.02f}, new int[]{0xFFFFE680, 0xFFFFE680}, 5, false);
		}
		m.submit(sink, pose);
	}

	private static void corgi(PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		int o = 0xFFE09347, oD = 0xFFC57A32, wh = 0xFFFFFAF2;
		float g = Cosmetics.petStep(t), amp = 0.15f + 0.85f * move, bob = 0.25f * Math.abs(s(g)) * move;
		Soft m = new Soft(light);
		for (int k = 0; k < 4; k++) { // kurze Beine
			int sd = k % 2 == 0 ? -1 : 1;
			float z = k < 2 ? -1.6f : 2.3f, sw = s(g + (k == 0 || k == 3 ? 0 : Math.PI)) * amp * (move > 0.05f ? 1 : 0);
			m.tube(new float[]{sd * 1f, -2.1f - bob, z, sd * 1f, -1, z - sw * 0.5f, sd * 1f, -0.35f - Math.max(0, sw) * 0.4f, z - sw * 1.1f}, new float[]{0.72f, 0.56f, 0.5f}, new int[]{k < 2 ? wh : o, wh, wh}, 9, false);
			m.ball(sd * 1f, -0.3f - Math.max(0, sw) * 0.4f, z - sw * 1.1f - 0.15f, 0.55f, 0.32f, 0.66f, 9, 6, false, flat(wh));
		}
		m.tube(new float[]{0, -2.9f - bob, -2.4f, 0, -3f - bob, -0.6f, 0, -2.95f - bob, 1.6f, 0, -2.9f - bob, 3.2f}, new float[]{1.35f, 1.6f, 1.6f, 1.15f}, new int[]{wh, o, o, oD}, 14, false);
		m.ball(0, -2.9f - bob, 3f, 1.35f, 1.4f, 1.1f, 14, 10, false, (u, w) -> w > 0.55f ? wh : o);
		m.ball(0, -2.5f - bob, -2.1f, 1.45f, 1.5f, 1.3f, 14, 10, false, flat(wh));
		float wag = 0.7f * s(t * 0.9);
		m.ball(wag * 0.8f, -3.7f - bob, 4f, 0.62f, 0.62f, 0.62f, 9, 7, false, flat(wh)); // Stummelschwanz wedelt
		float tilt = 0.35f * s(t * 0.045), hy = -5.3f - bob - 0.1f * s(t * 0.12), hz = -3;
		m.tube(new float[]{0, -3.4f - bob, -2.2f, 0, hy + 0.6f, hz + 0.4f}, new float[]{1.2f, 1.2f}, new int[]{wh, o}, 12, false);
		m.ball(0, hy, hz, 1.75f, 1.55f, 1.6f, 18, 12, false, (u, w) -> Math.abs(u - 0.75f) < 0.055f || w > 0.62f && Math.abs(u - 0.75f) < 0.2f ? wh : o);
		m.ball(0, hy + 0.5f, hz - 1.6f, 0.82f, 0.66f, 1f, 12, 9, false, flat(wh));
		m.ball(0, hy + 0.22f, hz - 2.5f, 0.38f, 0.3f, 0.26f, 9, 6, false, flat(INK));
		float pant = 0.25f + 0.2f * s(t * 0.8);
		m.ball(0, hy + 1.1f + pant * 0.5f, hz - 2f, 0.34f, 0.35f + pant * 0.5f, 0.16f, 9, 6, false, flat(0xFFFF7D8C)); // Zunge
		boolean blink = t % 95 < 3;
		for (int k = -1; k <= 1; k += 2) {
			m.ball(k * 0.82f, hy - 0.15f, hz - 1.4f, 0.27f, blink ? 0.05f : 0.33f, 0.18f, 8, 6, false, flat(INK));
			if (!blink) {
				m.ball(k * 0.82f - 0.07f, hy - 0.27f, hz - 1.56f, 0.09f, 0.09f, 0.06f, 5, 4, true, flat(WHITE));
			}
			float flick = (t + k * 13) % 70 < 6 ? 0.35f : 0;
			m.tube(new float[]{k * 1.05f, hy - 1f, hz + 0.2f, k * (1.45f + flick * 0.5f) + tilt * 0.2f, hy - 2.2f + flick, hz + 0.25f, k * (1.65f + flick) + tilt * 0.3f, hy - 3.2f + flick, hz + 0.3f}, new float[]{0.72f, 0.58f, 0.08f}, new int[]{o, o, oD}, 9, false);
			m.tube(new float[]{k * 1.1f, hy - 1.2f, hz - 0.25f, k * (1.5f + flick * 0.5f) + tilt * 0.2f, hy - 2.4f + flick, hz - 0.15f}, new float[]{0.42f, 0.1f}, new int[]{0xFFF6C3B4, 0xFFF6C3B4}, 7, false);
		}
		// Halstuch
		m.ball(0, -3.9f - bob, -2.5f, 1.5f, 0.36f, 1.3f, 16, 6, false, flat(0xFF3E6BE8));
		m.tri(new float[]{-1.1f, -3.8f - bob, -3.6f}, new float[]{1.1f, -3.8f - bob, -3.6f}, new float[]{0.2f * s(t * 0.3), -2.2f - bob, -3.85f}, 0xFF3E6BE8, false);
		m.submit(sink, pose);
	}

	private static void balloonDog(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		int col = 0xF0FF5E9C;
		float g = t * 0.62f, sq = 0.03f * s(t * 0.15);
		Soft m = new Soft(light);
		float[][] part = { // x, y, z, rx, ry, rz
				{0, -3.6f, 0.3f, 0.95f, 0.95f + sq, 2f}, {0, -5.4f, -2f, 0.8f, 1.25f, 0.8f}, {0, -6.8f, -3.3f, 0.75f, 0.75f, 1.35f},
				{-0.75f, -7.7f, -1.9f, 0.6f, 1.15f, 0.6f}, {0.75f, -7.7f, -1.9f, 0.6f, 1.15f, 0.6f}, {0.3f * s(t * 0.5), -5.2f, 2.7f, 0.5f, 1.5f, 0.5f}};
		for (float[] p : part) {
			m.ball(p[0], p[1], p[2], p[3], p[4], p[5], 16, 11, false, gloss(col, 0.95f));
		}
		for (int k = 0; k < 4; k++) {
			int sd = k % 2 == 0 ? -1 : 1;
			float sw = s(g + (k == 0 || k == 3 ? 0 : Math.PI)) * move * 0.7f, z = k < 2 ? -1.6f : 1.9f;
			m.ball(sd * 0.72f, -1.7f - Math.max(0, sw) * 0.4f, z - sw * 0.6f, 0.68f, 1.65f, 0.68f, 14, 10, false, gloss(col, 0.9f));
		}
		m.ball(0, -6.85f, -4.75f, 0.24f, 0.24f, 0.26f, 8, 6, false, flat(0xFFD93A78)); // Knoten als Nase
		m.ball(0.3f * s(t * 0.5) * 1.3f, -6.85f, 2.75f, 0.16f, 0.3f, 0.16f, 7, 5, false, flat(0xFFD93A78));
		m.submit(sink, pose);
	}

	private static void planet(PoseStack pose, Cosmetics.Sink sink, float t) {
		pose.pushPose();
		pose.translate(0, -3.4f * PX, 0);
		Soft air = fixed("air", () -> {
			Soft m = new Soft(0);
			m.ball(0, 0, 0, 3.55f, 3.55f, 3.55f, 22, 14, true, flat(0x286FC0FF));
			m.ball(0, 0, 0, 3.95f, 3.95f, 3.95f, 22, 14, true, flat(0x146FC0FF));
			return m;
		});
		pose.pushPose();
		pose.mulPose(Axis.ZP.rotationDegrees(20));
		pose.mulPose(Axis.YP.rotationDegrees(t * 1.6f));
		fixed("petearth", () -> {
			Soft m = new Soft(0);
			earth(m, 3.2f);
			return m;
		}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		pose.popPose();
		// Gesicht bleibt vorn
		Soft f = new Soft(Cosmetics.FULL_BRIGHT);
		boolean blink = t % 100 < 4;
		for (int k = -1; k <= 1; k += 2) {
			f.ball(k * 1.05f, -0.35f, -2.98f, 0.38f, blink ? 0.06f : 0.5f, 0.26f, 9, 7, true, flat(INK));
			if (!blink) {
				f.ball(k * 1.05f - 0.1f, -0.55f, -3.2f, 0.14f, 0.14f, 0.09f, 6, 4, true, flat(WHITE));
			}
			f.ball(k * 1.75f, 0.45f, -2.66f, 0.4f, 0.22f, 0.16f, 8, 5, true, flat(0xD0FF9EB0));
		}
		f.tube(new float[]{-0.5f, 0.35f, -3.2f, -0.2f, 0.68f, -3.24f, 0.2f, 0.68f, -3.24f, 0.5f, 0.35f, -3.2f}, new float[]{0.08f, 0.1f, 0.1f, 0.08f}, new int[]{INK, INK, INK, INK}, 5, true);
		double a = t * 0.07; // Mond und kleiner Satellit
		f.ball(c(a) * 5.4f, s(a) * 1.4f, s(a) * 5.4f, 0.85f, 0.85f, 0.85f, 12, 8, true, (u, w) -> Cosmetics.mix(0xFFE8EAF0, 0xFFA9AEBC, Cosmetics.fbm(u * 6, w * 6)));
		double b = -t * 0.11 + 2;
		float sx = c(b) * 4.7f, sy = -1.8f * s(b), sz = s(b) * 4.7f;
		f.ball(sx, sy, sz, 0.3f, 0.3f, 0.3f, 6, 5, true, flat(0xFFF2D27A));
		for (int k = -1; k <= 1; k += 2) {
			f.quad(new float[]{sx + k * 0.35f, sy - 0.25f, sz}, new float[]{sx + k * 1.35f, sy - 0.25f, sz}, new float[]{sx + k * 1.35f, sy + 0.25f, sz}, new float[]{sx + k * 0.35f, sy + 0.25f, sz}, 0xFF4D7DFF, 0xFF4D7DFF, 0xFF2F55C8, 0xFF2F55C8, true);
		}
		f.submit(sink, pose);
		air.submit(sink, pose, Cosmetics.FULL_BRIGHT);
		pose.popPose();
	}

	private static void drone(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		pose.pushPose();
		pose.translate(0, (-3.4f + 0.3f * s(t * 0.13)) * PX, 0);
		pose.mulPose(Axis.XP.rotationDegrees(lim(mo.windZ * 4, 18)));
		pose.mulPose(Axis.ZP.rotationDegrees(3 * s(t * 0.1)));
		fixed("drone", () -> {
			Soft m = new Soft(0);
			m.ball(0, 0, 0, 1.9f, 1.15f, 2.2f, 20, 12, false, gloss(0xFFF1F3F8, 0.6f));
			m.ball(0, 0.35f, 0, 1.75f, 0.95f, 2.05f, 18, 10, false, flat(0xFF2A2D38));
			m.ball(0, 0.1f, -1.75f, 0.95f, 0.8f, 0.75f, 14, 9, false, flat(0xFF14161D));
			for (int k = 0; k < 4; k++) {
				float x = k % 2 == 0 ? -3.4f : 3.4f, z = k < 2 ? -3f : 3f;
				m.tube(new float[]{x * 0.35f, -0.2f, z * 0.35f, x, -0.6f, z}, new float[]{0.42f, 0.3f}, new int[]{0xFFD5DAE5, 0xFF9AA2B4}, 7, false);
				m.tube(new float[]{x, -0.2f, z, x, -1.3f, z}, new float[]{0.42f, 0.36f}, new int[]{0xFF2A2D38, 0xFF2A2D38}, 8, false);
			}
			return m;
		}).submit(sink, pose, light);
		Soft f = new Soft(Cosmetics.FULL_BRIGHT);
		for (int k = 0; k < 4; k++) { // Rotoren verwischen
			float x = k % 2 == 0 ? -3.4f : 3.4f, z = k < 2 ? -3f : 3f;
			double spin = t * (k % 3 == 0 ? 1.9 : -1.9);
			int n = 20;
			for (int i = 0; i < n; i++) {
				double a = i * Math.PI * 2 / n, b = (i + 1) * Math.PI * 2 / n;
				float q = 0.12f + 0.3f * (float) Math.pow(Math.abs(c(a - spin)), 6);
				int cc = Cosmetics.alpha(0xFFE6EDFF, q);
				f.quad(new float[]{x, -1.35f, z}, new float[]{x + c(a) * 2.1f, -1.35f, z + s(a) * 2.1f}, new float[]{x + c(b) * 2.1f, -1.35f, z + s(b) * 2.1f}, new float[]{x, -1.35f, z}, cc & 0x50FFFFFF, cc, cc, cc & 0x50FFFFFF, true);
			}
			boolean on = (t + k * 6) % 24 < 12;
			f.ball(x, 0.05f, z, 0.24f, 0.24f, 0.24f, 7, 5, true, flat(k < 2 ? on ? 0xFF5CFF8A : 0xFF1F7A3C : on ? 0xFFFF4B5C : 0xFF8A1F2C));
		}
		// Auge schaut sich um und blinzelt
		float look = 0.3f * s(t * 0.05), lid = t % 110 < 4 ? 0.1f : 1;
		f.ball(look, 0.1f, -2.35f, 0.5f, 0.5f * lid, 0.26f, 12, 8, true, flat(0xFF6FE0FF));
		f.ball(look, 0.1f, -2.52f, 0.22f, 0.22f * lid, 0.14f, 8, 6, true, flat(WHITE));
		f.submit(sink, pose);
		pose.popPose();
	}
}
