package dev.jenoxx.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Eingabefeld im Stil des Mod-Menues: rund, ohne Vanilla-Rahmen und in der Menue-Schrift. */
public class FlatEditBox extends EditBox {
	private final Font uiFont;
	private final int ox, oy, ow, oh;
	private String hintText = "", icon;
	private int first;

	public FlatEditBox(Font font, int x, int y, int w, int h, Component hint) {
		super(font, x + 6, y + (h - 8) / 2, Math.max(10, w - 12), 10, hint);
		this.uiFont = font;
		this.ox = x;
		this.oy = y;
		this.ow = w;
		this.oh = h;
		setBordered(false);
		setTextColor(Ui.TEXT);
		setTextColorUneditable(Ui.MUTE);
	}

	@Override
	public void setHint(Component hint) {
		super.setHint(hint);
		hintText = hint.getString();
	}

	/** Kleines Symbol vor dem Text (z. B. die Lupe). */
	public FlatEditBox icon(String name) {
		icon = name;
		return this;
	}

	@Override
	public boolean isMouseOver(double mx, double my) {
		return visible && mx >= ox && mx < ox + ow && my >= oy && my < oy + oh;
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (!isVisible()) {
			return;
		}
		boolean focus = isFocused(), hover = isMouseOver(mouseX, mouseY);
		Ui.box(g, ox, oy, ow, oh, oh / 2, focus ? Ui.TILE : Ui.FIELD,
				focus ? Look.alpha(Ui.BLUE, 0xB0) : (hover ? Look.alpha(Ui.LINE, 0x60) : Ui.LINE));
		int x = ox + 10, y = oy + (oh - 8) / 2;
		if (icon != null) {
			Ui.icon(g, icon, ox + 8, oy + (oh - 10) / 2, 10, focus ? Ui.TEXT : Ui.MUTE);
			x += 13;
		}
		int w = ox + ow - 9 - x;
		String v = getValue();
		if (v.isEmpty() && !focus) {
			Ui.text(g, uiFont, Ui.fit(uiFont, hintText, w), x, y, Ui.MUTE);
			return;
		}
		// sichtbarer Ausschnitt: die Schreibmarke bleibt immer im Feld
		int cur = Math.max(0, Math.min(v.length(), getCursorPosition()));
		first = Math.max(0, Math.min(first, v.length()));
		if (cur < first) {
			first = cur;
		}
		while (first < cur && Ui.width(uiFont, v.substring(first, cur)) > w - 2) {
			first++;
		}
		while (first > 0 && Ui.width(uiFont, v.substring(first - 1)) <= w - 2) {
			first--;
		}
		int end = v.length();
		while (end > cur && Ui.width(uiFont, v.substring(first, end)) > w) {
			end--;
		}
		String sel = getHighlighted();
		if (!sel.isEmpty()) {
			int a = v.startsWith(sel, cur) ? cur : cur - sel.length(), b = a + sel.length();
			a = Math.max(a, first);
			b = Math.min(b, end);
			if (b > a) {
				int sx = x + Ui.width(uiFont, v.substring(first, a));
				g.fill(sx, y - 2, x + Ui.width(uiFont, v.substring(first, b)), y + 10, Look.alpha(Ui.BLUE, 0x50));
			}
		}
		Ui.text(g, uiFont, v.substring(first, end), x, y, Ui.TEXT);
		if (focus && (System.currentTimeMillis() / 450) % 2 == 0) {
			int cx = x + Ui.width(uiFont, v.substring(first, cur));
			g.fill(cx, y - 1, cx + 1, y + 9, Ui.TEXT);
		}
	}
}
