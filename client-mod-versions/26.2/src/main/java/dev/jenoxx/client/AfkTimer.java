package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** AFK Timer: wie lange hat man sich nicht mehr bewegt? */
public final class AfkTimer {
	private static double last;
	private static long since = System.currentTimeMillis();

	private AfkTimer() {}

	/** Maus, Blick und Tasten: aendert sich etwas davon, ist man wieder da. */
	public static void tick(Minecraft mc) {
		var p = mc.player;
		if (p == null) {
			since = System.currentTimeMillis();
			return;
		}
		boolean keys = mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()
				|| mc.options.keyJump.isDown() || mc.options.keyShift.isDown() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown();
		double now = mc.mouseHandler.xpos() * 3 + mc.mouseHandler.ypos() * 7 + p.getYRot() * 11 + p.getXRot() * 13;
		if (keys || now != last) {
			last = now;
			long gone = away();
			since = System.currentTimeMillis();
			if (Settings.AFK.enabled && Settings.AFK_BACK.bool() && gone >= limit()) {
				mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("Welcome back! You were away for " + time(gone)), false);
			}
		}
	}

	private static long away() {
		return System.currentTimeMillis() - since;
	}

	private static long limit() {
		return Settings.AFK_AFTER.get() * 1000L;
	}

	private static String time(long ms) {
		long s = ms / 1000, m = s / 60, h = m / 60;
		return h > 0 ? String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m % 60, s % 60) : String.format(java.util.Locale.ROOT, "%d:%02d", m, s % 60);
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		boolean example = HudEditorScreen.active || Preview.hud == Settings.AFK_HUD;
		if (!example && away() < limit()) {
			return;
		}
		HudRenderer.drawLines(g, mc, Settings.AFK_HUD, List.of(new HudRenderer.Line("AFK " + time(example && away() < limit() ? 194_000 : away()))));
	}
}
