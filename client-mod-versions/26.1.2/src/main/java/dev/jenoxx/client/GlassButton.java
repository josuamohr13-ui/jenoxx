package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Button im Glas-Stil des Mod-Menues (fuer Vanilla-Screens mit addRenderableWidget). */
public final class GlassButton extends Button {
	/** 0 normal, 1 Akzent, 2 gruen, 3 rot. */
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
		if (kind == 6) { // Kachel mit Symbol + Beschriftung (label = "symbol|Text")
			boolean hov = isHoveredOrFocused() && active;
			var font = Minecraft.getInstance().font;
			int bar = label.indexOf('|');
			String[] p = bar < 0 ? new String[]{label} : new String[]{label.substring(0, bar), label.substring(bar + 1)};
			int x = getX(), y = getY(), w = getWidth(), h = getHeight();
			if (hov) {
				Ui.glow(g, x + w / 2, y + h / 2, w / 2 + 6, Ui.blue(0x30));
			}
			Ui.box(g, x, y, w, h, 12, hov ? Ui.blue(0x30) : 0x0EFFFFFF, hov ? Ui.blue(0xB0) : 0x1EFFFFFF);
			g.fill(x + 10, y, x + w - 10, y + 1, hov ? 0x40FFFFFF : 0x14FFFFFF);
			Ui.icon(g, p[0], x + (w - 14) / 2, y + 10 - (hov ? 1 : 0), 14, hov ? 0xFFFFFFFF : 0xFFD5DEEE);
			if (p.length > 1) {
				float tw = Ui.width(font, p[1]) * 0.72f;
				Ui.textScaled(g, font, p[1], Ui.REG, x + (w - tw) / 2f, y + h - 13, hov ? 0xFFFFFFFF : Ui.DIM, 0.72f);
			}
			int n = FriendClient.unread();
			if (n > 0 && p[0].equals("friends")) {
				String t = String.valueOf(Math.min(99, n));
				int bw = Math.max(12, Ui.width(font, t) + 6);
				Ui.fill(g, x + w - bw + 3, y - 3, bw, 12, 6, Ui.BLUE);
				Ui.center(g, font, t, x + w + 3 - bw / 2, y - 1, 0xFFFFFFFF);
			}
			return;
		}
		if (kind == 7) { // grosser Akzent-Knopf mit Symbol links und Pfeil rechts
			boolean hov = isHoveredOrFocused() && active;
			var font = Minecraft.getInstance().font;
			int x = getX(), y = getY(), w = getWidth(), h = getHeight();
			Ui.glow(g, x + w / 2, y + h / 2, w / 2 + 10, Ui.blue(hov ? 0x50 : 0x30));
			Ui.box(g, x, y, w, h, 10, hov ? Ui.BLUE_HI : Ui.BLUE, 0x60FFFFFF);
			g.fill(x + 12, y + 1, x + w - 12, y + 2, 0x50FFFFFF);
			Ui.icon(g, "grid", x + 12, y + (h - 12) / 2, 12, 0xFFFFFFFF);
			Ui.text(g, font, label, Ui.BOLD, x + 32, y + (h - 8) / 2, 0xFFFFFFFF);
			String k = MenuFrame.count(ModIcons.CAT_ALL) + " mods";
			int kw = (int) (Ui.width(font, k) * 0.7f) + 10;
			Ui.box(g, x + w - kw - 10, y + (h - 12) / 2, kw, 12, 4, 0x26FFFFFF, 0x30FFFFFF);
			Ui.textScaled(g, font, k, Ui.REG, x + w - kw - 5, y + (h - 12) / 2 + 3, 0xE0FFFFFF, 0.7f);
			return;
		}
		if (kind == 5) { // runder Glas-Knopf mit Symbol (label = Symbolname)
			boolean hov = isHoveredOrFocused() && active;
			Ui.shadow(g, getX(), getY(), getWidth(), getHeight(), getHeight() / 2);
			Ui.box(g, getX(), getY(), getWidth(), getHeight(), getHeight() / 2, hov ? Ui.deep(0xC0) : 0x9E101420,
					hov ? 0xB0FFFFFF : 0x50FFFFFF);
			int is = getHeight() - 10;
			Ui.icon(g, label, getX() + (getWidth() - is) / 2, getY() + 5, is, 0xFFFFFFFF);
			int n = FriendClient.unread();
			if (n > 0 && label.equals("friends")) {
				String t = String.valueOf(Math.min(99, n));
				var font = Minecraft.getInstance().font;
				int bw = Math.max(12, Ui.width(font, t) + 6);
				Ui.fill(g, getX() + getWidth() - bw + 3, getY() - 3, bw, 12, 6, Ui.BLUE);
				Ui.center(g, font, t, getX() + getWidth() + 3 - bw / 2, getY() - 1, 0xFFFFFFFF);
			}
			return;
		}
		if (kind == 4) { // JenoXx-Glass-Stil
			boolean hov = isHoveredOrFocused() && active;
			var font = Minecraft.getInstance().font;
			Ui.shadow(g, getX(), getY(), getWidth(), getHeight(), 12);
			Ui.box(g, getX(), getY(), getWidth(), getHeight(), 12, hov ? Ui.deep(0xC0) : 0x9E101420,
					hov ? 0xB0FFFFFF : 0x50FFFFFF);
			Ui.center(g, font, label, getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, 0xFFFFFFFF);
			return;
		}
		boolean hov = isHoveredOrFocused() && active;
		var font = Minecraft.getInstance().font;
		int fill = switch (kind) {
			case 1, 2 -> hov ? Ui.BLUE_HI : Ui.BLUE;
			case 3 -> hov ? 0xFFE0565C : 0xC0D2494F;
			default -> hov ? 0x34FFFFFF : 0x1CFFFFFF;
		};
		int r = Math.min(10, getHeight() / 2);
		Ui.box(g, getX(), getY(), getWidth(), getHeight(), r, fill, kind == 0 ? 0x18FFFFFF : 0);
		Ui.center(g, font, Ui.fit(font, label, getWidth() - 8), getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, 0xFFFFFFFF);
	}
}
