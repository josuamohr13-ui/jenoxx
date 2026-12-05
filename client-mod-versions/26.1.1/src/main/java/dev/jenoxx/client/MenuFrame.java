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
	public static final int NAV_COSMETICS = 7;
	public static final int NAV_STORY = 8;
	public static final int NAV_CATEGORY = 100;

	public static final int SIDE_W = 138;
	/** Hoehen der Seitenleiste (passen sich kleinen Fenstern an, siehe fitSidebar). */
	private int navH = 22, navStep = 24, groupH = 22;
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
		// beta.70: grosses Glas-Panel (fast bildfuellend wie bei grossen Clients)
		// beta.71: grosses Fenster mit Navigation oben (wie moderne Clients)
		f.pw = Math.min(Mth.clamp((int) (width * 0.92), 460, 980), width - 12);
		f.ph = Math.min(Mth.clamp((int) (height * 0.9), 270, 580), height - 12);
		f.px = (width - f.pw) / 2;
		f.py = (height - f.ph) / 2;
		f.cx = f.px + 16;
		f.cy = f.py + TOP_H + 12;
		f.cw = f.pw - 32;
		f.ch = f.ph - TOP_H - 24;
		f.fitSidebar();
		return f;
	}

	/** Hintergrund (weichgezeichnet im Spiel) + Panel + Schimmer + Seitenleiste. */
	public void drawPanel(GuiGraphicsExtractor g) {
		// beta.71: ein grosses Glas-Fenster, oben die Navigationsleiste
		Ui.shadow(g, px, py, pw, ph, 18);
		Ui.fill(g, px, py, pw, ph, 18, 0xD40A0C12);
		g.enableScissor(px, py, px + pw, py + ph);
		Ui.glow(g, px + pw / 2, py - 60, 300, Ui.blue(0x16));
		Ui.glow(g, px + pw - 60, py + ph + 30, 200, Ui.blue(0x0C));
		Ui.glow(g, px + 40, py + ph + 10, 160, Ui.blue(0x08));
		g.disableScissor();
		g.enableScissor(px, py, px + pw, py + TOP_H);
		Ui.fill(g, px, py, pw, TOP_H + 24, 18, 0x2C000000);
		g.disableScissor();
		g.fill(px + 1, py + TOP_H, px + pw - 1, py + TOP_H + 1, 0x16FFFFFF);
		g.fill(px + 22, py, px + pw - 22, py + 1, 0x1CFFFFFF);
		Ui.ring(g, px, py, pw, ph, 18, 0x26FFFFFF);
	}

	/** Hoehe der Navigationsleiste oben. */
	public static final int TOP_H = 40;
	private final int[] navX = new int[NAV_IDS.length];
	private final int[] navW = new int[NAV_IDS.length];
	private boolean[] navLabel = new boolean[NAV_IDS.length];
	private int brandW = 118;

	/** Navigation in die Breite einpassen: erst Profil kleiner, dann soziale Seiten nur als Symbol, dann alle. */
	private void fitSidebar() {
		Font font = Minecraft.getInstance().font;
		int n = NAV_IDS.length;
		for (int mode = 0; mode < 4; mode++) {
			showProfile = mode < 2;
			brandW = mode < 3 ? 118 : 34;
			int right = px + pw - 12 - (showProfile ? profileW(font) + 10 : 0);
			int left = px + 12 + brandW;
			int total = 0;
			for (int i = 0; i < n; i++) {
				navLabel[i] = mode == 0 || (mode == 1 && i < GROUP_START[1]) || (mode == 2 && i < GROUP_START[1]);
				if (mode == 3) {
					navLabel[i] = false;
				}
				navW[i] = navLabel[i] ? Ui.width(font, NAV_NAMES[i]) + 34 : 26;
				total += navW[i] + (i > 0 ? (i == GROUP_START[1] ? 13 : 3) : 0);
			}
			if (total <= right - left || mode == 3) {
				int x = left + Math.max(0, (right - left - total) / 2);
				for (int i = 0; i < n; i++) {
					if (i > 0) {
						x += i == GROUP_START[1] ? 13 : 3;
					}
					navX[i] = x;
					x += navW[i];
				}
				return;
			}
		}
	}

	private int profileW(Font font) {
		return 30 + Math.max(Ui.width(font, Minecraft.getInstance().getUser().getName(), Ui.BOLD), 44);
	}

	/**
	 * Zeichnet die Seitenleiste: Marke, Seiten in Gruppen (aktive Seite mit gleitender Markierung) und unten das eigene Profil.
	 * @param page     aktive Seite (NAV_*)
	 * @param category wird nicht mehr in der Seitenleiste gezeigt (Kategorien sind Reiter ueber den Mods)
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		// Marke links: Logo + JENOXX / CLIENT
		Ui.glow(g, px + 23, py + TOP_H / 2, 22, Ui.blue(0x40));
		ModIcons.draw(g, "logo", px + 14, py + 11, 18, 0xFFFFFFFF);
		if (brandW > 40) {
			Ui.spaced(g, font, "JENOXX", Ui.BOLD, px + 38, py + 12, Ui.BLUE_TEXT, 1.5f, 1.0f);
			Ui.spaced(g, font, "CLIENT", Ui.REG, px + 38, py + 22, 0xFFA3AEC2, 1.6f, 0.64f);
		}
		int y = py + 9;
		int h = TOP_H - 18;
		// Trennstrich zwischen Client- und Sozial-Seiten
		int dx = navX[GROUP_START[1]] - 7;
		g.fill(dx, py + 13, dx + 1, py + TOP_H - 13, 0x18FFFFFF);
		// gleitende Markierung: Glas-Pille + leuchtende Linie an der Unterkante
		int target = -1;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (NAV_IDS[i] == page) {
				target = i;
			}
		}
		if (target >= 0) {
			long now = System.currentTimeMillis();
			float tx = navX[target];
			if (selAnimY < 0 || Math.abs(selAnimY - tx) > 600) {
				selAnimY = tx;
			}
			float dt = Math.min(0.1f, (now - selAnimAt) / 1000f);
			selAnimAt = now;
			selAnimY += (tx - selAnimY) * Math.min(1f, dt * 16f);
			if (Math.abs(selAnimY - tx) < 0.5f) {
				selAnimY = tx;
			}
			int sx = Math.round(selAnimY);
			int sw = navW[target];
			Ui.box(g, sx, y, sw, h, 8, 0x18FFFFFF, 0x22FFFFFF);
			Ui.glow(g, sx + sw / 2, py + TOP_H, sw / 2 + 6, Ui.blue(0x50));
			Ui.fill(g, sx + 6, py + TOP_H - 2, sw - 12, 2, 1, Ui.BLUE);
		}
		for (int i = 0; i < NAV_IDS.length; i++) {
			int x = navX[i];
			int w = navW[i];
			boolean sel = NAV_IDS[i] == page;
			boolean hov = Ui.in(mx, my, x, y, w, h);
			if (!sel && hov) {
				Ui.fill(g, x, y, w, h, 8, 0x0EFFFFFF);
			}
			int col = sel || hov ? 0xFFFFFFFF : Ui.DIM;
			if (navLabel[i]) {
				Ui.icon(g, NAV_ICONS[i], x + 9, y + (h - 10) / 2, 10, sel ? Ui.BLUE_TEXT : col);
				Ui.text(g, font, NAV_NAMES[i], sel ? Ui.BOLD : Ui.REG, x + 25, y + (h - 8) / 2, col);
			} else {
				Ui.icon(g, NAV_ICONS[i], x + (w - 10) / 2, y + (h - 10) / 2, 10, sel ? Ui.BLUE_TEXT : col);
			}
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(10, (int) (Ui.width(font, n) * 0.7f) + 6);
				Ui.fill(g, x + w - bw + 2, y - 3, bw, 10, 5, Ui.BLUE);
				Ui.textScaled(g, font, n, Ui.BOLD, x + w - bw + 5, y - 1, 0xFFFFFFFF, 0.7f);
			}
		}

		// eigenes Profil rechts als Glas-Pille
		if (showProfile) {
			Minecraft mc = Minecraft.getInstance();
			String name = mc.getUser().getName();
			int w = profileW(font);
			int x = px + pw - 12 - w;
			Ui.box(g, x, y - 1, w, h + 2, (h + 2) / 2, 0x0CFFFFFF, 0x18FFFFFF);
			drawFace(g, font, mc, name, x + 4, y + 3, 16);
			Ui.text(g, font, Ui.fit(font, name, w - 30), Ui.BOLD, x + 25, y + 2, 0xFFFFFFFF);
			String sub = Plus.owner() ? "Owner" : Plus.active() ? "JenoXx+" : "Minecraft " + MC_VERSION;
			Ui.textScaled(g, font, sub, Ui.REG, x + 25, y + 12, Plus.active() || Plus.owner() ? Ui.BLUE_TEXT : Ui.MUTE, 0.68f);
		}

		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, px + 16, py + ph - 10, 0xFFFF6B6B, 0.75f);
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
			if (Ui.in(mx, my, navX[i], py + 6, navW[i], TOP_H - 12)) {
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
