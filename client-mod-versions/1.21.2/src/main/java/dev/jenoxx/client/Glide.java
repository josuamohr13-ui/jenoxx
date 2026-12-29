package dev.jenoxx.client;

import net.minecraft.client.Minecraft;

/**
 * Weiches Scrollen: das Mausrad setzt nur ein Ziel, die Liste gleitet dorthin. Der Bildschirm behaelt seinen eigenen
 * Scroll-Wert; setzt er ihn selbst (Suche, Leiste ziehen), springt die Liste wie gewohnt sofort.
 */
final class Glide {
	private double pos, to;
	private int last;
	private long at;

	private void sync(int scroll) {
		if (scroll != last) {
			pos = to = last = scroll;
		}
	}

	/** Mausrad: Ziel um so viele Punkte verschieben. */
	void wheel(int scroll, double by, int max) {
		sync(scroll);
		to = Math.max(0, Math.min(max, to + by));
	}

	/** Einmal je Bild: der neue Scroll-Wert. */
	int step(int scroll, int max) {
		long now = System.nanoTime();
		double dt = Math.min(0.05, (now - at) / 1e9);
		at = now;
		sync(scroll);
		to = Math.max(0, Math.min(max, to));
		pos = Settings.TH_ANIM.bool() ? pos + (to - pos) * (1 - Math.exp(-dt * 15)) : to;
		if (Math.abs(to - pos) < 0.2) {
			pos = to;
		}
		pos = Math.min(max, pos);
		last = (int) Math.floor(pos);
		return last;
	}

	/** Rest hinter dem Komma, auf echte Bildpunkte gerundet: damit ruckt auch langsames Ausgleiten nicht. */
	float rest(float uiScale) {
		double px = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale() * uiScale);
		return (float) (Math.round((pos - last) * px) / px);
	}
}
