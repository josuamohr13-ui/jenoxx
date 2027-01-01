package dev.jenoxx.client;

import net.minecraft.client.Minecraft;

/**
 * Viele Spieler mit Cosmetics auf einmal: zaehlt, wie viel in jedem Bild gezeichnet und geformt wird, und spart erst dann,
 * wenn es zu viel wird - zuerst bei denen, die weit weg stehen. Die eigene Figur und die Menues bleiben immer wie sie sind.
 */
public final class Crowd {
	/** Flaechen je Bild und Zeit zum Formen (ns), ab denen gespart wird. */
	private static final int QUADS = 16_000;
	private static final long TIME = 1_500_000L;
	private static final float[] FINE = {1, 0.78f, 0.6f, 0.46f}, WAIT = {1, 1.5f, 2.5f, 4};

	private static int level, quads;
	private static long time, over, calm;

	private Crowd() {}

	static void drawn(int q) {
		quads += q;
	}

	static void shaped(long ns) {
		time += ns;
	}

	static int level() {
		return level;
	}

	/** Einmal je Bild: eine Stufe rauf, wenn es eine Weile zu viel war, und erst nach ein paar ruhigen Sekunden wieder runter. */
	static void frame() {
		long now = System.nanoTime();
		boolean menu = Minecraft.getInstance().gui.screen() instanceof CosmeticsScreen;
		if (menu || !Settings.FPS_BOOST.enabled) {
			level = 0;
			over = calm = 0;
		} else if (quads > QUADS || time > TIME * 4) {
			calm = 0;
			if (over == 0) {
				over = now;
			} else if (now - over > 250_000_000L && level < FINE.length - 1) {
				level++;
				over = now;
			}
		} else {
			over = 0;
			if (level == 0 || quads > QUADS * 0.4f) {
				calm = 0;
			} else if (calm == 0) {
				calm = now;
			} else if (now - calm > 4_000_000_000L) {
				level--;
				calm = now;
			}
		}
		quads = 0;
		time = 0;
	}

	private static boolean me(int entityId) {
		var p = Minecraft.getInstance().player;
		return p != null && p.getId() == entityId;
	}

	/** So fein werden runde Formen noch gezeichnet (1 = wie sonst). */
	static float fine(int entityId, double distance2) {
		return level == 0 || me(entityId) ? 1 : distance2 < 9 ? Math.max(0.78f, FINE[level]) : FINE[level];
	}

	/** Ab dieser Groesse (Bloecke im Quadrat) wird eine Flaeche noch gezeichnet: etwa ein bis drei Bildpunkte. */
	static float least(int entityId, double distance2) {
		return level == 0 || me(entityId) ? 0 : (float) distance2 * 3.5e-6f * level;
	}

	/** So viel laenger darf eine fertige Form stehen bleiben. */
	static float wait(int entityId, double distance2) {
		return level == 0 || me(entityId) ? 1 : distance2 < 36 ? Math.min(2, WAIT[level]) : WAIT[level];
	}

	/** Kleine Teile (Hut, Schuhe, Pet ...) von Leuten weiter hinten: im Gedraenge weglassen, Fluegel und Umhang bleiben. */
	static boolean skipSmall(int entityId, double distance2) {
		int max = level == 3 ? 12 : level == 2 ? 20 : 0;
		return max > 0 && distance2 > max * max && !me(entityId);
	}
}
