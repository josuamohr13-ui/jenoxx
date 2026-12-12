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
 * JenoXx Mod-Menue (JenoXx 2.0): Glas-Fenster mit Seitenleiste, Kopf mit Filter und Sortierung, Reiter mit Anzahl und
 * grosse Karten (Symbol mit Leuchten, Namensleiste in der Akzentfarbe = an). Klick schaltet um, Rechtsklick oder
 * Zahnrad oeffnet die Einstellungen, Stern oder Mittelklick merkt Favoriten.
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
	private static final String[] TAB_NAMES = {"All", "Enabled", "Favorites", "Performance", "HUD", "Camera", "Visual", "Gameplay"};
	private static final int[] TAB_CAT = {ModIcons.CAT_ALL, -2, -1, ModIcons.CAT_PERFORMANCE, ModIcons.CAT_HUD, ModIcons.CAT_CAMERA, ModIcons.CAT_VISUAL, ModIcons.CAT_GAMEPLAY};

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
		if (focusSearch) {
			focusSearch = false;
			tab = TAB_MODS;
			searchFocused = true;
		}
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
	 * JenoXx 2.0: Kopf mit grossem Titel, Filter, Sortierung und Schliessen; darunter Kategorie-Reiter mit Anzahl und
	 * gleitender Akzent-Linie; dann grosse Karten (Symbol mit Leuchten, unten eine Leiste: Akzent = an, grau = aus).
	 */
	private static final int CARD_GAP = 8;
	private static final String[] SORT_NAMES = {"Sort", "A-Z", "Active"};
	static int sort = 0;
	static boolean focusSearch = false;
	private int gx, gw;
	private final int[] tabXs = new int[TAB_NAMES.length];
	private final int[] tabWs = new int[TAB_NAMES.length];
	private boolean tabCounts = true;
	private float tabScale = 1f;
	private float tabLine = -1, tabLineW = 0;

	private void layoutColumns() {
		gx = f.cx;
		gw = f.cw - 8;
	}

	private int headY() { return f.cy; }
	private int tabY() { return f.cy + 32; }
	private int gridY() { return f.cy + 58; }
	private int gridH() { return f.py + f.ph - 14 - FOOT_H - gridY(); }

	private int columns() {
		if (tiles()) {
			return gw < 300 ? 2 : 3; // Kacheln: drei nebeneinander
		}
		return gw < 320 ? 1 : 2; // Liste: zwei nebeneinander
	}

	private int tileW() {
		return (gw - CARD_GAP * (columns() - 1)) / columns();
	}

	private int cardH() {
		if (tiles()) {
			return Mth.clamp(Math.min(Math.round(tileW() * 0.30f), Math.round(gridH() * 0.42f)), 64, 80);
		}
		return 46;
	}

	private int tileX(int i) {
		return gx + (i % columns()) * (tileW() + CARD_GAP);
	}

	/** Oberkante einer Karte (2 Pixel Luft fuer das Anheben bei Hover). */
	private int tileY(int i) {
		return gridY() + 3 + (i / columns()) * (cardH() + CARD_GAP) - Math.round(scrollAnim);
	}

	private int contentH(int count) {
		int rows = (count + columns() - 1) / columns();
		return rows == 0 ? 0 : rows * (cardH() + CARD_GAP) - CARD_GAP + 6;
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

	private int closeX() { return f.cx + f.cw - 20; }
	private int sortW() { return Ui.width(font, SORT_NAMES[sort]) + 30; }
	private int sortX() { return closeX() - 6 - sortW(); }
	private int searchW() { return f.cw < 460 ? 96 : 180; }
	/** Profil-Knopf links neben der Sortierung (nur wenn Platz ist). */
	private String profName() { return Ui.fit(font, Profiles.current(), 70); }
	private int profW() { return Ui.width(font, profName()) + 30; }
	private int profX() { return sortX() - 6 - profW(); }
	private boolean showProf() { return profX() - 6 - searchW() >= f.cx + titleW() + 10; }
	private int searchX() { return (showProf() ? profX() : sortX()) - 6 - searchW(); }
	private int titleW() { return (int) (Ui.width(font, "Mods", Ui.BOLD) * 1.7f); }
	/** Sortierung nur, wenn sie nicht in den Titel ragt (kleine Fenster). */
	private boolean showSort() { return searchX() >= f.cx + titleW() + 10; }
	private int fieldX() { return showSort() ? searchX() : closeX() - 6 - searchW(); }

	private void layoutTabs() {
		for (int pass = 0; pass < 3; pass++) {
			tabCounts = pass == 0;
			tabScale = pass == 2 ? 0.8f : 1f;
			int gap = pass == 0 ? 16 : pass == 1 ? 12 : 8;
			int x = f.cx + 9;
			for (int i = 0; i < TAB_NAMES.length; i++) {
				int w = (int) (Ui.width(font, TAB_NAMES[i]) * tabScale)
						+ (tabCounts ? (int) (Ui.width(font, String.valueOf(tabCount(i))) * 0.72f) + 5 : 0);
				tabXs[i] = x;
				tabWs[i] = w;
				x += w + gap;
			}
			if (x - gap + 9 <= f.cx + f.cw) {
				return;
			}
		}
	}

	private int tabHit(double mx, double my) {
		for (int i = 0; i < TAB_NAMES.length; i++) {
			if (in(mx, my, tabXs[i] - 4, tabY() - 4, tabWs[i] + 8, 20)) {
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

	// Karten: Stern und Zahnrad oben rechts (bei Hover)
	private static boolean tiles() { return Settings.CL_MOD_LAYOUT.get() == 0; }
	/** Schmale Kacheln (kleines Fenster): Schalter oben rechts neben der Symbol-Kachel, Name darunter in voller Breite. */
	private boolean compactTile() { return tileW() < 150; }
	private int tStarX(int x) { return compactTile() ? x + tileW() - 72 : x + tileW() - 44; }
	private int tGearX(int x) { return compactTile() ? x + tileW() - 54 : x + tileW() - 26; }
	/** Oberkante von Stern/Zahnrad in einer Kachel (ohne Anheben bei Hover). */
	private int tIconY(int y) { return compactTile() ? y + 10 + (Mth.clamp(cardH() - 42, 22, 34) - 16) / 2 : y + 8; }
	private int starX(int x) { return tiles() ? tStarX(x) : x + tileW() - 76; }
	private int gearX(int x) { return tiles() ? tGearX(x) : x + tileW() - 58; }
	/** Oberkante von Stern/Zahnrad in einer Karte. */
	private int iconY(int y) { return tiles() ? tIconY(y) - 2 : y + (cardH() - 16) / 2; }

	// ---- Zeichnen ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			extractBlurredBackground(g);
			g.fill(0, 0, width, height, 0x18000000);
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
		f.drawOverlay(g, font);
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
		Ui.textScaled(g, font, "Mods", Ui.BOLD, f.cx, headY() + 3, 0xFFFFFFFF, 1.7f);
		renderHead(g, mouseX, mouseY);
		renderTabs(g, mouseX, mouseY, dt);

		scroll = Mth.clamp(scroll, 0, maxScroll(mods.size()));
		scrollAnim += (scroll - scrollAnim) * Math.min(1f, dt * 16f);
		if (Math.abs(scrollAnim - scroll) < 0.5f) {
			scrollAnim = scroll;
		}
		if (mods.isEmpty()) {
			int cy = gridY() + gridH() / 2 - 8;
			boolean favEmpty = favorites && searchText.isBlank();
			Ui.glow(g, gx + gw / 2, cy - 28, 40, Ui.blue(0x22));
			Ui.box(g, gx + gw / 2 - 18, cy - 46, 36, 36, 11, 0x50000000, 0x26FFFFFF);
			Ui.sheen(g, gx + gw / 2 - 18, cy - 46, 36, 36, 11, 0x10);
			Ui.icon(g, favEmpty ? "star" : "search", gx + gw / 2 - 7, cy - 35, 14, 0x80FFFFFF);
			Ui.center(g, font, favEmpty ? "No favorites yet" : enabledOnly && searchText.isBlank() ? "No mods enabled" : "No mods found", gx + gw / 2, cy, Ui.TEXT);
			if (favEmpty) {
				Ui.center(g, font, "Click the star on a mod (or middle-click it) to pin it here.", gx + gw / 2, cy + 12, Ui.MUTE);
			}
		}
		hovered = null;
		g.enableScissor(gx - 2, gridY(), gx + gw + 2, gridY() + gridH());
		int w = tileW();
		int h = cardH();
		boolean canHover = inList(mouseX, mouseY) && !dragBar;
		for (int i = 0; i < mods.size(); i++) {
			ClientModule m = mods.get(i);
			int x = tileX(i);
			int y = tileY(i);
			float[] a = anim.computeIfAbsent(m, k -> new float[]{k.enabled ? 1 : 0, 0});
			boolean hov = canHover && in(mouseX, mouseY, x, y, w, h);
			if (hov) {
				hovered = m;
			}
			a[0] += ((m.enabled ? 1 : 0) - a[0]) * Math.min(1f, dt * 14f);
			a[1] += ((hov ? 1 : 0) - a[1]) * Math.min(1f, dt * 18f);
			if (y + h < gridY() || y - 4 > gridY() + gridH()) {
				continue;
			}
			// Karten steigen nacheinander auf
			float t = Mth.clamp((now - shownAt - Math.min(i, 30) * 12) / 220f, 0f, 1f);
			float e = 1f - (1f - t) * (1f - t);
			renderCard(g, m, x, y + Math.round((1f - e) * 8), w, h, canHover ? mouseX : -1, mouseY, a, e);
		}
		g.disableScissor();
		int max = maxScroll(mods.size());
		if (max > 0) {
			Ui.scrollbar(g, barX(), gridY(), gridH(), contentH(mods.size()), gridH(), Math.round(scrollAnim),
					dragBar || in(mouseX, mouseY, barX() - 3, gridY(), 10, gridH()));
		}
		renderFooter(g, mods);
	}

	/** Reiter als schwarze Kapsel; die gewaehlte Kategorie ist eine weisse Pille, die weich hinueber gleitet. */
	private void renderTabs(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		layoutTabs();
		int y = tabY();
		int last = TAB_NAMES.length - 1;
		int bx = tabXs[0] - 9;
		int bw = tabXs[last] + tabWs[last] + 9 - bx;
		Ui.box(g, bx, y - 5, bw, 22, 11, 0x48000000, 0x16FFFFFF);
		int sel = searchText.isBlank() ? tabIndex() : -1;
		if (sel >= 0) {
			if (tabLine < 0) {
				tabLine = tabXs[sel];
				tabLineW = tabWs[sel];
			}
			float k = Math.min(1f, dt * 18f);
			tabLine += (tabXs[sel] - tabLine) * k;
			tabLineW += (tabWs[sel] - tabLineW) * k;
			Ui.fill(g, Math.round(tabLine) - 7, y - 3, Math.round(tabLineW) + 14, 18, 9, Ui.WHITE);
		}
		for (int i = 0; i < TAB_NAMES.length; i++) {
			// die Pille liegt (fast) unter diesem Reiter -> dunkle Schrift
			boolean on = sel >= 0 && Math.abs(tabLine - tabXs[i]) < tabWs[i] / 2f;
			boolean hov = in(mouseX, mouseY, tabXs[i] - 4, y - 4, tabWs[i] + 8, 20);
			if (hov && !on) {
				Ui.fill(g, tabXs[i] - 7, y - 3, tabWs[i] + 14, 18, 9, 0x14FFFFFF);
			}
			int col = on ? Ui.INK : hov ? 0xFFFFFFFF : 0xFF8E8E96;
			Ui.textScaled(g, font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG, tabXs[i], y + 2 + (1f - tabScale) * 4, col, tabScale);
			if (tabCounts) {
				int nx = tabXs[i] + Ui.width(font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG) + 5;
				Ui.textScaled(g, font, String.valueOf(tabCount(i)), Ui.REG, nx, y + 3.5f, on ? 0xFF5A5A63 : 0xFF5D5D66, 0.72f);
			}
		}
	}

	/** Rechts im Kopf: Filter-Feld, Profil, Sortierung und Schliessen (alles als Kapseln). */
	private void renderHead(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int y = headY();
		int cx = closeX();
		boolean hc = in(mouseX, mouseY, cx, y, 20, 20);
		Ui.box(g, cx, y, 20, 20, 7, hc ? Ui.RED : 0x12FFFFFF, hc ? 0xFFFF7A7E : 0x1EFFFFFF);
		Ui.icon(g, "close", cx + 6, y + 6, 8, hc ? 0xFFFFFFFF : Ui.DIM);
		// Filter
		int sx = fieldX();
		int sw = searchW();
		boolean sh = in(mouseX, mouseY, sx, y, sw, 20);
		if (searchFocused) {
			Ui.glow(g, sx + sw / 2, y + 10, sw / 2 + 6, Ui.blue(0x22));
		}
		Ui.box(g, sx, y, sw, 20, 10, searchFocused ? 0x80000000 : sh ? 0x5C000000 : 0x48000000,
				searchFocused ? Ui.blue(0xD0) : sh ? 0x34FFFFFF : 0x1AFFFFFF);
		Ui.icon(g, "search", sx + 8, y + 6, 8, searchFocused ? Ui.BLUE_TEXT : 0xFF7A7A84);
		if (searchText.isEmpty() && !searchFocused) {
			Ui.text(g, font, "Filter mods", sx + 21, y + 6, 0xFF7A7A84);
			if (sw >= 140) {
				// kleiner Tasten-Hinweis rechts im Feld
				String kb = "Ctrl F";
				int kw = (int) (Ui.width(font, kb) * 0.62f) + 8;
				Ui.box(g, sx + sw - kw - 6, y + 5, kw, 10, 4, 0x10FFFFFF, 0x1AFFFFFF);
				Ui.textScaled(g, font, kb, Ui.REG, sx + sw - kw - 2, y + 7.4f, 0xFF7A7A84, 0.62f);
			}
		} else {
			String shown = searchText;
			while (Ui.width(font, shown) > sw - 30 && shown.length() > 1) {
				shown = shown.substring(1);
			}
			boolean caret = searchFocused && (System.currentTimeMillis() / 450) % 2 == 0;
			Ui.text(g, font, shown + (caret ? "|" : ""), sx + 21, y + 6, 0xFFFFFFFF);
		}
		if (!showSort()) {
			return;
		}
		int ox = sortX();
		int ow = sortW();
		boolean oh = in(mouseX, mouseY, ox, y, ow, 20);
		Ui.box(g, ox, y, ow, 20, 10, oh ? 0x22FFFFFF : 0x10FFFFFF, oh ? 0x38FFFFFF : 0x1CFFFFFF);
		Ui.icon(g, "sliders", ox + 8, y + 6, 8, sort != 0 ? Ui.BLUE_TEXT : 0xFF8E8E96);
		Ui.text(g, font, SORT_NAMES[sort], ox + 20, y + 6, oh ? 0xFFFFFFFF : Ui.TEXT);
		Ui.icon(g, "chevron_down", ox + ow - 12, y + 7, 6, 0xFF7A7A84);
		if (showProf()) {
			int qx = profX();
			int qw = profW();
			boolean qh = in(mouseX, mouseY, qx, y, qw, 20);
			Ui.box(g, qx, y, qw, 20, 10, qh ? Ui.blue(0x34) : Ui.blue(0x18), qh ? Ui.blue(0x90) : Ui.blue(0x50));
			Ui.icon(g, "layout", qx + 8, y + 6, 8, Ui.BLUE_TEXT);
			Ui.text(g, font, profName(), qx + 20, y + 6, qh ? 0xFFFFFFFF : Ui.TEXT);
			Ui.icon(g, "chevron_down", qx + qw - 12, y + 7, 6, 0xFF7A7A84);
		}
	}

	/** Fusszeile: Mod unter der Maus (Name + Beschreibung), sonst Anzahl und kurze Hilfe. */
	private void renderFooter(GuiGraphicsExtractor g, List<ClientModule> mods) {
		int y = f.py + f.ph - 10 - FOOT_H + 4;
		g.fill(gx, y - 6, gx + gw, y - 5, 0x0EFFFFFF);
		if (hovered != null && hovered.description != null && !hovered.description.isBlank()) {
			Ui.fill(g, gx, y + 1, 5, 5, 2, hovered.enabled ? Ui.GREEN : 0xFF4A4A52);
			String n = hovered.name + "   ";
			Ui.textScaled(g, font, n, Ui.BOLD, gx + 10, y, 0xFFFFFFFF, 0.78f);
			int nw = (int) (Ui.width(font, n, Ui.BOLD) * 0.78f) + 10;
			Ui.textScaled(g, font, Ui.fit(font, hovered.description, (int) ((gw - nw) / 0.78f)), Ui.REG, gx + nw, y, Ui.DIM, 0.78f);
			return;
		}
		int on = 0;
		for (ClientModule m : mods) {
			if (m.enabled) {
				on++;
			}
		}
		Ui.fill(g, gx, y + 1, 5, 5, 2, on > 0 ? Ui.GREEN : 0xFF4A4A52);
		String left = on + " of " + mods.size() + " enabled";
		Ui.textScaled(g, font, left, Ui.BOLD, gx + 10, y, 0xFFA1A1AA, 0.75f);
		int lw = (int) (Ui.width(font, left, Ui.BOLD) * 0.75f) + 22;
		String help = "Click: on / off   ·   Right-click or gear: settings   ·   Star or middle-click: favorite   ·   Just type to filter";
		Ui.textScaled(g, font, Ui.fit(font, help, (int) ((gw - lw) / 0.72f)), Ui.REG, gx + lw, y + 0.3f, 0xFF5D5D66, 0.72f);
	}

	/** Erste Zeile der Beschreibung (bis zum ersten Punkt). */
	private static String shortDesc(ClientModule m) {
		String d = m.description == null ? "" : m.description;
		int dot = d.indexOf(". ");
		return dot > 0 ? d.substring(0, dot + 1) : d;
	}

	/** Gemeinsamer Kartenkoerper: dunkles Glas, Glanz, Rand (an = Akzent-Rand und blauer Schein oben links). */
	private void cardBody(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float on, float hov, float vis) {
		if (hov > 0.4f && on < 0.5f) {
			Ui.shadow(g, x, y, w, h, r);
		}
		// an: blauer Schein rund um die Karte (zwei weiche Lagen ausserhalb)
		if (on > 0.02f) {
			Ui.fill(g, x - 4, y - 3, w + 8, h + 8, r + 4, mulA(Ui.blue(0x12), on * vis));
			Ui.fill(g, x - 2, y - 1, w + 4, h + 4, r + 2, mulA(Ui.blue(0x24), on * vis));
		}
		// Milchglas-Karte: leichter Schleier statt tiefem Schwarz
		Ui.fill(g, x, y, w, h, r, mulA(lerpColor(0x26000000, 0x38000000, hov), vis));
		Ui.fill(g, x, y, w, h, r, mulA(lerpColor(0x0EFFFFFF, 0x1CFFFFFF, hov), vis));
		if (on > 0.02f) {
			Ui.fill(g, x, y, w, h, r, mulA(Ui.blue(0x1C), on * vis));
			g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
			Ui.glow(g, x + 16, y + 14, Math.max(50, h + 6), mulA(Ui.blue(0x5A), on * vis));
			Ui.glow(g, x + w - 14, y + h, Math.max(40, h * 3 / 4), mulA(Ui.blue(0x30), on * vis));
			g.disableScissor();
		}
		Ui.sheen(g, x, y, w, h, r, Math.round(0x14 * vis));
		// Rand: aus = feines Weiss, an = kraeftiges Blau mit hellerer Innenkante
		int ring = lerpColor(lerpColor(0x1CFFFFFF, 0x3CFFFFFF, hov), lerpColor(Ui.BLUE, Ui.BLUE_HI, hov), on);
		Ui.ring(g, x, y, w, h, r, mulA(ring, vis));
		if (on > 0.02f) {
			Ui.ring(g, x + 1, y + 1, w - 2, h - 2, Math.max(4, r - 1), mulA(Ui.blue(0x50), on * vis));
		}
	}

	/** Listen-Karte: Symbol-Kachel links, Name + kurze Beschreibung, Schalter rechts; Stern/Zahnrad bei Hover. */
	private void renderCard(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int h, int mouseX, int mouseY, float[] a, float vis) {
		if (tiles()) {
			renderTile(g, m, x, y, w, h, mouseX, mouseY, a, vis);
			return;
		}
		float on = a[0];
		float hov = a[1];
		cardBody(g, x, y, w, h, 11, on, hov, vis);
		// Symbol links in einer eigenen Kachel
		int ib = 30;
		int ix = x + 8, iy = y + (h - ib) / 2;
		Ui.box(g, ix, iy, ib, ib, 9, mulA(lerpColor(0x14FFFFFF, Ui.BLUE, on), vis), mulA(lerpColor(0x16FFFFFF, Ui.BLUE_HI, on), vis));
		ModIcons.draw(g, m.id, ix + 7, iy + 7, 16, mulA(lerpColor(0xFF9A9AA2, 0xFFFFFFFF, Math.max(on, hov * 0.8f)), vis));
		// Name und kurze Beschreibung
		int tx = ix + ib + 9;
		int right = x + w - (hov > 0.05f ? 82 : 42);
		String n = Ui.fit(font, m.name, right - tx);
		Ui.text(g, font, n, Ui.BOLD, tx, y + h / 2 - 10, mulA(lerpColor(0xFFD4D4D8, 0xFFFFFFFF, Math.max(on, hov)), vis));
		int nx = tx + Ui.width(font, n, Ui.BOLD) + 5;
		if (ExtraMods.NEW.contains(m.id) && nx + 22 < right) {
			newBadge(g, nx, y + h / 2 - 10, vis);
		}
		float ds = 0.72f;
		Ui.textScaled(g, font, Ui.fit(font, shortDesc(m), (int) ((right - tx) / ds)), Ui.REG, tx, y + h / 2 + 2.5f, mulA(0xFF84848E, vis), ds);
		// rechts: Schalter
		boolean cardHov = in(mouseX, mouseY, x, y, w, h);
		if (vis > 0.6f) {
			Ui.toggle(g, x + w - 34, y + (h - 12) / 2, 24, 12, m.enabled, cardHov);
		}
		// bei Hover: Stern + Zahnrad; Favorit-Stern bleibt sichtbar
		boolean fav = isFav(m);
		if (hov > 0.05f) {
			boolean gh = in(mouseX, mouseY, gearX(x), iconY(y), 16, 16);
			Ui.box(g, gearX(x), iconY(y), 16, 16, 5, mulA(gh ? 0x30FFFFFF : 0x12FFFFFF, hov * vis), mulA(0x1CFFFFFF, hov * vis));
			Ui.icon(g, "gear", gearX(x) + 4, iconY(y) + 4, 8, mulA(gh ? 0xFFFFFFFF : 0xFFA9A9B2, hov * vis));
		}
		if (fav || hov > 0.05f) {
			boolean sh = in(mouseX, mouseY, starX(x), iconY(y), 16, 16);
			int sc = fav ? (sh ? 0xFFFFD27A : 0xFFFFC24D) : (sh ? 0xFFFFFFFF : 0xFF8A8A94);
			int sx = hov > 0.05f ? starX(x) : x + w - 56;
			Ui.icon(g, "star", sx + 4, iconY(y) + 4, 8, mulA(sc, fav ? vis : hov * vis));
		} else if (m.isBound()) {
			keyChip(g, m, x + w - 42 - chipW(m), y + (h - 10) / 2, vis);
		}
	}

	/** Kachel (3 pro Reihe): Symbol-Kachel oben links, Name + Beschreibung unten links, Schalter unten rechts. */
	private void renderTile(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int h, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		float hov = a[1];
		y -= Math.round(hov * 2);
		cardBody(g, x, y, w, h, 12, on, hov, vis);
		// Symbol-Kachel
		int well = Mth.clamp(h - 42, 22, 34);
		int wx = x + 10, wy = y + 10;
		Ui.box(g, wx, wy, well, well, well * 3 / 10, mulA(lerpColor(0x14FFFFFF, Ui.BLUE, on), vis),
				mulA(lerpColor(0x18FFFFFF, Ui.BLUE_HI, on), vis));
		int is = well - 10;
		ModIcons.draw(g, m.id, wx + 5, wy + 5, is, mulA(lerpColor(0xFF9A9AA2, 0xFFFFFFFF, Math.max(on, hov * 0.8f)), vis));
		// Name + kurze Beschreibung unten links
		boolean compact = compactTile();
		boolean desc = h >= 70 && !compact;
		int tw = 24;
		int nameY = y + h - (desc ? 28 : 19);
		String n = Ui.fit(font, m.name, compact ? w - 20 : w - 20 - tw - 8);
		Ui.text(g, font, n, Ui.BOLD, x + 10, nameY, mulA(lerpColor(0xFFD4D4D8, 0xFFFFFFFF, Math.max(on, hov)), vis));
		if (desc) {
			float ds = 0.68f;
			Ui.textScaled(g, font, Ui.fit(font, shortDesc(m), (int) ((w - 20 - tw - 8) / ds)), Ui.REG, x + 10, nameY + 11.5f,
					mulA(0xFF7A7A84, vis), ds);
		}
		// Schalter unten rechts
		boolean cardHov = in(mouseX, mouseY, x, y, w, h);
		if (vis > 0.6f) {
			Ui.toggle(g, x + w - 10 - tw, compact ? wy + (well - 13) / 2 : y + h - 10 - 13, tw, 13, m.enabled, cardHov);
		}
		// oben rechts: bei Hover Stern + Zahnrad, sonst Favorit / Taste / NEW
		boolean fav = isFav(m);
		if (hov > 0.05f) {
			int iy = tIconY(y);
			boolean gh = in(mouseX, mouseY, tGearX(x), iy, 16, 16);
			Ui.box(g, tGearX(x), iy, 16, 16, 5, mulA(gh ? 0x30FFFFFF : 0x12FFFFFF, hov * vis), mulA(0x1CFFFFFF, hov * vis));
			Ui.icon(g, "gear", tGearX(x) + 4, iy + 4, 8, mulA(gh ? 0xFFFFFFFF : 0xFFA9A9B2, hov * vis));
			boolean sh = in(mouseX, mouseY, tStarX(x), iy, 16, 16);
			int sc = fav ? (sh ? 0xFFFFD27A : 0xFFFFC24D) : (sh ? 0xFFFFFFFF : 0xFF8A8A94);
			Ui.box(g, tStarX(x), iy, 16, 16, 5, mulA(sh ? 0x30FFFFFF : 0x12FFFFFF, hov * vis), mulA(0x1CFFFFFF, hov * vis));
			Ui.icon(g, "star", tStarX(x) + 4, iy + 4, 8, mulA(sc, hov * vis));
		} else {
			int rx = compact ? x + w - 10 - tw - 4 : x + w - 10;
			if (fav) {
				Ui.icon(g, "star", rx - 10, y + 12, 8, mulA(0xFFFFC24D, vis));
				rx -= 14;
			}
			if (m.isBound()) {
				int kw = chipW(m);
				keyChip(g, m, rx - kw, y + 11, vis);
				rx -= kw + 4;
			}
			if (ExtraMods.NEW.contains(m.id)) {
				newBadge(g, rx - 22, y + 11, vis);
			}
		}
	}

	/** Kleine "NEW"-Marke in der Akzentfarbe. */
	private void newBadge(GuiGraphicsExtractor g, int x, int y, float vis) {
		Ui.fill(g, x, y, 22, 10, 5, mulA(Ui.BLUE, vis));
		Ui.textScaled(g, font, "NEW", Ui.BOLD, x + 3.5f, y + 2.4f, mulA(0xFFFFFFFF, vis), 0.62f);
	}

	private int chipW(ClientModule m) {
		return (int) (Ui.width(font, Ui.fit(font, m.keyName(), 40)) * 0.62f) + 8;
	}

	/** Belegte Taste als kleine Tasten-Kappe. */
	private void keyChip(GuiGraphicsExtractor g, ClientModule m, int x, int y, float vis) {
		String k = Ui.fit(font, m.keyName(), 40);
		int kw = chipW(m);
		Ui.fill(g, x, y + 1, kw, 10, 3, mulA(0x40000000, vis));
		Ui.box(g, x, y, kw, 10, 3, mulA(0x16FFFFFF, vis), mulA(0x26FFFFFF, vis));
		Ui.textScaled(g, font, k, Ui.REG, x + 4, y + 2.4f, mulA(0xFFA1A1AA, vis), 0.62f);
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
			} else if (nav == MenuFrame.NAV_MODS || nav == MenuFrame.NAV_SEARCH) {
				MenuFrame.click();
				tab = TAB_MODS;
				searchFocused = nav == MenuFrame.NAV_SEARCH;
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
		if (button == 0 && in(mx, my, closeX(), y0, 20, 20)) {
			MenuFrame.click();
			onClose();
			return true;
		}
		searchFocused = button == 0 && in(mx, my, fieldX(), y0, searchW(), 20);
		if (searchFocused) {
			return true;
		}
		if (button == 0 && showSort() && showProf() && in(mx, my, profX(), y0, profW(), 20)) {
			MenuFrame.click();
			minecraft.setScreen(new ProfilesScreen(this));
			return true;
		}
		if (button == 0 && showSort() && in(mx, my, sortX(), y0, sortW(), 20)) {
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
		int w = tileW();
		int h = cardH();
		for (int i = 0; i < mods.size(); i++) {
			ClientModule m = mods.get(i);
			int x = tileX(i);
			int y = tileY(i);
			if (!in(mx, my, x, y - 2, w, h + 2)) {
				continue;
			}
			boolean star = in(mx, my, starX(x), iconY(y), 16, 16);
			boolean gear = in(mx, my, gearX(x), iconY(y), 16, 16);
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
			if (button == 0 && m.action != null) {
				MenuFrame.click();
				m.action.run();
			} else if (button == 0) {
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
