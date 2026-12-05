package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gemeinsamer Rahmen des JenoXx-Menues (beta.72): flaches dunkles Fenster mit schmaler Seitenleiste
 * (Marke, Seiten in zwei Gruppen, Profil unten). Wird vom Mod-Menue und den Einstellungen genutzt.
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
		// beta.72: flaches, dunkles Fenster - links schmale Seitenleiste, rechts der Inhalt
		f.pw = Math.min(Mth.clamp((int) (width * 0.9), 440, 940), width - 12);
		f.ph = Math.min(Mth.clamp((int) (height * 0.88), 240, 560), height - 12);
		f.px = (width - f.pw) / 2;
		f.py = (height - f.ph) / 2;
		f.sideW = f.pw >= 560 ? 128 : 34;
		f.cx = f.px + f.sideW + 16;
		f.cy = f.py + 14;
		f.cw = f.pw - f.sideW - 30;
		f.ch = f.ph - 28;
		f.fitSidebar();
		return f;
	}

	/** Fenster: dunkle Flaeche, Seitenleiste noch etwas dunkler, feine Linien statt Leuchten. */
	public void drawPanel(GuiGraphicsExtractor g) {
		Ui.shadow(g, px, py, pw, ph, 10);
		Ui.fill(g, px, py, pw, ph, 10, 0xF6101114);
		g.enableScissor(px, py, px + sideW, py + ph);
		Ui.fill(g, px, py, sideW + 12, ph, 10, 0xFF0B0C0F);
		g.disableScissor();
		g.fill(px + sideW, py + 1, px + sideW + 1, py + ph - 1, 0xFF1D1F24);
		Ui.ring(g, px, py, pw, ph, 10, 0xFF24262C);
	}

	/** Breite der Seitenleiste (schmal = nur Symbole). */
	public int sideW = 128;
	private final int[] navY = new int[NAV_IDS.length];
	private boolean showGroups = true;
	private int itemH = 20;

	private boolean labels() {
		return sideW > 60;
	}

	/** Seitenleiste in die Hoehe einpassen: erst ohne Gruppen-Titel, dann enger, dann ohne Profil. */
	private void fitSidebar() {
		for (int mode = 0; mode < 3; mode++) {
			showGroups = mode == 0 && labels();
			showProfile = mode < 2;
			itemH = mode < 2 ? 20 : 17;
			int step = itemH + (mode == 0 ? 2 : 1);
			int y = py + (labels() ? 42 : 36);
			for (int i = 0; i < NAV_IDS.length; i++) {
				if (showGroups && (i == GROUP_START[0] || i == GROUP_START[1])) {
					y += i == 0 ? 13 : 19;
				} else if (i == GROUP_START[1]) {
					y += 7;
				}
				navY[i] = y;
				y += step;
			}
			if (y + 4 <= py + ph - (showProfile ? 38 : 6) || mode == 2) {
				return;
			}
		}
	}

	/**
	 * Zeichnet die Seitenleiste: Marke, Seiten in Gruppen (aktive Seite mit gleitender Markierung) und unten das eigene Profil.
	 * @param page     aktive Seite (NAV_*)
	 * @param category wird nicht mehr in der Seitenleiste gezeigt (Kategorien sind Reiter ueber den Mods)
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		int x = px + 7;
		int w = sideW - 14;
		// Marke: Logo + Schriftzug in der Akzentfarbe
		if (labels()) {
			ModIcons.draw(g, "logo", px + 12, py + 14, 13, 0xFFFFFFFF);
			Ui.spaced(g, font, "JENOXX", Ui.BOLD, px + 30, py + 17, Ui.BLUE_TEXT, 1.7f, 1.0f);
		} else {
			ModIcons.draw(g, "logo", px + (sideW - 14) / 2, py + 12, 14, 0xFFFFFFFF);
		}
		if (showGroups) {
			for (int gi = 0; gi < GROUPS.length; gi++) {
				Ui.spaced(g, font, GROUPS[gi], Ui.BOLD, x + 5, navY[GROUP_START[gi]] - 11, 0xFF5B616C, 1.2f, 0.62f);
			}
		} else {
			g.fill(x + 4, navY[GROUP_START[1]] - 4, x + w - 4, navY[GROUP_START[1]] - 3, 0xFF1D1F24);
		}
		// gleitende Markierung der aktiven Seite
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
			Ui.box(g, x, sy, w, itemH, 5, 0xFF1B1D22, 0xFF26282F);
		}
		for (int i = 0; i < NAV_IDS.length; i++) {
			int y = navY[i];
			boolean sel = NAV_IDS[i] == page;
			boolean hov = Ui.in(mx, my, x, y, w, itemH);
			if (!sel && hov) {
				Ui.fill(g, x, y, w, itemH, 5, 0xFF15171B);
			}
			int col = sel ? 0xFFFFFFFF : hov ? Ui.TEXT : 0xFF8A919D;
			int iy = y + (itemH - 9) / 2;
			if (labels()) {
				Ui.icon(g, NAV_ICONS[i], x + 7, iy, 9, sel ? Ui.BLUE_TEXT : col);
				Ui.text(g, font, NAV_NAMES[i], sel ? Ui.BOLD : Ui.REG, x + 22, y + (itemH - 8) / 2, col);
			} else {
				Ui.icon(g, NAV_ICONS[i], x + (w - 9) / 2, iy, 9, sel ? Ui.BLUE_TEXT : col);
			}
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(10, (int) (Ui.width(font, n) * 0.7f) + 6);
				int bx = labels() ? x + w - bw - 5 : x + w - bw + 2;
				Ui.fill(g, bx, y + (labels() ? (itemH - 10) / 2 : -2), bw, 10, 5, Ui.BLUE);
				Ui.textScaled(g, font, n, Ui.BOLD, bx + 3, y + (labels() ? (itemH - 10) / 2 + 2 : 0), 0xFFFFFFFF, 0.7f);
			}
		}

		// eigenes Profil unten
		if (showProfile) {
			Minecraft mc = Minecraft.getInstance();
			String name = mc.getUser().getName();
			int by = py + ph - 32;
			g.fill(px + 8, by - 4, px + sideW - 8, by - 3, 0xFF1D1F24);
			if (labels()) {
				drawFace(g, font, mc, name, px + 12, by + 6, 16);
				Ui.text(g, font, Ui.fit(font, name, sideW - 44), Ui.BOLD, px + 34, by + 6, 0xFFFFFFFF);
				String sub = Plus.owner() ? "Owner" : Plus.active() ? "JenoXx+" : "Fabric " + MC_VERSION;
				Ui.textScaled(g, font, sub, Ui.REG, px + 34, by + 16, Plus.active() || Plus.owner() ? Ui.BLUE_TEXT : Ui.MUTE, 0.68f);
			} else {
				drawFace(g, font, mc, name, px + (sideW - 16) / 2, by + 6, 16);
			}
		}

		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, px + 8, py + ph - (showProfile ? 46 : 12), 0xFFFF6B6B, 0.62f);
		}
	}

	/** Kopf des eigenen Skins (im Spiel), sonst ein runder Buchstabe. */
	private static void drawFace(GuiGraphicsExtractor g, Font font, Minecraft mc, String name, int x, int y, int size) {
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
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, px + 7, navY[i], sideW - 14, itemH)) {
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
		if (nav == NAV_HUD) {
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
