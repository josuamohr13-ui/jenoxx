package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Hintergrund der Live-Vorschau: Berge, Tannen und ein See, in dem sich alles spiegelt. Wird einmal in der Groesse
 * des Bildschirms berechnet (nebenbei, in eigenem Thread) und danach nur noch als Bild gezeigt.
 */
final class PreviewScene {
	/** Was gemalt werden soll. top/bottom: Himmel; light: 0 = Nacht, 1 = Tag; night: Sterne, Mond und Polarlicht. */
	record Look(int top, int bottom, float light, boolean night, boolean sky) {}

	/** Das Bild hinter den meisten Mods. */
	static final Look DUSK = new Look(0x0A0F2C, 0xF08A7A, 0.22f, true, true);

	private static final float WATER = 0.8f;
	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-Preview");
		t.setDaemon(true);
		return t;
	});

	/** Ein Platz auf dem Schirm mit seinem Bild. */
	private static final class Slot {
		Identifier id;
		DynamicTexture texture;
		int w, h;
		String shown = "", wanted = "";
		CompletableFuture<int[]> job;
		long used;
	}

	private static final Map<String, Slot> SLOTS = new HashMap<>();
	private static int made;

	private PreviewScene() {}

	static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, Look look) {
		if (w < 4 || h < 4) {
			return;
		}
		double scale = Math.min(Minecraft.getInstance().getWindow().getGuiScale(), 3);
		int tw = (int) Math.min(520, Math.round(w * scale)), th = Math.max(4, Math.round(h * tw / (float) w));
		// gleiche Groesse und gleiche Art teilen sich einen Platz; wechselnde Farben malen ihn neu
		String place = tw + "x" + th + (look == DUSK ? "d" : look.sky ? "s" : "l") + (Preview.small ? look.hashCode() : "");
		Slot s = SLOTS.get(place);
		if (s == null) {
			if (SLOTS.size() >= 24) {
				String old = null;
				for (var e : SLOTS.entrySet()) {
					if (old == null || e.getValue().used < SLOTS.get(old).used) {
						old = e.getKey();
					}
				}
				Slot gone = SLOTS.remove(old);
				if (gone.id != null) {
					Minecraft.getInstance().getTextureManager().release(gone.id);
				}
			}
			SLOTS.put(place, s = new Slot());
		}
		s.used = System.nanoTime();
		String key = Integer.toHexString(look.top) + Integer.toHexString(look.bottom) + Math.round(look.light * 40) + look.night;
		if (!key.equals(s.wanted) && (s.job == null || s.job.isDone())) {
			s.wanted = key;
			float r = dev.jenoxx.client.Look.r(14) * tw / (float) w;
			s.job = CompletableFuture.supplyAsync(() -> paint(tw, th, r, look), WORK);
		}
		if (s.job != null && s.job.isDone() && !s.shown.equals(s.wanted) && !s.job.isCompletedExceptionally()) {
			int[] px = s.job.join();
			if (s.texture == null) {
				s.w = tw;
				s.h = th;
				s.texture = Gfx.texture(tw, th);
				s.id = Identifier.fromNamespaceAndPath("jenoxxclient", "dynamic/preview_scene_" + made++);
				Minecraft.getInstance().getTextureManager().register(s.id, s.texture);
			}
			NativeImage img = s.texture.getPixels();
			if (img != null) {
				for (int i = 0; i < px.length; i++) {
					Gfx.pixel(img, i % tw, i / tw, px[i]);
				}
				s.texture.upload();
			}
			s.shown = s.wanted;
		}
		if (s.id != null && !s.shown.isEmpty()) {
			Gfx.blit(g, s.id, x, y, w, h);
		} else if (look.sky) {
			Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | look.top, 0xFF000000 | look.bottom);
		}
		if (look.night && look.sky && !Preview.small) {
			twinkle(g, x, y, w, h);
		}
	}

	/** Ein paar Sterne funkeln, ab und zu faellt einer. */
	private static void twinkle(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		double t = System.currentTimeMillis() % 3_600_000 / 1000.0;
		for (int i = 0; i < 9; i++) {
			float a = (float) Math.max(0, Math.sin(t * (0.9 + 0.13 * i) + i * 2.4));
			int sx = x + 10 + (int) (Cosmetics.rnd(i * 17 + 5) * (w - 20)), sy = y + 6 + (int) (Cosmetics.rnd(i * 29 + 3) * h * 0.32f);
			g.fill(sx, sy, sx + 1, sy + 1, (int) (a * a * 230) << 24 | 0xFFFFFF);
		}
		double f = t % 7;
		if (f < 0.7) {
			int n = (int) (t / 7);
			float sx = x + w * (0.25f + 0.5f * Cosmetics.rnd(n)), sy = y + h * (0.08f + 0.14f * Cosmetics.rnd(n + 50));
			for (int i = 0; i < 12; i++) {
				float k = (float) f / 0.7f, px = sx + (k * 46 - i * 1.6f), py = sy + (k * 46 - i * 1.6f) * 0.42f;
				if (px > x + 6 && px < x + w - 6) {
					g.fill((int) px, (int) py, (int) px + 1, (int) py + 1, (int) ((1 - i / 12f) * (1 - k) * 230) << 24 | 0xFFFFFF);
				}
			}
		}
	}

	// ---------- Malen ----------

	private static int[] paint(int w, int h, float r, Look l) {
		int[] out = new int[w * h];
		float asp = w / (float) h;
		// Hoehen der Bergketten je Spalte
		float[][] ridge = new float[4][w + 2];
		for (int x = 0; x < w + 2; x++) {
			float u = x / (float) h; // in Bildhoehen: Berge werden bei breiten Bildern nicht gestreckt
			ridge[0][x] = 0.5f - 0.2f * peak(u * 1.5f + 3.1f) - 0.05f * Cosmetics.fbm(u * 9, 1.5f);
			ridge[1][x] = 0.62f - 0.17f * peak(u * 1.9f + 7.7f) - 0.04f * Cosmetics.fbm(u * 12, 6.5f);
			ridge[2][x] = 0.735f - 0.11f * Cosmetics.fbm(u * 2.6f, 11.5f) - 0.012f * Cosmetics.noise(u * 40, 3);
			ridge[3][x] = 0.79f - 0.05f * Cosmetics.fbm(u * 2.2f + 9, 17.5f);
			// Tannen auf der vordersten Kette
			float best = 0;
			int i0 = (int) (u * 26);
			for (int i = i0 - 1; i <= i0 + 1; i++) {
				if (Cosmetics.rnd(i * 13 + 7) < 0.2f) {
					continue;
				}
				float at = (i + 0.2f + 0.6f * Cosmetics.rnd(i * 31)) / 26f, tall = 0.05f + 0.075f * Cosmetics.rnd(i * 7 + 2), d = Math.abs(u - at) / (tall * 0.3f);
				if (d < 1) {
					float saw = (d * 5) % 1; // Aeste
					best = Math.max(best, tall * (1 - d) + tall * 0.1f * saw);
				}
			}
			ridge[3][x] -= best;
		}
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				float u = x / (float) w, v = (y + 0.5f) / h;
				int c;
				if (v < WATER) {
					c = above(u, v, x, w, asp, ridge, l);
				} else {
					float d = (v - WATER) / (1 - WATER);
					float wave = (float) (Math.sin(v * 210 + Math.sin(u * 9 * asp) * 2) * 0.5 + Math.sin(v * 95 - u * 14 * asp) * 0.5);
					int rx = Math.max(0, Math.min(w - 1, Math.round(x + wave * (1.5f + 9 * d) * w / 520f)));
					float mv = WATER - (v - WATER) * 2.6f + wave * 0.004f;
					c = above(rx / (float) w, Math.max(0, mv), rx, w, asp, ridge, new Look(l.top, l.bottom, l.light, l.night, true));
					c = CustomSky.mix(c, CustomSky.mix(0x04070F, l.top, 0.35f), 0.26f + 0.3f * d);
					float glint = Math.max(0, wave - 0.72f) * 2.4f * (1 - d * 0.6f);
					c = 0xFF000000 | CustomSky.mix(c, CustomSky.mix(l.bottom, 0xFFFFFF, 0.5f), glint * 0.4f);
				}
				float a = cover(x + 0.5f, y + 0.5f, w, h, r);
				out[y * w + x] = Math.round((c >>> 24) * a) << 24 | c & 0xFFFFFF;
			}
		}
		return out;
	}

	private static float peak(float x) {
		float a = 1 - Math.abs(2 * (x * 0.8f - (float) Math.floor(x * 0.8f)) - 1), b = 1 - Math.abs(2 * (x * 1.9f + 0.3f - (float) Math.floor(x * 1.9f + 0.3f)) - 1);
		return a * 0.62f + b * 0.24f + 0.2f * Cosmetics.noise(x * 6, 2.5f);
	}

	/** Alles ueber dem Wasser an dieser Stelle. */
	private static int above(float u, float v, int x, int w, float asp, float[][] ridge, Look l) {
		for (int k = 3; k >= 0; k--) {
			float top = ridge[k][x];
			if (v < top) {
				continue;
			}
			float depth = v - top, slope = (ridge[k][Math.min(w, x + 2)] - ridge[k][Math.max(0, x - 1)]) * w / asp / 3f;
			int rock = new int[] {0x8590B8, 0x566189, 0x2C3B52, 0x101A22}[k];
			if (l.light > 0.5f) {
				rock = CustomSky.mix(rock, new int[] {0x8FA0B8, 0x6E8A84, 0x4C8052, 0x23492F}[k], (l.light - 0.5f) * 2);
			}
			if (k < 2) {
				// Licht kommt von rechts oben, Schnee liegt auf den Gipfeln
				float side = Math.max(-1, Math.min(1, slope * 0.9f + (Cosmetics.fbm(u * 26 * asp, v * 30) - 0.5f) * 1.5f));
				float snow = Cosmetics.smooth((0.085f - 0.03f * k - depth + (Cosmetics.fbm(u * 34 * asp, v * 22) - 0.5f) * 0.09f) * 26);
				rock = CustomSky.mix(rock, 0xF2F6FF, snow * 0.85f);
				rock = CustomSky.mix(rock, side > 0 ? CustomSky.mix(l.bottom, 0xFFFFFF, 0.35f) : 0x0A1024, Math.abs(side) * (side > 0 ? 0.3f : 0.42f));
			}
			int c = CustomSky.mix(CustomSky.mix(0x05070F, rock, 0.3f + 0.7f * l.light), rock, l.night ? 0.35f : 0);
			// Dunst: weiter weg und weiter unten mehr
			float haze = new float[] {0.5f, 0.34f, 0.16f, 0.02f}[k] + Math.min(0.4f, depth * 1.6f) * (3 - k) / 3f;
			return 0xFF000000 | CustomSky.mix(c, CustomSky.mix(l.bottom, l.top, 0.28f), haze);
		}
		return l.sky ? sky(u, v, asp, l) : 0;
	}

	private static int sky(float u, float v, float asp, Look l) {
		float k = Math.min(1, v / 0.62f);
		int c;
		if (l == DUSK || l.night && l.top == DUSK.top) {
			c = k < 0.5f ? CustomSky.mix(l.top, 0x2B2466, Cosmetics.smooth(k * 2)) : CustomSky.mix(0x2B2466, l.bottom, Cosmetics.smooth(k * 2 - 1));
		} else {
			c = CustomSky.mix(l.top, l.bottom, Cosmetics.smooth(k));
		}
		if (l.night) {
			float x = u * asp;
			// Sterne
			int gx = (int) (x * 120), gy = (int) (v * 120);
			float star = Cosmetics.rnd(gx * 7919 + gy * 104729);
			if (star > 0.985f && k < 0.75f) {
				float fx = x * 120 - gx - 0.5f, fy = v * 120 - gy - 0.5f;
				c = CustomSky.mix(c, 0xFFFFFF, Math.max(0, 1 - 3.4f * (float) Math.sqrt(fx * fx + fy * fy)) * (1 - k) * (star - 0.985f) * 90);
			}
			// Polarlicht: zwei Vorhaenge, unten scharf, nach oben auslaufend
			for (int i = 0; i < 2; i++) {
				float base = 0.33f - 0.1f * i + 0.055f * (float) Math.sin(x * (3.1f + i) + i * 2.2f) + 0.02f * (float) Math.sin(x * 9.3f + i), up = base - v;
				float ray = 0.45f + 0.55f * Cosmetics.noise(x * (34 - 9 * i), i * 5 + 0.5f), fade = Cosmetics.smooth(0.25f + 1.1f * Cosmetics.noise(x * 2.3f + i * 4, 8.5f));
				float glow = up < 0 ? (float) Math.exp(up * 60) : (float) Math.exp(-up * 8.5f / (0.5f + ray));
				int col = CustomSky.mix(0x4FFFC0, 0xA06BFF, Math.max(0, Math.min(1, up * 5.5f + 0.15f * i)));
				c = CustomSky.mix(c, col, glow * ray * fade * (0.62f - 0.2f * i));
			}
			// Mond mit Hof
			float mx = x - asp * 0.8f, my = v - 0.17f, d = (float) Math.sqrt(mx * mx + my * my);
			c = CustomSky.mix(c, 0xDDE6FF, 0.5f * (float) Math.exp(-d * 13));
			if (d < 0.05f) {
				float edge = Math.min(1, (0.05f - d) * 260);
				int moon = CustomSky.mix(0xF7F9FF, 0xC3CCE6, Cosmetics.smooth(Cosmetics.fbm(mx * 46 + 9, my * 46 + 4) * 2.4f - 0.9f));
				c = CustomSky.mix(c, moon, edge);
			}
		}
		// duenne Wolkenstreifen ueber dem Horizont
		float cloud = Cosmetics.smooth((Cosmetics.fbm(u * asp * 2.6f + 3, v * 17) - 0.52f) * 5) * Cosmetics.smooth(k * 1.7f - 0.55f) * 0.42f;
		return 0xFF000000 | CustomSky.mix(c, CustomSky.mix(l.bottom, 0xFFFFFF, l.night ? 0.18f : 0.75f), cloud);
	}

	/** Deckkraft an den runden Ecken, weich ueber einen Bildpunkt. */
	static float cover(float x, float y, int w, int h, float r) {
		float dx = Math.max(0, Math.max(r - x, x - (w - r))), dy = Math.max(0, Math.max(r - y, y - (h - r)));
		return Math.max(0, Math.min(1, r - (float) Math.sqrt(dx * dx + dy * dy) + 0.5f));
	}
}
