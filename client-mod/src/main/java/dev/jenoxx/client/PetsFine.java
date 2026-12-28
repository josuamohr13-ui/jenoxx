package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Runde, weiche Fassungen der klassischen Haustiere, Schuhe und Baender. */
final class PetsFine {
	private static final float PX = 1f / 16f, TAU = (float) (Math.PI * 2), PI = (float) Math.PI;

	private PetsFine() {}

	private static float cos(float a) {
		return (float) Math.cos(a);
	}

	private static float sin(float a) {
		return (float) Math.sin(a);
	}

	private static float wave(float t, float speed) {
		return (float) Math.sin(t * speed);
	}

	/** Potenz ohne NaN bei winzigen negativen Zahlen (sin(PI)). */
	private static float pow(float v, float e) {
		return (float) Math.pow(Math.max(0, v), e);
	}

	/** Weiche Linie durch drei Punkte (Mund, geschlossenes Auge): b liegt auf der Mitte. */
	private static void arc(Soft m, float r, int c, float ax, float ay, float az, float bx, float by, float bz, float dx, float dy, float dz) {
		int n = 9;
		float[] p = new float[n * 3], rr = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			float k = i / (n - 1f), a = (1 - k) * (1 - 2 * k), b = 4 * k * (1 - k), d = k * (2 * k - 1);
			p[i * 3] = ax * a + bx * b + dx * d;
			p[i * 3 + 1] = ay * a + by * b + dy * d;
			p[i * 3 + 2] = az * a + bz * b + dz * d;
			rr[i] = r * (i == 0 || i == n - 1 ? 0.5f : 1);
			col[i] = c;
		}
		m.tube(p, rr, col, 7, false);
	}

	private static int mix(int a, int b, float k) {
		return Cosmetics.mix(a, b, Math.max(0, Math.min(1, k)));
	}

	private static int alpha(int c, float k) {
		return c & 0xFFFFFF | Math.round((c >>> 24) * Math.max(0, Math.min(1, k))) << 24;
	}

	private static boolean blink(float t, int seed) {
		return (t + seed * 13) % 80 < 3;
	}

	// ---- Formen ----

	private interface Shape {
		/** Punkt bei u (rundherum 0..1) und w (0..1). */
		void at(float u, float w, float[] out);
	}

	/** Beliebige glatte Flaeche; Normalen zeigen vom Punkt (cx, cy, cz) weg. */
	private static void surf(Soft m, int around, int rows, float cx, float cy, float cz, boolean glow, Shape shape, Soft.Colour col) {
		around = Soft.fine(around, 8);
		rows = Soft.fine(rows, 4);
		int line = around + 1;
		float[][] p = new float[(rows + 1) * line][6];
		for (int j = 0; j <= rows; j++) {
			for (int i = 0; i <= around; i++) {
				shape.at(i / (float) around, j / (float) rows, p[j * line + i]);
			}
		}
		float[] first = p[line], last = p[line + around];
		boolean closed = Math.abs(first[0] - last[0]) + Math.abs(first[1] - last[1]) + Math.abs(first[2] - last[2]) < 0.01f;
		for (int j = 0; j <= rows; j++) {
			for (int i = 0; i <= around; i++) {
				float[] o = p[j * line + i];
				// an den Polen fallen alle Punkte einer Reihe zusammen: Richtung von der Reihe daneben nehmen
				int row = j == 0 ? 1 : j == rows ? rows - 1 : j;
				float[] e = p[row * line + (i < around ? i + 1 : closed ? 1 : i)], w = p[row * line + (i > 0 ? i - 1 : closed ? around - 1 : 0)];
				float[] n = p[Math.min(rows, j + 1) * line + i], q = p[Math.max(0, j - 1) * line + i];
				float ux = e[0] - w[0], uy = e[1] - w[1], uz = e[2] - w[2], vx = n[0] - q[0], vy = n[1] - q[1], vz = n[2] - q[2];
				float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
				float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
				boolean pole = closed && (j == 0 || j == rows) && Math.abs(o[0] - p[j * line + around / 2][0]) + Math.abs(o[2] - p[j * line + around / 2][2]) < 0.05f;
				if (l < 1e-7f || pole) {
					nx = pole ? 0 : o[0] - cx;
					ny = o[1] - cy;
					nz = pole ? 0 : o[2] - cz;
					l = Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
				}
				if (nx * (o[0] - cx) + ny * (o[1] - cy) + nz * (o[2] - cz) < 0) {
					l = -l;
				}
				o[3] = nx / l;
				o[4] = ny / l;
				o[5] = nz / l;
			}
		}
		for (int j = 0; j < rows; j++) {
			for (int i = 0; i < around; i++) {
				for (int k = 0; k < 4; k++) {
					int iu = i + (k == 1 || k == 2 ? 1 : 0), iw = j + (k >= 2 ? 1 : 0);
					float[] o = p[iw * (around + 1) + iu];
					m.corner(o[0], o[1], o[2], o[3], o[4], o[5], col.at(iu / (float) around, iw / (float) rows), glow);
				}
			}
		}
	}

	/** Eckigkeit: 2 = Kreis, 5 = fast Quadrat. */
	private static float sq(float v, float e) {
		float x = Math.abs(v), r = e == 4 ? (float) Math.sqrt(x) : e == 8 ? (float) Math.sqrt(Math.sqrt(x)) : (float) Math.pow(x, 2 / e);
		return v < 0 ? -r : r;
	}

	/** Weicher Wuerfel. */
	private static void puff(Soft m, float x, float y, float z, float rx, float ry, float rz, float e, int fine, boolean glow, Soft.Colour col) {
		surf(m, fine * 2, fine, x, y, z, glow, (u, w, o) -> {
			float a = u * TAU, b = w * PI, s = sq(sin(b), e);
			o[0] = x + rx * s * sq(cos(a), e);
			o[1] = y - ry * sq(cos(b), e);
			o[2] = z + rz * s * sq(sin(a), e);
		}, col);
	}

	/** Fell/Haut: oben hell, unten dunkler. */
	private static Soft.Colour fur(int c) {
		int hi = mix(c, 0xFFFFFFFF, 0.16f), lo = mix(c, 0xFF000000, 0.22f);
		return (u, w) -> mix(hi, lo, w);
	}

	/** Zwei Farben: vorn (Bauch, -z) die zweite, weich verlaufend. */
	private static Soft.Colour belly(int c, int front, float size) {
		Soft.Colour f = fur(c);
		return (u, w) -> mix(f.at(u, w), front, (float) Math.pow(Math.max(0, -sin(u * TAU)), size) * 1.7f - 0.4f);
	}

	private static void ball(Soft m, float x, float y, float z, float rx, float ry, float rz, int c) {
		m.ball(x, y, z, rx, ry, rz, 14, 9, false, fur(c));
	}

	private static void bright(Soft m, float x, float y, float z, float r, int c) {
		m.ball(x, y, z, r, r, r, 10, 7, true, (u, w) -> c);
	}

	/** Zwei Augen mit Glanzpunkt; geschlossen = kleiner Bogen. */
	private static void eyes(Soft m, float spread, float y, float z, float r, int c, boolean closed) {
		for (int s = -1; s <= 1; s += 2) {
			float x = s * spread;
			if (closed) {
				arc(m, 0.09f, c, x - r, y, z - 0.02f, x, y + r * 0.55f, z - 0.1f, x + r, y, z - 0.02f);
			} else {
				m.ball(x, y, z, r, r * 1.2f, r * 0.5f, 12, 8, false, (u, w) -> c);
				bright(m, x - r * 0.3f, y - r * 0.45f, z - r * 0.42f, r * 0.3f, 0xFFFFFFFF);
			}
		}
	}

	private static void line(Soft m, float r0, float r1, int c, float... p) {
		int n = p.length / 3;
		float[] r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			r[i] = r0 + (r1 - r0) * i / (n - 1f);
			col[i] = c;
		}
		m.tube(p, r, col, 8, false);
	}

	/** Bein mit Pfote, das im Takt der Schritte schwingt. */
	private static void leg(Soft m, float x, float z, float top, float r, int c, int paw, float t, float phase) {
		float move = Cosmetics.petMove(), a = Cosmetics.petStep(t) + phase, fz = z + sin(a) * 1.1f * move, lift = Math.max(0, cos(a)) * 0.8f * move;
		line(m, r * 1.15f, r * 0.85f, c, x, top, z, x, top * 0.5f - lift * 0.5f, z + (fz - z) * 0.4f, x, -r * 0.6f - lift, fz);
		ball(m, x, -r * 0.62f - lift, fz - r * 0.3f, r * 1.05f, r * 0.62f, r * 1.25f, paw);
	}

	private static void legs(Soft m, float x, float front, float back, float top, float r, int c, int paw, float t) {
		leg(m, -x, front, top, r, c, paw, t, 0);
		leg(m, x, front, top, r, c, paw, t, PI);
		leg(m, -x, back, top, r, c, paw, t, PI);
		leg(m, x, back, top, r, c, paw, t, 0);
	}

	/** Spitzes Ohr. */
	private static void ear(Soft m, float x, float y, float z, float w, float h, float lean, int c, int in) {
		surf(m, 12, 6, x, y - h * 0.3f, z + 0.3f, false, (u, k, o) -> {
			float r = w * (float) Math.sqrt(1 - k * 0.99f) * (1 - 0.25f * k);
			o[0] = x + lean * k * k + r * cos(u * TAU);
			o[1] = y - h * k;
			o[2] = z + r * 0.45f * sin(u * TAU);
		}, (u, k) -> mix(c, in, k > 0.8f ? 0 : Math.max(0, -sin(u * TAU)) * 1.6f - 0.6f));
	}

	/** Schwanz aus Gliedern, die nacheinander schwingen. */
	private static void tail(Soft m, float x, float y, float z, float len, float up, float r0, float mid, float r1, int c, int tip, float t, float swing) {
		int n = Soft.fine(11, 7);
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		float px = x, py = y, pz = z;
		for (int i = 0; i < n; i++) {
			float k = i / (n - 1f), a = swing * wave(t * 0.14f - k * 2.4f, 1) * k, b = up * k;
			p[i * 3] = px;
			p[i * 3 + 1] = py;
			p[i * 3 + 2] = pz;
			px += sin(a) * len / n;
			py -= sin(b) * len / n;
			pz += cos(a) * cos(b) * len / n;
			r[i] = i == n - 1 ? 0.03f : k < 0.6f ? r0 + (mid - r0) * k / 0.6f : mid + (r1 - mid) * (k - 0.6f) / 0.4f;
			col[i] = mix(c, tip, (k - 0.55f) * 5);
		}
		m.tube(p, r, col, 12, false);
	}

	/** Duenne gewoelbte Haut zwischen Fluegelknochen, nach +x. */
	private static void skinWing(Soft m, float len, float wide, int bone, int skin) {
		float[][] tip = {{len, -0.3f, -wide * 0.35f}, {len * 0.92f, 0.1f, wide * 0.45f}, {len * 0.62f, 0.2f, wide * 0.85f}, {0.2f, 0.1f, wide * 0.7f}};
		surf(m, 18, 5, len * 0.4f, 20, 0, false, (u, w, o) -> {
			float f = Math.max(0, Math.min(2.999f, u * 3));
			int i = (int) f;
			float q = f - i, cut = 1 - 0.22f * sin(q * PI) * w;
			for (int a = 0; a < 3; a++) {
				o[a] = (tip[i][a] + (tip[i + 1][a] - tip[i][a]) * q) * w * cut;
			}
			o[1] -= 0.35f * sin(q * PI) * w;
		}, (u, w) -> mix(mix(skin, bone, 0.35f), skin, w));
		for (int i = 0; i < 3; i++) {
			line(m, i == 0 ? 0.3f : 0.2f, 0.06f, bone, 0, 0, 0, tip[i][0] * 0.5f, tip[i][1] * 0.5f - 0.25f, tip[i][2] * 0.5f, tip[i][0], tip[i][1], tip[i][2]);
		}
	}

	// ---- Haustiere (Boden y = 0, vorn = -z) ----

	static boolean pet(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		float before = Soft.detail;
		if (!PreviewExport.exporting) {
			Soft.detail = Math.min(before * 0.85f, 0.62f); // klein im Bild: weniger Flaechen reichen
		}
		try {
			return draw(id, pose, sink, t, light);
		} finally {
			Soft.detail = before;
		}
	}

	private static boolean draw(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		switch (id) {
			case "cube" -> jelly(pose, sink, t, light, 0xFFA66BFF, 0xFF5A22C0, 0xFF1A1230, 0.09f);
			case "slime_pet" -> jelly(pose, sink, t, light, 0xFF7BEA5E, 0xFF2F8A24, 0xFF123A0E, 0.12f);
			case "ghost" -> ghost(pose, sink, t, light);
			case "jellyfish" -> jellyfish(pose, sink, t);
			case "ufo" -> ufo(pose, sink, t, light);
			case "moon_pet" -> moon(pose, sink, t);
			case "morpho" -> morpho(pose, sink, t, light);
			case "spirit" -> spirit(pose, sink, t);
			case "bee" -> bee(pose, sink, t, light);
			case "penguin" -> penguin(pose, sink, t, light);
			case "owl" -> owl(pose, sink, t, light);
			case "parrot" -> parrot(pose, sink, t, light);
			case "axolotl" -> axolotl(pose, sink, t, light);
			case "sakura_fox" -> fox(pose, sink, t, light);
			case "void_cat" -> cat(pose, sink, t, light);
			case "panda" -> panda(pose, sink, t, light);
			case "dragonling" -> dragon(pose, sink, t, light, 0xFF46B257, 0xFFF0E2A0, 0xFF2A7A38, 0xFFE8604A, false);
			case "ember_dragon" -> dragon(pose, sink, t, light, 0xFFC4301F, 0xFFFFB04A, 0xFF5A1410, 0xFFF06A2A, true);
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void jelly(PoseStack pose, Cosmetics.Sink sink, float t, int light, int hull, int core, int eye, float speed) {
		boolean real = Cosmetics.petReal();
		float ph = (t * speed * 0.8f) % 1f, jump = real || ph >= 0.6f ? 0 : sin(ph / 0.6f * PI), land = real ? 0.1f * (0.5f + 0.5f * wave(t, 0.1f)) : ph >= 0.6f ? sin((ph - 0.6f) / 0.4f * PI) : 0;
		float squash = 1 - land * 0.26f + jump * 0.12f, wide = 1 / (float) Math.sqrt(squash), wob = wave(t, 0.33f) * 0.05f * (1 + land);
		pose.pushPose();
		pose.translate(0, -jump * 3 * PX, 0);
		pose.scale(wide, squash, wide);
		Soft in = new Soft(light);
		puff(in, wob * 4, -2.4f, 0.2f, 1.35f, 1.3f, 1.35f, 2.6f, 10, false, fur(core));
		eyes(in, 1.05f, -3, -2.62f, 0.5f, eye, blink(t, 4));
		arc(in, 0.08f, eye, -0.45f, -1.95f, -2.68f, 0, -1.7f, -2.74f, 0.45f, -1.95f, -2.68f);
		for (int i = 0; i < 4; i++) { // Blaeschen steigen in der Huelle auf
			float k = (t * 0.012f + i * 0.27f) % 1f;
			in.ball(cos(i * 2.4f) * 1.8f, -0.8f - k * 3.4f, sin(i * 2.4f) * 1.5f, 0.2f, 0.2f, 0.2f, 8, 6, false, (u, w) -> alpha(0xB0FFFFFF, 1 - k));
		}
		in.submit(sink, pose);
		Soft m = new Soft(light);
		puff(m, 0, -2.6f, 0, 2.65f, 2.6f, 2.65f, 3.4f, 16, false, (u, w) -> alpha(mix(mix(hull, 0xFFFFFFFF, 0.45f), hull, w * 2.2f), 0.5f + 0.22f * w));
		m.ball(-1.35f, -4.55f, -1.5f, 0.7f, 0.2f, 0.35f, 10, 6, true, (u, w) -> 0xB0FFFFFF); // Glanzlicht
		m.submit(sink, pose);
		pose.popPose();
	}

	private static void ghost(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		float lean = wave(t, 0.09f) * 0.4f;
		surf(m, 40, 18, 0, -3, 0, false, (u, w, o) -> {
			float a = u * TAU, k = Math.max(0, w - 0.35f) / 0.65f, top = Math.min(1, w / 0.35f);
			float r = (w < 0.35f ? 2.1f * sin(top * PI / 2) : 2.1f + 0.5f * k * k) + 0.32f * k * k * sin(a * 6 + t * 0.12f);
			o[0] = r * cos(a) + lean * k * k * 2;
			o[1] = w < 0.35f ? -4.7f - 2 * cos(top * PI / 2) : -4.7f + k * 4.2f + 0.45f * k * k * sin(a * 6 + t * 0.12f + 1.2f);
			o[2] = r * sin(a) + 0.5f * k * k * (1 + wave(t, 0.13f));
		}, (u, w) -> alpha(mix(0xFFFFFFFF, 0xFFBFD6FF, w), 0.95f - 0.55f * w * w));
		boolean closed = blink(t, 2);
		eyes(m, 0.75f, -4.75f, -2.02f, 0.4f, 0xFF20223A, closed);
		float mouth = 0.18f + 0.2f * Math.abs(wave(t, 0.07f));
		m.ball(0, -3.75f, -2.12f, 0.26f, mouth, 0.1f, 10, 7, false, (u, w) -> 0xFF20223A);
		for (int s = -1; s <= 1; s += 2) {
			m.ball(s * 1.25f, -4.05f, -1.8f, 0.34f, 0.2f, 0.1f, 10, 6, false, (u, w) -> 0x90FF9AB8);
			float up = wave(t * 0.12f + s, 1) * 0.5f;
			for (int k = 0; k < 4; k++) { // Aermchen aus weichen Kugeln
				float r = 0.56f - 0.07f * k;
				m.ball(s * (2 + k * 0.32f), -3.4f - up * k * 0.3f, -0.6f - k * 0.3f, r, r, r, 14, 9, false, (u, w) -> 0xFFF1F6FF);
			}
		}
		m.submit(sink, pose);
	}

	private static void jellyfish(PoseStack pose, Cosmetics.Sink sink, float t) {
		float beat = 0.5f + 0.5f * wave(t, 0.18f), wide = 2.3f + 0.55f * beat;
		pose.pushPose();
		pose.translate(0, -beat * 1.1f * PX, 0);
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 10; i++) { // Tentakel
			boolean arm = i % 3 == 0;
			float a = i * TAU / 10, r = arm ? 0.7f : 1.9f + 0.4f * beat;
			int n = 12;
			float[] p = new float[n * 3], rr = new float[n];
			int[] c = new int[n];
			for (int k = 0; k < n; k++) {
				float q = k / (n - 1f), s = sin(t * 0.13f - q * 4 + i * 1.7f) * 0.75f * q, s2 = cos(t * 0.11f - q * 3.4f + i) * 0.6f * q;
				p[k * 3] = cos(a) * r * (1 - 0.35f * q) + s;
				p[k * 3 + 1] = -4.1f + q * (arm ? 4.6f : 6.4f);
				p[k * 3 + 2] = sin(a) * r * (1 - 0.35f * q) + s2;
				rr[k] = (arm ? 0.34f + 0.1f * sin(k * 2.2f + t * 0.1f) : 0.11f) * (1 - 0.75f * q);
				c[k] = alpha(mix(arm ? 0xFFFFC6F2 : 0xFFD58CFF, 0xFF7ED8FF, q), 0.85f * (1 - q * 0.8f));
			}
			m.tube(p, rr, c, 7, true);
		}
		for (int i = 0; i < 4; i++) { // leuchtende Ringe im Schirm
			float a = i * TAU / 4 + 0.4f;
			m.ball(cos(a) * 0.95f, -5, sin(a) * 0.95f, 0.5f, 0.24f, 0.5f, 10, 6, true, (u, w) -> 0xE0FFE6FA);
		}
		surf(m, 40, 12, 0, -4, 0, true, (u, w, o) -> {
			float b = w * PI * 0.56f, a = u * TAU, r = wide * sin(b);
			o[0] = r * cos(a);
			o[1] = -4.2f - 2.6f * cos(b) + 0.22f * w * w * w * cos(a * 10);
			o[2] = r * sin(a);
		}, (u, w) -> alpha(mix(mix(0xFFFFE2FA, 0xFFE57DFF, w * 1.6f), 0xFF8FE6FF, w > 0.9f ? 0.8f : 0.15f * cos(u * TAU * 10)), 0.42f + 0.3f * w));
		m.submit(sink, pose);
		pose.popPose();
	}

	private static void ufo(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		pose.pushPose();
		pose.mulPose(Axis.ZP.rotationDegrees(6 * wave(t, 0.1f)));
		pose.mulPose(Axis.XP.rotationDegrees(4 * wave(t, 0.077f)));
		Soft m = new Soft(light);
		int hi = 0xFFE6EBF4, steel = 0xFF9AA4B8, low = 0xFF4A5268;
		m.lathe(0, 0, new float[]{1.7f, 2.6f, 3.6f, 3.95f, 3.7f, 2.5f, 1.3f, 0}, new float[]{-2.75f, -2.5f, -2.05f, -1.75f, -1.45f, -0.95f, -0.75f, -0.75f}, new int[]{hi, hi, steel, hi, steel, low, low, 0xFF2A3040}, 36, false);
		// kleiner Pilot, schaut sich um
		float look = wave(t, 0.05f) * 0.5f;
		ball(m, 0, -3.15f, 0, 0.75f, 0.7f, 0.7f, 0xFF7BE06A);
		for (int s = -1; s <= 1; s += 2) {
			m.ball(look + s * 0.3f, -3.3f, -0.58f, 0.19f, 0.24f, 0.12f, 8, 6, false, (u, w) -> 0xFF10141C);
			line(m, 0.05f, 0.05f, 0xFF7BE06A, s * 0.2f, -3.75f, 0, s * 0.4f, -4.15f, 0);
			bright(m, s * 0.4f, -4.2f, 0, 0.11f, 0xFFFFF29A);
		}
		for (int i = 0; i < 12; i++) { // Lauflicht
			float a = i * TAU / 12 + t * 0.03f, on = Math.max(0, cos(a * 2 - t * 0.25f));
			bright(m, cos(a) * 3.72f, -1.78f, sin(a) * 3.72f, 0.2f + 0.07f * on, mix(0xFF3A6A8A, i % 2 == 0 ? 0xFF7CF2FF : 0xFFFFE47A, 0.25f + on));
		}
		float beam = (t % 120) / 40;
		if (beam < 1) {
			float k = sin(beam * PI);
			m.lathe(0, 0, new float[]{0.9f, 1.3f + 1.2f * k}, new float[]{-0.75f, 5}, new int[]{alpha(0xA0C8F8FF, k), 0x00C8F8FF}, 28, true);
			for (int i = 0; i < 3; i++) {
				float q = (beam * 1.6f + i / 3f) % 1f, y = 4.6f - q * 5, r = 1 + 0.9f * k * (1 - q);
				float[] pts = new float[75], rad = new float[25];
				int[] c = new int[25];
				for (int j = 0; j < 25; j++) {
					pts[j * 3] = cos(j * TAU / 24) * r;
					pts[j * 3 + 1] = y;
					pts[j * 3 + 2] = sin(j * TAU / 24) * r;
					rad[j] = 0.07f;
					c[j] = alpha(0xD0E8FDFF, k * sin(q * PI));
				}
				m.tube(pts, rad, c, 6, true);
			}
		}
		m.dome(0, -2.7f, 0, 1.65f, 1.85f, 1.65f, 28, 9, 0.5f, false, (u, w) -> alpha(mix(0xFFFFFFFF, 0xFF7FDCFF, w), 0.34f + 0.12f * w));
		m.submit(sink, pose);
		pose.popPose();
	}

	private static void moon(PoseStack pose, Cosmetics.Sink sink, float t) {
		pose.pushPose();
		pose.translate(0, -4 * PX, 0);
		pose.mulPose(Axis.ZP.rotationDegrees(8 + 9 * wave(t, 0.03f)));
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		int n = 25;
		float[] p = new float[n * 3], r = new float[n];
		int[] c = new int[n];
		for (int i = 0; i < n; i++) { // Sichel: Bogen, in der Mitte dick, an den Enden spitz
			float k = i / (n - 1f), a = PI + (k - 0.5f) * 4.1f;
			p[i * 3] = cos(a) * 2.35f + 0.6f;
			p[i * 3 + 1] = sin(a) * 2.6f;
			p[i * 3 + 2] = 0;
			r[i] = 0.04f + 1.12f * pow(sin(k * PI), 0.85f);
			c[i] = mix(0xFFFFE9A0, 0xFFFFF8DC, sin(k * PI));
		}
		m.tube(p, r, c, 20, false);
		for (int i = 0; i < 5; i++) { // Krater
			float a = PI + (i - 2) * 0.62f + 0.25f;
			m.ball(cos(a) * 2.7f + 0.55f, sin(a) * 2.95f, 0.72f, 0.24f + 0.08f * (i % 2), 0.24f, 0.2f, 9, 6, false, (u, w) -> 0xFFEBCF7E);
		}
		boolean sleep = t % 160 < 120;
		float fz = -1.02f;
		if (sleep) {
			arc(m, 0.09f, 0xFF6A5A34, -2, -0.35f, fz, -1.65f, -0.1f, fz - 0.05f, -1.3f, -0.35f, fz);
		} else {
			m.ball(-1.65f, -0.3f, fz, 0.2f, 0.27f, 0.12f, 10, 7, false, (u, w) -> 0xFF3A3020);
			bright(m, -1.72f, -0.4f, fz - 0.12f, 0.07f, 0xFFFFFFFF);
		}
		m.ball(-1.35f, 0.35f, fz + 0.08f, 0.3f, 0.17f, 0.08f, 9, 6, false, (u, w) -> 0xB0FF9A8A);
		arc(m, 0.07f, 0xFF6A5A34, -0.95f, 0.6f, fz + 0.22f, -1.15f, 0.8f, fz + 0.12f, -1.4f, 0.8f, fz + 0.06f);
		m.submit(sink, pose);
		Cosmetics.Mesh s = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
		s.sprite(Art.GLOW, -0.6f, 0, 0.9f, 5.2f, 0, 1, 0x40FFE9A0);
		for (int i = 0; i < 5; i++) {
			float a = t * 0.045f + i * TAU / 5, tw = 0.5f + 0.5f * wave(t * 0.25f + i * 2, 1);
			s.sprite(i % 2 == 0 ? Art.STAR : Art.SPARK, cos(a) * 4.5f, sin(a * 2) * 0.9f, sin(a) * 4.5f, 0.45f + 0.35f * tw, a, 1, mix(0xFFFFE27A, 0xFFFFFFFF, tw));
		}
		s.submit(sink, pose);
		pose.popPose();
	}

	private static void morpho(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft b = new Soft(light);
		line(b, 0.34f, 0.12f, 0xFF182036, 0, -4.2f, -1.2f, 0, -4.15f, 0, 0, -3.9f, 1.4f, 0, -3.6f, 2.6f);
		ball(b, 0, -4.3f, -1.5f, 0.42f, 0.4f, 0.42f, 0xFF1E2844);
		for (int s = -1; s <= 1; s += 2) {
			line(b, 0.05f, 0.04f, 0xFF182036, s * 0.15f, -4.6f, -1.7f, s * 0.5f, -5.4f, -2.6f, s * 1.1f, -5.6f, -3.2f);
			ball(b, s * 1.1f, -5.6f, -3.2f, 0.12f, 0.12f, 0.12f, 0xFF2C3A60);
		}
		b.submit(sink, pose);
		float beat = t * 0.36f, flap = 28 + 42 * sin(beat + 0.4f * sin(beat));
		for (int s = -1; s <= 1; s += 2) {
			for (int part = 0; part < 2; part++) {
				boolean fore = part == 0;
				pose.pushPose();
				pose.translate(s * 0.2f * PX, -4.25f * PX, 0);
				pose.mulPose(Axis.ZP.rotationDegrees(s * -(fore ? flap : flap - 9 * cos(beat))));
				pose.scale(s, 1, 1);
				Soft m = new Soft(light);
				float len = fore ? 5.2f : 4, mid = fore ? -0.55f : 0.62f, open = fore ? 0.62f : 0.6f;
				surf(m, 30, 9, 2, 20, 0, false, (u, w, o) -> {
					float v = u * 2 - 1, a = mid + v * open;
					float r = len * (float) Math.pow(Math.max(0, 1 - v * v * v * v), 0.4f) * (fore ? 1 - 0.18f * (v + 1) : 1 - 0.05f * cos(v * 14)) * w;
					o[0] = cos(a) * r;
					o[1] = -0.5f * sin(w * PI * 0.9f) * (1 - v * v);
					o[2] = sin(a) * r;
				}, (u, w) -> {
					float v = Math.abs(u * 2 - 1), rim = Math.max((w - 0.8f) * 7, (v - 0.82f) * 8), vein = (float) Math.pow(Math.abs(cos(u * PI * 6)), 24) * 0.45f * w;
					int c = mix(mix(0xFFB6F4FF, 0xFF2E9BFF, w * 1.3f), 0xFF1557D8, w * w * 0.8f);
					return mix(mix(c, 0xFF0E1C3C, vein), 0xFF0C1226, rim);
				});
				for (int i = 0; i < 4; i++) { // helle Tupfen im Rand
					float a = mid + (i - 1.5f) * open * 0.42f, r = len * (fore ? 0.86f - 0.05f * i : 0.9f);
					m.ball(cos(a) * r, -0.12f, sin(a) * r, 0.13f, 0.07f, 0.13f, 7, 5, false, (u, w) -> 0xFFEAF6FF);
				}
				m.submit(sink, pose);
				pose.popPose();
			}
		}
	}

	private static void spirit(PoseStack pose, Cosmetics.Sink sink, float t) {
		float pulse = 0.5f + 0.5f * wave(t, 0.2f);
		Cosmetics.Mesh back = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
		back.sprite(Art.GLOW, 0, -3.2f, 0, 4.6f + 0.5f * pulse, 0, 1, 0x60FF8A2A);
		for (int i = 0; i < 9; i++) { // Flammen steigen auf und werden schmaler
			float k = (t * 0.035f + i / 9f) % 1f, a = i * 2.4f;
			back.sprite(Art.FLAME, cos(a) * 0.9f * (1 - k), -3.4f - k * 3.6f, sin(a) * 0.9f * (1 - k), 1.7f * (1 - k * 0.7f), 0.2f * wave(t * 0.2f + i, 1), 0.8f, alpha(mix(0xFFFFE07A, 0xFFFF4A14, k), 0.9f * (1 - k * k)));
		}
		back.submit(sink, pose);
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		surf(m, 28, 14, 0, -3, 0, true, (u, w, o) -> {
			float a = u * TAU, b = w * PI, r = 1.55f * sin(b) * (1 - 0.35f * cos(b) * Math.max(0, cos(b)));
			o[0] = r * cos(a) + (w < 0.4f ? (0.4f - w) * wave(t * 0.2f, 1) : 0);
			o[1] = -3 - (w < 0.5f ? 2.6f : 1.45f) * cos(b);
			o[2] = r * sin(a);
		}, (u, w) -> mix(mix(0xFFFF5A1A, 0xFFFFA52E, w * 1.8f), 0xFFFFEDA8, (w - 0.45f) * 1.6f * Math.max(0.2f, -sin(u * TAU))));
		eyes(m, 0.5f, -3, -1.42f, 0.24f, 0xFF4A1206, blink(t, 5));
		for (int i = 0; i < 6; i++) {
			float a = t * 0.12f + i * TAU / 6;
			bright(m, cos(a) * 3.1f, -3 + sin(a * 2) * 1.1f, sin(a) * 3.1f, 0.22f + 0.08f * wave(t * 0.4f + i, 1), 0xFFFFC44A);
		}
		m.submit(sink, pose);
	}

	private static void bee(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		pose.pushPose();
		pose.translate(wave(t, 0.37f) * 0.7f * PX, wave(t, 0.53f) * 0.5f * PX, 0);
		Soft m = new Soft(light);
		int yellow = 0xFFFFC933, dark = 0xFF2C2320;
		surf(m, 24, 24, 0, -2.2f, 0.4f, false, (u, w, o) -> { // Streifen laufen um die Laengsachse
			float a = u * TAU, b = w * PI, r = 1.75f * pow(sin(b), 0.8f);
			o[0] = r * cos(a);
			o[1] = -2.2f + r * sin(a);
			o[2] = 0.4f - 2.5f * cos(b);
		}, (u, w) -> {
			int c = w < 0.3f || w > 0.42f && w < 0.56f || w > 0.7f && w < 0.84f ? yellow : dark;
			return mix(c, sin(u * TAU) < 0 ? 0xFFFFFFFF : 0xFF000000, Math.abs(sin(u * TAU)) * 0.2f);
		});
		eyes(m, 0.68f, -2.45f, -1.72f, 0.4f, 0xFF17131A, blink(t, 8));
		arc(m, 0.06f, dark, -0.25f, -1.75f, -2.05f, 0, -1.6f, -2.1f, 0.25f, -1.75f, -2.05f);
		line(m, 0.14f, 0.01f, dark, 0, -2.2f, 2.7f, 0, -2.15f, 3.5f);
		for (int s = -1; s <= 1; s += 2) {
			m.ball(s * 1.12f, -2, -1.45f, 0.28f, 0.17f, 0.1f, 9, 6, false, (u, w) -> 0xC0FF8A7A);
			line(m, 0.07f, 0.06f, dark, s * 0.4f, -3.4f, -1.5f, s * 0.7f, -4.3f, -2, s * 0.95f, -4.6f, -2.6f);
			ball(m, s * 0.95f, -4.6f, -2.6f, 0.17f, 0.17f, 0.17f, dark);
			for (int i = 0; i < 3; i++) {
				line(m, 0.1f, 0.07f, dark, s * 0.7f, -0.8f, -0.6f + i, s * 0.85f, -0.3f, -0.6f + i + 0.12f * wave(t * 0.3f + i, 1));
			}
		}
		m.submit(sink, pose);
		float flap = wave(t, 1.6f) * 34;
		for (int s = -1; s <= 1; s += 2) {
			for (int k = 0; k < 2; k++) {
				pose.pushPose();
				pose.translate(s * 0.5f * PX, -3.7f * PX, (k * 0.9f) * PX);
				pose.mulPose(Axis.ZP.rotationDegrees(s * (-34 + flap)));
				pose.mulPose(Axis.YP.rotationDegrees(s * (k == 0 ? 14 : -24)));
				new Soft(light).ball(s * 1.6f, 0, 0, k == 0 ? 1.7f : 1.25f, 0.07f, k == 0 ? 0.85f : 0.65f, 18, 8, false, (u, w) -> 0x9CE6F4FF).submit(sink, pose);
				pose.popPose();
			}
		}
		pose.popPose();
	}

	private static void penguin(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		float move = Cosmetics.petMove();
		pose.pushPose();
		pose.mulPose(Axis.ZP.rotationDegrees(2 * wave(t, 0.08f) + 8 * move * sin(Cosmetics.petStep(t))));
		Soft m = new Soft(light);
		int navy = 0xFF262C40, orange = 0xFFFFA62E;
		m.ball(0, -2.3f, 0, 1.95f, 2.25f, 1.75f, 28, 18, false, belly(navy, 0xFFFAFBFF, 1.6f));
		m.ball(0, -5, -0.05f, 1.6f, 1.5f, 1.5f, 48, 30, false, (u, w) -> {
			// weisses Gesicht aus zwei Rundungen, dazwischen die Stirnspitze
			float x = sin(w * PI) * cos(u * TAU), y = cos(w * PI), f = sin(w * PI) * -sin(u * TAU);
			float d = Math.min((float) Math.hypot(Math.abs(x) - 0.36f, (y - 0.02f) * 1.1f) - 0.4f, (float) Math.hypot(x * 0.8f, y + 0.62f) - 0.52f);
			return mix(0xFFFAFBFF, fur(navy).at(u, w), f < 0 ? 1 : d * 9 + 0.5f);
		});
		eyes(m, 0.62f, -5.15f, -1.36f, 0.26f, 0xFF11131C, blink(t, 3));
		m.ball(0, -4.6f, -1.65f, 0.42f, 0.26f, 0.6f, 12, 8, false, fur(orange));
		for (int s = -1; s <= 1; s += 2) {
			m.ball(s * 0.98f, -4.62f, -1.18f, 0.26f, 0.16f, 0.1f, 9, 6, false, (u, w) -> 0xB0FFA0A8);
			leg(m, s * 0.8f, -0.3f, -0.8f, 0.5f, orange, orange, t, s > 0 ? PI : 0);
		}
		tail(m, 0, -0.9f, 1.4f, 1, 0.3f, 0.5f, 0.35f, 0.1f, navy, navy, t, 0.5f);
		m.submit(sink, pose);
		float flap = 16 + 12 * wave(t, 0.3f) + 14 * move;
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.65f * PX, -3.7f * PX, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(s * -flap));
			new Soft(light).ball(s * 0.15f, 1.3f, 0, 0.3f, 1.6f, 0.75f, 14, 10, false, fur(navy)).submit(sink, pose);
			pose.popPose();
		}
		pose.popPose();
	}

	private static void owl(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		int brown = 0xFF8A5F3A, cream = 0xFFF2DDB4, dark = 0xFF5E3D22;
		m.ball(0, -2.4f, 0, 1.9f, 2.3f, 1.65f, 32, 22, false, (u, w) -> { // Federmuster auf dem Bauch
			float f = Math.max(0, -sin(u * TAU)) * 1.8f - 0.6f, dot = Math.max(0, sin(w * 40) * cos(u * TAU * 9 + (int) (w * 6.4f) * PI) - 0.35f);
			return mix(fur(brown).at(u, w), mix(cream, brown, dot * 1.3f), f);
		});
		for (int s = -1; s <= 1; s += 2) {
			m.ball(s * 1.78f, -2.4f, 0.25f, 0.42f, 1.75f, 1.15f, 16, 12, false, (u, w) -> mix(dark, brown, 0.5f + 0.5f * sin(w * 22)));
			leg(m, s * 0.7f, -0.55f, -0.5f, 0.32f, 0xFFF0A830, 0xFFF0A830, t, s > 0 ? PI : 0);
		}
		tail(m, 0, -0.8f, 1.2f, 1.3f, -0.3f, 0.6f, 0.6f, 0.4f, dark, dark, t, 0.2f);
		m.submit(sink, pose);
		pose.pushPose();
		pose.translate(0, -4.3f * PX, 0);
		float look = Cosmetics.smooth(Math.max(0, wave(t * 0.03f, 1) - 0.3f) * 1.6f) * 70 * Math.signum(wave(t * 0.011f, 1));
		pose.mulPose(Axis.YP.rotationDegrees(look));
		pose.mulPose(Axis.ZP.rotationDegrees(8 * wave(t, 0.041f)));
		Soft h = new Soft(light);
		h.ball(0, -1.2f, 0, 1.95f, 1.6f, 1.6f, 28, 18, false, fur(brown));
		boolean closed = blink(t, 4);
		for (int s = -1; s <= 1; s += 2) {
			ear(h, s * 1.15f, -2.2f, -0.2f, 0.5f, 1.3f, s * 0.45f, dark, brown);
			h.ball(s * 0.82f, -1.3f, -1.2f, 0.92f, 0.95f, 0.45f, 20, 12, false, (u, w) -> cream);
			if (closed) {
				arc(h, 0.09f, dark, s * 0.82f - 0.5f, -1.3f, -1.62f, s * 0.82f, -1.05f, -1.72f, s * 0.82f + 0.5f, -1.3f, -1.62f);
			} else {
				h.ball(s * 0.82f, -1.3f, -1.5f, 0.6f, 0.6f, 0.24f, 16, 10, false, (u, w) -> 0xFFFFC93A);
				h.ball(s * 0.82f, -1.3f, -1.68f, 0.34f, 0.36f, 0.14f, 12, 8, false, (u, w) -> 0xFF14100C);
				bright(h, s * 0.82f - 0.13f, -1.48f, -1.8f, 0.1f, 0xFFFFFFFF);
			}
		}
		h.ball(0, -0.75f, -1.72f, 0.24f, 0.42f, 0.32f, 10, 8, false, fur(0xFFF0A830));
		h.submit(sink, pose);
		pose.popPose();
	}

	private static void parrot(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int red = 0xFFE8362F, blue = 0xFF2F6BEA, yellow = 0xFFFFCB38, beak = 0xFF2B2A30;
		float flap = t % 160 < 18 ? wave(t, 1.6f) : 0, bob = 6 * wave(t, 0.09f);
		Soft m = new Soft(light);
		for (int s = -1; s <= 1; s += 2) {
			line(m, 0.18f, 0.14f, 0xFF6A6470, s * 0.6f, -0.6f, 0, s * 0.62f, -0.15f, -0.1f);
			for (int i = -1; i <= 1; i++) {
				line(m, 0.13f, 0.06f, 0xFF6A6470, s * 0.62f, -0.12f, -0.1f, s * 0.62f + i * 0.28f, -0.08f, -0.75f);
			}
		}
		m.ball(0, -2.3f, 0.1f, 1.4f, 2.05f, 1.35f, 22, 16, false, fur(red));
		for (int i = -1; i <= 1; i++) { // lange Schwanzfedern
			float sw = 0.25f * wave(t * 0.12f + i, 1);
			m.tube(new float[]{i * 0.4f, -1, 1, i * 0.5f + sw * 0.5f, 0.6f, 1.7f, i * 0.6f + sw, 2.8f - Math.abs(i) * 0.5f, 2.1f}, new float[]{0.42f, 0.34f, 0.08f}, new int[]{red, i == 0 ? red : blue, i == 0 ? yellow : blue}, 10, false);
		}
		m.submit(sink, pose);
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.2f * PX, -3.4f * PX, 0.1f * PX);
			pose.mulPose(Axis.ZP.rotationDegrees(s * -(8 + 48 * Math.abs(flap))));
			new Soft(light).ball(s * 0.12f, 1.3f, 0.2f, 0.32f, 1.75f, 1.05f, 18, 16, false, (u, w) -> w < 0.3f ? red : mix(mix(red, yellow, (w - 0.3f) * 14), blue, (w - 0.5f) * 14)).submit(sink, pose);
			pose.popPose();
		}
		pose.pushPose();
		pose.translate(0, -4 * PX, 0);
		pose.mulPose(Axis.YP.rotationDegrees(24 * wave(t, 0.047f)));
		pose.mulPose(Axis.ZP.rotationDegrees(bob));
		Soft h = new Soft(light);
		h.ball(0, -0.9f, -0.1f, 1.25f, 1.25f, 1.25f, 22, 15, false, fur(red));
		for (int s = -1; s <= 1; s += 2) {
			h.ball(s * 0.92f, -0.95f, -0.62f, 0.4f, 0.55f, 0.5f, 14, 9, false, (u, w) -> 0xFFFAF6EE);
			if ((t + 7) % 90 >= 3) {
				h.ball(s * 1.2f, -1.02f, -0.8f, 0.14f, 0.22f, 0.22f, 10, 7, false, (u, w) -> 0xFF14121A);
				bright(h, s * 1.32f, -1.12f, -0.88f, 0.07f, 0xFFFFFFFF);
			}
		}
		h.tube(new float[]{0, -1.15f, -1.1f, 0, -1.1f, -1.8f, 0, -0.65f, -2.2f, 0, -0.1f, -2.05f}, new float[]{0.5f, 0.46f, 0.3f, 0.03f}, new int[]{beak, beak, beak, 0xFF17161A}, 12, false);
		h.ball(0, -0.5f, -1.45f, 0.32f, 0.26f, 0.42f, 10, 7, false, (u, w) -> 0xFF17161A);
		for (int i = 0; i < 3; i++) {
			h.tube(new float[]{0, -1.9f, 0.2f + i * 0.3f, 0, -2.6f, 0.5f + i * 0.5f, 0, -2.7f + i * 0.25f, 1.1f + i * 0.5f}, new float[]{0.24f, 0.2f, 0.03f}, new int[]{red, red, yellow}, 8, false);
		}
		h.submit(sink, pose);
		pose.popPose();
	}

	private static void axolotl(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int pink = 0xFFFFB3CF, deep = 0xFFEF7FAE, gill = 0xFFE0558F;
		Soft m = new Soft(light);
		m.ball(0, -1, 0, 1.4f, 1.05f, 2.7f, 22, 14, false, (u, w) -> mix(mix(0xFFFFD0E2, pink, w * 2), 0xFFFFE6EF, (w - 0.6f) * 2.5f));
		for (int i = 0; i < 4; i++) {
			int s = i % 2 == 0 ? -1 : 1;
			float z = i < 2 ? -1.4f : 1.4f, sw = 0.4f * Cosmetics.petMove() * sin(Cosmetics.petStep(t) + (i == 0 || i == 3 ? 0 : PI));
			line(m, 0.36f, 0.3f, deep, s, -0.7f, z, s * 1.7f, -0.3f, z + sw, s * 2, -0.12f, z - 0.35f + sw);
		}
		int n = 12;
		surf(m, 2, n, -20, 0, 0, false, (u, w, o) -> { // Schwanzflosse, schlaengelt
			o[0] = sin(t * 0.18f - w * 3) * 1.1f * w;
			o[2] = 2 + w * 3.6f;
			o[1] = -1 + (u - 0.5f) * 2.5f * (float) Math.sqrt(Math.max(0, 1 - w * w));
		}, (u, w) -> alpha(mix(deep, 0xFFFFC4DA, w), 0.95f));
		m.submit(sink, pose);
		pose.pushPose();
		pose.translate(0, -1.1f * PX, -2.2f * PX);
		pose.mulPose(Axis.XP.rotationDegrees(7 * wave(t, 0.07f)));
		pose.mulPose(Axis.YP.rotationDegrees(9 * wave(t, 0.043f)));
		Soft h = new Soft(light);
		h.ball(0, -0.4f, -1.1f, 1.95f, 1.3f, 1.5f, 28, 18, false, (u, w) -> mix(mix(0xFFFFD0E2, pink, w * 2), 0xFFFFE6EF, (w - 0.6f) * 2.5f));
		eyes(h, 1.25f, -0.5f, -2.2f, 0.27f, 0xFF1E1420, blink(t, 5));
		for (int s = -1; s <= 1; s += 2) {
			arc(h, 0.06f, gill, s * 0.6f, -0.02f, -2.52f, s * 0.3f, 0.2f, -2.58f, 0, 0.05f, -2.62f);
		}
		for (int s = -1; s <= 1; s += 2) {
			h.ball(s * 1.45f, 0, -1.95f, 0.26f, 0.16f, 0.1f, 9, 6, false, (u, w) -> 0xB0FF6A9A);
			for (int k = 0; k < 3; k++) { // gefiederte Kiemen
				float up = 0.75f - k * 0.62f, sway = 0.25f * wave(t * 0.16f + k * 0.8f + s, 1), ex = s * (3.1f - k * 0.1f), ey = -0.7f - up * 1.9f + sway, ez = 0.1f;
				float bx = s * 1.65f, by = -0.6f - up * 0.6f, bz = -0.7f;
				h.tube(new float[]{bx, by, bz, (bx + ex) / 2, (by + ey) / 2 - 0.15f, (bz + ez) / 2, ex, ey, ez}, new float[]{0.24f, 0.18f, 0.05f}, new int[]{deep, gill, gill}, 8, false);
				for (int f = 1; f < 6; f++) {
					float q = f / 6f, fx = bx + (ex - bx) * q, fy = by + (ey - by) * q - 0.15f * sin(q * PI), fz = bz + (ez - bz) * q;
					for (int d = -1; d <= 1; d += 2) {
						line(h, 0.1f, 0.03f, gill, fx, fy, fz, fx + s * 0.2f, fy + d * 0.5f, fz + 0.15f);
					}
				}
			}
		}
		h.submit(sink, pose);
		pose.popPose();
	}

	/** Vierbeiner: Rumpf und Beine; der Kopf kommt danach. */
	private static void fox(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int furC = 0xFFFFDCE9, pink = 0xFFF2709F, white = 0xFFFFFFFF;
		Soft m = new Soft(light);
		m.ball(0, -2, 0.3f, 1.35f, 1.3f, 2.2f, 22, 14, false, (u, w) -> mix(fur(furC).at(u, w), white, (w - 0.6f) * 2));
		m.ball(0, -2.3f, -1.4f, 1.1f, 1.15f, 0.8f, 16, 10, false, (u, w) -> white); // Brustfell
		legs(m, 0.75f, -1.1f, 1.6f, -1.6f, 0.4f, furC, pink, t);
		for (int i = -1; i <= 1; i++) { // drei Schweife
			tail(m, i * 0.35f, -2.4f, 2, 5.2f, 0.75f + 0.12f * Math.abs(i), 0.3f, 0.85f, 0.35f, furC, pink, t + i * 9, 0.7f);
		}
		m.submit(sink, pose);
		pose.pushPose();
		pose.translate(0, -3.7f * PX, -1.4f * PX);
		pose.mulPose(Axis.YP.rotationDegrees(12 * wave(t, 0.045f)));
		pose.mulPose(Axis.ZP.rotationDegrees(5 * wave(t, 0.031f)));
		Soft h = new Soft(light);
		h.ball(0, -0.4f, 0, 1.65f, 1.4f, 1.35f, 26, 17, false, (u, w) -> mix(fur(furC).at(u, w), white, w > 0.55f ? 0.9f : 0));
		h.tube(new float[]{0, 0.05f, -0.9f, 0, 0.15f, -1.7f, 0, 0.12f, -2.15f}, new float[]{0.75f, 0.42f, 0.16f}, new int[]{white, white, white}, 14, false);
		ball(h, 0, 0, -2.22f, 0.2f, 0.16f, 0.14f, 0xFF35202A);
		eyes(h, 0.72f, -0.55f, -1.2f, 0.26f, 0xFF35202A, blink(t, 6));
		for (int s = -1; s <= 1; s += 2) {
			ear(h, s * 0.98f, -1.35f, 0.1f, 0.62f, 1.75f + 0.1f * wave(t * 0.3f + s, 1), s * 0.35f, furC, pink);
			h.ball(s * 1.1f, 0, -0.95f, 0.26f, 0.16f, 0.1f, 9, 6, false, (u, w) -> 0xC0FF86AE);
		}
		for (int i = 0; i < 5; i++) { // Bluete am Ohr
			float a = i * TAU / 5 + 0.3f;
			h.ball(1.25f + cos(a) * 0.32f, -1.65f + sin(a) * 0.32f, -0.55f, 0.26f, 0.26f, 0.12f, 10, 6, false, (u, w) -> 0xFFFF8DB8);
		}
		bright(h, 1.25f, -1.65f, -0.68f, 0.14f, 0xFFFFE27A);
		h.submit(sink, pose);
		pose.popPose();
	}

	private static void cat(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int black = 0xFF231D30, glow = mix(0xFF9A4DFF, 0xFFE6CCFF, 0.5f + 0.5f * wave(t, 0.12f));
		Soft m = new Soft(light);
		m.ball(0, -2.1f, 0.4f, 1.3f, 1.25f, 2.25f, 22, 14, false, fur(black));
		legs(m, 0.7f, -1, 1.7f, -1.7f, 0.38f, black, black, t);
		tail(m, 0, -2.4f, 2.4f, 5.4f, 1.25f, 0.34f, 0.3f, 0.26f, black, 0xFF7A3AD8, t, 0.9f);
		m.submit(sink, pose);
		pose.pushPose();
		pose.translate(0, -3.8f * PX, -1.5f * PX);
		pose.mulPose(Axis.YP.rotationDegrees(14 * wave(t, 0.04f)));
		Soft h = new Soft(light);
		h.ball(0, -0.4f, 0, 1.65f, 1.4f, 1.35f, 26, 17, false, fur(black));
		h.ball(0, 0.15f, -1.15f, 0.62f, 0.42f, 0.45f, 14, 9, false, fur(0xFF342B46));
		ball(h, 0, -0.08f, -1.6f, 0.15f, 0.11f, 0.1f, 0xFFB88AE8);
		boolean closed = blink(t, 7);
		for (int s = -1; s <= 1; s += 2) {
			ear(h, s, -1.35f, 0.1f, 0.62f, 1.4f, s * 0.2f, black, 0xFF8A55D0);
			if (closed) {
				arc(h, 0.07f, glow, s * 0.72f - 0.3f, -0.45f, -1.25f, s * 0.72f, -0.3f, -1.32f, s * 0.72f + 0.3f, -0.45f, -1.22f);
			} else {
				h.ball(s * 0.72f, -0.5f, -1.14f, 0.38f, 0.36f, 0.16f, 14, 9, true, (u, w) -> glow);
				h.ball(s * 0.72f, -0.5f, -1.28f, 0.1f, 0.29f, 0.08f, 8, 7, false, (u, w) -> 0xFF0E0818);
			}
			for (int k = -1; k <= 1; k++) {
				line(h, 0.035f, 0.015f, 0xFF9A8AB8, s * 0.45f, 0.1f + k * 0.12f, -1.4f, s * 1.9f, 0.05f + k * 0.35f, -1.5f);
			}
		}
		h.submit(sink, pose);
		pose.popPose();
		Cosmetics.Mesh d = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 6; i++) {
			float k = (t * 0.02f + i / 6f) % 1f, a = i * 2.4f;
			d.sprite(Art.SPARK, cos(a) * 2.6f, -1 - k * 5.5f, sin(a) * 2.6f, 0.5f * sin(k * PI), t * 0.05f + i, 1, alpha(0xFFC08AFF, sin(k * PI)));
		}
		d.submit(sink, pose);
	}

	private static void panda(PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int white = 0xFFF8F7F2, black = 0xFF26242C;
		boolean walks = Cosmetics.petReal() && Cosmetics.petMove() > 0.08f;
		Soft m = new Soft(light);
		float hx, hy, hz;
		if (walks) {
			float bob = 0.3f * Math.abs(sin(Cosmetics.petStep(t)));
			surf(m, 24, 18, 0, -3.1f, 0.5f, false, (u, w, o) -> {
				float a = u * TAU, b = w * PI, r = sin(b);
				o[0] = 2.05f * r * cos(a);
				o[1] = -3.2f - bob + 1.8f * r * sin(a);
				o[2] = 0.6f - 2.9f * cos(b);
			}, (u, w) -> mix(black, white, (w - 0.42f) * 12));
			legs(m, 1.15f, -1.2f, 2, -2.4f, 0.72f, black, black, t);
			hx = 0;
			hy = -5 - bob;
			hz = -2.6f;
		} else {
			m.ball(0, -2.5f, 0.6f, 2.2f, 2.5f, 1.9f, 26, 20, false, (u, w) -> mix(black, white, (w - 0.36f) * 12));
			float kick = 0.3f * wave(t, 0.06f);
			for (int s = -1; s <= 1; s += 2) {
				line(m, 0.85f, 0.8f, black, s * 1.2f, -0.8f, 0, s * 1.5f, -0.75f, -1.6f, s * (1.6f + kick * 0.3f), -0.85f, -2.5f);
				m.ball(s * (1.6f + kick * 0.3f), -0.95f, -2.75f, 0.85f, 0.95f, 0.5f, 14, 10, false, fur(black));
				m.ball(s * (1.6f + kick * 0.3f), -0.85f, -3.2f, 0.4f, 0.38f, 0.1f, 10, 7, false, (u, w) -> 0xFF6A5A62);
			}
			hx = 0;
			hy = -6.1f;
			hz = 0.1f;
		}
		m.submit(sink, pose);
		pose.pushPose();
		pose.translate(hx * PX, hy * PX, hz * PX);
		pose.mulPose(Axis.ZP.rotationDegrees(5 * wave(t, 0.05f)));
		Soft h = new Soft(light);
		h.ball(0, 0, 0, 2.25f, 1.9f, 1.8f, 28, 18, false, fur(white));
		h.ball(0, 0.6f, -1.45f, 0.85f, 0.6f, 0.6f, 16, 10, false, (u, w) -> 0xFFFFFFFF);
		ball(h, 0, 0.3f, -2.02f, 0.3f, 0.2f, 0.16f, black);
		for (int s = -1; s <= 1; s += 2) {
			ball(h, s * 1.65f, -1.55f, 0.1f, 0.78f, 0.78f, 0.5f, black);
			h.ball(s * 0.92f, -0.15f, -1.45f, 0.58f, 0.7f, 0.32f, 16, 10, false, (u, w) -> black);
		}
		if (!blink(t, 9)) {
			for (int s = -1; s <= 1; s += 2) {
				h.ball(s * 0.86f, -0.2f, -1.74f, 0.2f, 0.24f, 0.1f, 10, 7, false, (u, w) -> 0xFF0C0A10);
				bright(h, s * 0.86f - 0.08f, -0.32f, -1.83f, 0.09f, 0xFFFFFFFF);
			}
		}
		h.submit(sink, pose);
		pose.popPose();
		if (!walks) { // Bambus vor dem Mund, kaut
			pose.pushPose();
			pose.translate(0, -Math.max(0, wave(t, 0.25f)) * 0.5f * PX, 0);
			Soft b = new Soft(light);
			line(b, 0.26f, 0.24f, 0xFF7CCB45, 0.5f, -5.9f, -2.5f, 0, -4, -2.6f, -0.6f, -1.8f, -2.7f);
			for (int i = 0; i < 3; i++) {
				float k = 0.2f + i * 0.3f;
				b.ball(0.5f - 1.1f * k, -5.9f + 4.1f * k, -2.5f - 0.2f * k, 0.32f, 0.1f, 0.32f, 12, 6, false, (u, w) -> 0xFF4F9A2C);
			}
			b.ball(1.35f, -6.1f, -2.5f, 0.95f, 0.1f, 0.3f, 14, 6, false, (u, w) -> 0xFF97E05C);
			b.ball(-0.2f, -6.5f, -2.5f, 0.75f, 0.1f, 0.28f, 14, 6, false, (u, w) -> 0xFF86D24E);
			for (int s = -1; s <= 1; s += 2) {
				line(b, 0.7f, 0.55f, black, s * 1.9f, -4, 0, s * 1.6f, -3.3f, -1.5f, s * 0.35f, -3.6f + s * 0.5f, -2.5f);
			}
			b.submit(sink, pose);
			pose.popPose();
		}
	}

	private static void dragon(PoseStack pose, Cosmetics.Sink sink, float t, int light, int skin, int under, int dark, int web, boolean ember) {
		pose.pushPose();
		if (ember) { // kreist um dich und legt sich in die Kurve
			float a = t * 0.035f;
			pose.translate(cos(a) * 9 * PX, wave(t, 0.07f) * 1.5f * PX, sin(a) * 9 * PX);
			pose.mulPose(Axis.YP.rotation(-a));
			pose.mulPose(Axis.ZP.rotationDegrees(-18));
		}
		Soft m = new Soft(light);
		Soft.Colour hide = (u, w) -> mix(fur(skin).at(u, w), under, (w - 0.62f) * 8);
		m.ball(0, -2, 0, 1.45f, 1.35f, 2.7f, 24, 18, false, hide);
		tail(m, 0, -1.9f, 2, 5, 0.25f, 0.85f, 0.45f, 0.14f, skin, dark, t, 0.8f);
		for (int i = 0; i < 6; i++) { // Rueckenzacken
			float z = -1.9f + i * 0.8f, y = -2 - 1.32f * (float) Math.sqrt(Math.max(0, 1 - z * z / 7.4f));
			line(m, 0.26f, 0.02f, dark, 0, y + 0.15f, z, 0, y - 0.65f, z + 0.35f);
		}
		for (int i = 0; i < 4; i++) {
			int s = i % 2 == 0 ? -1 : 1;
			float z = i < 2 ? -1.3f : 1.4f;
			line(m, 0.4f, 0.28f, skin, s * 0.9f, -1.3f, z, s * 1.15f, -0.6f, z + 0.3f, s * 1.1f, -0.25f, z - 0.1f);
			ball(m, s * 1.1f, -0.2f, z - 0.25f, 0.36f, 0.24f, 0.48f, dark);
		}
		m.submit(sink, pose);
		pose.pushPose();
		pose.translate(0, -3 * PX, -2.5f * PX);
		pose.mulPose(Axis.YP.rotationDegrees(12 * wave(t, 0.05f)));
		pose.mulPose(Axis.XP.rotationDegrees(6 * wave(t, 0.08f)));
		Soft h = new Soft(light);
		h.ball(0, -0.3f, -0.6f, 1.45f, 1.25f, 1.35f, 24, 16, false, hide);
		h.ball(0, 0.15f, -1.8f, 0.92f, 0.62f, 0.95f, 18, 12, false, hide);
		int eye = ember ? 0xFFFFE070 : 0xFF1A1A20;
		boolean closed = blink(t, 11);
		for (int s = -1; s <= 1; s += 2) {
			if (ember && !closed) {
				h.ball(s * 0.88f, -0.65f, -1.45f, 0.32f, 0.3f, 0.2f, 12, 8, true, (u, w) -> eye);
				h.ball(s * 0.93f, -0.65f, -1.63f, 0.08f, 0.24f, 0.06f, 8, 6, false, (u, w) -> 0xFF3A0A04);
			}
			h.ball(s * 0.32f, -0.2f, -2.62f, 0.12f, 0.1f, 0.1f, 8, 6, false, (u, w) -> dark);
			h.tube(new float[]{s * 0.7f, -1.25f, -0.2f, s * 0.95f, -2, 0.4f, s * 0.9f, -2.6f, 1.2f}, new float[]{0.3f, 0.22f, 0.03f}, new int[]{0xFFF4E8C8, 0xFFE4D2A4, ember ? 0xFF3A1A12 : 0xFFC8B078}, 10, false);
		}
		if (!ember || closed) {
			eyes(h, 0.88f, -0.65f, -1.5f, 0.3f, eye, closed);
		}
		h.submit(sink, pose);
		float puff = (t % 80) / 80f; // Feuerhauch
		Cosmetics.Mesh f = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
		if (puff < 0.28f) {
			for (int k = 0; k < 8; k++) {
				float q = puff / 0.28f * 1.5f - k * 0.07f;
				if (q > 0 && q < 1) {
					f.sprite(Art.FLAME, 0.4f * sin(k * 2.1f) * q, 0.3f, -2.9f - q * 5, 0.6f + 1.2f * q, k, 1, alpha(mix(0xFFFFF0A0, 0xFFFF4A10, q), 1 - q));
				}
			}
		}
		f.submit(sink, pose);
		pose.popPose();
		if (ember) {
			Cosmetics.Mesh g = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
			for (int i = 0; i < 6; i++) {
				float k = (t * 0.022f + i / 6f) % 1f;
				g.sprite(Art.GLOW, (Cosmetics.rnd(i * 5) - 0.5f) * 3, k * 6 - 1, 1 + Cosmetics.rnd(i * 7) * 3, 0.45f * (1 - k), 0, 1, alpha(0xFFFF9A3A, 1 - k));
			}
			g.submit(sink, pose);
		}
		float ph = t * (ember ? 0.32f : 0.4f), flap = sin(ph + 0.45f * sin(ph));
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 0.95f * PX, -2.9f * PX, -0.4f * PX);
			pose.mulPose(Axis.ZP.rotationDegrees(s * (-14 + flap * 38)));
			pose.mulPose(Axis.YP.rotationDegrees(s * -10 * cos(ph)));
			pose.scale(s, 1, 1);
			Soft w = new Soft(light);
			skinWing(w, 5.6f, 3.6f, dark, web);
			w.submit(sink, pose);
			pose.popPose();
		}
		pose.popPose();
	}

	// ---- Schuhe (Bein x -2..2, y 0..12, vorn = -z) ----

	/** Schaft und Kappe aus einem Stueck: oben am Bein, unten nach vorn verlaengert. */
	private static void upper(Soft m, float top, float rx, float toe, Soft.Colour col) {
		surf(m, 28, 9, 0, 11, -0.3f, false, (u, w, o) -> {
			float y = top + (12 - top) * w, k = Cosmetics.smooth(Math.max(0, Math.min(1, (y - 9.3f) / 2))), a = u * TAU, f = sin(a) < 0 ? toe * k : 0;
			o[0] = (rx + 0.12f * k) * sq(cos(a), 4);
			o[1] = y;
			o[2] = (2.45f + f) * (sq(sin(a), 4) * (1 - 0.45f * k) + sin(a) * 0.45f * k);
		}, col);
	}

	private static void sole(Soft m, float rx, float toe, float y0, float y1, boolean glow, int c) {
		surf(m, 28, 5, 0, (y0 + y1) / 2, -0.4f, glow, (u, w, o) -> {
			float a = u * TAU, r = w < 0.2f ? 0.94f : w > 0.99f ? 0 : 1;
			o[0] = rx * r * sq(cos(a), 4);
			o[1] = y0 + (y1 - y0) * Math.min(1, w * 1.25f);
			o[2] = (sin(a) < 0 ? 2.5f + toe : 2.55f) * r * sq(sin(a), 2.7f);
		}, (u, w) -> c);
	}

	/** Wulst rund ums Bein; fluff = Fell. */
	private static void cuff(Soft m, float y, float r, float thick, int c, float fluff) {
		int n = fluff > 0 ? 57 : 25;
		float[] p = new float[n * 3], rad = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			float a = i * TAU / (n - 1);
			p[i * 3] = r * sq(cos(a), 4);
			p[i * 3 + 1] = y + fluff * 0.3f * sin(a * 4);
			p[i * 3 + 2] = r * sq(sin(a), 4);
			rad[i] = thick + fluff * (0.5f + 0.5f * sin(a * 8));
			col[i] = fluff > 0 ? mix(c, 0xFFFFFFFF, 0.5f + 0.5f * sin(a * 8)) : c;
		}
		m.tube(p, rad, col, fluff > 0 ? 8 : 6, false);
	}

	private static void laces(Soft m, int c) {
		for (int i = 0; i < 3; i++) {
			float y = 9.5f + i * 0.55f, z = -2.55f - 0.42f * i * i * 0.5f;
			line(m, 0.12f, 0.12f, c, -1, y, z + 0.05f, 0, y + 0.12f, z - 0.12f, 1, y, z + 0.05f);
		}
	}

	private static void petals(Soft m, float x, float y, float z, float r, int c, int mid) {
		for (int i = 0; i < 5; i++) {
			float a = i * TAU / 5 - TAU / 4;
			m.ball(x + cos(a) * r, y + sin(a) * r * 0.8f, z - sin(a) * r * 0.45f, r * 0.72f, r * 0.62f, 0.2f, 12, 7, false, (u, w) -> c);
		}
		ball(m, x, y, z - 0.18f, r * 0.42f, r * 0.42f, 0.2f, mid);
	}

	/** Fertige Formen, die sich nie aendern. */
	private static final java.util.Map<String, Soft> STILL = new java.util.HashMap<>();

	private static Soft still(String key, java.util.function.Consumer<Soft> build) {
		Soft s = STILL.get(key);
		if (s == null) {
			float before = Soft.detail;
			Soft.detail = 0.65f;
			s = new Soft(0);
			build.accept(s);
			Soft.detail = before;
			STILL.put(key, s);
		}
		return s;
	}

	static boolean shoe(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light, int side) {
		Soft m = new Soft(light);
		float pulse = 0.5f + 0.5f * wave(t * 0.18f, 1);
		switch (id) {
			case "butterfly_sneakers" -> {
				still(id, q -> {
				upper(q, 8.9f, 2.42f, 0.95f, (u, w) -> mix(mix(0xFF4F93FF, 0xFF1E55C8, w), 0xFFF4F8FF, w > 0.72f && sin(u * TAU) < -0.55f ? 1 : 0));
				cuff(q, 8.95f, 2.4f, 0.24f, 0xFFF4F8FF, 0);
				sole(q, 2.68f, 1.2f, 11.9f, 12.7f, false, 0xFFFFFFFF);
				laces(q, 0xFFFFFFFF);
				}).submit(sink, pose, light);
				float flap = 34 + 30 * wave(t, 0.4f);
				for (int s = -1; s <= 1; s += 2) { // kleiner Schmetterling an der Aussenseite, schlaegt mit den Fluegeln
					pose.pushPose();
					pose.translate(-side * 2.6f * PX, 10.4f * PX, 0.3f * PX);
					pose.mulPose(Axis.YP.rotationDegrees(side * 90));
					pose.mulPose(Axis.YP.rotationDegrees(s * flap));
					Soft w = new Soft(light);
					w.ball(s * 0.95f, -0.5f, 0, 0.95f, 0.8f, 0.06f, 16, 9, true, (u, k) -> mix(0xFF9CEBFF, 0xFF2F9BFF, k));
					w.ball(s * 0.7f, 0.55f, 0, 0.62f, 0.55f, 0.06f, 14, 8, true, (u, k) -> mix(0xFF6AC8FF, 0xFF1C62E8, k));
					w.submit(sink, pose);
					pose.popPose();
				}
				return true;
			}
			case "sakura_slippers" -> {
				still(id + side, q -> {
				upper(q, 9.9f, 2.5f, 0.95f, (u, w) -> mix(0xFFFFE3EE, 0xFFF9B9D1, w));
				cuff(q, 9.9f, 2.45f, 0.36f, 0xFFFFD9E7, 0.22f);
				sole(q, 2.68f, 1.15f, 12, 12.65f, false, 0xFFFFFFFF);
				petals(q, 0, 10.75f, -3.2f, 0.72f, 0xFFFF8DB8, 0xFFFFDC6A);
				petals(q, -side * 2.55f, 11.1f, 0.4f, 0.4f, 0xFFFFC2D8, 0xFFFFDC6A);
				}).submit(sink, pose, light);
			}
			case "frost_boots" -> {
				sole(m, 2.66f, 1.15f, 12, 12.7f, true, mix(0xFF4AA8FF, 0xFFD6F4FF, pulse));
				still(id, q -> {
				upper(q, 7.2f, 2.42f, 0.95f, (u, w) -> mix(mix(0xFFF2FAFF, 0xFF9CCBF4, w), 0xFFFFFFFF, Math.max(0, sin(u * 60 + w * 30) * sin(w * 44 - u * 25)) * 0.35f));
				cuff(q, 7.2f, 2.45f, 0.42f, 0xFFDCEBFA, 0.3f);
				for (int s = -1; s <= 1; s += 2) {
					for (int i = 0; i < 4; i++) { // Eiskristalle
						float y = 11.4f - i * 0.9f, z = 1.3f - i * 0.55f, l = 1.1f - 0.12f * i;
						q.tube(new float[]{s * 2.35f, y, z, s * (2.35f + l * 0.55f), y - l * 0.5f, z + 0.15f, s * (2.35f + l), y - l * 1.3f, z + 0.3f}, new float[]{0.3f, 0.24f, 0.02f}, new int[]{0xF0BFE4FF, 0xE0D8F2FF, 0xFFFFFFFF}, 6, true);
					}
				}
				}).submit(sink, pose, light);
			}
			case "dark_boots" -> {
				sole(m, 2.68f, 1.2f, 11.95f, 12.65f, true, mix(0xFF6A2ACF, 0xFFCBA0FF, pulse));
				still(id, q -> {
				upper(q, 6.8f, 2.42f, 0.95f, (u, w) -> mix(0xFF3A3048, 0xFF17131F, w * 1.2f));
				cuff(q, 6.85f, 2.42f, 0.28f, 0xFF4C3E62, 0);
				for (int i = 0; i < 2; i++) {
					float y = 7.9f + i * 1.3f;
					cuff(q, y, 2.48f, 0.2f, 0xFF4A3B60, 0);
					ball(q, 0, y, -2.72f, 0.5f, 0.38f, 0.14f, 0xFFD9D2E6);
					ball(q, 0, y, -2.8f, 0.26f, 0.18f, 0.12f, 0xFF17131F);
				}
				}).submit(sink, pose, light);
			}
			default -> {
				return false;
			}
		}
		m.submit(sink, pose);
		return true;
	}

	// ---- Stirn- und Armbaender ----

	/** Weiches Band um einen Quader (Mitte x, z = 0, halbe Breite r). */
	static void band(Soft m, float x, float r, float y0, float y1, float thick, boolean glow, Soft.Colour col) {
		surf(m, 36, 6, x, (y0 + y1) / 2, 0, glow, (u, w, o) -> {
			float a = u * TAU, b = w * PI, q = r + thick * (float) Math.sqrt(Math.max(0, sin(b)));
			o[0] = x + q * sq(cos(a), 8);
			o[1] = (y0 + y1) / 2 - (y1 - y0) / 2 * sq(cos(b), 4);
			o[2] = q * sq(sin(a), 8);
		}, col);
	}

	static boolean armband(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		float y0 = 5, y1 = 6.5f, r = 2.05f;
		switch (id) {
			case "gold" -> {
				band(m, -1, r, y0, y1, 0.42f, false, (u, w) -> mix(0xFFFFE48A, 0xFFB07A14, 0.5f + 0.5f * sin(w * 9 + 0.6f)));
				for (int i = 0; i < 4; i++) {
					float a = i * TAU / 4;
					ball(m, -1 + cos(a) * 2.5f, 5.75f, sin(a) * 2.5f, 0.42f, 0.42f, 0.42f, 0xFFC8901E);
					bright(m, -1 + cos(a) * 2.68f, 5.75f, sin(a) * 2.68f, 0.3f, mix(0xFF20C8E0, 0xFFC8FBFF, 0.5f + 0.5f * wave(t * 0.12f + i, 1)));
				}
			}
			case "rainbow_band" -> band(m, -1, r, y0, y1, 0.42f, false, (u, w) -> Cosmetics.hsv(u + t * 0.008f, 0.72f, 1, 0xFF));
			case "glow" -> {
				band(m, -1, r, y0, y1, 0.4f, false, (u, w) -> 0xFF1A2230);
				band(m, -1, r + 0.18f, 5.4f, 6.1f, 0.4f, true, (u, w) -> mix(0xFF1FB8FF, 0xFFE0FBFF, (float) Math.pow(0.5f + 0.5f * cos(u * TAU * 2 - t * 0.12f), 3)));
			}
			case "spikes" -> {
				band(m, -1, r, y0, y1, 0.42f, false, (u, w) -> mix(0xFF3A3A44, 0xFF15151A, w));
				for (int i = 0; i < 12; i++) {
					float a = i * TAU / 12, c = sq(cos(a), 8), s = sq(sin(a), 8), l = (float) Math.sqrt(c * c + s * s);
					line(m, 0.36f, 0.02f, 0xFFDCE2EC, -1 + c * 2.35f, 5.75f, s * 2.35f, -1 + c * 2.35f + c / l * 1.2f, 5.75f, s * 2.35f + s / l * 1.2f);
				}
			}
			default -> {
				band(m, -1, r, y0, y1, 0.42f, false, (u, w) -> mix(0xFFFF5A52, 0xFFA81C1C, w));
				band(m, -1, r + 0.1f, 5.6f, 5.9f, 0.42f, false, (u, w) -> 0xFFFFFFFF);
			}
		}
		m.submit(sink, pose);
		return true;
	}

	static void headband(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		Soft m = new Soft(light);
		switch (id) {
			case "sport" -> {
				band(m, 0, 4.55f, -6.5f, -4.7f, 0.5f, false, (u, w) -> mix(0xFFFFFFFF, 0xFFCFD6E2, 0.5f + 0.5f * cos(u * TAU * 40)));
				band(m, 0, 4.66f, -5.85f, -5.35f, 0.5f, false, (u, w) -> Ui.deep(0xFF));
			}
			case "rainbow_head" -> band(m, 0, 4.55f, -6.4f, -4.8f, 0.5f, false, (u, w) -> Cosmetics.hsv(u + t * 0.008f, 0.72f, 1, 0xFF));
			default -> {
				band(m, 0, 4.55f, -6.4f, -4.7f, 0.45f, false, (u, w) -> mix(mix(0xFFDE3540, 0xFF8E1820, w), 0xFF6A1018, 0.35f * Math.max(0, sin(u * TAU * 3 + w * 9))));
				ball(m, 0, -5.5f, 5.2f, 0.95f, 0.8f, 0.6f, 0xFFA81E28); // Knoten
				for (int s = -1; s <= 1; s += 2) {
					ball(m, s * 0.85f, -5.5f, 5.15f, 0.6f, 0.95f, 0.4f, 0xFFC22631);
				}
			}
		}
		m.submit(sink, pose);
	}
}
