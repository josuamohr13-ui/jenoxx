package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Mouse Tracker: zeigt live, wie man die Maus bewegt und welche Tasten man drueckt. */
final class MouseTracker {
	/** Der Weg der letzten Zeit: Zeitpunkt, Lage des Punkts und der echte Weg der Maus. */
	private static final int MAX = 240;
	private static final long[] AT = new long[MAX];
	private static final float[] DX = new float[MAX], DY = new float[MAX], WX = new float[MAX], WY = new float[MAX];
	private static final float[] GLOW = new float[3];
	private static int head, size;
	private static double lastX, lastY;
	private static long last;
	private static float x, y, wayX, wayY, speed;

	private MouseTracker() {}

	/** Neue Bewegung aufnehmen; ohne Maus (Vorschau) malt der Punkt eine liegende Acht. */
	private static void update(Minecraft mc, boolean demo, int reach) {
		if (!demo && mc.gui.screen() != null) { // im Menue steht alles still
			lastX = mc.mouseHandler.xpos();
			lastY = mc.mouseHandler.ypos();
			return;
		}
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		if (dt < 0.003f) {
			return; // mehr als 330 Mal in der Sekunde sieht keiner
		}
		last = now;
		double mx = mc.mouseHandler.xpos(), my = mc.mouseHandler.ypos();
		float dx = (float) (mx - lastX), dy = (float) (my - lastY);
		lastX = mx;
		lastY = my;
		if (demo) {
			double t = now / 1e9 * 2.6;
			dx = (float) (Math.cos(t) * 900 * dt);
			dy = (float) (Math.cos(t * 2) * 900 * dt);
		} else if (Math.abs(dx) + Math.abs(dy) > 1500) {
			dx = dy = 0;
		}
		float k = Settings.MT_SENS.get() / 100f * reach / 120f;
		wayX += dx * k;
		wayY += dy * k;
		float back = (float) Math.exp(-dt * Settings.MT_BACK.get() / 10f);
		x = (x + dx * k) * back;
		y = (y + dy * k) * back;
		boolean round = Settings.MT_STYLE.get() == 3;
		float len = (float) Math.sqrt(x * x + y * y);
		if (round && len > reach) {
			x *= reach / len;
			y *= reach / len;
		} else if (!round) {
			x = Math.max(-reach, Math.min(reach, x));
			y = Math.max(-reach, Math.min(reach, y));
		}
		speed += ((float) Math.sqrt(dx * dx + dy * dy) / dt - speed) * Math.min(1, dt * 8);
		boolean[] down = {mc.options.keyAttack.isDown(), mc.options.keyUse.isDown(), mc.options.keyPickItem.isDown()};
		for (int i = 0; i < 3; i++) {
			boolean on = demo ? now / 400_000_000L % 5 == i : down[i];
			GLOW[i] = on ? 1 : Math.max(0, GLOW[i] - dt * 7);
		}
		long ms = System.currentTimeMillis();
		int prev = (head + MAX - 1) % MAX;
		if (size == 0 || ms - AT[prev] >= 6) {
			AT[head] = ms;
			DX[head] = x;
			DY[head] = y;
			WX[head] = wayX;
			WY[head] = wayY;
			head = (head + 1) % MAX;
			size = Math.min(MAX, size + 1);
		}
	}

	private static int color(float share) {
		return Settings.MT_RAINBOW.bool() ? 0xFF000000 | Draw.rainbowRgb(share * 0.4f) & 0xFFFFFF : 0xFF000000 | Settings.MT_COLOR.argb() & 0xFFFFFF;
	}

	/** Die Spur hinter dem Punkt: alte Stellen werden duenner und blasser. */
	private static void trail(GuiGraphicsExtractor g, float cx, float cy, boolean way, int limit) {
		int keep = Settings.MT_TRAIL.get();
		if (keep == 0) {
			return;
		}
		long now = System.currentTimeMillis();
		float px = way ? cx : cx + x, py = way ? cy : cy + y;
		for (int i = 1; i <= size; i++) {
			int n = (head + MAX - i) % MAX;
			float life = 1 - (now - AT[n]) / (float) keep;
			if (life <= 0) {
				return;
			}
			float qx = way ? cx + WX[n] - wayX : cx + DX[n], qy = way ? cy + WY[n] - wayY : cy + DY[n], dx = qx - px, dy = qy - py, len = (float) Math.sqrt(dx * dx + dy * dy);
			if (len < 0.35f) {
				continue;
			}
			if (Math.abs(qx - cx) > limit || Math.abs(qy - cy) > limit) {
				return;
			}
			float wide = 0.6f + 2.2f * life;
			Gfx.push(g);
			Gfx.translate(g, px, py);
			Gfx.rotate(g, (float) Math.toDegrees(Math.atan2(dy, dx)));
			Gfx.scale(g, wide / 4);
			g.fill(0, -2, Math.max(1, (int) Math.ceil(len * 4 / wide)) + 1, 2, Look.alpha(color(1 - life), Math.round(230 * life)));
			Gfx.pop(g);
			px = qx;
			py = qy;
		}
	}

	private static void dot(GuiGraphicsExtractor g, float cx, float cy, int d) {
		Gfx.push(g);
		Gfx.translate(g, cx, cy);
		Gfx.scale(g, 0.5f);
		Draw.roundedFill(g, -d - 4, -d - 4, d * 2 + 8, d * 2 + 8, d + 4, Look.alpha(color(0), 0x38));
		Draw.roundedFill(g, -d, -d, d * 2, d * 2, d, color(0));
		Draw.roundedFill(g, -d / 2, -d / 2 - 1, d, d, d / 2, 0x90FFFFFF);
		Gfx.pop(g);
	}

	private static int lit(int i, int base) {
		return Ui.argbMix(base, color(0), GLOW[i]);
	}

	static void render(GuiGraphicsExtractor g, Minecraft mc) {
		HudSettings hud = Settings.MT_HUD;
		if (Preview.hud != null && Preview.hud != hud) {
			return;
		}
		boolean demo = Preview.hud != null || mc.gui.screen() instanceof HudEditorScreen;
		int style = Settings.MT_STYLE.get(), s = Settings.MT_SIZE.get();
		boolean keys = Settings.MT_KEYS.bool() && style != 1, text = Settings.MT_SPEED.bool();
		int w = style == 1 ? s * 3 / 4 : s, h = s + (keys ? 14 : 0) + (text ? 11 : 0), c = s / 2, r = hud.cornerRadius();
		update(mc, demo, style == 1 ? s / 9 : c - 5);
		HudRenderer.begin(g, hud, w, h);
		switch (style) {
			case 1 -> mouse(g, hud, w, s);
			case 2 -> {
				trail(g, c, c, true, c);
				dot(g, c, c, 3);
			}
			case 3 -> {
				if (hud.background.bool()) {
					Draw.roundedFill(g, 0, 0, s, s, c, hud.backgroundColor());
				}
				Draw.roundedOutline(g, 0, 0, s, s, c, 0x60FFFFFF);
				Draw.roundedOutline(g, c / 2, c / 2, s - c / 2 * 2, s - c / 2 * 2, c - c / 2, 0x20FFFFFF);
				trail(g, c, c, false, c);
				dot(g, c + x, c + y, 5);
			}
			default -> {
				HudRenderer.box(g, hud, 0, 0, s, s);
				g.fill(c, 5, c + 1, s - 5, 0x22FFFFFF);
				g.fill(5, c, s - 5, c + 1, 0x22FFFFFF);
				trail(g, c + 0.5f, c + 0.5f, false, c);
				dot(g, c + 0.5f + x, c + 0.5f + y, 3);
			}
		}
		int top = s;
		if (keys) {
			int a = (s - 2) / 2;
			String[] n = {"L", "R"};
			for (int i = 0; i < 2; i++) {
				int bx = i == 0 ? 0 : s - a;
				HudRenderer.box(g, hud, bx, s + 2, a, 12);
				if (GLOW[i] > 0.02f) {
					Draw.roundedFill(g, bx, s + 2, a, 12, r, Look.alpha(color(0), Math.round(200 * GLOW[i])));
				}
				Txt.drawString(g, mc.font, n[i], bx + (a - mc.font.width(n[i]) + 1) / 2, s + 5, 0xFFFFFFFF, false);
			}
			top += 14;
		}
		if (text) {
			String t = Math.round(speed / 10) * 10 + " px/s";
			Txt.drawString(g, mc.font, t, (w - mc.font.width(t)) / 2, top + 3, 0xFFFFFFFF, true);
		}
		HudRenderer.end(g);
	}

	/** Eine gezeichnete Maus, die sich mitbewegt und deren Tasten leuchten. */
	private static void mouse(GuiGraphicsExtractor g, HudSettings hud, int w, int s) {
		trail(g, w / 2f, s / 2f, false, s / 2);
		int m = s / 9, bw = w - m * 2, bh = s - m * 2, r = bw / 2, half = bw / 2 - 1, top = bh * 2 / 5, skin = 0xF0F4F5F8;
		Gfx.push(g);
		Gfx.translate(g, m + x, m + y);
		Draw.roundedFill(g, -1, 0, bw + 2, bh + 2, r + 1, 0x50000000);
		Draw.roundedFill(g, 0, 0, bw, bh, r, skin);
		for (int i = 0; i < 2; i++) { // Tasten: gerundete Form, auf die linke oder rechte Haelfte beschnitten
			if (GLOW[i] > 0.02f) {
				half(g, i == 0, half, top, r, bw, lit(i, skin));
			}
		}
		g.fill(bw / 2 - 1, 0, bw / 2 + (bw & 1), top, 0x50000000);
		g.fill(1, top, bw - 1, top + 1, 0x50000000);
		int ww = Math.max(3, bw / 8), wh = Math.max(6, bh / 6);
		Draw.roundedFill(g, bw / 2 - ww / 2 - 1, top / 2 - wh / 2, ww + 1, wh, ww / 2, lit(2, 0xFF3A3F4B));
		Gfx.pop(g);
	}

	private static void half(GuiGraphicsExtractor g, boolean left, int half, int top, int r, int bw, int color) {
		for (int i = 0; i < top; i++) {
			int in = i >= r ? 0 : (int) Math.round(r - Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
			if (in < half) {
				g.fill(left ? in : bw - half, i, left ? half : bw - in, i + 1, color);
			}
		}
	}
}
