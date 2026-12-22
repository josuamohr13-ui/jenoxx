package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gemeinsamer Rahmen des JenoXx-Menues: zwei schwebende Glas-Scheiben. Links die Seitenleiste (Marke, Seiten,
 * HUD-Editor, Konto), rechts der Inhalt. Auf der Mod-Seite kommen die Kategorien als Kapsel unter dem Titel dazu.
 * Wird vom Mod-Menue, den Einstellungen, Cosmetics, Emotes, Freunden, Waypoints und To-Do genutzt.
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
	public static final int NAV_CATEGORY = 100;

	/** Radius der beiden Glas-Scheiben. */
	public static final int RADIUS = 20;
	private static final int SIDE_WIDE = 134;
	private static final int SIDE_SMALL = 40;
	private static final int SIDE_GAP = 8;
	private static final int CHIP_H = 18;
	private static final String[] CAT_NAMES = {"All", "HUD", "Camera", "Visual", "Gameplay", "Chat", "Performance", "Enabled", "Favorites"};
	private static final String[] NAV_NAMES = {"Mods", "Waypoints", "To-Do", "Cosmetics", "Emotes", "Friends", "MCStory", "Design", "Settings"};
	private static final String[] NAV_ICONS = {"grid", "pin", "check", "shirt", "emote", "friends", "camera", "palette", "gear"};
	private static final int[] NAV_IDS = {NAV_MODS, NAV_WAYPOINTS, NAV_TODO, NAV_COSMETICS, NAV_EMOTES, NAV_FRIENDS, NAV_STORY, NAV_DESIGN, NAV_SETTINGS};
	/** Vor diesen Eintraegen ist eine kleine Luecke (Gruppen). */
	private static final int[] NAV_GROUPS = {3, 7};

	/** Inhalts-Scheibe (rechts). */
	public int px, py, pw, ph;
	/** Seitenleiste (links), gleiche Hoehe wie die Inhalts-Scheibe. */
	public int sx, sw;
	/** Inhaltsflaeche in der rechten Scheibe. */
	public int cx, cy, cw, ch;
	/** Kategorien zeigen (nur auf der Mod-Seite). */
	public boolean categories;
	/** Hoehe, die die Kategorien unter dem Titel brauchen. */
	public static final int CHIPS_H = CHIP_H + 8;
	private boolean compact;

	// ---- Animation (gemeinsam fuer alle Seiten, damit die Auswahl beim Seitenwechsel weitergleitet) ----
	private static float navAnim = -1;
	private static float chipAnimX = -1, chipAnimW;
	private static final float[] NAV_HOVER = new float[NAV_IDS.length];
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
		int total = Math.min(Mth.clamp((int) (width * 0.82), 480, 760), width - 12);
		f.ph = Math.min(Mth.clamp((int) (height * 0.84), 280, 430), height - 12);
		f.compact = total < 560;
		f.sw = f.compact ? SIDE_SMALL : SIDE_WIDE;
		f.sx = (width - total) / 2;
		f.px = f.sx + f.sw + SIDE_GAP;
		f.pw = total - f.sw - SIDE_GAP;
		f.py = (height - f.ph) / 2;
		f.cx = f.px + 18;
		f.cy = f.py + 16;
		f.cw = f.pw - 36;
		f.ch = f.ph - 28;
		return f;
	}

	/** Weiche Annaeherung, gleich schnell bei jeder Bildrate. */
	static float approach(float v, float target, float speed) {
		float n = v + (target - v) * (1 - (float) Math.exp(-dt * speed));
		return Math.abs(target - n) < 0.002f ? target : n;
	}

	/** Beide Glas-Scheiben. Beim Oeffnen wachsen sie kurz aus der Mitte heraus. */
	public void drawPanel(GuiGraphicsExtractor g) {
		Look.update();
		long now = System.nanoTime();
		if (now - lastDraw > 250_000_000L) {
			openedAt = now; // Menue war zu
			navAnim = -1;
			chipAnimX = -1;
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
		Ui.iosGlass(g, sx, py, sw, ph, RADIUS);
		Ui.iosGlass(g, px, py, pw, ph, RADIUS);
	}

	// ---- Seitenleiste ----

	private int brandH() {
		return 44;
	}

	private int footH() {
		return compact ? 34 : 64;
	}

	private int rowH() {
		return Mth.clamp((ph - brandH() - footH() - 16) / NAV_IDS.length, 15, 25);
	}

	/** Luft zwischen den Gruppen (nur wenn genug Platz ist). */
	private int groupGap() {
		return Math.min(10, Math.max(2, (ph - brandH() - footH() - 6 - rowH() * NAV_IDS.length) / 2));
	}

	private int navY(int i) {
		int y = py + brandH() + i * rowH();
		for (int b : NAV_GROUPS) {
			if (i >= b) {
				y += groupGap();
			}
		}
		return y;
	}

	private int hudY() {
		return py + ph - (compact ? 30 : 60);
	}

	private static int indexOf(int page) {
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (NAV_IDS[i] == page) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * Zeichnet die Seitenleiste (und auf der Mod-Seite die Kategorien).
	 * @param page     aktive Seite (NAV_*)
	 * @param category aktive Kategorie oder -1
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		// Marke
		ModIcons.draw(g, "logo", compact ? sx + (sw - 20) / 2 : sx + 14, py + 13, 20, Ui.TEXT);
		if (!compact) {
			Ui.text(g, font, "JenoXx", Ui.BOLD, sx + 41, py + 14, Ui.TEXT);
			Ui.textScaled(g, font, "Client", Ui.REG, sx + 41, py + 25, Ui.MUTE, 0.8f);
			boolean ch2 = Ui.in(mx, my, closeX(), py + 14, 18, 18);
			Ui.iconButton(g, "close", closeX(), py + 14, 18, ch2, Ui.TILE_HOVER, Ui.DIM);
		}

		// Auswahl: gleitet zur aktiven Seite
		int rh = rowH();
		int ph2 = Math.min(22, rh - 1);
		int nx = sx + 8, nw = sw - 16;
		int sel = indexOf(page);
		if (sel >= 0) {
			float target = navY(sel);
			navAnim = navAnim < 0 || !Settings.TH_ANIM.bool() ? target : approach(navAnim, target, 20);
			int y = Math.round(navAnim) + (rh - ph2) / 2;
			Ui.fill(g, nx, y + 1, nw, ph2, ph2 / 2, 0x26000000);
			Ui.fill(g, nx, y, nw, ph2, ph2 / 2, Ui.BLUE);
		}
		String tip = null;
		int tipY = 0;
		for (int i = 0; i < NAV_IDS.length; i++) {
			int y = navY(i);
			boolean hov = Ui.in(mx, my, nx, y, nw, rh);
			NAV_HOVER[i] = approach(NAV_HOVER[i], hov && i != sel ? 1 : 0, 18);
			if (NAV_HOVER[i] > 0.01f) {
				Ui.fill(g, nx, y + (rh - ph2) / 2, nw, ph2, ph2 / 2, Ui.fade(Ui.TILE_HOVER, NAV_HOVER[i]));
			}
			int col = i == sel ? Ui.ON_ACCENT : Ui.lerp(Ui.DIM, Ui.TEXT, NAV_HOVER[i]) | 0xFF000000;
			int iy = y + (rh - 10) / 2;
			Ui.icon(g, NAV_ICONS[i], compact ? sx + (sw - 10) / 2 : nx + 10 + Math.round(NAV_HOVER[i]), iy, 10, col);
			if (!compact) {
				Ui.text(g, font, NAV_NAMES[i], nx + 27 + Math.round(NAV_HOVER[i]), iy + 1, col);
			} else if (hov) {
				tip = NAV_NAMES[i];
				tipY = y + rh / 2;
			}
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(11, Ui.width(font, n) + 6);
				int bx = compact ? nx + nw - bw + 3 : nx + nw - bw - 7;
				int by = compact ? y : y + (rh - 11) / 2;
				Ui.fill(g, bx, by, bw, 11, 5, Ui.RED);
				Ui.center(g, font, n, bx + bw / 2, by + 2, 0xFFFFFFFF);
			}
		}

		// HUD-Editor + Konto
		int hy = hudY();
		boolean hh = Ui.in(mx, my, nx, hy, nw, 20);
		if (compact) {
			Ui.iconButton(g, "layout", sx + (sw - 20) / 2, hy, 20, hh, Ui.TILE_HOVER, Ui.DIM);
			if (hh) {
				tip = "HUD Editor";
				tipY = hy + 10;
			}
		} else {
			Ui.box(g, nx, hy, nw, 20, 10, hh ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
			Ui.icon(g, "layout", nx + 10, hy + 5, 10, hh ? Ui.TEXT : Ui.DIM);
			Ui.text(g, font, "Edit HUD", nx + 27, hy + 6, hh ? Ui.TEXT : Ui.DIM);
			account(g, font, nx + 3, py + ph - 32, nw - 6);
		}
		if (tip != null) {
			int w = Ui.width(font, tip) + 14;
			Ui.box(g, sx + sw + 3, tipY - 8, w, 16, 8, Ui.PANEL | 0xFF000000, Ui.LINE);
			Ui.text(g, font, tip, sx + sw + 10, tipY - 4, Ui.TEXT);
		}

		if (categories) {
			drawCategories(g, font, category, mx, my);
		}
		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, px + 18, py + ph - 11, Ui.RED, 0.75f);
		}
	}

	/** Kopf, Name und Status des Spielers unten in der Seitenleiste. */
	private static void account(GuiGraphicsExtractor g, Font font, int x, int y, int w) {
		Minecraft mc = Minecraft.getInstance();
		String name = mc.getUser().getName();
		if (mc.player == null || !Gfx.face(g, mc.player.getUUID(), x + 4, y + 2, 18)) {
			Ui.fill(g, x + 4, y + 2, 18, 18, 6, Ui.SURFACE);
			Ui.center(g, font, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT), x + 13, y + 7, Ui.TEXT);
		}
		Ui.text(g, font, Ui.fit(font, name, w - 32), Ui.REG, x + 28, y + 3, Ui.TEXT);
		boolean on = FriendClient.connected();
		Ui.fill(g, x + 28, y + 14, 4, 4, 2, on ? Ui.GREEN : Ui.MUTE);
		Ui.textScaled(g, font, Plus.active() ? "JenoXx+" : on ? "Online" : "Offline", Ui.REG, x + 35, y + 13, Ui.MUTE, 0.75f);
	}

	private int closeX() {
		return sx + sw - 30;
	}

	/** Fruehere Overlay-Ebene (Hinweise); die Seitenleiste zeichnet ihre Hinweise selbst. */
	public void drawOverlay(GuiGraphicsExtractor g, Font font) {
	}

	// ---- Kategorien: eine Kapsel mit gleitender Auswahl ----

	private int chipY() {
		return cy + 32;
	}

	/** Grenzen der Kategorien (n + 1 Werte); wird es eng, schrumpfen Abstand und Schrift. */
	private int[] chipEdges(Font font) {
		int sum = 0;
		for (String n : CAT_NAMES) {
			sum += Ui.width(font, n);
		}
		float s = chipScale(font);
		int avail = cw - 4;
		float pad = Math.min(22, (avail - sum * s) / CAT_NAMES.length);
		int[] out = new int[CAT_NAMES.length + 1];
		float x = cx + 2;
		for (int i = 0; i < CAT_NAMES.length; i++) {
			out[i] = Math.round(x);
			x += Ui.width(font, CAT_NAMES[i]) * s + pad;
		}
		out[CAT_NAMES.length] = Math.round(x);
		return out;
	}

	private float chipScale(Font font) {
		int sum = 0;
		for (String n : CAT_NAMES) {
			sum += Ui.width(font, n);
		}
		return Mth.clamp((cw - 4 - CAT_NAMES.length * 8) / (float) Math.max(1, sum), 0.6f, 1f);
	}

	private void drawCategories(GuiGraphicsExtractor g, Font font, int category, int mx, int my) {
		int[] e = chipEdges(font);
		float s = chipScale(font);
		int y = chipY();
		int n = CAT_NAMES.length;
		Ui.box(g, cx, y, e[n] - cx + 2, CHIP_H, CHIP_H / 2, Ui.FIELD, Ui.LINE);
		if (category >= 0 && category < n) {
			float tx = e[category], tw = e[category + 1] - e[category];
			boolean jump = chipAnimX < 0 || !Settings.TH_ANIM.bool();
			chipAnimX = jump ? tx : approach(chipAnimX, tx, 20);
			chipAnimW = jump ? tw : approach(chipAnimW, tw, 20);
			Ui.fill(g, Math.round(chipAnimX), y + 2, Math.round(chipAnimW), CHIP_H - 4, (CHIP_H - 4) / 2, Ui.BLUE);
		}
		for (int i = 0; i < n; i++) {
			boolean sel = category == i;
			boolean hov = Ui.in(mx, my, e[i], y, e[i + 1] - e[i], CHIP_H);
			float tw = Ui.width(font, CAT_NAMES[i]) * s;
			Ui.textScaled(g, font, CAT_NAMES[i], Ui.REG, e[i] + (e[i + 1] - e[i] - tw) / 2f, y + 5 + (1 - s) * 4,
					sel ? Ui.ON_ACCENT : hov ? Ui.TEXT : Ui.DIM, s);
		}
	}

	/** Was wurde in der Seitenleiste / bei den Kategorien angeklickt? 0 = nichts, sonst NAV_* bzw. NAV_CATEGORY + Index. */
	public int sidebarHit(double mx, double my) {
		int nx = sx + 8, nw = sw - 16;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, nx, navY(i), nw, rowH())) {
				return NAV_IDS[i];
			}
		}
		if (Ui.in(mx, my, nx, hudY(), nw, 20)) {
			return NAV_HUD;
		}
		if (!compact && Ui.in(mx, my, closeX(), py + 14, 18, 18)) {
			return NAV_CLOSE;
		}
		if (categories) {
			int[] e = chipEdges(Minecraft.getInstance().font);
			for (int i = 0; i < CAT_NAMES.length; i++) {
				if (Ui.in(mx, my, e[i], chipY(), e[i + 1] - e[i], CHIP_H)) {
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
			if (mc.screen != null) {
				mc.screen.onClose();
			}
		} else if (nav == NAV_HUD) {
			mc.setScreen(new HudEditorScreen(null));
		} else if (nav == NAV_COSMETICS) {
			mc.setScreen(new CosmeticsScreen(menuParent));
		} else if (nav == NAV_EMOTES) {
			mc.setScreen(new CosmeticsScreen(menuParent, true));
		} else if (nav == NAV_STORY) {
			mc.setScreen(new McStoryScreen(menuParent));
		} else if (nav == NAV_FRIENDS) {
			mc.setScreen(new FriendsScreen(menuParent));
		} else if (nav == NAV_SETTINGS) {
			mc.setScreen(new ModSettingsScreen(menuParent instanceof ModMenuScreen m ? m : new ModMenuScreen(null), Settings.CLIENT));
		} else if (nav == NAV_DESIGN) {
			mc.setScreen(new ModSettingsScreen(menuParent instanceof ModMenuScreen m ? m : new ModMenuScreen(null), Settings.DESIGN));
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
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}
}
