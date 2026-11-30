package dev.jenoxx.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Eingabefeld im Stil des Mod-Menues: abgerundet, dunkel, ohne Vanilla-Rahmen. */
public class FlatEditBox extends EditBox {
	private final int ox;
	private final int oy;
	private final int ow;
	private final int oh;

	public FlatEditBox(Font font, int x, int y, int w, int h, Component hint) {
		super(font, x + 6, y + (h - 8) / 2, Math.max(10, w - 12), 10, hint);
		this.ox = x;
		this.oy = y;
		this.ow = w;
		this.oh = h;
		setBordered(false);
		setTextColor(Theme.TEXT);
		setTextColorUneditable(Theme.TEXT_MUTE);
	}

	@Override
	public boolean isMouseOver(double mx, double my) {
		return visible && mx >= ox && mx < ox + ow && my >= oy && my < oy + oh;
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		boolean focus = isFocused();
		boolean hover = isMouseOver(mouseX, mouseY);
		int r = Math.min(oh / 2, 8);
		Ui.box(g, ox, oy, ow, oh, r, focus ? 0x50000000 : 0x38000000,
				focus ? Ui.blue(0xC0) : (hover ? 0x40FFFFFF : 0x1CFFFFFF));
		super.extractWidgetRenderState(g, mouseX, mouseY, partialTick);
	}
}
