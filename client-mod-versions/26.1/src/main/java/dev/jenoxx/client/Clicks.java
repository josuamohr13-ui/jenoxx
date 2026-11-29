package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayDeque;
import java.util.List;

/** Zaehlt Mausklicks (direkt am Maus-Ereignis, auch sehr schnelle Klicks) fuer CPS und Keystrokes. */
public final class Clicks {
	private static final ArrayDeque<Long> LEFT = new ArrayDeque<>();
	private static final ArrayDeque<Long> RIGHT = new ArrayDeque<>();

	private Clicks() {}

	/** Vom MouseHandler-Mixin: Taste gedrueckt (nur im Spiel, nicht in Menues). */
	public static void press(int button) {
		Hooks.clicks = true;
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen != null) {
			return;
		}
		long now = System.currentTimeMillis();
		synchronized (LEFT) {
			if (button == 0) {
				LEFT.addLast(now);
			} else if (button == 1) {
				RIGHT.addLast(now);
			}
		}
	}

	private static int count(ArrayDeque<Long> q) {
		long now = System.currentTimeMillis();
		synchronized (LEFT) {
			while (!q.isEmpty() && now - q.peekFirst() > 1000L) {
				q.pollFirst();
			}
			return q.size();
		}
	}

	public static int left() {
		return count(LEFT);
	}

	public static int right() {
		return count(RIGHT);
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		int l = left();
		int r = right();
		String v = switch (Settings.CPS_MODE.get()) {
			case 1 -> String.valueOf(l);
			case 2 -> String.valueOf(r);
			case 3 -> String.valueOf(l + r);
			default -> l + " | " + r;
		};
		String text = Settings.CPS_LABEL.bool() ? v + " CPS" : v;
		HudRenderer.drawLines(g, mc, Settings.CPS_HUD, List.of(new HudRenderer.Line(text)));
	}
}
