package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gemeinsamer Rahmen des JenoXx-Menues im Mono-Design: ein deckendes Fenster mit kleinen Ecken, oben eine
 * Navigationsleiste (Logo, Seiten als Text-Reiter mit Unterstrich, rechts Hell/Dunkel-Schalter und eigener Kopf),
 * darunter die Inhaltsflaeche. Ist das Fenster schmal, zeigt die Leiste nur Symbole (Name erscheint beim Hovern).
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

	private static final String[] NAV_NAMES = {"Mods", "HUD Editor", "Waypoints", "To-Do", "Settings", "Friends", "Cosmetics", "MCStory"};
	private static final String[] NAV_ICONS = {"grid", "layout", "pin", "check", "gear", "friends", "shirt", "camera"};
	private static final int[] NAV_IDS = {NAV_MODS, NAV_HUD, NAV_WAYPOINTS, NAV_TODO, NAV_SETTINGS, NAV_FRIENDS, NAV_COSMETICS, NAV_STORY};
	/** Weich gleitender Unterstrich unter der aktiven Seite: {x, breite}. */
	private static float selX = -1, selW;
	private static long selAt;
	private static final String MC_VERSION = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft")
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");

	/** Hoehe der Navigationsleiste oben. */
	public static final int BAR = 34;

	public int px, py, pw, ph;
	/** Inhaltsflaeche unter der Leiste. */
	public int cx, cy, cw, ch;
	/** Breite des alten Docks (gibt es nicht mehr, bleibt fuer aeltere Aufrufe 0). */
	public int sideW = 0;

	/** Positionen der Reiter in der Leiste. */
	private final int[] navX = new int[NAV_IDS.length];
	private final int[] navW = new int[NAV_IDS.length];
	private boolean iconsOnly;
	private int themeX, profileX;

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
		f.pw = Math.min(Mth.clamp((int) (width * 0.9), 440, 1000), width - 10);
		f.ph = Math.min(Mth.clamp((int) (height * 0.9), 240, 620), height - 10);
		f.px = (width - f.pw) / 2;
		f.py = (height - f.ph) / 2;
		f.cx = f.px + 16;
		f.cy = f.py + BAR + 12;
		f.cw = f.pw - 32;
		f.ch = f.ph - BAR - 22;
		f.layoutBar(Minecraft.getInstance().font);
		return f;
	}

	/** Reiter nebeneinander setzen; passen die Namen nicht, nur Symbole. */
	private void layoutBar(Font font) {
		themeX = px + pw - 12 - 20 - 6 - 20;
		profileX = px + pw - 12 - 20;
		int start = px + 12 + 16 + 6 + Ui.width(font, "JenoXx", Ui.BOLD) + 18;
		int end = themeX - 10;
		int total = 0;
		for (String n : NAV_NAMES) {
			total += 9 + 5 + Ui.width(font, n) + 16;
		}
		iconsOnly = start + total > end;
		int x = start;
		for (int i = 0; i < NAV_IDS.length; i++) {
			int w = iconsOnly ? 22 : 9 + 5 + Ui.width(font, NAV_NAMES[i]) + 16;
			if (iconsOnly && start + NAV_IDS.length * 22 > end) {
				w = Math.max(16, (end - start) / NAV_IDS.length);
			}
			navX[i] = x;
			navW[i] = w;
			x += w;
		}
	}

	/** Fenster: eine deckende Flaeche mit feinem Rand, oben die Leiste mit Trennlinie. */
	public void drawPanel(GuiGraphicsExtractor g) {
		Ui.glass(g, px, py, pw, ph, 8, Ui.PANEL);
		g.enableScissor(px + 1, py + 1, px + pw - 1, py + BAR);
		Ui.fill(g, px + 1, py + 1, pw - 2, BAR + 8, 7, 0xFF111113);
		g.disableScissor();
		Ui.hline(g, px + 1, px + pw - 1, py + BAR, Ui.LINE);
	}

	/** Name unter der Maus (Symbol-Modus oder Kopf), wird in drawOverlay gezeichnet. */
	private static String tipText;
	private static int tipX, tipY;
	private static MenuFrame pendingTip;

	/**
	 * Leiste: Logo links, dann die Seiten als Text-Reiter (aktiv = helle Schrift + Unterstrich, der weich zur neuen
	 * Seite gleitet), rechts der Hell/Dunkel-Schalter und der eigene Kopf (Klick = Einstellungen).
	 */
	public void drawSidebar(GuiGraphicsExtractor g, Font font, int page, int category, int mx, int my) {
		int barY = py;
		int midY = barY + BAR / 2;
		// Logo + Name
		ModIcons.draw(g, "logo", px + 14, midY - 6, 12, 0xFFFFFFFF);
		Ui.text(g, font, "JenoXx", Ui.BOLD, px + 14 + 16, midY - 4, Ui.TEXT);
		int sep = navX[0] - 9;
		g.fill(sep, midY - 6, sep + 1, midY + 6, Ui.tone(0xFF2E2E33));

		tipText = null;
		int target = -1;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (NAV_IDS[i] == page) {
				target = i;
			}
		}
		long now = System.currentTimeMillis();
		float dt = Math.min(0.1f, (now - selAt) / 1000f);
		selAt = now;
		for (int i = 0; i < NAV_IDS.length; i++) {
			int x = navX[i], w = navW[i];
			boolean sel = i == target;
			boolean hov = Ui.in(mx, my, x, barY, w, BAR);
			int col = sel ? Ui.TEXT : hov ? 0xFFD0D0D4 : Ui.DIM;
			if (hov && !sel) {
				Ui.fill(g, x + 2, midY - 9, w - 4, 18, 4, 0xFF1D1D21);
			}
			if (iconsOnly) {
				int is = 10;
				Ui.icon(g, NAV_ICONS[i], x + (w - is) / 2, midY - is / 2, is, col);
				if (hov) {
					tipText = NAV_NAMES[i];
					tipX = x + w / 2;
					tipY = barY + BAR + 4;
				}
			} else {
				Ui.icon(g, NAV_ICONS[i], x + 8, midY - 5, 9, col);
				Ui.text(g, font, NAV_NAMES[i], sel ? Ui.BOLD : Ui.REG, x + 8 + 9 + 5, midY - 4, col);
			}
			if (NAV_IDS[i] == NAV_FRIENDS && FriendClient.unread() > 0) {
				String n = String.valueOf(Math.min(99, FriendClient.unread()));
				int bw = Math.max(9, (int) (Ui.width(font, n) * 0.65f) + 5);
				int bx = x + w - bw - 2;
				Ui.fill(g, bx, midY - 10, bw, 9, 2, Ui.RED);
				Ui.textScaled(g, font, n, Ui.BOLD, bx + 2.5f, midY - 8.5f, 0xFFFFFFFF, 0.65f);
			}
		}
		// Unterstrich unter dem aktiven Reiter (gleitet weich)
		if (target >= 0) {
			float tx = navX[target] + 6, tw = navW[target] - 12;
			if (selX < 0 || Math.abs(selX - tx) > 600) {
				selX = tx;
				selW = tw;
			}
			float k = Math.min(1f, dt * 16f);
			selX += (tx - selX) * k;
			selW += (tw - selW) * k;
			g.fill(Math.round(selX), barY + BAR - 2, Math.round(selX + selW), barY + BAR, Ui.tone(Ui.WHITE));
		}

		// Hell/Dunkel-Schalter
		boolean light = Settings.CL_THEME.get() == 1;
		boolean th = Ui.in(mx, my, themeX, midY - 10, 20, 20);
		Ui.box(g, themeX, midY - 10, 20, 20, 4, th ? 0xFF242428 : 0xFF1A1A1D, th ? 0xFF45454C : 0xFF2C2C31);
		Ui.themeIcon(g, themeX + 5, midY - 5, 10, th ? 0xFFFFFFFF : 0xFFC8C8CC, !light);
		if (th) {
			tipText = light ? "Dark mode" : "Light mode";
			tipX = themeX + 10;
			tipY = barY + BAR + 4;
		}
		// eigener Kopf
		Minecraft mc = Minecraft.getInstance();
		String name = mc.getUser().getName();
		boolean ph2 = Ui.in(mx, my, profileX, midY - 10, 20, 20);
		drawFace(g, font, mc, name, profileX + 2, midY - 8, 16);
		if (ph2) {
			tipText = name + "  ·  " + (Plus.owner() ? "Owner" : Plus.active() ? "JenoXx+" : "Fabric " + MC_VERSION);
			tipX = profileX + 10;
			tipY = barY + BAR + 4;
		}
		if (Plus.active() || Plus.owner()) {
			Ui.fill(g, profileX + 15, midY + 4, 5, 5, 2, Ui.GREEN);
		}
		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, px + 16, py + ph - 12, 0xFFFF6B6B, 0.62f);
		}
		pendingTip = this;
	}

	/** Zuletzt zeichnen (ueber dem Inhalt): kleiner Hinweis mit dem Namen unter der Leiste. */
	public void drawOverlay(GuiGraphicsExtractor g, Font font) {
		if (pendingTip != this || tipText == null) {
			return;
		}
		int tw = Ui.width(font, tipText, Ui.BOLD) + 12;
		int tx = Mth.clamp(tipX - tw / 2, px + 4, px + pw - 4 - tw);
		Ui.shadow(g, tx, tipY, tw, 15, 3);
		Ui.box(g, tx, tipY, tw, 15, 3, Ui.WHITE, 0);
		Ui.text(g, font, tipText, Ui.BOLD, tx + 6, tipY + 4, Ui.INK);
	}

	/** Kopf des eigenen Skins (im Spiel), sonst ein Quadrat mit Anfangsbuchstabe. */
	static void drawFace(GuiGraphicsExtractor g, Font font, Minecraft mc, String name, int x, int y, int size) {
		Ui.fill(g, x - 1, y - 1, size + 2, size + 2, 3, 0xFF2C2C31);
		var conn = mc.getConnection();
		var info = conn != null && mc.player != null ? conn.getPlayerInfo(mc.player.getUUID()) : null;
		if (info != null) {
			net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
			return;
		}
		Ui.fill(g, x, y, size, size, 2, Ui.WHITE);
		String l = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
		float sc = size / 12f;
		Ui.textScaled(g, font, l, Ui.BOLD, x + size / 2f - Ui.width(font, l, Ui.BOLD) * sc / 2f, y + size / 2f - 4 * sc, Ui.INK, sc);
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

	/**
	 * Was wurde in der Leiste angeklickt? 0 = nichts, sonst NAV_*. Der Hell/Dunkel-Schalter wird hier direkt
	 * umgeschaltet (gibt 0 zurueck, die Seite bleibt).
	 */
	public int sidebarHit(double mx, double my) {
		int midY = py + BAR / 2;
		if (Ui.in(mx, my, themeX, midY - 10, 20, 20)) {
			click();
			Settings.CL_THEME.set(Settings.CL_THEME.get() == 1 ? 0 : 1);
			Settings.save();
			return 0;
		}
		if (Ui.in(mx, my, profileX, midY - 10, 20, 20)) {
			return NAV_SETTINGS;
		}
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (Ui.in(mx, my, navX[i], py, navW[i], BAR)) {
				return NAV_IDS[i];
			}
		}
		return 0;
	}

	/** Navigation aus der Leiste (gemeinsam fuer alle Menue-Bildschirme). */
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
		Ui.textScaled(g, font, title, Ui.BOLD, x, cy + 1, Ui.TEXT, 1.5f);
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
