package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Seite "Creator" in JenoXx+: eigenes Symbol aussuchen, Code eines Creators benutzen und (Besitzer) Creator verwalten.
 * Rechts steht immer die eigene Figur mit dem Namen, so wie andere sie sehen; beim Zeigen auf ein Symbol probiert sie es an.
 */
final class CreatorPage {
	private static final int[] COLORS = {0xFFFFFF, 0xFF4D6A, 0xFF8A3D, 0xFFD23D, 0x7CFF6B, 0x2BD9A0, 0x3DD8FF, 0x5C9DFF, 0x7B5CFF, 0xC45CFF, 0xFF5CC8, 0x9AA3AF, 0x5A5A6E};
	/** Welche Farbe am besten zu einem Symbol passt (wird beim Aussuchen genommen). */
	private static final int[] NATURAL = {0xFFD23D, 0xFF4D6A, 0x3DD8FF, 0xFF8A3D, 0x7CE4FF, 0xC9B8FF, 0xFFC93D, 0x8FD8FF, 0xC45CFF, 0x7B5CFF, 0xB9D4E8, 0x5C9DFF, 0x3DD8FF, 0xE0A06A, 0x7CFF6B, 0xFF7CC8,
			0xFF8A5C, 0xFFFFFF, 0xDDE6FF, 0xF2F2F2, 0x5C9DFF, 0xFF4D6A, 0x2BD96A, 0xFFD23D, 0xFFB060, 0x2BD9A0, 0xFF8A3D, 0x7CFF6B, 0x7CE06B, 0xFFFFFF, 0x9FB4C8, 0x9CFF6B,
			0xFF4D4D, 0xFFFFFF, 0xFF5CC8, 0xFF8AC0, 0xFFD23D, 0x6A6A80, 0x2BD9A0, 0xFF3D5A};
	private static final String[] NAMES = {"Crown", "Heart", "Lightning", "Fire", "Diamond", "Moon", "Cool sun", "Snowflake", "Music", "Gamer", "Sword", "Shield", "Pickaxe", "Paw", "Leaf", "Flower",
			"Planet", "Rocket", "Ghost", "Skull", "Camera", "Headphones", "Clover", "Sparkle", "Cat", "Dragon", "Fox", "Slime", "Frog", "Panda", "Robot", "Alien",
			"Devil", "Angel", "Potion", "Donut", "Trophy", "Bomb", "Eye", "Rose"};
	private static final int ICON = 0, USE = 1, TEAM = 2, WISH = 3, WISHES = 4;
	private static final String[] VIEWS = {"My icon", "Use a code", "Creators", "Wish an icon", "Wishes"};
	/** Text und Farbe vom Wunsch, bevor er abgeschickt ist. */
	static String wish = "";
	private static int wishRgb = -1;
	private static String copiedWish = "";
	static String code = "", player = "", newCode = "";
	private static int cx, cw, top, bottom, scroll, view, side;
	private static int shown = -1;
	private static long shownAt;

	private CreatorPage() {}

	static void layout(int x, int y, int w, int b) {
		cx = x;
		top = y;
		bottom = b;
		side = Math.max(110, Math.min(180, w * 28 / 100));
		cw = w - side - 10;
		if (at() < 0) {
			view = ids()[0];
		}
	}

	static void open() {
		FriendClient.send("PERKS");
		if (Plus.owner()) {
			Plus.admin("CREATORS");
			Plus.admin("WISHES");
		}
	}

	/** Welche Unterseiten es fuer diesen Spieler gibt. */
	private static int[] ids() {
		return Plus.owner() ? Creators.own != null ? new int[]{ICON, WISH, USE, TEAM, WISHES} : new int[]{TEAM, WISHES, USE} : Creators.own != null ? new int[]{ICON, WISH, USE} : new int[]{USE};
	}

	private static int at() {
		int[] l = ids();
		for (int i = 0; i < l.length; i++) {
			if (l[i] == view) {
				return i;
			}
		}
		return -1;
	}

	private static String[] tabs() {
		int[] l = ids();
		String[] out = new String[l.length];
		for (int i = 0; i < out.length; i++) {
			out[i] = l[i] == WISHES && !Creators.wishes().isEmpty() ? VIEWS[WISHES] + " " + Creators.wishes().size() : VIEWS[l[i]];
		}
		return out;
	}

	static boolean usePage() {
		return view == USE;
	}

	static boolean wishPage() {
		return view == WISH && Creators.own != null;
	}

	static boolean wishLocked() {
		return Creators.wish != null && Creators.wish.state().equals("work");
	}

	static int[] wishBox() {
		return new int[]{cx + 14, y0() + 42, cw - 28, 22};
	}

	static int[] wishButton() {
		return new int[]{cx + cw - 104, y0() + 98, 90, 20};
	}

	static void sendWish() {
		if (wish.trim().length() >= 3) {
			FriendClient.send("CWISH", FriendClient.b64(wish.trim()), String.valueOf(wishColor()));
		}
	}

	private static int wishColor() {
		return wishRgb >= 0 ? wishRgb : Creators.wish != null ? Creators.wish.rgb() : COLORS[6];
	}

	private static int[] wishDot(int i) {
		int s = Math.min(20, (cw - 140) / COLORS.length);
		return new int[]{cx + 16 + i * s, y0() + 102, s - 7, s - 7};
	}

	/** Alle Symbole, die ich aussuchen kann: die normalen und meine eigenen. */
	private static int[] icons() {
		int[] m = Creators.made, out = new int[Creators.ICONS + m.length];
		for (int i = 0; i < out.length; i++) {
			out[i] = i < Creators.ICONS ? i : m[i - Creators.ICONS];
		}
		return out;
	}

	private static int natural(int icon) {
		return icon < NATURAL.length ? NATURAL[icon] : Creators.wish != null ? Creators.wish.rgb() : 0xFFFFFF;
	}

	static boolean teamPage() {
		return view == TEAM;
	}

	/** Oberkante des Inhalts unter der Auswahl. */
	private static int y0() {
		return ids().length > 1 ? top + 26 : top;
	}

	private static boolean low() {
		return bottom - y0() < 190;
	}

	// ---- Plaetze ----

	/** Eingabefeld und Knopf fuer den Code eines anderen Creators. */
	static int[] codeBox() {
		return new int[]{cx + 14, y0() + 38, Math.min(170, cw - 122), 22};
	}

	static int[] codeButton() {
		int[] b = codeBox();
		return new int[]{b[0] + b[2] + 8, b[1], 86, 22};
	}

	private static int headH() {
		return low() ? 0 : 46;
	}

	private static int gridY() {
		return y0() + headH() + (headH() > 0 ? 8 : 0);
	}

	private static int cols() {
		return low() ? 14 : 10;
	}

	private static int cell() {
		int rows = (icons().length + cols() - 1) / cols();
		return Math.max(12, Math.min(38, Math.min((cw - 20) / cols(), (bottom - gridY() - 40) / rows)));
	}

	private static int[] iconCell(int i) {
		int s = cell(), x0 = cx + (cw - cols() * s) / 2 + 2;
		return new int[]{x0 + i % cols() * s, gridY() + 9 + i / cols() * s, s - 4, s - 4};
	}

	private static int colorY() {
		return gridY() + 9 + (icons().length + cols() - 1) / cols() * cell() + 5;
	}

	private static int[] colorCell(int i) {
		int s = Math.min(24, (cw - 24) / COLORS.length), x0 = cx + (cw - s * COLORS.length) / 2 + 3;
		return new int[]{x0 + i * s, colorY(), s - 7, s - 7};
	}

	static int[] adminBox(int i) {
		int w = Math.min(130, (cw - 116) / 2);
		return new int[]{cx + 12 + i * (w + 6), y0() + 26, w, 20};
	}

	static int[] adminButton() {
		int[] b = adminBox(1);
		return new int[]{b[0] + b[2] + 6, b[1], 84, 20};
	}

	private static int perRow() {
		return Math.max(1, cw / 170);
	}

	private static int rows() {
		return Math.max(0, (bottom - y0() - 66) / 38);
	}

	private static int[] row(int i) {
		int w = (cw - (perRow() - 1) * 6) / perRow();
		return new int[]{cx + i % perRow() * (w + 6), y0() + 66 + (i / perRow() - scroll) * 38, w, 34};
	}

	static void wheel(double dy) {
		if (view == WISHES) {
			scroll = Math.max(0, Math.min(Math.max(0, Creators.wishes().size() - wishRows()), scroll - (int) Math.signum(dy)));
		} else if (view == TEAM) {
			scroll = Math.max(0, Math.min(Math.max(0, (Creators.all().size() + perRow() - 1) / perRow() - rows()), scroll - (int) Math.signum(dy)));
		}
	}

	// ---- Bild ----

	static void render(GuiGraphicsExtractor g, Font font, int mx, int my) {
		String[] t = tabs();
		if (t.length > 1) {
			Ui.segmented(g, font, cx, top, Ui.segmentedWidth(font, t), 20, t, at(), mx, my);
		}
		Creators.Creator own = Creators.own, wear = own != null ? own : Creators.fan;
		int icon = wear == null ? -1 : wear.icon(), rgb = wear == null ? 0xFFFFFF : wear.rgb();
		if (view == ICON && own != null) {
			int[] h = mine(g, font, mx, my, own);
			if (h != null) {
				icon = h[0];
				rgb = h[1];
			}
		} else if (view == USE) {
			use(g, font, mx, my, own);
		} else if (view == WISH) {
			wish(g, font, mx, my);
		} else if (view == WISHES) {
			wishes(g, font, mx, my);
		} else {
			int h = team(g, font, mx, my);
			if (h >= 0) {
				icon = Creators.all().get(h).icon();
				rgb = Creators.all().get(h).rgb();
			}
		}
		stage(g, font, icon, rgb);
	}

	/** Eigenes Symbol: Code gross, Symbole, Farben. Ergebnis: {Symbol, Farbe} unter der Maus. */
	private static int[] mine(GuiGraphicsExtractor g, Font font, int mx, int my, Creators.Creator own) {
		int[] hover = null;
		if (headH() > 0) {
			int y = y0();
			Ui.iosTile(g, cx, y, cw, headH(), 14, 0f, 0.1f);
			Ui.textScaled(g, font, "YOUR CODE", Ui.REG, cx + 14, y + 9, Ui.DIM, 0.75f);
			Ui.textScaled(g, font, own.code(), Ui.BOLD, cx + 14, y + 20, Ui.TEXT, 1.7f);
			int[] c = copy(font, own);
			boolean h = Ui.in(mx, my, c[0], c[1], c[2], c[3]), done = System.currentTimeMillis() - copied < 1500;
			Ui.fill(g, c[0], c[1], c[2], c[3], 8, h ? Ui.TILE_HOVER : Ui.FIELD);
			Ui.center(g, font, done ? "Copied" : "Copy", c[0] + c[2] / 2, c[1] + 4, Ui.TEXT);
			String n = String.valueOf(own.fans());
			float w = Ui.width(font, n, Ui.BOLD) * 1.7f;
			Ui.textScaled(g, font, n, Ui.BOLD, cx + cw - 16 - w, y + 9, Ui.TEXT, 1.7f);
			String s = own.fans() == 1 ? "supporter" : "supporters";
			Ui.textScaled(g, font, s, Ui.REG, cx + cw - 16 - Ui.width(font, s) * 0.8f, y + 29, Ui.DIM, 0.8f);
		}
		int gy = gridY(), size = Math.min(18, cell() - 8);
		Ui.iosTile(g, cx, gy, cw, colorY() + 24 - gy, 14, 0f, 0f);
		int[] all = icons();
		for (int n = 0; n < all.length; n++) {
			int[] r = iconCell(n);
			int i = all[n];
			boolean h = Ui.in(mx, my, r[0], r[1], r[2], r[3]), on = i == own.icon();
			int c = on ? own.rgb() : natural(i);
			Ui.fill(g, r[0], r[1], r[2], r[3], 9, on ? 0x40000000 | c : h ? Ui.TILE_HOVER : Ui.FIELD);
			if (on) {
				Ui.ring(g, r[0], r[1], r[2], r[3], 9, 0xFF000000 | c);
			}
			float big = h ? size + 3 : size;
			big(g, font, i, c, r[0] + r[2] / 2f, r[1] + (r[3] - big) / 2f, big);
			if (h) {
				hover = new int[]{i, c};
			}
		}
		for (int i = 0; i < COLORS.length; i++) {
			int[] r = colorCell(i);
			boolean on = COLORS[i] == own.rgb(), h = Ui.in(mx, my, r[0] - 3, r[1] - 3, r[2] + 6, r[3] + 6);
			Ui.fill(g, r[0], r[1], r[2], r[3], r[2] / 2, 0xFF000000 | COLORS[i]);
			if (on || h) {
				Ui.ring(g, r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, r[2] / 2 + 2, on ? Ui.TEXT : Ui.MUTE);
			}
			if (h) {
				hover = new int[]{own.icon(), COLORS[i]};
			}
		}
		return hover;
	}

	private static long copied;

	private static int[] copy(Font font, Creators.Creator own) {
		return new int[]{cx + 24 + (int) (Ui.width(font, own.code(), Ui.BOLD) * 1.7f), y0() + 20, 48, 16};
	}

	private static void use(GuiGraphicsExtractor g, Font font, int mx, int my, Creators.Creator own) {
		Creators.Creator fan = Creators.fan;
		int y = y0(), w = cw - 28;
		Ui.iosTile(g, cx, y, cw, 72, 14, 0f, 0.1f);
		Ui.textScaled(g, font, "Support your favourite creator", Ui.BOLD, cx + 14, y + 11, Ui.TEXT, 1.15f);
		Ui.textScaled(g, font, Ui.fit(font, "Their icon appears next to your name. It is free.", (int) (w / 0.85f)), Ui.REG, cx + 14, y + 25, Ui.DIM, 0.85f);
		y += 80;
		if (fan != null) {
			Ui.iosTile(g, cx, y, cw, 44, 14, 0f, 0f);
			Ui.fill(g, cx + 10, y + 8, 28, 28, 9, 0x40000000 | fan.rgb());
			big(g, font, fan.icon(), fan.rgb(), cx + 24, y + 13, 18);
			Ui.text(g, font, Ui.fit(font, fan.name(), cw - 90), Ui.BOLD, cx + 48, y + 12, Ui.TEXT);
			Ui.textScaled(g, font, Ui.fit(font, "You use the code " + fan.code(), (int) ((cw - 90) / 0.85f)), Ui.REG, cx + 48, y + 25, Ui.MUTE, 0.85f);
			int[] x = remove();
			Ui.icon(g, "close", x[0] + 5, x[1] + 5, 8, Ui.in(mx, my, x[0], x[1], x[2], x[3]) ? Ui.RED : Ui.MUTE);
			y += 52;
		}
		if (own == null && y + 10 < bottom) {
			Ui.textScaled(g, font, Ui.fit(font, "You make videos or streams? Ask the JenoXx team for your own code and icon.", (int) (cw / 0.85f)), Ui.REG, cx + 2, y + 2, Ui.MUTE, 0.85f);
		} else if (own != null && y + 10 < bottom) {
			Ui.textScaled(g, font, Ui.fit(font, "You are a creator, so your own icon is always shown.", (int) (cw / 0.85f)), Ui.REG, cx + 2, y + 2, Ui.MUTE, 0.85f);
		}
	}

	/** Creator: Wunsch schreiben, Farbe dazu, darunter wie es steht. */
	private static void wish(GuiGraphicsExtractor g, Font font, int mx, int my) {
		int y = y0(), w = cw - 28;
		Ui.iosTile(g, cx, y, cw, 128, 14, 0f, 0.1f);
		Ui.textScaled(g, font, "Wish for your own icon", Ui.BOLD, cx + 14, y + 11, Ui.TEXT, 1.15f);
		Ui.textScaled(g, font, Ui.fit(font, "Describe it and the JenoXx team draws it, only for you.", (int) (w / 0.85f)), Ui.REG, cx + 14, y + 27, Ui.DIM, 0.85f);
		Ui.textScaled(g, font, "Main color", Ui.REG, cx + 14, y + 80, Ui.DIM, 0.85f);
		String n = wish.length() + " / 160";
		Ui.textScaled(g, font, n, Ui.REG, cx + cw - 14 - Ui.width(font, n) * 0.75f, y + 69, Ui.DIM, 0.75f);
		for (int i = 0; i < COLORS.length; i++) {
			int[] r = wishDot(i);
			boolean on = COLORS[i] == wishColor(), h = Ui.in(mx, my, r[0] - 3, r[1] - 3, r[2] + 6, r[3] + 6);
			Ui.fill(g, r[0], r[1], r[2], r[3], r[2] / 2, 0xFF000000 | COLORS[i]);
			if (on || h) {
				Ui.ring(g, r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, r[2] / 2 + 2, on ? Ui.TEXT : Ui.MUTE);
			}
		}
		Creators.Wish s = Creators.wish;
		if (s == null) {
			return;
		}
		y += 136;
		String t = switch (s.state()) {
			case "work" -> "The team is drawing your icon";
			case "done" -> "Your icon is ready! Pick it under My icon.";
			case "no" -> "This icon is not possible. Send another wish.";
			default -> "Your wish is with the team";
		};
		int dot = s.state().equals("done") ? 0xFF3DDC84 : s.state().equals("no") ? Ui.RED : s.state().equals("work") ? 0xFFFFC53D : 0xFF5C9DFF;
		List<net.minecraft.util.FormattedCharSequence> l = lines(font, s.text(), cw - 48);
		Ui.iosTile(g, cx, y, cw, 28 + l.size() * 10, 14, 0f, 0f);
		Ui.fill(g, cx + 14, y + 11, 6, 6, 3, dot);
		Ui.text(g, font, Ui.fit(font, t, cw - 60), Ui.BOLD, cx + 26, y + 10, Ui.TEXT);
		text(g, font, l, cx + 26, y + 23);
		if (s.state().equals("open")) {
			int[] x = wishBack();
			Ui.icon(g, "close", x[0] + 5, x[1] + 5, 8, Ui.in(mx, my, x[0], x[1], x[2], x[3]) ? Ui.RED : Ui.MUTE);
		}
	}

	private static int[] wishBack() {
		return new int[]{cx + cw - 26, y0() + 141, 18, 18};
	}

	/** Hoechstens drei Zeilen. */
	private static List<net.minecraft.util.FormattedCharSequence> lines(Font font, String s, int w) {
		var l = font.split(Ui.c(s, Ui.REG), (int) (w / 0.85f));
		return l.size() > 3 ? l.subList(0, 3) : l;
	}

	private static void text(GuiGraphicsExtractor g, Font font, List<net.minecraft.util.FormattedCharSequence> l, int x, int y) {
		Gfx.push(g);
		Gfx.translate(g, x, y);
		Gfx.scale(g, 0.85f);
		for (int i = 0; i < l.size(); i++) {
			Txt.drawString(g, font, l.get(i), 0, i * 12, Ui.DIM, false);
		}
		Gfx.pop(g);
	}

	private static int[] wishRow(int i) {
		return new int[]{cx, y0() + (i - scroll) * 62, cw, 56};
	}

	private static int wishRows() {
		return Math.max(1, (bottom - y0() + 6) / 62);
	}

	/** Knoepfe eines Wunschs: 0 = kopieren, 1 = in Arbeit, 2 = geht nicht. */
	private static int[] wishAct(int i, int k) {
		int[] r = wishRow(i);
		return k == 2 ? new int[]{r[0] + r[2] - 26, r[1] + 7, 18, 18} : new int[]{r[0] + r[2] - (k == 0 ? 82 : 156), r[1] + 7, k == 0 ? 52 : 70, 18};
	}

	/** Besitzer: was sich die Creator wuenschen. */
	private static void wishes(GuiGraphicsExtractor g, Font font, int mx, int my) {
		List<Creators.Wish> all = Creators.wishes();
		if (all.isEmpty()) {
			Ui.iosTile(g, cx, y0(), cw, 44, 14, 0f, 0f);
			Ui.center(g, font, "No wishes yet", cx + cw / 2, y0() + 18, Ui.DIM);
			return;
		}
		for (int i = scroll; i < Math.min(all.size(), scroll + wishRows()); i++) {
			Creators.Wish s = all.get(i);
			int[] r = wishRow(i), c = wishAct(i, 0), w = wishAct(i, 1), x = wishAct(i, 2);
			boolean work = s.state().equals("work");
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 14, 0f, 0f);
			Ui.fill(g, r[0] + 12, r[1] + 11, 9, 9, 4, 0xFF000000 | s.rgb());
			Ui.text(g, font, Ui.fit(font, s.name(), w[0] - r[0] - 34), Ui.BOLD, r[0] + 27, r[1] + 12, Ui.TEXT);
			Ui.fill(g, w[0], w[1], w[2], w[3], 9, work ? Ui.BLUE : Ui.in(mx, my, w[0], w[1], w[2], w[3]) ? Ui.TILE_HOVER : Ui.FIELD);
			Ui.center(g, font, "Drawing", w[0] + w[2] / 2, w[1] + 5, work ? Ui.ON_ACCENT : Ui.TEXT);
			Ui.fill(g, c[0], c[1], c[2], c[3], 9, Ui.in(mx, my, c[0], c[1], c[2], c[3]) ? Ui.TILE_HOVER : Ui.FIELD);
			Ui.center(g, font, copiedWish.equals(s.name()) && System.currentTimeMillis() - copied < 1500 ? "Copied" : "Copy", c[0] + c[2] / 2, c[1] + 5, Ui.TEXT);
			Ui.icon(g, "close", x[0] + 5, x[1] + 5, 8, Ui.in(mx, my, x[0], x[1], x[2], x[3]) ? Ui.RED : Ui.MUTE);
			var l = lines(font, s.text(), cw - 30);
			text(g, font, l.size() > 2 ? l.subList(0, 2) : l, r[0] + 13, r[1] + 31);
		}
	}

	private static boolean wishClick(double mx, double my) {
		List<Creators.Wish> all = Creators.wishes();
		for (int i = scroll; i < Math.min(all.size(), scroll + wishRows()); i++) {
			Creators.Wish s = all.get(i);
			for (int k = 0; k < 3; k++) {
				int[] r = wishAct(i, k);
				if (!Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					continue;
				}
				if (k == 0) {
					Minecraft.getInstance().keyboardHandler.setClipboard(String.format("Creator icon for %s, color #%06X: %s", s.name(), s.rgb(), s.text()));
					copied = System.currentTimeMillis();
					copiedWish = s.name();
				} else {
					Plus.admin("WISH", s.name(), k == 2 ? "no" : s.state().equals("work") ? "open" : "work");
				}
				return true;
			}
		}
		return false;
	}

	private static int team(GuiGraphicsExtractor g, Font font, int mx, int my) {
		int y = y0(), hover = -1;
		List<Creators.Creator> all = Creators.all();
		Ui.iosTile(g, cx, y, cw, 58, 14, 0f, 0.1f);
		Ui.text(g, font, all.size() == 1 ? "1 creator" : all.size() + " creators", Ui.BOLD, cx + 12, y + 10, Ui.TEXT);
		for (int i = scroll * perRow(); i < Math.min(all.size(), (scroll + rows()) * perRow()); i++) {
			Creators.Creator c = all.get(i);
			int[] r = row(i);
			boolean h = Ui.in(mx, my, r[0], r[1], r[2], r[3]), x = h && mx >= r[0] + r[2] - 24;
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 12, h ? 1f : 0f, 0f);
			Ui.fill(g, r[0] + 6, r[1] + 5, 24, 24, 8, 0x40000000 | c.rgb());
			big(g, font, c.icon(), c.rgb(), r[0] + 18, r[1] + 8, 18);
			Ui.text(g, font, Ui.fit(font, c.name(), r[2] - 62), Ui.BOLD, r[0] + 37, r[1] + 7, Ui.TEXT);
			Ui.textScaled(g, font, Ui.fit(font, c.code() + "  ·  " + c.fans() + (c.fans() == 1 ? " supporter" : " supporters"), (int) ((r[2] - 62) / 0.8f)), Ui.REG, r[0] + 37, r[1] + 20, Ui.MUTE, 0.8f);
			Ui.icon(g, "close", r[0] + r[2] - 17, r[1] + 13, 8, x ? Ui.RED : Ui.MUTE);
			if (h) {
				hover = i;
			}
		}
		return hover;
	}

	/** Rechts: die eigene Figur mit Name und Symbol, dahinter ein Schein in der Farbe. */
	private static void stage(GuiGraphicsExtractor g, Font font, int icon, int rgb) {
		Minecraft mc = Minecraft.getInstance();
		int x = cx + cw + 10, h = bottom - top - 2, mid = x + side / 2;
		long now = System.currentTimeMillis();
		if (icon != shown) {
			shown = icon;
			shownAt = now;
		}
		Ui.iosTile(g, x, top, side, h, 14, 0f, 0f);
		String me = mc.getUser().getName();
		int scale = Math.max(20, Math.min(70, Math.min((h - 74) * 100 / 210, (side - 24) * 100 / 130))), feet = top + (h + scale * 2 + 12) / 2, head = feet - scale * 2;
		if (icon >= 0) {
			for (int i = 5; i > 0; i--) {
				int r = scale * (3 + i * 2) / 12;
				Ui.fill(g, mid - r, feet - scale - r, 2 * r, 2 * r, r, 0x0C000000 | rgb & 0xFFFFFF);
			}
		}
		if (mc.player != null) {
			Gfx.figure(g, x + 4, head - scale / 5, x + side - 4, feet + scale * 28 / 100, scale, (float) Math.sin(now / 1500.0) * 26, mc.player);
		} else {
			var face = Heads.get(me);
			int s = scale;
			if (face != null) {
				Gfx.blit(g, face, mid - s / 2, feet - scale - s / 2, s, s);
			}
		}
		Component text = Component.empty().append(NameStyle.icon(Plus.role(), Plus.active()));
		text = (icon < 0 ? Component.empty().append(text) : Component.empty().append(text).append(Creators.gap()).append(Creators.glyph(icon, rgb)).append(Creators.gap()).append(Creators.gap())).append(Component.literal(icon < 0 ? " " + me : me));
		float pop = 1 + 0.12f * Math.max(0, 1 - (now - shownAt) / 220f);
		float k = Math.min(1.6f, (side - 26f) / font.width(text)) * pop;
		Gfx.push(g);
		Gfx.raise(g);
		Gfx.translate(g, mid - font.width(text) * k / 2, Math.max(top + 14, head - 15 * k));
		Gfx.scale(g, k);
		Ui.fill(g, -5, -4, font.width(text) + 10, 16, 6, 0xA0000000);
		Txt.drawString(g, font, text, 0, 0, 0xFFFFFFFF, false);
		Gfx.pop(g);
		String s = icon >= NAMES.length ? "Made for " + me : icon >= 0 ? NAMES[icon] : "No icon yet";
		Ui.textScaled(g, font, s, Ui.REG, mid - Ui.width(font, s) * 0.85f / 2, top + h - 15, Ui.DIM, 0.85f);
	}

	private static int[] remove() {
		return new int[]{cx + cw - 28, y0() + 93, 18, 18};
	}

	private static void big(GuiGraphicsExtractor g, Font font, int icon, int rgb, float mid, float y, float size) {
		Component c = Creators.glyph(icon, rgb);
		float k = size / 9f;
		Gfx.push(g);
		Gfx.translate(g, mid - size / 2, y);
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
			player = "";
			newCode = "";
		}
	}

	static boolean click(Font font, double mx, double my) {
		String[] t = tabs();
		int seg = t.length < 2 ? -1 : Ui.segmentAt(font, cx, top, Ui.segmentedWidth(font, t), 20, t, mx, my);
		if (seg >= 0) {
			view = ids()[seg];
			scroll = 0;
			if (view == WISH && wish.isEmpty() && Creators.wish != null && !Creators.wish.state().equals("done")) {
				wish = Creators.wish.text();
			}
			return true;
		}
		Creators.Creator own = Creators.own;
		if (view == USE) {
			int[] x = remove();
			if (Creators.fan != null && Ui.in(mx, my, x[0], x[1], x[2], x[3])) {
				FriendClient.send("CODE", "-");
				return true;
			}
		} else if (view == ICON && own != null) {
			int[] c = copy(font, own);
			if (headH() > 0 && Ui.in(mx, my, c[0], c[1], c[2], c[3])) {
				Minecraft.getInstance().keyboardHandler.setClipboard(own.code());
				copied = System.currentTimeMillis();
				return true;
			}
			int[] all = icons();
			for (int i = 0; i < all.length; i++) {
				int[] r = iconCell(i);
				if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					FriendClient.send("CICON", String.valueOf(all[i]), String.valueOf(natural(all[i])));
					return true;
				}
			}
			for (int i = 0; i < COLORS.length; i++) {
				int[] r = colorCell(i);
				if (Ui.in(mx, my, r[0] - 3, r[1] - 3, r[2] + 6, r[3] + 6)) {
					FriendClient.send("CICON", String.valueOf(own.icon()), String.valueOf(COLORS[i]));
					return true;
				}
			}
		} else if (view == WISH && own != null) {
			int[] x = wishBack();
			if (Creators.wish != null && Creators.wish.state().equals("open") && Ui.in(mx, my, x[0], x[1], x[2], x[3])) {
				FriendClient.send("CWISH", "-");
				wish = "";
				return true;
			}
			for (int i = 0; i < COLORS.length; i++) {
				int[] r = wishDot(i);
				if (!wishLocked() && Ui.in(mx, my, r[0] - 3, r[1] - 3, r[2] + 6, r[3] + 6)) {
					wishRgb = COLORS[i];
					return true;
				}
			}
		} else if (view == WISHES && Plus.owner()) {
			return wishClick(mx, my);
		} else if (view == TEAM && Plus.owner()) {
			List<Creators.Creator> all = Creators.all();
			for (int i = scroll * perRow(); i < Math.min(all.size(), (scroll + rows()) * perRow()); i++) {
				int[] r = row(i);
				if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					if (mx >= r[0] + r[2] - 24) {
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
