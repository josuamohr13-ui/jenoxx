package dev.jenoxx.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayDeque;

/** Keystrokes-Anzeige: W/A/S/D, Leertaste, Schleichen/Sprinten, linke/rechte Maustaste mit CPS. */
public final class Keystrokes {
	private static final ArrayDeque<Long> leftClicks = new ArrayDeque<>();
	private static final ArrayDeque<Long> rightClicks = new ArrayDeque<>();
	private static boolean lastLeft;
	private static boolean lastRight;
	/** Wann die Taste zuletzt gedrueckt war (fuer das weiche Ausblenden). */
	private static final long[] DOWN = new long[9];

	private Keystrokes() {}

	/** Beschriftung einer Taste je nach Einstellung. */
	private static String label(Font font, String letter, String arrow, KeyMapping key, int w) {
		int mode = Settings.KS_LABELS.get();
		if (mode == 1 && arrow != null) {
			return arrow;
		}
		if (mode != 2) {
			return letter;
		}
		String s = key.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
		return font.width(s) <= w - 2 ? s : font.plainSubstrByWidth(s, w - 2);
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (Settings.KS_LAYOUT.get() != 0) {
			KeyBoard.render(g, mc, Settings.KS_LAYOUT.get());
			return;
		}
		Options o = mc.options;
		Font font = mc.font;
		HudSettings hud = Settings.KS_HUD;
		long now = System.currentTimeMillis();

		boolean left = o.keyAttack.isDown();
		boolean right = o.keyUse.isDown();
		if (left && !lastLeft) leftClicks.addLast(now);
		if (right && !lastRight) rightClicks.addLast(now);
		lastLeft = left;
		lastRight = right;
		prune(leftClicks, now);
		prune(rightClicks, now);

		boolean move = Settings.KS_MOVE.bool();
		boolean space = Settings.KS_SPACE.bool();
		boolean sneak = Settings.KS_SNEAK.bool();
		boolean mouse = Settings.KS_MOUSE.bool();
		boolean cps = mouse && Settings.KS_CPS.bool();
		int key = Settings.KS_SIZE.get(), gap = Settings.KS_GAP.get();
		int full = 3 * key + 2 * gap;
		int low = Math.max(12, key * 14 / 22);
		int rowMouseH = cps ? Math.max(22, key * 26 / 22) : Math.max(12, key * 16 / 22);
		int half = (full - gap) / 2;

		int h = (move ? 2 * (key + gap) : 0) + (sneak ? low + gap : 0) + (space ? low + gap : 0) + (mouse ? rowMouseH + gap : 0) - gap;
		if (h <= 0) {
			return;
		}
		HudRenderer.begin(g, hud, full, h);
		int y = 0;
		if (move) {
			box(g, font, hud, 0, key + gap, y, key, key, label(font, "W", "\u25B2", o.keyUp, key), o.keyUp.isDown(), null);
			y += key + gap;
			box(g, font, hud, 1, 0, y, key, key, label(font, "A", "\u25C0", o.keyLeft, key), o.keyLeft.isDown(), null);
			box(g, font, hud, 2, key + gap, y, key, key, label(font, "S", "\u25BC", o.keyDown, key), o.keyDown.isDown(), null);
			box(g, font, hud, 3, 2 * (key + gap), y, key, key, label(font, "D", "\u25B6", o.keyRight, key), o.keyRight.isDown(), null);
			y += key + gap;
		}
		if (sneak) {
			box(g, font, hud, 7, 0, y, half, low, label(font, "SNK", null, o.keyShift, half), o.keyShift.isDown(), null);
			box(g, font, hud, 8, half + gap, y, full - half - gap, low, label(font, "SPR", null, o.keySprint, half), o.keySprint.isDown() || mc.player.isSprinting(), null);
			y += low + gap;
		}
		if (space) {
			box(g, font, hud, 4, 0, y, full, low, label(font, "SPACE", null, o.keyJump, full), o.keyJump.isDown(), null);
			y += low + gap;
		}
		if (mouse) {
			box(g, font, hud, 5, 0, y, half, rowMouseH, "LMB", left, cps ? String.valueOf(Hooks.clicks ? Clicks.left() : leftClicks.size()) : null);
			box(g, font, hud, 6, half + gap, y, full - half - gap, rowMouseH, "RMB", right,
					cps ? String.valueOf(Hooks.clicks ? Clicks.right() : rightClicks.size()) : null);
		}
		HudRenderer.end(g);
	}

	private static void prune(ArrayDeque<Long> clicks, long now) {
		while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000L) {
			clicks.pollFirst();
		}
	}

	private static void box(GuiGraphicsExtractor g, Font font, HudSettings hud, int id, int x, int y, int w, int h, String label, boolean down, String sub) {
		long now = System.currentTimeMillis();
		if (down) {
			DOWN[id] = now;
		}
		int fade = Settings.KS_FADE.get();
		box(g, font, hud, x, y, w, h, label, down ? 1f : fade == 0 ? 0f : Math.max(0f, 1f - (now - DOWN[id]) / (float) fade), sub);
	}

	/** Eine Taste; k = wie stark sie gerade leuchtet (0 bis 1). */
	static void box(GuiGraphicsExtractor g, Font font, HudSettings hud, int x, int y, int w, int h, String label, float k, String sub) {
		HudRenderer.box(g, hud, x, y, w, h);
		int a = Math.round(Settings.KS_ALPHA.get() * 2.55f * k);
		if (a > 3) {
			Draw.roundedFill(g, x, y, w, h, hud.cornerRadius(), (a << 24) | (Settings.KS_PRESSED.argb() & 0xFFFFFF));
		}
		int fg = 0xFF000000 | Ui.argbMix(0xFF000000 | Settings.KS_TEXT.argb(), 0xFF000000 | Settings.KS_TEXT_DOWN.argb(), k);
		boolean two = sub != null;
		int lw = font.width(label);
		if (lw > w - 2 || h < 9) {
			float s = Math.min(1f, Math.min((w - 2) / (float) lw, h / 9f));
			Gfx.push(g);
			Gfx.translate(g, x + (w - lw * s) / 2f, y + ((two ? h / 2f : h) - 7 * s) / 2f);
			Gfx.scale(g, s);
			Txt.drawString(g, font, label, 0, 0, fg, false);
			Gfx.pop(g);
		} else {
			Txt.drawString(g, font, label, x + (w - lw + 1) / 2, two ? y + Math.max(1, h / 2 - 9) : y + (h - 7) / 2, fg, false);
		}
		if (two) {
			Txt.drawString(g, font, sub, x + (w - font.width(sub) + 1) / 2, y + h / 2 + 1, fg, false);
		}
	}
}
