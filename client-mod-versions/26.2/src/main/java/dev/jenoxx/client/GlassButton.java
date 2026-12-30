package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Button im Glas-Stil des Mod-Menues (fuer Vanilla-Screens mit addRenderableWidget). */
public final class GlassButton extends Button {
	/** 0 Glas klein, 1/2 Akzent, 3 Gefahr, 4 Glas gross, 5 runder Symbol-Knopf, 6 Akzent gross. */
	private final int kind;
	private String label;

	public GlassButton(int x, int y, int w, int h, String label, int kind, OnPress onPress) {
		super(x, y, w, h, Component.literal(label), onPress, DEFAULT_NARRATION);
		this.label = label;
		this.kind = kind;
	}

	public void setLabel(String label) {
		this.label = label;
		setMessage(Component.literal(label));
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Look.update();
		boolean hov = isHoveredOrFocused() && active;
		var font = Minecraft.getInstance().font;
		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		if (kind == 5) { // runder Glas-Knopf mit Symbol (label = Symbolname)
			Ui.shadow(g, x, y, w, h, h / 2);
			Ui.box(g, x, y, w, h, h / 2, hov ? Ui.TILE_HOVER : Ui.PANEL, Ui.PANEL_RING);
			g.fill(x + h / 2, y + 1, x + w - h / 2, y + 2, Ui.HILITE);
			int is = h - 12;
			Ui.icon(g, label, x + (w - is) / 2, y + (h - is) / 2, is, hov ? Ui.TEXT : Ui.DIM);
			int n = FriendClient.unread();
			if (n > 0 && label.equals("friends")) {
				String t = String.valueOf(Math.min(99, n));
				int bw = Math.max(12, Ui.width(font, t) + 6);
				Ui.fill(g, x + w - bw + 3, y - 3, bw, 12, 6, Ui.RED);
				Ui.center(g, font, t, x + w + 3 - bw / 2, y - 1, 0xFFFFFFFF);
			}
			return;
		}
		int r = kind == 4 || kind == 6 ? 12 : Math.min(10, h / 2);
		if ((kind == 1 || kind == 2 || kind == 6) && active) { // Hauptknopf in der Akzentfarbe
			if (Liquid.on() && Minecraft.getInstance().gui.screen() instanceof HudEditorScreen) { // direkt ueber der Welt: klare Linse
				Liquid.lens(g, x, y, w, h, h / 2, Look.alpha(Ui.BLUE, hov ? 0xD8 : 0xB4), Look.alpha(Ui.BLUE, hov ? 0xB8 : 0x8C));
			} else {
				if (!Liquid.on()) {
					Ui.shadow(g, x, y, w, h, r);
				}
				Ui.gem(g, x, y, w, h, r, hov ? Ui.BLUE_HI : Ui.BLUE);
			}
			Ui.center(g, font, Ui.fit(font, label, w - 10), x + w / 2, y + (h - 8) / 2, Ui.ON_ACCENT);
			return;
		}
		if (kind == 3) { // Gefahr (z. B. Verbindung trennen)
			Ui.box(g, x, y, w, h, r, hov ? Look.alpha(Ui.RED, 0x40) : Look.alpha(Ui.RED, 0x1C), Look.alpha(Ui.RED, 0x60));
			Ui.center(g, font, Ui.fit(font, label, w - 10), x + w / 2, y + (h - 8) / 2, Ui.RED);
			return;
		}
		// Glas (kind 0 klein, kind 4 gross)
		if (Liquid.on()) {
			Liquid.tile(g, x, y, w, h, r, hov ? Ui.TILE_HOVER : kind == 4 ? Look.alpha(Ui.PANEL, 0x90) : Ui.TILE, hov ? 1f : 0f, active ? 0.35f : 0f);
			Ui.center(g, font, Ui.fit(font, label, w - 10), x + w / 2, y + (h - 8) / 2, active ? Ui.TEXT : Ui.MUTE);
			return;
		}
		if (kind == 4) {
			Ui.shadow(g, x, y, w, h, r);
		}
		Ui.box(g, x, y, w, h, r, hov ? Ui.TILE_HOVER : (kind == 4 ? Ui.PANEL : Ui.TILE), kind == 4 ? Ui.PANEL_RING : Ui.LINE);
		g.fill(x + Math.max(2, Look.r(r)), y + 1, x + w - Math.max(2, Look.r(r)), y + 2, Look.alpha(Ui.HILITE, (Ui.HILITE >>> 24) * 2 / 3));
		Ui.center(g, font, Ui.fit(font, label, w - 10), x + w / 2, y + (h - 8) / 2, active ? Ui.TEXT : Ui.MUTE);
	}
}
