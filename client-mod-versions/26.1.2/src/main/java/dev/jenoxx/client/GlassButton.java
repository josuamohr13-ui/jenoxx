package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Button im Onyx-Stil des Mod-Menues (fuer Vanilla-Screens mit addRenderableWidget). Alle Arten blenden beim Hovern
 * weich ueber (hover 0..1).
 */
public final class GlassButton extends Button {
	/**
	 * 0 Glas, 1 Akzent, 2 gruen, 3 rot, 4 grosser Glas-Knopf, 5 runder Symbol-Knopf, 6 Symbol mit Namen (Tooltip),
	 * 7 weisse Pille, 9 nur Deko; 10/11/12 Menue-Zeile mit Symbol ("symbol|Text"): normal / Akzent / Verlassen.
	 */
	private final int kind;
	private String label;
	/** kind 9: zeichnet nur Deko (z. B. Hintergrund des JenoXx-Pausemenues), nicht anklickbar. */
	public java.util.function.Consumer<GuiGraphicsExtractor> painter;
	/** Weiche Hover-Animation. */
	private float hov;
	private long last = System.nanoTime();

	public GlassButton(int x, int y, int w, int h, String label, int kind, OnPress onPress) {
		super(x, y, w, h, Component.literal(stripIcon(label, kind)), onPress, DEFAULT_NARRATION);
		this.label = label;
		this.kind = kind;
	}

	/** Bei Menue-Zeilen steht vor dem Text das Symbol ("symbol|Text"); die Bildschirmleser bekommen nur den Text. */
	private static String stripIcon(String label, int kind) {
		int bar = label.indexOf('|');
		return kind >= 10 && bar >= 0 ? label.substring(bar + 1) : label;
	}

	public void setLabel(String label) {
		this.label = label;
		setMessage(Component.literal(stripIcon(label, kind)));
	}

	private float hover() {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1_000_000_000f);
		last = now;
		boolean h = isHoveredOrFocused() && active;
		hov += ((h ? 1f : 0f) - hov) * Math.min(1f, dt * 16f);
		if (Math.abs(hov - (h ? 1f : 0f)) < 0.01f) {
			hov = h ? 1f : 0f;
		}
		return hov;
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (kind == 9) {
			if (painter != null) {
				painter.accept(g);
			}
			return;
		}
		float k = hover();
		var font = Minecraft.getInstance().font;
		int x = getX(), y = getY(), w = getWidth(), h = getHeight();
		if (kind >= 10) {
			menuRow(g, font, x, y, w, h, k);
			return;
		}
		if (kind == 6) { // Symbol-Knopf (label = "symbol|Name"), Name als Tooltip darunter
			int bar = label.indexOf('|');
			String icon = bar < 0 ? label : label.substring(0, bar);
			String name = bar < 0 ? "" : label.substring(bar + 1);
			int r = Math.min(w, h) * 3 / 10;
			if (k > 0.02f) {
				Ui.glow(g, x + w / 2, y + h / 2, w, Ui.blue(Math.round(0x30 * k)));
			}
			Ui.box(g, x, y, w, h, r, Ui.lerp(0xC8080809, Ui.blue(0xFF), k), Ui.lerp(0x2CFFFFFF, Ui.BLUE_HI, k));
			Ui.sheen(g, x, y, w, h, r, 0x0E);
			int is = Math.max(9, h / 2 - 2);
			Ui.icon(g, icon, x + (w - is) / 2, y + (h - is) / 2, is, Ui.lerp(0xFFB4B4BC, 0xFFFFFFFF, k));
			if (FriendClient.unread() > 0 && icon.equals("friends")) {
				Ui.fill(g, x + w - 6, y - 1, 7, 7, 3, 0xFFFF5A5F);
			}
			if (k > 0.3f && !name.isEmpty()) {
				int tw = (int) (Ui.width(font, name) * 0.75f) + 12;
				int tx = x + w / 2 - tw / 2;
				int ty = y + h + 5 + Math.round((1f - k) * 3);
				Ui.box(g, tx, ty, tw, 13, 6, Ui.fade(Ui.POPUP, k), Ui.fade(0x30FFFFFF, k));
				Ui.textScaled(g, font, name, Ui.REG, tx + 6, ty + 3.5f, Ui.fade(0xFFFFFFFF, k), 0.75f);
			}
			return;
		}
		if (kind == 7) { // weisse Pille mit dunkler Schrift (bei Hover Akzentfarbe)
			if (k > 0.02f) {
				Ui.glow(g, x + w / 2, y + h / 2, w / 2 + 8, Ui.blue(Math.round(0x40 * k)));
			}
			Ui.fill(g, x, y, w, h, h / 2, Ui.lerp(Ui.WHITE, Ui.BLUE, k));
			int col = Ui.lerp(Ui.INK, 0xFFFFFFFF, k);
			int lw = Ui.width(font, label, Ui.BOLD) + 14;
			Ui.icon(g, "grid", x + (w - lw) / 2, y + (h - 8) / 2, 8, col);
			Ui.text(g, font, label, Ui.BOLD, x + (w - lw) / 2 + 14, y + (h - 8) / 2, col);
			return;
		}
		if (kind == 5) { // runder Glas-Knopf mit Symbol (label = Symbolname)
			int r = h * 3 / 10;
			Ui.shadow(g, x, y, w, h, r);
			Ui.box(g, x, y, w, h, r, Ui.lerp(0xC0080809, Ui.blue(0xE0), k), Ui.lerp(0x38FFFFFF, 0xB0FFFFFF, k));
			Ui.sheen(g, x, y, w, h, r, 0x10);
			int is = h - 10;
			Ui.icon(g, label, x + (w - is) / 2, y + 5, is, 0xFFFFFFFF);
			int n = FriendClient.unread();
			if (n > 0 && label.equals("friends")) {
				String t = String.valueOf(Math.min(99, n));
				int bw = Math.max(12, Ui.width(font, t) + 6);
				Ui.fill(g, x + w - bw + 3, y - 3, bw, 12, 6, Ui.BLUE);
				Ui.center(g, font, t, x + w + 3 - bw / 2, y - 1, 0xFFFFFFFF);
			}
			return;
		}
		if (kind == 4) { // grosser Glas-Knopf
			Ui.shadow(g, x, y, w, h, 9);
			Ui.box(g, x, y, w, h, 9, Ui.lerp(0xB8070708, 0xD0141416, k), Ui.lerp(0x2EFFFFFF, Ui.blue(0xD0), k));
			Ui.sheen(g, x, y, w, h, 9, 0x0E);
			Ui.center(g, font, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
			return;
		}
		int col = Ui.button(g, x, y, w, h, kind == 1 ? 1 : kind == 2 ? 1 : kind == 3 ? 3 : 0, k, active);
		Ui.text(g, font, Ui.fit(font, label, w - 10), kind == 0 ? Ui.REG : Ui.BOLD,
				x + (w - Math.min(w - 10, Ui.width(font, Ui.fit(font, label, w - 10), kind == 0 ? Ui.REG : Ui.BOLD))) / 2,
				y + (h - 8) / 2, col);
	}

	/**
	 * Menue-Zeile (Esc-Menue): Symbol links, Text, bei Hover ein Pfeil rechts und eine Akzent-Kante links.
	 * 10 = Glas, 11 = Akzent (Zurueck zum Spiel), 12 = Verlassen (rot getoent).
	 */
	private void menuRow(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, float k) {
		int bar = label.indexOf('|');
		String icon = bar < 0 ? "dot" : label.substring(0, bar);
		String text = bar < 0 ? label : label.substring(bar + 1);
		int r = Math.min(9, h / 2);
		int textCol;
		int iconCol;
		if (kind == 11) {
			if (k > 0.02f) {
				Ui.glow(g, x + w / 2, y + h / 2, w / 2 + 10, Ui.blue(Math.round(0x34 * k)));
			}
			Ui.fill(g, x, y, w, h, r, Ui.lerp(Ui.BLUE, Ui.BLUE_HI, k));
			Ui.sheen(g, x, y, w, h, r, 0x1E);
			textCol = 0xFFFFFFFF;
			iconCol = 0xFFFFFFFF;
		} else if (kind == 12) {
			Ui.fill(g, x, y, w, h, r, Ui.lerp(0x26E5484D, 0xF0E5484D, k));
			Ui.ring(g, x, y, w, h, r, Ui.lerp(0x5CE5484D, 0xFFFF7A7E, k));
			textCol = Ui.lerp(0xFFFFA4A7, 0xFFFFFFFF, k);
			iconCol = textCol;
		} else {
			Ui.fill(g, x, y, w, h, r, Ui.lerp(0x0EFFFFFF, 0x1EFFFFFF, k));
			Ui.ring(g, x, y, w, h, r, Ui.lerp(0x14FFFFFF, 0x34FFFFFF, k));
			if (k > 0.02f) {
				// Akzent-Kante links
				Ui.fill(g, x + 1, y + 4, 2, h - 8, 1, Ui.blue(Math.round(0xFF * k)));
			}
			textCol = !active ? Ui.MUTE : Ui.lerp(0xFFE4E4E7, 0xFFFFFFFF, k);
			iconCol = !active ? Ui.MUTE : Ui.lerp(0xFF8E8E96, Ui.BLUE_TEXT, k);
		}
		int shift = Math.round(k * 2);
		int is = Math.min(12, h - 10);
		Ui.icon(g, icon, x + 9 + shift, y + (h - is) / 2, is, iconCol);
		Ui.text(g, font, Ui.fit(font, text, w - is - 17 - (k > 0.05f && active ? 16 : 6)), kind == 10 ? Ui.REG : Ui.BOLD, x + 9 + is + 8 + shift, y + (h - 8) / 2, textCol);
		if (k > 0.05f && active) {
			// kleiner Pfeil rechts (gedrehtes "chevron_left" gibt es nicht -> Punkt-Pfeil aus zwei Strichen)
			int ax = x + w - 12 - Math.round((1f - k) * 4);
			int ay = y + h / 2;
			int c = Ui.fade(textCol, k);
			g.fill(ax, ay - 3, ax + 1, ay - 2, c);
			g.fill(ax + 1, ay - 2, ax + 2, ay - 1, c);
			g.fill(ax + 2, ay - 1, ax + 3, ay + 1, c);
			g.fill(ax + 1, ay + 1, ax + 2, ay + 2, c);
			g.fill(ax, ay + 2, ax + 1, ay + 3, c);
		}
		if (!active) {
			Ui.fill(g, x, y, w, h, r, 0x50000000);
		}
	}
}
