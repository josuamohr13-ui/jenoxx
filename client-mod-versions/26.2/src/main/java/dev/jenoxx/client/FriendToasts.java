package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Kleine Benachrichtigungen oben rechts (Freunde online/offline, Server, Nachrichten, Einladungen). */
public final class FriendToasts {
	public static final int GREEN = 0xFF3DDC84, GREY = 0xFF8A94A6, BLUE = 0xFF4C8DFF, GOLD = 0xFFFFB84D, RED = 0xFFFF5C5C;

	private record Toast(String title, String text, String who, String letter, int color, long start, String pic) {}

	private static final List<Toast> TOASTS = new ArrayList<>();
	private static final long SLIDE = 260;

	private static long show() {
		return Settings.FR_TIME.get() * 1000L;
	}
	private static final int BASE_W = 170, H = 38, GAP = 5, HEAD = 22, R = 15;
	private static final float TS = 0.85f;

	private FriendToasts() {}

	/** Neue Meldung (thread-sicher). letter = Anfangsbuchstabe im Kreis (z. B. Name des Freundes). */
	public static void show(String title, String text, String who, int color) {
		String letter = who == null || who.isEmpty() ? "!" : who.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
		synchronized (TOASTS) {
			TOASTS.add(new Toast(title, text, who, letter, color, System.currentTimeMillis(), ""));
			while (TOASTS.size() > 5) {
				TOASTS.remove(0);
			}
		}
	}

	/** Geschenk mit Bild ("set:x", "item:x", "emote:x", "plus"). */
	static void gift(String title, String text, String key) {
		synchronized (TOASTS) {
			TOASTS.add(new Toast(title, text, "", "", GOLD, System.currentTimeMillis(), key));
			while (TOASTS.size() > 5) {
				TOASTS.remove(0);
			}
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.playSound(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 0.5f, 1.3f);
		}
	}

	/** Geschenke bleiben laenger stehen. */
	private static long time(Toast t, long normal) {
		return t.pic().isEmpty() ? normal : normal + 4000;
	}

	private static float ease(float t) {
		t = Math.max(0, Math.min(1, t));
		return 1 - (1 - t) * (1 - t) * (1 - t);
	}

	/** Milchglas wie die Menues: durchscheinender Verlauf, Glanz oben, helle Kante, die nach unten auslaeuft. */
	private static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		boolean dark = Look.dark();
		Ui.shadow(g, x, y, w, h, R);
		Ui.gradient(g, x, y, w, h, R, dark ? 0xD2303036 : 0xEEFFFFFF, dark ? 0xDC0E0E11 : 0xE2ECECF1);
		Ui.gradient(g, x + 2, y + 1, w - 4, h / 2, R - 1, dark ? 0x1EFFFFFF : 0x60FFFFFF, 0x00FFFFFF);
		Ui.edge(g, x, y, w, h, R, dark ? 0x80FFFFFF : 0xFFFFFFFF, dark ? 0x26FFFFFF : 0x24000000);
	}

	public static void render(GuiGraphicsExtractor g) {
		if (Minecraft.getInstance().gui.screen() == null || Minecraft.getInstance().level == null) {
			SharePopup.render(g);
		}
		List<Toast> list;
		long now = System.currentTimeMillis();
		long normal = show();
		synchronized (TOASTS) {
			TOASTS.removeIf(t -> now - t.start() > time(t, normal) + SLIDE);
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
			long age = now - t.start(), SHOW = time(t, normal);
			float in = ease(age / (float) SLIDE);
			float out = age > SHOW ? ease((age - SHOW) / (float) SLIDE) : 0;
			// so breit wie noetig (z. B. "Join schulsmp.de" ganz), Text etwas kleiner
			int need = Math.max(Ui.width(font, t.title(), Ui.BOLD), (int) Math.ceil(Ui.width(font, t.text()) * TS)) + 58;
			int W = Math.max(BASE_W, Math.min(Math.max(BASE_W, sw / 2 - 10), need));
			int x = sw - 6 - W + Math.round((1 - in) * (W + 10)) + Math.round(out * (W + 10));
			glass(g, x, y, W, H);
			// Kopf des Spielers, sonst ein Glas-Kreis mit Anfangsbuchstabe; der Punkt zeigt die Art der Meldung
			Identifier head = Heads.get(t.who());
			int hx = x + 9, hy = y + (H - HEAD) / 2;
			if (!t.pic().isEmpty()) {
				Ui.fill(g, hx - 2, hy - 2, HEAD + 4, HEAD + 4, 8, Look.dark() ? 0x30FFFFFF : 0x18000000);
				GiftPage.picture(g, t.pic(), hx, hy, HEAD);
			} else if (head != null) {
				Gfx.blit(g, head, hx, hy, HEAD, HEAD);
			} else {
				boolean dark = Look.dark();
				Ui.gradient(g, hx, hy, HEAD, HEAD, 7, dark ? 0x40FFFFFF : 0xFFFFFFFF, dark ? 0x18FFFFFF : 0xFFE6E6EC);
				Ui.ring(g, hx, hy, HEAD, HEAD, 7, dark ? 0x38FFFFFF : 0x1C000000);
				Ui.center(g, font, t.letter(), hx + HEAD / 2, hy + 7, Ui.TEXT);
			}
			Ui.fill(g, hx + HEAD - 5, hy + HEAD - 5, 8, 8, 4, Look.dark() ? 0xFF17171A : 0xFFF6F6F9);
			Ui.fill(g, hx + HEAD - 4, hy + HEAD - 4, 6, 6, 3, t.color() | 0xFF000000);
			int tx = hx + HEAD + 9, room = x + W - 12 - tx;
			Ui.text(g, font, Ui.fit(font, t.title(), room), Ui.BOLD, tx, y + 8, Ui.TEXT);
			Ui.textScaled(g, font, Ui.fit(font, t.text(), (int) (room / TS)), Ui.REG, tx, y + 20, Ui.DIM, TS);
			// Restzeit: feine Linie in der Glaskante
			float left = 1 - Math.min(1, age / (float) SHOW);
			int line = Math.round((W - 40) * left);
			if (line > 1) {
				Ui.fill(g, x + (W - line) / 2, y + H - 2, line, 1, 0, Look.dark() ? 0x90FFFFFF : 0x70000000);
			}
			y += Math.round((H + GAP) * (1 - out));
		}
	}
}
