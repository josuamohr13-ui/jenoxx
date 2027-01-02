package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Zeichnet die Pixel-Modelle aus {@link Rig} mit ihrer eigenen Textur. */
final class RigDraw {
	/** Fertig ausgerechnete Haltung: je Ecke Ort, Normale, Textur. Jeder Spieler hat seine eigene, denn gezeichnet wird erst spaeter. */
	static final class Mesh {
		private float[] v = new float[4096];
		private int n;
		private long at;
		private boolean edges;
	}

	/** So lange gilt eine Haltung (ns): oefter als 200-mal in der Sekunde sieht niemand, spart bei vielen FPS aber viel Arbeit. */
	private static final long KEEP = 5_000_000L;
	private static final java.util.Map<String, Mesh> ALONE = new java.util.HashMap<>();

	private RigDraw() {}

	/** key = Name der Textur, act = bringt das Modell in die Haltung von jetzt. */
	static void draw(String key, Rig rig, Runnable act, PoseStack pose, Cosmetics.Sink sink, int light, float up) {
		if (!Art.textured()) {
			act.run();
			cells(rig, pose, sink, light, up);
			return;
		}
		var tex = Art.still("rig/" + key, rig);
		if (tex == null) {
			return;
		}
		boolean edges = Soft.detail > 0.5f;
		Mesh m = (Cosmetics.motion == null ? ALONE : Cosmetics.motion.poses).computeIfAbsent(key, k -> new Mesh());
		long now = System.nanoTime();
		if (m.n == 0 || now - m.at > KEEP || m.edges != edges || PreviewExport.exporting) {
			act.run();
			bake(rig, m, up, edges);
			m.at = now;
		}
		int turn = Cosmetics.mirrored(pose) ? 3 : 0;
		float[] top = Cosmetics.glowUp();
		sink.submit(pose, tex, (p, vc) -> {
			float[] shine = Cosmetics.local(p, top), v = m.v;
			Emit to = new Emit(vc, p);
			for (int q = 0, n = m.n; q < n; q += 4) {
				int f = q * 8;
				boolean glow = v[f + 6] > 0.5f; // die leuchtenden Bilder liegen rechts auf der Textur
				if (glow && shine != null) {
					to.face(shine[0], shine[1], shine[2]);
				} else {
					to.face(v[f + 3], v[f + 4], v[f + 5]);
				}
				int l = glow ? Cosmetics.FULL_BRIGHT : light;
				for (int i = 0; i < 4; i++) {
					int o = (q + (i ^ turn)) * 8;
					to.at(v[o], v[o + 1], v[o + 2], -1, v[o + 6], v[o + 7], OverlayTexture.NO_OVERLAY, l);
				}
			}
		});
	}

	/** Sache zu einem Emote an der jetzigen Stelle zeichnen. */
	static void prop(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light) {
		RigWear.Wear w = RigProps.get(id);
		draw("prop/" + id, w.rig, () -> w.pose(new RigWear.Act(t, 0, 0, 0, 0)), pose, sink, light, 0.35f);
	}

	static void prop(String id, PoseStack pose, Cosmetics.Sink sink, float t, int light, float x, float y, float z, float size) {
		if (size < 0.02f) {
			return;
		}
		pose.pushPose();
		pose.translate(x / 16f, y / 16f, z / 16f);
		pose.scale(size, size, size);
		prop(id, pose, sink, t, light);
		pose.popPose();
	}

	/** Vorschau im Launcher kennt nur Farben: jeder Bildpunkt wird eine eigene kleine Flaeche (gleiche nebeneinander und untereinander zusammen). */
	private static void cells(Rig rig, PoseStack pose, Cosmetics.Sink sink, int light, float up) {
		Mesh m = new Mesh();
		bake(rig, m, up, true);
		boolean rough = PreviewExport.rough;
		sink.submit(pose, (p, vc) -> {
			Emit to = new Emit(vc, p);
			for (int q = 0; q < m.n; q += 4) {
				float[] v = m.v;
				int f = q * 8;
				boolean glow = v[f + 6] >= 0.5f;
				to.face(v[f + 3], v[f + 4], v[f + 5]);
				int l = glow ? Cosmetics.FULL_BRIGHT : light, a = 0;
				// Ecke links oben im Bild, dann die zwei Kanten nach rechts und nach unten
				for (int i = 1; i < 4; i++) {
					if (v[(q + i) * 8 + 6] < v[(q + a) * 8 + 6] - 1e-6f || v[(q + i) * 8 + 6] < v[(q + a) * 8 + 6] + 1e-6f && v[(q + i) * 8 + 7] < v[(q + a) * 8 + 7] - 1e-6f) {
						a = i;
					}
				}
				int o = (q + a) * 8, n1 = (q + (a + 1) % 4) * 8, n2 = (q + (a + 3) % 4) * 8, far = (q + (a + 2) % 4) * 8;
				if (v[far + 6] == v[o + 6]) { // Rand: das Bild ist nur eine Spalte breit
					o = q * 8;
					n1 = (q + 1) * 8;
					n2 = (q + 3) * 8;
					far = (q + 2) * 8;
				}
				boolean swap = v[n1 + 6] == v[o + 6] && v[far + 6] != v[o + 6];
				int r = swap ? n2 : n1, d = swap ? n1 : n2;
				float s = glow ? 0.5f : 0, u0 = (v[o + 6] - s) * 2 * rig.tw, v0 = v[o + 7] * rig.th, u1 = (v[far + 6] - s) * 2 * rig.tw, v1 = v[far + 7] * rig.th;
				int w = rough ? 1 : Math.max(1, Math.round(Math.abs(u1 - u0))), h = rough ? 1 : Math.max(1, Math.round(Math.abs(v1 - v0)));
				int[] from = glow ? rig.light : rig.base, pic = new int[w * h];
				for (int i = 0; i < pic.length; i++) {
					pic[i] = texel(rig, from, u0, v0, u1, v1, (i % w + 0.5f) / w, (i / w + 0.5f) / h);
				}
				for (int y = 0; y < h; y++) {
					for (int x = 0; x < w; ) {
						int c = pic[y * w + x], x0 = x, y1 = y + 1;
						while (++x < w && pic[y * w + x] == c) {
							continue;
						}
						for (boolean same = c >>> 24 != 0; same && y1 < h; ) {
							for (int i = x0; i < x && same; i++) {
								same = pic[y1 * w + i] == c;
							}
							if (same) {
								java.util.Arrays.fill(pic, y1 * w + x0, y1 * w + x, 0); // schon dabei
								y1++;
							}
						}
						if (rough) {
							c = -1;
						}
						if (c >>> 24 == 0) {
							continue;
						}
						float a0 = x0 / (float) w, a1 = x / (float) w, b0 = y / (float) h, b1 = y1 / (float) h;
						float[][] k = {{a0, b0}, {a1, b0}, {a1, b1}, {a0, b1}};
						for (float[] e : k) {
							to.at(v[o] + (v[r] - v[o]) * e[0] + (v[d] - v[o]) * e[1], v[o + 1] + (v[r + 1] - v[o + 1]) * e[0] + (v[d + 1] - v[o + 1]) * e[1],
									v[o + 2] + (v[r + 2] - v[o + 2]) * e[0] + (v[d + 2] - v[o + 2]) * e[1], c, 0.5f, 0.5f, OverlayTexture.NO_OVERLAY, l);
						}
					}
				}
			}
		});
	}

	private static int texel(Rig rig, int[] from, float u0, float v0, float u1, float v1, float a, float b) {
		int x = (int) (u0 + (u1 - u0) * a), y = (int) (v0 + (v1 - v0) * b);
		return from[Math.max(0, Math.min(rig.th - 1, y)) * rig.tw + Math.max(0, Math.min(rig.tw - 1, x))];
	}

	private static void bake(Rig rig, Mesh m, float up, boolean edges) {
		m.n = 0;
		m.edges = edges;
		rig.bake((x, y, z, nx, ny, nz, u, v, glow) -> {
			int o = m.n++ * 8;
			if (o + 8 > m.v.length) {
				m.v = java.util.Arrays.copyOf(m.v, m.v.length * 2);
			}
			float[] to = m.v;
			to[o] = x / 16f;
			to[o + 1] = y / 16f;
			to[o + 2] = z / 16f;
			to[o + 3] = nx;
			to[o + 4] = ny;
			to[o + 5] = nz;
			to[o + 6] = u / 2 + (glow ? 0.5f : 0);
			to[o + 7] = v;
		}, up, edges);
	}
}
