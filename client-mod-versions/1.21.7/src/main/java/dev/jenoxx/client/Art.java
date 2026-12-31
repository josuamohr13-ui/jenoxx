package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Animierte Texturen der Cosmetics (Umhaenge, Fluegel). Gemalt wird in einem eigenen Thread mit niedriger Prioritaet,
 * der Render-Thread laedt nur fertige Bilder hoch. Jede Textur hat links das Bild und rechts seine leuchtenden Teile.
 */
final class Art {
	static final int CAPE_W = 120, CAPE_H = 192;
	/** Teilbilder in textures/cosmetics/atlas.png (4 x 4 Felder, Mitte = weiss). */
	static final int GLOW = 0, HEART = 1, PETAL = 2, FLAKE = 3, SPARK = 4, BUTTERFLY = 5, BUBBLE = 6, SMOKE = 7, FLAME = 8, STAR = 9;

	/** Aufnahme fuer den Shop: dort gibt es die Texturen auch. */
	static boolean shop;
	/** Letzte in den Shop aufgenommene Textur. */
	static String shopKey;

	interface Painter {
		void paint(float time, int w, int h, int[] base, int[] light);
	}

	private static final class Pic {
		final int w, h;
		final Painter painter;
		final boolean moving;
		final int[] base, light;
		volatile boolean ready;
		volatile boolean busy;
		volatile long next;
		long used;
		DynamicTexture texture;
		ResourceLocation id;

		Pic(int w, int h, boolean moving, Painter painter) {
			this.w = w;
			this.h = h;
			this.moving = moving;
			this.painter = painter;
			base = new int[w * h];
			light = new int[w * h];
		}
	}

	private static final Map<String, Pic> PICS = new ConcurrentHashMap<>();
	private static int counter;
	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-Art");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private Art() {}

	/** Zeichnen gerade Formen mit Textur? Fuer die Vorschau im Launcher zaehlen nur Farben. */
	static boolean textured() {
		return !PreviewExport.exporting || shop;
	}

	/** Textur unter diesem Namen; null, solange das erste Bild noch gemalt wird. */
	static ResourceLocation get(String key, int w, int h, boolean moving, Painter painter) {
		Pic p = PICS.computeIfAbsent(key, k -> new Pic(w, h, moving, painter));
		long now = System.currentTimeMillis();
		p.used = now;
		if (shop) {
			shopKey = key;
			return ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "shop");
		}
		if (p.ready) {
			upload(p);
			p.ready = false;
			p.busy = false;
		}
		if (!p.busy && (p.id == null || p.moving && now >= p.next)) {
			p.busy = true;
			WORK.execute(() -> {
				long start = System.currentTimeMillis();
				try {
					p.painter.paint(start % 86_400_000L / 50f, p.w, p.h, p.base, p.light);
				} catch (RuntimeException e) {
					JenoXxClient.LOGGER.warn("Cosmetic-Bild " + key + " nicht gemalt", e);
				}
				// 20 Bilder je Sekunde, aber nie mehr als ein Drittel eines Kerns
				long took = System.currentTimeMillis() - start;
				p.next = start + Math.max(Settings.FPS_BOOST.enabled && Settings.FB_COS.get() > 1 ? 90 : 50, took * 3);
				p.ready = true;
			});
		}
		return p.id;
	}

	/** Fuer den Shop: ein Bild sofort malen (Breite 2 x w). */
	static int[] paintNow(String key, float time, int[] size) {
		Pic p = PICS.get(key);
		p.painter.paint(time, p.w, p.h, p.base, p.light);
		size[0] = p.w * 2;
		size[1] = p.h;
		int[] out = new int[p.w * 2 * p.h];
		for (int y = 0; y < p.h; y++) {
			System.arraycopy(p.base, y * p.w, out, y * 2 * p.w, p.w);
			System.arraycopy(p.light, y * p.w, out, y * 2 * p.w + p.w, p.w);
		}
		return out;
	}

	private static void upload(Pic p) {
		boolean first = p.texture == null;
		if (first) {
			p.texture = Gfx.texture(p.w * 2, p.h);
		}
		var img = p.texture.getPixels();
		if (img == null) {
			return;
		}
		for (int y = 0, i = 0; y < p.h; y++) {
			for (int x = 0; x < p.w; x++, i++) {
				Gfx.pixel(img, x, y, p.base[i]);
				Gfx.pixel(img, x + p.w, y, p.light[i]);
			}
		}
		p.texture.upload();
		if (first) {
			p.id = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "dynamic/art_" + counter++);
			Minecraft.getInstance().getTextureManager().register(p.id, p.texture);
		}
	}

	/** Jede Sekunde: Bilder freigeben, die lange niemand getragen hat. */
	static void sweep() {
		long now = System.currentTimeMillis();
		PICS.values().removeIf(p -> {
			if (now - p.used < 60_000 || p.busy) {
				return false;
			}
			if (p.id != null) {
				Minecraft.getInstance().getTextureManager().release(p.id);
			}
			return true;
		});
	}

	static ResourceLocation cape(String id) {
		Painter p = (t, w, h, a, b) -> CapeArt.paint(id, t, w, h, a, b);
		return Cosmetics.pixel ? coarse("cape/" + id, CAPE_W, CAPE_H, 3, p) : get("cape/" + id, CAPE_W, CAPE_H, true, p);
	}

	static ResourceLocation wing(String id) {
		WingShapes.Sprite s = WingShapes.fine(id);
		if (s == null) {
			return null;
		}
		Painter p = (t, w, h, a, b) -> WingShapes.paintFrame(s, t, a, b);
		return Cosmetics.pixel ? coarse("wing/" + id, s.w, s.h, Math.max(2, Math.round(0.45f / s.cell)), p) : get("wing/" + id, s.w, s.h, true, p);
	}

	/** Dasselbe Bild aus groesseren Pixeln mit klaren Kanten und wenigen Farbstufen, wie von Hand gemalt. */
	private static ResourceLocation coarse(String key, int fw, int fh, int step, Painter painter) {
		return get(key + "#p", Math.max(1, Math.round(fw / (float) step)), Math.max(1, Math.round(fh / (float) step)), true, (t, w, h, a, b) -> {
			int[] fa = new int[fw * fh], fb = new int[fw * fh];
			painter.paint(t, fw, fh, fa, fb);
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					int x0 = x * fw / w, x1 = Math.max(x0 + 1, (x + 1) * fw / w), y0 = y * fh / h, y1 = Math.max(y0 + 1, (y + 1) * fh / h);
					a[y * w + x] = mean(fa, fw, x0, y0, x1, y1, true);
					b[y * w + x] = mean(fb, fw, x0, y0, x1, y1, false);
				}
			}
		});
	}

	private static int mean(int[] px, int w, int x0, int y0, int x1, int y1, boolean hard) {
		int sa = 0, sr = 0, sg = 0, sb = 0, n = (x1 - x0) * (y1 - y0);
		for (int y = y0; y < y1; y++) {
			for (int x = x0; x < x1; x++) {
				int c = px[y * w + x], al = c >>> 24;
				sa += al;
				sr += (c >> 16 & 255) * al;
				sg += (c >> 8 & 255) * al;
				sb += (c & 255) * al;
			}
		}
		int al = sa / n;
		if (sa == 0 || hard && al < 100) {
			return 0;
		}
		// weiche Flaechen (Glas, Membran) bleiben durchsichtig, Raender werden hart
		al = hard ? al > 200 ? 255 : al : Math.min(255, al / 24 * 24);
		return al << 24 | step(sr / sa) << 16 | step(sg / sa) << 8 | step(sb / sa);
	}

	private static int step(int v) {
		return Math.min(255, (v + 7) / 15 * 15);
	}
}
