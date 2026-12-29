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
 * Hintergrund der Live-Vorschau: eine der Landschaften aus {@link SceneArt} (Mod "Live Preview") oder, wo es um den
 * Himmel selbst geht, Berge und See unter genau diesem Himmel. Wird einmal in der Groesse des Bildschirms berechnet
 * (nebenbei, in eigenem Thread) und danach nur noch als Bild gezeigt.
 */
final class PreviewScene {
	/** Was gemalt werden soll. top/bottom: Himmel; light: 0 = Nacht, 1 = Tag. */
	record Look(int top, int bottom, float light, boolean sky) {}

	/** Fuer "Jedes Mal ein anderer": steht fest, solange eine Mod offen ist. */
	private static int lucky = -1;
	private static Object luckyFor;

	/** Der gewaehlte Hintergrund (Mod "Live Preview") mit seinen Teilchen. */
	static void chosen(GuiGraphicsExtractor g, int x, int y, int w, int h, Object owner) {
		int scene = pick(owner);
		SceneArt.Scene s = SceneArt.ALL[scene];
		float bright = Settings.LP_BRIGHT.get() / 100f;
		picture(g, x, y, w, h, "c" + (Preview.small ? scene : ""), scene + "|" + bright, (tw, th) -> SceneArt.paint(scene, tw, th, bright), s.top(), s.low());
		if (Settings.LP_MOVE.bool() && !Preview.small) {
			effects(g, x, y, w, h, s.fx());
		}
	}

	/** Welche Landschaft gerade dran ist. */
	static int pick(Object owner) {
		int n = Settings.LP_SCENE.get();
		if (Settings.LP_RANDOM.bool() && !Preview.small && owner != Settings.LIVE_PREVIEW) {
			if (owner != luckyFor || lucky < 0) {
				luckyFor = owner;
				lucky = (Math.max(0, lucky) + 1 + (int) (Math.random() * (SceneArt.ALL.length - 1))) % SceneArt.ALL.length;
			}
			n = lucky;
		}
		return n;
	}

	private interface Painter {
		int[] paint(int w, int h);
	}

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
		String key = Integer.toHexString(look.top) + Integer.toHexString(look.bottom) + Math.round(look.light * 40);
		picture(g, x, y, w, h, (look.sky ? "s" : "l") + (Preview.small ? look.hashCode() : ""), key, (tw, th) -> paint(tw, th, look), look.sky ? look.top : -1, look.bottom);
	}

	/** kind = Art (gleiche Groesse und Art teilen sich ein Bild), key = Inhalt; top/low nur bis das Bild fertig ist. */
	private static void picture(GuiGraphicsExtractor g, int x, int y, int w, int h, String kind, String key, Painter painter, int top, int low) {
		if (w < 4 || h < 4) {
			return;
		}
		double scale = Math.min(Minecraft.getInstance().getWindow().getGuiScale(), 3);
		int tw = (int) Math.min(520, Math.round(w * scale)), th = Math.max(4, Math.round(h * tw / (float) w));
		// wechselnde Farben malen den Platz neu
		String place = tw + "x" + th + kind;
		Slot s = SLOTS.get(place);
		if (s == null) {
			if (SLOTS.size() >= 28) {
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
		if (!key.equals(s.wanted) && (s.job == null || s.job.isDone())) {
			s.wanted = key;
			float r = dev.jenoxx.client.Look.r(14) * tw / (float) w;
			s.job = CompletableFuture.supplyAsync(() -> {
				int[] px = painter.paint(tw, th);
				for (int i = 0; i < px.length; i++) {
					float a = cover(i % tw + 0.5f, i / tw + 0.5f, tw, th, r);
					px[i] = Math.round((px[i] >>> 24) * a) << 24 | px[i] & 0xFFFFFF;
				}
				return px;
			}, WORK);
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
		} else if (top >= 0) {
			Ui.gradient(g, x, y, w, h, 14, 0xFF000000 | top, 0xFF000000 | low);
		}
	}

	private static void effects(GuiGraphicsExtractor g, int x, int y, int w, int h, SceneArt.Fx fx) {
		if (fx == SceneArt.Fx.STARS) {
			twinkle(g, x, y, w, h);
		}
		if (fx == SceneArt.Fx.STARS || fx == SceneArt.Fx.NONE) {
			return;
		}
		double t = System.currentTimeMillis() % 3_600_000 / 1000.0;
		int n = fx == SceneArt.Fx.SNOW ? 46 : fx == SceneArt.Fx.EMBERS ? 26 : 18;
		for (int i = 0; i < n; i++) {
			float r = Cosmetics.rnd(i * 13 + 5), speed = fx == SceneArt.Fx.SNOW ? 0.10f + 0.10f * r : fx == SceneArt.Fx.PETALS ? 0.07f + 0.05f * r : 0.05f + 0.07f * r;
			float life = (float) ((t * speed + Cosmetics.rnd(i * 7 + 1)) % 1), sway = (float) Math.sin(t * (0.8 + r) + i * 2) * 7;
			float px = Cosmetics.rnd(i * 31 + 9) * w + sway + (fx == SceneArt.Fx.PETALS || fx == SceneArt.Fx.DUST ? life * 40 - 20 : 0), py = fx == SceneArt.Fx.EMBERS ? h * (1 - life) : h * life;
			if (px < 7 || px > w - 9 || py < 5 || py > h - 7) {
				continue;
			}
			float a = Math.min(1, Math.min(life, 1 - life) * 6);
			int s = i % 3 == 0 ? 2 : 1, col = switch (fx) {
				case SNOW -> 0xFFFFFF;
				case PETALS -> i % 2 == 0 ? 0xFFB6D2 : 0xFFDCE8;
				case EMBERS -> CustomSky.mix(0xFFD060, 0xFF5A20, life);
				default -> 0xFFEFC4;
			};
			int px0 = x + (int) px, py0 = y + (int) py;
			g.fill(px0, py0, px0 + s, py0 + (fx == SceneArt.Fx.PETALS ? 1 : s), (int) (a * (fx == SceneArt.Fx.DUST ? 110 : 225)) << 24 | col);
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

	private static int[] paint(int w, int h, Look l) {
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
					c = above(rx / (float) w, Math.max(0, mv), rx, w, asp, ridge, new Look(l.top, l.bottom, l.light, true));
					c = CustomSky.mix(c, CustomSky.mix(0x04070F, l.top, 0.35f), 0.26f + 0.3f * d);
					float glint = Math.max(0, wave - 0.72f) * 2.4f * (1 - d * 0.6f);
					c = 0xFF000000 | CustomSky.mix(c, CustomSky.mix(l.bottom, 0xFFFFFF, 0.5f), glint * 0.4f);
				}
				out[y * w + x] = c;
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
			int c = CustomSky.mix(CustomSky.mix(0x05070F, rock, 0.3f + 0.7f * l.light), rock, 0);
			// Dunst: weiter weg und weiter unten mehr
			float haze = new float[] {0.5f, 0.34f, 0.16f, 0.02f}[k] + Math.min(0.4f, depth * 1.6f) * (3 - k) / 3f;
			return 0xFF000000 | CustomSky.mix(c, CustomSky.mix(l.bottom, l.top, 0.28f), haze);
		}
		return l.sky ? sky(u, v, asp, l) : 0;
	}

	private static int sky(float u, float v, float asp, Look l) {
		float k = Math.min(1, v / 0.62f);
		int c = CustomSky.mix(l.top, l.bottom, Cosmetics.smooth(k));
		// duenne Wolkenstreifen ueber dem Horizont
		float cloud = Cosmetics.smooth((Cosmetics.fbm(u * asp * 2.6f + 3, v * 17) - 0.52f) * 5) * Cosmetics.smooth(k * 1.7f - 0.55f) * 0.42f;
		return 0xFF000000 | CustomSky.mix(c, CustomSky.mix(l.bottom, 0xFFFFFF, 0.75f), cloud);
	}

	/** Deckkraft an den runden Ecken, weich ueber einen Bildpunkt. */
	static float cover(float x, float y, int w, int h, float r) {
		float dx = Math.max(0, Math.max(r - x, x - (w - r))), dy = Math.max(0, Math.max(r - y, y - (h - r)));
		return Math.max(0, Math.min(1, r - (float) Math.sqrt(dx * dx + dy * dy) + 0.5f));
	}
}
