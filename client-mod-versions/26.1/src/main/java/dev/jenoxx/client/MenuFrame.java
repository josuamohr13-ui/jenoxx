package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gemeinsamer Rahmen des JenoXx-Menues: eine Milchglas-Scheibe mit Kopfzeile (Marke, Navigation als Glas-Kapsel,
 * HUD-Editor und Schliessen) und darunter der Inhalt. Auf der Mod-Seite kommen die Kategorien als Chips dazu.
 * Wird vom Mod-Menue, den Einstellungen, Freunden, Waypoints und To-Do genutzt.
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
	public static final int NAV_CATEGORY = 100;

	/** Fruehere Seitenleiste - nur noch fuer alten Code, der Inhalt beginnt jetzt am linken Rand. */
	public static final int SIDE_W = 0;
	private static final int HEAD_H = 26;
	private static final int CHIP_H = 16;
	private static final String[] CAT_NAMES = {"All", "HUD", "Camera", "Visual", "Gameplay", "Chat", "Performance", "Enabled", "Favorites"};
	private static final String[] NAV_NAMES = {"Mods", "Waypoints", "To-Do", "Friends", "Cosmetics", "MCStory", "Design", "Settings"};
	private static final String[] NAV_ICONS = {"grid", "pin", "check", "friends", "shirt", "camera", "palette", "gear"};
	private static final int[] NAV_IDS = {NAV_MODS, NAV_WAYPOINTS, NAV_TODO, NAV_FRIENDS, NAV_COSMETICS, NAV_STORY, NAV_DESIGN, NAV_SETTINGS};

	public int px, py, pw, ph;
	/** Inhaltsflaeche unter der Kopfzeile. */
	public int cx, cy, cw, ch;
	/** Kategorie-Chips zeigen (nur auf der Mod-Seite). */
	public boolean categories;
	/** Hoehe, die die Kategorie-Chips unter dem Titel brauchen. */
	public static final int CHIPS_H = CHIP_H + 8;

	private int[] navX = new int[NAV_IDS.length + 1];
	private boolean compactNav;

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
		f.pw = Math.min(Mth.clamp((int) (width * 0.74), 460, 700), width - 12);
		f.ph = Math.min(Mth.clamp((int) (height * 0.80), 270, 410), height - 12);
		f.px = (width - f.pw) / 2;
		f.py = (height - f.ph) / 2;
		f.cx = f.px + 18;
		f.cy = f.py + HEAD_H + 20;
		f.cw = f.pw - 36;
		f.ch = f.ph - HEAD_H - 32;
		return f;
	}

	/** Hintergrund-Scheibe aus Milchglas. */
	public void drawPanel(GuiGraphicsExtractor g) {
		Look.update();
		Ui.glass(g, px, py, pw, ph, 18, Ui.BG);
		// Trennlinie unter der Kopfzeile
		g.fill(px + 16, py + HEAD_H + 12, px + pw - 16, py + HEAD_H + 13, Ui.LINE);
	}

	// ---- Kopfzeile ----

	private int headY() {
		return py + 8;
	}

	private int navWidth(Font font, int i, boolean compact, boolean sel) {
		return compact && !sel ? HEAD_H - 4 : 26 + Ui.width(font, NAV_NAMES[i]);
	}

	private void layoutNav(Font font, int page) {
		int brandW = 22 + Ui.width(font, "JenoXx", Ui.BOLD) + 14;
		int right = 2 * (HEAD_H - 4) + 18;
		int avail = pw - 24 - brandW - right;
		compactNav = false;
		int total = 6;
		for (int i = 0; i < NAV_IDS.length; i++) {
			total += navWidth(font, i, false, false);
		}
		if (total > avail) {
			compactNav = true;
			total = 6;
			for (int i = 0; i < NAV_IDS.length; i++) {
				total += navWidth(font, i, true, NAV_IDS[i] == page);
			}
		}
		int start = px + 12 + brandW + Math.max(0, (avail - total) / 2);
		navX[0] = start + 3;
		for (int i = 0; i < NAV_IDS.length; i++) {
			navX[i + 1] = navX[i] + navWidth(font, i, compactNav, NAV_IDS[i] == page);
		}
	}

	private int hudX() {
		return px + pw - 12 - 2 * (HEAD_H - 4) - 6;
	}

	private int closeX() {
		return px + pw - 12 - (HEAD_H - 4);
	}

	private int lastPage = NAV_MODS;

	/**
	 * Zeichnet Kopfzeile (und auf der Mod-Seite die Kategorien).
	 * @param page     aktive Seite (NAV_*)
	 * @param category aktive Kategorie oder -1
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		lastPage = page;
		int hy = headY();
		// Marke
		ModIcons.draw(g, "logo", px + 14, hy + 4, 18, Ui.TEXT);
		Ui.text(g, font, "JenoXx", Ui.BOLD, px + 37, hy + 9, Ui.TEXT);

		// Navigation als Glas-Kapsel
		layoutNav(font, page);
		int capX = navX[0] - 3;
		int capW = navX[NAV_IDS.length] - navX[0] + 6;
		Ui.box(g, capX, hy, capW, HEAD_H, HEAD_H / 2, Ui.FIELD, Ui.LINE);
		for (int i = 0; i < NAV_IDS.length; i++) {
			int x = navX[i];
			int w = navX[i + 1] - x;
			boolean sel = NAV_IDS[i] == page;
			boolean hov = Ui.in(mx, my, x, hy + 3, w, HEAD_H - 6);
			if (sel) {
				Ui.fill(g, x, hy + 4, w, HEAD_H - 6, (HEAD_H - 6) / 2, 0x22000000);
				Ui.fill(g, x, hy + 3, w, HEAD_H - 6, (HEAD_H - 6) / 2, Ui.SURFACE);
			} else if (hov) {
				Ui.fill(g, x, hy + 3, w, HEAD_H - 6, (HEAD_H - 6) / 2, Ui.TILE);
			}
			int col = sel || hov ? Ui.TEXT : Ui.DIM;
			boolean label = !compactNav || sel;
			int ix = label ? x + 9 : x + (w - 10) / 2;
			Ui.icon(g, NAV_ICONS[i], ix, hy + 8, 10, col);
			if (label) {
				Ui.text(g, font, NAV_NAMES[i], x + 23, hy + 9, col);
			}
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(11, Ui.width(font, n) + 6);
				Ui.fill(g, x + w - bw + 2, hy, bw, 11, 6, Ui.RED);
				Ui.center(g, font, n, x + w + 2 - bw / 2, hy + 2, 0xFFFFFFFF);
			}
		}

		// HUD-Editor + Schliessen
		int bs = HEAD_H - 4;
		boolean hh = Ui.in(mx, my, hudX(), hy + 2, bs, bs);
		Ui.iconButton(g, "layout", hudX(), hy + 2, bs, hh, Ui.TILE_HOVER, Ui.DIM);
		boolean ch2 = Ui.in(mx, my, closeX(), hy + 2, bs, bs);
		Ui.iconButton(g, "close", closeX(), hy + 2, bs, ch2, Ui.TILE_HOVER, Ui.DIM);
		if (hh) {
			tooltip(g, font, "HUD Editor", hudX() + bs / 2, hy + bs + 6);
		}

		// Kategorien als Chips (Mod-Seite)
		if (categories) {
			for (int i = 0; i < CAT_NAMES.length; i++) {
				int x = chipX(font, i);
				int w = chipW(font, i);
				int y = chipY();
				boolean sel = category == i;
				boolean hov = Ui.in(mx, my, x, y, w, CHIP_H);
				if (sel) {
					Ui.fill(g, x, y, w, CHIP_H, CHIP_H / 2, Ui.BLUE);
				} else {
					Ui.box(g, x, y, w, CHIP_H, CHIP_H / 2, hov ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
				}
				Ui.text(g, font, CAT_NAMES[i], x + 9, y + 4, sel ? Ui.ON_ACCENT : (hov ? Ui.TEXT : Ui.DIM));
				Ui.textScaled(g, font, String.valueOf(count(i)), Ui.REG, x + 13 + Ui.width(font, CAT_NAMES[i]), y + 4.6f,
						sel ? Look.alpha(Ui.ON_ACCENT, 0xA0) : Ui.MUTE, 0.8f);
			}
		}

		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, px + 14, py + ph - 14, Ui.RED, 0.75f);
		}
	}

	/** Fruehere Overlay-Ebene (Hinweise); im neuen Design zeichnet die Kopfzeile ihre Hinweise selbst. */
	public void drawOverlay(GuiGraphicsExtractor g, Font font) {
	}

	private static void tooltip(GuiGraphicsExtractor g, Font font, String s, int cx, int y) {
		int w = Ui.width(font, s) + 12;
		Ui.box(g, cx - w / 2, y, w, 14, 7, Ui.PANEL, Ui.LINE);
		Ui.center(g, font, s, cx, y + 3, Ui.TEXT);
	}

	private int chipY() {
		return cy + 26;
	}

	private int chipW(Font font, int i) {
		return 22 + Ui.width(font, CAT_NAMES[i]) + (int) (Ui.width(font, String.valueOf(count(i))) * 0.8f);
	}

	private int chipX(Font font, int i) {
		int x = cx;
		for (int k = 0; k < i; k++) {
			x += chipW(font, k) + 5;
		}
		return x;
	}

	private static int count(int category) {
		if (category == ModMenuScreen.CAT_FAV) {
			int f = 0;
			for (ClientModule m : ClientModule.ALL) {
				if (!m.menuHidden && ModMenuScreen.isFav(m)) {
					f++;
				}
			}
			return f;
		}
		int n = 0;
		for (ClientModule m : ClientModule.ALL) {
			if (!m.menuHidden && (category == ModIcons.CAT_ALL || category == ModMenuScreen.CAT_ON ? category == ModIcons.CAT_ALL || m.enabled : ModIcons.categoryOf(m.id) == category)) {
				n++;
			}
		}
		return n;
	}

	/** Was wurde in der Kopfzeile / bei den Kategorien angeklickt? 0 = nichts, sonst NAV_* bzw. NAV_CATEGORY + Index. */
	public int sidebarHit(double mx, double my) {
		Font font = Minecraft.getInstance().font;
		layoutNav(font, lastPage);
		int hy = headY();
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, navX[i], hy + 2, navX[i + 1] - navX[i], HEAD_H - 4)) {
				return NAV_IDS[i];
			}
		}
		int bs = HEAD_H - 4;
		if (Ui.in(mx, my, hudX(), hy + 2, bs, bs)) {
			return NAV_HUD;
		}
		if (Ui.in(mx, my, closeX(), hy + 2, bs, bs)) {
			return NAV_CLOSE;
		}
		if (categories) {
			for (int i = 0; i < CAT_NAMES.length; i++) {
				if (Ui.in(mx, my, chipX(font, i), chipY(), chipW(font, i), CHIP_H)) {
					return NAV_CATEGORY + i;
				}
			}
		}
		return 0;
	}

	/** Navigation aus der Kopfzeile (gemeinsam fuer alle Menue-Bildschirme). */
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
		Ui.textScaled(g, font, title, Ui.BOLD, x, cy + 1, Ui.TEXT, 1.5f);
		if (subtitle != null && !subtitle.isEmpty()) {
			Ui.textScaled(g, font, subtitle, Ui.REG, x, cy + 17, subColor, 0.8f);
		}
	}

	public static void click() {
		if (!Settings.CL_SOUNDS.bool()) {
			return;
		}
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}
}
