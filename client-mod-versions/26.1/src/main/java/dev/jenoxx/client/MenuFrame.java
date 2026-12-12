package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gemeinsamer Rahmen des JenoXx-Menues im Onyx-Design: links ein eigenes, schwebendes Glas-Dock (Logo, Seiten in zwei
 * Gruppen, eigener Kopf unten), daneben mit kleinem Abstand das grosse schwarze Glas-Fenster mit dem Inhalt.
 * Beim Hovern ueber ein Dock-Symbol erscheint rechts daneben der Name als kleine Pille.
 * Wird vom Mod-Menue, den Einstellungen, Freunden und MCStory genutzt.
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
	/** Dock in zwei Gruppen: erst der Client, dann alles Soziale. */
	private static final int[] GROUP_START = {0, 5};
	private static final String[] NAV_NAMES = {"Mods", "HUD Editor", "Waypoints", "To-Do", "Settings", "Friends", "Cosmetics", "MCStory"};
	private static final String[] NAV_ICONS = {"grid", "layout", "pin", "check", "gear", "friends", "shirt", "camera"};
	private static final int[] NAV_IDS = {NAV_MODS, NAV_HUD, NAV_WAYPOINTS, NAV_TODO, NAV_SETTINGS, NAV_FRIENDS, NAV_COSMETICS, NAV_STORY};
	/** Weich gleitende Markierung der aktiven Seite. */
	private static float selAnimY = -1;
	private static long selAnimAt;
	/** Weiches Einblenden der Namens-Pille neben dem Dock. */
	private static float tipAnim;
	private static int tipIndex = -1;
	private static final String MC_VERSION = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft")
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");

	public int px, py, pw, ph;
	/** Inhaltsflaeche rechts neben dem Dock. */
	public int cx, cy, cw, ch;

	/** Abstand zwischen Dock und Fenster. */
	private static final int DOCK_GAP = 8;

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
		f.pw = Math.min(Mth.clamp((int) (width * 0.92), 440, 1060), width - 10);
		f.ph = Math.min(Mth.clamp((int) (height * 0.9), 240, 620), height - 10);
		f.px = (width - f.pw) / 2;
		f.py = (height - f.ph) / 2;
		f.sideW = f.pw >= 600 ? 46 : 40; // schmales, schwebendes Dock
		f.cx = f.px + f.sideW + DOCK_GAP + 16;
		f.cy = f.py + 16;
		f.cw = f.pw - f.sideW - DOCK_GAP - 32;
		f.ch = f.ph - 30;
		f.fitSidebar();
		return f;
	}

	/** Linke Kante des grossen Fensters. */
	private int winX() {
		return px + sideW + DOCK_GAP;
	}

	/** Dock und Fenster: zwei getrennte Scheiben aus schwarzem Milchglas. */
	public void drawPanel(GuiGraphicsExtractor g) {
		// Fenster
		int wx = winX();
		Ui.glass(g, wx, py, px + pw - wx, ph, 16, Ui.GLASS);
		// feiner Akzent-Schimmer oben links im Fenster
		g.enableScissor(wx + 1, py + 1, px + pw - 1, py + ph - 1);
		Ui.glow(g, wx + 40, py - 20, 150, Ui.blue(0x16));
		g.disableScissor();
		// Dock
		Ui.glass(g, px, dockTop, sideW, dockBottom - dockTop, sideW / 2, Ui.GLASS_DENSE);
	}

	/** Breite des Docks. */
	public int sideW = 46;
	private final int[] navY = new int[NAV_IDS.length];
	/** Groesse eines Knopfs im Dock. */
	private int btn = 32;
	private int dockTop, dockBottom;
	private int logoY, profileY;

	private int btnX() {
		return px + (sideW - btn) / 2;
	}

	private int profileY() {
		return profileY;
	}

	/** Knoepfe in die Hoehe einpassen (erst kleiner, dann ohne Profil) und das Dock senkrecht mittig setzen. */
	private void fitSidebar() {
		for (int mode = 0; mode < 2; mode++) {
			showProfile = mode == 0;
			int avail = ph - 8;
			int fixed = 40 /* Logo */ + 10 /* Trenner */ + (showProfile ? 34 : 8);
			int step = Math.min(sideW - 12 + 6, (avail - fixed) / NAV_IDS.length);
			btn = Mth.clamp(step - 6, 16, sideW - 12);
			int gap = Math.max(3, Math.min(6, step - btn));
			int h = fixed + NAV_IDS.length * (btn + gap);
			if (h <= avail || mode == 1) {
				h = Math.min(h, ph);
				dockTop = py + (ph - h) / 2;
				dockBottom = dockTop + h;
				logoY = dockTop + 12;
				int y = dockTop + 40;
				for (int i = 0; i < NAV_IDS.length; i++) {
					if (i == GROUP_START[1]) {
						y += 10;
					}
					navY[i] = y;
					y += btn + gap;
				}
				profileY = dockBottom - 30;
				return;
			}
		}
	}

	/** Name der Seite unter der Maus (wird von drawOverlay neben dem Dock gezeichnet). */
	private int tipFor = -1;

	/**
	 * Dock: Logo oben, dann Symbol-Knoepfe (Client-Seiten, Trenner, Soziales), die aktive Seite ist eine blaue Kachel,
	 * die weich zur neuen Seite gleitet. Unten der eigene Kopf (Klick = Einstellungen).
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		// Logo in einer kleinen runden Scheibe
		int ls = sideW - 18;
		int lx = px + (sideW - ls) / 2;
		Ui.glow(g, px + sideW / 2, logoY + ls / 2, ls, Ui.blue(0x30));
		Ui.box(g, lx, logoY, ls, ls, ls / 2, 0x16FFFFFF, 0x26FFFFFF);
		ModIcons.draw(g, "logo", lx + (ls - 14) / 2, logoY + (ls - 14) / 2, 14, 0xFFFFFFFF);
		int bx = btnX();
		int sepY = navY[GROUP_START[1]] - 7;
		g.fill(px + 12, sepY, px + sideW - 12, sepY + 1, 0x1AFFFFFF);
		int target = -1;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (NAV_IDS[i] == page) {
				target = i;
			}
		}
		long now = System.currentTimeMillis();
		float dt = Math.min(0.1f, (now - selAnimAt) / 1000f);
		selAnimAt = now;
		if (target >= 0) {
			float ty = navY[target];
			if (selAnimY < 0 || Math.abs(selAnimY - ty) > 400) {
				selAnimY = ty;
			}
			selAnimY += (ty - selAnimY) * Math.min(1f, dt * 18f);
			if (Math.abs(selAnimY - ty) < 0.5f) {
				selAnimY = ty;
			}
			int sy = Math.round(selAnimY);
			int r = btn * 3 / 10;
			Ui.glow(g, bx + btn / 2, sy + btn / 2, btn, Ui.blue(0x46));
			Ui.fill(g, bx, sy, btn, btn, r, Ui.BLUE);
			Ui.sheen(g, bx, sy, btn, btn, r, 0x22);
			// kleine Markierung am Dock-Rand
			Ui.fill(g, px - 1, sy + btn / 2 - 5, 3, 10, 1, Ui.BLUE_HI);
		}
		int is = Math.max(9, btn / 2);
		tipFor = -1;
		for (int i = 0; i < NAV_IDS.length; i++) {
			int y = navY[i];
			boolean sel = NAV_IDS[i] == page;
			boolean hov = Ui.in(mx, my, bx, y, btn, btn);
			if (hov) {
				tipFor = i;
			}
			if (!sel && hov) {
				Ui.box(g, bx, y, btn, btn, btn * 3 / 10, 0x1CFFFFFF, 0x24FFFFFF);
			}
			int col = sel ? 0xFFFFFFFF : hov ? 0xFFFFFFFF : 0xFF8E8E96;
			Ui.icon(g, NAV_ICONS[i], bx + (btn - is) / 2, y + (btn - is) / 2, is, col);
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(10, (int) (Ui.width(font, n) * 0.7f) + 6);
				Ui.fill(g, bx + btn - bw + 3, y - 3, bw, 10, 5, 0xFFFF5A5F);
				Ui.textScaled(g, font, n, Ui.BOLD, bx + btn - bw + 6, y - 1, 0xFFFFFFFF, 0.7f);
			}
		}

		// eigenes Profil unten: Kopf in einer runden Kachel
		if (showProfile) {
			Minecraft mc = Minecraft.getInstance();
			String name = mc.getUser().getName();
			int by = profileY();
			int fs = Math.min(18, sideW - 22);
			boolean profHov = Ui.in(mx, my, px + (sideW - 20) / 2, by + 2, 20, 20);
			if (profHov) {
				tipFor = 100;
			}
			drawFace(g, font, mc, name, px + (sideW - fs) / 2, by + 4, fs);
			if (Plus.active() || Plus.owner()) {
				Ui.fill(g, px + (sideW + fs) / 2 - 4, by + 4 + fs - 4, 6, 6, 3, Ui.BLUE_HI);
			}
		}

		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, winX() + 16, py + ph - 12, 0xFFFF6B6B, 0.62f);
		}
		// Namens-Pille weich ein-/ausblenden
		if (tipFor >= 0) {
			if (tipFor != tipIndex) {
				tipIndex = tipFor;
				tipAnim = 0f;
			}
		}
		tipAnim += ((tipFor >= 0 ? 1f : 0f) - tipAnim) * Math.min(1f, dt * 20f);
		pendingTip = this;
	}

	/** Rahmen, dessen Namens-Pille im naechsten drawOverlay gezeichnet wird. */
	private static MenuFrame pendingTip;

	/**
	 * Zuletzt zeichnen (ueber dem Inhalt): Name des Dock-Symbols unter der Maus als kleine Glas-Pille rechts neben dem
	 * Dock. Bildschirme, die das nicht aufrufen, zeigen einfach keinen Namen.
	 */
	public void drawOverlay(GuiGraphicsExtractor g, Font font) {
		if (pendingTip != this || tipIndex < 0 || tipAnim < 0.05f) {
			return;
		}
		String name;
		int y;
		if (tipIndex == 100) {
			name = Minecraft.getInstance().getUser().getName() + "  ·  " + (Plus.owner() ? "Owner" : Plus.active() ? "JenoXx+" : "Fabric " + MC_VERSION);
			y = profileY() + 4;
		} else if (tipIndex < NAV_IDS.length) {
			name = NAV_NAMES[tipIndex];
			y = navY[tipIndex] + (btn - 16) / 2;
		} else {
			return;
		}
		float k = tipAnim;
		int tw = Ui.width(font, name, Ui.BOLD) + 16;
		int tx = px + sideW + 6 + Math.round((1f - k) * -6);
		Ui.shadow(g, tx, y, tw, 16, 8);
		Ui.box(g, tx, y, tw, 16, 8, Ui.fade(Ui.POPUP, k), Ui.fade(0x34FFFFFF, k));
		Ui.text(g, font, name, Ui.BOLD, tx + 8, y + 4, Ui.fade(0xFFFFFFFF, k));
	}

	/** Kopf des eigenen Skins (im Spiel), sonst ein runder Buchstabe. */
	static void drawFace(GuiGraphicsExtractor g, Font font, Minecraft mc, String name, int x, int y, int size) {
		Ui.fill(g, x - 2, y - 2, size + 4, size + 4, 6, 0x26FFFFFF);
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
		if (showProfile && Ui.in(mx, my, px + (sideW - 20) / 2, profileY() + 2, 20, 20)) {
			return NAV_SETTINGS;
		}
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, btnX() - 2, navY[i] - 2, btn + 4, btn + 4)) {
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
