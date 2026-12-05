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
		f.pw = Math.min(Mth.clamp((int) (width * 0.86), 460, 860), width - 12);
		f.ph = Math.min(Mth.clamp((int) (height * 0.84), 270, 520), height - 12);
		f.px = (width - f.pw) / 2;
		f.py = (height - f.ph) / 2;
		f.cx = f.px + SIDE_W + 18;
		f.cy = f.py + 16;
		f.cw = f.pw - SIDE_W - 36;
		f.ch = f.ph - 30;
		f.fitSidebar();
		return f;
	}

	/** Hintergrund (weichgezeichnet im Spiel) + Panel + Schimmer + Seitenleiste. */
	public void drawPanel(GuiGraphicsExtractor g) {
		// beta.70: durchscheinendes Glas - die (weichgezeichnete) Welt schimmert durch
		Ui.shadow(g, px, py, pw, ph, 18);
		Ui.fill(g, px, py, pw, ph, 18, 0xCC0A0C12);
		g.enableScissor(px, py, px + pw, py + ph);
		Ui.glow(g, px + pw * 3 / 5, py - 40, 230, Ui.blue(0x12));
		Ui.glow(g, px + 40, py + ph + 20, 170, Ui.blue(0x0E));
		g.disableScissor();
		// Seitenleiste etwas dunkler, durchgehende feine Trennlinie
		g.enableScissor(px, py, px + SIDE_W, py + ph);
		Ui.fill(g, px, py, SIDE_W + 24, ph, 18, 0x30000000);
		g.disableScissor();
		g.fill(px + SIDE_W, py + 1, px + SIDE_W + 1, py + ph - 1, 0x14FFFFFF);
		g.fill(px + 20, py, px + pw - 20, py + 1, 0x18FFFFFF);
		Ui.ring(g, px, py, pw, ph, 18, 0x24FFFFFF);
	}

	/** Seitenleiste in die Panel-Hoehe einpassen: erst Profil weglassen, dann enger, dann ohne Gruppen-Titel. */
	private void fitSidebar() {
		int n = NAV_IDS.length;
		int avail = ph - 52 - 8;
		if (GROUPS.length * 22 + 8 + n * 24 + 48 <= avail) {
			return;
		}
		if (GROUPS.length * 17 + 8 + n * 22 + 48 <= avail) {
			groupH = 17;
			navStep = 22;
			navH = 20;
			return;
		}
		showProfile = false;
		groupH = 17;
		navStep = 22;
		navH = 20;
		if (GROUPS.length * 17 + 8 + n * 22 <= avail) {
			return;
		}
		groupH = 13;
		navStep = Math.max(15, (avail - GROUPS.length * groupH - 4) / n);
		if (navStep < 17) {
			groupH = 0;
			navStep = Math.max(15, Math.min(20, (avail - 4) / n));
		}
		navH = navStep - 2;
	}

	private int navY(int i) {
		int groups = 0;
		for (int gi = 0; gi < GROUP_START.length; gi++) {
			if (GROUP_START[gi] <= i) {
				groups++;
			}
		}
		return py + 52 + groups * groupH + i * navStep + (groups > 1 ? 8 : 0);
	}

	/**
	 * Zeichnet die Seitenleiste: Marke, Seiten in Gruppen (aktive Seite mit gleitender Markierung) und unten das eigene Profil.
	 * @param page     aktive Seite (NAV_*)
	 * @param category wird nicht mehr in der Seitenleiste gezeigt (Kategorien sind Reiter ueber den Mods)
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		// Marke: Logo + JENOXX (dick, Akzent) / CLIENT (duenn)
		Ui.glow(g, px + 27, py + 27, 30, Ui.blue(0x40));
		ModIcons.draw(g, "logo", px + 16, py + 16, 22, 0xFFFFFFFF);
		Ui.glow(g, px + 76, py + 22, 40, Ui.blue(0x14));
		Ui.spaced(g, font, "JENOXX", Ui.BOLD, px + 45, py + 15, Ui.BLUE_TEXT, 1.6f, 1.12f);
		Ui.spaced(g, font, "CLIENT", Ui.LIGHT, px + 45, py + 28, 0xFF8E99AE, 1.7f, 0.68f);

		int x = px + 10;
		int w = SIDE_W - 20;
		for (int gi = 0; gi < GROUPS.length && groupH > 0; gi++) {
			int gy = navY(GROUP_START[gi]) - groupH + 6;
			if (gi > 0) {
				g.fill(px + 12, gy - 7, px + SIDE_W - 12, gy - 6, 0x12FFFFFF);
			}
			Ui.spaced(g, font, GROUPS[gi], Ui.BOLD, x + 6, gy + 1, Ui.MUTE, 0.9f, 0.62f);
			Ui.icon(g, "chevron_down", x + w - 14, gy, 7, 0x50FFFFFF);
		}
		// gleitende Markierung: feines Glas + Akzent-Strich links
		int target = -1;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (NAV_IDS[i] == page) {
				target = navY(i);
			}
		}
		if (target >= 0) {
			long now = System.currentTimeMillis();
			if (selAnimY < 0 || Math.abs(selAnimY - target) > 400) {
				selAnimY = target;
			}
			float dt = Math.min(0.1f, (now - selAnimAt) / 1000f);
			selAnimAt = now;
			selAnimY += (target - selAnimY) * Math.min(1f, dt * 18f);
			if (Math.abs(selAnimY - target) < 0.5f) {
				selAnimY = target;
			}
			int sy = Math.round(selAnimY);
			Ui.box(g, x, sy, w, navH, 8, 0x16FFFFFF, 0x20FFFFFF);
			Ui.glow(g, x + 2, sy + navH / 2, 16, Ui.blue(0x50));
			Ui.fill(g, x, sy + 5, 3, navH - 10, 1, Ui.BLUE);
		}
		for (int i = 0; i < NAV_IDS.length; i++) {
			int y = navY(i);
			boolean sel = NAV_IDS[i] == page;
			boolean hov = Ui.in(mx, my, x, y, w, navH);
			if (!sel && hov) {
				Ui.fill(g, x, y, w, navH, 8, 0x0BFFFFFF);
			}
			Ui.icon(g, NAV_ICONS[i], x + 10, y + (navH - 11) / 2, 11, sel ? Ui.BLUE_TEXT : hov ? 0xFFFFFFFF : Ui.DIM);
			Ui.text(g, font, NAV_NAMES[i], Ui.REG, x + 28, y + (navH - 8) / 2, sel || hov ? 0xFFFFFFFF : Ui.DIM);
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(12, Ui.width(font, n) + 6);
				Ui.fill(g, x + w - bw - 6, y + (navH - 12) / 2, bw, 12, 6, Ui.BLUE);
				Ui.center(g, font, n, x + w - 6 - bw / 2, y + (navH - 8) / 2, 0xFFFFFFFF);
			}
		}

		// eigenes Profil unten als kleine Glas-Karte
		int cardY = py + ph - 42;
		if (showProfile && cardY > navY(NAV_IDS.length - 1) + navH + 6) {
			Minecraft mc = Minecraft.getInstance();
			String name = mc.getUser().getName();
			Ui.box(g, x, cardY, w, 32, 9, 0x0CFFFFFF, 0x16FFFFFF);
			drawFace(g, font, mc, name, x + 6, cardY + 6, 20);
			Ui.text(g, font, Ui.fit(font, name, w - 38), Ui.BOLD, x + 32, cardY + 7, 0xFFFFFFFF);
			String sub = Plus.owner() ? "Owner" : Plus.active() ? "JenoXx+" : "Minecraft " + MC_VERSION;
			Ui.textScaled(g, font, sub, Ui.REG, x + 32, cardY + 18, Plus.active() || Plus.owner() ? Ui.BLUE_TEXT : Ui.MUTE, 0.75f);
		}

		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, x + 4, py + ph - 50, 0xFFFF6B6B, 0.75f);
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
		int x = px + 10;
		int w = SIDE_W - 20;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, x, navY(i), w, navH)) {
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
