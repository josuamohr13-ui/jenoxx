package dev.jenoxx.client;

import net.minecraft.client.Minecraft;

/**
 * Haelt die FPS stabil: erst wenn sie laenger unter 60 fallen, sieht man Nebensachen weiter hinten (Schatten, Items, Rahmen,
 * Partikel von Fackeln) etwas weniger weit. Laeuft es wieder gut, kommt alles Schritt fuer Schritt zurueck. Spieler bleiben immer.
 */
final class SteadyFps {
	private static final double[] PART = {1, 0.7, 0.5, 0.35};
	/** Tiere und Monster werden sonst ueberall gezeichnet; in Not nur noch so weit. */
	private static final int[] MOBS = {0, 72, 56, 40};
	private static int level, bad, good, rest;

	private SteadyFps() {}

	static int level() {
		return level;
	}

	/** 20-mal je Sekunde. */
	static void tick(Minecraft mc) {
		if (!Settings.FPS_BOOST.enabled || !Settings.FB_STEADY.bool() || mc.level == null) {
			level = bad = good = 0;
			return;
		}
		if (++rest < 20) {
			return;
		}
		rest = 0;
		int fps = mc.getFps(), limit = mc.options.framerateLimit().get();
		if (mc.gui.screen() != null || !mc.isWindowActive() || limit < 60 || mc.player == null || mc.player.tickCount < 200) {
			bad = good = 0; // in Menues, im Hintergrund und beim Laden sagen die FPS nichts aus
			return;
		}
		if (fps < 55) {
			good = 0;
			if (++bad >= 3 && level < PART.length - 1) {
				level++;
				bad = 0;
			}
		} else if (fps > (limit < 90 ? 57 : 80)) {
			bad = 0;
			if (++good >= 12 && level > 0) {
				level--;
				good = 0;
			}
		} else {
			bad = good = 0;
		}
	}

	/** Entfernung in Bloecken, ab der etwas wegfaellt (0 = nie). */
	static double far(Setting s) {
		double m = s.get();
		if (level == 0) {
			return m;
		}
		if (s == Settings.FB_FAR_MOBS) {
			return m == 0 ? MOBS[level] : Math.min(m, MOBS[level]);
		}
		return m * PART[level];
	}
}
