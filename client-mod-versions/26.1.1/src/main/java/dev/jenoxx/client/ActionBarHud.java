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

	/** Vom Mixin (Gui.renderOverlayMessage): true = Minecraft zeichnet die Meldung nicht selbst. */
	public static boolean capture(Component msg, int t, boolean anim, float pt) {
		if (!Settings.ACTION_BAR.enabled) {
			return false;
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
		}
		int col = rainbow && live ? Mth.hsvToRgb(f / 50f % 1f, 0.7f, 0.95f) : h.color.rgb();
		Gfx.text(g, font, msg, 4, 3, Draw.withAlpha(0xFF000000 | col, alpha), h.shadow.bool());
		HudRenderer.end(g);
	}
}
