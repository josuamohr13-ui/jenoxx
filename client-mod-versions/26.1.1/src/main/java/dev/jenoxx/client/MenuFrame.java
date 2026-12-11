package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gemeinsamer Rahmen des JenoXx-Menues (JenoXx 2.0): grosses Glas-Fenster mit Seitenleiste
 * (Marke, Suche, Seiten in zwei Gruppen, Profil mit Zahnrad unten). Wird vom Mod-Menue und den Einstellungen genutzt.
 */
public final class MenuFrame {
	public static final int NAV_MODS = 1;
	public static final int NAV_WAYPOINTS = 2;
	public static final int NAV_HUD = 3;
	public static final int NAV_TODO = 4;
	public static final int NAV_FRIENDS = 5;
	public static final int NAV_SETTINGS = 6;
	public static final int NAV_COSMETICS = 7;
	public static final int NAV_STORY = 8;
	public static final int NAV_SEARCH = 9;
	public static final int NAV_CATEGORY = 100;

	private boolean showProfile = true;
	/** Seitenleiste in zwei Gruppen (wie bei grossen Clients): erst der Client, dann alles Soziale. */
	private static final String[] GROUPS = {"CLIENT", "SOCIAL"};
	private static final int[] GROUP_START = {0, 5};
	private static final String[] NAV_NAMES = {"Mods", "HUD Editor", "Waypoints", "To-Do", "Settings", "Friends", "Cosmetics", "MCStory"};
	private static final String[] NAV_ICONS = {"grid", "layout", "pin", "check", "gear", "friends", "shirt", "camera"};
	private static final int[] NAV_IDS = {NAV_MODS, NAV_HUD, NAV_WAYPOINTS, NAV_TODO, NAV_SETTINGS, NAV_FRIENDS, NAV_COSMETICS, NAV_STORY};
	/** Weich gleitende Markierung der aktiven Seite. */
	private static float selAnimY = -1;
	private static long selAnimAt;
	private static final String MC_VERSION = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft")
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");

	public int px, py, pw, ph;
	/** Inhaltsflaeche rechts neben der Seitenleiste. */
	public int cx, cy, cw, ch;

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
		MenuFrame f = new MenuFrame();
		// JenoXx 2.0: grosses, leicht durchsichtiges Fenster - links die Seitenleiste (Suche, Gruppen, Profil), rechts der Inhalt
		f.pw = Math.min(Mth.clamp((int) (width * 0.92), 440, 1060), width - 10);
		f.ph = Math.min(Mth.clamp((int) (height * 0.9), 240, 620), height - 10);
		f.px = (width - f.pw) / 2;
		f.py = (height - f.ph) / 2;
		f.sideW = f.pw >= 600 ? 62 : 48; // nur grosse Symbol-Knoepfe, Name darunter bei Auswahl
		f.cx = f.px + f.sideW + 18;
		f.cy = f.py + 16;
		f.cw = f.pw - f.sideW - 34;
		f.ch = f.ph - 30;
		f.fitSidebar();
		return f;
	}

	/** Fenster: dunkles Glas, Seitenleiste noch dunkler, feiner heller Rand. */
	public void drawPanel(GuiGraphicsExtractor g) {
		Ui.shadow(g, px, py, pw, ph, 14);
		// schwarzes Milchglas: die (verschwommene) Welt scheint halb durch
		Ui.fill(g, px, py, pw, ph, 14, 0xA0060709);
		g.enableScissor(px, py, px + sideW, py + ph);
		Ui.fill(g, px, py, sideW + 16, ph, 14, 0x50000000);
		g.disableScissor();
		g.fill(px + sideW, py + 12, px + sideW + 1, py + ph - 12, 0x14FFFFFF);
		Ui.ring(g, px, py, pw, ph, 14, 0x24FFFFFF);
	}

	/** Breite der Seitenleiste. */
	public int sideW = 62;
	private final int[] navY = new int[NAV_IDS.length];
	/** Groesse eines Knopfs in der Seitenleiste. */
	private int btn = 34;
	private static final int LABEL_H = 10;

	private boolean labels() {
		return false;
	}

	private int profileY() {
		return py + ph - 36;
	}

	private int btnX() {
		return px + (sideW - btn) / 2;
	}

	/** Knoepfe in die Hoehe einpassen (erst kleiner, dann ohne Profil). */
	private void fitSidebar() {
		for (int mode = 0; mode < 2; mode++) {
			showProfile = mode == 0;
			int top = py + 36;
			int bottom = showProfile ? profileY() - 8 : py + ph - 6;
			int step = Math.min(34 + LABEL_H + 4, (bottom - top - 10) / NAV_IDS.length);
			btn = Mth.clamp(step - LABEL_H - 2, 16, Math.min(34, sideW - 14));
			int y = top;
			for (int i = 0; i < NAV_IDS.length; i++) {
				if (i == GROUP_START[1]) {
					y += 10;
				}
				navY[i] = y;
				y += btn + LABEL_H + 2;
			}
			if (y <= bottom + 4 || mode == 1) {
				return;
			}
		}
	}

	/**
	 * Seitenleiste: Logo oben, dann grosse Symbol-Knoepfe (Client-Seiten, Trennlinie, Soziales). Der Name steht unter
	 * dem Knopf, wenn er ausgewaehlt ist oder die Maus darauf ist. Unten der eigene Kopf (Klick = Einstellungen).
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		ModIcons.draw(g, "logo", px + (sideW - 14) / 2, py + 13, 14, 0xFFFFFFFF);
		int bx = btnX();
		g.fill(px + 12, navY[GROUP_START[1]] - 7, px + sideW - 12, navY[GROUP_START[1]] - 6, 0x18FFFFFF);
		int target = -1;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (NAV_IDS[i] == page) {
				target = i;
			}
		}
		if (target >= 0) {
			long now = System.currentTimeMillis();
			float ty = navY[target];
			if (selAnimY < 0 || Math.abs(selAnimY - ty) > 400) {
				selAnimY = ty;
			}
			float dt = Math.min(0.1f, (now - selAnimAt) / 1000f);
			selAnimAt = now;
			selAnimY += (ty - selAnimY) * Math.min(1f, dt * 18f);
			if (Math.abs(selAnimY - ty) < 0.5f) {
				selAnimY = ty;
			}
			int sy = Math.round(selAnimY);
			Ui.box(g, bx, sy, btn, btn, 9, Ui.blue(0x40), Ui.blue(0x90));
			Ui.fill(g, px + 2, sy + 7, 3, btn - 14, 1, Ui.BLUE);
		}
		int is = Math.max(10, btn / 2);
		for (int i = 0; i < NAV_IDS.length; i++) {
			int y = navY[i];
			boolean sel = NAV_IDS[i] == page;
			boolean hov = Ui.in(mx, my, bx, y, btn, btn + LABEL_H);
			if (!sel) {
				Ui.box(g, bx, y, btn, btn, 9, hov ? 0x24FFFFFF : 0x0CFFFFFF, hov ? 0x30FFFFFF : 0x14FFFFFF);
			}
			int col = sel ? 0xFFFFFFFF : hov ? 0xFFE2E5EA : 0xFF9AA1AC;
			Ui.icon(g, NAV_ICONS[i], bx + (btn - is) / 2, y + (btn - is) / 2, is, col);
			if (sel || hov) {
				String n = NAV_NAMES[i];
				float ts = 0.62f;
				float tw = Ui.width(font, n, Ui.BOLD) * ts;
				Ui.textScaled(g, font, n, Ui.BOLD, px + (sideW - tw) / 2f, y + btn + 2.5f, sel ? Ui.BLUE_TEXT : 0xFFE2E5EA, ts);
			}
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(10, (int) (Ui.width(font, n) * 0.7f) + 6);
				Ui.fill(g, bx + btn - bw + 3, y - 3, bw, 10, 5, Ui.BLUE);
				Ui.textScaled(g, font, n, Ui.BOLD, bx + btn - bw + 6, y - 1, 0xFFFFFFFF, 0.7f);
			}
		}

		// eigenes Profil unten: Kopf, Name, Version / Rang und Zahnrad
		if (showProfile) {
			Minecraft mc = Minecraft.getInstance();
			String name = mc.getUser().getName();
			int by = profileY();
			g.fill(px + 10, by - 6, px + sideW - 10, by - 5, 0x14FFFFFF);
			if (labels()) {
				drawFace(g, font, mc, name, px + 12, by + 7, 18);
				Ui.text(g, font, Ui.fit(font, name, sideW - 62), Ui.BOLD, px + 36, by + 7, 0xFFFFFFFF);
				String sub = Plus.owner() ? "Owner" : Plus.active() ? "JenoXx+" : "Fabric " + MC_VERSION;
				Ui.textScaled(g, font, sub, Ui.REG, px + 36, by + 18, Plus.active() || Plus.owner() ? Ui.BLUE_TEXT : 0xFF7A808B, 0.7f);
				boolean gh = Ui.in(mx, my, px + sideW - 26, by + 6, 18, 18);
				Ui.fill(g, px + sideW - 26, by + 6, 18, 18, 9, gh ? 0x1CFFFFFF : 0);
				Ui.icon(g, "gear", px + sideW - 21, by + 11, 8, gh ? 0xFFFFFFFF : 0xFF7A808B);
			} else {
				drawFace(g, font, mc, name, px + (sideW - 16) / 2, by + 8, 16);
			}
		}

		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, px + 8, py + ph - (showProfile ? 46 : 12), 0xFFFF6B6B, 0.62f);
		}
	}

	/** Kopf des eigenen Skins (im Spiel), sonst ein runder Buchstabe. */
	static void drawFace(GuiGraphicsExtractor g, Font font, Minecraft mc, String name, int x, int y, int size) {
		Ui.fill(g, x - 1, y - 1, size + 2, size + 2, 5, 0x30FFFFFF);
		var conn = mc.getConnection();
		var info = conn != null && mc.player != null ? conn.getPlayerInfo(mc.player.getUUID()) : null;
		if (info != null) {
			net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
			return;
		}
		Ui.fill(g, x, y, size, size, 4, Ui.blue(0xFF));
		String l = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
		Ui.textScaled(g, font, l, Ui.BOLD, x + size / 2f - Ui.width(font, l, Ui.BOLD) * 0.65f, y + size / 2f - 3.6f, 0xFFFFFFFF, 1.3f);
	}

	/** Anzahl Module einer Kategorie (fuer die Reiter im Mod-Menue). */
	public static int count(int category) {
		int n = 0;
		for (ClientModule m : ClientModule.ALL) {
			if (!m.menuHidden && (category == ModIcons.CAT_ALL || ModIcons.categoryOf(m.id) == category)) {
				n++;
			}
		}
		return n;
	}

	/** Was wurde in der Seitenleiste angeklickt? 0 = nichts, sonst NAV_*. */
	public int sidebarHit(double mx, double my) {
		if (showProfile && Ui.in(mx, my, px + (sideW - 20) / 2, profileY() + 6, 20, 20)) {
			return NAV_SETTINGS;
		}
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, btnX(), navY[i], btn, btn + LABEL_H)) {
				return NAV_IDS[i];
			}
		}
		return 0;
	}

	/** Navigation aus der Seitenleiste (gemeinsam fuer alle Menue-Bildschirme). */
	public static void navigate(int nav, net.minecraft.client.gui.screens.Screen menuParent) {
		Minecraft mc = Minecraft.getInstance();
		click();
		Settings.save();
		if (nav == NAV_SEARCH) {
			ModMenuScreen.focusSearch = true;
			ModMenuScreen.open(null, ModMenuScreen.TAB_MODS, -1);
		} else if (nav == NAV_HUD) {
			mc.setScreen(new HudEditorScreen(null));
		} else if (nav == NAV_FRIENDS) {
			mc.setScreen(new FriendsScreen(menuParent));
		} else if (nav == NAV_COSMETICS) {
			mc.setScreen(new CosmeticsScreen(menuParent));
		} else if (nav == NAV_STORY) {
			mc.setScreen(new McStoryScreen(menuParent));
		} else if (nav == NAV_SETTINGS) {
			mc.setScreen(new ModSettingsScreen(menuParent instanceof ModMenuScreen m ? m : new ModMenuScreen(null), Settings.CLIENT));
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

	/** Kopfzeile der Inhaltsflaeche: grosser Titel + Untertitel. */
	public void title(GuiGraphicsExtractor g, Font font, String title, String subtitle, int x, int subColor) {
		Ui.textScaled(g, font, title, Ui.BOLD, x, cy + 1, 0xFFFFFFFF, 1.5f);
		if (subtitle != null && !subtitle.isEmpty()) {
			Ui.textScaled(g, font, subtitle, Ui.REG, x, cy + 17, subColor, 0.78f);
		}
	}

	public static void click() {
		if (!Settings.CL_SOUNDS.bool()) {
			return;
		}
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}
}
