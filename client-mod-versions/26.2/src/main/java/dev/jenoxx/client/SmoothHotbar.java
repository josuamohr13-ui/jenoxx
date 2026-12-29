package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Smooth Hotbar: Der Rahmen um den gewaehlten Platz springt nicht, er gleitet. Beim Scrollen ueber den Rand (9 -> 1)
 * laeuft er rechts hinaus und links wieder herein.
 */
public final class SmoothHotbar {
	private static final Glide MAIN = new Glide();

	private SmoothHotbar() {}

	/** Vom Hotbar-Mixin: x = Stelle, an der Minecraft den Rahmen zeichnen will. true = schon gezeichnet. */
	public static boolean draw(GuiGraphicsExtractor g, String sprite, int x, Runnable original) {
		if (!Settings.SMOOTH_HOTBAR.enabled || !sprite.equals("hud/hotbar_selection")) {
			return false;
		}
		int slot = Math.round((x - (g.guiWidth() / 2 - 92)) / 20f);
		if (slot < 0 || slot > 8) {
			return false; // andere Mod mit eigener Hotbar
		}
		MAIN.step(slot);
		MAIN.draw(g, x - slot * 20, 0, g.guiHeight(), x, original);
		return true;
	}

	/** Gleitet der Rahmen gerade? Dann muss das HUD-Bild oefter neu gemalt werden. */
	static boolean moving() {
		return Settings.SMOOTH_HOTBAR.enabled && MAIN.moving && System.nanoTime() - MAIN.last < 250_000_000L;
	}

	/** Stelle des Rahmens, in Plaetzen gemessen. */
	static final class Glide {
		private int slot = -1;
		private float pos, speed;
		private long last;
		private boolean moving;
		/** Laeuft gerade ueber den Rand (sonst ist ein Ausschlag nur Schwung). */
		private boolean over;

		void step(int now) {
			long t = System.nanoTime();
			float dt = (t - last) / 1e9f;
			last = t;
			if (slot < 0 || dt > 0.5f) {
				slot = now;
				pos = now;
				speed = 0;
				moving = false;
				return;
			}
			if (now != slot) {
				int d = now - slot;
				if (Settings.SMH_WRAP.bool() && Math.abs(d) == 8) {
					d = -Integer.signum(d); // ueber den Rand
					over = true;
				}
				pos = now - d + (pos - slot);
				slot = now;
				if (!moving) {
					dt = Math.min(dt, 0.008f);
				}
				moving = true;
			}
			if (!moving) {
				return;
			}
			float k = Settings.SMH_SPEED.get() / 100f;
			if (Settings.SMH_MOTION.get() == 0) {
				pos += (slot - pos) * (1 - (float) Math.exp(-dt * 17 * k));
			} else {
				float w = 24 * k;
				for (float left = Math.min(dt, 0.1f); left > 0; left -= 0.004f) {
					float h = Math.min(left, 0.004f);
					speed += (w * w * (slot - pos) - 2 * 0.52f * w * speed) * h;
					pos += speed * h;
				}
			}
			if (Math.abs(slot - pos) < 0.012f && (Settings.SMH_MOTION.get() == 0 || Math.abs(speed) < 0.3f)) {
				pos = slot;
				speed = 0;
				moving = false;
			}
			over &= pos < 0 || pos > 8;
		}

		boolean over() {
			return over && (pos < -0.05f || pos > 8.05f);
		}

		/** left = Rahmen auf Platz 1; drawn = Stelle, an der original zeichnet. */
		void draw(GuiGraphicsExtractor g, int left, int top, int bottom, int drawn, Runnable original) {
			if (!over()) {
				at(g, left + pos * 20 - drawn, original);
				return;
			}
			float m = pos - 9 * (float) Math.floor(pos / 9);
			g.enableScissor(left, top, left + 184, bottom);
			at(g, left + m * 20 - drawn, original);
			if (m > 8) {
				at(g, left + (m - 9) * 20 - drawn, original);
			}
			g.disableScissor();
		}

		private static void at(GuiGraphicsExtractor g, float dx, Runnable original) {
			Gfx.push(g);
			Gfx.translate(g, dx, 0);
			original.run();
			Gfx.pop(g);
		}
	}

	// ---- Vorschau ----

	private static final Glide SHOWN = new Glide();
	private static final int[] PATH = {0, 1, 2, 3, 5, 7, 8, 0, 1, 0, 8, 7, 4, 2};

	static void preview(GuiGraphicsExtractor g, int cx, int cy, int w) {
		float s = Math.min(1.4f, (w - 8) / 184f);
		SHOWN.step(PATH[(int) (System.currentTimeMillis() / 520 % PATH.length)]);
		Gfx.push(g);
		Gfx.translate(g, cx, cy);
		Gfx.scale(g, s);
		g.fill(-91, -11, 91, 11, 0xE0101014);
		g.fill(-90, -10, 90, 10, 0xFF55565C);
		for (int i = 0; i < 9; i++) {
			g.fill(-89 + i * 20, -9, -71 + i * 20, 9, 0xFF2A2B30);
		}
		Gfx.pop(g);
		// Ausschnitt in Bildschirm-Koordinaten, deshalb ohne Skalierung von aussen
		int left = Math.round(cx - 92 * s);
		g.enableScissor(left, Math.round(cy - 14 * s), Math.round(cx + 92 * s), Math.round(cy + 14 * s));
		boolean over = SHOWN.over();
		float m = SHOWN.pos - 9 * (float) Math.floor(SHOWN.pos / 9);
		frame(g, cx, cy, s, over ? m : SHOWN.pos);
		if (over) {
			frame(g, cx, cy, s, m - 9);
		}
		g.disableScissor();
	}

	private static void frame(GuiGraphicsExtractor g, int cx, int cy, float s, float pos) {
		Gfx.push(g);
		Gfx.translate(g, cx, cy);
		Gfx.scale(g, s);
		Gfx.translate(g, -92 + pos * 20, -12);
		g.fill(0, 0, 24, 3, 0xFFF2F2F4);
		g.fill(0, 21, 24, 24, 0xFFF2F2F4);
		g.fill(0, 3, 3, 21, 0xFFF2F2F4);
		g.fill(21, 3, 24, 21, 0xFFF2F2F4);
		Gfx.pop(g);
	}
}
