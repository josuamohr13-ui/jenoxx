package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Fadenkreuz-Anzeigen: Zeichen, die weich um das Fadenkreuz erscheinen, wenn man jemanden treffen kann, und die eigene
 * Anzeige, wie weit der naechste Schlag aufgeladen ist.
 */
final class CrosshairMarks {
	static final int CORNERS = 0, RING = 1, HIT = 2, ARROWS = 3, COLOUR = 4, SHAPE = 5;
	/** 0 = kein Ziel, 1 = Ziel im Fadenkreuz. */
	private static float shown;
	private static long last, seen;
	private static float charge = 1, chargeShown;

	private CrosshairMarks() {}

	/** Einmal je Frame: weich ein- und ausblenden. Kurz halten, damit es bei bewegten Zielen nicht flackert. */
	static void step(boolean target) {
		long now = System.nanoTime();
		float dt = (now - last) / 1e9f;
		last = now;
		if (target) {
			seen = now;
		}
		boolean want = now - seen < 90_000_000L;
		if (dt > 0.3f) {
			shown = want ? 1 : 0;
			chargeShown = 0;
			dt = 0;
		}
		shown = want ? Math.min(1, shown + dt / 0.11f) : Math.max(0, shown - dt / 0.16f);
		var p = Minecraft.getInstance().player;
		charge = p == null ? 1 : p.getAttackStrengthScale(0);
		chargeShown = charge < 1 ? Math.min(1, chargeShown + dt / 0.05f) : Math.max(0, chargeShown - dt / 0.18f);
	}

	private static float ease(float t) {
		return 1 - (1 - t) * (1 - t) * (1 - t);
	}

	/** Sichtbarkeit; in der Auswahl immer ganz, in der Vorschau im Wechsel. */
	static float amount(boolean preview) {
		if (!preview) {
			return shown;
		}
		if (!Settings.CH_IND.bool()) {
			return 0;
		}
		if (Preview.picking == Settings.CH_IND_STYLE || Preview.picking == Settings.CH_IND_SHAPE) {
			return 1;
		}
		if (Preview.small) {
			return 0;
		}
		float t = System.currentTimeMillis() % 2400 / 1000f;
		return Math.max(0, Math.min(1, t < 1.8f ? (t - 0.7f) / 0.11f : 1 - (t - 1.8f) / 0.16f));
	}

	static boolean ownShape(boolean preview) {
		return Settings.CH_IND_STYLE.get() == SHAPE && amount(preview) > 0.5f;
	}

	/** Farbe des Fadenkreuzes selbst. */
	static int tint(int base, boolean preview) {
		boolean on = Settings.CH_IND_TINT.bool() || Settings.CH_IND_STYLE.get() == COLOUR;
		return on ? mix(base, Settings.CH_IND_COLOR.argb(), ease(amount(preview))) : base;
	}

	/** Umgekehrte Farben und eine Zielfarbe gehen nicht zusammen: solange jemand im Ziel ist, normal zeichnen. */
	static boolean invert(boolean invert) {
		return invert && !(shown > 0 && (Settings.CH_IND_TINT.bool() || Settings.CH_IND_STYLE.get() == COLOUR));
	}

	private static int mix(int a, int b, float t) {
		int r = 0;
		for (int s = 0; s < 32; s += 8) {
			int x = a >>> s & 255, y = b >>> s & 255;
			r |= Math.round(x + (y - x) * t) << s;
		}
		return r;
	}

	private static int alpha(int argb, float a) {
		return Math.round((argb >>> 24) * Math.max(0, Math.min(1, a))) << 24 | argb & 0xFFFFFF;
	}

	/** Zeichen um das Fadenkreuz. reach = so weit reicht das Fadenkreuz selbst (Pixel). */
	static void draw(GuiGraphicsExtractor g, float x, float y, float zoom, float reach, boolean preview) {
		float t = amount(preview), e = ease(t);
		boolean line = Settings.CH_OUTLINE.bool();
		Gfx.push(g);
		Gfx.translate(g, x, y);
		Gfx.scale(g, zoom);
		if (t > 0) {
			int c = alpha(Settings.CH_IND_COLOR.argb(), e), dark = line ? alpha(0xA0000000, e) : 0;
			float r = reach + 2.5f + 4 * (1 - e);
			switch (Settings.CH_IND_STYLE.get()) {
				case CORNERS -> {
					for (int i = 0; i < 4; i++) {
						Gfx.push(g);
						Gfx.rotate(g, i * 90);
						Gfx.translate(g, r, r);
						bar(g, -3, 0, 1, 1, c, dark);
						bar(g, 0, -3, 1, 0, c, 0);
						Gfx.pop(g);
					}
				}
				case HIT -> {
					for (int i = 0; i < 4; i++) {
						Gfx.push(g);
						Gfx.rotate(g, 45 + i * 90);
						Gfx.translate(g, r + 1, 0);
						fine(g, 0, -4, 36, 4, c, dark);
						Gfx.pop(g);
					}
				}
				case ARROWS -> {
					for (int i = 0; i < 4; i++) {
						Gfx.push(g);
						Gfx.rotate(g, i * 90);
						Gfx.translate(g, r + 1, 0);
						for (int k = 0; k < 24; k++) {
							int h = k * 2 / 3 + 1;
							fine(g, k, -h, k + 1, h, c, 0);
						}
						Gfx.pop(g);
					}
				}
				case RING -> ring(g, r + 1.5f, 1, c, dark);
				default -> { }
			}
		}
		// Schlag aufgeladen?
		boolean pick = preview && Preview.picking == Settings.CH_ATTACK_STYLE;
		float a = pick ? 1 : preview ? 0 : chargeShown, f = pick ? 0.65f : charge;
		if (Settings.CH_ATTACK.bool() && a > 0 && Settings.CH_ATTACK_STYLE.get() > 0) {
			float s = Settings.CH_ATTACK_SIZE.get() / 100f;
			int c = alpha(f >= 1 ? 0xFFFFFFFF : 0xF0FFFFFF, a), back = alpha(0x70000000, a);
			if (Settings.CH_ATTACK_STYLE.get() == 1) {
				Gfx.translate(g, 0, reach + 6);
				Gfx.scale(g, s);
				fine(g, -72, -8, 72, 8, back, 0);
				fine(g, -64, -4, -64 + Math.round(128 * f), 4, c, 0);
			} else {
				float r = Math.max(6, reach + 5) * s;
				arc(g, r, 1, back);
				arc(g, r, f, c);
			}
		}
		if (pick && Settings.CH_ATTACK_STYLE.get() == 0) { // Minecrafts Schwert, nur angedeutet
			fine(g, -64, 72, 64, 88, 0x90000000, 0);
			fine(g, -64, 72, 20, 88, 0xFFE8E8E8, 0);
			fine(g, -40, 60, -28, 100, 0xFFE8E8E8, 0);
		}
		Gfx.pop(g);
	}

	private static void bar(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c, int dark) {
		if (dark != 0) {
			// dunkler Rand der ganzen Ecke auf einmal
			g.fill(-4, -1, 2, 0, dark);
			g.fill(-4, 1, 2, 2, dark);
			g.fill(-4, 0, -3, 1, dark);
			g.fill(-1, -4, 0, -1, dark);
			g.fill(1, -4, 2, 1, dark);
			g.fill(0, -4, 1, -3, dark);
		}
		g.fill(x1, y1, x2, y2, c);
	}

	/** Rechteck in Achtel-Pixeln. */
	private static void fine(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c, int dark) {
		if (x2 <= x1) {
			return;
		}
		Gfx.push(g);
		Gfx.scale(g, 0.125f);
		if (dark != 0) {
			g.fill(x1 - 6, y1 - 6, x2 + 6, y1, dark);
			g.fill(x1 - 6, y2, x2 + 6, y2 + 6, dark);
			g.fill(x1 - 6, y1, x1, y2, dark);
			g.fill(x2, y1, x2 + 6, y2, dark);
		}
		g.fill(x1, y1, x2, y2, c);
		Gfx.pop(g);
	}

	private static void ring(GuiGraphicsExtractor g, float r, float part, int c, int dark) {
		if (dark != 0) {
			arc(g, r + 0.75f, part, dark);
			arc(g, r - 0.75f, part, dark);
		}
		arc(g, r, part, c);
	}

	/** Kreisbogen im Uhrzeigersinn ab oben, 1 Pixel dick. */
	private static void arc(GuiGraphicsExtractor g, float r, float part, int c) {
		int n = Math.max(16, Math.round(r * 5));
		float half = (float) (Math.PI * r / n) * 8;
		int w = Math.max(1, Math.round(half));
		for (int i = 0; i < Math.round(n * part); i++) {
			Gfx.push(g);
			Gfx.rotate(g, (i + 0.5f) * 360f / n);
			Gfx.translate(g, 0, -r);
			Gfx.scale(g, 0.125f);
			g.fill(-w, -4, w, 4, c);
			Gfx.pop(g);
		}
	}
}
