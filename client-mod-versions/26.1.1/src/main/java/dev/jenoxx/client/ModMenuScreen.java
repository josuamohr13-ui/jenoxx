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
	private int tabGap = 20;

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
			return Mth.clamp(Math.min(Math.round(tileW() * 0.27f), Math.round(gridH() * 0.38f)), 56, 68);
		}
		return 34;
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
			int gap = pass == 0 ? 20 : pass == 1 ? 14 : 10;
			tabGap = gap;
			int x = f.cx + gap / 2 - 2;
			for (int i = 0; i < TAB_NAMES.length; i++) {
				int w = (int) (Ui.width(font, TAB_NAMES[i]) * tabScale)
						+ (tabCounts ? (int) (Ui.width(font, String.valueOf(tabCount(i))) * 0.72f) + 5 : 0);
				tabXs[i] = x;
				tabWs[i] = w;
				x += w + gap;
			}
			if (x - gap / 2 <= f.cx + f.cw) {
				return;
			}
		}
	}

	private int tabHit(double mx, double my) {
		for (int i = 0; i < TAB_NAMES.length; i++) {
			if (in(mx, my, tabXs[i] - Math.max(3, tabGap / 2 - 2), tabY() - 4, tabWs[i] + Math.max(3, tabGap / 2 - 2) * 2, 18)) {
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
	/** Schmale Kacheln (kleines Fenster): ohne Beschreibung. */
	private boolean compactTile() { return tileW() < 150; }
	private int tGearX(int x) { return x + tileW() - 10 - 24 - 6 - 16; }
	private int tStarX(int x) { return tGearX(x) - 17; }
	/** Oberkante von Stern/Zahnrad in einer Kachel. */
	private int tIconY(int y) { return y + 7; }
	private int starX(int x) { return tiles() ? tStarX(x) : x + tileW() - 76; }
	private int gearX(int x) { return tiles() ? tGearX(x) : x + tileW() - 58; }
	/** Oberkante von Stern/Zahnrad in einer Karte. */
	private int iconY(int y) { return tiles() ? tIconY(y) : y + (cardH() - 16) / 2; }

	// ---- Zeichnen ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			extractBlurredBackground(g);
			Ui.veil(g, width, height, 0x22);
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
		Ui.textScaled(g, font, "Mods", Ui.BOLD, f.cx, headY() + 3, Ui.TEXT, 1.7f);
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
			Ui.box(g, gx + gw / 2 - 16, cy - 42, 32, 32, 5, Ui.CARD, Ui.CARD_RING);
			Ui.icon(g, favEmpty ? "star" : "search", gx + gw / 2 - 7, cy - 33, 14, Ui.DIM);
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

	/** Reiter als einzelne Felder mit kleinen Ecken; die gewaehlte Kategorie ist hell gefuellt (dunkle Schrift). */
	private void renderTabs(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		layoutTabs();
		int y = tabY();
		int sel = searchText.isBlank() ? tabIndex() : -1;
		int pad = Math.max(3, tabGap / 2 - 2);
		if (sel >= 0) {
			if (tabLine < 0) {
				tabLine = tabXs[sel];
				tabLineW = tabWs[sel];
			}
			float k = Math.min(1f, dt * 20f);
			tabLine += (tabXs[sel] - tabLine) * k;
			tabLineW += (tabWs[sel] - tabLineW) * k;
		}
		for (int i = 0; i < TAB_NAMES.length; i++) {
			boolean hov = in(mouseX, mouseY, tabXs[i] - pad, y - 4, tabWs[i] + pad * 2, 18);
			if (i != sel) {
				Ui.box(g, tabXs[i] - pad, y - 4, tabWs[i] + pad * 2, 18, 4, hov ? Ui.CARD_HOVER : 0x00000000, hov ? 0xFF45454C : Ui.CARD_RING);
			}
		}
		if (sel >= 0) {
			Ui.fill(g, Math.round(tabLine) - pad, y - 4, Math.round(tabLineW) + pad * 2, 18, 4, Ui.WHITE);
		}
		for (int i = 0; i < TAB_NAMES.length; i++) {
			boolean on = sel >= 0 && Math.abs(tabLine - tabXs[i]) < tabWs[i] / 2f;
			boolean hov = in(mouseX, mouseY, tabXs[i] - pad, y - 4, tabWs[i] + pad * 2, 18);
			int col = on ? Ui.INK : hov ? Ui.TEXT : 0xFFB0B0B6;
			Ui.textScaled(g, font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG, tabXs[i], y + 1 + (1f - tabScale) * 4, col, tabScale);
			if (tabCounts) {
				int nx = tabXs[i] + Ui.width(font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG) + 5;
				Ui.textScaled(g, font, String.valueOf(tabCount(i)), Ui.REG, nx, y + 2.5f, on ? 0xFF55555C : Ui.MUTE, 0.72f);
			}
		}
	}

	/** Rechts im Kopf: Filter-Feld, Profil, Sortierung und Schliessen (alles als Kapseln). */
	private void renderHead(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int y = headY();
		int cx = closeX();
		boolean hc = in(mouseX, mouseY, cx, y, 20, 20);
		Ui.box(g, cx, y, 20, 20, 4, hc ? Ui.RED : Ui.CARD, hc ? Ui.RED : Ui.CARD_RING);
		Ui.icon(g, "close", cx + 6, y + 6, 8, hc ? 0xFFFFFFFF : Ui.DIM);
		// Filter
		int sx = fieldX();
		int sw = searchW();
		boolean sh = in(mouseX, mouseY, sx, y, sw, 20);
		Ui.box(g, sx, y, sw, 20, 4, Ui.FIELD, searchFocused ? Ui.WHITE : sh ? 0xFF45454C : 0xFF2E2E33);
		Ui.icon(g, "search", sx + 8, y + 6, 8, searchFocused ? Ui.TEXT : 0xFF7A7A84);
		if (searchText.isEmpty() && !searchFocused) {
			Ui.text(g, font, "Filter mods", sx + 21, y + 6, 0xFF7A7A84);
			if (sw >= 140) {
				// kleiner Tasten-Hinweis rechts im Feld
				String kb = "Ctrl F";
				int kw = (int) (Ui.width(font, kb) * 0.62f) + 8;
				Ui.box(g, sx + sw - kw - 6, y + 5, kw, 10, 2, Ui.CARD, Ui.CARD_RING);
				Ui.textScaled(g, font, kb, Ui.REG, sx + sw - kw - 2, y + 7.4f, 0xFF7A7A84, 0.62f);
			}
		} else {
			String shown = searchText;
			while (Ui.width(font, shown) > sw - 30 && shown.length() > 1) {
				shown = shown.substring(1);
			}
			boolean caret = searchFocused && (System.currentTimeMillis() / 450) % 2 == 0;
			Ui.text(g, font, shown + (caret ? "|" : ""), sx + 21, y + 6, Ui.TEXT);
		}
		if (!showSort()) {
			return;
		}
		int ox = sortX();
		int ow = sortW();
		boolean oh = in(mouseX, mouseY, ox, y, ow, 20);
		Ui.box(g, ox, y, ow, 20, 4, oh ? Ui.CARD_HOVER : Ui.CARD, oh ? 0xFF45454C : Ui.CARD_RING);
		Ui.icon(g, "sliders", ox + 8, y + 6, 8, sort != 0 ? Ui.TEXT : 0xFF8E8E96);
		Ui.text(g, font, SORT_NAMES[sort], ox + 20, y + 6, Ui.TEXT);
		Ui.icon(g, "chevron_down", ox + ow - 12, y + 7, 6, 0xFF7A7A84);
		if (showProf()) {
			int qx = profX();
			int qw = profW();
			boolean qh = in(mouseX, mouseY, qx, y, qw, 20);
			Ui.box(g, qx, y, qw, 20, 4, qh ? Ui.CARD_HOVER : Ui.CARD, qh ? 0xFF45454C : Ui.CARD_RING);
			Ui.icon(g, "layout", qx + 8, y + 6, 8, 0xFF8E8E96);
			Ui.text(g, font, profName(), qx + 20, y + 6, Ui.TEXT);
			Ui.icon(g, "chevron_down", qx + qw - 12, y + 7, 6, 0xFF7A7A84);
		}
	}

	/** Fusszeile: Mod unter der Maus (Name + Beschreibung), sonst Anzahl und kurze Hilfe. */
	private void renderFooter(GuiGraphicsExtractor g, List<ClientModule> mods) {
		int y = f.py + f.ph - 10 - FOOT_H + 4;
		Ui.hline(g, gx, gx + gw, y - 6, Ui.LINE);
		if (hovered != null && hovered.description != null && !hovered.description.isBlank()) {
			Ui.fill(g, gx, y + 1, 5, 5, 2, hovered.enabled ? Ui.GREEN : 0xFF4A4A52);
			String n = hovered.name + "   ";
			Ui.textScaled(g, font, n, Ui.BOLD, gx + 10, y, Ui.TEXT, 0.78f);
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

	/**
	 * Gemeinsamer Kartenkoerper (Mono): deckende Flaeche mit feinem Rand. An = hellerer Rand und ein heller Strich
	 * links; Hover = etwas heller. Im hellen Modus weisse Karten auf hellgrauem Fenster.
	 */
	private void cardBody(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, float on, float hov, float vis) {
		int base = Ui.pick(Ui.CARD, 0xFFFFFFFF);
		int hover = Ui.pick(Ui.CARD_HOVER, 0xFFF7F7F5);
		int ringOff = Ui.pick(Ui.CARD_RING, 0xFFDDDDD8);
		int ringOn = Ui.pick(0xFF6A6A72, 0xFF8A8A86);
		Ui.fill(g, x, y, w, h, r, mulA(lerpColor(base, hover, hov), vis));
		int ring = lerpColor(lerpColor(ringOff, Ui.pick(0xFF45454C, 0xFFBDBDB8), hov), ringOn, on);
		Ui.ring(g, x, y, w, h, r, mulA(ring, vis));
		if (on > 0.02f) {
			int bh = Math.round((h - 16) * on);
			Ui.fill(g, x + 1, y + (h - bh) / 2, 2, bh, 1, mulA(Ui.WHITE, vis));
		}
	}

	/** Listen-Karte: Symbol, Name und Beschreibung in einer Zeile, Schalter rechts; Stern/Zahnrad bei Hover. */
	private void renderCard(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int h, int mouseX, int mouseY, float[] a, float vis) {
		if (tiles()) {
			renderTile(g, m, x, y, w, h, mouseX, mouseY, a, vis);
			return;
		}
		float on = a[0];
		float hov = a[1];
		cardBody(g, x, y, w, h, 4, on, hov, vis);
		int ic = mulA(lerpColor(0xFF6E6E76, Ui.TEXT, Math.max(on, hov * 0.7f)), vis);
		ModIcons.draw(g, m.id, x + 11, y + (h - 12) / 2, 12, ic);
		int tx = x + 31;
		int right = x + w - (hov > 0.05f ? 82 : 42);
		String n = Ui.fit(font, m.name, right - tx);
		int nameCol = mulA(lerpColor(0xFFB8B8BE, Ui.TEXT, Math.max(on, hov)), vis);
		Ui.text(g, font, n, Ui.BOLD, tx, y + (h - 8) / 2, nameCol);
		int nx = tx + Ui.width(font, n, Ui.BOLD) + 7;
		if (ExtraMods.NEW.contains(m.id) && nx + 22 < right) {
			newBadge(g, nx, y + (h - 10) / 2, vis);
			nx += 27;
		}
		float ds = 0.72f;
		if (nx + 20 < right) {
			Ui.textScaled(g, font, Ui.fit(font, shortDesc(m), (int) ((right - nx) / ds)), Ui.REG, nx, y + (h - 6) / 2f, mulA(Ui.MUTE, vis), ds);
		}
		boolean cardHov = in(mouseX, mouseY, x, y, w, h);
		if (vis > 0.6f) {
			Ui.toggle(g, x + w - 34, y + (h - 12) / 2, 24, 12, m.enabled, cardHov);
		}
		boolean fav = isFav(m);
		if (hov > 0.05f) {
			boolean gh = in(mouseX, mouseY, gearX(x), iconY(y), 16, 16);
			Ui.box(g, gearX(x), iconY(y), 16, 16, 3, mulA(gh ? Ui.WHITE : 0x00000000, hov * vis), mulA(Ui.CARD_RING, hov * vis));
			Ui.icon(g, "gear", gearX(x) + 4, iconY(y) + 4, 8, mulA(gh ? Ui.INK : 0xFFA9A9B2, hov * vis));
		}
		if (fav || hov > 0.05f) {
			boolean sh = in(mouseX, mouseY, starX(x), iconY(y), 16, 16);
			int sc = fav ? 0xFFFFC24D : (sh ? Ui.TEXT : 0xFF8A8A94);
			int sx = hov > 0.05f ? starX(x) : x + w - 56;
			Ui.icon(g, "star", sx + 4, iconY(y) + 4, 8, mulA(sc, fav ? vis : hov * vis));
		} else if (m.isBound()) {
			keyChip(g, m, x + w - 42 - chipW(m), y + (h - 10) / 2, vis);
		}
	}

	/**
	 * Kachel (3 pro Reihe): oben Symbol und Kategorie, rechts oben der Schalter; unten Name und Beschreibung.
	 * Bei Hover erscheinen Stern und Zahnrad links neben dem Schalter.
	 */
	private void renderTile(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int h, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		float hov = a[1];
		cardBody(g, x, y, w, h, 5, on, hov, vis);
		boolean compact = compactTile();
		int ic = mulA(lerpColor(0xFF6E6E76, Ui.TEXT, Math.max(on, hov * 0.7f)), vis);
		ModIcons.draw(g, m.id, x + 11, y + 9, 14, ic);
		if (!compact) {
			int ci = ModIcons.categoryOf(m.id);
			String cat = ci >= 0 && ci < ModIcons.CATEGORIES.length ? ModIcons.CATEGORIES[ci] : "";
			Ui.spaced(g, font, cat, Ui.BOLD, x + 31, y + 13, mulA(Ui.MUTE, vis), 1f, 0.58f);
		}
		boolean cardHov = in(mouseX, mouseY, x, y, w, h);
		if (vis > 0.6f) {
			Ui.toggle(g, x + w - 10 - 24, y + 9, 24, 12, m.enabled, cardHov);
		}
		// Name + kurze Beschreibung unten
		boolean desc = h >= 60 && !compact;
		int nameY = y + h - (desc ? 26 : 17);
		String n = Ui.fit(font, m.name, w - 22);
		Ui.text(g, font, n, Ui.BOLD, x + 11, nameY, mulA(lerpColor(0xFFB8B8BE, Ui.TEXT, Math.max(on, hov)), vis));
		if (desc) {
			float ds = 0.68f;
			Ui.textScaled(g, font, Ui.fit(font, shortDesc(m), (int) ((w - 22) / ds)), Ui.REG, x + 11, nameY + 11.5f, mulA(Ui.MUTE, vis), ds);
		}
		boolean fav = isFav(m);
		int iy = tIconY(y);
		if (hov > 0.05f) {
			boolean gh = in(mouseX, mouseY, tGearX(x), iy, 16, 16);
			Ui.box(g, tGearX(x), iy, 16, 16, 3, mulA(gh ? Ui.WHITE : 0x00000000, hov * vis), mulA(Ui.CARD_RING, hov * vis));
			Ui.icon(g, "gear", tGearX(x) + 4, iy + 4, 8, mulA(gh ? Ui.INK : 0xFFA9A9B2, hov * vis));
			boolean sh = in(mouseX, mouseY, tStarX(x), iy, 16, 16);
			int sc = fav ? 0xFFFFC24D : (sh ? Ui.INK : 0xFF8A8A94);
			Ui.box(g, tStarX(x), iy, 16, 16, 3, mulA(sh ? Ui.WHITE : 0x00000000, hov * vis), mulA(Ui.CARD_RING, hov * vis));
			Ui.icon(g, "star", tStarX(x) + 4, iy + 4, 8, mulA(sc, hov * vis));
		} else {
			int rx = x + w - 10 - 24 - 6;
			if (fav) {
				Ui.icon(g, "star", rx - 9, y + 11, 8, mulA(0xFFFFC24D, vis));
				rx -= 13;
			}
			if (m.isBound()) {
				int kw = chipW(m);
				keyChip(g, m, rx - kw, y + 10, vis);
				rx -= kw + 4;
			}
			if (ExtraMods.NEW.contains(m.id)) {
				newBadge(g, rx - 22, y + 10, vis);
			}
		}
	}

	/** Kleine "NEW"-Marke (hell gefuellt). */
	private void newBadge(GuiGraphicsExtractor g, int x, int y, float vis) {
		Ui.fill(g, x, y, 22, 10, 2, mulA(Ui.WHITE, vis));
		Ui.textScaled(g, font, "NEW", Ui.BOLD, x + 3.5f, y + 2.4f, mulA(Ui.INK, vis), 0.62f);
	}

	private int chipW(ClientModule m) {
		return (int) (Ui.width(font, Ui.fit(font, m.keyName(), 40)) * 0.62f) + 8;
	}

	/** Belegte Taste als kleine Tasten-Kappe. */
	private void keyChip(GuiGraphicsExtractor g, ClientModule m, int x, int y, float vis) {
		String k = Ui.fit(font, m.keyName(), 40);
		int kw = chipW(m);
		Ui.box(g, x, y, kw, 10, 2, mulA(Ui.FIELD, vis), mulA(0xFF3A3A40, vis));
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
