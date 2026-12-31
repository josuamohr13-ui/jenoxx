package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Seite "Creator" in JenoXx+: Code eines Creators benutzen, eigenes Symbol aussuchen und (Besitzer) Creator verwalten. */
final class CreatorPage {
	private static final int[] COLORS = {0xFFFFFF, 0xFF4D6A, 0xFF8A3D, 0xFFD23D, 0x7CFF6B, 0x2BD9A0, 0x3DD8FF, 0x5C9DFF, 0x7B5CFF, 0xC45CFF, 0xFF5CC8, 0x9AA3AF};
	static String code = "", player = "", newCode = "";
	private static int cx, cw, top, bottom, scroll;

	private CreatorPage() {}

	static void layout(int x, int y, int w, int b) {
		cx = x;
		top = y;
		cw = w;
		bottom = b;
	}

	static void open() {
		FriendClient.send("PERKS");
		if (Plus.owner()) {
			Plus.admin("CREATORS");
		}
	}

	// ---- Plaetze ----

	/** Eingabefeld und Knopf fuer den Code eines anderen Creators. */
	static int[] codeBox() {
		return new int[]{cx + 12, top + 34, 130, 20};
	}

	static int[] codeButton() {
		return new int[]{cx + 148, top + 34, 74, 20};
	}

	private static int ownY() {
		return top + 74;
	}

	private static int cell() {
		return Math.min(30, (cw - 24) / 12);
	}

	private static int[] iconCell(int i) {
		int s = cell();
		return new int[]{cx + 12 + i % 12 * s, ownY() + 36 + i / 12 * s, s - 4, s - 4};
	}

	private static int[] colorCell(int i) {
		int s = Math.min(22, cell());
		return new int[]{cx + 12 + i * s, ownY() + 40 + 2 * cell(), s - 5, s - 5};
	}

	private static int ownH() {
		return 40 + 2 * cell() + Math.min(22, cell()) + 6;
	}

	private static int adminY() {
		return Creators.own != null ? ownY() + ownH() + 10 : ownY();
	}

	static int[] adminBox(int i) {
		return new int[]{cx + 12 + i * 122, adminY() + 24, 116, 20};
	}

	static int[] adminButton() {
		return new int[]{cx + 12 + 244, adminY() + 24, 92, 20};
	}

	private static int rows() {
		return Math.max(0, (bottom - adminY() - 52) / 26);
	}

	private static int[] row(int i) {
		int w = (cw - 30) / 2;
		return new int[]{cx + 12 + i % 2 * (w + 6), adminY() + 50 + (i / 2 - scroll) * 26, w, 23};
	}

	static void wheel(double dy) {
		scroll = Math.max(0, Math.min(Math.max(0, (Creators.all().size() + 1) / 2 - rows()), scroll - (int) Math.signum(dy)));
	}

	// ---- Bild ----

	static void render(GuiGraphicsExtractor g, Font font, int mx, int my) {
		String me = Minecraft.getInstance().getUser().getName();
		Creators.Creator fan = Creators.fan, own = Creators.own;
		Ui.iosTile(g, cx, top, cw, 66, 14, 0f, 0f);
		Ui.text(g, font, "Use a creator code", Ui.BOLD, cx + 12, top + 10, Ui.TEXT);
		Ui.textScaled(g, font, Ui.fit(font, "You get the icon of this creator next to your name. It is free.", (int) ((cw - 24) / 0.8f)), Ui.REG, cx + 12, top + 22, Ui.MUTE, 0.8f);
		int rx = cx + 232, rw = cx + cw - 12 - rx;
		if (fan != null && rw > 60) {
			Ui.fill(g, rx, top + 32, rw, 24, 8, Ui.FIELD);
			big(g, font, fan.icon(), fan.rgb(), rx + 13, top + 37, 14);
			Ui.text(g, font, Ui.fit(font, "You support " + fan.name(), rw - 46), rx + 26, top + 40, Ui.TEXT);
			int[] x = remove();
			Ui.icon(g, "close", x[0] + 5, x[1] + 5, 8, Ui.in(mx, my, x[0], x[1], x[2], x[3]) ? Ui.RED : Ui.MUTE);
		} else if (own == null && rw > 60) {
			Ui.text(g, font, Ui.fit(font, "Ask your favourite creator for the code.", rw), rx, top + 40, Ui.MUTE);
		}
		if (own != null) {
			int y = ownY();
			Ui.iosTile(g, cx, y, cw, ownH(), 14, 0f, 0f);
			Ui.text(g, font, "Your code: " + own.code(), Ui.BOLD, cx + 12, y + 10, Ui.TEXT);
			int nx = cx + 18 + Ui.width(font, "Your code: " + own.code(), Ui.BOLD);
			int copy = Ui.width(font, "Copy") + 10;
			Ui.fill(g, nx, y + 6, copy, 15, 7, Ui.in(mx, my, nx, y + 6, copy, 15) ? Ui.TILE_HOVER : Ui.FIELD);
			Ui.text(g, font, "Copy", nx + 5, y + 10, Ui.TEXT);
			String n = own.fans() == 1 ? "1 player uses it" : own.fans() + " players use it";
			Ui.text(g, font, n, nx + copy + 7, y + 10, Ui.MUTE);
			nameplate(g, font, me, own, cx + cw - 12, y + 8);
			Ui.textScaled(g, font, "Pick your icon and its colour. Everyone with your code wears it too.", Ui.REG, cx + 12, y + 23, Ui.MUTE, 0.8f);
			for (int i = 0; i < Creators.ICONS; i++) {
				int[] r = iconCell(i);
				boolean hov = Ui.in(mx, my, r[0], r[1], r[2], r[3]), on = i == own.icon();
				Ui.fill(g, r[0], r[1], r[2], r[3], 8, Ui.light() ? 0xFF3A3F4A : hov ? Ui.TILE_HOVER : Ui.FIELD);
				if (on) {
					Ui.ring(g, r[0], r[1], r[2], r[3], 8, 0xFF000000 | own.rgb());
				}
				big(g, font, i, on || hov ? own.rgb() : 0xC8CCD6, r[0] + r[2] / 2f, r[1] + r[3] / 2f - 7, 14);
			}
			for (int i = 0; i < COLORS.length; i++) {
				int[] r = colorCell(i);
				boolean on = COLORS[i] == own.rgb();
				Ui.fill(g, r[0], r[1], r[2], r[3], r[2] / 2, 0xFF000000 | COLORS[i]);
				if (on || Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					Ui.ring(g, r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, r[2] / 2 + 2, on ? Ui.TEXT : Ui.MUTE);
				}
			}
		}
		if (Plus.owner()) {
			int y = adminY();
			List<Creators.Creator> all = Creators.all();
			Ui.text(g, font, "Creators: " + all.size(), Ui.BOLD, cx + 12, y + 8, Ui.TEXT);
			for (int i = scroll * 2; i < Math.min(all.size(), (scroll + rows()) * 2); i++) {
				Creators.Creator c = all.get(i);
				int[] r = row(i);
				boolean hov = Ui.in(mx, my, r[0], r[1], r[2], r[3]), x = hov && mx >= r[0] + r[2] - 22;
				Ui.iosTile(g, r[0], r[1], r[2], r[3], 10, hov ? 1f : 0f, 0f);
				big(g, font, c.icon(), c.rgb(), r[0] + 14, r[1] + 5, 12);
				Ui.text(g, font, c.name(), Ui.BOLD, r[0] + 26, r[1] + 8, Ui.TEXT);
				int nx = r[0] + 32 + Ui.width(font, c.name(), Ui.BOLD);
				Ui.text(g, font, Ui.fit(font, c.code() + " - " + c.fans(), r[0] + r[2] - 26 - nx), nx, r[1] + 8, Ui.MUTE);
				Ui.icon(g, "close", r[0] + r[2] - 16, r[1] + 7, 8, x ? Ui.RED : Ui.MUTE);
			}
		} else if (own == null) {
			Ui.textScaled(g, font, Ui.fit(font, "You make videos or streams? Ask the JenoXx team for your own code and icon.", (int) (cw / 0.85f)), Ui.REG, cx + 2, ownY() + 2, Ui.MUTE, 0.85f);
		}
	}

	private static int[] remove() {
		return new int[]{cx + cw - 32, top + 35, 18, 18};
	}

	/** So steht es im Spiel ueber dem Kopf (rechtsbuendig bei right). */
	private static void nameplate(GuiGraphicsExtractor g, Font font, String who, Creators.Creator c, int right, int y) {
		Component text = Component.empty().append(NameStyle.icon(Plus.role(), Plus.active())).append(Component.literal(" ")).append(Creators.glyph(c.icon(), c.rgb()))
				.append(Component.literal(" " + who));
		int w = font.width(text);
		Ui.fill(g, right - w - 10, y, w + 10, 15, 6, 0x90000000);
		Txt.drawString(g, font, text, right - w - 5, y + 4, 0xFFFFFFFF, false);
	}

	private static void big(GuiGraphicsExtractor g, Font font, int icon, int rgb, float mid, float y, float size) {
		Component c = Creators.glyph(icon, rgb);
		float k = size / 9f;
		Gfx.push(g);
		Gfx.translate(g, mid - (font.width(c) - 1) * k / 2, y);
		Gfx.scale(g, k);
		Txt.drawString(g, font, c, 0, 0, 0xFFFFFFFF, false);
		Gfx.pop(g);
	}

	// ---- Klicks ----

	static void use() {
		String c = code.trim().toLowerCase(java.util.Locale.ROOT);
		if (!c.isEmpty()) {
			FriendClient.send("CODE", c);
			code = "";
		}
	}

	static void make() {
		if (!player.isBlank() && !newCode.isBlank()) {
			Plus.admin("CREATOR", player.trim(), newCode.trim().toLowerCase(java.util.Locale.ROOT));
		}
	}

	static boolean click(Font font, double mx, double my) {
		Creators.Creator own = Creators.own;
		int[] x = remove();
		if (Creators.fan != null && Ui.in(mx, my, x[0], x[1], x[2], x[3])) {
			FriendClient.send("CODE", "-");
			return true;
		}
		if (own != null) {
			int nx = cx + 18 + Ui.width(font, "Your code: " + own.code(), Ui.BOLD);
			if (Ui.in(mx, my, nx, ownY() + 6, Ui.width(font, "Copy") + 10, 15)) {
				Minecraft.getInstance().keyboardHandler.setClipboard(own.code());
				return true;
			}
			for (int i = 0; i < Creators.ICONS; i++) {
				int[] r = iconCell(i);
				if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					FriendClient.send("CICON", String.valueOf(i), String.valueOf(own.rgb()));
					return true;
				}
			}
			for (int i = 0; i < COLORS.length; i++) {
				int[] r = colorCell(i);
				if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					FriendClient.send("CICON", String.valueOf(own.icon()), String.valueOf(COLORS[i]));
					return true;
				}
			}
		}
		if (Plus.owner()) {
			List<Creators.Creator> all = Creators.all();
			for (int i = scroll * 2; i < Math.min(all.size(), (scroll + rows()) * 2); i++) {
				int[] r = row(i);
				if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					if (mx >= r[0] + r[2] - 22) {
						Plus.admin("CREATOR", all.get(i).name(), "none");
					} else {
						player = all.get(i).name();
						newCode = all.get(i).code();
					}
					return true;
				}
			}
		}
		return false;
	}
}
