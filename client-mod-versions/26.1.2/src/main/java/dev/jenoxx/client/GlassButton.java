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
		if (kind == 6) { // kleiner Symbol-Knopf (label = "symbol|Name"), Name als Tooltip
			boolean hov = isHoveredOrFocused() && active;
			var font = Minecraft.getInstance().font;
			int bar = label.indexOf('|');
			String icon = bar < 0 ? label : label.substring(0, bar);
			String name = bar < 0 ? "" : label.substring(bar + 1);
			int x = getX(), y = getY(), w = getWidth(), h = getHeight();
			if (hov) {
				Ui.fill(g, x, y, w, h, 4, 0xFF1F2127);
			}
			Ui.icon(g, icon, x + (w - 9) / 2, y + (h - 9) / 2, 9, hov ? 0xFFFFFFFF : 0xFF9AA1AD);
			if (FriendClient.unread() > 0 && icon.equals("friends")) {
				Ui.fill(g, x + w - 5, y + 1, 5, 5, 2, Ui.BLUE);
			}
			if (hov && !name.isEmpty()) {
				int tw = (int) (Ui.width(font, name) * 0.75f) + 10;
				int tx = x + w / 2 - tw / 2;
				Ui.box(g, tx, y + h + 6, tw, 13, 4, 0xF4101114, 0xFF2A2C33);
				Ui.textScaled(g, font, name, Ui.REG, tx + 5, y + h + 9.5f, 0xFFFFFFFF, 0.75f);
			}
			return;
		}
		if (kind == 7) { // kompakter Akzent-Knopf mit Symbol
			boolean hov = isHoveredOrFocused() && active;
			var font = Minecraft.getInstance().font;
			int x = getX(), y = getY(), w = getWidth(), h = getHeight();
			Ui.fill(g, x, y, w, h, 4, hov ? Ui.BLUE_HI : Ui.BLUE);
			int lw = Ui.width(font, label, Ui.BOLD) + 13;
			Ui.icon(g, "grid", x + (w - lw) / 2, y + (h - 8) / 2, 8, 0xFFFFFFFF);
			Ui.text(g, font, label, Ui.BOLD, x + (w - lw) / 2 + 13, y + (h - 8) / 2, 0xFFFFFFFF);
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
