package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Action Bar: die Meldung ueber der Hotbar (z. B. Server-Infos, "Now playing") frei verschieben, groesser/kleiner,
 * mit Hintergrund, laenger sichtbar, mit sanftem Ein- und Ausblenden - oder ganz ausblenden.
 */
public final class ActionBarHud {
	private ActionBarHud() {}

	private static Component message;
	private static int time;
	private static boolean rainbow;
	private static float partial;
	private static long frame = -10;
	private static int total = 60;
	/** Fruehere Meldungen fuer den Verlauf (neueste zuerst) und wann sie abgeloest wurden. */
	private record Old(Component msg, long at) {}
	private static final java.util.ArrayDeque<Old> HISTORY = new java.util.ArrayDeque<>();
	private static String lastText = "";

	private static boolean isMusic(Component msg) {
		var c = msg.getContents();
		return c instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().startsWith("record.nowPlaying");
	}

	/** Vom Mixin (Gui.renderOverlayMessage): true = Minecraft zeichnet die Meldung nicht selbst. */
	public static boolean capture(Component msg, int t, boolean anim, float pt) {
		if (!Settings.ACTION_BAR.enabled) {
			return false;
		}
		if (msg == null) {
			message = null;
			return true;
		}
		if (Settings.AB_NO_MUSIC.bool() && isMusic(msg)) {
			return true; // Schallplatten-Meldung verschlucken
		}
		String txt = msg.getString();
		if (!txt.equals(lastText)) {
			if (message != null && !lastText.isBlank()) {
				HISTORY.addFirst(new Old(message, System.currentTimeMillis()));
				while (HISTORY.size() > 3) {
					HISTORY.removeLast();
				}
			}
			lastText = txt;
		}
		message = msg;
		time = t;
		rainbow = anim;
		partial = pt;
		frame = HudRenderer.frame;
		return true;
	}

	/** Vom Mixin (Gui.setOverlayMessage): wie lange die Meldung stehen bleibt (in Ticks). */
	public static int showTicks(int vanilla) {
		if (!Settings.ACTION_BAR.enabled) {
			return vanilla;
		}
		total = Math.max(10, Math.round(vanilla * Settings.AB_TIME.get() / 100f));
		return total;
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (Settings.AB_HIDE.bool() && !HudEditorScreen.active) {
			return;
		}
		Component msg = message;
		float f = time - partial;
		boolean live = frame >= HudRenderer.frame - 1 && msg != null && f > 0;
		if (!live) {
			if (!HudEditorScreen.active) {
				return;
			}
			msg = Component.literal("Now playing: JenoXx - Night Drive");
			f = total;
		}
		float alpha = 1f;
		if (Settings.AB_FADE.bool()) {
			alpha = Math.min(1f, f / 20f) * Math.min(1f, (total - f + 4) / 4f);
		}
		alpha = Mth.clamp(alpha, 0f, 1f);
		if (alpha < 0.04f) {
			return;
		}
		Font font = mc.font;
		HudSettings h = Settings.AB_HUD;
		int w = font.width(msg) + 8;
		int hgt = 13;
		float slide = Settings.AB_SLIDE.bool() ? Math.max(0f, 1f - (total - f) / 5f) * 8f : 0f;
		HudRenderer.begin(g, h, w, hgt);
		Gfx.translate(g, 0, slide);
		if (h.background.bool()) {
			Draw.roundedFill(g, 0, 0, w, hgt, h.cornerRadius(), Draw.withAlpha(h.backgroundColor(), alpha * (h.backgroundColor() >>> 24) / 255f));
			if (h.border.bool()) {
				Draw.roundedOutline(g, 0, 0, w, hgt, h.cornerRadius(), Draw.withAlpha(h.borderColor.argb(), alpha));
			}
		}
		int col = rainbow && live ? Mth.hsvToRgb(f / 50f % 1f, 0.7f, 0.95f) : Settings.AB_COLORS.bool() ? 0xFFFFFF : h.color.rgb();
		Component shown = Settings.AB_COLORS.bool() || rainbow ? msg : Component.literal(msg.getString());
		Gfx.text(g, font, shown, 4, 3, Draw.withAlpha(0xFF000000 | col, alpha), h.shadow.bool());
		// Verlauf: fruehere Meldungen klein und blass darueber
		int lines = Settings.AB_HISTORY.get();
		if (lines > 0) {
			long now = System.currentTimeMillis();
			long keep = Math.round(4000 * Settings.AB_TIME.get() / 100f);
			int i = 0;
			for (Old o : HISTORY) {
				if (i >= lines || now - o.at() > keep) {
					break;
				}
				float a = alpha * (1f - (now - o.at()) / (float) keep) * (0.75f - i * 0.18f);
				if (a > 0.04f) {
					Component om = Settings.AB_COLORS.bool() ? o.msg() : Component.literal(o.msg().getString());
					float sc = 0.8f;
					int ow = Math.round(font.width(om) * sc);
					Gfx.push(g);
					Gfx.translate(g, (w - ow) / 2f, -9 - i * 8);
					Gfx.scale(g, sc);
					Gfx.text(g, font, om, 0, 0, Draw.withAlpha(0xFF000000 | (Settings.AB_COLORS.bool() ? 0xFFFFFF : h.color.rgb()), a), h.shadow.bool());
					Gfx.pop(g);
				}
				i++;
			}
		}
		HudRenderer.end(g);
	}
}
