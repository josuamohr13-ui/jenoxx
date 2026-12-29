package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** Zeichnet HUD-Boxen mit den gemeinsamen HUD-Einstellungen. */
public final class HudRenderer {
	/** Zaehlt gezeichnete HUD-Frames (zum Erkennen, ob ein HUD in diesem Frame sichtbar war). */
	public static long frame = 0;

	private HudRenderer() {}

	/** Eine Textzeile; color = -1 nimmt die Textfarbe des Moduls; icon = Bild davor (oder null); lead = Text noch vor dem Bild. */
	public record Line(String text, int color, net.minecraft.resources.Identifier icon, String lead) {
		public Line(String text, int color, net.minecraft.resources.Identifier icon) {
			this(text, color, icon, "");
		}

		public Line(String text) {
			this(text, -1, null);
		}

		public Line(String text, int color) {
			this(text, color, null);
		}
	}

	/**
	 * Zeilen eines HUDs, hoechstens so oft neu berechnet wie eingestellt (Uhr, Koordinaten, ... aendern sich nicht
	 * hunderte Male je Sekunde). Gezeichnet wird natuerlich weiter in jedem Bild.
	 */
	static List<Line> cached(HudSettings h, java.util.function.Supplier<List<Line>> make) {
		long now = System.nanoTime();
		int rate = Settings.FPS_BOOST.enabled ? Settings.FB_HUD_RATE.get() : 20;
		if (h.kept == null || rate == 0 || HudEditorScreen.active || Minecraft.getInstance().gui.screen() != null || now - h.keptAt >= 1_000_000_000L / rate) {
			h.kept = make.get();
			h.keptAt = now;
		}
		return h.kept;
	}

	public static void drawLines(GuiGraphicsExtractor g, Minecraft mc, HudSettings h, List<Line> lines) {
		drawLines(g, mc, h, lines, 0);
	}

	/** icons = Groesse der Bilder vor den Zeilen (0 = keine). */
	public static void drawLines(GuiGraphicsExtractor g, Minecraft mc, HudSettings h, List<Line> lines, int icons) {
		if (lines.isEmpty()) {
			return;
		}
		h.lines = lines.size();
		if (lines.size() == 1 && !(h.before.getText().isEmpty() && h.after.getText().isEmpty())) {
			Line l = lines.get(0);
			boolean lead = !l.lead().isEmpty();
			lines = List.of(new Line((lead ? "" : h.before.getText()) + l.text() + h.after.getText(), l.color(), l.icon(), lead ? h.before.getText() + l.lead() : ""));
		}
		Font font = mc.font;
		int pad = h.padding.get(), gap = h.spacing.get();
		int maxW = 0, hgt = pad * 2 - gap;
		for (Line l : lines) {
			boolean pic = icons > 0 && l.icon() != null;
			maxW = Math.max(maxW, font.width(l.lead()) + font.width(l.text()) + (pic ? icons + 4 : 0));
			hgt += (pic ? Math.max(8, icons) : 8) + gap;
		}
		int w = maxW + pad * 2 + 1;

		begin(g, h, w, hgt);
		background(g, h, w, hgt);
		int alpha = Math.round(h.textOpacity.get() * 2.55f) << 24;
		int base = h.color.argb() & 0xFFFFFF;
		boolean shadow = h.shadow.bool();
		int y = pad;
		for (Line l : lines) {
			boolean pic = icons > 0 && l.icon() != null;
			int lh = pic ? Math.max(8, icons) : 8, lw = font.width(l.lead()) + font.width(l.text()) + (pic ? icons + 4 : 0);
			int x = pad + 1 + (h.align.get() == 1 ? (maxW - lw) / 2 : h.align.get() == 2 ? maxW - lw : 0);
			if (!l.lead().isEmpty()) {
				Txt.drawString(g, font, l.lead(), x, y + (lh - 8) / 2, alpha | (l.color() >= 0 ? l.color() & 0xFFFFFF : base), shadow);
				x += font.width(l.lead());
			}
			if (pic) {
				Gfx.blit(g, l.icon(), x, y, icons, icons);
				x += icons + 4;
			}
			Txt.drawString(g, font, l.text(), x, y + (lh - 8) / 2, alpha | (l.color() >= 0 ? l.color() & 0xFFFFFF : base), shadow);
			y += lh + gap;
		}
		end(g);
	}

	/** Verschiebt/skaliert das Zeichnen an die eingestellte Position. Muss mit end() beendet werden. */
	public static void begin(GuiGraphicsExtractor g, HudSettings h, int w, int hgt) {
		if (Preview.hud != null) {
			// Vorschau in den Einstellungen: mittig in das kleine Bild
			float k = Math.min(h.scale.get() / 100f, Math.min(Preview.bw / (float) Math.max(1, w), Preview.bh / (float) Math.max(1, hgt)));
			Gfx.push(g);
			Gfx.translate(g, h == Preview.hud ? Preview.bx + (Preview.bw - w * k) / 2 : -20000, Preview.by + (Preview.bh - hgt * k) / 2);
			Gfx.scale(g, k);
			return;
		}
		float s = h.scale.get() / 100f;
		int sw = Math.round(w * s);
		int sh = Math.round(hgt * s);
		int gw = g.guiWidth();
		int gh = g.guiHeight();
		int ox = h.offX.get();
		int oy = h.offY.get();
		int x;
		int y;
		switch (h.anchor.get()) {
			case HudSettings.TOP_CENTER -> { x = (gw - sw) / 2 + ox; y = oy; }
			case HudSettings.TOP_RIGHT -> { x = gw - sw - ox; y = oy; }
			case HudSettings.BOTTOM_LEFT -> { x = ox; y = gh - sh - oy; }
			case HudSettings.BOTTOM_CENTER -> { x = (gw - sw) / 2 + ox; y = gh - sh - oy; }
			case HudSettings.BOTTOM_RIGHT -> { x = gw - sw - ox; y = gh - sh - oy; }
			default -> { x = ox; y = oy; }
		}
		// nie ausserhalb des Bildes (z. B. nach einem kleineren Fenster)
		x = Math.max(0, Math.min(Math.max(0, gw - sw), x));
		y = Math.max(0, Math.min(Math.max(0, gh - sh), y));
		h.bx = x;
		h.by = y;
		h.bw = sw;
		h.bh = sh;
		h.bs = s;
		h.boundsFrame = frame;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(s, s);
	}

	public static boolean wasDrawn(HudSettings h) {
		return h.boundsFrame >= frame - 1;
	}

	/** Verschiebt ein HUD an die Bildschirmposition (x, y) und waehlt dazu passend Anker und Abstaende. */
	public static void moveTo(HudSettings h, int x, int y, int gw, int gh) {
		int w = h.bw;
		int hh = h.bh;
		double cx = x + w / 2.0;
		double cy = y + hh / 2.0;
		int hz = cx < gw / 3.0 ? 0 : (cx > 2 * gw / 3.0 ? 2 : 1);
		int vt = cy < gh / 2.0 ? 0 : 1;
		int ox;
		switch (hz) {
			case 0 -> ox = x;
			case 2 -> ox = gw - (x + w);
			default -> ox = x - (gw - w) / 2;
		}
		int oy = vt == 0 ? y : gh - (y + hh);
		h.anchor.set(vt * 3 + hz);
		h.offX.set(ox);
		h.offY.set(oy);
	}

	/** Setzt die Position auf die Standardwerte zurueck. */
	public static void resetPosition(HudSettings h) {
		h.anchor.set(h.anchor.def);
		h.offX.set(h.offX.def);
		h.offY.set(h.offY.def);
	}

	public static void end(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
	}

	public static void background(GuiGraphicsExtractor g, HudSettings h, int w, int hgt) {
		box(g, h, 0, 0, w, hgt);
	}

	/** Hintergrund (und Rahmen) an einer beliebigen Stelle im HUD. */
	public static void box(GuiGraphicsExtractor g, HudSettings h, int x, int y, int w, int hgt) {
		if (h.background.bool()) {
			Draw.roundedFill(g, x, y, w, hgt, h.cornerRadius(), h.backgroundColor());
			if (h.border.bool()) {
				Draw.roundedOutline(g, x, y, w, hgt, h.cornerRadius(), h.borderColor.argb());
			}
		}
	}
}
