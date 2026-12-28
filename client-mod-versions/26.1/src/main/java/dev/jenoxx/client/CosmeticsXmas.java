package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

/** Weihnachts-Set: Zipfelmuetze, Umhang mit Pelz, Tannen-Fluegel, Zuckerstange, Stiefel, Gloeckchen, Lichterkette, Rentier. */
final class CosmeticsXmas {
	private static final float PX = 1f / 16f;
	private static final int RED = 0xFFC3182B, DEEP = 0xFF7E0C1A, SNOW = 0xFFF8FAFF, FUR = 0xFFDCE3EE, GOLD = 0xFFF4C542;
	/** Farben der Lichterketten. */
	private static final int[] BULBS = {0xFFFF3B45, 0xFFFFD24A, 0xFF46E07A, 0xFF4FB4FF, 0xFFFF7AD0};

	private CosmeticsXmas() {}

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
		float v = s(i * 127.1 + 11.7) * 43758.547f;
		return v - (float) Math.floor(v);
	}

	/** Blinkende Birne: nacheinander hell, dazwischen gedimmt. */
	private static int bulb(int i, float t) {
		float k = 0.55f + 0.45f * s(t * 0.11 + i * 1.9);
		return Cosmetics.mix(Cosmetics.mix(BULBS[Math.floorMod(i, BULBS.length)], 0xFF201418, 0.45f), Cosmetics.mix(BULBS[Math.floorMod(i, BULBS.length)], 0xFFFFFFFF, 0.35f), k);
	}

	private static void light(Soft m, float x, float y, float z, float r, int i, float t) {
		int col = bulb(i, t);
		m.ball(x, y, z, r, r * 1.15f, r, 7, 5, true, (u, w) -> Cosmetics.mix(Cosmetics.mix(col, 0xFFFFFFFF, 0.55f), col, w * 1.6f));
		m.ball(x, y, z, r * 1.9f, r * 1.9f, r * 1.9f, 7, 4, true, (u, w) -> Cosmetics.alpha(col, 0.16f));
	}

	/** Flauschiger Pelz-Wulst um ein abgerundetes Rechteck (halbe Breite hx, halbe Tiefe hz). */
	private static void fur(Soft m, float y, float hx, float hz, float thick, double square) {
		int n = 33;
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			int k = i % (n - 1);
			double a = k * Math.PI * 2 / (n - 1);
			p[i * 3] = Math.copySign((float) Math.pow(Math.abs(s(a)), square), s(a)) * hx;
			p[i * 3 + 1] = y + (rnd(k) - 0.5f) * thick * 0.18f;
			p[i * 3 + 2] = Math.copySign((float) Math.pow(Math.abs(c(a)), square), c(a)) * hz;
			r[i] = thick * (0.88f + 0.24f * rnd(k + 40));
			col[i] = Cosmetics.mix(SNOW, FUR, rnd(k + 90));
		}
		m.tube(p, r, col, 9, false);
	}

	// ---------- Muetze ----------

	static boolean hat(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, int light) {
		if (!id.equals("santa_hat")) {
			return false;
		}
		mo.mesh(id, () -> {
			Soft m = new Soft(0);
			fur(m, -7.1f, 4.55f, 4.55f, 1.15f, 0.5);
			// der Zipfel haengt durch sein Gewicht zur Seite und schwingt mit
			float bx = 0.62f + mo.tipZ * 0.035f, bz = 0.55f - mo.tipX * 0.035f;
			float l = Math.max(0.25f, (float) Math.hypot(bx, bz));
			bx = Math.max(-0.75f, Math.min(0.75f, bx / l));
			bz /= l;
			float bend = 2.45f + Math.min(0.5f, l * 0.2f);
			int n = 12;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			float x = 0, y = -7.3f, z = 0;
			for (int i = 0; i < n; i++) {
				float f = i / (float) (n - 1);
				p[i * 3] = x;
				p[i * 3 + 1] = y;
				p[i * 3 + 2] = z;
				r[i] = i == 0 ? 4.95f : 0.72f + 4.1f * (float) Math.pow(1 - f, 0.92) + 0.14f * s(i * 2.2);
				col[i] = Cosmetics.mix(Cosmetics.mix(RED, 0xFFE8475A, 0.25f + 0.25f * s(i * 2.2)), DEEP, i < 2 ? 0.35f : f * 0.25f);
				double a = bend * Math.pow(f, 0.85);
				float step = 1.28f;
				x += s(a) * bx * step;
				z += s(a) * bz * step;
				y -= c(a) * step;
			}
			m.tube(p, r, col, 14, false);
			int e = (n - 1) * 3;
			m.ball(p[e] + bx * 0.4f, p[e + 1] + 0.9f, p[e + 2] + bz * 0.4f, 1.55f, 1.5f, 1.55f, 12, 8, false,
					(u, w) -> Cosmetics.mix(SNOW, FUR, rnd((int) (u * 12) * 7 + (int) (w * 8))));
			return m;
		}).submit(sink, pose, light);
		return true;
	}

	// ---------- Umhang ----------

	static boolean isCape(String id) {
		return id.equals("santa_cape");
	}

	static Soft cape(float[] srf, int gx, int gy, float t) {
		Soft m = new Soft(0);
		int w = gx + 1;
		int[] out = new int[w * (gy + 1)];
		for (int k = 0; k < out.length; k++) {
			float nx = srf[k * 6 + 3], ny = srf[k * 6 + 4], nz = srf[k * 6 + 5], v = (k / w) / (float) gy;
			// Samt: am flachen Blickwinkel heller, in den Falten dunkel
			float sheen = clamp01(Math.abs(nx) * 1.5f), top = clamp01(nx * 0.4f - ny * 0.55f + nz * 0.7f);
			out[k] = Cosmetics.mix(Cosmetics.mix(DEEP, RED, 0.35f + 0.65f * top), 0xFFEF5566, sheen * 0.3f + 0.08f * (1 - v));
		}
		for (int j = 0; j < gy; j++) {
			for (int i = 0; i < gx; i++) {
				int k = j * w + i, d = k + w;
				m.at(srf, k, 0.28f, false, out[k], false).at(srf, d, 0.28f, false, out[d], false)
						.at(srf, d + 1, 0.28f, false, out[d + 1], false).at(srf, k + 1, 0.28f, false, out[k + 1], false);
				m.at(srf, k, -0.28f, true, 0xFF4D0912, false).at(srf, k + 1, -0.28f, true, 0xFF4D0912, false)
						.at(srf, d + 1, -0.28f, true, 0xFF4D0912, false).at(srf, d, -0.28f, true, 0xFF4D0912, false);
			}
		}
		// Pelz an beiden Seiten, unten und am Kragen
		hem(m, srf, 0, w, gy + 1, 0.62f, 3);
		hem(m, srf, gx, w, gy + 1, 0.62f, 50);
		hem(m, srf, gy * w, 1, gx + 1, 0.85f, 90);
		hem(m, srf, 0, 1, gx + 1, 0.9f, 130);
		// goldene Schneeflocke
		float glint = 0.5f + 0.5f * s(t * 0.07);
		int gold = Cosmetics.mix(GOLD, 0xFFFFF3C4, glint);
		for (int a = 0; a < 6; a++) {
			double an = a * Math.PI / 3;
			line(m, srf, gx, gy, 0, 0, s(an) * 3f, c(an) * 3f, 0.2f, gold);
			for (int sd = -1; sd <= 1; sd += 2) {
				for (int q = 0; q < 2; q++) {
					float o = 1.25f + q * 0.8f, len = 1.05f - q * 0.3f;
					double b = an + sd * 0.95;
					line(m, srf, gx, gy, s(an) * o, c(an) * o, s(an) * o + s(b) * len, c(an) * o + c(b) * len, 0.15f, gold);
				}
			}
		}
		return m;
	}

	private static void hem(Soft m, float[] srf, int first, int step, int n, float thick, int seed) {
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			System.arraycopy(srf, (first + i * step) * 6, p, i * 3, 3);
			r[i] = thick * (0.85f + 0.3f * rnd(seed + i));
			col[i] = Cosmetics.mix(SNOW, FUR, rnd(seed + 200 + i));
		}
		m.tube(p, r, col, 7, false);
	}

	/** Punkt auf dem Umhang; x, y in Pixeln ab der Mitte des Motivs. */
	private static float[] on(float[] srf, int gx, int gy, float x, float y) {
		float u = clamp01(0.5f + x / 10f) * gx, v = clamp01(0.42f + y / 16f) * gy;
		int i = Math.min(gx - 1, (int) u), j = Math.min(gy - 1, (int) v), w = gx + 1;
		u -= i;
		v -= j;
		float[] o = new float[3];
		for (int k = 0; k < 3; k++) {
			float q = 0;
			for (int n = 0; n < 4; n++) {
				int id = ((j + n / 2) * w + i + n % 2) * 6;
				q += (srf[id + k] + srf[id + k + 3] * 0.36f) * (n % 2 == 0 ? 1 - u : u) * (n < 2 ? 1 - v : v);
			}
			o[k] = q;
		}
		return o;
	}

	private static void line(Soft m, float[] srf, int gx, int gy, float x0, float y0, float x1, float y1, float half, int col) {
		float dx = x1 - x0, dy = y1 - y0, l = Math.max(0.01f, (float) Math.hypot(dx, dy)), nx = -dy / l * half, ny = dx / l * half;
		int o = (Math.round(clamp01(0.42f + y0 / 16f) * gy) * (gx + 1) + Math.round(clamp01(0.5f + x0 / 10f) * gx)) * 6 + 3;
		for (int k = 0; k < 4; k++) {
			float e = k == 0 || k == 3 ? 0 : 1, sd = k < 2 ? 1 : -1;
			float[] p = on(srf, gx, gy, x0 + (x1 - x0) * e + nx * sd, y0 + (y1 - y0) * e + ny * sd);
			m.corner(p[0], p[1], p[2], srf[o], srf[o + 1], srf[o + 2], col, true);
		}
	}

	// ---------- Fluegel ----------

	/** Tannenzweige statt Federn: Nadeln, Schnee obenauf und blinkende Lichter. */
	static boolean wings(String id, Motion mo, WingPhysics.State st, PoseStack pose, Cosmetics.Sink sink, float t, boolean hasCape, int light) {
		if (!id.equals("fir_wings")) {
			return false;
		}
		float spread = clamp01(st.spread);
		float[] len = {15.5f, 17.5f, 16.5f, 13.5f, 10f};
		for (int side = -1; side <= 1; side += 2) {
			float open = st.back() - side * st.turn;
			pose.pushPose();
			pose.translate(side * (hasCape ? 4.4f : 1.3f) * PX, 3f * PX, (hasCape ? 3.8f : 2.8f) * PX);
			pose.mulPose(Axis.YP.rotationDegrees(-side * open));
			pose.mulPose(Axis.ZP.rotationDegrees(-side * st.up()));
			pose.scale(side, 1, 1);
			mo.mesh(id, () -> {
				Soft m = new Soft(0);
				for (int i = 0; i < len.length; i++) {
					double a = Math.toRadians(-62 + i * (18 + 9 * spread) + 5 * s(st.phase - i * 0.5f) * st.amp);
					bough(m, c(a), s(a), len[i], 3.8f * st.amp * c(st.phase - 0.4f - i * 0.35f) + st.liftV * 0.7f, 0.3f * i, t, i);
				}
				return m;
			}).submit(sink, pose, light);
			pose.popPose();
		}
		return true;
	}

	private static void bough(Soft m, float dx, float dy, float len, float lag, float z0, float t, int index) {
		int n = 15;
		float qx = -dy, qy = dx;
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int k = 0; k < n; k++) {
			float f = k / (float) (n - 1);
			p[k * 3] = 1 + dx * len * f;
			p[k * 3 + 1] = dy * len * f + f * f * 2.6f;
			p[k * 3 + 2] = z0 + lag * f * f;
			r[k] = 0.34f * (1 - 0.7f * f);
			col[k] = 0xFF5B3A22;
		}
		m.tube(p, r, col, 5, false);
		for (int k = 0; k < n; k++) {
			float f = k / (float) (n - 1), nl = (k == n - 1 ? 1.6f : 2.5f) * (1.05f - 0.55f * f) * (0.85f + 0.3f * rnd(index * 40 + k));
			float x = p[k * 3], y = p[k * 3 + 1], z = p[k * 3 + 2];
			for (int sd = -1; sd <= 1; sd += 2) {
				for (int q = -1; q <= 1; q++) { // drei Nadeln je Seite, auch nach vorn und hinten
					float fw = 1.5f + 0.35f * q, tx = x + dx * fw + qx * sd * nl, ty = y + dy * fw + qy * sd * nl, tz = z + q * 0.85f;
					int g = Cosmetics.mix(0xFF1C5A33, 0xFF3F9A55, rnd(index * 90 + k * 6 + q + sd));
					boolean up = qy * sd < -0.2f; // obere Seite: Schnee auf den Spitzen
					int tip = up ? SNOW : Cosmetics.mix(g, 0xFF8FD39B, 0.45f);
					m.quad(new float[]{x - dx * 0.42f, y - dy * 0.42f, z}, new float[]{tx, ty, tz}, new float[]{tx + dx * 0.1f, ty + dy * 0.1f, tz},
							new float[]{x + dx * 0.42f, y + dy * 0.42f, z}, g, tip, tip, g, false);
				}
			}
			if (k % 2 == 1 && k > 1) { // Schneehaeubchen
				float sz = 0.62f * (1.1f - 0.5f * f);
				m.ball(x + 0.1f, y - 0.42f, z, sz * 1.5f, sz * 0.62f, sz * 1.1f, 7, 4, false, (u, w) -> Cosmetics.mix(SNOW, 0xFFC9D8EE, w));
			}
			if (k == 4 || k == 8 || k == 12) {
				light(m, x, y + 1.05f, z + 0.1f, 0.5f, index * 3 + k / 4, t);
			}
		}
		light(m, p[n * 3 - 3] + dx * 0.9f, p[n * 3 - 2] + dy * 0.9f, p[n * 3 - 1], 0.58f, index + 7, t);
	}

	// ---------- Zuckerstange ----------

	/** Realistisch und Minecraft-Stil. */
	private static final Soft[] cane = new Soft[2];

	/** In der leeren Hand getragen; haelt der Spieler etwas, steckt sie aussen am Arm. */
	static boolean armband(String id, int entityId, PoseStack pose, Cosmetics.Sink sink, int light) {
		if (!id.equals("candy_cane")) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		boolean busy = entityId >= 0 && mc.level != null && mc.level.getEntity(entityId) instanceof LivingEntity le && !le.getMainHandItem().isEmpty();
		if (cane[Soft.style()] == null) {
			cane[Soft.style()] = cane();
		}
		pose.pushPose();
		if (busy) {
			pose.translate(-3.75f * PX, 5f * PX, 0.2f * PX);
			pose.mulPose(Axis.XP.rotationDegrees(-8));
			pose.scale(0.62f, 0.62f, 0.62f);
		} else {
			pose.translate(-1f * PX, 9.7f * PX, -0.6f * PX);
			pose.mulPose(Axis.XP.rotationDegrees(62));
		}
		cane[Soft.style()].submit(sink, pose, light);
		pose.popPose();
		return true;
	}

	/** Stab nach oben (-y) mit Haken nach vorn (-z), rot-weiss gedreht. */
	private static Soft cane() {
		Soft m = new Soft(0);
		int n = 44, sides = 12;
		float[] py = new float[n + 1], pz = new float[n + 1], ty = new float[n + 1], tz = new float[n + 1];
		float straight = 12.5f, hook = 2.5f, total = straight + hook * 3.5f;
		for (int i = 0; i <= n; i++) {
			float d = total * i / n;
			if (d < straight) {
				py[i] = 5 - d;
				ty[i] = -1;
			} else {
				double a = (d - straight) / hook;
				py[i] = 5 - straight - s(a) * hook;
				pz[i] = -hook + c(a) * hook;
				ty[i] = -c(a);
				tz[i] = -s(a);
			}
		}
		for (int i = 0; i < n; i++) {
			for (int k = 0; k < sides; k++) {
				float turn = k / (float) sides + total * i / n * 0.27f;
				float q = (turn * 2) % 1f;
				int col = q < 0.44f ? 0xFFD9182E : q > 0.72f && q < 0.8f ? 0xFFE98A94 : 0xFFFDFDFE;
				for (int e = 0; e < 4; e++) {
					int ii = i + (e >= 2 ? 1 : 0), kk = k + (e == 1 || e == 2 ? 1 : 0);
					double a = kk * Math.PI * 2 / sides;
					float nx = c(a), in = s(a), ny = -tz[ii] * in, nz = ty[ii] * in;
					float r = 0.82f;
					m.corner(nx * r, py[ii] + ny * r, pz[ii] + nz * r, nx, ny, nz, col, false);
				}
			}
		}
		for (int e = 0; e <= n; e += n) { // runde Enden
			m.ball(0, py[e], pz[e], 0.81f, 0.81f, 0.81f, 10, 6, false, (u, w) -> 0xFFFDFDFE);
		}
		return m;
	}

	// ---------- Stiefel ----------

	/** Realistisch und Minecraft-Stil. */
	private static final Soft[] boot = new Soft[2];

	static boolean shoe(String id, PoseStack pose, Cosmetics.Sink sink, int light) {
		if (!id.equals("santa_boots")) {
			return false;
		}
		int lea = 0xFF1B1B20, sole = 0xFF0C0C0F;
		Cosmetics.Mesh b = new Cosmetics.Mesh(light);
		b.add(-2.25f, 7f, -2.3f, 2.25f, 11.6f, 2.3f, lea);
		b.add(-2.3f, 11.5f, -3.5f, 2.3f, 12.3f, 2.4f, sole);
		b.add(-2.32f, 8.9f, -2.38f, 2.32f, 9.7f, 2.36f, 0xFF3A2416);
		b.submit(sink, pose);
		if (boot[Soft.style()] == null) {
			boot[Soft.style()] = new Soft(0);
			fur(boot[Soft.style()], 6.7f, 2.3f, 2.3f, 0.95f, 0.45);
			boot[Soft.style()].ball(0, 11.3f, -2.1f, 2.2f, 1.9f, 1.75f, 14, 8, false, (u, w) -> Cosmetics.mix(0xFF4A4A56, 0xFF17171C, w * 2.6f)); // runde Kappe
			for (int k = 0; k < 4; k++) { // goldene Schnalle
				float x0 = k == 0 ? -0.95f : k == 1 ? 0.65f : -0.95f, x1 = k == 0 ? -0.65f : 0.95f, y0 = k == 3 ? 9.9f : 8.6f, y1 = k == 2 ? 8.9f : 10.2f;
				float z = -2.48f;
				boot[Soft.style()].quad(new float[]{x0, y0, z}, new float[]{x1, y0, z}, new float[]{x1, y1, z}, new float[]{x0, y1, z}, 0xFFFFE08A, GOLD, 0xFFC9942A, GOLD, true);
			}
		}
		boot[Soft.style()].submit(sink, pose, light);
		return true;
	}

	// ---------- Gloeckchen ----------

	/** Realistisch und Minecraft-Stil. */
	private static final Soft[] bow = new Soft[2];

	static boolean neck(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		if (!id.equals("jingle_bell")) {
			return false;
		}
		if (bow[Soft.style()] == null) {
			bow[Soft.style()] = bow();
		}
		bow[Soft.style()].submit(sink, pose, light);
		float side = Math.max(-32, Math.min(32, mo.tipZ * 1.3f)), out = Math.max(0, Math.min(55, mo.tipX + mo.windY * 3.5f));
		pose.pushPose();
		pose.translate(0, 1.3f * PX, -3.4f * PX);
		pose.mulPose(Axis.XP.rotationDegrees(-out));
		pose.mulPose(Axis.ZP.rotationDegrees(-side));
		mo.mesh(id, () -> {
			Soft m = new Soft(0);
			float gl = 0.3f + 0.08f * s(t * 0.05);
			m.ball(0, 1.75f, 0, 1.35f, 1.35f, 1.35f, 16, 10, false, (u, w) -> {
				float d = (float) Math.hypot((u - 0.62f) * 2.6f, w - gl);
				int base = Cosmetics.mix(0xFFFFDF7A, 0xFFB97A16, clamp01(w * 1.25f - 0.1f));
				return Cosmetics.mix(base, 0xFFFFFFFF, clamp01(1 - d * 5));
			});
			float[] p = new float[17 * 3], r = new float[17];
			int[] col = new int[17];
			for (int i = 0; i < 17; i++) {
				p[i * 3] = s(i * Math.PI / 8) * 1.36f;
				p[i * 3 + 1] = 1.85f;
				p[i * 3 + 2] = c(i * Math.PI / 8) * 1.36f;
				r[i] = 0.14f;
				col[i] = 0xFFFFEFB0;
			}
			m.tube(p, r, col, 5, false);
			m.quad(new float[]{-0.7f, 2.45f, -1.2f}, new float[]{0.7f, 2.45f, -1.2f}, new float[]{0.6f, 2.72f, -1.05f}, new float[]{-0.6f, 2.72f, -1.05f},
					0xFF3A2407, 0xFF3A2407, 0xFF3A2407, 0xFF3A2407, false);
			m.tube(new float[]{0, 0.5f, 0, 0, 0, 0}, new float[]{0.3f, 0.22f}, new int[]{GOLD, 0xFFC9942A}, 6, false);
			return m;
		}).submit(sink, pose, light);
		pose.popPose();
		return true;
	}

	private static Soft bow() {
		Soft m = new Soft(0);
		int n = 31;
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / (n - 1);
			p[i * 3] = Math.copySign((float) Math.pow(Math.abs(s(a)), 0.7), s(a)) * 4.2f;
			p[i * 3 + 1] = 0.45f + c(a) * 0.4f;
			p[i * 3 + 2] = -Math.copySign((float) Math.pow(Math.abs(c(a)), 0.7), c(a)) * 2.75f;
			r[i] = 0.55f;
			col[i] = i % 4 < 2 ? RED : 0xFFD32A3D;
		}
		m.tube(p, r, col, 7, false);
		for (int sd = -1; sd <= 1; sd += 2) {
			// Schlaufe und Band-Ende
			m.tube(new float[]{0, 0.9f, -3.3f, sd * 1.5f, -0.2f, -3.6f, sd * 3f, 0.1f, -3.5f, sd * 3.1f, 1.4f, -3.4f, sd * 1.6f, 1.7f, -3.5f, 0, 1, -3.3f},
					new float[]{0.3f, 0.6f, 0.68f, 0.68f, 0.6f, 0.3f}, new int[]{DEEP, RED, 0xFFE0455A, RED, 0xFFB01526, DEEP}, 7, false);
			m.quad(new float[]{sd * 0.2f, 1.2f, -3.35f}, new float[]{sd * 1.2f, 1.1f, -3.3f}, new float[]{sd * 2.6f, 4.3f, -2.9f}, new float[]{sd * 1.3f, 4.5f, -2.95f},
					DEEP, RED, 0xFFE0455A, RED, false);
		}
		m.ball(0, 1f, -3.55f, 0.75f, 0.7f, 0.5f, 10, 6, false, (u, w) -> Cosmetics.mix(0xFFE0455A, DEEP, w));
		return m;
	}

	// ---------- Aura: Lichterkette, Schnee und Geschenke ----------

	static boolean aura(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		if (!id.equals("christmas_lights")) {
			return false;
		}
		mo.mesh(id, () -> {
			Soft m = new Soft(Cosmetics.FULL_BRIGHT);
			int n = 61;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			for (int i = 0; i < n; i++) {
				float f = i / (float) (n - 1);
				double a = f * Math.PI * 5 + t * 0.025;
				float rad = 10.5f - 1.8f * s(f * Math.PI) + 0.35f * s(t * 0.06 + f * 14);
				p[i * 3] = c(a) * rad;
				p[i * 3 + 1] = 22 - f * 20 + 0.45f * s(i * Math.PI / 2) + 0.5f * s(t * 0.05 + f * 9);
				p[i * 3 + 2] = s(a) * rad;
				r[i] = 0.13f * Math.min(1, Math.min(i, n - 1 - i) * 0.5f + 0.2f);
				col[i] = 0xFF1E6B3A;
			}
			m.tube(p, r, col, 4, false);
			for (int i = 2; i < n - 1; i += 3) {
				light(m, p[i * 3], p[i * 3 + 1] + 0.62f, p[i * 3 + 2], 0.46f, i / 3, t);
			}
			for (int i = 0; i < 26; i++) { // sanfter Schneefall
				float life = (t * (0.006f + 0.004f * rnd(i)) + rnd(i + 60)) % 1f;
				double a = rnd(i + 20) * Math.PI * 2 + 0.5 * s(t * 0.03 + i);
				float rad = 5 + 9 * rnd(i + 40), sz = (0.16f + 0.16f * rnd(i + 80)) * Math.min(1, Math.min(life, 1 - life) * 7);
				m.ball(c(a) * rad, -11 + life * 34, s(a) * rad, sz, sz, sz, 5, 3, true, (u, w) -> 0xF0FFFFFF);
			}
			return m;
		}).submit(sink, pose, Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 3; i++) { // Geschenke
			double a = t * 0.03 + i * Math.PI * 2 / 3;
			pose.pushPose();
			pose.translate(c(a) * 13.5f * PX, (7 + 3 * s(t * 0.05 + i * 2.1)) * PX, s(a) * 13.5f * PX);
			pose.mulPose(Axis.YP.rotationDegrees(t * 2.2f + i * 40));
			pose.mulPose(Axis.ZP.rotationDegrees(12 * s(t * 0.06 + i)));
			int paper = i == 0 ? 0xFFC3182B : i == 1 ? 0xFF1F7A43 : 0xFFF2F4FA, band = i == 2 ? 0xFFC3182B : GOLD;
			Cosmetics.Mesh g = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
			g.add(-1.3f, -1f, -1.3f, 1.3f, 1.3f, 1.3f, Cosmetics.mix(paper, 0xFF000000, 0.12f));
			g.add(-1.45f, -1.5f, -1.45f, 1.45f, -0.8f, 1.45f, paper);
			g.add(-0.3f, -1.55f, -1.5f, 0.3f, 1.35f, 1.5f, band).add(-1.5f, -1.55f, -0.3f, 1.5f, 1.35f, 0.3f, band);
			g.submit(sink, pose);
			Soft b = new Soft(Cosmetics.FULL_BRIGHT);
			for (int sd = -1; sd <= 1; sd += 2) {
				b.tube(new float[]{0, -1.6f, 0, sd * 0.6f, -2.5f, 0, sd * 1.25f, -2.2f, 0, sd * 0.7f, -1.7f, 0, 0, -1.6f, 0.02f},
						new float[]{0.14f, 0.26f, 0.28f, 0.24f, 0.14f}, new int[]{band, band, band, band, band}, 5, true);
			}
			b.submit(sink, pose);
			pose.popPose();
		}
		return true;
	}

	// ---------- Rentier ----------

	static void reindeer(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		int coat = 0xFF9A6540, dark = 0xFF5E3A22, belly = 0xFFE4CBAE;
		float gait = t * 0.3f, hop = Math.abs(s(gait)) * 0.45f, nod = s(gait * 2) * 0.12f;
		float y = -2.4f - hop;
		m.ball(0, y, 0.6f, 1.65f, 1.6f, 2.7f, 14, 10, false, (u, w) -> w > 0.72f ? belly : Cosmetics.mix(0xFFB37B50, coat, w * 1.6f));
		m.ball(0, y - 0.7f, 3.35f, 0.6f, 0.7f, 0.6f, 8, 6, false, (u, w) -> SNOW); // Stummelschwanz
		// Beine laufen in der Luft
		for (int k = 0; k < 4; k++) {
			int sd = k % 2 == 0 ? -1 : 1;
			boolean front = k < 2;
			float sw = s(gait + (k == 0 || k == 3 ? 0 : Math.PI)) * 0.75f, z = front ? -1.2f : 2.3f;
			float kx = sd * 0.95f, ky = y + 2.3f, kz = z + sw * 1.1f, fy = ky + 1.9f - Math.max(0, sw) * 0.5f, fz = kz + sw * 1.2f + (front ? 0.2f : -0.2f);
			m.tube(new float[]{kx, y + 0.7f, z, kx, ky, kz, kx, fy, fz}, new float[]{0.62f, 0.42f, 0.36f}, new int[]{coat, coat, dark}, 7, false);
			m.ball(kx, fy + 0.15f, fz, 0.46f, 0.4f, 0.5f, 8, 5, false, (u, w) -> 0xFF2A1A10);
		}
		// Hals, Kopf, Ohren
		float hy = y - 3.5f + nod, hz = -2.9f;
		m.tube(new float[]{0, y - 0.5f, -1.2f, 0, y - 2f, -2.1f, 0, hy + 0.3f, hz + 0.3f}, new float[]{1.15f, 0.9f, 0.85f}, new int[]{coat, coat, coat}, 9, false);
		m.ball(0, hy, hz, 1.2f, 1.15f, 1.35f, 12, 9, false, (u, w) -> Cosmetics.mix(0xFFB37B50, coat, w * 1.5f));
		m.ball(0, hy + 0.35f, hz - 1.35f, 0.78f, 0.7f, 0.95f, 10, 7, false, (u, w) -> belly);
		float glow = 0.6f + 0.4f * s(t * 0.16);
		m.ball(0, hy + 0.1f, hz - 2.3f, 0.5f, 0.48f, 0.45f, 10, 7, true, (u, w) -> Cosmetics.mix(Cosmetics.mix(0xFFC41220, 0xFFFF4A52, glow), 0xFFFFFFFF, clamp01(0.7f - w * 2.2f)));
		m.ball(0, hy + 0.1f, hz - 2.3f, 1.1f, 1.1f, 1.1f, 9, 6, true, (u, w) -> Cosmetics.alpha(0xFFFF3B45, 0.1f + 0.14f * glow));
		boolean blink = t % 90 < 4;
		for (int sd = -1; sd <= 1; sd += 2) {
			m.ball(sd * 0.78f, hy - 0.2f, hz - 0.98f, 0.27f, blink ? 0.06f : 0.34f, 0.2f, 8, 6, false, (u, w) -> 0xFF17110D);
			if (!blink) {
				m.ball(sd * 0.82f, hy - 0.32f, hz - 1.15f, 0.1f, 0.1f, 0.08f, 5, 4, true, (u, w) -> 0xFFFFFFFF);
			}
			float flick = s(t * 0.09 + sd) > 0.93f ? 0.35f : 0;
			m.tube(new float[]{sd * 0.9f, hy - 0.6f, hz + 0.3f, sd * 1.7f, hy - 1f - flick, hz + 0.45f, sd * 2.25f, hy - 0.95f - flick, hz + 0.5f},
					new float[]{0.3f, 0.45f, 0.08f}, new int[]{coat, 0xFFC99A78, coat}, 6, false);
			// Geweih mit Lichtern
			float ax = sd * 0.55f, ay = hy - 1f, az = hz + 0.25f;
			int horn = 0xFFD9BC92;
			m.tube(new float[]{ax, ay, az, sd * 1.25f, ay - 1.3f, az + 0.35f, sd * 1.85f, ay - 2.6f, az + 0.1f, sd * 1.7f, ay - 3.7f, az - 0.35f},
					new float[]{0.27f, 0.24f, 0.2f, 0.09f}, new int[]{dark, horn, horn, SNOW}, 6, false);
			m.tube(new float[]{sd * 1.2f, ay - 1.2f, az + 0.3f, sd * 1.35f, ay - 2f, az - 0.9f}, new float[]{0.2f, 0.08f}, new int[]{horn, SNOW}, 5, false);
			m.tube(new float[]{sd * 1.75f, ay - 2.3f, az + 0.15f, sd * 2.75f, ay - 3f, az + 0.3f}, new float[]{0.18f, 0.08f}, new int[]{horn, SNOW}, 5, false);
			light(m, sd * 1.72f, ay - 3.95f, az - 0.4f, 0.27f, sd + 2, t);
			light(m, sd * 2.9f, ay - 3.15f, az + 0.32f, 0.25f, sd + 5, t);
		}
		// roter Schal mit wehendem Ende
		int n = 17;
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / (n - 1);
			p[i * 3] = s(a) * 1.05f;
			p[i * 3 + 1] = y - 1.7f + c(a) * 0.45f;
			p[i * 3 + 2] = -1.95f - c(a) * 0.9f;
			r[i] = 0.42f;
			col[i] = i % 4 < 2 ? RED : SNOW;
		}
		m.tube(p, r, col, 7, false);
		float[] sp = new float[6 * 3], sr = new float[6];
		int[] sc = new int[6];
		for (int i = 0; i < 6; i++) {
			sp[i * 3] = 1f + i * 0.32f;
			sp[i * 3 + 1] = y - 1.7f + s(t * 0.28 - i * 0.9) * 0.18f * i;
			sp[i * 3 + 2] = -1.6f + i * 0.75f;
			sr[i] = 0.4f;
			sc[i] = i % 2 == 0 ? RED : SNOW;
		}
		m.tube(sp, sr, sc, 6, false);
		// Sternenstaub hinter den Hufen
		for (int i = 0; i < 8; i++) {
			float life = (t * 0.03f + i / 8f) % 1f, sz = 0.24f * (1 - life);
			m.ball((rnd(i) - 0.5f) * 2.6f, y + 3.4f + life * 1.8f, 1.5f + life * 7, sz, sz, sz, 5, 3, true, (u, w) -> Cosmetics.alpha(0xFFFFE9A8, 1 - life));
		}
		m.submit(sink, pose);
	}
}
