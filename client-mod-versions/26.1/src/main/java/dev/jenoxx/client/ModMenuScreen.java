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
 * JenoXx Mod-Menue: schwarzes Glas, Akzentfarbe als Zweitfarbe. Seitenleiste mit Seiten, oben Kategorie-Reiter mit
 * gleitender Linie, darunter Karten (gross mit Symbol und An/Aus-Leiste wie bei grossen Clients) oder eine kompakte Liste.
 * Klick auf eine Karte schaltet um, Rechtsklick oder Zahnrad oeffnet die Einstellungen, der Stern merkt Favoriten.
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
		f = MenuFrame.layout(vw, vh);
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
	 * beta.72: komplett neu - flach und klar wie bei grossen Clients. Oben Titel, Filter, Sortierung und Ansicht,
	 * darunter Kategorie-Reiter mit Anzahl, dann Karten (Symbol + Namensleiste, die Leiste schaltet um) oder Zeilen.
	 */
	private static final int C_CARD = 0xFF141519;
	private static final int C_CARD_H = 0xFF1A1C21;
	private static final int C_LINE = 0xFF212329;
	private static final int C_LINE_H = 0xFF2F323A;
	private static final int C_BAR = 0xFF202227;
	private static final int C_BAR_H = 0xFF2A2D34;
	private static final String[] SORT_NAMES = {"Default", "A-Z", "Active"};
	static int sort = 0;
	private int gx, gw;
	private final int[] tabXs = new int[TAB_NAMES.length];
	private final int[] tabWs = new int[TAB_NAMES.length];
	private boolean tabCounts = true;
	private float tabLine = -1, tabLineW = 0;

	private void layoutColumns() {
		gx = f.cx;
		gw = f.cw - 8;
	}

	private int tabY() {
		return f.cy + 26;
	}

	private int gridY() {
		return f.cy + 52;
	}

	private int gridH() {
		return f.py + f.ph - 12 - FOOT_H - gridY();
	}

	private int columns() {
		if (grid()) {
			return Mth.clamp((gw + GAP) / (112 + GAP), 1, 7);
		}
		return gw >= 440 ? 2 : 1;
	}

	private int itemH() {
		return grid() ? CARD_H : TILE_H;
	}

	private int tileW() {
		return (gw - GAP * (columns() - 1)) / columns();
	}

	private int tileX(int i) {
		return gx + (i % columns()) * (tileW() + GAP);
	}

	private int tileY(int i) {
		return gridY() + (i / columns()) * (itemH() + GAP) - Math.round(scrollAnim);
	}

	private int contentH(int count) {
		int rows = (count + columns() - 1) / columns();
		return Math.max(0, rows * (itemH() + GAP) - GAP);
	}

	private int maxScroll(int count) {
		return Math.max(0, contentH(count) - gridH());
	}

	static boolean in(double mx, double my, int x, int y, int w, int h) {
		return Ui.in(mx, my, x, y, w, h);
	}

	private boolean inList(double mx, double my) {
		return in(mx, my, gx - 2, gridY(), gw + 4, gridH());
	}

	private int barX() {
		return gx + gw + 3;
	}

	// Karte: Namensleiste unten, Stern oben links, Zahnrad oben rechts
	private int cardBarY(int y) { return y + CARD_H - 24; }
	// Zeile: Schalter, Zahnrad und Stern rechts
	private int rowSwitchX(int x) { return x + tileW() - 32; }
	private int rowGearX(int x) { return x + tileW() - 52; }
	private int rowStarX(int x) { return x + tileW() - 68; }

	private int headY() { return f.cy; }
	private int closeX() { return f.cx + f.cw - 18; }
	private int searchW() { return f.cw < 440 ? 92 : 150; }
	private int searchX() { return closeX() - 6 - searchW(); }
	private int sortW() { return Ui.width(font, SORT_NAMES[sort]) + 24; }
	private int sortX() { return searchX() - 6 - sortW(); }
	private int viewX() { return sortX() - 6 - 38; }
	private int titleBlockW = 0;
	/** Sortierung und Ansicht nur, wenn sie nicht in den Titel ragen (kleine Fenster). */
	private boolean showSort() { return sortX() >= f.cx + titleBlockW + 8; }
	private boolean showView() { return showSort() && viewX() >= f.cx + titleBlockW + 8; }

	private void layoutTabs() {
		for (int pass = 0; pass < 2; pass++) {
			tabCounts = pass == 0;
			int x = f.cx;
			for (int i = 0; i < TAB_NAMES.length; i++) {
				int w = Ui.width(font, TAB_NAMES[i]) + (tabCounts ? (int) (Ui.width(font, String.valueOf(tabCount(i))) * 0.75f) + 5 : 0);
				tabXs[i] = x;
				tabWs[i] = w;
				x += w + (tabCounts ? 16 : 10);
			}
			if (x - 10 <= f.cx + f.cw) {
				return;
			}
		}
	}

	private int tabHit(double mx, double my) {
		for (int i = 0; i < TAB_NAMES.length; i++) {
			if (in(mx, my, tabXs[i] - 4, tabY() - 3, tabWs[i] + 8, 20)) {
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
		f.drawPanel(g);
		boolean popup = tab == TAB_WAYPOINTS && waypointsTab.blocksHover();
		int page = tab == TAB_MODS ? MenuFrame.NAV_MODS : tab == TAB_TODO ? MenuFrame.NAV_TODO : MenuFrame.NAV_WAYPOINTS;
		f.drawSidebar(g, font, page, category, popup ? -1 : mouseX, popup ? -1 : mouseY);
		if (tab == TAB_WAYPOINTS) {
			waypointsTab.render(g, mouseX, mouseY);
			return;
		}
		if (tab == TAB_TODO) {
			todoTab.render(g, mouseX, mouseY);
			return;
		}

		List<ClientModule> mods = filtered();
		int on = 0;
		for (ClientModule m : mods) {
			if (m.enabled) {
				on++;
			}
		}
		// Kopf: Titel, Anzahl, Ansicht, Sortierung, Filter, Schliessen
		String title = searchText.isBlank() ? "Mods" : "Search";
		String sub = mods.size() + (mods.size() == 1 ? " mod" : " mods") + "  ·  " + on + " on";
		int tw = (int) (Ui.width(font, title, Ui.BOLD) * 1.4f);
		titleBlockW = tw;
		Ui.textScaled(g, font, title, Ui.BOLD, f.cx, headY() + 3, 0xFFFFFFFF, 1.4f);
		int subW = (int) (Ui.width(font, sub) * 0.75f);
		int limit = showView() ? viewX() : showSort() ? sortX() : searchX();
		if (f.cx + tw + 8 + subW + 6 <= limit) {
			Ui.textScaled(g, font, sub, Ui.REG, f.cx + tw + 8, headY() + 7.5f, Ui.MUTE, 0.75f);
		}
		renderHead(g, mouseX, mouseY);
		renderTabs(g, mouseX, mouseY, dt);

		scroll = Mth.clamp(scroll, 0, maxScroll(mods.size()));
		scrollAnim += (scroll - scrollAnim) * Math.min(1f, dt * 16f);
		if (Math.abs(scrollAnim - scroll) < 0.5f) {
			scrollAnim = scroll;
		}
		if (mods.isEmpty()) {
			int cy = gridY() + gridH() / 2;
			boolean favEmpty = favorites && searchText.isBlank();
			Ui.icon(g, favEmpty ? "star" : "search", gx + gw / 2 - 8, cy - 22, 16, 0x50FFFFFF);
			Ui.center(g, font, favEmpty ? "No favorites yet" : enabledOnly && searchText.isBlank() ? "No mods enabled" : "No mods found", gx + gw / 2, cy, Ui.DIM);
			if (favEmpty) {
				Ui.center(g, font, "Hover a mod and click the star to pin it here.", gx + gw / 2, cy + 12, Ui.MUTE);
			}
		}
		hovered = null;
		g.enableScissor(gx - 2, gridY(), gx + gw + 2, gridY() + gridH());
		int w = tileW();
		boolean canHover = inList(mouseX, mouseY) && !dragBar;
		for (int i = 0; i < mods.size(); i++) {
			ClientModule m = mods.get(i);
			int x = tileX(i);
			int y = tileY(i);
			float[] a = anim.computeIfAbsent(m, k -> new float[]{k.enabled ? 1 : 0, 0});
			boolean hov = canHover && in(mouseX, mouseY, x, y, w, itemH());
			if (hov) {
				hovered = m;
			}
			a[0] += ((m.enabled ? 1 : 0) - a[0]) * Math.min(1f, dt * 14f);
			a[1] += ((hov ? 1 : 0) - a[1]) * Math.min(1f, dt * 18f);
			if (y + itemH() < gridY() || y > gridY() + gridH()) {
				continue;
			}
			// Karten blenden nacheinander ein
			float t = Mth.clamp((now - shownAt - Math.min(i, 30) * 10) / 180f, 0f, 1f);
			float e = 1f - (1f - t) * (1f - t);
			int dy = Math.round((1f - e) * 6);
			if (grid()) {
				renderCard(g, m, x, y + dy, w, canHover ? mouseX : -1, mouseY, a, e);
			} else {
				renderTile(g, m, x, y + dy, w, canHover ? mouseX : -1, mouseY, a, e);
			}
		}
		g.disableScissor();
		int max = maxScroll(mods.size());
		if (max > 0) {
			Ui.scrollbar(g, barX(), gridY(), gridH(), contentH(mods.size()), gridH(), Math.round(scrollAnim),
					dragBar || in(mouseX, mouseY, barX() - 3, gridY(), 10, gridH()));
		}
		renderFooter(g);
	}

	/** Kategorie-Reiter mit Anzahl und gleitender Akzent-Linie. */
	private void renderTabs(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		layoutTabs();
		int y = tabY();
		g.fill(f.cx, y + 15, f.cx + f.cw, y + 16, C_LINE);
		int sel = searchText.isBlank() ? tabIndex() : -1;
		for (int i = 0; i < TAB_NAMES.length; i++) {
			boolean on = i == sel;
			boolean hov = in(mouseX, mouseY, tabXs[i] - 4, y - 3, tabWs[i] + 8, 20);
			int col = on ? 0xFFFFFFFF : hov ? Ui.TEXT : 0xFF8A919D;
			Ui.text(g, font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG, tabXs[i], y + 2, col);
			if (tabCounts) {
				int nx = tabXs[i] + Ui.width(font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG) + 5;
				Ui.textScaled(g, font, String.valueOf(tabCount(i)), Ui.REG, nx, y + 3.5f, on ? Ui.BLUE_TEXT : Ui.MUTE, 0.75f);
			}
		}
		if (sel >= 0) {
			if (tabLine < 0) {
				tabLine = tabXs[sel];
				tabLineW = tabWs[sel];
			}
			float k = Math.min(1f, dt * 18f);
			tabLine += (tabXs[sel] - tabLine) * k;
			tabLineW += (tabWs[sel] - tabLineW) * k;
			Ui.fill(g, Math.round(tabLine), y + 14, Math.round(tabLineW), 2, 1, Ui.BLUE);
		}
	}

	/** Rechts im Kopf: Ansicht (Karten / Liste), Sortierung, Filter-Feld und Schliessen. */
	private void renderHead(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int y = headY();
		int cx = closeX();
		boolean hc = in(mouseX, mouseY, cx, y, 18, 18);
		Ui.box(g, cx, y, 18, 18, 5, hc ? 0xFFD2494F : C_CARD, hc ? 0xFFD2494F : C_LINE);
		Ui.icon(g, "close", cx + 5, y + 5, 8, hc ? 0xFFFFFFFF : Ui.DIM);
		// Filter
		int sx = searchX();
		int sw = searchW();
		boolean sh = in(mouseX, mouseY, sx, y, sw, 18);
		Ui.box(g, sx, y, sw, 18, 5, searchFocused ? 0xFF101114 : sh ? C_CARD_H : C_CARD, searchFocused ? Ui.BLUE : sh ? C_LINE_H : C_LINE);
		Ui.icon(g, "search", sx + 6, y + 5, 8, searchFocused ? 0xFFFFFFFF : Ui.MUTE);
		if (searchText.isEmpty() && !searchFocused) {
			Ui.text(g, font, "Filter mods", sx + 19, y + 5, Ui.MUTE);
			if (sw >= 130) {
				String k = "Ctrl F";
				int kw = (int) (Ui.width(font, k) * 0.68f) + 8;
				Ui.box(g, sx + sw - kw - 4, y + 4, kw, 10, 3, 0xFF1E2025, C_LINE_H);
				Ui.textScaled(g, font, k, Ui.REG, sx + sw - kw, y + 6.3f, Ui.MUTE, 0.68f);
			}
		} else {
			String shown = searchText;
			while (Ui.width(font, shown) > sw - 28 && shown.length() > 1) {
				shown = shown.substring(1);
			}
			boolean caret = searchFocused && (System.currentTimeMillis() / 450) % 2 == 0;
			Ui.text(g, font, shown + (caret ? "|" : ""), sx + 19, y + 5, Ui.TEXT);
		}
		if (!showSort()) {
			return;
		}
		// Sortierung (Klick wechselt)
		int ox = sortX();
		int ow = sortW();
		boolean oh = in(mouseX, mouseY, ox, y, ow, 18);
		Ui.box(g, ox, y, ow, 18, 5, oh ? C_CARD_H : C_CARD, oh ? C_LINE_H : C_LINE);
		Ui.icon(g, "sliders", ox + 6, y + 5, 8, sort != 0 ? Ui.BLUE_TEXT : Ui.MUTE);
		Ui.text(g, font, SORT_NAMES[sort], ox + 18, y + 5, oh ? 0xFFFFFFFF : Ui.DIM);
		if (!showView()) {
			return;
		}
		int vx = viewX();
		boolean gr = grid();
		Ui.box(g, vx, y, 38, 18, 5, C_CARD, C_LINE);
		Ui.fill(g, gr ? vx + 2 : vx + 19, y + 2, 17, 14, 4, 0xFF26292F);
		boolean h1 = in(mouseX, mouseY, vx, y, 19, 18), h2 = in(mouseX, mouseY, vx + 19, y, 19, 18);
		Ui.icon(g, "grid", vx + 6, y + 5, 8, gr ? 0xFFFFFFFF : h1 ? Ui.TEXT : Ui.MUTE);
		Ui.icon(g, "list", vx + 23, y + 5, 8, !gr ? 0xFFFFFFFF : h2 ? Ui.TEXT : Ui.MUTE);
	}

	/** Fusszeile: Beschreibung des Mods unter der Maus, sonst kurze Hilfe. */
	private void renderFooter(GuiGraphicsExtractor g) {
		int y = f.py + f.ph - 10 - FOOT_H + 6;
		if (hovered != null && hovered.description != null && !hovered.description.isBlank()) {
			String n = hovered.name + "   ";
			Ui.textScaled(g, font, n, Ui.BOLD, gx, y, 0xFFFFFFFF, 0.78f);
			int nw = (int) (Ui.width(font, n, Ui.BOLD) * 0.78f);
			Ui.textScaled(g, font, Ui.fit(font, hovered.description, (int) ((gw - nw) / 0.78f)), Ui.REG, gx + nw, y, Ui.DIM, 0.78f);
		} else {
			String help = grid() ? "Name bar: on / off   ·   Card or right-click: settings   ·   Star or middle-click: favorite   ·   Just type to filter"
					: "Click: on / off   ·   Gear or right-click: settings   ·   Star or middle-click: favorite   ·   Just type to filter";
			Ui.textScaled(g, font, Ui.fit(font, help, (int) (gw / 0.75f)), Ui.REG, gx, y, Ui.MUTE, 0.75f);
		}
	}

	/** Karte: grosses Symbol in der Mitte, unten die Namensleiste (Akzentfarbe = an), Stern und Zahnrad bei Hover. */
	private void renderCard(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		float hov = a[1];
		int h = CARD_H;
		Ui.box(g, x, y, w, h, 6, mulA(lerpColor(C_CARD, C_CARD_H, hov), vis), mulA(lerpColor(C_LINE, C_LINE_H, hov), vis));
		int is = 24;
		int iy = y + 13 - Math.round(hov * 2);
		ModIcons.draw(g, m.id, x + (w - is) / 2, iy, is, mulA(lerpColor(0xFF7F8794, 0xFFFFFFFF, Math.max(on, hov * 0.7f)), vis));
		// Namensleiste
		int bx = x + 5;
		int by = cardBarY(y);
		int bw = w - 10;
		boolean barHov = in(mouseX, mouseY, bx, by, bw, 19);
		Ui.fill(g, bx, by, bw, 19, 4, mulA(lerpColor(barHov ? C_BAR_H : C_BAR, barHov ? Ui.BLUE_HI : Ui.BLUE, on), vis));
		String n = Ui.fit(font, m.name, bw - 10);
		int nw = Ui.width(font, n, Ui.BOLD);
		Ui.text(g, font, n, Ui.BOLD, bx + (bw - nw) / 2, by + 6, mulA(lerpColor(0xFFA9B0BB, 0xFFFFFFFF, Math.max(on, barHov ? 1 : 0)), vis));
		// Stern oben links (Favorit bleibt sichtbar)
		boolean fav = isFav(m);
		if (fav || hov > 0.05f) {
			boolean sh = in(mouseX, mouseY, x + 3, y + 3, 14, 14);
			int sc = fav ? (sh ? 0xFFFFD27A : 0xFFFFC24D) : (sh ? 0xFFFFFFFF : mulA(0x60FFFFFF, hov));
			Ui.icon(g, "star", x + 6, y + 6, 8, mulA(sc, vis));
		}
		// Zahnrad oben rechts bei Hover, sonst die Taste
		if (hov > 0.05f) {
			boolean gh = in(mouseX, mouseY, x + w - 17, y + 3, 14, 14);
			Ui.icon(g, "gear", x + w - 14, y + 6, 8, mulA(gh ? 0xFFFFFFFF : mulA(0x90FFFFFF, hov), vis));
		} else if (m.isBound()) {
			String k = Ui.fit(font, m.keyName(), 40);
			int kw = (int) (Ui.width(font, k) * 0.66f) + 7;
			Ui.box(g, x + w - kw - 5, y + 5, kw, 10, 3, mulA(0xFF1E2025, vis), mulA(C_LINE_H, vis));
			Ui.textScaled(g, font, k, Ui.REG, x + w - kw - 1.5f, y + 7.3f, mulA(Ui.DIM, vis), 0.66f);
		}
	}

	/** Kleiner Schalter mit gleitendem Knopf (on = 0..1 animiert). */
	private static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float on, boolean hover, float vis) {
		int off = hover ? 0xFF3A3D45 : 0xFF2C2F36;
		Ui.fill(g, x, y, w, h, h / 2, mulA(lerpColor(off, hover ? Ui.BLUE_HI : Ui.BLUE, on), vis));
		int d = h - 4;
		int kx = Math.round(x + 2 + (w - d - 4) * on);
		Ui.fill(g, kx, y + 2, d, d, d / 2, mulA(lerpColor(0xFFB9C0CC, 0xFFFFFFFF, on), vis));
	}

	/** Zeile (Listen-Ansicht): Symbol, Name, Beschreibung; an = Akzent-Schimmer. Rechts Stern, Zahnrad, Schalter. */
	private void renderTile(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		float hov = a[1];
		int h = TILE_H;
		Ui.box(g, x, y, w, h, 6, mulA(lerpColor(C_CARD, C_CARD_H, hov), vis), mulA(lerpColor(lerpColor(C_LINE, C_LINE_H, hov), Ui.blue(0x70), on), vis));
		if (on > 0.02f) {
			Ui.fill(g, x + 1, y + 1, w - 2, h - 2, 5, mulA(Ui.blue(0x1A), on * vis));
		}
		ModIcons.draw(g, m.id, x + 9, y + (h - 16) / 2, 16, mulA(lerpColor(0xFF7F8794, 0xFFFFFFFF, Math.max(on, hov * 0.7f)), vis));
		int textX = x + 33;
		int room = (hov > 0.05f || isFav(m) ? rowStarX(x) : rowSwitchX(x)) - 6 - textX;
		Ui.text(g, font, Ui.fit(font, m.name, room), Ui.BOLD, textX, y + 7, mulA(0xFFFFFFFF, vis));
		if (m.description != null) {
			Ui.textScaled(g, font, Ui.fit(font, m.description, (int) (room / 0.72f)), Ui.REG, textX, y + 18, mulA(Ui.MUTE, vis), 0.72f);
		}
		boolean fav = isFav(m);
		if (fav || hov > 0.05f) {
			boolean sh = in(mouseX, mouseY, rowStarX(x) - 3, y + 8, 14, 14);
			Ui.icon(g, "star", rowStarX(x), y + 11, 8, mulA(fav ? 0xFFFFC24D : sh ? 0xFFFFFFFF : mulA(0x60FFFFFF, hov), vis));
		}
		if (hov > 0.05f) {
			boolean gh = in(mouseX, mouseY, rowGearX(x) - 3, y + 8, 14, 14);
			Ui.icon(g, "gear", rowGearX(x), y + 11, 8, mulA(gh ? 0xFFFFFFFF : mulA(0x90FFFFFF, hov), vis));
		}
		toggle(g, rowSwitchX(x), y + (h - 12) / 2, 22, 12, on, in(mouseX, mouseY, rowSwitchX(x), y, 24, h), vis);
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
		if (tab == TAB_WAYPOINTS && waypointsTab.mouseClicked(mx, my, button)) {
			return true;
		}
		if (tab == TAB_TODO && todoTab.mouseClicked(mx, my, button)) {
			return true;
		}
		int nav = button == 0 ? f.sidebarHit(mx, my) : 0;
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
		if (tab != TAB_MODS) {
			return false;
		}

		int y0 = headY();
		if (button == 0 && in(mx, my, closeX(), y0, 18, 18)) {
			MenuFrame.click();
			onClose();
			return true;
		}
		searchFocused = button == 0 && in(mx, my, searchX(), y0, searchW(), 18);
		if (searchFocused) {
			return true;
		}
		if (button == 0 && showSort() && in(mx, my, sortX(), y0, sortW(), 18)) {
			sort = (sort + 1) % SORT_NAMES.length;
			MenuFrame.click();
			resetAnim();
			return true;
		}
		if (button == 0 && showView() && in(mx, my, viewX(), y0, 38, 18)) {
			boolean toList = mx >= viewX() + 19;
			if (toList == grid()) {
				Settings.CL_MENU_VIEW.setText(toList ? "list" : "grid");
				Settings.save();
				MenuFrame.click();
				resetAnim();
			}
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
		int w = tileW();
		for (int i = 0; i < mods.size(); i++) {
			ClientModule m = mods.get(i);
			int x = tileX(i);
			int y = tileY(i);
			if (!in(mx, my, x, y, w, itemH())) {
				continue;
			}
			boolean star, gear, toggle;
			if (grid()) {
				star = in(mx, my, x + 3, y + 3, 14, 14);
				gear = in(mx, my, x + w - 17, y + 3, 14, 14);
				toggle = in(mx, my, x + 5, cardBarY(y), w - 10, 19);
			} else {
				star = in(mx, my, rowStarX(x) - 3, y + 8, 14, 14);
				gear = in(mx, my, rowGearX(x) - 3, y + 8, 14, 14);
				toggle = !star && !gear;
			}
			if (button == 2 || button == 0 && star) {
				toggleFav(m);
				MenuFrame.click();
				return true;
			}
			if (button == 1 || button == 0 && (gear || !toggle)) {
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
