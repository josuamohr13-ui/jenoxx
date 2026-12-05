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
	private static final int TILE_H = 40;
	private static final int CARD_H = 92;
	private static final int GAP = 8;
	private static final int HEAD = 28;
	private static final int TABS_H = 30;
	private static final int FOOT_H = 14;

	/** Reiter ueber den Mods: Index in TAB_NAMES; -1 bei TAB_CAT = Favoriten. */
	private static final String[] TAB_NAMES = {"All", "Favorites", "HUD", "Camera", "Visual", "Gameplay"};
	private static final int[] TAB_CAT = {ModIcons.CAT_ALL, -1, ModIcons.CAT_HUD, ModIcons.CAT_CAMERA, ModIcons.CAT_VISUAL, ModIcons.CAT_GAMEPLAY};
	private static final String[] TAB_ICONS = {"grid", "star", "layout", "camera", "eye", "sliders"};

	/** Zuletzt geoeffnete Seite / Kategorie (bleibt beim Wiederoeffnen erhalten). */
	static int tab = TAB_MODS;
	static int category = ModIcons.CAT_ALL;
	static boolean favorites = false;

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
	private float tabLineX = -1, tabLineW = 0;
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
				if (favorites && !fav.contains(m.id)) {
					continue;
				}
				if (!favorites && category != ModIcons.CAT_ALL && ModIcons.categoryOf(m.id) != category) {
					continue;
				}
			}
			// Suche: ueber alle Kategorien, auch in der Beschreibung
			if (q.isEmpty() || m.name.toLowerCase(Locale.ROOT).contains(q)
					|| (m.description != null && m.description.toLowerCase(Locale.ROOT).contains(q))) {
				out.add(m);
			}
		}
		if (!q.isEmpty()) {
			out.sort((a, b) -> Boolean.compare(!a.name.toLowerCase(Locale.ROOT).contains(q), !b.name.toLowerCase(Locale.ROOT).contains(q)));
		}
		return out;
	}

	private int tabIndex() {
		if (favorites) {
			return 1;
		}
		for (int i = 0; i < TAB_CAT.length; i++) {
			if (TAB_CAT[i] == category) {
				return i;
			}
		}
		return 0;
	}

	private int tabCount(int i) {
		return TAB_CAT[i] < 0 ? favs().size() : MenuFrame.count(TAB_CAT[i]);
	}

	// ---- Raster ----

	private int gridY() {
		return listY + TABS_H;
	}

	private int gridH() {
		return f.py + f.ph - 10 - FOOT_H - gridY();
	}

	private int columns() {
		if (grid()) {
			return Mth.clamp((listW - 8) / 124, 3, 6);
		}
		return listW >= 560 ? 3 : 2;
	}

	private int itemH() {
		return grid() ? CARD_H : TILE_H;
	}

	private int tileW() {
		return (listW - 8 - GAP * (columns() - 1)) / columns();
	}

	private int tileX(int i) {
		return listX + (i % columns()) * (tileW() + GAP);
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
		return in(mx, my, listX - 2, gridY(), listW + 4, gridH());
	}

	private int barX() {
		return f.px + f.pw - 10;
	}

	// Elemente in einer Listen-Kachel
	private int switchX(int x) { return x + tileW() - 32; }
	private int gearX(int x) { return x + tileW() - 54; }

	// Elemente in einer Karte
	private int cardGearX(int x) { return x + tileW() - 20; }
	private int cardBarY(int y) { return y + CARD_H - 24; }

	private int searchW() { return listW < 420 ? 110 : 170; }
	private int searchX() { return closeX() - 6 - searchW(); }
	private int closeX() { return listX + listW - 20; }
	private static final int TAB_Y_OFF = 2;
	private int titleX() { return listX + 28; }
	/** Ansicht-Umschalter nur, wenn er nicht in Titel / Untertitel ragt (kleine Fenster). */
	private boolean showView() { return viewX() >= titleX() + titleBlockW + 8; }
	private int titleBlockW = 0;
	private int searchY() { return f.cy + 2; }
	private int viewX() { return searchX() - 50; }

	/** Reiter-Darstellung: 0 = Name + Anzahl, 1 = nur Name, 2 = enger, 3 = Favoriten nur als Stern (schmale Fenster). */
	private int tabMode() {
		for (int mode = 0; mode < 3; mode++) {
			if (tabX(TAB_NAMES.length - 1, mode) + tabW(TAB_NAMES.length - 1, mode) <= listX + listW) {
				return mode;
			}
		}
		return 3;
	}

	private int tabX(int i) {
		return tabX(i, tabMode());
	}

	private int tabW(int i) {
		return tabW(i, tabMode());
	}

	private int tabGap(int mode) {
		return mode == 0 ? 18 : mode == 1 ? 14 : 10;
	}

	private int tabX(int i, int mode) {
		int x = listX + 2;
		for (int k = 0; k < i; k++) {
			x += tabW(k, mode) + tabGap(mode);
		}
		return x;
	}

	private int tabW(int i, int mode) {
		if (i == 1 && mode == 3) {
			return 10;
		}
		int tw = Ui.width(font, TAB_NAMES[i]);
		if (mode == 0) {
			tw += 5 + Math.round(Ui.width(font, String.valueOf(tabCount(i))) * 0.78f);
		}
		return tw;
	}

	private boolean tabHit(double mx, double my, int i) {
		int gap = tabGap(tabMode());
		return in(mx, my, tabX(i) - gap / 2, listY - 2, tabW(i) + gap, 22);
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
		String title = searchText.isBlank() ? (tabIndex() == 0 ? "Mods" : TAB_NAMES[tabIndex()]) : "Search";
		String sub = on + " / " + mods.size() + " on";
		int tw = (int) (Ui.width(font, title, Ui.BOLD) * 1.5f);
		titleBlockW = tw + 8 + (int) (Ui.width(font, sub) * 0.8f);
		Ui.textScaled(g, font, title, Ui.BOLD, titleX(), searchY() + 3, 0xFFFFFFFF, 1.5f);
		if (titleX() + titleBlockW + 6 <= searchX()) {
			Ui.textScaled(g, font, sub, Ui.REG, titleX() + tw + 8, searchY() + 8.5f, Ui.MUTE, 0.8f);
		}
		renderHeadButtons(g, mouseX, mouseY);
		renderSearch(g, mouseX, mouseY);
		renderTabs(g, mouseX, mouseY, dt);

		scroll = Mth.clamp(scroll, 0, maxScroll(mods.size()));
		scrollAnim += (scroll - scrollAnim) * Math.min(1f, dt * 16f);
		if (Math.abs(scrollAnim - scroll) < 0.5f) {
			scrollAnim = scroll;
		}
		if (mods.isEmpty()) {
			int cy = gridY() + gridH() / 2;
			Ui.icon(g, favorites && searchText.isBlank() ? "star" : "search", listX + listW / 2 - 9, cy - 24, 18, 0x50FFFFFF);
			Ui.center(g, font, favorites && searchText.isBlank() ? "No favorites yet" : "No mods found", listX + listW / 2, cy, Ui.DIM);
			if (favorites && searchText.isBlank()) {
				Ui.center(g, font, "Click the star on a mod to pin it here.", listX + listW / 2, cy + 12, Ui.MUTE);
			}
		}
		hovered = null;
		g.enableScissor(listX - 2, gridY(), listX + listW + 2, gridY() + gridH());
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
			a[1] += ((hov ? 1 : 0) - a[1]) * Math.min(1f, dt * 16f);
			if (y + itemH() < gridY() || y > gridY() + gridH()) {
				continue;
			}
			// Karten erscheinen nacheinander (leicht von unten)
			float t = Mth.clamp((now - shownAt - Math.min(i, 24) * 16) / 200f, 0f, 1f);
			float e = 1f - (1f - t) * (1f - t);
			int dy = Math.round((1f - e) * 8);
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

	/** Text-Reiter mit Anzahl; unter dem aktiven gleitet eine Akzent-Linie, darunter eine feine Trennlinie. */
	private void renderTabs(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		int y = listY + TAB_Y_OFF;
		int sel = searchText.isBlank() ? tabIndex() : -1;
		int mode = tabMode();
		g.fill(listX, y + 19, listX + listW, y + 20, 0x14FFFFFF);
		if (sel >= 0) {
			float tx = tabX(sel) - 4;
			float tw = tabW(sel) + 8;
			if (tabLineX < 0) {
				tabLineX = tx;
				tabLineW = tw;
			}
			float k = Math.min(1f, dt * 16f);
			tabLineX += (tx - tabLineX) * k;
			tabLineW += (tw - tabLineW) * k;
			Ui.glow(g, Math.round(tabLineX + tabLineW / 2), y + 19, Math.round(tabLineW / 2) + 6, Ui.blue(0x40));
			Ui.fill(g, Math.round(tabLineX), y + 18, Math.round(tabLineW), 2, 1, Ui.BLUE);
		}
		for (int i = 0; i < TAB_NAMES.length; i++) {
			int x = tabX(i);
			boolean on = i == sel;
			boolean hov = tabHit(mouseX, mouseY, i);
			int col = on ? 0xFFFFFFFF : hov ? Ui.TEXT : Ui.DIM;
			if (i == 1 && mode == 3) {
				Ui.icon(g, "star", x, y + 4, 10, on ? 0xFFFFFFFF : favs().isEmpty() ? Ui.MUTE : 0xFFFFC24D);
				continue;
			}
			Ui.text(g, font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG, x, y + 5, col);
			if (mode == 0) {
				int nx = x + Ui.width(font, TAB_NAMES[i]) + 5;
				Ui.textScaled(g, font, String.valueOf(tabCount(i)), Ui.REG, nx, y + 6.5f, on ? Ui.BLUE_TEXT : Ui.MUTE, 0.78f);
			}
		}
	}

	/** Zurueck-Pfeil links neben dem Titel und Schliessen-Knopf ganz rechts. */
	private void renderHeadButtons(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int y = searchY();
		boolean hb = in(mouseX, mouseY, listX, y, 20, 20);
		if (hb) {
			Ui.fill(g, listX, y, 20, 20, 10, 0x18FFFFFF);
		}
		Ui.icon(g, "chevron_left", listX + 5, y + 5, 10, hb ? 0xFFFFFFFF : Ui.DIM);
		int cx = closeX();
		boolean hc = in(mouseX, mouseY, cx, y, 20, 20);
		Ui.fill(g, cx, y, 20, 20, 10, hc ? 0xC0D2494F : 0x0CFFFFFF);
		Ui.icon(g, "close", cx + 5, y + 5, 10, hc ? 0xFFFFFFFF : Ui.DIM);
	}

	private void renderSearch(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int sx = searchX();
		int sw = searchW();
		int sy = searchY();
		boolean sh = in(mouseX, mouseY, sx, sy, sw, 20);
		if (searchFocused) {
			Ui.glow(g, sx + sw / 2, sy + 10, sw / 2 + 4, Ui.blue(0x18));
		}
		Ui.box(g, sx, sy, sw, 20, 7, searchFocused ? 0x40000000 : sh ? 0x14FFFFFF : 0x0CFFFFFF, searchFocused ? Ui.blue(0xD0) : 0x1CFFFFFF);
		Ui.icon(g, "search", sx + 8, sy + 5, 10, searchFocused ? 0xFFFFFFFF : Ui.MUTE);
		if (searchText.isEmpty() && !searchFocused) {
			Ui.text(g, font, "Filter mods", sx + 24, sy + 6, Ui.MUTE);
			if (sw >= 140) {
				String k = "Ctrl F";
				int kw = (int) (Ui.width(font, k) * 0.7f) + 8;
				Ui.box(g, sx + sw - kw - 5, sy + 5, kw, 10, 3, 0x10FFFFFF, 0x1CFFFFFF);
				Ui.textScaled(g, font, k, Ui.REG, sx + sw - kw - 1, sy + 7.3f, Ui.MUTE, 0.7f);
			}
		} else {
			String shown = searchText;
			while (Ui.width(font, shown) > sw - 34 && shown.length() > 1) {
				shown = shown.substring(1);
			}
			boolean caret = searchFocused && (System.currentTimeMillis() / 450) % 2 == 0;
			Ui.text(g, font, shown + (caret ? "|" : ""), sx + 24, sy + 6, Ui.TEXT);
		}
		// Ansicht: Karten / Liste
		if (!showView()) {
			return;
		}
		int vx = viewX();
		Ui.box(g, vx, sy, 44, 20, 7, 0x0CFFFFFF, 0x1CFFFFFF);
		boolean gr = grid();
		Ui.box(g, gr ? vx + 2 : vx + 22, sy + 2, 20, 16, 5, 0x24FFFFFF, 0x18FFFFFF);
		boolean h1 = in(mouseX, mouseY, vx, sy, 22, 20), h2 = in(mouseX, mouseY, vx + 22, sy, 22, 20);
		Ui.icon(g, "grid", vx + 7, sy + 5, 10, gr ? 0xFFFFFFFF : h1 ? Ui.TEXT : Ui.MUTE);
		Ui.icon(g, "list", vx + 27, sy + 5, 10, !gr ? 0xFFFFFFFF : h2 ? Ui.TEXT : Ui.MUTE);
	}

	/** Fusszeile: Beschreibung des Mods unter der Maus, sonst kurze Hilfe. */
	private void renderFooter(GuiGraphicsExtractor g) {
		int y = f.py + f.ph - 10 - FOOT_H + 5;
		if (hovered != null && hovered.description != null && !hovered.description.isBlank()) {
			String n = hovered.name + "  ";
			Ui.textScaled(g, font, n, Ui.BOLD, listX, y, 0xFFFFFFFF, 0.8f);
			int nw = (int) (Ui.width(font, n, Ui.BOLD) * 0.8f);
			Ui.textScaled(g, font, Ui.fit(font, hovered.description, (int) ((listW - nw) / 0.8f)), Ui.REG, listX + nw, y, Ui.DIM, 0.8f);
		} else {
			Ui.textScaled(g, font, Ui.fit(font, "Click: on / off   ·   Right-click or gear: settings   ·   Star: favorite   ·   Just type to search", (int) (listW / 0.75f)),
					Ui.REG, listX, y, Ui.MUTE, 0.75f);
		}
	}

	/**
	 * Grosse Karte (beta.69): grosses Symbol auf dunkler Flaeche, darunter die Namensleiste - in Akzentfarbe,
	 * wenn das Modul an ist. Ein Klick schaltet um, Stern und Zahnrad erscheinen beim Hover.
	 */
	private void renderCard(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		float hov = a[1];
		int barH = 22;
		int pad = 5;
		int by = y + CARD_H - barH - pad;
		int bodyH = by - y;
		// Karte: feines Glas mit duennem Rand, beim Hover heller
		Ui.box(g, x, y, w, CARD_H, 11, mulA(lerpColor(0x09FFFFFF, 0x12FFFFFF, hov), vis),
				mulA(lerpColor(0x1AFFFFFF, 0x34FFFFFF, hov), vis));
		g.fill(x + 10, y, x + w - 10, y + 1, mulA(0x10FFFFFF, vis));
		if (on > 0.02f) {
			Ui.glow(g, x + w / 2, y + bodyH / 2 + 2, 34, mulA(Ui.blue(0x1E), on * vis));
		}

		// Symbol: hell und gross, hebt sich beim Hover leicht an
		int is = 32;
		int iy = y + (bodyH - is) / 2 + 2 - Math.round(hov * 2);
		ModIcons.draw(g, m.id, x + (w - is) / 2, iy, is, mulA(lerpColor(0xFFC3CAD6, 0xFFFFFFFF, Math.max(on, hov)), vis));

		// Namensleiste als eingesetzte Pille: aus = Glas, an = Akzentfarbe
		int bx = x + pad;
		int bw = w - pad * 2;
		if (on > 0.02f) {
			Ui.glow(g, x + w / 2, by + barH / 2, bw / 2, mulA(Ui.blue(0x34), on * vis));
		}
		int barCol = lerpColor(lerpColor(0x10FFFFFF, 0x1AFFFFFF, hov), hov > 0.5f ? Ui.BLUE_HI : Ui.BLUE, on);
		int barRing = lerpColor(0x16FFFFFF, 0x50FFFFFF, on);
		Ui.box(g, bx, by, bw, barH, 7, mulA(barCol, vis), mulA(barRing, vis));
		if (on > 0.02f) {
			g.fill(bx + 6, by + 1, bx + bw - 6, by + 2, mulA(0x30FFFFFF, on * vis));
		}
		int textW = bw - 10;
		int nw = Ui.width(font, m.name);
		int nameCol = mulA(lerpColor(lerpColor(0xFFC9D0DC, 0xFFFFFFFF, hov), 0xFFFFFFFF, on), vis);
		if (nw <= textW) {
			Ui.text(g, font, m.name, Ui.REG, bx + (bw - nw) / 2, by + 7, nameCol);
		} else {
			float sc = Math.max(0.72f, textW / (float) nw);
			String n = nw * sc <= textW ? m.name : Ui.fit(font, m.name, (int) (textW / sc));
			float tw = Ui.width(font, n) * sc;
			Ui.textScaled(g, font, n, Ui.REG, bx + (bw - tw) / 2f, by + 7 + (1 - sc) * 4, nameCol, sc);
		}

		// Stern (Favorit) oben links; oben rechts Zahnrad (Hover), Taste oder Status-Punkt
		boolean fav = isFav(m);
		boolean starHover = in(mouseX, mouseY, x + 4, y + 4, 16, 16);
		if (fav || hov > 0.05f) {
			int sc = fav ? (starHover ? 0xFFFFD27A : 0xFFFFC24D) : (starHover ? 0xFFFFFFFF : mulA(0x60FFFFFF, hov));
			Ui.icon(g, "star", x + 8, y + 8, 9, mulA(sc, vis));
		}
		boolean gearHover = in(mouseX, mouseY, cardGearX(x) - 2, y + 4, 18, 18);
		if (hov > 0.05f || gearHover) {
			Ui.fill(g, cardGearX(x) - 2, y + 4, 18, 18, 9, mulA(gearHover ? 0x30FFFFFF : 0x0CFFFFFF, hov * vis));
			Ui.icon(g, "gear", cardGearX(x) + 2, y + 8, 10, mulA(gearHover ? 0xFFFFFFFF : mulA(Ui.DIM, hov), vis));
		} else {
			int dx = x + w - 11;
			if (on > 0.02f) {
				Ui.glow(g, dx + 2, y + 10, 7, mulA(Ui.blue(0x90), on * vis));
			}
			Ui.fill(g, dx, y + 8, 5, 5, 2, mulA(lerpColor(0x28FFFFFF, Ui.BLUE_HI, on), vis));
			if (m.isBound()) {
				String key = Ui.fit(font, m.keyName(), 40);
				int kw = (int) (Ui.width(font, key) * 0.72f) + 8;
				Ui.box(g, dx - kw - 5, y + 5, kw, 11, 4, mulA(0x10FFFFFF, vis), mulA(0x1CFFFFFF, vis));
				Ui.textScaled(g, font, key, Ui.REG, dx - kw - 1, y + 7.5f, mulA(Ui.DIM, vis), 0.72f);
			}
		}
	}

	/** Schalter mit gleitendem Knopf (on = 0..1 animiert). */
	private static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float on, boolean hover, float vis) {
		int off = hover ? 0x40FFFFFF : 0x26FFFFFF;
		Ui.fill(g, x, y, w, h, h / 2, mulA(lerpColor(off, hover ? Ui.BLUE_HI : Ui.BLUE, on), vis));
		int d = h - 4;
		int kx = Math.round(x + 2 + (w - d - 4) * on);
		Ui.fill(g, kx, y + 2, d, d, d / 2, mulA(lerpColor(0xFFC9D0DC, 0xFFFFFFFF, on), vis));
	}

	/** Kompakte Kachel (Listen-Ansicht): Symbol, Name, Zustand, Zahnrad und Schalter. */
	private void renderTile(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		Ui.box(g, x, y, w, TILE_H, 10, mulA(lerpColor(0x09FFFFFF, 0x12FFFFFF, a[1]), vis), mulA(lerpColor(0x18FFFFFF, 0x30FFFFFF, a[1]), vis));

		// Symbol
		Ui.box(g, x + 6, y + 6, 28, 28, 8, mulA(lerpColor(0x0CFFFFFF, Ui.blue(0xD0), on), vis), mulA(lerpColor(0x14FFFFFF, 0x50FFFFFF, on), vis));
		ModIcons.draw(g, m.id, x + 11, y + 11, 18, mulA(lerpColor(0xFFC3CAD6, 0xFFFFFFFF, on), vis));

		// Name + Zustand
		int textW = gearX(x) - (x + 42) - 6;
		int nw = Ui.width(font, m.name);
		boolean fav = isFav(m);
		int nameW = textW - (fav ? 10 : 0);
		if (nw <= nameW) {
			Ui.text(g, font, m.name, x + 42, y + 10, mulA(0xFFFFFFFF, vis));
		} else {
			float sc = Math.max(0.72f, nameW / (float) nw);
			String n = nw * sc <= nameW ? m.name : Ui.fit(font, m.name, (int) (nameW / sc));
			Ui.textScaled(g, font, n, Ui.REG, x + 42, y + 10 + (1 - sc) * 4, mulA(0xFFFFFFFF, vis), sc);
			nw = (int) (Ui.width(font, n) * sc);
		}
		if (fav) {
			Ui.icon(g, "star", x + 42 + Math.min(nw, nameW) + 3, y + 10, 7, mulA(0xFFFFC24D, vis));
		}
		String state = m.enabled ? "Enabled" : "Disabled";
		Ui.textScaled(g, font, state, Ui.LIGHT, x + 42, y + 23, mulA(m.enabled ? Ui.BLUE_TEXT : Ui.MUTE, vis), 0.8f);
		if (m.isBound()) {
			int sw = (int) (Ui.width(font, state, Ui.LIGHT) * 0.8f);
			String key = Ui.fit(font, m.keyName(), Math.max(10, textW - sw - 18));
			int kw = (int) (Ui.width(font, key) * 0.75f) + 8;
			int kx = x + 42 + sw + 6;
			Ui.fill(g, kx, y + 22, kw, 9, 4, mulA(0x1CFFFFFF, vis));
			Ui.textScaled(g, font, key, Ui.REG, kx + 4, y + 23.5f, mulA(Ui.DIM, vis), 0.75f);
		}

		// Zahnrad + Schalter
		boolean gearHover = in(mouseX, mouseY, gearX(x), y + 11, 18, 18);
		Ui.iconButton(g, "gear", gearX(x), y + 11, 18, gearHover, 0x40FFFFFF, Ui.DIM);
		boolean swHover = in(mouseX, mouseY, switchX(x), y + 13, 24, 14);
		toggle(g, switchX(x), y + 13, 24, 14, on, swHover, vis);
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

		if (button == 0 && in(mx, my, closeX(), searchY(), 20, 20)) {
			MenuFrame.click();
			onClose();
			return true;
		}
		if (button == 0 && in(mx, my, listX, searchY(), 20, 20)) {
			// Zurueck: erst Suche leeren, dann zu "All", dann schliessen
			MenuFrame.click();
			if (!searchText.isEmpty()) {
				searchText = "";
				searchFocused = false;
			} else if (favorites || category != ModIcons.CAT_ALL) {
				favorites = false;
				category = ModIcons.CAT_ALL;
			} else {
				onClose();
				return true;
			}
			resetAnim();
			return true;
		}
		searchFocused = button == 0 && in(mx, my, searchX(), searchY(), searchW(), 20);
		if (searchFocused) {
			return true;
		}
		if (button == 0 && showView() && in(mx, my, viewX(), searchY(), 44, 20)) {
			boolean toList = mx >= viewX() + 22;
			if (toList == grid()) {
				Settings.CL_MENU_VIEW.setText(toList ? "list" : "grid");
				Settings.save();
				MenuFrame.click();
				resetAnim();
			}
			return true;
		}
		// Reiter
		if (button == 0) {
			for (int i = 0; i < TAB_NAMES.length; i++) {
				if (tabHit(mx, my, i)) {
					MenuFrame.click();
					favorites = TAB_CAT[i] < 0;
					if (!favorites) {
						category = TAB_CAT[i];
					}
					searchText = "";
					resetAnim();
					return true;
				}
			}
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
			boolean settings = button == 1;
			if (button == 0 && grid()) {
				if (in(mx, my, x + 4, y + 4, 16, 16)) {
					toggleFav(m);
					MenuFrame.click();
					return true;
				}
				settings = in(mx, my, cardGearX(x) - 2, y + 4, 18, 18);
			} else if (button == 0) {
				settings = in(mx, my, gearX(x) - 1, y + 10, 20, 20);
			}
			if (settings) {
				MenuFrame.click();
				minecraft.setScreen(new ModSettingsScreen(this, m));
				return true;
			}
			if (button == 2) {
				toggleFav(m);
				MenuFrame.click();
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
			favorites = TAB_CAT[i] < 0;
			if (!favorites) {
				category = TAB_CAT[i];
			}
			searchText = "";
			resetAnim();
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
