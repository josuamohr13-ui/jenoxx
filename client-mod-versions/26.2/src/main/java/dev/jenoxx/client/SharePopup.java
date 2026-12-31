package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Oben in der Mitte: jemand will Hotkeys oder ein Pack teilen. Im Spiel mit zwei Tasten (Y / N), in Menues mit der Maus.
 * Wer nicht reagiert, findet es unter Friends -> Share.
 */
public final class SharePopup {
	private static final long SHOW = 22_000, SLIDE = 260;
	private static final int H = 62;
	private static String id = "";
	/** Andere Frage (gemeinsam schauen); null = keine. */
	private record Ask(String from, String title, String text, String yes, Runnable join, Runnable refuse) {}

	private static Ask ask;
	private static long since;
	private static int px, py, pw, yesX, noX, bw;

	private SharePopup() {}

	static void ask(String from, String title, String text, String yes, Runnable join, Runnable refuse) {
		ask = new Ask(from, title, text, yes, join, refuse);
		ring();
	}

	static void show(Share.Offer o) {
		id = o.id();
		ask = null;
		ring();
	}

	private static void ring() {
		since = System.currentTimeMillis();
		Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 1.6F, 0.6F));
	}

	/** Gerade beim Teilen oder auf der Share-Seite, dort steht es schon. */
	private static boolean covered() {
		var s = Minecraft.getInstance().gui.screen();
		return s instanceof PanelScreen || s instanceof FriendsScreen f && f.sharing();
	}

	/** Was gerade gezeigt wird, sonst null. */
	private static Ask open() {
		if (ask != null) {
			return System.currentTimeMillis() - since > SHOW ? null : ask;
		}
		Share.Offer o = offer();
		return o == null ? null : new Ask(o.from(), o.from() + " wants to share", Share.what(o), "Take a look", () -> Share.open(o, null), () -> Share.decline(o));
	}

	private static Share.Offer offer() {
		return covered() || id.isEmpty() || System.currentTimeMillis() - since > SHOW ? null : Share.offer(id);
	}

	/** Tasten Y und N gehoeren so lange dem Fenster und schalten kein Modul um. */
	public static boolean wants(ClientModule m) {
		return m.key != null && open() != null && (m.key.equals(Settings.FR_SHARE_YES.getKey()) || m.key.equals(Settings.FR_SHARE_NO.getKey()));
	}

	public static void yes() {
		Ask o = open();
		if (o != null) {
			id = "";
			ask = null;
			o.join.run();
		}
	}

	public static void no() {
		Ask o = open();
		if (o != null) {
			id = "";
			ask = null;
			o.refuse.run();
		}
	}

	/** Klick in einem Menue; true = verbraucht. */
	public static boolean click(double mx, double my, int button) {
		if (button != 0 || open() == null || !Ui.in(mx, my, px, py, pw, H)) {
			return false;
		}
		if (Ui.in(mx, my, yesX, py + H - 25, bw, 18)) {
			MenuFrame.click();
			yes();
		} else if (Ui.in(mx, my, noX, py + H - 25, bw, 18)) {
			MenuFrame.click();
			no();
		}
		return true;
	}

	public static void render(GuiGraphicsExtractor g) {
		Ask o = open();
		if (o == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		Look.update();
		var font = mc.font;
		long age = System.currentTimeMillis() - since;
		float in = Math.min(1, age / (float) SLIDE), out = Math.max(0, (age - SHOW + SLIDE) / (float) SLIDE);
		in = (1 - (1 - in) * (1 - in) * (1 - in)) * (1 - out);
		String title = o.title, text = o.text;
		pw = Math.min(g.guiWidth() - 12, Math.max(214, Math.max(Ui.width(font, title, Ui.BOLD), Ui.width(font, text)) + 58));
		px = (g.guiWidth() - pw) / 2;
		py = Math.round(-H - 4 + in * (H + 12));
		boolean dark = Look.dark();
		Gfx.push(g);
		Gfx.raise(g);
		Ui.shadow(g, px, py, pw, H, 16);
		Ui.gradient(g, px, py, pw, H, 16, dark ? 0xDC303036 : 0xF2FFFFFF, dark ? 0xE60E0E11 : 0xE8ECECF1);
		Ui.gradient(g, px + 1, py + 1, pw - 2, H - 2, 15, dark ? 0x1EFFFFFF : 0x60FFFFFF, 0x00FFFFFF);
		Ui.edge(g, px, py, pw, H, 16, dark ? 0x80FFFFFF : 0xFFFFFFFF, dark ? 0x26FFFFFF : 0x24000000);
		Identifier head = Heads.get(o.from);
		int hx = px + 12, hy = py + 9;
		if (head != null) {
			Gfx.blit(g, head, hx, hy, 22, 22);
		} else {
			Ui.fill(g, hx, hy, 22, 22, 7, Ui.TILE);
			Ui.icon(g, "friends", hx + 5, hy + 5, 12, Ui.TEXT);
		}
		Ui.text(g, font, Ui.fit(font, title, pw - 54), Ui.BOLD, hx + 32, py + 11, Ui.TEXT);
		Ui.textScaled(g, font, Ui.fit(font, text, (int) ((pw - 54) / 0.85f)), Ui.REG, hx + 32, py + 23, Ui.DIM, 0.85f);
		bw = (pw - 30) / 2;
		yesX = px + 12;
		noX = px + pw - 12 - bw;
		boolean mouse = mc.gui.screen() != null;
		double mx = mouse ? mc.mouseHandler.xpos() * g.guiWidth() / mc.getWindow().getScreenWidth() : -1, my = mouse ? mc.mouseHandler.ypos() * g.guiHeight() / mc.getWindow().getScreenHeight() : -1;
		pill(g, yesX, o.yes, mouse ? null : Settings.FR_SHARE_YES, true, mx, my);
		pill(g, noX, "No thanks", mouse ? null : Settings.FR_SHARE_NO, false, mx, my);
		Gfx.pop(g);
	}

	private static void pill(GuiGraphicsExtractor g, int x, String label, Setting key, boolean main, double mx, double my) {
		var font = Minecraft.getInstance().font;
		int y = py + H - 25;
		boolean hov = Ui.in(mx, my, x, y, bw, 18);
		Ui.fill(g, x, y, bw, 18, 9, main ? hov ? Ui.BLUE_HI : Ui.BLUE : hov ? Ui.TILE_HOVER : Ui.TILE);
		int col = main ? Ui.ON_ACCENT : Ui.TEXT;
		String k = key == null || !key.isKeyBound() ? "" : key.display();
		int kw = k.isEmpty() ? 0 : Math.max(14, Ui.width(font, k, Ui.BOLD) + 8), w = Ui.width(font, label) + (kw > 0 ? kw + 6 : 0), at = x + (bw - w) / 2;
		if (kw > 0) {
			Ui.fill(g, at, y + 3, kw, 12, 4, Look.alpha(col, 0x38));
			Ui.text(g, font, k, Ui.BOLD, at + (kw - Ui.width(font, k, Ui.BOLD)) / 2, y + 5, col);
			at += kw + 6;
		}
		Ui.text(g, font, label, at, y + 5, col);
	}
}
