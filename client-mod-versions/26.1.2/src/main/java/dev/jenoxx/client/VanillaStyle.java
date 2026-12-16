package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;

/** Zeichnet normale Minecraft-Knoepfe und -Regler im JenoXx-Design (Milchglas statt grauer Pixel-Knoepfe). */
public final class VanillaStyle {
	private VanillaStyle() {}

	public static boolean on() {
		return Settings.TH_BUTTONS.bool();
	}

	public static void button(GuiGraphicsExtractor g, AbstractWidget w, int mouseX, int mouseY) {
		Look.update();
		var font = Minecraft.getInstance().font;
		int x = w.getX(), y = w.getY(), bw = w.getWidth(), bh = w.getHeight();
		boolean hov = w.active && w.isHoveredOrFocused();
		int r = Math.min(10, bh / 2);
		Ui.box(g, x, y, bw, bh, r, !w.active ? Look.alpha(Ui.TILE, (Ui.TILE >>> 24) / 2) : hov ? Ui.TILE_HOVER : Ui.PANEL,
				hov ? Look.alpha(Ui.TEXT, 0x40) : Ui.PANEL_RING);
		g.fill(x + Math.max(2, Look.r(r)), y + 1, x + bw - Math.max(2, Look.r(r)), y + 2, Look.alpha(Ui.HILITE, (Ui.HILITE >>> 24) / 2));
		String label = w.getMessage().getString();
		Ui.center(g, font, Ui.fit(font, label, bw - 10), x + bw / 2, y + (bh - 8) / 2, w.active ? Ui.TEXT : Ui.MUTE);
	}

	public static void slider(GuiGraphicsExtractor g, AbstractWidget w, double value, int mouseX, int mouseY) {
		Look.update();
		var font = Minecraft.getInstance().font;
		int x = w.getX(), y = w.getY(), bw = w.getWidth(), bh = w.getHeight();
		boolean hov = w.active && w.isHoveredOrFocused();
		int r = Math.min(10, bh / 2);
		Ui.box(g, x, y, bw, bh, r, hov ? Ui.TILE_HOVER : Ui.PANEL, Ui.PANEL_RING);
		int fw = (int) Math.round((bw - 4) * Math.max(0, Math.min(1, value)));
		if (fw > 0) {
			Ui.fill(g, x + 2, y + 2, Math.max(fw, bh - 4), bh - 4, Math.max(0, r - 2), Look.alpha(Ui.BLUE, Look.dark() ? 0x58 : 0x50));
			// feine Kante als Griff
			int kx = x + 2 + Math.max(bh - 4, fw) - 2;
			g.fill(kx, y + 4, kx + 2, y + bh - 4, Look.alpha(Ui.BLUE, 0xE0));
		}
		String label = w.getMessage().getString();
		Ui.center(g, font, Ui.fit(font, label, bw - 10), x + bw / 2, y + (bh - 8) / 2, w.active ? Ui.TEXT : Ui.MUTE);
	}
}
