package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pixel-Stil fuer Fluegel, die sonst aus einzelnen 3D-Federn bestehen: einmal flach ausgebreitet von hinten "abmalen",
 * daraus macht {@link PixelArt} das Pixelbild. So sehen alle Fluegel im Pixel-Stil aus einem Guss aus.
 */
final class PixelWings {
	private static final List<String> MADE = List.of("seraph_wings", "fallen_wings", "aurora_wings", "raven_wings", "fir_wings", "glass_wings", "obsidian_wings");
	private static final float FINE = 0.15f, HINGE = 3.7f;
	private static final Map<String, Object> DONE = new HashMap<>();
	private static final Map<String, WingShapes.Sprite> STILL = new HashMap<>();

	private PixelWings() {}

	/** Feines Bild dieses Fluegels (Ansatz bei u = 0, 2 Pixel unter der Schulter) oder null. */
	static WingShapes.Sprite sprite(String id, Motion motion) {
		if (!MADE.contains(id)) {
			return null;
		}
		Object o = DONE.computeIfAbsent(id, k -> {
			WingShapes.Sprite s = take(k, motion);
			return s == null ? "" : s;
		});
		return o instanceof WingShapes.Sprite s ? s : null;
	}

	private static WingShapes.Sprite take(String id, Motion motion) {
		WingPhysics.State st = new WingPhysics.State();
		st.amp = 1;
		st.phase = 1.19f; // ganz offen
		st.lift = -17.5f; // gerade zur Seite
		List<float[]> quads = new java.util.ArrayList<>();
		boolean was = PreviewExport.exporting;
		int look = Cosmetics.look();
		PreviewExport.exporting = true;
		Cosmetics.look(0);
		try {
			PoseStack pose = new PoseStack();
			Cosmetics.Sink sink = (p, geo) -> quads.addAll(PreviewExport.quads(p, geo));
			switch (id) {
				case "glass_wings", "obsidian_wings" -> CosmeticsGlass.wings(id, motion, st, pose, sink, 40, false, 0);
				case "fir_wings" -> CosmeticsXmas.wings(id, motion, st, pose, sink, 40, false, 0);
				case "seraph_wings", "fallen_wings" -> CosmeticsAngel.wings(id, motion, st, pose, sink, 40, false, 0);
				default -> CosmeticsNova.wings(id, motion, st, pose, sink, 40, false, 0);
			}
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Pixel-Fluegel " + id + " nicht gemalt", e);
			return null;
		} finally {
			PreviewExport.exporting = was;
			Cosmetics.look(look);
		}
		// nur der rechte Fluegel; was weit weg fliegt (Funken, fallende Federn), zaehlt nicht
		quads.removeIf(q -> q[0] + q[3] + q[6] + q[9] < 4 * 1.2f || Math.abs(q[0]) > 40 || Math.abs(q[1]) > 40);
		if (quads.size() < 4) {
			return null;
		}
		float u0 = 99, v0 = 99, u1 = -99, v1 = -99;
		for (float[] q : quads) {
			for (int i = 0; i < 4; i++) {
				u0 = Math.min(u0, q[i * 3]);
				u1 = Math.max(u1, q[i * 3]);
				v0 = Math.min(v0, q[i * 3 + 1]);
				v1 = Math.max(v1, q[i * 3 + 1]);
			}
		}
		u0 -= 0.3f;
		v0 -= 0.3f;
		int w = (int) Math.ceil((u1 - u0 + 0.3f) / FINE), h = (int) Math.ceil((v1 - v0 + 0.3f) / FINE);
		int[] px = new int[w * h];
		byte[] info = new byte[w * h];
		quads.sort((a, b) -> Float.compare(a[2] + a[5] + a[8] + a[11], b[2] + b[5] + b[8] + b[11])); // vom Ruecken weg = naeher am Betrachter
		for (float[] q : quads) {
			fill(px, info, w, h, q, u0, v0, FINE);
		}
		float reach = u1 - HINGE;
		WingShapes.Sprite s = new WingShapes.Sprite(u0 - HINGE, v0 - 2, FINE, w, h, px, info, Math.max(1, reach));
		s.id = id;
		return s;
	}

	private static final List<String> CAPES = List.of("heaven_cape", "fallen_cape", "santa_cape");

	/** Umhaenge, deren Bild aus Formen besteht: einmal glatt haengend abgemalt (10 x 16 Modell-Pixel, von hinten gesehen) oder null. */
	static WingShapes.Sprite cape(String id) {
		if (!CAPES.contains(id)) {
			return null;
		}
		Object o = DONE.computeIfAbsent(id, k -> {
			boolean xmas = k.equals("santa_cape");
			int gx = xmas ? 10 : CosmeticsAngel.GX, gy = xmas ? 22 : CosmeticsAngel.GY, w = Art.CAPE_W, h = Art.CAPE_H;
			float[] s = new float[(gx + 1) * (gy + 1) * 6];
			for (int j = 0, i = 0; j <= gy; j++) {
				for (int x = 0; x <= gx; x++, i += 6) {
					s[i] = (x / (float) gx - 0.5f) * 10;
					s[i + 1] = 16f * j / gy;
					s[i + 5] = 1;
				}
			}
			List<float[]> quads = new java.util.ArrayList<>();
			boolean was = PreviewExport.exporting;
			int look = Cosmetics.look();
			PreviewExport.exporting = true;
			Cosmetics.look(0);
			try {
				Soft m = xmas ? CosmeticsXmas.cape(s, gx, gy, 40) : CosmeticsAngel.cape(k, s, 40);
				m.submit((p, geo) -> quads.addAll(PreviewExport.quads(p, geo)), new PoseStack(), 0);
			} catch (RuntimeException e) {
				JenoXxClient.LOGGER.warn("Pixel-Umhang " + k + " nicht gemalt", e);
				return "";
			} finally {
				PreviewExport.exporting = was;
				Cosmetics.look(look);
			}
			int[] px = new int[w * h];
			byte[] info = new byte[w * h];
			quads.sort((a, b) -> Float.compare(a[2] + a[5] + a[8] + a[11], b[2] + b[5] + b[8] + b[11]));
			for (float[] q : quads) {
				for (int i = 0; i < 12; i += 3) {
					q[i] = -q[i]; // von hinten liegt +x links
				}
				fill(px, info, w, h, q, -5, 0, 10f / w);
			}
			return new WingShapes.Sprite(-5, 0, 10f / w, w, h, px, info, 10);
		});
		return o instanceof WingShapes.Sprite s ? s : null;
	}

	/** Ein Viereck flach ins Bild malen (x, y je Ecke, Farbe an Stelle 12, leuchtet an Stelle 13). */
	private static void fill(int[] px, byte[] info, int w, int h, float[] q, float u0, float v0, float cell) {
		float ax = q[6] - q[0], ay = q[7] - q[1], az = q[8] - q[2], bx = q[9] - q[3], by = q[10] - q[4], bz = q[11] - q[5];
		float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (l < 1e-5f || Math.abs(nz) < 1e-5f) {
			return;
		}
		if (nz < 0) {
			ny = -ny;
		}
		boolean glow = q[13] > 0;
		int col = Float.floatToRawIntBits(q[12]), c = glow ? col : PixelArt.tone(col, -1.6f * (1 - Math.abs(nz) / l) + (ny < 0 ? 0.8f : -0.9f) * Math.abs(ny) / l), al = col >>> 24;
		if (al < 20) {
			return;
		}
		float[] x = new float[4], y = new float[4];
		float x0 = 1e9f, x1 = -1e9f, y0 = 1e9f, y1 = -1e9f;
		for (int i = 0; i < 4; i++) {
			x[i] = (q[i * 3] - u0) / cell;
			y[i] = (q[i * 3 + 1] - v0) / cell;
			x0 = Math.min(x0, x[i]);
			x1 = Math.max(x1, x[i]);
			y0 = Math.min(y0, y[i]);
			y1 = Math.max(y1, y[i]);
		}
		for (int j = Math.max(0, (int) y0); j <= Math.min(h - 1, (int) y1); j++) {
			for (int i = Math.max(0, (int) x0); i <= Math.min(w - 1, (int) x1); i++) {
				boolean in = false;
				for (int k = 0, p = 3; k < 4; p = k++) {
					if (y[k] > j + 0.5f != y[p] > j + 0.5f && i + 0.5f < (x[p] - x[k]) * (j + 0.5f - y[k]) / (y[p] - y[k]) + x[k]) {
						in = !in;
					}
				}
				if (in) {
					int o = j * w + i, old = px[o];
					px[o] = old >>> 24 == 0 ? c : Math.max(old >>> 24, al) << 24 | WingShapes.mix(old | 0xFF000000, c | 0xFF000000, al / 255f) & 0xFFFFFF;
					info[o] = (byte) (glow ? 4 : al > 120 ? 0 : info[o]);
				}
			}
		}
	}

	/** Bild zu einer Zeit: Leuchtendes funkelt leicht. */
	static void paint(WingShapes.Sprite s, float t, int[] base, int[] light) {
		for (int i = 0; i < base.length; i++) {
			int c = s.argb[i];
			base[i] = c;
			if (!s.glow(i)) {
				light[i] = 0;
				continue;
			}
			float k = 0.8f + 0.2f * (float) Math.sin(t * 0.14f + (i % s.w) * 0.08f + (i / s.w) * 0.11f);
			light[i] = c & 0xFF000000 | Math.round((c >> 16 & 255) * k) << 16 | Math.round((c >> 8 & 255) * k) << 8 | Math.round((c & 255) * k);
		}
	}

	/** Fertiges Pixelbild ohne Bewegung, fuer Vorschauen ohne Texturen (Launcher). */
	static WingShapes.Sprite still(String id, WingShapes.Sprite fine, boolean made, float scale) {
		return STILL.computeIfAbsent(id, k -> {
			int[] fa = new int[fine.w * fine.h], fb = new int[fine.w * fine.h];
			if (made) {
				paint(fine, 0, fa, fb);
			} else {
				WingShapes.paintFrame(fine, 0, fa, fb);
			}
			float c = PixelArt.CELL / scale;
			int w = Math.round(fine.w * fine.cell / c), h = Math.round(fine.h * fine.cell / c);
			int[] a = new int[w * h], b = new int[w * h];
			PixelArt.shrink(fa, fb, fine.w, fine.h, a, b, w, h, true, new float[] {Float.NaN, 0});
			byte[] info = new byte[w * h];
			for (int i = 0; i < info.length; i++) {
				info[i] = (byte) (b[i] != 0 ? 4 : 0);
			}
			return new WingShapes.Sprite(fine.u0, fine.v0, fine.w * fine.cell / w, w, h, a, info, fine.maxU);
		});
	}
}
