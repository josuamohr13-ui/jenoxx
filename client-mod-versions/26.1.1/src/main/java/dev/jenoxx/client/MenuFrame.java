package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gemeinsamer Rahmen des JenoXx-Menues: schwarzes Glas-Panel mit blauem Schimmer und Seitenleiste
 * (Logo, Mods / Waypoints / HUD Editor und die Kategorien). Wird vom Mod-Menue und den Einstellungen genutzt.
 */
public final class MenuFrame {
	public static final int NAV_MODS = 1;
	public static final int NAV_WAYPOINTS = 2;
	public static final int NAV_HUD = 3;
	public static final int NAV_TODO = 4;
	public static final int NAV_FRIENDS = 5;
	public static final int NAV_SETTINGS = 6;
	public static final int NAV_CATEGORY = 100;

	public static final int SIDE_W = 116;
	private static final int NAV_H = 20;
	private static final int CAT_H = 18;
	private static final String[] CAT_NAMES = {"All mods", "HUD", "Camera", "Visual", "Gameplay"};
	private static final String[] NAV_NAMES = {"Mods", "Waypoints", "To-Do", "Friends", "Settings", "HUD Editor"};
	private static final String[] NAV_ICONS = {"grid", "pin", "check", "friends", "gear", "layout"};
	private static final int[] NAV_IDS = {NAV_MODS, NAV_WAYPOINTS, NAV_TODO, NAV_FRIENDS, NAV_SETTINGS, NAV_HUD};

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
		f.pw = Math.min(Mth.clamp((int) (width * 0.66), 440, 640), width - 12);
		f.ph = Math.min(Mth.clamp((int) (height * 0.70), 260, 380), height - 12);
		f.px = (width - f.pw) / 2;
		f.py = (height - f.ph) / 2;
		f.cx = f.px + SIDE_W + 16;
		f.cy = f.py + 14;
		f.cw = f.pw - SIDE_W - 32;
		f.ch = f.ph - 26;
		return f;
	}

	/** Hintergrund (weichgezeichnet im Spiel) + Panel + Schimmer + Seitenleiste. */
	public void drawPanel(GuiGraphicsExtractor g) {
		Ui.shadow(g, px, py, pw, ph, 14);
		Ui.fill(g, px, py, pw, ph, 14, Ui.BG);
		g.enableScissor(px + 2, py + 2, px + pw - 2, py + ph - 2);
		Ui.glow(g, px + SIDE_W + 70, py + 6, 150, Ui.blue(0x2A));
		Ui.glow(g, px + pw - 30, py + ph, 120, Ui.blue(0x16));
		g.disableScissor();
		// Seitenleiste (links abgerundet, rechts gerade)
		g.enableScissor(px, py, px + SIDE_W, py + ph);
		Ui.fill(g, px, py, SIDE_W + 20, ph, 14, Ui.SIDEBAR);
		g.disableScissor();
		g.fill(px + SIDE_W, py + 10, px + SIDE_W + 1, py + ph - 10, Ui.LINE);
		Ui.ring(g, px, py, pw, ph, 14, 0x22FFFFFF);
	}

	private int navY(int i) {
		return py + 50 + i * (NAV_H + 2);
	}

	private int catY(int i) {
		return navY(NAV_IDS.length) + 22 + i * CAT_H;
	}

	/**
	 * Zeichnet die Seitenleiste.
	 * @param page     aktive Seite (NAV_MODS / NAV_WAYPOINTS)
	 * @param category aktive Kategorie oder -1 (keine hervorheben)
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		// Marke: Logo + JENOXX (dick) / CLIENT (duenn)
		ModIcons.draw(g, "logo", px + 14, py + 14, 22, 0xFFFFFFFF);
		Ui.text(g, font, "JENOXX", Ui.BOLD, px + 42, py + 14, 0xFFFFFFFF);
		Ui.textScaled(g, font, "CLIENT", Ui.LIGHT, px + 42, py + 25, 0xFFB8C4DA, 0.8f);

		int x = px + 8;
		int w = SIDE_W - 16;
		for (int i = 0; i < NAV_IDS.length; i++) {
			int y = navY(i);
			boolean sel = NAV_IDS[i] == page;
			boolean hov = Ui.in(mx, my, x, y, w, NAV_H);
			if (sel) {
				Ui.fill(g, x, y, w, NAV_H, 7, Ui.BLUE_SOFT);
				Ui.fill(g, x, y + 5, 2, NAV_H - 10, 1, Ui.BLUE);
			} else if (hov) {
				Ui.fill(g, x, y, w, NAV_H, 7, 0x10FFFFFF);
			}
			Ui.icon(g, NAV_ICONS[i], x + 9, y + 5, 10, sel ? Ui.BLUE_TEXT : (hov ? 0xFFFFFFFF : Ui.DIM));
			Ui.text(g, font, NAV_NAMES[i], x + 25, y + 6, sel || hov ? 0xFFFFFFFF : Ui.DIM);
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(12, Ui.width(font, n) + 6);
				Ui.fill(g, x + w - bw - 6, y + 4, bw, 12, 6, Ui.BLUE);
				Ui.center(g, font, n, x + w - 6 - bw / 2, y + 6, 0xFFFFFFFF);
			}
		}

		int ly = navY(NAV_IDS.length) + 6;
		Ui.textScaled(g, font, "CATEGORIES", Ui.BOLD, x + 6, ly, Ui.MUTE, 0.7f);
		for (int i = 0; i < CAT_NAMES.length; i++) {
			int y = catY(i);
			boolean sel = page == NAV_MODS && category == i;
			boolean hov = Ui.in(mx, my, x, y, w, CAT_H);
			if (sel) {
				Ui.fill(g, x, y, w, CAT_H, 6, 0x0EFFFFFF);
				Ui.fill(g, x + 8, y + 7, 4, 4, 2, Ui.BLUE);
			} else if (hov) {
				Ui.fill(g, x, y, w, CAT_H, 6, 0x0AFFFFFF);
			}
			Ui.text(g, font, CAT_NAMES[i], x + 18, y + 5, sel ? 0xFFFFFFFF : (hov ? Ui.TEXT : Ui.DIM));
			Ui.right(g, font, String.valueOf(count(i)), x + w - 8, y + 5, sel ? Ui.BLUE_TEXT : Ui.MUTE);
		}

		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, x + 4, py + ph - 18, 0xFFFF6B6B, 0.75f);
		}
	}

	private static int count(int category) {
		int n = 0;
		for (ClientModule m : ClientModule.ALL) {
			if (!m.menuHidden && (category == ModIcons.CAT_ALL || ModIcons.categoryOf(m.id) == category)) {
				n++;
			}
		}
		return n;
	}

	/** Was wurde in der Seitenleiste angeklickt? 0 = nichts, sonst NAV_* bzw. NAV_CATEGORY + Index. */
	public int sidebarHit(double mx, double my) {
		int x = px + 8;
		int w = SIDE_W - 16;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, x, navY(i), w, NAV_H)) {
				return NAV_IDS[i];
			}
		}
		for (int i = 0; i < CAT_NAMES.length; i++) {
			if (Ui.in(mx, my, x, catY(i), w, CAT_H)) {
				return NAV_CATEGORY + i;
			}
		}
		return 0;
	}

	/** Navigation aus der Seitenleiste (gemeinsam fuer alle Menue-Bildschirme). */
	public static void navigate(int nav, net.minecraft.client.gui.screens.Screen menuParent) {
		Minecraft mc = Minecraft.getInstance();
		click();
		Settings.save();
		if (nav == NAV_HUD) {
			mc.setScreen(new HudEditorScreen(null));
		} else if (nav == NAV_FRIENDS) {
			mc.setScreen(new FriendsScreen(menuParent));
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
		Ui.textScaled(g, font, title, Ui.BOLD, x, cy + 1, 0xFFFFFFFF, 1.45f);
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
