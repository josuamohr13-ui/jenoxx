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
