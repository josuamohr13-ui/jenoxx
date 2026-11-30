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
