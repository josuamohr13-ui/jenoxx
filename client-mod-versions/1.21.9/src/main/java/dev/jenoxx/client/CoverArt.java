package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bilder aus dem Album-Cover, genau in Bildschirm-Groesse und mit glatten runden Ecken: das Cover selbst, das
 * verschwommene Cover als Hintergrund einer Karte und das Cover als ganze Karte. Gerechnet wird nebenbei, gezeichnet
 * wird danach nur noch ein fertiges Bild.
 */
final class CoverArt {
	static final int PLAIN = 0, BLUR = 1, POSTER = 2;

	/** Ein Bild: Cover, Groesse und Eckenradius in echten Pixeln, Art und Abdunklung (Prozent). */
	private record Key(byte[] data, int w, int h, int r, int kind, int dark) {}

	private static final class Pic {
		volatile int[] pixels;
		volatile int colour;
		ResourceLocation tex;
		long used;
	}

	private static final Map<Key, Pic> PICS = new HashMap<>();
	private static final int MAX = 28;
	private static int counter;
	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-CoverArt");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private CoverArt() {}

	/** Fertiges Bild; solange es noch gerechnet wird, ein aehnliches von eben oder null. */
	static ResourceLocation get(Minecraft mc, byte[] data, int w, int h, int r, int kind, int dark) {
		if (data == null) {
			return null;
		}
		w = Math.max(8, Math.min(1200, w));
		h = Math.max(8, Math.min(1200, h));
		Key k = new Key(data, w, h, Math.min(r, Math.min(w, h) / 2), kind, dark);
		long now = System.currentTimeMillis();
		Pic p = PICS.get(k);
		if (p == null) {
			clean(mc, now);
			Pic n = new Pic();
			PICS.put(k, n);
			WORK.execute(() -> paint(k, n));
			p = n;
		}
		p.used = now;
		int[] px = p.pixels;
		if (px != null) {
			p.pixels = null;
			DynamicTexture t = Gfx.texture(k.w, k.h);
			for (int i = 0; i < px.length; i++) {
				Gfx.pixel(t.getPixels(), i % k.w, i / k.w, px[i]);
			}
			t.upload();
			p.tex = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "dynamic/cover_" + counter++);
			mc.getTextureManager().register(p.tex, t);
		}
		if (p.tex != null) {
			return p.tex;
		}
		for (var e : PICS.entrySet()) {
			Key o = e.getKey();
			if (e.getValue().tex != null && o.data == data && o.kind == kind && Math.abs(o.w * h - w * o.h) < w * h / 8) {
				e.getValue().used = now;
				return e.getValue().tex;
			}
		}
		return null;
	}

	/** Kraeftige Hauptfarbe des Covers; 0 = noch nicht bekannt. */
	static int colour(byte[] data) {
		if (data != null) {
			for (var e : PICS.entrySet()) {
				if (e.getKey().data == data && e.getValue().colour != 0) {
					return e.getValue().colour;
				}
			}
		}
		return 0;
	}

	/** Alte Bilder freigeben, bevor ein neues dazukommt. */
	private static void clean(Minecraft mc, long now) {
		while (PICS.size() >= MAX) {
			Key oldest = null;
			long at = now - 1000; // was gerade zu sehen ist, bleibt
			for (var e : PICS.entrySet()) {
				if (e.getValue().used < at) {
					at = e.getValue().used;
					oldest = e.getKey();
				}
			}
			if (oldest == null) {
				return;
			}
			drop(mc, PICS.remove(oldest));
		}
	}

	/** Alles zu diesem Cover vergessen (neues Lied). */
	static void forget(Minecraft mc, byte[] data) {
		for (Iterator<Map.Entry<Key, Pic>> it = PICS.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			if (e.getKey().data == data) {
				it.remove();
				drop(mc, e.getValue());
			}
		}
	}

	private static void drop(Minecraft mc, Pic p) {
		if (p != null && p.tex != null) {
			mc.getTextureManager().release(p.tex);
		}
	}

	// ---- Rechnen (im eigenen Thread) ----

	private static void paint(Key k, Pic out) {
		try {
			BufferedImage src = javax.imageio.ImageIO.read(new ByteArrayInputStream(k.data));
			if (src == null) {
				return;
			}
			int[] px = k.kind == BLUR ? blurred(src, k.w, k.h) : fit(src, k.w, k.h);
			for (int y = 0; y < k.h; y++) {
				float v = (y + 0.5f) / k.h;
				float light = 1;
				if (k.kind == BLUR) {
					light = 1 - k.dark / 100f * (0.86f + 0.28f * v); // nach unten etwas dunkler
				} else if (k.kind == POSTER) {
					float q = Math.max(0, (v - 0.38f) / 0.62f);
					light = 1 - 0.88f * q * q * (3 - 2 * q); // unten steht der Text
				}
				for (int x = 0; x < k.w; x++) {
					int i = y * k.w + x, p = px[i];
					float n = k.kind == BLUR ? ((x * 73 ^ y * 151) % 7 - 3) / 6f : 0; // feines Rauschen gegen Streifen
					px[i] = Math.round(255 * corner(x, y, k)) << 24 | dim(p >> 16 & 255, light, n) << 16 | dim(p >> 8 & 255, light, n) << 8 | dim(p & 255, light, n);
				}
			}
			out.colour = main(src);
			out.pixels = px;
		} catch (Throwable e) {
			// ohne Bild bleibt die einfache Flaeche
		}
	}

	private static int dim(int c, float light, float noise) {
		return Math.max(0, Math.min(255, Math.round(c * Math.max(0, light) + noise)));
	}

	/** Deckkraft an den runden Ecken (weiche Kante). */
	private static float corner(int x, int y, Key k) {
		float dx = Math.max(k.r - x - 0.5f, x + 0.5f - (k.w - k.r)), dy = Math.max(k.r - y - 0.5f, y + 0.5f - (k.h - k.r));
		return dx <= 0 || dy <= 0 ? 1 : Math.max(0, Math.min(1, k.r + 0.5f - (float) Math.sqrt(dx * dx + dy * dy)));
	}

	/** Mittlerer Ausschnitt des Covers in dieser Groesse. */
	private static int[] fit(BufferedImage src, int w, int h) {
		double s = Math.min(src.getWidth() / (double) w, src.getHeight() / (double) h);
		int cw = Math.max(1, (int) Math.round(w * s)), ch = Math.max(1, (int) Math.round(h * s));
		int ox = (src.getWidth() - cw) / 2, oy = (src.getHeight() - ch) / 2;
		// in halben Schritten verkleinern: sonst wird es koernig
		BufferedImage from = src;
		while (cw > w * 2 && ch > h * 2) {
			BufferedImage half = draw(from, cw / 2, ch / 2, ox, oy, cw, ch);
			cw /= 2;
			ch /= 2;
			ox = oy = 0;
			from = half;
		}
		return draw(from, w, h, ox, oy, cw, ch).getRGB(0, 0, w, h, null, 0, w);
	}

	private static BufferedImage draw(BufferedImage src, int w, int h, int ox, int oy, int cw, int ch) {
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.drawImage(src, 0, 0, w, h, ox, oy, ox + cw, oy + ch, null);
		g.dispose();
		return img;
	}

	/** Stark verschwommen und etwas kraeftiger in der Farbe: klein rechnen, dann weich vergroessern. */
	private static int[] blurred(BufferedImage src, int w, int h) {
		int sw = 40, sh = Math.max(6, Math.round(40f * h / w));
		int[] s = fit(src, sw, sh);
		float[][] c = new float[3][sw * sh];
		for (int i = 0; i < s.length; i++) {
			float r = s[i] >> 16 & 255, g = s[i] >> 8 & 255, b = s[i] & 255, l = 0.3f * r + 0.59f * g + 0.11f * b;
			c[0][i] = l + (r - l) * 1.35f;
			c[1][i] = l + (g - l) * 1.35f;
			c[2][i] = l + (b - l) * 1.35f;
		}
		for (float[] v : c) {
			for (int n = 0; n < 3; n++) {
				box(v, sw, sh, 1, sw, sh, 3);
				box(v, sw, sh, sw, sh, sw, 3);
			}
		}
		int[] out = new int[w * h];
		for (int y = 0; y < h; y++) {
			float fy = Math.max(0, Math.min(sh - 1.001f, (y + 0.5f) * sh / h - 0.5f));
			int y0 = (int) fy;
			float ty = fy - y0;
			for (int x = 0; x < w; x++) {
				float fx = Math.max(0, Math.min(sw - 1.001f, (x + 0.5f) * sw / w - 0.5f));
				int x0 = (int) fx, i = y0 * sw + x0, rgb = 0;
				float tx = fx - x0;
				for (float[] v : c) {
					float q = (v[i] * (1 - tx) + v[i + 1] * tx) * (1 - ty) + (v[i + sw] * (1 - tx) + v[i + sw + 1] * tx) * ty;
					rgb = rgb << 8 | Math.max(0, Math.min(255, Math.round(q)));
				}
				out[y * w + x] = rgb;
			}
		}
		return out;
	}

	/** Mittelwert ueber 2r+1 Nachbarn in eine Richtung (step = Abstand der Nachbarn, len = Laenge, lines = Anzahl Reihen). */
	private static void box(float[] v, int w, int h, int step, int len, int lines, int r) {
		float[] row = new float[len];
		int across = step == 1 ? w : 1;
		for (int l = 0; l < lines; l++) {
			int at = l * across;
			for (int i = 0; i < len; i++) {
				float sum = 0;
				for (int j = -r; j <= r; j++) {
					sum += v[at + Math.max(0, Math.min(len - 1, i + j)) * step];
				}
				row[i] = sum / (2 * r + 1);
			}
			for (int i = 0; i < len; i++) {
				v[at + i * step] = row[i];
			}
		}
	}

	private static int main(BufferedImage src) {
		int[] px = fit(src, 32, 32);
		double r = 0, g = 0, b = 0, sum = 1e-6;
		for (int p : px) {
			int pr = p >> 16 & 255, pg = p >> 8 & 255, pb = p & 255;
			double k = 0.02 + (Math.max(pr, Math.max(pg, pb)) - Math.min(pr, Math.min(pg, pb))) / 255.0; // kraeftige Farben zaehlen mehr
			k *= k;
			r += pr * k;
			g += pg * k;
			b += pb * k;
			sum += k;
		}
		float[] hsb = Color.RGBtoHSB((int) (r / sum), (int) (g / sum), (int) (b / sum), null);
		return 0xFF000000 | Color.HSBtoRGB(hsb[0], Math.min(0.75f, hsb[1] * 1.25f), Math.max(0.3f, Math.min(0.62f, hsb[2])));
	}

	// ---- Beispiel-Cover und Knoepfe ----

	private static byte[] sample;

	/** Eigenes kleines Bild fuer Editor und Vorschau, wenn gerade nichts laeuft. */
	static byte[] sample() {
		if (sample == null) {
			try {
				int n = 160;
				BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
				Graphics2D g = img.createGraphics();
				g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g.setPaint(new java.awt.LinearGradientPaint(0, 0, 0, n, new float[] {0, 0.55f, 1}, new Color[] {new Color(0x2B1A5E), new Color(0xD8487E), new Color(0xFFB25C)}));
				g.fillRect(0, 0, n, n);
				g.setColor(new Color(0xFFE9B0));
				g.fillOval(50, 58, 60, 60);
				g.setColor(new Color(0x4A2468));
				g.fillPolygon(new int[] {0, 38, 74, 112, n, n, 0}, new int[] {128, 88, 122, 82, 118, n, n}, 7);
				g.setColor(new Color(0x24123F));
				g.fillPolygon(new int[] {0, 30, 82, 128, n, n, 0}, new int[] {140, 126, 146, 120, 138, n, n}, 7);
				g.setColor(new Color(0xFFFFFF));
				for (int[] s : new int[][] {{22, 20}, {58, 34}, {96, 16}, {132, 40}, {146, 14}, {40, 54}}) {
					g.fillOval(s[0], s[1], 3, 3);
				}
				g.dispose();
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				javax.imageio.ImageIO.write(img, "png", out);
				sample = out.toByteArray();
			} catch (Exception e) {
				sample = new byte[0];
			}
		}
		return sample;
	}

	private static final Map<Integer, ResourceLocation> ICONS = new HashMap<>();

	/** Zeichen fuer die Knoepfe, glatt in genau dieser Pixelgroesse: 0 zurueck, 1 Play, 2 weiter, 3 Pause. */
	static ResourceLocation icon(Minecraft mc, int which, int size, int argb) {
		size = Math.max(8, Math.min(200, size));
		int key = (which * 31 + size) * 31 + argb;
		ResourceLocation done = ICONS.get(key);
		if (done != null) {
			return done;
		}
		if (ICONS.size() > 48) {
			ICONS.values().forEach(mc.getTextureManager()::release);
			ICONS.clear();
		}
		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setColor(new Color(argb, true));
		g.scale(size / 24.0, size / 24.0);
		g.setStroke(new java.awt.BasicStroke(2.4f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
		if (which == 3) {
			g.fill(new java.awt.geom.RoundRectangle2D.Double(6, 5, 4.4, 14, 2.4, 2.4));
			g.fill(new java.awt.geom.RoundRectangle2D.Double(13.6, 5, 4.4, 14, 2.4, 2.4));
		} else {
			if (which == 0) {
				g.translate(24, 0);
				g.scale(-1, 1);
			}
			java.awt.geom.Path2D t = new java.awt.geom.Path2D.Double();
			double x0 = which == 1 ? 8.2 : 6, x1 = which == 1 ? 18.4 : 14.6;
			t.moveTo(x0, 6);
			t.lineTo(x1, 12);
			t.lineTo(x0, 18);
			t.closePath();
			g.fill(t);
			g.draw(t);
			if (which != 1) {
				g.fill(new java.awt.geom.RoundRectangle2D.Double(16.8, 4.8, 2.8, 14.4, 2.4, 2.4));
			}
		}
		g.dispose();
		DynamicTexture t = Gfx.texture(size, size);
		for (int i = 0; i < size * size; i++) {
			Gfx.pixel(t.getPixels(), i % size, i / size, img.getRGB(i % size, i / size));
		}
		t.upload();
		done = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "dynamic/music_icon_" + counter++);
		mc.getTextureManager().register(done, t);
		ICONS.put(key, done);
		return done;
	}
}
