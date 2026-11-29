package dev.jenoxx.client;

/** Shield Status: Farbe, die ein Item-Render-State beim Zeichnen bekommt (per Mixin angehaengt). */
public interface ShieldTintHolder {
	void jx$setTint(int argb);

	int jx$getTint();
}
