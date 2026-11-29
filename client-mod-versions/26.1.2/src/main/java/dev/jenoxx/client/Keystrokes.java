package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayDeque;

/** Keystrokes-Anzeige: W/A/S/D, Leertaste, linke/rechte Maustaste mit CPS. */
public final class Keystrokes {
	private static final int KEY = 22;
	private static final int GAP = 2;
	private static final int FULL = 3 * KEY + 2 * GAP;

	private static final ArrayDeque<Long> leftClicks = new ArrayDeque<>();
	private static final ArrayDeque<Long> rightClicks = new ArrayDeque<>();
	private static boolean lastLeft;
	private static boolean lastRight;

	private Keystrokes() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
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

		boolean space = Settings.KS_SPACE.bool();
		boolean mouse = Settings.KS_MOUSE.bool();
		boolean cps = mouse && Settings.KS_CPS.bool();

		int rowMouseH = cps ? 26 : 16;
		int h = KEY + GAP + KEY;
		if (space) h += GAP + 14;
		if (mouse) h += GAP + rowMouseH;

		HudRenderer.begin(g, hud, FULL, h);
		int pressed = Settings.KS_PRESSED.argb();

		box(g, font, hud, KEY + GAP, 0, KEY, KEY, "W", o.keyUp.isDown(), null, pressed);
		int row2 = KEY + GAP;
		box(g, font, hud, 0, row2, KEY, KEY, "A", o.keyLeft.isDown(), null, pressed);
		box(g, font, hud, KEY + GAP, row2, KEY, KEY, "S", o.keyDown.isDown(), null, pressed);
		box(g, font, hud, 2 * (KEY + GAP), row2, KEY, KEY, "D", o.keyRight.isDown(), null, pressed);

		int y = row2 + KEY + GAP;
		if (space) {
			box(g, font, hud, 0, y, FULL, 14, "SPACE", o.keyJump.isDown(), null, pressed);
			y += 14 + GAP;
		}
		if (mouse) {
			int half = (FULL - GAP) / 2;
			box(g, font, hud, 0, y, half, rowMouseH, "LMB", left, cps ? String.valueOf(Hooks.clicks ? Clicks.left() : leftClicks.size()) : null, pressed);
			box(g, font, hud, half + GAP, y, FULL - half - GAP, rowMouseH, "RMB", right,
					cps ? String.valueOf(Hooks.clicks ? Clicks.right() : rightClicks.size()) : null, pressed);
		}
		HudRenderer.end(g);
	}

	private static void prune(ArrayDeque<Long> clicks, long now) {
		while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000L) {
			clicks.pollFirst();
		}
	}

	private static void box(GuiGraphicsExtractor g, Font font, HudSettings hud, int x, int y, int w, int h,
							String label, boolean down, String sub, int pressedColor) {
		int r = hud.cornerRadius();
		if (down) {
			Draw.roundedFill(g, x, y, w, h, r, (0xC0 << 24) | (pressedColor & 0xFFFFFF));
		} else if (hud.background.bool()) {
			Draw.roundedFill(g, x, y, w, h, r, hud.backgroundColor());
		}
		int fg = down ? 0xFF101010 : 0xFFFFFFFF;
		int labelY = sub == null ? y + (h - 8) / 2 : y + 4;
		Txt.drawString(g, font, label, x + (w - font.width(label)) / 2, labelY, fg, false);
		if (sub != null) {
			Txt.drawString(g, font, sub, x + (w - font.width(sub)) / 2, y + h - 11, fg, false);
		}
	}
}
