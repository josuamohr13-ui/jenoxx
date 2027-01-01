package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;

/** Cosmetics aus Glas, Seide und Tusche mit Stoff-Physik: Fluegel, Umhaenge, Schals, Schweife, Maske, Helm, Koi, Kranich. */
final class CosmeticsGlass {
	private static final float PX = 1f / 16f;
	private static final int WHITE = 0xFFF6F7FA, INK = 0xFF121216;

	private CosmeticsGlass() {}

	private static float s(double x) {
		return (float) Math.sin(x);
	}

	private static float c(double x) {
		return (float) Math.cos(x);
	}

	private static float clamp01(float x) {
		return Math.max(0, Math.min(1, x));
	}

	// ---------- Fluegel ----------

	/** Sechs geschliffene Glasfedern je Seite; jede folgt der Schwinge etwas spaeter als die davor. */
	static boolean wings(String id, Motion mo, WingPhysics.State st, PoseStack pose, Cosmetics.Sink sink, float t, boolean hasCape, int light) {
		if (!id.equals("glass_wings") && !id.equals("obsidian_wings")) {
			return false;
		}
		boolean dark = id.equals("obsidian_wings");
		float spread = st.fan();
		float[] len = {17, 18.5f, 16.5f, 13.5f, 10.5f, 7.5f};
		for (int side = -1; side <= 1; side += 2) {
			float open = st.back() - side * st.turn;
			pose.pushPose();
			pose.translate(side * st.hinge(hasCape) * PX, 3f * PX, (st.depth(hasCape) + 0.5f) * PX);
			pose.mulPose(Axis.YP.rotationDegrees(-side * open));
			pose.mulPose(Axis.ZP.rotationDegrees(-side * st.up()));
			pose.scale(side, 1, 1);
			// beide Seiten sind gespiegelt gleich: einmal bauen
			mo.mesh(id, () -> {
				Soft m = new Soft(0);
				if (Cosmetics.blocky) {
					blockWing(m, st, spread, dark);
					return m;
				}
				for (int i = 0; i < len.length; i++) {
					double a = Math.toRadians(-66 + i * (15 + 9 * spread) + 5 * s(st.phase - i * 0.5f) * st.amp);
					float lag = 4.4f * st.amp * c(st.phase - 0.4f - i * 0.35f) + st.liftV * 0.8f;
					blade(m, c(a), s(a), len[i], 1.75f - i * 0.12f, lag, 0.16f * i, dark, t, i);
				}
				return m;
			}).submit(sink, pose, light);
			pose.popPose();
		}
		return true;
	}

	/** Knochen der eckigen Fluegel: Anfang und Verlauf (Grad), Laenge. */
	private static float[] arm(float f, float spread, float lag) {
		double a = Math.toRadians(-40 - 10 * spread + 62 * f);
		float r = 13.5f * f;
		return new float[]{0.4f + r * c(a * 0.86), r * s(a * 0.95) - 2f * s(f * Math.PI) + 0.5f, lag * f * f};
	}

	/** Pixel- und Minecraft-Stil: feste, geschliffene Stuecke an einem Fluegelknochen, nichts durchsichtig. */
	private static void blockWing(Soft m, WingPhysics.State st, float spread, boolean dark) {
		float ph = st.phase - 0.45f, lag = 4f * st.amp * c(ph) + st.liftV * 0.7f;
		int[][] col = dark ? new int[][]{{0xFF17151F, 0xFF2B2738, 0xFFB9C2D6}, {0xFF2A2636, 0xFF45405A, 0xFFD9E0EE}}
				: new int[][]{{0xFFA9CBEE, 0xFFD3E6FA, 0xFFFFFFFF}, {0xFFC4DDF6, 0xFFEAF4FF, 0xFFFFFFFF}};
		for (int l = 0; l < 2; l++) {
			int n = 9 - 2 * l;
			for (int i = 0; i < n; i++) {
				float f = (i + 0.5f) / n;
				float[] b = arm(0.08f + 0.92f * f, spread, lag);
				double a = Math.toRadians(112 - (80 + 12 * spread) * Math.pow(f, 1.2) + l * 5 + 5 * s(ph - f * 1.6) * st.amp);
				float len = (8 + 9.5f * f) * (l == 0 ? 1 : 0.55f) * (f > 0.9f ? 0.9f : 1);
				shard(m, b[0], b[1], b[2] + 0.55f - l * 0.6f + 0.05f * (i % 3), c(a), s(a), len, l == 0 ? 1.15f : 1f, lag * 0.5f * (0.4f + f), col[l]);
			}
		}
		for (int i = 0; i < 4; i++) { // Knochen
			float[] a = arm(i / 4f, spread, lag), b = arm((i + 1.15f) / 4f, spread, lag);
			float x = b[0] - a[0], y = b[1] - a[1], r = (float) Math.sqrt(x * x + y * y), w = 0.95f - 0.13f * i;
			bar(m, a[0], a[1], x / r, y / r, 0, r, -w, w, a[2] - 0.75f, b[2] - 0.75f, 1.5f, dark ? 0xFF3A3549 : 0xFFF2F8FF);
		}
	}

	/** Ein Splitter: breites Stueck, zwei Stufen zur Spitze, dunkle und helle Schlifflaeche, helle Kante. */
	private static void shard(Soft m, float x, float y, float z, float dx, float dy, float len, float wide, float lag, int[] col) {
		float[] at = {0, 0.74f, 0.9f, 1.02f}, w = {1, 0.68f, 0.36f};
		for (int k = 0; k < 3; k++) {
			float z0 = z + lag * at[k] * at[k], z1 = z + lag * at[k + 1] * at[k + 1], p = wide * w[k];
			bar(m, x, y, dx, dy, at[k] * len, at[k + 1] * len, -p, 0, z0, z1, 0.5f, col[0]);
			bar(m, x, y, dx, dy, at[k] * len, at[k + 1] * len, 0, p, z0, z1, 0.5f, col[1]);
			bar(m, x, y, dx, dy, at[k] * len, at[k + 1] * len, p - 0.32f, p + 0.02f, z0 - 0.06f, z1 - 0.06f, 0.62f, col[2]);
		}
	}

	/** Schraeger Quader: von f0 bis f1 entlang (dx, dy), quer von lo bis hi, thick tief ab z. */
	private static void bar(Soft m, float x, float y, float dx, float dy, float f0, float f1, float lo, float hi, float z0, float z1, float thick, int col) {
		float[][] p = new float[8][];
		for (int i = 0; i < 8; i++) {
			float f = (i & 1) == 0 ? f0 : f1, q = (i & 2) == 0 ? lo : hi, z = ((i & 1) == 0 ? z0 : z1) + ((i & 4) == 0 ? 0 : thick);
			p[i] = new float[]{x + dx * f - dy * q, y + dy * f + dx * q, z};
		}
		int[][] side = {{0, 1, 3, 2}, {6, 7, 5, 4}, {4, 5, 1, 0}, {2, 3, 7, 6}, {1, 5, 7, 3}, {4, 0, 2, 6}};
		for (int[] q : side) {
			m.quad(p[q[0]], p[q[1]], p[q[2]], p[q[3]], col, col, col, col, false);
		}
	}

	/** Eine Glasfeder: Grat in der Mitte, zwei Schliff-Flaechen, leuchtende Kante. */
	private static void blade(Soft m, float dx, float dy, float len, float wide, float lag, float z0, boolean dark, float t, int index) {
		float[] w = {0.35f, 0.8f, 1f, 0.92f, 0.62f, 0f};
		float[] at = {0, 0.16f, 0.4f, 0.64f, 0.84f, 1};
		float qx = -dy, qy = dx; // quer zur Feder
		float sweep = (t * 0.02f + index * 0.13f) % 1.6f - 0.3f; // Lichtstreifen laeuft nach aussen
		float[][] mid = new float[6][], up = new float[6][], low = new float[6][];
		for (int k = 0; k < 6; k++) {
			float d = at[k] * len, sag = at[k] * at[k] * 2.4f, z = z0 + lag * at[k] * at[k];
			float x = dx * d + 1, y = dy * d + sag;
			mid[k] = new float[]{x, y, z + 0.42f * w[k]};
			up[k] = new float[]{x - qx * wide * w[k], y - qy * wide * w[k], z};
			low[k] = new float[]{x + qx * wide * w[k], y + qy * wide * w[k], z};
		}
		int base = dark ? 0x15151B : 0xE9F0FF;
		int edge = dark ? 0xFFB9C2D6 : 0xFFFFFFFF;
		for (int k = 0; k < 5; k++) {
			int a0 = glass(base, dark ? 0.9f : 0.3f, at[k], sweep), a1 = glass(base, dark ? 0.9f : 0.3f, at[k + 1], sweep);
			int b0 = glass(base, dark ? 0.96f : 0.46f, at[k], sweep), b1 = glass(base, dark ? 0.96f : 0.46f, at[k + 1], sweep);
			m.quad(up[k], up[k + 1], mid[k + 1], mid[k], a0, a1, a1, a0, false);
			m.quad(mid[k], mid[k + 1], low[k + 1], low[k], b0, b1, b1, b0, false);
			rim(m, up[k], up[k + 1], mid[k], 0.13f, edge);
			rim(m, low[k], low[k + 1], mid[k], 0.13f, edge);
		}
	}

	private static int glass(int rgb, float alpha, float at, float sweep) {
		float shine = clamp01(1 - Math.abs(at - sweep) * 5);
		int col = Cosmetics.mix(0xFF000000 | rgb, 0xFFFFFFFF, shine * 0.8f);
		return Cosmetics.alpha(col, Math.min(1, alpha + 0.1f * at + 0.4f * shine));
	}

	/** Schmaler heller Streifen auf der Kante a-b, nach innen Richtung in. */
	private static void rim(Soft m, float[] a, float[] b, float[] in, float w, int col) {
		float x = in[0] - a[0], y = in[1] - a[1], z = in[2] - a[2];
		float l = Math.max(0.01f, (float) Math.sqrt(x * x + y * y + z * z));
		x *= w / l;
		y *= w / l;
		z *= w / l;
		m.quad(new float[]{a[0], a[1], a[2] + 0.03f}, new float[]{b[0], b[1], b[2] + 0.03f}, new float[]{b[0] + x, b[1] + y, b[2] + z + 0.03f},
				new float[]{a[0] + x, a[1] + y, a[2] + z + 0.03f}, col, col, col, col, true);
	}

	// ---------- Umhaenge ----------

	static boolean isCape(String id) {
		return id.equals("glass_cape") || id.equals("silk_cape") || id.equals("ink_cape");
	}

	/** Glatte Umhaenge: Farbe je Ecke, Glanz richtet sich nach den Falten. */
	static Soft cape(String id, float[] srf, int gx, int gy, float t) {
		Soft m = new Soft(0);
		int w = gx + 1;
		int[] col = new int[w * (gy + 1)];
		boolean glass = id.equals("glass_cape");
		for (int j = 0; j <= gy; j++) {
			for (int i = 0; i < w; i++) {
				int k = j * w + i;
				float nx = srf[k * 6 + 3], ny = srf[k * 6 + 4], nz = srf[k * 6 + 5];
				float u = i / (float) gx, v = j / (float) gy;
				float spec = pow14(clamp01(nx * 0.42f - ny * 0.5f + nz * 0.76f));
				float edge = Math.min(Math.min(i, gx - i) * 10f / gx, (gy - j) * 16f / gy); // Abstand zum Rand
				col[k] = switch (id) {
					case "glass_cape" -> {
						float shine = clamp01(1 - Math.abs(((u * 0.35f + v + t * 0.008f) % 1.5f) - 0.25f) * 7);
						float a = 0.24f + 0.22f * v + 0.35f * spec + 0.45f * Math.abs(nx) + 0.4f * shine + (edge < 0.4f ? 0.5f : 0);
						yield Cosmetics.alpha(Cosmetics.mix(0xFFCFDCF2, 0xFFFFFFFF, spec + shine + (edge < 0.4f ? 1 : 0)), a);
					}
					case "ink_cape" -> {
						float wx = Cosmetics.fbm(u * 2.2f + t * 0.004f, v * 3 + 9) * 2.4f;
						float n = Cosmetics.fbm(u * 2.6f + wx, v * 4.2f + wx * 0.8f - t * 0.006f);
						float q = clamp01((n - 0.46f) * 9 + 0.5f);
						int c0 = Cosmetics.mix(0xFF0E0E12, 0xFFF4F4F7, q);
						yield Cosmetics.mix(edge < 0.4f ? 0xFF0E0E12 : c0, 0xFFFFFFFF, spec * 0.35f);
					}
					default -> { // Seide
						int c0 = Cosmetics.mix(0xFFE9E7E4, 0xFFC9C8CE, v * 0.7f);
						c0 = Cosmetics.mix(c0, 0xFF8E8E9A, clamp01(Math.abs(nx) * 1.5f));
						yield edge < 0.7f ? Cosmetics.mix(0xFF1B1B21, 0xFF6A6A76, spec) : Cosmetics.mix(c0, 0xFFFFFFFF, spec * 0.9f);
					}
				};
			}
		}
		float th = glass ? 0.18f : 0.28f;
		for (int j = 0; j < gy; j++) {
			for (int i = 0; i < gx; i++) {
				int k = j * w + i, d = k + w;
				m.at(srf, k, th, false, col[k], false).at(srf, d, th, false, col[d], false)
						.at(srf, d + 1, th, false, col[d + 1], false).at(srf, k + 1, th, false, col[k + 1], false);
				if (!glass) {
					int in = id.equals("ink_cape") ? 0xFFEDEDF1 : 0xFF1F1F26;
					m.at(srf, k, -th, true, in, false).at(srf, k + 1, -th, true, in, false)
							.at(srf, d + 1, -th, true, in, false).at(srf, d, -th, true, in, false);
				}
			}
		}
		borders(m, srf, gx, gy, th, glass ? 0xF0FFFFFF : 0xFF16161B, glass);
		return m;
	}

	private static float pow14(float x) {
		float a = x * x, b = a * a;
		return b * b * b * a;
	}

	/** Kanten eines Tuchs (links, rechts, unten). */
	static void borders(Soft m, float[] srf, int gx, int gy, float th, int col, boolean glow) {
		int w = gx + 1;
		for (int j = 0; j < gy; j++) {
			int k = j * w, r = k + gx;
			m.at(srf, k + w, th, false, col, glow).at(srf, k + w, -th, false, col, glow).at(srf, k, -th, false, col, glow).at(srf, k, th, false, col, glow);
			m.at(srf, r, th, false, col, glow).at(srf, r, -th, false, col, glow).at(srf, r + w, -th, false, col, glow).at(srf, r + w, th, false, col, glow);
		}
		for (int i = 0; i < gx; i++) {
			int k = gy * w + i;
			m.at(srf, k + 1, th, false, col, glow).at(srf, k + 1, -th, false, col, glow).at(srf, k, -th, false, col, glow).at(srf, k, th, false, col, glow);
		}
	}

	// ---------- Hals ----------

	static void neck(String id, Motion mo, ModelPart root, ModelPart body, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		if (id.equals("glass_medallion")) {
			medallion(mo, pose, sink, t, light);
			return;
		}
		boolean red = id.equals("crimson_scarf");
		int c0 = red ? 0xFFB3222F : 0xFFF0F0F3, c1 = red ? 0xFF8E1824 : 0xFF24242B;
		COLLARS.computeIfAbsent(Cosmetics.tag(id), k -> collar(red, c0, c1)).submit(sink, pose, light);
		Quaternionf q = Motion.rotation(root, body);
		for (int k = 0; k < 2; k++) {
			int end = k;
			mo.mesh(id + k, () -> scarfEnd(end, mo, q, body, c0, c1)).submit(sink, pose, light);
		}
	}

	/** Formen, die sich nie aendern, werden nur einmal gebaut. */
	private static final java.util.Map<String, Soft> COLLARS = new java.util.HashMap<>();
	/** Realistisch und Minecraft-Stil. */
	private static final Soft[] maskSoft = new Soft[3];

	private static Soft collar(boolean red, int c0, int c1) {
		Soft m = new Soft(0);
		// zwei Lagen um den Hals
		for (int lap = 0; lap < 2; lap++) {
			int n = 31;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			for (int i = 0; i < n; i++) {
				double a = i * Math.PI * 2 / (n - 1);
				// abgerundetes Rechteck um den Hals, vorn tiefer als hinten
				p[i * 3] = Math.copySign((float) Math.pow(Math.abs(s(a)), 0.8), s(a)) * (4.15f + lap * 0.2f);
				p[i * 3 + 1] = 0.15f + lap * 1.2f + c(a) * (0.35f + lap * 0.55f);
				p[i * 3 + 2] = -Math.copySign((float) Math.pow(Math.abs(c(a)), 0.8), c(a)) * (2.75f + lap * 0.3f);
				r[i] = 0.95f + 0.05f * s(a * 5 + lap * 2);
				col[i] = i % 2 == 0 ? c0 : Cosmetics.mix(c0, red ? c1 : 0xFFB9BAC4, 0.45f);
			}
			m.tube(p, r, col, 6, false);
		}
		return m;
	}

	private static Soft scarfEnd(int k, Motion mo, Quaternionf q, ModelPart body, int c0, int c1) {
		float x = k == 0 ? 2.5f : -1.5f, len = k == 0 ? 15 : 11.5f;
		Cloth cl = mo.cloth("scarf" + k, () -> Cloth.sheet(3, 10, x, 0.8f, 3.7f, 2.7f, len, Cloth.Body.BACK));
		cl.windScale = 1.7f;
		cl.flutter = 1.5f;
		cl.flutterSpeed = 1.15f + 0.2f * k;
		cl.gravity = 0.5f;
		cl.swing = 0.55f;
		cl.update(mo, q, body.x, body.y, body.z);
		int gx = 4, gy = 18, w = gx + 1;
		float[] srf = cl.surface(gx, gy);
		Soft f = new Soft(0);
		for (int j = 0; j < gy; j++) {
			boolean stripe = j >= gy - 7 && (j - (gy - 7)) % 4 < 2;
			int col = stripe ? c1 : j % 2 == 0 ? c0 : Cosmetics.mix(c0, 0xFF808088, 0.1f);
			for (int i = 0; i < gx; i++) {
				int a = j * w + i, b = a + w;
				f.at(srf, a, 0.3f, false, col, false).at(srf, b, 0.3f, false, col, false).at(srf, b + 1, 0.3f, false, col, false).at(srf, a + 1, 0.3f, false, col, false);
				f.at(srf, a, -0.3f, true, col, false).at(srf, a + 1, -0.3f, true, col, false).at(srf, b + 1, -0.3f, true, col, false).at(srf, b, -0.3f, true, col, false);
			}
		}
		borders(f, srf, gx, gy, 0.3f, c1, false);
		// Fransen in Verlaengerung der letzten Reihe
		for (int i = 0; i <= gx; i++) {
			int e = (gy * w + i) * 6, u = ((gy - 1) * w + i) * 6;
			float dx = srf[e] - srf[u], dy = srf[e + 1] - srf[u + 1], dz = srf[e + 2] - srf[u + 2];
			float l = 1.5f / Math.max(0.05f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
			f.tube(new float[]{srf[e], srf[e + 1], srf[e + 2], srf[e] + dx * l, srf[e + 1] + dy * l, srf[e + 2] + dz * l},
					new float[]{0.24f, 0.14f}, new int[]{c0, c0}, 4, false);
		}
		return f;
	}

	private static void medallion(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		// Anhaenger pendelt an der Kette, liegt aber immer auf der Brust auf
		float side = Math.max(-24, Math.min(24, mo.tipZ)), out = Math.max(0, Math.min(50, mo.tipX * 0.9f + mo.windY * 3));
		pose.pushPose();
		pose.translate(0, 0.3f * PX, -2.55f * PX);
		pose.mulPose(Axis.XP.rotationDegrees(-out));
		pose.mulPose(Axis.ZP.rotationDegrees(-side));
		mo.mesh("medallion", () -> pendant(t)).submit(sink, pose, light);
		pose.popPose();
	}

	private static Soft pendant(float t) {
		Soft m = new Soft(0);
		for (int k = -1; k <= 1; k += 2) {
			m.tube(new float[]{k * 3.1f, -0.2f, 0.2f, k * 2.2f, 2.1f, -0.1f, k * 0.9f, 4f, -0.25f, 0, 4.7f, -0.3f},
					new float[]{0.2f, 0.2f, 0.2f, 0.2f}, new int[]{0xFFD6DAE2, 0xFFA9AFBC, 0xFFD6DAE2, 0xFFFFFFFF}, 5, false);
		}
		float sh = 0.5f + 0.5f * s(t * 0.08);
		m.ball(0, 6.3f, -0.45f, 1.75f, 1.75f, 0.5f, 14, 6, false, (u, w) -> Cosmetics.alpha(Cosmetics.mix(0xFFB9C6DC, 0xFFFFFFFF, clamp01(1.4f - w * 1.6f)), 0.55f));
		float[][] star = new float[11][];
		for (int i = 0; i <= 10; i++) {
			float r = i % 2 == 0 ? 1.05f : 0.45f;
			star[i] = new float[]{s(i * Math.PI / 5) * r, 6.3f - c(i * Math.PI / 5) * r, -1.0f};
		}
		float[] mid = {0, 6.3f, -1.15f};
		for (int i = 0; i < 10; i++) {
			m.tri(mid, star[i], star[i + 1], Cosmetics.mix(0xFFDCE4F2, 0xFFFFFFFF, i % 2 == 0 ? sh : 1 - sh), true);
		}
		return m;
	}

	// ---------- Kitsune-Schweife ----------

	static void tails(Motion mo, ModelPart root, ModelPart body, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		mo.mesh("tails", () -> tails(mo, Motion.rotation(root, body), body)).submit(sink, pose, light);
	}

	private static Soft tails(Motion mo, Quaternionf q, ModelPart body) {
		Soft m = new Soft(0);
		for (int k = -2; k <= 2; k++) {
			int kk = k;
			Cloth cl = mo.cloth("tail" + k, () -> {
				int n = 8;
				float[] r = new float[n * 3];
				float len = 17 - Math.abs(kk) * 1.8f;
				for (int i = 0; i < n; i++) {
					float f = i / (float) (n - 1);
					double fan = kk * 0.42;
					float up = f * f * 0.95f + 0.1f * f - (f > 0.7f ? (f - 0.7f) * 0.5f : 0);
					r[i * 3] = kk * 0.45f + s(fan) * len * f * 0.85f;
					r[i * 3 + 1] = 10.4f - len * up * 0.72f * c(fan * 0.8);
					r[i * 3 + 2] = 2.6f + len * 0.62f * s(f * 2.05);
				}
				return new Cloth(1, n, r, Cloth.Body.BACK);
			});
			cl.stiff = 0.11f;
			cl.gravity = 0.16f;
			cl.windScale = 2.6f;
			cl.flutter = 2.6f;
			cl.flutterSpeed = 0.42f + 0.05f * k;
			cl.drag = 0.2f;
			cl.update(mo, q, body.x, body.y, body.z);
			int n = 14;
			float[] srf = cl.surface(1, n - 1);
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			for (int i = 0; i < n; i++) {
				float f = i / (float) (n - 1);
				System.arraycopy(srf, i * 2 * 6, p, i * 3, 3);
				r[i] = f > 0.985f ? 0.05f : 0.45f + 1.75f * (float) Math.pow(s(Math.PI * Math.pow(f, 0.8)), 0.75);
				col[i] = f < 0.66f ? Cosmetics.mix(0xFFFFFFFF, 0xFFE3E5EC, f) : Cosmetics.mix(0xFFE3E5EC, 0xFF1C1C23, clamp01((f - 0.66f) * 7));
			}
			m.tube(p, r, col, 7, false);
		}
		return m;
	}

	// ---------- Kopf ----------

	/** Fuchsmaske: gewoelbte, glatte Schale mit gemalten Augen, Stirnzeichen und Schnurrhaaren. u, v in -1..1. */
	private static float maskWidth(float v) {
		// oben breit, zum Kinn spitz
		return v < -0.15f ? 3.5f - 0.5f * (float) Math.pow(clamp01((-v - 0.15f) / 0.85f), 3) : 3.5f - 2.55f * (float) Math.pow((v + 0.15f) / 1.15f, 1.35);
	}

	private static float[] maskPoint(float u, float v) {
		float x = u * maskWidth(v), y = v * 3.7f;
		float snout = 2.3f * (float) Math.exp(-(x * x) / 1.5f - (v - 0.42f) * (v - 0.42f) / 0.1f);
		float eye = 0.3f * (float) Math.exp(-(Math.abs(x) - 1.6f) * (Math.abs(x) - 1.6f) / 0.5f - (v + 0.12f) * (v + 0.12f) / 0.02f);
		return new float[]{x, y, -5.75f + x * x * 0.13f + v * v * 0.35f - snout + eye};
	}

	private static int maskColour(float u, float v) {
		float x = u * maskWidth(v), y = v * 3.7f, ax = Math.abs(x);
		float lid = -0.42f - (ax - 1.6f) * 0.42f; // schraege Augen
		if (ax > 0.7f && ax < 2.6f && Math.abs(y - lid) < 0.32f * (1 - Math.abs(ax - 1.65f) / 1.0f) + 0.05f) {
			return INK;
		}
		if (ax > 0.6f && ax < 3.0f && y < lid && y > lid - 0.62f) {
			return 0xFFD2303F; // Lidstrich
		}
		if (ax < 0.34f && y > 1.05f && y < 1.5f) {
			return INK; // Nase
		}
		if (Math.abs(ax - 0.42f) < 0.2f && y > -3f && y < -1.6f || ax < 0.2f && y > -2.7f && y < -1.2f) {
			return 0xFFD2303F; // Stirnzeichen
		}
		if (ax > 1.3f && (Math.abs(y - 1.05f + ax * 0.12f) < 0.13f || Math.abs(y - 1.6f + ax * 0.12f) < 0.13f)) {
			return 0xFFD2303F; // Schnurrhaare
		}
		return Cosmetics.mix(WHITE, 0xFFD5D8E1, clamp01(v * 0.7f + 0.1f));
	}

	private static void mask(Soft m) {
		int gx = 28, gy = 30;
		for (int j = 0; j < gy; j++) {
			for (int i = 0; i < gx; i++) {
				float u0 = -1 + 2f * i / gx, u1 = -1 + 2f * (i + 1) / gx, v0 = -1 + 2f * j / gy, v1 = -1 + 2f * (j + 1) / gy;
				int col = maskColour((u0 + u1) / 2, (v0 + v1) / 2);
				m.quad(maskPoint(u0, v0), maskPoint(u1, v0), maskPoint(u1, v1), maskPoint(u0, v1), col, col, col, col, false);
			}
		}
		int rim = 0xFFB9BDC9;
		for (int k = 0; k < gy; k++) { // Rand mit Dicke
			float v0 = -1 + 2f * k / gy, v1 = -1 + 2f * (k + 1) / gy;
			for (int sd = -1; sd <= 1; sd += 2) {
				float[] p = maskPoint(sd, v0), q = maskPoint(sd, v1);
				m.quad(p, q, new float[]{q[0], q[1], q[2] + 0.55f}, new float[]{p[0], p[1], p[2] + 0.55f}, rim, rim, rim, rim, false);
			}
		}
		for (int k = 0; k < gx; k++) {
			float u0 = -1 + 2f * k / gx, u1 = -1 + 2f * (k + 1) / gx;
			for (int sd = -1; sd <= 1; sd += 2) {
				float[] p = maskPoint(u0, sd), q = maskPoint(u1, sd);
				m.quad(p, q, new float[]{q[0], q[1], q[2] + 0.55f}, new float[]{p[0], p[1], p[2] + 0.55f}, rim, rim, rim, rim, false);
			}
		}
		for (int sd = -1; sd <= 1; sd += 2) { // Ohren: Pyramiden mit rotem Innenohr
			float[] tip = {sd * 2.9f, -7.4f, -4.9f}, l = {sd * 0.75f, -3.5f, -5.5f}, r = {sd * 3.15f, -3.1f, -4.6f}, back = {sd * 1.9f, -3.3f, -4.2f}, mid = {sd * 1.95f, -3.4f, -5.7f};
			m.tri(l, mid, tip, WHITE, false).tri(mid, r, tip, 0xFFE2E4EB, false).tri(l, back, tip, 0xFFC9CCD6, false).tri(back, r, tip, 0xFFC9CCD6, false);
			m.tri(new float[]{sd * 1.35f, -3.7f, -5.72f}, new float[]{sd * 2.6f, -3.6f, -5.35f}, new float[]{sd * 2.65f, -6.2f, -5.22f}, 0xFFD2303F, false);
		}
	}

	static boolean hat(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		if (id.equals("kitsune_mask")) {
			// seitlich am Kopf getragen, wie auf einem Fest - das Gesicht bleibt frei
			pose.pushPose();
			pose.translate(0, -5.4f * PX, 0);
			pose.mulPose(Axis.YP.rotationDegrees(56));
			pose.mulPose(Axis.ZP.rotationDegrees(-9));
			pose.mulPose(Axis.XP.rotationDegrees(-10));
			if (maskSoft[Soft.style()] == null) {
				maskSoft[Soft.style()] = new Soft(0);
				mask(maskSoft[Soft.style()]);
			}
			maskSoft[Soft.style()].submit(sink, pose, light);
			pose.popPose();
			// Band um den Kopf
			Cosmetics.Mesh b = new Cosmetics.Mesh(light);
			b.add(-4.62f, -5.7f, -4.62f, 4.62f, -5.0f, 4.62f, 0xFFB3222F);
			b.submit(sink, pose);
			return true;
		}
		if (id.equals("astro_helmet")) {
			mo.mesh(id, () -> astro(t)).submit(sink, pose, light);
			return true;
		}
		return false;
	}

	private static Soft astro(float t) {
		Soft m = new Soft(0);
		float gl = s(t * 0.03) * 0.04f;
		m.dome(0, -4.1f, 0, 6.3f, 6.5f, 6.3f, 22, 12, 0.8f, false, (u, w) -> {
			// Spiegelung oben links, sonst fast unsichtbar
			float d = (float) Math.hypot((u - 0.68f - gl) * 2.4f, (w - 0.36f) * 1.7f);
			float shine = clamp01(1 - d * 3.2f), rim = clamp01((w - 0.84f) * 5);
			return Cosmetics.alpha(0xFFEAF2FF, 0.1f + 0.62f * shine + 0.25f * rim);
		});
		int n = 25;
		float[] p = new float[n * 3], r = new float[n];
		int[] c0 = new int[n], c1 = new int[n];
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / (n - 1);
			p[i * 3] = s(a) * 5f;
			p[i * 3 + 1] = 0.7f;
			p[i * 3 + 2] = c(a) * 5f;
			r[i] = 0.85f;
			c0[i] = i % 6 < 3 ? 0xFFF1F3F7 : 0xFFD4D8E0;
		}
		m.tube(p, r, c0, 8, false);
		float blink = clamp01(s(t * 0.14) * 4);
		m.tube(new float[]{5.4f, -5.2f, 0, 5.9f, -9.6f, 0}, new float[]{0.28f, 0.16f}, new int[]{0xFFC5CAD4, 0xFFF1F3F7}, 6, false);
		m.ball(5.95f, -10f, 0, 0.5f, 0.5f, 0.5f, 8, 5, true, (u, w) -> Cosmetics.mix(0xFF5A6272, 0xFFFFFFFF, blink));
		m.ball(5.5f, -4.6f, 0, 0.6f, 1.3f, 1.3f, 10, 6, false, (u, w) -> 0xFFE4E7ED);
		m.ball(-5.5f, -4.6f, 0, 0.6f, 1.3f, 1.3f, 10, 6, false, (u, w) -> 0xFFE4E7ED);
		return m;
	}

	// ---------- Schuhe ----------

	static boolean shoe(String id, Cosmetics.Mesh m, float t, int side) {
		if (!id.equals("glass_sneakers")) {
			return false;
		}
		m.add(-2.25f, 8.8f, -2.4f, 2.25f, 11.4f, 2.25f, 0xFFF3F4F7);
		m.add(-2.3f, 9.9f, -3.1f, 2.3f, 11.4f, 2.3f, 0xFFFFFFFF);
		m.add(-2.35f, 8.4f, -2.3f, 2.35f, 9.0f, 2.35f, 0xFF1B1B21);
		for (int i = 0; i < 3; i++) {
			m.add(-1.2f, 9.2f + i * 0.55f, -2.55f - i * 0.3f, 1.2f, 9.45f + i * 0.55f, -2.4f, 0xFF1B1B21); // Schnuerung
		}
		m.add(-2.36f, 9.8f, -0.9f, 2.36f, 10.5f, 1.4f, 0xFF1B1B21);
		float p = 0.5f + 0.5f * s(t * 0.12 + side);
		m.glow(-2.4f, 11.4f, -3.2f, 2.4f, 12.5f, 2.4f, Cosmetics.alpha(Cosmetics.mix(0xFFBFD2F2, 0xFFFFFFFF, p), 0.55f)); // Glassohle
		m.glow(-1.7f, 11.8f, -2.6f, 1.7f, 12.2f, 1.8f, 0xE6FFFFFF);
		return true;
	}

	// ---------- Koi-Aura ----------

	static void koi(Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		mo.mesh("koi", () -> koi(t)).submit(sink, pose, Cosmetics.FULL_BRIGHT);
	}

	private static Soft koi(float t) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int k = 0; k < 2; k++) {
			boolean dark = k == 1;
			int main = dark ? 0xFF1A1A21 : 0xFFF9FAFD, spot = dark ? 0xFFF9FAFD : 0xFF1A1A21;
			double head = t * 0.052 + k * Math.PI;
			int n = 13;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			for (int i = 0; i < n; i++) {
				float f = i / (float) (n - 1);
				// der Koerper folgt der Bahn des Kopfes und schlaengelt nach hinten staerker
				koiPath(p, i * 3, head - f * 0.72, t, k, 0.75f * f * s(t * 0.32 - f * 5));
				r[i] = f < 0.25f ? 0.55f + 2.6f * f : 1.2f * (1 - (f - 0.25f) * 1.18f);
				col[i] = i >= 3 && i <= 4 || i == 8 ? spot : i == 6 && !dark ? 0xFFD9404C : main;
			}
			r[0] = 0.2f;
			m.tube(p, r, col, 8, true);
			// Schwanz- und Seitenflossen
			float[] end = {p[36], p[37], p[38]}, a = new float[3], b = new float[3];
			float swing = s(t * 0.32 - 6) * 0.9f;
			koiPath(a, 0, head - 1.02, t, k, swing);
			koiPath(b, 0, head - 1.02, t, k, swing);
			a[1] -= 1.8f;
			b[1] += 1.8f;
			int fin = Cosmetics.alpha(main, 0.92f), tipC = Cosmetics.alpha(main, 0.25f);
			float[] notch = new float[3];
			koiPath(notch, 0, head - 0.84, t, k, swing * 0.6f);
			m.quad(end, end, a, notch, fin, fin, tipC, fin, true); // zwei Schleierflossen
			m.quad(end, end, b, notch, fin, fin, tipC, fin, true);
			for (int sd = -1; sd <= 1; sd += 2) {
				float[] o = {p[9], p[10], p[11]}, f1 = new float[3], f2 = new float[3];
				koiPath(f1, 0, head - 0.3, t, k, sd * (2.1f + 0.4f * s(t * 0.2)));
				koiPath(f2, 0, head - 0.42, t, k, sd * 1.4f);
				f1[1] += 0.8f;
				m.tri(o, f1, f2, fin, true);
			}
			// Lichtspur
			for (int i = 1; i <= 7; i++) {
				float[] q = new float[3];
				koiPath(q, 0, head - 1.0 - i * 0.13, t, k, 0);
				float al = 0.5f * (1 - i / 8f), sz = 0.28f * (1 - i / 10f);
				m.ball(q[0], q[1] + s(t * 0.1 + i) * 0.5f, q[2], sz, sz, sz, 5, 3, true, (u, w) -> Cosmetics.alpha(0xFFFFFFFF, al));
			}
		}
		return m;
	}

	private static void koiPath(float[] out, int o, double a, float t, int k, float side) {
		float r = 11.5f + side;
		out[o] = c(a) * r;
		out[o + 1] = 6 + 4.2f * s(a * 1.5 + k * 1.2) + s(t * 0.05 + k * 2);
		out[o + 2] = s(a) * r;
	}

	// ---------- Papier-Kranich ----------

	static void crane(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		float glide = clamp01(s(t * 0.035) * 3); // gleitet zwischendurch
		float flap = s(t * 0.38) * (1 - 0.8f * glide);
		pose.pushPose();
		pose.translate(0, (-2 - flap * 0.6f) * PX, 0);
		Soft m = new Soft(light);
		int a = 0xFFFDFDFE, b = 0xFFDADCE4, d = 0xFFBFC2CD;
		float[] top = {0, -1.3f, 0}, low = {0, 1.2f, 0}, fr = {0, -0.1f, -2}, bk = {0, -0.1f, 2}, l = {-1, 0.1f, 0}, r = {1, 0.1f, 0};
		m.tri(fr, l, low, b, false).tri(fr, r, low, d, false).tri(bk, l, low, d, false).tri(bk, r, low, b, false);
		m.tri(fr, l, top, a, false).tri(fr, r, top, b, false).tri(bk, l, top, b, false).tri(bk, r, top, a, false);
		// Hals und Kopf, Schwanz
		float[] n1 = {-0.35f, -0.3f, -1.4f}, n2 = {0.35f, -0.3f, -1.4f}, hd = {0, -4.3f, -3.7f}, nk = {0, 0.4f, -1.9f};
		m.tri(n1, hd, nk, a, false).tri(n2, hd, nk, b, false);
		float[] bill = {0, -3.4f, -5f}, hb = {0, -3.4f, -3.5f};
		m.tri(hd, bill, hb, 0xFFD2303F, false);
		float[] tl = {0, -3.6f, 4.6f}, t1 = {-0.35f, -0.3f, 1.4f}, t2 = {0.35f, -0.3f, 1.4f}, tk = {0, 0.4f, 1.9f};
		m.tri(t1, tl, tk, b, false).tri(t2, tl, tk, a, false);
		// Fluegel mit Knick: die Spitze folgt dem Schlag
		for (int sd = -1; sd <= 1; sd += 2) {
			double w1 = 0.35 + flap * 0.75, w2 = w1 + s(t * 0.38 - 0.9) * 0.6 * (1 - 0.8f * glide);
			float x1 = sd * (0.5f + 2.6f * c(w1)), y1 = -0.9f - 2.6f * s(w1);
			float x2 = x1 + sd * 3f * c(w2), y2 = y1 - 3f * s(w2);
			float[] a0 = {sd * 0.4f, -0.9f, -1.5f}, a1 = {sd * 0.4f, -0.9f, 1.5f}, m0 = {x1, y1, -1.35f}, m1 = {x1, y1, 1.1f}, tip = {x2, y2, 0.3f};
			m.quad(a0, m0, m1, a1, a, a, b, b, false);
			m.tri(m0, tip, m1, sd < 0 ? b : a, false);
		}
		m.submit(sink, pose);
		pose.popPose();
	}
}
