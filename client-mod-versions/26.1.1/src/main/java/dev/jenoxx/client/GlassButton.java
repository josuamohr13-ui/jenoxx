package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Button im Mono-Stil des Mod-Menues (fuer Vanilla-Screens mit addRenderableWidget). Alle Arten blenden beim Hovern
 * weich ueber (hover 0..1).
 */
public final class GlassButton extends Button {
	/**
	 * 0 normal, 1 Haupt-Knopf, 2 gruen, 3 rot, 4 grosser Knopf, 5 Symbol-Knopf, 6 Symbol mit Namen (Tooltip),
	 * 7 helle Flaeche, 9 nur Deko; 10/11/12 Menue-Zeile mit Symbol ("symbol|Text"): normal / Akzent / Verlassen.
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
		if (kind == 6) { // Symbol-Knopf (label = "symbol|Name"), Name als Hinweis darunter; Hover = invertiert
			int bar = label.indexOf('|');
			String icon = bar < 0 ? label : label.substring(0, bar);
			String name = bar < 0 ? "" : label.substring(bar + 1);
			int r = Math.min(4, Math.min(w, h) / 3);
			Ui.box(g, x, y, w, h, r, Ui.lerp(Ui.CARD, Ui.WHITE, k), Ui.lerp(Ui.CARD_RING, Ui.WHITE, k));
			int is = Math.max(8, h / 2);
			Ui.icon(g, icon, x + (w - is) / 2, y + (h - is) / 2, is, Ui.lerp(0xFFB4B4BC, Ui.INK, k));
			if (FriendClient.unread() > 0 && icon.equals("friends")) {
				Ui.fill(g, x + w - 5, y - 1, 6, 6, 2, Ui.RED);
			}
			if (k > 0.3f && !name.isEmpty()) {
				int tw = (int) (Ui.width(font, name, Ui.BOLD) * 0.75f) + 10;
				int tx = x + w / 2 - tw / 2;
				int ty = y + h + 4 + Math.round((1f - k) * 3);
				Ui.box(g, tx, ty, tw, 12, 3, Ui.fade(Ui.WHITE, k), 0);
				Ui.textScaled(g, font, name, Ui.BOLD, tx + 5, ty + 3, Ui.fade(Ui.INK, k), 0.75f);
			}
			return;
		}
		if (kind == 7) { // helle Flaeche mit dunkler Schrift (Haupt-Knopf)
			Ui.fill(g, x, y, w, h, Math.min(4, h / 2), Ui.lerp(Ui.WHITE, 0xFFC9C9CD, k));
			int col = Ui.INK;
			int lw = Ui.width(font, label, Ui.BOLD) + 13;
			Ui.icon(g, "grid", x + (w - lw) / 2, y + (h - 8) / 2, 8, col);
			Ui.text(g, font, label, Ui.BOLD, x + (w - lw) / 2 + 13, y + (h - 8) / 2, col);
			return;
		}
		if (kind == 5) { // quadratischer Symbol-Knopf (label = Symbolname)
			int r = Math.min(4, h / 3);
			Ui.box(g, x, y, w, h, r, Ui.lerp(Ui.CARD, Ui.WHITE, k), Ui.lerp(Ui.CARD_RING, Ui.WHITE, k));
			int is = h - 10;
			Ui.icon(g, label, x + (w - is) / 2, y + 5, is, Ui.lerp(0xFFE0E0E3, Ui.INK, k));
			int n = FriendClient.unread();
			if (n > 0 && label.equals("friends")) {
				String t = String.valueOf(Math.min(99, n));
				int bw = Math.max(12, Ui.width(font, t) + 6);
				Ui.fill(g, x + w - bw + 3, y - 3, bw, 12, 3, Ui.RED);
				Ui.center(g, font, t, x + w + 3 - bw / 2, y - 1, 0xFFFFFFFF);
			}
			return;
		}
		if (kind == 4) { // grosser Knopf
			Ui.box(g, x, y, w, h, 5, Ui.lerp(Ui.CARD, Ui.CARD_HOVER, k), Ui.lerp(Ui.CARD_RING, 0xFF55555C, k));
			Ui.center(g, font, label, x + w / 2, y + (h - 8) / 2, Ui.TEXT);
			return;
		}
		int col = Ui.button(g, x, y, w, h, kind == 1 ? 1 : kind == 2 ? 1 : kind == 3 ? 3 : 0, k, active);
		Ui.text(g, font, Ui.fit(font, label, w - 10), kind == 0 ? Ui.REG : Ui.BOLD,
				x + (w - Math.min(w - 10, Ui.width(font, Ui.fit(font, label, w - 10), kind == 0 ? Ui.REG : Ui.BOLD))) / 2,
				y + (h - 8) / 2, col);
	}

	/**
	 * Menue-Zeile (Esc-Menue) im Mono-Stil: schlichte Zeile ohne Kasten, bei Hover invertiert (helle Flaeche, dunkle
	 * Schrift) mit Pfeil rechts. 10 = normal, 11 = Haupt-Zeile (Zurueck zum Spiel, immer hell), 12 = Verlassen (rot).
	 */
	private void menuRow(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, float k) {
		int bar = label.indexOf('|');
		String icon = bar < 0 ? "dot" : label.substring(0, bar);
		String text = bar < 0 ? label : label.substring(bar + 1);
		int r = Math.min(4, h / 2);
		int textCol;
		int iconCol;
		if (kind == 11) {
			Ui.fill(g, x, y, w, h, r, Ui.lerp(Ui.WHITE, 0xFFFFFFFF, k));
			textCol = Ui.INK;
			iconCol = Ui.INK;
		} else if (kind == 12) {
			Ui.fill(g, x, y, w, h, r, Ui.lerp(0x00E5484D, 0xFFE5484D, k));
			Ui.ring(g, x, y, w, h, r, Ui.lerp(0x80E5484D, 0xFFE5484D, k));
			textCol = Ui.lerp(0xFFFF7A7E, 0xFFFFFFFF, k);
			iconCol = textCol;
		} else {
			Ui.fill(g, x, y, w, h, r, Ui.lerp(0xFF1B1B1E, Ui.WHITE, k));
			textCol = !active ? Ui.MUTE : Ui.lerp(0xFFE4E4E7, Ui.INK, k);
			iconCol = !active ? Ui.MUTE : Ui.lerp(0xFF8E8E96, Ui.INK, k);
		}
		int is = Math.min(12, h - 10);
		Ui.icon(g, icon, x + 9, y + (h - is) / 2, is, iconCol);
		Ui.text(g, font, Ui.fit(font, text, w - is - 17 - (k > 0.05f && active ? 16 : 6)), kind == 10 ? Ui.REG : Ui.BOLD, x + 9 + is + 8, y + (h - 8) / 2, textCol);
		if (k > 0.05f && active) {
			// kleiner Pfeil rechts aus Strichen
			int ax = x + w - 12 - Math.round((1f - k) * 4);
			int ay = y + h / 2;
			int c = Ui.tone(Ui.fade(textCol, k));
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
