package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * Die drei Welten-Sets (Overworld, Nether, End): Fluegel, Umhang, Rauten-Schild und schwebende Runen. Die Bilder malt
 * {@link RealmArt}, hier bekommen sie Dicke, Bewegung und ihren Platz am Spieler.
 */
final class CosmeticsRealm {
	private CosmeticsRealm() {}

	static int realm(String id) {
		return id.startsWith("overworld_") ? 0 : id.startsWith("nether_") ? 1 : id.startsWith("end_") ? 2 : -1;
	}

	static boolean isShield(String id) {
		return id != null && id.endsWith("_shield") && realm(id) >= 0;
	}

	// ---------- Relief: aus einem Bild wird ein Koerper ----------

	/** Vierecke eines Reliefs: je Ecke x, y (Bild) und Hoehe, dazu Normale, Pixel und Helligkeit der Seite. */
	private static final class Relief {
		private float[] q = new float[16 * 1024];
		private int[] cell = new int[1024];
		private int n;
		final RealmArt.Pic pic;

		Relief(RealmArt.Pic p, float x0, float y0) {
			pic = p;
			float c = RealmArt.CELL;
			for (int j = 0; j < p.h; j++) {
				for (int i = 0; i < p.w; i++) {
					int o = j * p.w + i;
					if (p.col[o] == 0) {
						continue;
					}
					float x = x0 + i * c, y = y0 + j * c, a = p.out[o], b = -p.in[o];
					put(o, x, y, a, x + c, y, a, x + c, y + c, a, x, y + c, a, 0, 0, 1, 1);
					put(o, x, y, b, x + c, y, b, x + c, y + c, b, x, y + c, b, 0, 0, -1, 1);
					for (int s = 0; s < 4; s++) {
						int dx = s == 0 ? -1 : s == 1 ? 1 : 0, dy = s == 2 ? -1 : s == 3 ? 1 : 0;
						boolean near = p.filled(i + dx, j + dy);
						int k = near ? o + dy * p.w + dx : -1;
						float px = dx > 0 ? x + c : x, py = dy > 0 ? y + c : y, qx = dx == 0 ? x + c : px, qy = dy == 0 ? y + c : py;
						float shade = dy < 0 ? 1 : dy > 0 ? 0.62f : 0.8f;
						if (!near) {
							put(o, px, py, a, qx, qy, a, qx, qy, b, px, py, b, dx, dy, 0, shade);
							continue;
						}
						if (p.out[k] < a - 0.04f) {
							put(o, px, py, a, qx, qy, a, qx, qy, p.out[k], px, py, p.out[k], dx, dy, 0, shade);
						}
						if (-p.in[k] > b + 0.04f) {
							put(o, px, py, -p.in[k], qx, qy, -p.in[k], qx, qy, b, px, py, b, dx, dy, 0, shade);
						}
					}
				}
			}
		}

		private void put(int o, float... v) {
			if (n * 16 + 16 > q.length) {
				q = java.util.Arrays.copyOf(q, q.length * 2);
				cell = java.util.Arrays.copyOf(cell, cell.length * 2);
			}
			System.arraycopy(v, 0, q, n * 16, 16);
			cell[n++] = o;
		}

		private int[] colours(int realm, float t) {
			int[] c = new int[pic.col.length];
			for (int i = 0; i < c.length; i++) {
				if (pic.col[i] != 0) {
					c[i] = pic.at(realm, i, t);
				}
			}
			return c;
		}

		private static int dim(int c, float k) {
			return k == 1 ? c : 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k);
		}

		/** Fluegel: tip biegt die Spitze, low den unteren Fluegel (beide wachsen quadratisch). */
		Soft wing(int realm, float t, float tip, float low) {
			Soft m = new Soft(0);
			int[] c = colours(realm, t);
			for (int k = 0; k < n; k++) {
				int o = k * 16, i = cell[k];
				int col = dim(c[i], q[o + 15]);
				for (int e = 0; e < 4; e++) {
					float x = q[o + e * 3], y = q[o + e * 3 + 1];
					float a = Math.max(0, x) / 15f, b = Math.max(0, y - 1) / 13f;
					m.corner(x, y, q[o + e * 3 + 2] + tip * a * a + low * b * b, q[o + 12], q[o + 13], q[o + 14], col, pic.glow[i]);
				}
			}
			return m;
		}

		/** Schild: die Hoehe zeigt vom Arm weg (+x), das Bild steht in z/y. */
		Soft shield(int realm, float t) {
			Soft m = new Soft(0);
			int[] c = colours(realm, t);
			for (int k = 0; k < n; k++) {
				int o = k * 16, i = cell[k];
				int col = dim(c[i], q[o + 15]);
				for (int e = 0; e < 4; e++) {
					m.corner(q[o + e * 3 + 2], q[o + e * 3 + 1], q[o + e * 3], q[o + 14], q[o + 13], q[o + 12], col, pic.glow[i]);
				}
			}
			return m;
		}
	}

	private static final Relief[] WING = new Relief[3], SHIELD = new Relief[3];

	// ---------- Fluegel ----------

	/** In Ruhe halb offen und langsam atmend, beim Laufen vom Wind nach hinten gedrueckt, in der Luft weit offen. */
	static void wings(String id, Motion mo, WingPhysics.State st, PoseStack pose, Cosmetics.Sink sink, float t, boolean hasCape, int light) {
		int realm = realm(id);
		if (WING[realm] == null) {
			WING[realm] = new Relief(RealmArt.wing(realm), RealmArt.WU, RealmArt.WV);
		}
		float ph = st.phase, amp = st.amp;
		float flap = (float) Math.sin(ph + 0.45f * Math.sin(ph)), late = (float) Math.cos(ph - 0.6f), later = (float) Math.cos(ph - 1.5f);
		float open = 46 - 34 * st.spread + st.sweep * 0.9f + 15 * amp * flap;
		float lift = 5 * st.spread + 6 * amp * flap + st.lift * 0.8f;
		float tip = 1.6f - 3.4f * amp * late + st.sweep * 0.05f - st.glide;
		float low = 1.2f - 2.6f * amp * later + st.sweep * 0.12f;
		Soft wing = mo.mesh(id, () -> WING[realm].wing(realm, t, tip, low));
		for (int s = -1; s <= 1; s += 2) {
			float o = Math.max(-6, Math.min(84, open - s * st.turn));
			pose.pushPose();
			pose.translate(s * (hasCape ? 3.4f : 1.4f) / 16f, 5.6f / 16f, (hasCape ? 3.5f : 2.7f) / 16f);
			pose.mulPose(Axis.YP.rotationDegrees(-s * o));
			pose.mulPose(Axis.ZP.rotationDegrees(-s * lift));
			pose.mulPose(Axis.XP.rotationDegrees(6 + st.sweep * 0.25f));
			pose.scale(s * 0.9f, 0.9f, 0.9f);
			wing.submit(sink, pose, light);
			if (Settings.CO_PARTICLES.bool()) {
				Cosmetics.Mesh fx = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
				for (int i = 0; i < 6; i++) { // Funken loesen sich vom Rand und treiben nach hinten weg
					float at = t / 60f + Cosmetics.rnd(i * 13 + s), life = at - (float) Math.floor(at);
					float x = 9 + Cosmetics.rnd(i * 7 + 3) * 5, y = 2 + Cosmetics.rnd(i * 11) * 9 - (i % 2) * 9;
					fx.dot(x + life * 2.5f, y + (realm == RealmArt.OVERWORLD ? 3 : -4) * life, 0.8f + life * 3.5f, 0.27f * (1 - life * 0.7f),
							Cosmetics.alpha(RealmArt.tone(realm, 0.6f + 0.3f * Cosmetics.rnd(i)), Math.min(1, life * 6) * (1 - life)), true);
				}
				fx.submit(sink, pose);
			}
			pose.popPose();
		}
	}

	// ---------- Schild ----------

	/** Raute aussen am linken Arm, davor und dahinter schwebt je ein Winkel. */
	static void shield(String id, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		int realm = realm(id);
		if (SHIELD[realm] == null) {
			SHIELD[realm] = new Relief(RealmArt.shield(realm), RealmArt.SZ, RealmArt.SY);
		}
		float wave = t * (float) Math.PI / 30;
		pose.pushPose();
		pose.translate(3.9f / 16f, (5.2f + 0.25f * (float) Math.sin(wave)) / 16f, 0);
		pose.scale(0.88f, 0.88f, 0.88f);
		mo.mesh(id, () -> SHIELD[realm].shield(realm, t)).submit(sink, pose, light);
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		m.add(-1.2f, -2.6f, -1.6f, 0.2f, 2.6f, 1.6f, RealmArt.metal(realm, 0.3f)); // Halterung am Arm
		m.add(-1.3f, -3f, -0.7f, 0.1f, 3f, 0.7f, RealmArt.metal(realm, 0.62f));
		for (int s = -1; s <= 1; s += 2) {
			float z = s * (7.6f + 0.45f * (float) Math.sin(wave + s)), y = 0.35f * (float) Math.cos(wave + s * 2);
			for (int k = -6; k < 6; k++) {
				float in = -s * Math.abs(k + 0.5f) * 0.5f; // Winkel, die Spitze zeigt nach aussen
				m.glow(-0.9f, y + k * 0.62f, z + in - 0.5f, 0.1f, y + k * 0.62f + 0.62f, z + in + 0.5f, RealmArt.tone(realm, 0.74f - Math.abs(k + 0.5f) * 0.05f));
				m.add(-1.1f, y + k * 0.62f, z + in - s - 0.5f, 0.3f, y + k * 0.62f + 0.62f, z + in - s + 0.5f, RealmArt.metal(realm, 0.7f - (k + 6) * 0.03f));
			}
		}
		m.submit(sink, pose);
		pose.popPose();
	}

	// ---------- Runen ----------

	/** Duenne Runen, die mit Abstand um den Spieler aufsteigen und beim Laufen zurueckbleiben. */
	static void runes(int realm, Motion mo, PoseStack pose, Cosmetics.Sink sink, float t) {
		for (int i = 0; i < 14; i++) {
			float at = t / 120f + Cosmetics.rnd(i * 5 + 1);
			int gen = (int) Math.floor(at);
			float life = at - gen, show = Math.min(1, Math.min(life, 1 - life) * 7);
			if (show < 0.05f) {
				continue;
			}
			int seed = i * 31 + gen * 101;
			double a = (i * 0.382 + Cosmetics.rnd(seed) * 0.12) * Math.PI * 2 + life * 0.35;
			float r = 12.5f + Cosmetics.rnd(seed + 3) * 8;
			float x = (float) Math.cos(a) * r, z = (float) Math.sin(a) * r, y = 22 - (i * 0.618f % 1) * 30 - life * 6;
			float drift = life * 1.6f, s = 0.36f;
			pose.pushPose();
			pose.translate((x + mo.windX * drift) / 16, (y + mo.windY * drift) / 16, (z + mo.windZ * drift) / 16);
			pose.mulPose(Axis.YP.rotation((float) (Math.PI / 2 - a)));
			int c = Cosmetics.alpha(i % 5 == 0 ? RealmArt.tone(realm, 0.8f) : RealmArt.RUNE[realm], show);
			Cosmetics.Mesh m = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
			for (int gy = 0; gy < 5; gy++) {
				for (int gx = 0; gx < 5; gx++) {
					if (RealmArt.lit(seed, gx, gy)) {
						int end = gx;
						while (RealmArt.lit(seed, end + 1, gy)) {
							end++;
						}
						m.glow((gx - 2.5f) * s, (gy - 2.5f) * s, -0.05f, (end - 1.5f) * s, (gy - 1.5f) * s, 0.05f, c);
						gx = end;
					}
				}
			}
			m.submit(sink, pose);
			pose.popPose();
		}
	}
}
