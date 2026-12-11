package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** Zeichnet HUD-Boxen mit den gemeinsamen HUD-Einstellungen. */
public final class HudRenderer {
	/** Zaehlt gezeichnete HUD-Frames (zum Erkennen, ob ein HUD in diesem Frame sichtbar war). */
	public static long frame = 0;

	private static final int PAD = 3;
	private static final int LINE = 10;

	private HudRenderer() {}

	/** Eine Textzeile; color = -1 nimmt die Textfarbe des Moduls. */
	public record Line(String text, int color) {
		public Line(String text) {
			this(text, -1);
		}
	}

	public static void drawLines(GuiGraphicsExtractor g, Minecraft mc, HudSettings h, List<Line> lines) {
		if (lines.isEmpty()) {
			return;
		}
		Font font = mc.font;
		int maxW = 0;
		for (Line l : lines) {
			maxW = Math.max(maxW, font.width(l.text()));
		}
		int w = maxW + PAD * 2 + 1;
		int hgt = lines.size() * LINE - (LINE - 8) + PAD * 2;

		begin(g, h, w, hgt);
		background(g, h, w, hgt);
		int base = h.color.argb();
		boolean shadow = h.shadow.bool();
		int y = PAD;
		for (Line l : lines) {
			Txt.drawString(g, font, l.text(), PAD + 1, y, l.color() >= 0 ? (0xFF000000 | l.color()) : base, shadow);
			y += LINE;
		}
		end(g);
	}

	/** Verschiebt/skaliert das Zeichnen an die eingestellte Position. Muss mit end() beendet werden. */
	public static void begin(GuiGraphicsExtractor g, HudSettings h, int w, int hgt) {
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
		// Mini Map oben rechts: andere HUDs dort rutschen darunter statt sie zu verdecken (nicht im HUD-Editor)
		HudSettings mm = Settings.MM_HUD;
		if (h != mm && Settings.MINIMAP.enabled && wasDrawn(mm) && mm.anchor.get() == HudSettings.TOP_RIGHT
				&& h.anchor.get() == HudSettings.TOP_RIGHT && !(net.minecraft.client.Minecraft.getInstance().screen instanceof HudEditorScreen)
				&& x < mm.bx + mm.bw && x + sw > mm.bx && y < mm.by + mm.bh + 2) {
			y = mm.by + mm.bh + 4 + oy;
		}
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
		if (h.background.bool()) {
			Draw.roundedFill(g, 0, 0, w, hgt, h.cornerRadius(), h.backgroundColor());
		}
	}
}
