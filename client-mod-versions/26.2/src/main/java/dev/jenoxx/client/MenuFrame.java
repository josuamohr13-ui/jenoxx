package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gemeinsamer Rahmen des JenoXx-Menues: links schwebt eine schmale Glas-Leiste mit Symbolen und kleinen Namen,
 * darunter das Konto als eigene Kapsel (Klick = Konto wechseln), rechts das grosse Fenster mit dem Inhalt.
 * Die Mod-Seite hat oben Reiter (Mods, Waypoints, To-Do, Profiles) und darunter die Kategorien.
 */
public final class MenuFrame {
	public static final int NAV_MODS = 1;
	public static final int NAV_WAYPOINTS = 2;
	public static final int NAV_HUD = 3;
	public static final int NAV_TODO = 4;
	public static final int NAV_FRIENDS = 5;
	public static final int NAV_SETTINGS = 6;
	public static final int NAV_DESIGN = 7;
	public static final int NAV_CLOSE = 8;
	public static final int NAV_COSMETICS = 9;
	public static final int NAV_STORY = 10;
	public static final int NAV_EMOTES = 11;
	public static final int NAV_PLUS = 12;
	public static final int NAV_ACCOUNT = 13;
	public static final int NAV_PROFILES = 14;
	public static final int NAV_CATEGORY = 100;

	/** Radius des grossen Fensters. */
	public static final int RADIUS = 26;
	private static final int SIDE_WIDE = 62;
	private static final int SIDE_SMALL = 38;
	private static final int SIDE_GAP = 10;
	private static final int CHIP_H = 17;
	private static final String[] CAT_NAMES = {"All", "HUD", "Camera", "Visual", "Gameplay", "Chat", "Performance", "Enabled", "Favorites"};
	private static final String[] NAV_NAMES = {"Mods", "Cosmetics", "Emotes", "Friends", "MCStory", "JenoXx+", "Edit HUD", "Design", "Settings"};
	private static final String[] NAV_ICONS = {"grid", "shirt", "emote", "friends", "camera", "star", "layout", "palette", "gear"};
	private static final int[] NAV_IDS = {NAV_MODS, NAV_COSMETICS, NAV_EMOTES, NAV_FRIENDS, NAV_STORY, NAV_PLUS, NAV_HUD, NAV_DESIGN, NAV_SETTINGS};
	/** Vor diesem Eintrag ist eine kleine Luecke mit Strich. */
	private static final int NAV_GROUP = 6;
	/** Reiter der Mod-Seite. */
	private static final String[] PAGE_NAMES = {"Mods", "Waypoints", "To-Do", "Profiles"};
	private static final int[] PAGE_IDS = {NAV_MODS, NAV_WAYPOINTS, NAV_TODO, NAV_PROFILES};
	private static final int PAGE_H = 22;

	/** Fenster mit dem Inhalt (rechts). */
	public int px, py, pw, ph;
	/** Leiste (links). */
	public int sx, sw;
	/** Inhaltsflaeche im Fenster. */
	public int cx, cy, cw, ch;
	/** Kategorien zeigen (nur auf der Mod-Seite). */
	public boolean categories;
	/** Reiter oben zeigen (Mods, Waypoints, To-Do). */
	public boolean pages;
	/** Hoehe, die die Kategorien unter den Reitern brauchen. */
	public static final int CHIPS_H = CHIP_H + 8;
	private boolean compact;
	private int screenW;

	// ---- Animation (gemeinsam fuer alle Seiten, damit die Auswahl beim Seitenwechsel weitergleitet) ----
	private static float navAnim = -1;
	private static float chipAnimX = -1, chipAnimW, pageAnimX = -1, pageAnimW;
	private static final float[] NAV_HOVER = new float[NAV_IDS.length];
	private static float accHover;
	private static long lastDraw, openedAt;
	private static float dt;

	/**
	 * Skalierung fuer das Menue: wirkt immer wie GUI-Groesse 2, damit es bei grosser GUI-Groesse nicht den
	 * ganzen Bildschirm fuellt und die Namen ausgeschrieben Platz haben.
	 */
	public static float scale() {
		double gs = Minecraft.getInstance().getWindow().getGuiScale();
		double target = switch (Settings.CL_SIZE.get()) {
			case 0 -> 1.7;
			case 2 -> 2.4;
			default -> 2.0;
		};
		return (float) Math.min(1.0, target / Math.max(1.0, gs));
	}

	public static MenuFrame layout(int width, int height) {
		Look.update();
		MenuFrame f = new MenuFrame();
		int total = Math.min(Mth.clamp((int) (width * 0.8), 480, 760), width - 12);
		f.ph = Math.min(Mth.clamp((int) (height * 0.84), 280, 440), height - 12);
		f.screenW = width;
		f.compact = total < 540;
		f.sw = f.compact ? SIDE_SMALL : SIDE_WIDE;
		f.sx = (width - total) / 2;
		f.px = f.sx + f.sw + SIDE_GAP;
		f.pw = total - f.sw - SIDE_GAP;
		f.py = (height - f.ph) / 2;
		f.cx = f.px + 20;
		f.cy = f.py + 18;
		f.cw = f.pw - 40;
		f.ch = f.ph - 32;
		return f;
	}

	/** Weiche Annaeherung, gleich schnell bei jeder Bildrate. */
	static float approach(float v, float target, float speed) {
		float n = v + (target - v) * (1 - (float) Math.exp(-dt * speed));
		return Math.abs(target - n) < 0.002f ? target : n;
	}

	/** Die drei Glas-Flaechen. Beim Oeffnen wachsen sie kurz aus der Mitte heraus. */
	public void drawPanel(GuiGraphicsExtractor g) {
		Look.update();
		long now = System.nanoTime();
		if (now - lastDraw > 250_000_000L) {
			openedAt = now; // Menue war zu
			navAnim = -1;
			chipAnimX = -1;
			pageAnimX = -1;
		}
		dt = Math.min(0.1f, (now - lastDraw) / 1e9f);
		lastDraw = now;
		float t = Math.min(1f, (now - openedAt) / 2.2e8f);
		if (t < 1 && Settings.TH_ANIM.bool()) {
			float e = 1 - (1 - t) * (1 - t) * (1 - t);
			float k = 0.94f + 0.06f * e;
			float mx = sx + (px + pw - sx) / 2f, my = py + ph / 2f;
			Gfx.translate(g, mx * (1 - k), my * (1 - k) + (1 - e) * 6);
			Gfx.scale(g, k);
		}
		Ui.iosGlass(g, sx, py, sw, railH(), Math.min(22, sw / 2));
		Ui.iosGlass(g, sx, accY(), sw, accH(), Math.min(18, accH() / 2));
		Ui.iosGlass(g, px, py, pw, ph, RADIUS);
	}

	// ---- Leiste ----

	private int accH() {
		return compact || ph < 330 ? 32 : 46;
	}

	private int accY() {
		return py + ph - accH();
	}

	private int railH() {
		return ph - accH() - 8;
	}

	private int brandH() {
		return railH() < 300 ? 34 : 42;
	}

	private int rowH() {
		return Mth.clamp((railH() - brandH() - 16) / NAV_IDS.length, 15, 37);
	}

	/** Namen unter den Symbolen nur, wenn genug Platz ist (sonst Hinweis beim Drueberfahren). */
	private boolean labels() {
		return !compact && rowH() >= 27;
	}

	private int navY(int i) {
		return py + brandH() + i * rowH() + (i >= NAV_GROUP ? 8 : 0);
	}

	private static int indexOf(int page) {
		if (page == NAV_WAYPOINTS || page == NAV_TODO) {
			page = NAV_MODS;
		}
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (NAV_IDS[i] == page) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * Zeichnet die Leiste, das Konto (und auf der Mod-Seite Reiter und Kategorien).
	 * @param page     aktive Seite (NAV_*)
	 * @param category aktive Kategorie oder -1
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		ModIcons.draw(g, "logo", sx + (sw - 22) / 2, py + (brandH() - 22) / 2 + 2, 22, Ui.TEXT);

		// Auswahl: gleitet zur aktiven Seite
		int rh = rowH();
		boolean labels = labels();
		int nw = labels ? sw - 14 : Math.min(sw - 10, rh + 8), nx = sx + (sw - nw) / 2;
		int sh = rh - 2;
		int sel = indexOf(page);
		if (sel >= 0) {
			float target = navY(sel);
			navAnim = navAnim < 0 || !Settings.TH_ANIM.bool() ? target : approach(navAnim, target, 20);
			Ui.gem(g, nx, Math.round(navAnim) + 1, nw, sh, Math.min(13, sh / 2), Ui.BLUE);
		}
		int gy = navY(NAV_GROUP) - 5;
		g.fill(sx + 16, gy, sx + sw - 16, gy + 1, Ui.LINE);
		String tip = null;
		int tipY = 0;
		for (int i = 0; i < NAV_IDS.length; i++) {
			int y = navY(i);
			boolean hov = Ui.in(mx, my, sx, y, sw, rh);
			NAV_HOVER[i] = approach(NAV_HOVER[i], hov && i != sel ? 1 : 0, 18);
			if (NAV_HOVER[i] > 0.01f) {
				Ui.fill(g, nx, y + 1, nw, sh, Math.min(13, sh / 2), Ui.fade(Ui.TILE_HOVER, NAV_HOVER[i]));
			}
			int col = i == sel ? Ui.ON_ACCENT : Ui.lerp(Ui.DIM, Ui.TEXT, NAV_HOVER[i]) | 0xFF000000;
			int is = labels ? 13 : 11;
			int iy = labels ? y + (rh - 24) / 2 : y + (rh - is) / 2;
			Ui.icon(g, NAV_ICONS[i], sx + (sw - is) / 2, iy, is, NAV_IDS[i] == NAV_PLUS && i != sel ? Ui.pick(0xFFFFC24D, 0xFFB47A00) : col);
			if (labels) {
				float s = 0.68f;
				Ui.textScaled(g, font, NAV_NAMES[i], Ui.REG, sx + (sw - Ui.width(font, NAV_NAMES[i]) * s) / 2f, iy + 17, col, s);
			} else if (hov) {
				tip = NAV_NAMES[i];
				tipY = y + rh / 2;
			}
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(11, Ui.width(font, n) + 6);
				int bx = sx + sw / 2 + 3;
				Ui.fill(g, bx, iy - 4, bw, 11, 5, Ui.RED);
				Ui.center(g, font, n, bx + bw / 2, iy - 2, 0xFFFFFFFF);
			}
		}

		// Konto
		boolean ah = Ui.in(mx, my, sx, accY(), sw, accH());
		accHover = approach(accHover, ah ? 1 : 0, 18);
		account(g, font);
		if (ah) {
			tip = "Switch account";
			tipY = accY() + accH() / 2;
		}
		if (closeFits()) {
			boolean ch2 = Ui.in(mx, my, closeX(), py, 22, 22);
			Ui.iosGlass(g, closeX(), py, 22, 22, 11);
			Ui.icon(g, "close", closeX() + 7, py + 7, 8, ch2 ? Ui.TEXT : Ui.DIM);
		}
		if (tip != null) {
			int w = Ui.width(font, tip) + 16;
			Ui.box(g, sx - w - 6, tipY - 9, w, 18, 9, Ui.PANEL | 0xFF000000, Ui.LINE);
			Ui.text(g, font, tip, sx - w + 2, tipY - 4, Ui.TEXT);
		}

		if (pages) {
			drawPages(g, font, page, mx, my);
		}
		if (categories) {
			drawCategories(g, font, category, mx, my);
		}
		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, px + 18, py + ph - 11, Ui.RED, 0.75f);
		}
	}

	/** Kopf und Name in der Konto-Kapsel unter der Leiste. */
	private void account(GuiGraphicsExtractor g, Font font) {
		Minecraft mc = Minecraft.getInstance();
		String name = mc.getUser().getName();
		boolean text = accH() > 40;
		int hs = 20, hx = sx + (sw - hs) / 2, hy = text ? accY() + 7 : accY() + (accH() - hs) / 2;
		if (accHover > 0.01f) {
			Ui.fill(g, sx + 3, accY() + 3, sw - 6, accH() - 6, 15, Ui.fade(Ui.TILE_HOVER, accHover));
		}
		if (mc.player == null || !Gfx.face(g, mc.player.getUUID(), hx, hy, hs)) {
			Ui.fill(g, hx, hy, hs, hs, 6, Ui.SURFACE);
			Ui.center(g, font, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT), hx + hs / 2, hy + 6, Ui.TEXT);
		}
		Ui.fill(g, hx + hs - 4, hy + hs - 4, 6, 6, 3, FriendClient.connected() ? Ui.GREEN : Ui.MUTE);
		if (text) {
			float s = Mth.clamp((sw - 8) / (float) Math.max(1, Ui.width(font, name)), 0.55f, 0.72f);
			String n = Ui.fit(font, name, (int) ((sw - 8) / s) + 1);
			Ui.textScaled(g, font, n, Ui.REG, sx + (sw - Ui.width(font, n) * s) / 2f, hy + hs + 5, Ui.argbMix(Ui.DIM, Ui.TEXT, accHover), s);
		}
	}

	/** Runder Schliessen-Knopf rechts neben dem Fenster (nur wenn dort Platz ist). */
	private boolean closeFits() {
		return px + pw + 34 <= screenW;
	}

	private int closeX() {
		return px + pw + 8;
	}

	/** Fruehere Overlay-Ebene (Hinweise); die Leiste zeichnet ihre Hinweise selbst. */
	public void drawOverlay(GuiGraphicsExtractor g, Font font) {
	}

	/** Fusszeile im Fenster: links Text, rechts wie viele Freunde gerade online sind. */
	public void footer(GuiGraphicsExtractor g, Font font, String left, int color) {
		int y = py + ph - 17;
		float s = 0.76f;
		int online = 0;
		for (FriendClient.Friend fr : FriendClient.state().friends) {
			if (fr.online) {
				online++;
			}
		}
		String r = !FriendClient.connected() ? "Offline" : online == 1 ? "1 friend online" : online + " friends online";
		float rw = Ui.width(font, r) * s;
		Ui.textScaled(g, font, r, Ui.REG, cx + cw - rw, y, Ui.MUTE, s);
		Ui.fill(g, Math.round(cx + cw - rw) - 8, y + 1, 4, 4, 2, FriendClient.connected() ? Ui.GREEN : Ui.MUTE);
		Ui.textScaled(g, font, Ui.fit(font, left, (int) ((cw - rw - 24) / s)), Ui.REG, cx, y, color, s);
	}

	// ---- Reiter der Mod-Seite ----

	private int[] pageEdges(Font font) {
		int[] out = new int[PAGE_NAMES.length + 1];
		int pad = cw < 440 ? 14 : 22;
		out[0] = cx + 2;
		for (int i = 0; i < PAGE_NAMES.length; i++) {
			out[i + 1] = out[i] + Ui.width(font, PAGE_NAMES[i], Ui.BOLD) + pad;
		}
		return out;
	}

	/** Rechtes Ende der Reiter. */
	public int pagesEnd(Font font) {
		return pageEdges(font)[PAGE_NAMES.length] + 2;
	}

	private void drawPages(GuiGraphicsExtractor g, Font font, int page, int mx, int my) {
		int[] e = pageEdges(font);
		int n = PAGE_NAMES.length;
		Ui.box(g, cx, cy, e[n] - cx + 2, PAGE_H, PAGE_H / 2, Ui.FIELD, Ui.LINE);
		int sel = page == NAV_WAYPOINTS ? 1 : page == NAV_TODO ? 2 : 0;
		boolean jump = pageAnimX < 0 || !Settings.TH_ANIM.bool();
		pageAnimX = jump ? e[sel] : approach(pageAnimX, e[sel], 20);
		pageAnimW = jump ? e[sel + 1] - e[sel] : approach(pageAnimW, e[sel + 1] - e[sel], 20);
		Ui.gem(g, Math.round(pageAnimX), cy + 2, Math.round(pageAnimW), PAGE_H - 4, (PAGE_H - 4) / 2, Ui.BLUE);
		for (int i = 0; i < n; i++) {
			boolean hov = Ui.in(mx, my, e[i], cy, e[i + 1] - e[i], PAGE_H);
			Ui.text(g, font, PAGE_NAMES[i], Ui.BOLD, e[i] + (e[i + 1] - e[i] - Ui.width(font, PAGE_NAMES[i], Ui.BOLD)) / 2, cy + 7,
					i == sel ? Ui.ON_ACCENT : hov ? Ui.TEXT : Ui.DIM);
		}
	}

	// ---- Kategorien: einzelne kleine Kapseln, die Auswahl gleitet ----

	private int chipY() {
		return cy + PAGE_H + 9;
	}

	private static final int CHIP_GAP = 4;

	private float chipScale(Font font) {
		int sum = 0;
		for (String n : CAT_NAMES) {
			sum += Ui.width(font, n);
		}
		return Mth.clamp((cw - CAT_NAMES.length * (10 + CHIP_GAP)) / (float) Math.max(1, sum), 0.6f, 0.86f);
	}

	/** Linke Kanten der Kapseln (n + 1 Werte, Abstand CHIP_GAP eingerechnet). */
	private int[] chipEdges(Font font) {
		int sum = 0;
		for (String n : CAT_NAMES) {
			sum += Ui.width(font, n);
		}
		float s = chipScale(font);
		float pad = Math.min(18, (cw + CHIP_GAP - sum * s) / CAT_NAMES.length - CHIP_GAP);
		int[] out = new int[CAT_NAMES.length + 1];
		float x = cx;
		for (int i = 0; i < CAT_NAMES.length; i++) {
			out[i] = Math.round(x);
			x += Ui.width(font, CAT_NAMES[i]) * s + pad + CHIP_GAP;
		}
		out[CAT_NAMES.length] = Math.round(x);
		return out;
	}

	private void drawCategories(GuiGraphicsExtractor g, Font font, int category, int mx, int my) {
		int[] e = chipEdges(font);
		float s = chipScale(font);
		int y = chipY();
		int n = CAT_NAMES.length;
		for (int i = 0; i < n; i++) {
			boolean hov = Ui.in(mx, my, e[i], y, e[i + 1] - e[i] - CHIP_GAP, CHIP_H);
			Ui.box(g, e[i], y, e[i + 1] - e[i] - CHIP_GAP, CHIP_H, CHIP_H / 2, hov ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
		}
		if (category >= 0 && category < n) {
			float tx = e[category], tw = e[category + 1] - e[category] - CHIP_GAP;
			boolean jump = chipAnimX < 0 || !Settings.TH_ANIM.bool();
			chipAnimX = jump ? tx : approach(chipAnimX, tx, 20);
			chipAnimW = jump ? tw : approach(chipAnimW, tw, 20);
			Ui.gem(g, Math.round(chipAnimX), y, Math.round(chipAnimW), CHIP_H, CHIP_H / 2, Ui.BLUE);
		}
		for (int i = 0; i < n; i++) {
			boolean hov = Ui.in(mx, my, e[i], y, e[i + 1] - e[i] - CHIP_GAP, CHIP_H);
			float tw = Ui.width(font, CAT_NAMES[i]) * s;
			Ui.textScaled(g, font, CAT_NAMES[i], Ui.REG, e[i] + (e[i + 1] - e[i] - CHIP_GAP - tw) / 2f, y + CHIP_H / 2f - 3.6f * s,
					category == i ? Ui.ON_ACCENT : hov ? Ui.TEXT : Ui.DIM, s);
		}
	}

	/** Was wurde in der Leiste / bei Reitern und Kategorien angeklickt? 0 = nichts, sonst NAV_* bzw. NAV_CATEGORY + Index. */
	public int sidebarHit(double mx, double my) {
		Font font = Minecraft.getInstance().font;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, sx, navY(i), sw, rowH())) {
				return NAV_IDS[i];
			}
		}
		if (Ui.in(mx, my, sx, accY(), sw, accH())) {
			return NAV_ACCOUNT;
		}
		if (closeFits() && Ui.in(mx, my, closeX(), py, 22, 22)) {
			return NAV_CLOSE;
		}
		if (pages) {
			int[] e = pageEdges(font);
			for (int i = 0; i < PAGE_IDS.length; i++) {
				if (Ui.in(mx, my, e[i], cy, e[i + 1] - e[i], PAGE_H)) {
					return PAGE_IDS[i];
				}
			}
		}
		if (categories) {
			int[] e = chipEdges(font);
			for (int i = 0; i < CAT_NAMES.length; i++) {
				if (Ui.in(mx, my, e[i], chipY(), e[i + 1] - e[i] - CHIP_GAP, CHIP_H)) {
					return NAV_CATEGORY + i;
				}
			}
		}
		return 0;
	}

	/** Navigation aus der Seitenleiste (gemeinsam fuer alle Menue-Bildschirme). */
	public static void navigate(int nav, net.minecraft.client.gui.screens.Screen menuParent) {
		Minecraft mc = Minecraft.getInstance();
		click();
		Settings.save();
		if (nav == NAV_CLOSE) {
			if (mc.gui.screen() != null) {
				mc.gui.screen().onClose();
			}
		} else if (nav == NAV_HUD) {
			mc.gui.setScreen(new HudEditorScreen(null));
		} else if (nav == NAV_COSMETICS) {
			mc.gui.setScreen(new CosmeticsScreen(menuParent));
		} else if (nav == NAV_EMOTES) {
			mc.gui.setScreen(new CosmeticsScreen(menuParent, true));
		} else if (nav == NAV_STORY) {
			mc.gui.setScreen(new McStoryScreen(menuParent));
		} else if (nav == NAV_PLUS) {
			mc.gui.setScreen(new PlusScreen(menuParent));
			FriendClient.send("PERKS");
		} else if (nav == NAV_ACCOUNT) {
			mc.gui.setScreen(new AccountsScreen(mc.gui.screen()));
		} else if (nav == NAV_PROFILES) {
			mc.gui.setScreen(new ProfilesScreen(mc.gui.screen()));
		} else if (nav == NAV_FRIENDS) {
			mc.gui.setScreen(new FriendsScreen(menuParent));
		} else if (nav == NAV_SETTINGS) {
			mc.gui.setScreen(new ModSettingsScreen(menuParent instanceof ModMenuScreen m ? m : new ModMenuScreen(null), Settings.CLIENT));
		} else if (nav == NAV_DESIGN) {
			mc.gui.setScreen(new ModSettingsScreen(menuParent instanceof ModMenuScreen m ? m : new ModMenuScreen(null), Settings.DESIGN));
		} else if (nav == NAV_WAYPOINTS) {
			ModMenuScreen.open(null, ModMenuScreen.TAB_WAYPOINTS, -1);
		} else if (nav == NAV_TODO) {
			ModMenuScreen.open(null, ModMenuScreen.TAB_TODO, -1);
		} else if (nav == NAV_MODS) {
			ModMenuScreen.open(null, ModMenuScreen.TAB_MODS, ModIcons.CAT_ALL);
		} else if (nav >= NAV_CATEGORY) {
			ModMenuScreen.open(null, ModMenuScreen.TAB_MODS, nav - NAV_CATEGORY);
		}
	}

	/** Kopf der Inhaltsflaeche: grosser Titel + Untertitel. */
	public void title(GuiGraphicsExtractor g, Font font, String title, String subtitle, int x, int subColor) {
		Ui.textScaled(g, font, title, Ui.BOLD, x, cy, Ui.TEXT, 1.6f);
		if (subtitle != null && !subtitle.isEmpty()) {
			Ui.textScaled(g, font, subtitle, Ui.REG, x, cy + 18, subColor, 0.8f);
		}
	}

	public static void click() {
		if (!Settings.CL_SOUNDS.bool()) {
			return;
		}
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.25F * Settings.CL_VOLUME.get() / 100F));
	}
}
