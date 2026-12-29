package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Angel Set (weiss und Gold) und Dark Angel Set (schwarz und Glut): je sechs Fluegel, Umhang, Heiligenschein, Schuhe,
 * Federn und ein Begleiter. Einheit: Pixel, y zeigt nach unten, vorn ist -z.
 */
final class CosmeticsAngel {
	private static final float PX = 1f / 16f;
	private static final int WHITE = 0xFFFFFFFF, IVORY = 0xFFF7F1E4, GOLD = 0xFFF2C14E, LIGHT = 0xFFFFEDB0, BRONZE = 0xFFB07A22;
	private static final int COAL = 0xFF121015, ASH = 0xFF2B2430, BLOOD = 0xFF8E0F1F, EMBER = 0xFFFF3B2F, SPARK = 0xFFFFA45C;

	private CosmeticsAngel() {}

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

	private static Soft fixed(String key, Supplier<Soft> build) {
		return FIXED.computeIfAbsent(Cosmetics.blocky ? key + "#b" : key, k -> build.get());
	}

	// ---------- Fluegel ----------

	/** Drei Paare: Anfang und Verlauf des Knochens (Grad), Laenge, Richtung der Federn von/bis, Federlaenge von/bis, Anzahl, Tiefe. */
	private static final float[][] TIERS = {
			{-52, 74, 14.5f, 114, 76, 9.5f, 17.5f, 11, 0},
			{-86, 34, 10f, 78, 132, 4.5f, 10.5f, 8, 0.55f},
			{22, 34, 8.5f, 128, 62, 5.5f, 10.5f, 8, 0.75f}};

	static boolean wings(String id, Motion mo, WingPhysics.State st, PoseStack pose, Cosmetics.Sink sink, float t, boolean hasCape, int light) {
		boolean dark = id.equals("fallen_wings");
		if (!dark && !id.equals("seraph_wings")) {
			return false;
		}
		float spread = st.fan();
		for (int side = -1; side <= 1; side += 2) {
			float open = st.back() - side * st.turn;
			pose.pushPose();
			pose.translate(side * st.hinge(hasCape) * PX, 3.2f * PX, (st.depth(hasCape) + 0.3f) * PX);
			pose.mulPose(Axis.YP.rotationDegrees(-side * open));
			pose.mulPose(Axis.ZP.rotationDegrees(-side * (st.up() + 14)));
			pose.scale(side, 1, 1);
			mo.mesh(id, () -> wing(st, spread, t, dark)).submit(sink, pose, light);
			pose.popPose();
		}
		return true;
	}

	private static float[] bone(float[] k, float f, float spread, float lag, float turn) {
		double a = Math.toRadians(k[0] - 10 * spread + k[1] * f + turn);
		float r = k[2] * f;
		return new float[]{0.6f + r * c(a * 0.86), r * s(a * 0.95) - 0.15f * k[2] * s(f * Math.PI), k[8] + lag * f * f};
	}

	private static Soft wing(WingPhysics.State st, float spread, float t, boolean dark) {
		Soft m = new Soft(0);
		for (int w = 2; w >= 0; w--) {
			float[] k = TIERS[w];
			// die kleinen Paare schlagen dem grossen etwas nach
			float ph = st.phase - 0.45f - w * 0.55f, lag = (4.2f - w) * st.amp * c(ph) + st.liftV * 0.7f, turn = w == 0 ? 0 : (w == 1 ? -1 : 1) * (6 * spread - 5) + 4 * s(ph) * st.amp;
			int layers = w == 0 ? 3 : 2;
			for (int l = 0; l < layers; l++) {
				int n = (int) k[7] - l;
				for (int i = 0; i < n; i++) {
					float f = (i + 0.5f) / n;
					float[] b = bone(k, 0.1f + 0.9f * f, spread, lag, turn);
					double a = Math.toRadians(k[3] - (k[4] + 12 * spread) * Math.pow(f, 1.2) + l * 5 + turn + 5 * s(ph - f * 1.6) * st.amp);
					float len = (k[5] + (k[6] - k[5]) * f) * (l == 0 ? 1 : l == 1 ? 0.6f : 0.32f) * (f > 0.9f ? 0.9f : 1), wide = (l == 0 ? 1.3f : l == 1 ? 1.2f : 1) * (w == 0 ? 1 : 0.82f);
					int seed = w * 97 + l * 31 + i;
					if (dark) {
						len *= 0.82f + 0.26f * rnd(seed); // zerzaust
					}
					feather(m, b[0], b[1], b[2] + 0.36f - l * 0.3f + 0.015f * i, c(a), s(a), len, wide, lag * 0.5f * (0.4f + f), dark, l, seed, t);
				}
			}
			int n = Cosmetics.blocky ? 5 : 8;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			for (int i = 0; i < n; i++) {
				float f = i / (float) (n - 1);
				System.arraycopy(bone(k, f, spread, lag, turn), 0, p, i * 3, 3);
				p[i * 3 + 2] -= 0.25f;
				r[i] = (0.85f - 0.5f * f) * (w == 0 ? 1 : 0.72f);
				col[i] = dark ? Cosmetics.mix(0xFF08070A, ASH, f) : Cosmetics.mix(GOLD, LIGHT, 0.5f + 0.5f * s(f * 5 - t * 0.07));
			}
			m.tube(p, r, col, 7, false);
		}
		// Glut faellt, bzw. Lichtstaub steigt
		for (int i = 0; i < 7; i++) {
			float life = (t * 0.014f + rnd(i)) % 1f, sz = 0.26f * s(life * Math.PI), y = dark ? 2 + life * 14 : 9 - life * 17;
			m.ball(4 + rnd(i + 20) * 14 + s(t * 0.05 + i), y, 0.6f + rnd(i + 40), sz, sz, sz, 5, 4, true, dark ? (u, v) -> Cosmetics.mix(SPARK, EMBER, life) : (u, v) -> LIGHT);
		}
		return m;
	}

	/** Feder mit Kiel und leichtem Bogen; hell: goldene Spitze, dunkel: gluehender Rand. */
	private static void feather(Soft m, float x, float y, float z, float dx, float dy, float len, float wide, float lag, boolean dark, int layer, int seed, float t) {
		float[] at = {0, 0.3f, 0.62f, 0.86f, 1}, w = Cosmetics.blocky ? new float[]{0.62f, 1, 1, 0.62f, 0.62f} : new float[]{0.45f, 1, 0.96f, 0.68f, 0};
		float qx = -dy, qy = dx, glow = 0.5f + 0.5f * s(t * 0.06 + seed * 1.7), bend = len * 0.07f;
		int root, tip, edge;
		if (dark) {
			root = COAL;
			tip = Cosmetics.mix(ASH, BLOOD, layer == 0 ? 0.35f + 0.45f * glow : 0.12f);
			edge = layer == 0 ? Cosmetics.mix(BLOOD, EMBER, 0.35f + 0.65f * glow) : ASH;
		} else {
			root = layer == 0 ? 0xFFF1F4FB : WHITE;
			tip = layer == 0 ? Cosmetics.mix(LIGHT, GOLD, 0.25f + 0.35f * glow) : WHITE;
			edge = layer == 0 ? Cosmetics.mix(GOLD, LIGHT, glow) : 0xFFFBFAF6;
		}
		for (int k = 0; k < 4; k++) {
			float[] a = spine(x, y, z, dx, dy, qx, qy, len, lag, bend, at[k], w[k]), b = spine(x, y, z, dx, dy, qx, qy, len, lag, bend, at[k + 1], w[k + 1]);
			float f0 = at[k] * at[k], f1 = at[k + 1] * at[k + 1];
			int c0 = Cosmetics.mix(root, tip, f0), c1 = Cosmetics.mix(root, tip, f1), e0 = Cosmetics.mix(root, edge, f0), e1 = Cosmetics.mix(root, edge, f1);
			boolean lit = dark && layer == 0 && k == 3;
			for (int sd = -1; sd <= 1; sd += 2) {
				float one = sd < 0 ? 0.7f : 1, p = wide * w[k] * sd * one, q = Cosmetics.blocky ? p : wide * w[k + 1] * sd * one;
				m.quad(a, new float[]{a[0] + qx * p, a[1] + qy * p, a[2] + 0.17f * w[k]}, new float[]{b[0] + qx * q, b[1] + qy * q, b[2] + 0.17f * w[k + 1]}, b, c0, e0, e1, c1, lit);
			}
		}
	}

	private static float[] spine(float x, float y, float z, float dx, float dy, float qx, float qy, float len, float lag, float bend, float f, float w) {
		float o = bend * f * f;
		return new float[]{x + dx * len * f + qx * o, y + dy * len * f + qy * o, z + lag * f * f - 0.17f * w};
	}

	// ---------- Umhaenge ----------

	static final int GX = 16, GY = 28;

	static boolean isCape(String id) {
		return id.equals("heaven_cape") || id.equals("fallen_cape");
	}

	static Soft cape(String id, float[] srf, float t) {
		boolean dark = id.equals("fallen_cape");
		Soft m = new Soft(0);
		int w = GX + 1;
		int[] col = new int[w * (GY + 1)];
		boolean[] glow = new boolean[col.length];
		for (int j = 0; j <= GY; j++) {
			for (int i = 0; i < w; i++) {
				int k = j * w + i;
				float u = i / (float) GX, v = j / (float) GY, nx = srf[k * 6 + 3], ny = srf[k * 6 + 4], sheen = clamp01(Math.abs(nx) * 1.6f + ny * 0.2f);
				if (dark) {
					int cc = Cosmetics.mix(0xFF0B090D, 0xFF241A26, 0.35f + 0.65f * sheen);
					// unten glimmt der Stoff wie Kohle
					float heat = Cosmetics.fbm(u * 5 + 3, v * 7 - t * 0.012f), low = clamp01((v - 0.6f) * 2.5f), e = clamp01((heat - 0.62f + low * 0.3f) * 5) * low;
					cc = Cosmetics.mix(cc, Cosmetics.mix(BLOOD, SPARK, clamp01(e * 1.3f - 0.4f)), e);
					glow[k] = e > 0.45f;
					col[k] = cc;
				} else {
					int cc = Cosmetics.mix(0xFFE4E1E6, WHITE, 0.4f + 0.6f * clamp01(ny * -0.5f + 0.6f + nx * 0.5f));
					cc = Cosmetics.mix(cc, 0xFFFFF1CC, 0.35f * sheen);
					// Wolkenmeer im Morgenlicht
					float puff = Cosmetics.fbm(u * 4 + t * 0.004f, v * 5), sky = clamp01((v - 0.62f) * 4);
					int cloud = Cosmetics.mix(0xFFFBE0B4, 0xFFFFFBF2, clamp01((puff - 0.22f) * 3));
					col[k] = Cosmetics.mix(cc, Cosmetics.mix(cloud, 0xFFBFD6F4, clamp01((v - 0.8f) * 3) * clamp01(1.6f - puff * 2.4f)), sky);
				}
			}
		}
		float th = 0.27f;
		int in = dark ? 0xFF4A0A14 : 0xFFE3C98A;
		for (int j = 0; j < GY; j++) {
			for (int i = 0; i < GX; i++) {
				int k = j * w + i, d = k + w;
				m.at(srf, k, th, false, col[k], glow[k]).at(srf, d, th, false, col[d], glow[d]).at(srf, d + 1, th, false, col[d + 1], glow[d + 1]).at(srf, k + 1, th, false, col[k + 1], glow[k + 1]);
				m.at(srf, k, -th, true, in, false).at(srf, k + 1, -th, true, in, false).at(srf, d + 1, -th, true, in, false).at(srf, d, -th, true, in, false);
			}
		}
		CosmeticsGlass.borders(m, srf, GX, GY, th, dark ? 0xFF6B1420 : GOLD, false);
		if (dark) {
			moon(m, srf, t);
		} else {
			sun(m, srf, t);
		}
		return m;
	}

	private static void line(Soft m, float[] srf, float x0, float y0, float x1, float y1, float half, int col) {
		CosmeticsXmas.line(m, srf, GX, GY, x0, y0, x1, y1, half, col);
	}

	/** Goldene Sonne mit Strahlen, darunter ein Fluegelpaar. */
	private static void sun(Soft m, float[] srf, float t) {
		int gold = Cosmetics.mix(0xFFD99A2B, GOLD, 0.5f + 0.5f * s(t * 0.05));
		for (int i = 0; i < 16; i++) {
			double a = i * Math.PI / 8;
			float from = 1.75f, to = i % 2 == 0 ? 3.3f : 2.5f;
			line(m, srf, c(a) * from, -2 + s(a) * from, c(a) * to, -2 + s(a) * to, 0.13f, i % 2 == 0 ? gold : BRONZE);
			line(m, srf, c(a) * 1.35f, -2 + s(a) * 1.35f, c(a + Math.PI / 8) * 1.35f, -2 + s(a + Math.PI / 8) * 1.35f, 0.16f, gold);
		}
		for (int sd = -1; sd <= 1; sd += 2) {
			for (int k = 0; k < 4; k++) {
				float y = 0.4f + k * 0.72f, len = 3.6f - k * 0.7f;
				line(m, srf, sd * 0.35f, y + 0.9f, sd * len * 0.55f, y + 0.55f, 0.14f, gold);
				line(m, srf, sd * len * 0.55f, y + 0.55f, sd * len, y - 0.55f, 0.11f, gold);
			}
		}
	}

	/** Blutmond mit zerbrochenem Ring. */
	private static void moon(Soft m, float[] srf, float t) {
		float beat = 0.5f + 0.5f * s(t * 0.045);
		for (int q = -9; q <= 9; q++) { // Scheibe aus Zeilen
			float y = q * 0.24f, half = (float) Math.sqrt(Math.max(0, 2.25f * 2.25f - y * y));
			for (int k = 0; k < 6; k++) {
				float x0 = -half + half * k / 3f, x1 = x0 + half / 3f, mid = (x0 + x1) / 2;
				float spot = Cosmetics.noise(mid * 0.9f + 7, y * 0.9f + 3), rim = clamp01((mid * mid + y * y) / 5);
				line(m, srf, x0, -2.4f + y, x1, -2.4f + y, 0.125f, Cosmetics.mix(Cosmetics.mix(0xFFFF5A48, 0xFFB01626, spot), 0xFF6E0A18, rim * (0.75f - 0.25f * beat)));
			}
		}
		for (int i = 0; i < 20; i++) {
			if (i % 7 == 3) {
				continue; // hier ist er gebrochen
			}
			double a = i * Math.PI / 10 + 0.2, b = a + Math.PI / 10 * 0.86;
			line(m, srf, c(a) * 3.1f, -2.4f + s(a) * 3.1f, c(b) * 3.1f, -2.4f + s(b) * 3.1f, 0.12f, Cosmetics.mix(BLOOD, EMBER, 0.4f + 0.6f * beat));
		}
		for (int i = -1; i <= 1; i++) { // drei fallende Federn
			float x = i * 1.9f, y = 2.2f + (i == 0 ? 1.1f : 0);
			line(m, srf, x - 0.35f, y, x + 0.35f, y + 2, 0.24f, 0xFF3A2A3C);
			line(m, srf, x + 0.35f, y + 2, x + 0.5f, y + 2.7f, 0.09f, EMBER);
		}
	}

	// ---------- Heiligenschein (Kopf: y -8..0) ----------

	static boolean headband(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		boolean dark = id.equals("broken_halo");
		if (!dark && !id.equals("seraph_halo")) {
			return false;
		}
		pose.pushPose();
		pose.translate(0, (-11.9f + 0.35f * s(t * 0.08)) * PX, 0.6f * PX);
		pose.mulPose(Axis.XP.rotationDegrees(12 + mo.headX * 0.35f));
		pose.mulPose(Axis.ZP.rotationDegrees((dark ? 13 : 0) + mo.headZ * 0.35f));
		pose.mulPose(Axis.YP.rotationDegrees(dark ? 10 * s(t * 0.02) : t * 0.9f % 360));
		if (dark) {
			mo.mesh(id, () -> broken(t)).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		} else {
			mo.mesh(id, () -> halo(t)).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		}
		pose.popPose();
		return true;
	}

	private static void arc(Soft m, double from, double to, float rad, float thick, float y, int n, boolean glow, java.util.function.IntUnaryOperator col) {
		float[] p = new float[(n + 1) * 3], r = new float[n + 1];
		int[] cc = new int[n + 1];
		for (int i = 0; i <= n; i++) {
			double a = from + (to - from) * i / n;
			p[i * 3] = c(a) * rad;
			p[i * 3 + 1] = y;
			p[i * 3 + 2] = s(a) * rad;
			r[i] = thick;
			cc[i] = col.applyAsInt(i);
		}
		m.tube(p, r, cc, 7, glow);
	}

	private static Soft halo(float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		int n = Cosmetics.blocky ? 16 : 40;
		arc(m, 0, Math.PI * 2, 4.4f, 0.42f, 0, n, true, i -> Cosmetics.mix(GOLD, 0xFFFFF8DC, 0.5f + 0.5f * s(i * Math.PI * 6 / n - t * 0.1)));
		arc(m, 0, Math.PI * 2, 3.35f, 0.15f, 0, n, true, i -> LIGHT);
		if (!Cosmetics.blocky) {
			arc(m, 0, Math.PI * 2, 4.4f, 0.85f, 0, n, true, i -> Cosmetics.alpha(GOLD, 0.16f));
		}
		for (int i = 0; i < 12; i++) { // Strahlen aussen, jeder zweite laenger
			double a = i * Math.PI / 6;
			float len = (i % 2 == 0 ? 2.3f : 1.3f) * (0.9f + 0.12f * s(t * 0.12 + i)), half = 0.34f, r0 = 5.1f;
			float dx = c(a), dz = s(a), qx = -dz * half, qz = dx * half, mr = r0 + len * 0.3f;
			float[] in = {dx * r0, 0, dz * r0}, out = {dx * (r0 + len), 0, dz * (r0 + len)}, l = {dx * mr + qx, 0, dz * mr + qz}, r = {dx * mr - qx, 0, dz * mr - qz}, up = {dx * mr, -0.3f, dz * mr}, lo = {dx * mr, 0.3f, dz * mr};
			for (float[] mid : new float[][]{up, lo}) {
				m.tri(in, l, mid, LIGHT, true).tri(l, out, mid, GOLD, true).tri(out, r, mid, 0xFFFFD873, true).tri(r, in, mid, WHITE, true);
			}
			if (i % 2 == 0) {
				m.tube(new float[]{dx * 3.35f, 0, dz * 3.35f, dx * 4.4f, 0, dz * 4.4f}, new float[]{0.12f, 0.12f}, new int[]{LIGHT, GOLD}, 5, true);
			}
		}
		return m;
	}

	private static Soft broken(float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		double[][] arcs = {{0.25, 1.75}, {1.98, 3.35}, {3.75, 4.55}, {4.85, 6.1}};
		for (int q = 0; q < arcs.length; q++) {
			int k = q;
			double[] a = arcs[k];
			float y = 0.35f * s(t * 0.05 + k * 1.9), rad = 4.5f + 0.18f * s(t * 0.04 + k);
			int n = Cosmetics.blocky ? 4 : 11;
			arc(m, a[0], a[1], rad, 0.5f, y, n, false, i -> i % 3 == 1 ? 0xFF3A3040 : 0xFF17131B);
			// Risse gluehen
			arc(m, a[0] + 0.05, a[1] - 0.05, rad + 0.32f, 0.2f, y - 0.3f, n, true, i -> Cosmetics.mix(BLOOD, SPARK, clamp01(0.5f + 0.6f * s(i * 1.3 + k * 2 - t * 0.12))));
			for (double e : a) { // glühende Bruchstellen
				m.ball(c(e) * rad, y, s(e) * rad, 0.42f, 0.42f, 0.42f, 7, 5, true, (u, w) -> Cosmetics.mix(0xFFFFD27A, EMBER, w));
			}
			double mid = (a[0] + a[1]) / 2; // Dornen
			float dx = c(mid), dz = s(mid);
			m.tube(new float[]{dx * (rad + 0.2f), y, dz * (rad + 0.2f), dx * (rad + 1.2f), y - 0.5f, dz * (rad + 1.2f), dx * (rad + 1.9f), y - 1.7f, dz * (rad + 1.9f)}, new float[]{0.42f, 0.3f, 0.04f}, new int[]{0xFF17131B, 0xFF2A2130, EMBER}, 6, false);
		}
		for (int i = 0; i < 7; i++) { // Splitter schweben in den Luecken
			double a = new double[]{1.86, 3.55, 4.7, 6.2, 1.9, 3.5, 0.1}[i] + 0.06 * s(t * 0.04 + i);
			float r = 4.5f + (rnd(i) - 0.5f) * 1.8f, y = (rnd(i + 9) - 0.5f) * 1.4f + 0.4f * s(t * 0.06 + i * 2), sz = 0.16f + 0.18f * rnd(i + 5);
			m.ball(c(a) * r, y, s(a) * r, sz, sz * 1.5f, sz, 5, 4, i % 2 == 0, i % 2 == 0 ? (u, w) -> EMBER : (u, w) -> 0xFF2A2130);
		}
		return m;
	}

	// ---------- Schuhe (Bein: y 0..12) ----------

	static boolean shoe(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light, int side) {
		boolean dark = id.equals("fallen_boots");
		if (!dark && !id.equals("winged_sandals")) {
			return false;
		}
		fixed(id, () -> dark ? greave() : sandal()).submit(sink, pose, light);
		// kleine Fluegel am Knoechel
		float flap = 14 * s(t * 0.22 + side) + 8 * s(t * 0.09);
		pose.pushPose();
		pose.translate(-side * 2.4f * PX, 8.2f * PX, 0.6f * PX);
		pose.mulPose(Axis.YP.rotationDegrees(side * (28 + flap)));
		pose.scale(-side, 1, 1);
		fixed(id + "_w", () -> {
			Soft m = new Soft(0);
			for (int l = 0; l < 2; l++) {
				for (int i = 0; i < 5 - l; i++) {
					double a = Math.toRadians(20 - i * 21 - l * 6);
					feather(m, 0.2f + i * 0.12f, -i * 0.25f, 0.15f - l * 0.2f + 0.02f * i, c(a) * 0.55f * 1.8f, s(a), (3.1f + i * 0.45f) * (l == 0 ? 1 : 0.58f), 0.62f, 0.4f, dark, l, i * 3 + l, 0);
				}
			}
			return m;
		}).submit(sink, pose, light);
		pose.popPose();
		return true;
	}

	private static Soft sandal() {
		Soft m = new Soft(0);
		int all = 63;
		m.rounded(new float[]{-2.5f, 11.2f, -3.3f}, new float[]{2.5f, 12.25f, 2.6f}, 0.4f, all, all, false, f -> Cosmetics.mix(IVORY, WHITE, (float) f));
		m.rounded(new float[]{-2.56f, 11.65f, -3.36f}, new float[]{2.56f, 11.95f, 2.66f}, 0.12f, all, all, false, f -> GOLD);
		for (int k = 0; k < 4; k++) { // Riemen kreuzen sich am Bein nach oben
			float y = 10.4f - k * 1.45f;
			strap(m, y, y - 1.1f, 2.42f, 0.24f, k % 2 == 0 ? GOLD : 0xFFE0A93A);
		}
		m.tube(new float[]{0, 11.3f, -3, 0, 10.6f, -2.75f, 0, 9.7f, -2.5f}, new float[]{0.34f, 0.34f, 0.3f}, new int[]{GOLD, GOLD, GOLD}, 6, false);
		m.ball(0, 9.6f, -2.62f, 0.62f, 0.62f, 0.34f, 10, 7, false, (u, w) -> Cosmetics.mix(0xFFDDF1FF, 0xFF6FB6F2, w));
		return m;
	}

	/** Schraeger Riemen einmal ums Bein. */
	private static void strap(Soft m, float front, float backY, float half, float thick, int col) {
		int n = 17;
		float[] p = new float[n * 3], r = new float[n];
		int[] cc = new int[n];
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / (n - 1);
			p[i * 3] = Math.copySign((float) Math.pow(Math.abs(s(a)), 0.45), s(a)) * half;
			p[i * 3 + 1] = front + (backY - front) * (0.5f - 0.5f * c(a));
			p[i * 3 + 2] = -Math.copySign((float) Math.pow(Math.abs(c(a)), 0.45), c(a)) * half;
			r[i] = thick;
			cc[i] = col;
		}
		m.tube(p, r, cc, 6, false);
	}

	private static Soft greave() {
		Soft m = new Soft(0);
		int all = 63;
		m.rounded(new float[]{-2.45f, 5.6f, -2.45f}, new float[]{2.45f, 11.4f, 2.45f}, 0.5f, all, all, false, f -> Cosmetics.mix(0xFF17131B, 0xFF342A3A, (float) f));
		m.rounded(new float[]{-2.6f, 9.7f, -3.5f}, new float[]{2.6f, 12.2f, 2.6f}, 0.6f, all, all, false, f -> Cosmetics.mix(0xFF0E0C11, 0xFF2A2230, (float) f));
		m.rounded(new float[]{-2.68f, 11.5f, -3.58f}, new float[]{2.68f, 11.8f, 2.68f}, 0.1f, all, all, true, f -> EMBER);
		strap(m, 5.7f, 6.1f, 2.5f, 0.3f, BLOOD);
		// gluehender Riss auf dem Schienbein
		m.tube(new float[]{0, 6.6f, -2.5f, 0.5f, 7.5f, -2.52f, -0.35f, 8.4f, -2.52f, 0.25f, 9.5f, -2.55f}, new float[]{0.07f, 0.2f, 0.17f, 0.06f}, new int[]{EMBER, SPARK, EMBER, BLOOD}, 5, true);
		for (int k = 0; k < 3; k++) { // Dornen vorn
			float x = (k - 1) * 1.5f;
			m.tube(new float[]{x, 10.6f, -3.3f, x, 10.1f, -4.2f, x, 9f, -4.7f}, new float[]{0.5f, 0.34f, 0.04f}, new int[]{0xFF17131B, 0xFF3A2E42, 0xFFB9A9C4}, 6, false);
		}
		return m;
	}

	// ---------- Auren (Koerpermitte y = 6, Boden y = 24) ----------

	static boolean aura(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		boolean dark = id.equals("ash_fall");
		if (!dark && !id.equals("feather_fall")) {
			return false;
		}
		mo.mesh(id, () -> {
			Soft m = new Soft(Cosmetics.FULL_BRIGHT);
			for (int i = 0; i < 11; i++) { // Federn taumeln in weiten Boegen herab
				float life = (t * (0.0042f + 0.0022f * rnd(i)) + rnd(i + 50)) % 1f;
				float show = clamp01(Math.min(life, 1 - life) * 9), y = -9 + 33 * life;
				double a = i * 2.4 + 1.1 * s(life * 9 + i), turn = 0.95 * s(life * 9 + i + 1.2);
				float r = 9.5f + 4.5f * rnd(i + 30);
				float px = c(a) * r, pz = s(a) * r;
				if (show > 0.02f) {
					float len = 3.6f * show * (0.8f + 0.5f * rnd(i + 70));
					plume(m, px, y, pz, a + life * 6, turn, len, dark, i, t);
				}
			}
			for (int i = 0; i < 18; i++) {
				float life = (t * (0.008f + 0.006f * rnd(i + 100)) + rnd(i + 130)) % 1f, sz = (0.14f + 0.2f * rnd(i + 160)) * s(life * Math.PI);
				double a = rnd(i + 190) * Math.PI * 2 + t * 0.01;
				float r = 6 + 9 * rnd(i + 220);
				m.ball(c(a) * r, 24 - life * 30, s(a) * r, sz, sz, sz, 5, 4, true, dark ? (u, w) -> Cosmetics.mix(SPARK, EMBER, life) : (u, w) -> LIGHT);
			}
			if (dark) {
				circle(m, t);
			} else {
				rays(m, t);
			}
			return m;
		}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		return true;
	}

	/** Einzelne schwebende Feder: um yaw gedreht, um tilt gekippt. */
	private static void plume(Soft m, float x, float y, float z, double yaw, double tilt, float len, boolean dark, int seed, float t) {
		float ux = c(yaw) * c(tilt), uy = s(tilt), uz = s(yaw) * c(tilt), qx = -s(yaw), qz = c(yaw), wide = len * 0.2f;
		float[] at = {-0.5f, -0.2f, 0.2f, 0.5f}, w = Cosmetics.blocky ? new float[]{0.6f, 1, 1, 0.6f} : new float[]{0.15f, 1, 0.8f, 0};
		int base = dark ? 0xFF1A151D : 0xFFFDFCF8, tip = dark ? Cosmetics.mix(BLOOD, EMBER, 0.5f + 0.5f * s(t * 0.1 + seed)) : 0xFFFFE3A0;
		for (int k = 0; k < 3; k++) {
			float a = at[k] * len, b = at[k + 1] * len, h = 0.12f * len;
			float[] p = {x + ux * a, y + uy * a + h * at[k] * at[k] * 4, z + uz * a}, q = {x + ux * b, y + uy * b + h * at[k + 1] * at[k + 1] * 4, z + uz * b};
			for (int sd = -1; sd <= 1; sd += 2) {
				float i = wide * w[k] * sd, j = Cosmetics.blocky ? i : wide * w[k + 1] * sd;
				int c0 = Cosmetics.mix(base, tip, k / 3f), c1 = Cosmetics.mix(base, tip, (k + 1) / 3f);
				m.quad(p, new float[]{p[0] + qx * i, p[1] - Math.abs(i) * 0.3f, p[2] + qz * i}, new float[]{q[0] + qx * j, q[1] - Math.abs(j) * 0.3f, q[2] + qz * j}, q, c0, c0, c1, c1, true);
			}
		}
		m.tube(new float[]{x - ux * len * 0.72f, y - uy * len * 0.72f + 0.1f * len, z - uz * len * 0.72f, x - ux * len * 0.4f, y - uy * len * 0.4f + 0.05f * len, z - uz * len * 0.4f}, new float[]{0.05f, 0.09f}, new int[]{dark ? 0xFF453A4C : GOLD, dark ? 0xFF453A4C : GOLD}, 4, true);
	}

	/** Licht faellt schraeg von oben ein. */
	private static void rays(Soft m, float t) {
		for (int i = 0; i < 5; i++) {
			double a = i * Math.PI * 2 / 5 + t * 0.006;
			float k = 0.5f + 0.5f * s(t * 0.04 + i * 2.2), r = 8.5f, half = 1.5f, x = c(a) * r, z = s(a) * r, qx = -s(a) * half, qz = c(a) * half;
			int top = Cosmetics.alpha(LIGHT, 0.05f + 0.22f * k), low = Cosmetics.alpha(LIGHT, 0);
			m.quad(new float[]{x * 0.55f - qx * 0.5f, -14, z * 0.55f - qz * 0.5f}, new float[]{x * 0.55f + qx * 0.5f, -14, z * 0.55f + qz * 0.5f},
					new float[]{x * 1.25f + qx * 1.5f, 23, z * 1.25f + qz * 1.5f}, new float[]{x * 1.25f - qx * 1.5f, 23, z * 1.25f - qz * 1.5f}, top, top, low, low, true);
		}
	}

	/** Gluehender Kreis mit Zeichen am Boden. */
	private static void circle(Soft m, float t) {
		float y = 23.6f, beat = 0.6f + 0.4f * s(t * 0.07);
		int col = Cosmetics.alpha(EMBER, 0.55f + 0.4f * beat), dim = Cosmetics.alpha(BLOOD, 0.75f);
		for (int k = 0; k < 2; k++) {
			float rad = k == 0 ? 13 : 9.6f;
			int n = 36;
			for (int i = 0; i < n; i++) {
				double a = i * Math.PI * 2 / n + (k == 0 ? 1 : -1) * t * 0.012, b = a + Math.PI * 2 / n;
				flat(m, c(a) * rad, s(a) * rad, c(b) * rad, s(b) * rad, y, 0.24f, k == 0 ? col : dim);
			}
		}
		for (int i = 0; i < 9; i++) { // Zeichen zwischen den Ringen
			double a = i * Math.PI * 2 / 9 + t * 0.012;
			float cx = c(a) * 11.3f, cz = s(a) * 11.3f, ox = c(a), oz = s(a), qx = -oz, qz = ox;
			for (int q = 0; q < 3; q++) {
				float x0 = (rnd(i * 7 + q) - 0.5f) * 1.8f, y0 = (rnd(i * 7 + q + 20) - 0.5f) * 1.8f, x1 = q == 0 ? x0 : -x0, y1 = -y0 + 0.4f;
				flat(m, cx + qx * x0 + ox * y0, cz + qz * x0 + oz * y0, cx + qx * x1 + ox * y1, cz + qz * x1 + oz * y1, y, 0.17f, col);
			}
		}
		for (int i = 0; i < 6; i++) { // Stern in der Mitte
			double a = i * Math.PI * 2 / 6 - t * 0.012, b = a + Math.PI * 2 / 3;
			flat(m, c(a) * 9.6f, s(a) * 9.6f, c(b) * 9.6f, s(b) * 9.6f, y + 0.05f, 0.13f, dim);
		}
	}

	private static void flat(Soft m, float x0, float z0, float x1, float z1, float y, float half, int col) {
		float dx = x1 - x0, dz = z1 - z0, l = Math.max(0.01f, (float) Math.hypot(dx, dz)), nx = -dz / l * half, nz = dx / l * half;
		m.quad(new float[]{x0 + nx, y, z0 + nz}, new float[]{x1 + nx, y, z1 + nz}, new float[]{x1 - nx, y, z1 - nz}, new float[]{x0 - nx, y, z0 - nz}, col, col, col, col, true);
	}

	// ---------- Begleiter (stehen bei y = 0, schauen nach -z) ----------

	static boolean pet(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		float move = clamp01(Math.abs(mo.windZ) * 0.35f + Math.abs(mo.windX) * 0.3f);
		switch (id) {
			case "cloud_lamb" -> lamb(pose, sink, t, light, move);
			case "night_raven" -> raven(pose, sink, t, light, move);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Zwei kleine Fluegel; up = Schlag in Grad. */
	private static void wingPair(PoseStack pose, Cosmetics.Sink sink, boolean dark, float x, float y, float z, float up, float size, int light) {
		for (int side = -1; side <= 1; side += 2) {
			pose.pushPose();
			pose.translate(side * x * PX, y * PX, z * PX);
			pose.mulPose(Axis.ZP.rotationDegrees(-side * up));
			pose.mulPose(Axis.XP.rotationDegrees(-62));
			pose.scale(side * size, size, size);
			fixed(dark ? "petwing_d" : "petwing", () -> {
				Soft m = new Soft(0);
				for (int l = 0; l < 2; l++) {
					for (int i = 0; i < 6 - l; i++) {
						double a = Math.toRadians(78 - i * 17 - l * 5);
						feather(m, 0.2f + i * 0.42f, -i * 0.12f, 0.14f - l * 0.2f + 0.02f * i, c(a), s(a), (2.6f + i * 0.5f) * (l == 0 ? 1 : 0.58f), 0.62f, 0.15f, dark, l, i * 5 + l, 0);
					}
				}
				return m;
			}).submit(sink, pose, light);
			pose.popPose();
		}
	}

	private static void lamb(PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		float step = Cosmetics.petStep(t), hop = Math.abs(s(step)) * 0.5f * move, y = -3.9f - hop + 0.08f * s(t * 0.1);
		Soft m = new Soft(light);
		int face = 0xFFF1D9C6, hoof = 0xFFD9A441;
		for (int k = 0; k < 4; k++) {
			float sd = k % 2 == 0 ? -1 : 1, z = k < 2 ? -1.4f : 1.5f;
			double a = step + (k == 0 || k == 3 ? 0 : Math.PI);
			float lift = Math.max(0, s(a)) * 0.8f * move, sw = c(a) * 0.9f * move;
			m.tube(new float[]{sd * 1.05f, y + 1.2f, z, sd * 1.1f, -0.55f - lift, z + sw}, new float[]{0.55f, 0.42f}, new int[]{0xFFF6EEE6, face}, 7, false);
			m.ball(sd * 1.1f, -0.3f - lift, z + sw - 0.05f, 0.5f, 0.32f, 0.55f, 8, 5, false, (u, w) -> hoof);
		}
		// Wolle aus lauter Wolkenballen
		float[][] puff = {{0, 0, 0.2f, 2.1f}, {-1.3f, -0.5f, -0.9f, 1.35f}, {1.3f, -0.5f, -0.9f, 1.35f}, {-1.35f, -0.4f, 1.1f, 1.4f}, {1.35f, -0.4f, 1.1f, 1.4f}, {0, -1.2f, 0.2f, 1.5f}, {0, -0.7f, 2, 1.35f}, {0, 0.7f, 0.4f, 1.5f}, {0, -0.8f, -1.5f, 1.3f}};
		for (int i = 0; i < puff.length; i++) {
			float[] q = puff[i];
			float r = q[3] * (1 + 0.025f * s(t * 0.09 + i * 1.7));
			m.ball(q[0], y + q[1], q[2], r, r * 0.92f, r, 12, 8, false, (u, w) -> Cosmetics.mix(WHITE, 0xFFCAD8F2, clamp01(w * 1.4f - 0.5f)));
		}
		float nod = 0.2f * s(t * 0.07) + 0.25f * s(step * 2) * move, hy = y - 2.3f + nod, hz = -2.9f, tilt = 0.3f * s(t * 0.035);
		m.ball(tilt * 0.3f, hy, hz, 1.25f, 1.3f, 1.35f, 14, 10, false, (u, w) -> Cosmetics.mix(0xFFFBEADB, face, w));
		m.ball(tilt * 0.5f, hy + 0.45f, hz - 0.95f, 0.72f, 0.55f, 0.6f, 10, 7, false, (u, w) -> 0xFFFFF3E8);
		m.ball(tilt * 0.5f, hy + 0.25f, hz - 1.5f, 0.24f, 0.16f, 0.12f, 7, 5, false, (u, w) -> 0xFFE58F98);
		for (int i = 0; i < 4; i++) {
			m.ball((i - 1.5f) * 0.62f, hy - 1.15f - (i % 3 == 0 ? 0 : 0.35f), hz + 0.05f, 0.7f, 0.62f, 0.7f, 9, 6, false, (u, w) -> Cosmetics.mix(WHITE, 0xFFDCE6F8, w));
		}
		boolean blink = t % 85 < 4;
		for (int sd = -1; sd <= 1; sd += 2) {
			m.ball(sd * 0.62f + tilt * 0.5f, hy - 0.05f, hz - 1.05f, 0.25f, blink ? 0.05f : 0.34f, 0.18f, 8, 6, false, (u, w) -> 0xFF2C2A3A);
			if (!blink) {
				m.ball(sd * 0.62f + tilt * 0.5f - 0.07f, hy - 0.18f, hz - 1.22f, 0.1f, 0.1f, 0.06f, 5, 4, true, (u, w) -> WHITE);
			}
			m.ball(sd * 0.95f + tilt * 0.4f, hy + 0.38f, hz - 0.92f, 0.24f, 0.14f, 0.1f, 6, 4, false, (u, w) -> 0xFFF7B9B4);
			float ear = 0.25f * s(t * 0.1 + sd) + 0.3f * s(step) * move;
			m.tube(new float[]{sd * 1.05f, hy - 0.4f, hz + 0.1f, sd * 1.95f, hy - 0.1f + ear, hz + 0.1f, sd * 2.35f, hy + 0.5f + ear, hz}, new float[]{0.3f, 0.5f, 0.12f}, new int[]{face, 0xFFFBEADB, 0xFFF3B8B0}, 7, false);
		}
		m.submit(sink, pose);
		wingPair(pose, sink, false, 1.2f, y - 1.2f, 0.2f, 24 + 26 * s(t * 0.32) * (0.5f + 0.5f * move) + 6 * s(t * 0.05), 0.95f, light);
		Soft h = new Soft(Cosmetics.FULL_BRIGHT);
		float ry = hy - 2.9f + 0.15f * s(t * 0.1);
		int n = 20;
		float[] p = new float[(n + 1) * 3], r = new float[n + 1];
		int[] col = new int[n + 1];
		for (int i = 0; i <= n; i++) {
			double a = i * Math.PI * 2 / n;
			p[i * 3] = c(a) * 1.25f;
			p[i * 3 + 1] = ry + s(a) * 0.2f;
			p[i * 3 + 2] = hz + 0.2f + s(a) * 1.25f;
			r[i] = 0.17f;
			col[i] = Cosmetics.mix(GOLD, 0xFFFFF8DC, 0.5f + 0.5f * s(a * 2 - t * 0.1));
		}
		h.tube(p, r, col, 6, true);
		h.submit(sink, pose);
	}

	private static void raven(PoseStack pose, Cosmetics.Sink sink, float t, int light, float move) {
		float step = Cosmetics.petStep(t), hop = Math.abs(s(step)) * 0.9f * move, y = -3.1f - hop;
		Soft m = new Soft(light);
		for (int sd = -1; sd <= 1; sd += 2) { // Beine und Krallen
			m.tube(new float[]{sd * 0.7f, y + 1.1f, 0.3f, sd * 0.75f, -0.25f - hop * 0.7f, 0}, new float[]{0.2f, 0.15f}, new int[]{0xFF3A3340, 0xFF4B4352}, 5, false);
			for (int k = -1; k <= 1; k++) {
				m.tube(new float[]{sd * 0.75f, -0.2f - hop * 0.7f, 0, sd * 0.75f + k * 0.45f, -0.08f - hop * 0.7f, -0.85f}, new float[]{0.14f, 0.04f}, new int[]{0xFF4B4352, 0xFF151218}, 4, false);
			}
		}
		Soft.Colour plume = (u, w) -> Cosmetics.mix(Cosmetics.mix(0xFF2C2A44, 0xFF17141D, clamp01(w * 2)), BLOOD, clamp01((w - 0.7f) * 0.9f));
		m.ball(0, y, 0.4f, 1.5f, 1.55f, 2.2f, 16, 11, false, plume);
		m.tube(new float[]{0, y - 0.1f, 2, 0, y + 0.45f, 3.6f, 0, y + 0.8f, 5}, new float[]{0.95f, 0.8f, 0.25f}, new int[]{0xFF17141D, 0xFF221C28, BLOOD}, 8, false);
		// der Kopf ruckt wie bei einem echten Vogel
		float look = s(Math.floor(t / 26) * 2.3) * 0.8f, hy = y - 1.95f + 0.2f * s(step * 2) * move, hz = -1.35f - 0.35f * Math.abs(s(step)) * move;
		m.ball(0, y - 0.9f, -0.7f, 1.15f, 1.25f, 1.15f, 12, 8, false, plume);
		m.ball(look * 0.25f, hy, hz, 1.12f, 1.05f, 1.2f, 14, 10, false, (u, w) -> Cosmetics.mix(0xFF35324F, 0xFF17141D, clamp01(w * 1.7f)));
		float caw = t % 150 < 16 ? 0.35f * Math.abs(s(t * 0.4)) : 0;
		m.tube(new float[]{look * 0.4f, hy - caw * 0.4f, hz - 0.85f, look * 0.75f, hy + 0.08f - caw * 0.5f, hz - 1.75f, look, hy + 0.42f - caw * 0.4f, hz - 2.45f}, new float[]{0.44f, 0.32f, 0.05f}, new int[]{0xFF2B2630, 0xFF3D3644, 0xFF14111A}, 7, false);
		m.tube(new float[]{look * 0.4f, hy + 0.3f + caw, hz - 0.8f, look * 0.8f, hy + 0.42f + caw * 1.8f, hz - 1.9f}, new float[]{0.28f, 0.05f}, new int[]{0xFF2B2630, 0xFF14111A}, 6, false);
		boolean blink = t % 70 < 3;
		for (int sd = -1; sd <= 1; sd += 2) {
			float e = 0.75f + 0.25f * s(t * 0.1);
			m.ball(look * 0.3f + sd * 0.78f, hy - 0.2f, hz - 0.62f, 0.24f, blink ? 0.05f : 0.26f, 0.24f, 8, 6, true, (u, w) -> Cosmetics.mix(BLOOD, EMBER, e));
			if (!blink) {
				m.ball(look * 0.3f + sd * 0.92f, hy - 0.28f, hz - 0.76f, 0.09f, 0.09f, 0.08f, 5, 4, true, (u, w) -> 0xFFFFE2C0);
			}
		}
		for (int k = -1; k <= 1; k++) { // Schopf
			m.tube(new float[]{look * 0.2f + k * 0.3f, hy - 0.85f, hz + 0.1f, look * 0.2f + k * 0.5f, hy - 1.55f, hz + 0.9f + 0.1f * s(t * 0.13 + k)}, new float[]{0.24f, 0.03f}, new int[]{0xFF2C2A44, BLOOD}, 5, false);
		}
		for (int i = 0; i < 5; i++) { // Glut hinter dem Schwanz
			float life = (t * 0.02f + i / 5f) % 1f, sz = 0.2f * (1 - life);
			m.ball((rnd(i) - 0.5f) * 1.6f, y + 0.6f - life * 1.6f, 4.4f + life * 3.4f, sz, sz, sz, 5, 4, true, (u, w) -> Cosmetics.mix(SPARK, BLOOD, life));
		}
		m.submit(sink, pose);
		float fly = move > 0.45f ? 34 * s(t * 0.75) + 12 : t % 170 < 24 ? 30 * s(t * 0.8) + 8 : -52 + 2 * s(t * 0.1);
		wingPair(pose, sink, true, 1.15f, y - 0.6f, -0.5f, fly, 1.1f, light);
	}
}
