package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * JenoXx Mod-Menue (beta.74): Vollbild ohne Fenster. Oben eine Leiste mit Marke, Seiten und Profil, mittig Suche und
 * Kategorie-Chips, darunter ein App-Raster aus runden Kacheln (an = Akzentfarbe). Klick schaltet um, Rechtsklick oeffnet
 * die Einstellungen, Mittelklick oder Stern merkt Favoriten.
 */
public class ModMenuScreen extends Screen {
	/** Menue wird auf eine feste Groesse skaliert (wirkt wie GUI-Groesse 2). */
	float uiScale = 1f;
	int vw, vh;

	public static final int TAB_MODS = 0;
	public static final int TAB_WAYPOINTS = 1;
	public static final int TAB_TODO = 2;
	private static final int TILE_H = 32;
	private static final int CARD_H = 74;
	private static final int GAP = 6;
	private static final int HEAD = 28;
	private static final int FOOT_H = 12;

	/** Reiter ueber den Mods: Index in TAB_NAMES; bei TAB_CAT -1 = Favoriten, -2 = nur eingeschaltete. */
	private static final String[] TAB_NAMES = {"All", "Enabled", "Favorites", "HUD", "Camera", "Visual", "Gameplay"};
	private static final int[] TAB_CAT = {ModIcons.CAT_ALL, -2, -1, ModIcons.CAT_HUD, ModIcons.CAT_CAMERA, ModIcons.CAT_VISUAL, ModIcons.CAT_GAMEPLAY};

	/** Zuletzt geoeffnete Seite / Kategorie (bleibt beim Wiederoeffnen erhalten). */
	static int tab = TAB_MODS;
	static int category = ModIcons.CAT_ALL;
	static boolean favorites = false;
	static boolean enabledOnly = false;

	private final Screen parent;
	private String searchText = "";
	private boolean searchFocused = false;
	private int scroll = 0;
	private float scrollAnim = 0;
	private boolean dragBar = false;
	private int dragGrab = 0;
	private WaypointsTab waypointsTab;
	private ToDoTab todoTab;

	/** Animationen: Einblenden der Karten, An/Aus-Farbe und Hover je Modul, Reiter-Linie. */
	private long shownAt = System.currentTimeMillis();
	private long lastFrame = System.currentTimeMillis();
	private final Map<ClientModule, float[]> anim = new HashMap<>();
	private ClientModule hovered;

	MenuFrame f;
	int listX, listY, listW, listH;

	public ModMenuScreen(Screen parent) {
		super(Component.literal("JenoXx Client"));
		this.parent = parent;
	}

	/** Oeffnet das Menue direkt auf einer Seite / Kategorie. */
	public static void open(Screen parent, int page, int cat) {
		tab = page;
		if (cat >= 0) {
			category = cat;
			favorites = false;
			enabledOnly = false;
		}
		net.minecraft.client.Minecraft.getInstance().setScreen(new ModMenuScreen(parent));
	}

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		vw = (int) (width / uiScale);
		vh = (int) (height / uiScale);
		layoutFrame();
		listX = f.cx;
		listW = f.cw;
		listY = f.cy + HEAD + 6;
		listH = f.py + f.ph - 12 - listY;
		layoutColumns();
		if (waypointsTab == null) {
			waypointsTab = new WaypointsTab(this);
		}
		if (todoTab == null) {
			todoTab = new ToDoTab(this);
		}
	}

	// ---- Favoriten / Ansicht ----

	static Set<String> favs() {
		Set<String> out = new LinkedHashSet<>();
		for (String s : Settings.CL_FAVORITES.getText().split(",")) {
			if (!s.isBlank()) {
				out.add(s.trim());
			}
		}
		return out;
	}

	static boolean isFav(ClientModule m) {
		return favs().contains(m.id);
	}

	static void toggleFav(ClientModule m) {
		Set<String> s = favs();
		if (!s.remove(m.id)) {
			s.add(m.id);
		}
		Settings.CL_FAVORITES.setText(String.join(",", s));
		Settings.save();
	}

	private static boolean grid() {
		return !"list".equals(Settings.CL_MENU_VIEW.getText());
	}

	private List<ClientModule> filtered() {
		String q = searchText.trim().toLowerCase(Locale.ROOT);
		Set<String> fav = favs();
		List<ClientModule> out = new ArrayList<>();
		for (ClientModule m : ClientModule.ALL) {
			if (m.menuHidden) {
				continue;
			}
			if (q.isEmpty()) {
				if (favorites && !fav.contains(m.id) || enabledOnly && !m.enabled) {
					continue;
				}
				if (!favorites && !enabledOnly && category != ModIcons.CAT_ALL && ModIcons.categoryOf(m.id) != category) {
					continue;
				}
			}
			// Suche: ueber alle Kategorien, auch in der Beschreibung
			if (q.isEmpty() || m.name.toLowerCase(Locale.ROOT).contains(q)
					|| (m.description != null && m.description.toLowerCase(Locale.ROOT).contains(q))) {
				out.add(m);
			}
		}
		if (q.isEmpty() && sort == 1) {
			out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
		} else if (q.isEmpty() && sort == 2) {
			out.sort((a, b) -> Boolean.compare(!a.enabled, !b.enabled));
		}
		if (!q.isEmpty()) {
			out.sort((a, b) -> Boolean.compare(!a.name.toLowerCase(Locale.ROOT).contains(q), !b.name.toLowerCase(Locale.ROOT).contains(q)));
		}
		return out;
	}

	private int tabIndex() {
		if (enabledOnly) {
			return 1;
		}
		if (favorites) {
			return 2;
		}
		for (int i = 0; i < TAB_CAT.length; i++) {
			if (TAB_CAT[i] == category) {
				return i;
			}
		}
		return 0;
	}

	private int tabCount(int i) {
		if (TAB_CAT[i] == -2) {
			int n = 0;
			for (ClientModule m : ClientModule.ALL) {
				if (!m.menuHidden && m.enabled) {
					n++;
				}
			}
			return n;
		}
		return TAB_CAT[i] < 0 ? favs().size() : MenuFrame.count(TAB_CAT[i]);
	}

	// ---- Raster ----

	/**
	 * beta.74: komplett neu - kein Fenster und keine Seitenleiste mehr. Oben eine Leiste ueber die ganze Breite
	 * (Marke, Seiten, Profil), darunter mittig Suche und Kategorie-Chips, dann ein App-Raster: jeder Mod ist eine
	 * runde Kachel mit Symbol, eingeschaltet in der Akzentfarbe mit Leuchten. Klick schaltet um, Rechtsklick oeffnet
	 * die Einstellungen, Mittelklick merkt Favoriten. Unten zeigt eine Info-Leiste den Mod unter der Maus.
	 */
	static final int TOP = 34;
	private static final int CELL_W = 80;
	private static final int CELL_H = 80;
	private static final int TILE = 44;
	private static final String[] SORT_NAMES = {"Default", "A-Z", "Active"};
	private static final String[] NAV_NAMES = {"Mods", "HUD Editor", "Waypoints", "To-Do", "Settings", "Friends", "Cosmetics", "MCStory"};
	private static final String[] NAV_ICONS = {"grid", "layout", "pin", "check", "gear", "friends", "shirt", "camera"};
	private static final int[] NAV_IDS = {MenuFrame.NAV_MODS, MenuFrame.NAV_HUD, MenuFrame.NAV_WAYPOINTS, MenuFrame.NAV_TODO,
			MenuFrame.NAV_SETTINGS, MenuFrame.NAV_FRIENDS, MenuFrame.NAV_COSMETICS, MenuFrame.NAV_STORY};
	static int sort = 0;
	private int gx, gw;
	private final int[] navXs = new int[NAV_IDS.length];
	private final int[] navWs = new int[NAV_IDS.length];
	private boolean navLabels = true;
	private float navPill = -1, navPillW = 0;
	private final int[] chipXs = new int[TAB_NAMES.length];
	private final int[] chipWs = new int[TAB_NAMES.length];
	private boolean chipCounts = true;
	private float chipPill = -1, chipPillW = 0;

	private boolean compact() {
		return vh < 300;
	}

	/** Rahmen fuer Wegpunkte / To-Do: mittige Flaeche unter der oberen Leiste. */
	private void layoutFrame() {
		f = new MenuFrame();
		f.pw = Math.min(780, vw - 24);
		f.px = (vw - f.pw) / 2;
		f.py = TOP + 10;
		f.ph = vh - f.py - 10;
		f.sideW = 0;
		f.cx = f.px + 16;
		f.cy = f.py + 14;
		f.cw = f.pw - 32;
		f.ch = f.ph - 28;
	}

	private void layoutColumns() {
		int cols = Math.max(1, Math.min(vw - 48, 960) / CELL_W);
		gw = cols * CELL_W;
		gx = (vw - gw) / 2;
	}

	private int columns() {
		return Math.max(1, gw / CELL_W);
	}

	private int searchY() { return compact() ? TOP + 8 : TOP + 16; }
	private int searchH() { return compact() ? 18 : 22; }
	private int tabY() { return searchY() + searchH() + (compact() ? 6 : 10); }
	private int gridY() { return tabY() + 16 + (compact() ? 4 : 10); }
	private int gridH() { return vh - 20 - gridY(); }

	private int tileX(int i) {
		return gx + (i % columns()) * CELL_W;
	}

	/** Oberkante der Kachel (darueber 6 Pixel Luft fuer Abzeichen und Anheben). */
	private int tileY(int i) {
		return gridY() + 7 + (i / columns()) * CELL_H - Math.round(scrollAnim);
	}

	private int contentH(int count) {
		int rows = (count + columns() - 1) / columns();
		return rows == 0 ? 0 : rows * CELL_H + 4;
	}

	private int maxScroll(int count) {
		return Math.max(0, contentH(count) - gridH());
	}

	static boolean in(double mx, double my, int x, int y, int w, int h) {
		return Ui.in(mx, my, x, y, w, h);
	}

	private boolean inList(double mx, double my) {
		return in(mx, my, gx - 4, gridY(), gw + 8, gridH());
	}

	private int barX() {
		return Math.min(vw - 8, gx + gw + 6);
	}

	/** Trefferflaeche einer Kachel samt Name. */
	private boolean inCell(double mx, double my, int x, int y) {
		return in(mx, my, x + 6, y - 3, CELL_W - 12, TILE + 22);
	}

	private int tileLeft(int x) { return x + (CELL_W - TILE) / 2; }
	private int starX(int x) { return tileLeft(x) - 5; }
	private int gearX(int x) { return tileLeft(x) + TILE - 9; }
	private int badgeY(int y) { return y - 5; }

	private int closeX() { return vw - 28; }
	private int faceX() { return closeX() - 24; }
	private int searchW() { return Math.min(compact() ? 200 : 270, vw - 150); }
	private int searchX() { return (vw - searchW()) / 2; }
	private int sortW() { return Ui.width(font, SORT_NAMES[sort]) + 26; }
	private int sortX() { return searchX() + searchW() + 6; }

	/** Seiten oben: mit Namen, wenn Platz ist, sonst nur Symbole. */
	private void layoutNav() {
		int left = vw >= 520 ? 104 : 34;
		int right = faceX() - 10;
		for (int pass = 0; pass < 2; pass++) {
			navLabels = pass == 0;
			int total = 0;
			for (int i = 0; i < NAV_IDS.length; i++) {
				navWs[i] = navLabels ? Ui.width(font, NAV_NAMES[i]) + 30 : 22;
				total += navWs[i] + (i == 4 ? 15 : 2);
			}
			total -= 2;
			int x = Math.max(left, (vw - total) / 2);
			if (x + total > right && pass == 0) {
				continue;
			}
			for (int i = 0; i < NAV_IDS.length; i++) {
				navXs[i] = x;
				x += navWs[i] + (i == 4 ? 15 : 2);
			}
			return;
		}
	}

	private int navHit(double mx, double my) {
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (in(mx, my, navXs[i], 7, navWs[i], 20)) {
				return NAV_IDS[i];
			}
		}
		return 0;
	}

	/** Kategorie-Chips mittig; ohne Anzahl, wenn es zu eng wird. */
	private void layoutTabs() {
		for (int pass = 0; pass < 2; pass++) {
			chipCounts = pass == 0;
			int total = 0;
			for (int i = 0; i < TAB_NAMES.length; i++) {
				chipWs[i] = Ui.width(font, TAB_NAMES[i]) + 16 + (chipCounts ? (int) (Ui.width(font, String.valueOf(tabCount(i))) * 0.7f) + 5 : 0);
				total += chipWs[i] + 5;
			}
			total -= 5;
			if (total > vw - 24 && pass == 0) {
				continue;
			}
			int x = (vw - total) / 2;
			for (int i = 0; i < TAB_NAMES.length; i++) {
				chipXs[i] = x;
				x += chipWs[i] + 5;
			}
			return;
		}
	}

	private int tabHit(double mx, double my) {
		for (int i = 0; i < TAB_NAMES.length; i++) {
			if (in(mx, my, chipXs[i], tabY(), chipWs[i], 16)) {
				return i;
			}
		}
		return -1;
	}

	private void selectTab(int i) {
		favorites = TAB_CAT[i] == -1;
		enabledOnly = TAB_CAT[i] == -2;
		if (TAB_CAT[i] >= 0) {
			category = TAB_CAT[i];
		}
		searchText = "";
		searchFocused = false;
		resetAnim();
	}

	private void resetAnim() {
		shownAt = System.currentTimeMillis();
		scroll = 0;
		scrollAnim = 0;
	}

	// ---- Zeichnen ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			extractBlurredBackground(g);
			g.fill(0, 0, width, height, 0x40000000);
		} else {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		g.pose().pushMatrix();
		g.pose().scale(uiScale, uiScale);
		renderScaled(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale), partialTick);
		g.pose().popMatrix();
	}

	/** Inhalt in Menue-Koordinaten (unabhaengig von der GUI-Groesse). */
	private void renderScaled(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		long now = System.currentTimeMillis();
		float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;
		g.fill(0, 0, vw, vh, 0xB0050608);
		boolean popup = tab == TAB_WAYPOINTS && waypointsTab.blocksHover();
		int page = tab == TAB_MODS ? MenuFrame.NAV_MODS : tab == TAB_TODO ? MenuFrame.NAV_TODO : MenuFrame.NAV_WAYPOINTS;
		renderTopBar(g, page, popup ? -1 : mouseX, popup ? -1 : mouseY, dt);
		if (tab == TAB_WAYPOINTS || tab == TAB_TODO) {
			Ui.shadow(g, f.px, f.py, f.pw, f.ph, 12);
			Ui.box(g, f.px, f.py, f.pw, f.ph, 12, 0xF40D0E11, 0xFF202328);
			if (tab == TAB_WAYPOINTS) {
				waypointsTab.render(g, mouseX, mouseY);
			} else {
				todoTab.render(g, mouseX, mouseY);
			}
			return;
		}

		List<ClientModule> mods = filtered();
		renderSearch(g, mouseX, mouseY);
		renderTabs(g, mouseX, mouseY, dt);

		scroll = Mth.clamp(scroll, 0, maxScroll(mods.size()));
		scrollAnim += (scroll - scrollAnim) * Math.min(1f, dt * 16f);
		if (Math.abs(scrollAnim - scroll) < 0.5f) {
			scrollAnim = scroll;
		}
		if (mods.isEmpty()) {
			int cy = gridY() + gridH() / 2 - 10;
			boolean favEmpty = favorites && searchText.isBlank();
			Ui.box(g, vw / 2 - 18, cy - 44, 36, 36, 12, 0xFF141619, 0xFF26292F);
			Ui.icon(g, favEmpty ? "star" : "search", vw / 2 - 7, cy - 33, 14, 0x80FFFFFF);
			Ui.center(g, font, favEmpty ? "No favorites yet" : enabledOnly && searchText.isBlank() ? "No mods enabled" : "No mods found", vw / 2, cy, Ui.TEXT);
			if (favEmpty) {
				Ui.center(g, font, "Middle-click a mod or use its star to pin it here.", vw / 2, cy + 12, Ui.MUTE);
			}
		}
		hovered = null;
		g.enableScissor(gx - 4, gridY(), gx + gw + 4, gridY() + gridH());
		boolean canHover = inList(mouseX, mouseY) && !dragBar;
		for (int i = 0; i < mods.size(); i++) {
			ClientModule m = mods.get(i);
			int x = tileX(i);
			int y = tileY(i);
			float[] a = anim.computeIfAbsent(m, k -> new float[]{k.enabled ? 1 : 0, 0});
			boolean hov = canHover && inCell(mouseX, mouseY, x, y);
			if (hov) {
				hovered = m;
			}
			a[0] += ((m.enabled ? 1 : 0) - a[0]) * Math.min(1f, dt * 14f);
			a[1] += ((hov ? 1 : 0) - a[1]) * Math.min(1f, dt * 18f);
			if (y + CELL_H < gridY() || y - 8 > gridY() + gridH()) {
				continue;
			}
			// Kacheln steigen nacheinander auf
			float t = Mth.clamp((now - shownAt - Math.min(i, 40) * 8) / 200f, 0f, 1f);
			float e = 1f - (1f - t) * (1f - t);
			renderApp(g, m, x, y + Math.round((1f - e) * 10), canHover ? mouseX : -1, mouseY, a, e);
		}
		g.disableScissor();
		int max = maxScroll(mods.size());
		if (max > 0) {
			Ui.scrollbar(g, barX(), gridY(), gridH(), contentH(mods.size()), gridH(), Math.round(scrollAnim),
					dragBar || in(mouseX, mouseY, barX() - 3, gridY(), 10, gridH()));
		}
		renderInfo(g, mods);
	}

	/** Obere Leiste ueber die ganze Breite: Marke, Seiten (aktive in einer gleitenden Akzent-Pille), Profil, Schliessen. */
	private void renderTopBar(GuiGraphicsExtractor g, int page, int mouseX, int mouseY, float dt) {
		g.fill(0, 0, vw, TOP, 0xE608090B);
		g.fill(0, TOP, vw, TOP + 1, 0x14FFFFFF);
		// Marke
		ModIcons.draw(g, "logo", 12, 10, 14, 0xFFFFFFFF);
		if (vw >= 520) {
			Ui.spaced(g, font, "JENOXX", Ui.BOLD, 31, 13, 0xFFFFFFFF, 1.8f, 1.0f);
		}
		// Seiten
		layoutNav();
		int sel = -1;
		for (int i = 0; i < NAV_IDS.length; i++) {
			if (NAV_IDS[i] == page) {
				sel = i;
			}
		}
		if (sel >= 0) {
			if (navPill < 0) {
				navPill = navXs[sel];
				navPillW = navWs[sel];
			}
			float k = Math.min(1f, dt * 16f);
			navPill += (navXs[sel] - navPill) * k;
			navPillW += (navWs[sel] - navPillW) * k;
			Ui.box(g, Math.round(navPill), 7, Math.round(navPillW), 20, 10, Ui.blue(0x30), Ui.blue(0x60));
		}
		g.fill(navXs[4] + navWs[4] + 7, 12, navXs[4] + navWs[4] + 8, 22, 0x1CFFFFFF);
		for (int i = 0; i < NAV_IDS.length; i++) {
			boolean on = i == sel;
			boolean hov = in(mouseX, mouseY, navXs[i], 7, navWs[i], 20);
			int col = on ? 0xFFFFFFFF : hov ? 0xFFDDE1E7 : 0xFF7A808B;
			if (navLabels) {
				Ui.icon(g, NAV_ICONS[i], navXs[i] + 10, 13, 9, on ? Ui.BLUE_TEXT : col);
				Ui.text(g, font, NAV_NAMES[i], on ? Ui.BOLD : Ui.REG, navXs[i] + 23, 13, col);
			} else {
				Ui.icon(g, NAV_ICONS[i], navXs[i] + 6, 12, 10, on ? Ui.BLUE_TEXT : col);
			}
			if (NAV_IDS[i] == MenuFrame.NAV_FRIENDS && FriendClient.unread() > 0) {
				Ui.fill(g, navXs[i] + navWs[i] - 7, 8, 5, 5, 2, 0xFFFF5A5F);
			}
		}
		// Profil und Schliessen
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		MenuFrame.drawFace(g, font, mc, mc.getUser().getName(), faceX(), 9, 16);
		if (Plus.active() || Plus.owner()) {
			Ui.fill(g, faceX() + 12, 21, 6, 6, 3, Ui.BLUE_HI);
		}
		int cx = closeX();
		boolean hc = in(mouseX, mouseY, cx, 7, 20, 20);
		Ui.box(g, cx, 7, 20, 20, 10, hc ? 0xFFD2494F : 0x10FFFFFF, hc ? 0xFFD2494F : 0x24FFFFFF);
		Ui.icon(g, "close", cx + 6, 13, 8, hc ? 0xFFFFFFFF : Ui.DIM);
		if (!Hooks.configOk) {
			Ui.textScaled(g, font, "Mixin config missing!", Ui.BOLD, 12, TOP + 4, 0xFFFF6B6B, 0.62f);
		}
	}

	/** Suche als grosse runde Pille in der Mitte, rechts daneben die Sortierung. */
	private void renderSearch(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int sx = searchX();
		int sy = searchY();
		int sw = searchW();
		int sh = searchH();
		boolean hov = in(mouseX, mouseY, sx, sy, sw, sh);
		Ui.box(g, sx, sy, sw, sh, sh / 2, searchFocused ? 0xFF0E0F12 : hov ? 0xFF1B1D22 : 0xFF141619,
				searchFocused ? Ui.BLUE : hov ? 0xFF383B43 : 0xFF292C33);
		int ty = sy + (sh - 8) / 2 + 1;
		Ui.icon(g, "search", sx + 10, sy + (sh - 9) / 2, 9, searchFocused ? 0xFFFFFFFF : 0xFF6E7480);
		if (searchText.isEmpty() && !searchFocused) {
			Ui.text(g, font, "Search " + ClientModule.ALL.stream().filter(m -> !m.menuHidden).count() + " mods", sx + 25, ty, 0xFF6E7480);
			if (sw >= 200) {
				String k = "Ctrl F";
				int kw = (int) (Ui.width(font, k) * 0.68f) + 10;
				Ui.box(g, sx + sw - kw - 6, sy + (sh - 11) / 2, kw, 11, 5, 0xFF1E2025, 0xFF2F323A);
				Ui.textScaled(g, font, k, Ui.REG, sx + sw - kw - 1, sy + (sh - 11) / 2 + 2.6f, Ui.MUTE, 0.68f);
			}
		} else {
			String shown = searchText;
			while (Ui.width(font, shown) > sw - 36 && shown.length() > 1) {
				shown = shown.substring(1);
			}
			boolean caret = searchFocused && (System.currentTimeMillis() / 450) % 2 == 0;
			Ui.text(g, font, shown + (caret ? "|" : ""), sx + 25, ty, 0xFFFFFFFF);
		}
		int ox = sortX();
		int ow = sortW();
		boolean oh = in(mouseX, mouseY, ox, sy, ow, sh);
		Ui.box(g, ox, sy, ow, sh, sh / 2, oh ? 0xFF1B1D22 : 0xFF141619, oh ? 0xFF383B43 : 0xFF292C33);
		Ui.icon(g, "sliders", ox + 9, sy + (sh - 8) / 2, 8, sort != 0 ? Ui.BLUE_TEXT : 0xFF6E7480);
		Ui.text(g, font, SORT_NAMES[sort], ox + 20, ty, oh ? 0xFFFFFFFF : Ui.DIM);
	}

	/** Kategorie-Chips: die aktive ist eine weisse Pille mit dunkler Schrift, die zur neuen Wahl gleitet. */
	private void renderTabs(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		layoutTabs();
		int y = tabY();
		int sel = searchText.isBlank() ? tabIndex() : -1;
		for (int i = 0; i < TAB_NAMES.length; i++) {
			boolean hov = in(mouseX, mouseY, chipXs[i], y, chipWs[i], 16);
			Ui.box(g, chipXs[i], y, chipWs[i], 16, 8, hov ? 0x1CFFFFFF : 0x0DFFFFFF, hov ? 0x30FFFFFF : 0x1AFFFFFF);
		}
		if (sel >= 0) {
			if (chipPill < 0) {
				chipPill = chipXs[sel];
				chipPillW = chipWs[sel];
			}
			float k = Math.min(1f, dt * 16f);
			chipPill += (chipXs[sel] - chipPill) * k;
			chipPillW += (chipWs[sel] - chipPillW) * k;
			Ui.fill(g, Math.round(chipPill), y, Math.round(chipPillW), 16, 8, 0xFFF2F4F7);
		}
		for (int i = 0; i < TAB_NAMES.length; i++) {
			boolean on = i == sel;
			boolean hov = in(mouseX, mouseY, chipXs[i], y, chipWs[i], 16);
			Ui.text(g, font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG, chipXs[i] + 8, y + 4, on ? 0xFF0B0C0F : hov ? 0xFFFFFFFF : 0xFF9AA0AA);
			if (chipCounts) {
				int nx = chipXs[i] + 8 + Ui.width(font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG) + 5;
				Ui.textScaled(g, font, String.valueOf(tabCount(i)), Ui.REG, nx, y + 5.3f, on ? 0xA00B0C0F : 0xFF5F6570, 0.7f);
			}
		}
	}

	/** Info-Leiste unten: Mod unter der Maus (Name, Beschreibung, Taste), sonst Anzahl und kurze Hilfe. */
	private void renderInfo(GuiGraphicsExtractor g, List<ClientModule> mods) {
		int y = vh - 14;
		if (hovered != null) {
			ClientModule m = hovered;
			String state = m.enabled ? "ON" : "OFF";
			String desc = m.description == null ? "" : m.description;
			String key = m.isBound() ? "   Key " + m.keyName() : "";
			int nw = Ui.width(font, m.name, Ui.BOLD);
			int stw = (int) (Ui.width(font, state, Ui.BOLD) * 0.65f) + 8;
			int room = Math.min(vw - 40, 640) - nw - stw - 14;
			String rest = Ui.fit(font, desc + key, (int) (room / 0.75f));
			int total = nw + 6 + stw + 8 + (int) (Ui.width(font, rest) * 0.75f);
			int x = (vw - total) / 2;
			Ui.text(g, font, m.name, Ui.BOLD, x, y - 1, 0xFFFFFFFF);
			x += nw + 6;
			Ui.fill(g, x, y - 1, stw, 9, 4, m.enabled ? Ui.BLUE : 0xFF2A2D34);
			Ui.textScaled(g, font, state, Ui.BOLD, x + 4, y + 1.2f, m.enabled ? 0xFFFFFFFF : Ui.DIM, 0.65f);
			x += stw + 8;
			Ui.textScaled(g, font, rest, Ui.REG, x, y + 0.5f, Ui.DIM, 0.75f);
			return;
		}
		int on = 0;
		for (ClientModule m : mods) {
			if (m.enabled) {
				on++;
			}
		}
		String help = on + " of " + mods.size() + " enabled   ·   Click: on / off   ·   Right-click: settings   ·   Middle-click: favorite   ·   Just type to search";
		help = Ui.fit(font, help, (int) ((vw - 30) / 0.72f));
		Ui.textScaled(g, font, help, Ui.REG, (vw - Ui.width(font, help) * 0.72f) / 2f, y + 0.5f, 0xFF5F6570, 0.72f);
	}

	/** App-Kachel: abgerundetes Quadrat mit Symbol; an = Akzentfarbe mit Leuchten. Darunter der Name. */
	private void renderApp(GuiGraphicsExtractor g, ClientModule m, int x, int y, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		float hov = a[1];
		int grow = Math.round(hov * 2);
		int s = TILE + grow * 2;
		int tx = tileLeft(x) - grow;
		int ty = y - grow - Math.round(hov * 2);
		if (on > 0.02f) {
			Ui.glow(g, tx + s / 2, ty + s / 2 + 2, s / 2 + 14, mulA(Ui.blue(0x48), on * vis));
		}
		int off = lerpColor(0xFF15171B, 0xFF1E2126, hov);
		int offRing = lerpColor(0xFF272A31, 0xFF41454E, hov);
		Ui.box(g, tx, ty, s, s, 14, mulA(lerpColor(off, hov > 0.5f ? Ui.BLUE_HI : Ui.BLUE, on), vis),
				mulA(lerpColor(offRing, Ui.BLUE_HI, on), vis));
		if (on > 0.02f) {
			// heller Schimmer oben
			Ui.fill(g, tx + 3, ty + 2, s - 6, s / 2 - 2, 12, mulA(0x0EFFFFFF, on * vis));
		}
		int is = 22;
		ModIcons.draw(g, m.id, tx + (s - is) / 2, ty + (s - is) / 2, is,
				mulA(lerpColor(lerpColor(0xFF7D8490, 0xFFE4E7EC, hov), 0xFFFFFFFF, on), vis));
		// Name
		boolean bold = on > 0.5f;
		String n = Ui.fit(font, m.name, (int) ((CELL_W - 6) / 0.8f));
		float nw = Ui.width(font, n, bold ? Ui.BOLD : Ui.REG) * 0.8f;
		Ui.textScaled(g, font, n, bold ? Ui.BOLD : Ui.REG, x + (CELL_W - nw) / 2f, y + TILE + 7,
				mulA(lerpColor(lerpColor(0xFF8D94A0, 0xFFFFFFFF, hov), 0xFFFFFFFF, on), vis), 0.8f);
		// Abzeichen: Stern links oben, Zahnrad rechts oben (bei Hover); Favorit bleibt sichtbar
		boolean fav = isFav(m);
		int by = badgeY(y);
		if (fav || hov > 0.05f) {
			boolean sh = in(mouseX, mouseY, starX(x), by, 14, 14);
			float k = fav ? vis : hov * vis;
			Ui.box(g, starX(x), by, 14, 14, 7, mulA(0xFF0C0D10, k), mulA(fav ? 0xFF6B5523 : sh ? 0xFF50545D : 0xFF2C2F36, k));
			Ui.icon(g, "star", starX(x) + 3, by + 3, 8, mulA(fav ? 0xFFFFC24D : sh ? 0xFFFFFFFF : 0xFF8A909B, k));
		}
		if (hov > 0.05f) {
			boolean gh = in(mouseX, mouseY, gearX(x), by, 14, 14);
			float k = hov * vis;
			Ui.box(g, gearX(x), by, 14, 14, 7, mulA(0xFF0C0D10, k), mulA(gh ? 0xFF50545D : 0xFF2C2F36, k));
			Ui.icon(g, "gear", gearX(x) + 3, by + 3, 8, mulA(gh ? 0xFFFFFFFF : 0xFF8A909B, k));
		}
	}

	/** Farbe mit zusaetzlichem Deckungsfaktor (fuer das Einblenden). */
	private static int mulA(int argb, float k) {
		int a = Math.round(((argb >>> 24) & 0xFF) * Mth.clamp(k, 0f, 1f));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	private static int lerpColor(int c1, int c2, float t) {
		t = Mth.clamp(t, 0f, 1f);
		int a = Math.round(((c1 >>> 24) & 0xFF) + (((c2 >>> 24) & 0xFF) - ((c1 >>> 24) & 0xFF)) * t);
		int r = Math.round(((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
		int gg = Math.round(((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
		int b = Math.round((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
		return (a << 24) | (r << 16) | (gg << 8) | b;
	}

	// ---- Eingaben ----

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		if (!clicked(mx, my, button)) {
			return super.mouseClicked(In.mb(mx, my, button), In.dbl);
		}
		return true;
	}

	/** Klick in Menue-Koordinaten; true = verarbeitet. */
	private boolean clicked(double mx, double my, int button) {
		if (button == 0 && in(mx, my, closeX(), 7, 20, 20)) {
			MenuFrame.click();
			onClose();
			return true;
		}
		layoutNav();
		int nav = button == 0 && my < TOP ? navHit(mx, my) : 0;
		if (nav != 0) {
			if (nav == MenuFrame.NAV_WAYPOINTS) {
				MenuFrame.click();
				tab = TAB_WAYPOINTS;
				searchFocused = false;
			} else if (nav == MenuFrame.NAV_TODO) {
				MenuFrame.click();
				tab = TAB_TODO;
				searchFocused = false;
			} else if (nav == MenuFrame.NAV_MODS) {
				MenuFrame.click();
				tab = TAB_MODS;
				resetAnim();
			} else {
				MenuFrame.navigate(nav, this);
			}
			return true;
		}
		if (tab == TAB_WAYPOINTS && waypointsTab.mouseClicked(mx, my, button)) {
			return true;
		}
		if (tab == TAB_TODO && todoTab.mouseClicked(mx, my, button)) {
			return true;
		}
		if (tab != TAB_MODS) {
			return false;
		}

		searchFocused = button == 0 && in(mx, my, searchX(), searchY(), searchW(), searchH());
		if (searchFocused) {
			return true;
		}
		if (button == 0 && in(mx, my, sortX(), searchY(), sortW(), searchH())) {
			sort = (sort + 1) % SORT_NAMES.length;
			MenuFrame.click();
			resetAnim();
			return true;
		}
		layoutTabs();
		int ti = button == 0 ? tabHit(mx, my) : -1;
		if (ti >= 0) {
			MenuFrame.click();
			selectTab(ti);
			return true;
		}

		List<ClientModule> mods = filtered();
		if (button == 0 && maxScroll(mods.size()) > 0 && in(mx, my, barX() - 3, gridY(), 10, gridH())) {
			int[] bar = thumb(mods.size());
			if (my >= bar[0] && my < bar[0] + bar[1]) {
				dragGrab = (int) (my - bar[0]);
			} else {
				dragGrab = bar[1] / 2; // Klick auf die Leiste: Daumen springt dorthin
				scroll = Ui.scrollFromThumb(my, gridY(), gridH(), contentH(mods.size()), gridH(), dragGrab);
			}
			dragBar = true;
			return true;
		}

		if (!inList(mx, my)) {
			return false;
		}
		for (int i = 0; i < mods.size(); i++) {
			ClientModule m = mods.get(i);
			int x = tileX(i);
			int y = tileY(i);
			boolean star = in(mx, my, starX(x), badgeY(y), 14, 14);
			boolean gear = in(mx, my, gearX(x), badgeY(y), 14, 14);
			if (!star && !gear && !inCell(mx, my, x, y)) {
				continue;
			}
			if (button == 2 || button == 0 && star) {
				toggleFav(m);
				MenuFrame.click();
				return true;
			}
			if (button == 1 || button == 0 && gear) {
				MenuFrame.click();
				minecraft.setScreen(new ModSettingsScreen(this, m));
				return true;
			}
			if (button == 0) {
				m.toggle();
				Settings.save();
				MenuFrame.click();
			}
			return true;
		}
		return false;
	}

	private int[] thumb(int count) {
		int content = contentH(count);
		int h = gridH();
		int thumbH = Math.max(18, (int) ((long) h * h / Math.max(1, content)));
		int max = Math.max(1, content - h);
		int thumbY = gridY() + (int) ((h - thumbH) * (scroll / (double) max));
		return new int[]{thumbY, thumbH};
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		boolean done = false;
		if (tab == TAB_WAYPOINTS && waypointsTab.mouseDragged(my)) {
			done = true;
		} else if (dragBar) {
			int n = filtered().size();
			scroll = Ui.scrollFromThumb(my, gridY(), gridH(), contentH(n), gridH(), dragGrab);
			scrollAnim = scroll;
			done = true;
		}
		return done || super.mouseDragged(In.mb(mx, my, button), dx, dy);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		dragBar = false;
		if (tab == TAB_WAYPOINTS) {
			waypointsTab.mouseReleased();
		}
		return super.mouseReleased(In.mb(mx, my, button));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (tab == TAB_WAYPOINTS) {
			return waypointsTab.mouseScrolled(scrollY);
		}
		if (tab == TAB_TODO) {
			return true;
		}
		scroll = Mth.clamp(scroll - (int) (scrollY * (grid() ? 40 : 26)), 0, maxScroll(filtered().size()));
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char c = (char) jxChar.codepoint();
		int modifiers = 0;
		boolean done = false;
		if (tab == TAB_TODO) {
			done = todoTab.charTyped(c);
		} else if (searchFocused && tab == TAB_MODS) {
			if (c >= 32 && c != 127 && searchText.length() < 24) {
				searchText += c;
				resetAnim();
			}
			done = true;
		} else if (tab == TAB_MODS && c > 32 && c != 127 && Character.isLetterOrDigit(c)) {
			// einfach lostippen: Suche startet automatisch
			searchFocused = true;
			searchText += c;
			resetAnim();
			done = true;
		}
		return done || super.charTyped(new net.minecraft.client.input.CharacterEvent(c));
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key(), scan = jxKey.scancode(), mods = jxKey.modifiers();
		return handleKey(key, scan, mods) || super.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, mods));
	}

	private boolean handleKey(int key, int scan, int mods) {
		if (searchFocused && tab == TAB_MODS) {
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!searchText.isEmpty()) {
					searchText = (mods & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : searchText.substring(0, searchText.length() - 1);
					resetAnim();
				}
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				searchFocused = false;
				if (key == GLFW.GLFW_KEY_ESCAPE) {
					searchText = "";
					resetAnim();
				}
				return true;
			}
			if (key != GLFW.GLFW_KEY_LEFT_SHIFT && key != GLFW.GLFW_KEY_RIGHT_SHIFT) {
				return true;
			}
		}
		if (tab == TAB_MODS && key == GLFW.GLFW_KEY_F && (mods & GLFW.GLFW_MOD_CONTROL) != 0) {
			searchFocused = true;
			return true;
		}
		if (tab == TAB_MODS && key == GLFW.GLFW_KEY_TAB) {
			// Tab / Umschalt+Tab: naechste / vorige Kategorie
			int i = Math.floorMod(tabIndex() + ((mods & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1), TAB_NAMES.length);
			selectTab(i);
			MenuFrame.click();
			return true;
		}
		if (tab == TAB_WAYPOINTS && waypointsTab.keyPressed(key)) {
			return true;
		}
		if (tab == TAB_TODO && todoTab.keyPressed(key)) {
			return true;
		}
		if (JenoXxClient.menuKey != null && JenoXxClient.menuKey.matches(new net.minecraft.client.input.KeyEvent(key, scan, 0))) {
			onClose();
			return true;
		}
		return false;
	}

	@Override
	public void onClose() {
		Settings.save();
		Waypoints.save();
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
