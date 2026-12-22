package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Direction-HUD als Kompass-Leiste: Himmelsrichtungen und Striche laufen mit der Blickrichtung mit,
 * oben die Gradzahl und ein Pfeil auf die aktuelle Richtung (Norden in der Akzentfarbe).
 */
public final class CompassHud {
	private static final String[] LABELS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
	/** Sichtbarer Ausschnitt der Leiste in Grad. */
	private static float SPAN = 120f;
	private static final int BAR_H = 14;

	private CompassHud() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p, float partialTick) {
		HudSettings h = Settings.DIR_HUD;
		SPAN = Settings.DIR_C_SPAN.get();
		Font font = mc.font;
		boolean degrees = Settings.DIR_C_DEGREES.bool();
		int w = Settings.DIR_C_WIDTH.get();
		int top = degrees ? 10 : 0;     // Platz fuer die Gradzahl
		int barY = top + 4;             // darueber der Pfeil (4 Zeilen)
		java.util.List<Waypoints.Waypoint> wps = new java.util.ArrayList<>();
		if (Settings.DIR_C_WAYPOINTS.bool() && mc.level != null) {
			Waypoints.ensureLoaded();
			for (Waypoints.Waypoint wp : Waypoints.inDim(Waypoints.currentDim(mc))) {
				if (wp.visible) {
					wps.add(wp);
				}
			}
		}
		int total = barY + BAR_H + (wps.isEmpty() ? 0 : 10);

		// Minecraft: Yaw 0 = Sueden -> Kompass: 0 = Norden, im Uhrzeigersinn
		float heading = Mth.positiveModulo(p.getViewYRot(partialTick) + 180f, 360f);
		int text = 0xFF000000 | (h.color.rainbow() ? Draw.rainbowRgb(0.5f) : h.color.rgb());
		int accent = 0xFF000000 | Settings.DIR_C_ACCENT.rgb();
		boolean shadow = h.shadow.bool();

		HudRenderer.begin(g, h, w, total);
		HudRenderer.box(g, h, 0, barY, w, BAR_H);

		float pxPerDeg = w / SPAN;
		int first = (int) Math.floor((heading - SPAN / 2) / 15f) * 15;
		for (int d = first; d <= heading + SPAN / 2 + 15; d += 15) {
			int x = Math.round(w / 2f + (d - heading) * pxPerDeg);
			if (x < 3 || x > w - 3) {
				continue;
			}
			float fade = Mth.clamp((w / 2f - Math.abs(x - w / 2f)) / (w * 0.18f), 0f, 1f);
			int a = Math.round(255 * fade);
			if (a < 16) {
				continue;
			}
			int dd = Math.floorMod(d, 360);
			if (dd % 90 == 0 || dd % 45 == 0 && !Settings.DIR_C_MAIN.bool()) {
				String label = LABELS[dd / 45];
				int c = withAlpha(dd == 0 ? accent : text, a);
				Txt.drawString(g, font, label, x - font.width(label) / 2 + 1,barY + 3, c, shadow);
			} else {
				g.fill(x, barY + BAR_H - 6, x + 1, barY + BAR_H - 2, withAlpha(text, a * 2 / 3));
			}
		}

		// Waypoints: farbige Markierung in der Leiste, Kuerzel darunter; ausserhalb des Ausschnitts am Rand (blasser)
		for (Waypoints.Waypoint wp : wps) {
			double dx = wp.x + 0.5 - p.getX();
			double dz = wp.z + 0.5 - p.getZ();
			if (dx * dx + dz * dz < 1) {
				continue;
			}
			float bearing = (float) Math.toDegrees(Math.atan2(dx, -dz));
			float rel = Mth.wrapDegrees(bearing - heading);
			if (Math.abs(rel) > SPAN / 2 - 4) {
				continue; // nicht im sichtbaren Ausschnitt -> nicht anzeigen
			}
			int x = Math.round(w / 2f + rel * pxPerDeg);
			int rgb = Waypoints.COLORS[Math.floorMod(wp.color, Waypoints.COLORS.length)];
			// zum Rand hin weich ausblenden, wie die Himmelsrichtungen
			float a = Mth.clamp((w / 2f - Math.abs(x - w / 2f)) / (w * 0.18f), 0f, 1f);
			if (a < 0.08f) {
				continue;
			}
			// wie das Waypoint-Symbol in der Welt: kleine Pille in der Waypoint-Farbe mit dem Kuerzel, nur kleiner
			String ab = Waypoints.abbrOf(wp);
			float ts = 0.62f;
			int tw = (int) Math.ceil(Ui.width(font, ab, Ui.BOLD) * ts);
			int bw = Math.max(9, tw + 6);
			int bh = 8;
			int py = barY + BAR_H + 1;
			g.fill(x, barY + BAR_H - 4, x + 1, py, Draw.withAlpha(0xFF000000 | rgb, a)); // Strich in die Leiste
			Ui.fill(g, x - bw / 2 - 1, py - 1, bw + 2, bh + 2, (bh + 2) / 2, Draw.withAlpha(0xFF000000, 0.35f * a));
			Ui.fill(g, x - bw / 2, py, bw, bh, bh / 2, Draw.withAlpha(0xFF000000 | rgb, a));
			if (!ab.isEmpty()) {
				int lum = ((rgb >> 16) & 255) * 299 + ((rgb >> 8) & 255) * 587 + (rgb & 255) * 114;
				int tc = lum > 150_000 ? 0xFF0E141E : 0xFFFFFFFF;
				Ui.textScaled(g, font, ab, Ui.BOLD, x - tw / 2f, py + 1.3f, Draw.withAlpha(tc, a), ts);
			}
		}

		// Pfeil auf die Blickrichtung und Gradzahl
		int cx = w / 2;
		for (int row = 0; row < 4 && Settings.DIR_C_ARROW.bool(); row++) {
			int half = 3 - row;
			g.fill(cx - half, top + row, cx + half + 1, top + row + 1, accent);
		}
		if (degrees) {
			String deg = String.valueOf(Math.round(heading) % 360);
			Txt.drawString(g, font, deg, cx - font.width(deg) / 2 + 1, 0, text, shadow);
		}
		HudRenderer.end(g);
	}

	private static int withAlpha(int argb, int alpha) {
		return (Mth.clamp(alpha, 0, 255) << 24) | (argb & 0xFFFFFF);
	}
}
