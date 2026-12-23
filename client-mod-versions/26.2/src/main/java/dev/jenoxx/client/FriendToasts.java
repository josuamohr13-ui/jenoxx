package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Kleine Benachrichtigungen oben rechts (Freunde online/offline, Server, Nachrichten, Einladungen). */
public final class FriendToasts {
	public static final int GREEN = 0xFF3DDC84, GREY = 0xFF8A94A6, BLUE = 0xFF4C8DFF, GOLD = 0xFFFFB84D, RED = 0xFFFF5C5C;

	private record Toast(String title, String text, String letter, int color, long start) {}

	private static final List<Toast> TOASTS = new ArrayList<>();
	private static final long SLIDE = 260;

	private static long show() {
		return Settings.FR_TIME.get() * 1000L;
	}
	private static final int BASE_W = 170, H = 33, GAP = 4;
	private static final float TS = 0.85f;

	private FriendToasts() {}

	/** Neue Meldung (thread-sicher). letter = Anfangsbuchstabe im Kreis (z. B. Name des Freundes). */
	public static void show(String title, String text, String who, int color) {
		String letter = who == null || who.isEmpty() ? "!" : who.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
		synchronized (TOASTS) {
			TOASTS.add(new Toast(title, text, letter, color, System.currentTimeMillis()));
			while (TOASTS.size() > 5) {
				TOASTS.remove(0);
			}
		}
	}

	private static float ease(float t) {
		t = Math.max(0, Math.min(1, t));
		return 1 - (1 - t) * (1 - t) * (1 - t);
	}

	public static void render(GuiGraphicsExtractor g) {
		List<Toast> list;
		long now = System.currentTimeMillis();
		long SHOW = show();
		synchronized (TOASTS) {
			TOASTS.removeIf(t -> now - t.start() > SHOW + SLIDE);
			if (TOASTS.isEmpty()) {
				return;
			}
			list = new ArrayList<>(TOASTS);
		}
		var font = Minecraft.getInstance().font;
		int sw = g.guiWidth();
		int y = 6;
		for (int i = list.size() - 1; i >= 0; i--) { // neueste oben
			Toast t = list.get(i);
			long age = now - t.start();
			float in = ease(age / (float) SLIDE);
			float out = age > SHOW ? ease((age - SHOW) / (float) SLIDE) : 0;
			// so breit wie noetig (z. B. "Join schulsmp.de" ganz), Text etwas kleiner
			int need = Math.max(Ui.width(font, t.title(), Ui.BOLD), (int) Math.ceil(Ui.width(font, t.text()) * TS)) + 44;
			int W = Math.max(BASE_W, Math.min(Math.max(BASE_W, sw / 2 - 10), need));
			int x = sw - 6 - W + Math.round((1 - in) * (W + 10)) + Math.round(out * (W + 10));
			Ui.shadow(g, x, y, W, H, 14);
			Ui.fill(g, x, y, W, H, 14, Look.alpha(Ui.PANEL, 0xEE));
			Ui.edge(g, x, y, W, H, 14, Look.dark() ? 0x50FFFFFF : 0xF0FFFFFF, Look.dark() ? 0x1CFFFFFF : 0x22000000);
			// Kreis mit Anfangsbuchstabe
			Ui.fill(g, x + 9, y + 7, 18, 18, 9, (t.color() & 0x00FFFFFF) | 0x59000000);
			Ui.center(g, font, t.letter(), x + 18, y + 12, Ui.TEXT);
			Ui.text(g, font, Ui.fit(font, t.title(), W - 40), Ui.BOLD, x + 33, y + 6, Ui.TEXT);
			Ui.textScaled(g, font, Ui.fit(font, t.text(), (int) ((W - 40) / TS)), Ui.REG, x + 33, y + 18, Ui.DIM, TS);
			// Restzeit als duenner Balken
			float left = 1 - Math.min(1, age / (float) SHOW);
			Ui.fill(g, x + 33, y + H - 3, Math.max(1, Math.round((W - 42) * left)), 1, 0, (t.color() & 0x00FFFFFF) | 0x90000000);
			y += Math.round((H + GAP) * (1 - out));
		}
	}
}
