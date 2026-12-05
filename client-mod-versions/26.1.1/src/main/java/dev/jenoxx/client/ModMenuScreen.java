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
	private static final int TILE_H = 34;
	private static final int CARD_H = 58;
	private static final int GAP = 8;
	private static final int HEAD = 28;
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

	/**
	 * beta.71: drei Spalten - links Kategorien (mit Statistik), in der Mitte breite Mod-Karten
	 * (Symbol, Name, Beschreibung, Kategorie, Taste, Schalter), rechts Details zum ausgewaehlten Mod.
	 */
	private int railX, railW, gx, gw, detX, detW;
	private ClientModule detail;
	private ClientModule hoverCand;
	private long hoverSince;
	private float railSelY = -1;
	private int[] detToggle = new int[4];
	private int[] detOpen = new int[4];
	private int[] detStar = new int[4];

	private void layoutColumns() {
		railX = f.cx;
		railW = f.cw >= 600 ? 128 : 30;
		detW = f.cw >= 720 ? Math.min(236, f.cw / 4) : 0;
		detX = f.cx + f.cw - detW;
		gx = railX + railW + 14;
		gw = (detW > 0 ? detX - 16 : f.cx + f.cw - 8) - gx;
	}

	private int gridY() {
		return listY;
	}

	private int gridH() {
		return f.py + f.ph - 10 - FOOT_H - gridY();
	}

	private int columns() {
		if (grid()) {
			return Mth.clamp((gw + GAP) / (200 + GAP), 1, 4);
		}
		return 1;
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

	private static boolean in(double mx, double my, int[] r) {
		return r[2] > 0 && Ui.in(mx, my, r[0], r[1], r[2], r[3]);
	}

	private boolean inList(double mx, double my) {
		return in(mx, my, gx - 2, gridY(), gw + 4, gridH());
	}

	private int barX() {
		return gx + gw + 3;
	}

	// Elemente in Karte / Zeile (gleich fuer beide Ansichten)
	private int switchX(int x) { return x + tileW() - 36; }
	private int switchY(int y) { return y + (itemH() - 14) / 2; }
	private int gearX(int x) { return x + tileW() - 58; }
	private int starX(int x) { return x + tileW() - 16; }

	private int searchW() { return f.cw < 560 ? 116 : 190; }
	private int searchX() { return closeX() - 6 - searchW(); }
	private int closeX() { return f.cx + f.cw - 20; }
	private int titleX() { return f.cx + 28; }
	/** Ansicht-Umschalter nur, wenn er nicht in Titel / Untertitel ragt (kleine Fenster). */
	private boolean showView() { return viewX() >= titleX() + titleBlockW + 8; }
	private int titleBlockW = 0;
	private int searchY() { return f.cy + 2; }
	private int viewX() { return searchX() - 50; }

	private boolean railIcons() {
		return railW < 60;
	}

	private int railItemY(int i) {
		return listY + (railIcons() ? 0 : 16) + i * railStep();
	}

	private int railStep() {
		int room = f.py + f.ph - 12 - listY - (railIcons() ? 0 : 16);
		return Mth.clamp(room / TAB_NAMES.length, 20, 25);
	}

	private int railHit(double mx, double my) {
		for (int i = 0; i < TAB_NAMES.length; i++) {
			if (in(mx, my, railX, railItemY(i), railW, 22)) {
				return i;
			}
		}
		return -1;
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
		String sub = mods.size() + (mods.size() == 1 ? " mod" : " mods") + "  ·  " + on + " on";
		int tw = (int) (Ui.width(font, title, Ui.BOLD) * 1.5f);
		titleBlockW = tw + 10 + (int) (Ui.width(font, sub) * 0.8f);
		Ui.textScaled(g, font, title, Ui.BOLD, titleX(), searchY() + 3, 0xFFFFFFFF, 1.5f);
		if (titleX() + titleBlockW + 6 <= (showView() ? viewX() : searchX())) {
			Ui.textScaled(g, font, sub, Ui.REG, titleX() + tw + 10, searchY() + 8.5f, Ui.MUTE, 0.8f);
		}
		renderHeadButtons(g, mouseX, mouseY);
		renderSearch(g, mouseX, mouseY);
		renderRail(g, mouseX, mouseY, dt);

		scroll = Mth.clamp(scroll, 0, maxScroll(mods.size()));
		scrollAnim += (scroll - scrollAnim) * Math.min(1f, dt * 16f);
		if (Math.abs(scrollAnim - scroll) < 0.5f) {
			scrollAnim = scroll;
		}
		if (mods.isEmpty()) {
			int cy = gridY() + gridH() / 2;
			Ui.icon(g, favorites && searchText.isBlank() ? "star" : "search", gx + gw / 2 - 9, cy - 24, 18, 0x50FFFFFF);
			Ui.center(g, font, favorites && searchText.isBlank() ? "No favorites yet" : "No mods found", gx + gw / 2, cy, Ui.DIM);
			if (favorites && searchText.isBlank()) {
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
			a[1] += ((hov ? 1 : 0) - a[1]) * Math.min(1f, dt * 16f);
			if (y + itemH() < gridY() || y > gridY() + gridH()) {
				continue;
			}
			// Karten erscheinen nacheinander (leicht von unten)
			float t = Mth.clamp((now - shownAt - Math.min(i, 24) * 14) / 220f, 0f, 1f);
			float e = 1f - (1f - t) * (1f - t);
			int dy = Math.round((1f - e) * 10);
			if (grid()) {
				renderCard(g, m, x, y + dy, w, canHover ? mouseX : -1, mouseY, a, e);
			} else {
				renderTile(g, m, x, y + dy, w, canHover ? mouseX : -1, mouseY, a, e);
			}
		}
		g.disableScissor();
		// Details folgen der Maus - aber erst nach kurzem Verweilen (sonst springt es beim Hinueberfahren)
		if (hovered != hoverCand) {
			hoverCand = hovered;
			hoverSince = now;
		} else if (hovered != null && now - hoverSince > 180) {
			detail = hovered;
		}
		if (detail == null || !mods.contains(detail)) {
			detail = mods.isEmpty() ? null : mods.get(0);
		}

		int max = maxScroll(mods.size());
		if (max > 0) {
			Ui.scrollbar(g, barX(), gridY(), gridH(), contentH(mods.size()), gridH(), Math.round(scrollAnim),
					dragBar || in(mouseX, mouseY, barX() - 3, gridY(), 10, gridH()));
		}
		if (detW > 0) {
			renderDetail(g, mouseX, mouseY, dt);
		}
		renderFooter(g);
	}

	/** Kategorien links: Symbol, Name, Anzahl; die aktive mit Akzent. Darunter eine kleine Statistik. */
	private void renderRail(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		boolean icons = railIcons();
		int x = railX;
		int w = railW;
		if (!icons) {
			Ui.spaced(g, font, "CATEGORIES", Ui.BOLD, x + 4, listY + 2, Ui.MUTE, 0.9f, 0.62f);
		}
		int sel = searchText.isBlank() ? tabIndex() : -1;
		if (sel >= 0) {
			float ty = railItemY(sel);
			if (railSelY < 0) {
				railSelY = ty;
			}
			railSelY += (ty - railSelY) * Math.min(1f, dt * 18f);
			int sy = Math.round(railSelY);
			Ui.box(g, x, sy, w, 22, 8, Ui.blue(0x2C), Ui.blue(0x5A));
			Ui.glow(g, x + 2, sy + 11, 16, Ui.blue(0x70));
			Ui.fill(g, x, sy + 5, 2, 12, 1, Ui.BLUE_HI);
		}
		for (int i = 0; i < TAB_NAMES.length; i++) {
			int y = railItemY(i);
			boolean on = i == sel;
			boolean hov = in(mouseX, mouseY, x, y, w, 22);
			if (!on && hov) {
				Ui.fill(g, x, y, w, 22, 8, 0x0EFFFFFF);
			}
			int col = on ? 0xFFFFFFFF : hov ? Ui.TEXT : Ui.DIM;
			int ic = i == 1 && !on && !favs().isEmpty() ? 0xFFFFC24D : on ? Ui.BLUE_TEXT : col;
			if (icons) {
				Ui.icon(g, TAB_ICONS[i], x + (w - 10) / 2, y + 6, 10, ic);
				continue;
			}
			Ui.icon(g, TAB_ICONS[i], x + 9, y + 6, 10, ic);
			Ui.text(g, font, TAB_NAMES[i], on ? Ui.BOLD : Ui.REG, x + 26, y + 7, col);
			String n = String.valueOf(tabCount(i));
			int nw = (int) (Ui.width(font, n) * 0.78f);
			Ui.textScaled(g, font, n, Ui.REG, x + w - 9 - nw, y + 8, on ? Ui.BLUE_TEXT : Ui.MUTE, 0.78f);
		}
		if (icons) {
			return;
		}
		// Statistik: wie viele Mods laufen
		int total = MenuFrame.count(ModIcons.CAT_ALL);
		int en = 0;
		for (ClientModule m : ClientModule.ALL) {
			if (!m.menuHidden && m.enabled) {
				en++;
			}
		}
		int cy = f.py + f.ph - 12 - 46;
		if (cy > railItemY(TAB_NAMES.length - 1) + 34) {
			Ui.box(g, x, cy, w, 46, 10, 0x0AFFFFFF, 0x18FFFFFF);
			Ui.spaced(g, font, "ACTIVE", Ui.BOLD, x + 10, cy + 8, Ui.MUTE, 0.9f, 0.62f);
			Ui.textScaled(g, font, String.valueOf(en), Ui.BOLD, x + 10, cy + 17, 0xFFFFFFFF, 1.25f);
			int ew = (int) (Ui.width(font, String.valueOf(en), Ui.BOLD) * 1.25f);
			Ui.textScaled(g, font, "/ " + total, Ui.REG, x + 14 + ew, cy + 20, Ui.MUTE, 0.8f);
			int bw = w - 20;
			Ui.fill(g, x + 10, cy + 35, bw, 3, 1, 0x1CFFFFFF);
			int fw = Math.max(3, bw * en / Math.max(1, total));
			Ui.glow(g, x + 10 + fw, cy + 36, 8, Ui.blue(0x80));
			Ui.fill(g, x + 10, cy + 35, fw, 3, 1, Ui.BLUE);
		}
	}

	/** Rechte Spalte: grosses Symbol, Name, Kategorie, Schalter, Taste, Beschreibung und die Einstellungen in Kurzform. */
	private void renderDetail(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
		int x = detX;
		int y = listY;
		int w = detW;
		int h = f.py + f.ph - 12 - listY;
		Ui.box(g, x, y, w, h, 14, 0x0BFFFFFF, 0x1CFFFFFF);
		g.fill(x + 14, y, x + w - 14, y + 1, 0x14FFFFFF);
		detToggle[2] = 0;
		detOpen[2] = 0;
		detStar[2] = 0;
		ClientModule m = detail;
		if (m == null) {
			Ui.center(g, font, "Hover a mod", x + w / 2, y + h / 2 - 4, Ui.MUTE);
			return;
		}
		float on = anim.containsKey(m) ? anim.get(m)[0] : (m.enabled ? 1 : 0);
		g.enableScissor(x, y, x + w, y + h);
		int cx = x + w / 2;
		// Kopf
		Ui.glow(g, cx, y + 46, 70, Ui.blue(0x10 + Math.round(0x34 * on)));
		Ui.box(g, cx - 27, y + 18, 54, 54, 15, lerpColor(0x12FFFFFF, Ui.BLUE, on), lerpColor(0x24FFFFFF, 0x80FFFFFF, on));
		if (on > 0.02f) {
			g.fill(cx - 16, y + 19, cx + 16, y + 20, mulA(0x50FFFFFF, on));
		}
		ModIcons.draw(g, m.id, cx - 16, y + 29, 32, 0xFFFFFFFF);
		detStar = new int[]{x + w - 24, y + 10, 14, 14};
		boolean fav = isFav(m);
		boolean sh = in(mouseX, mouseY, detStar);
		Ui.icon(g, "star", x + w - 22, y + 12, 10, fav ? (sh ? 0xFFFFD27A : 0xFFFFC24D) : sh ? 0xFFFFFFFF : 0x50FFFFFF);
		String name = Ui.fit(font, m.name, (int) ((w - 20) / 1.3f));
		float nw = Ui.width(font, name, Ui.BOLD) * 1.3f;
		Ui.textScaled(g, font, name, Ui.BOLD, cx - nw / 2f, y + 80, 0xFFFFFFFF, 1.3f);
		String cat = catLabel(m);
		if (!cat.isEmpty()) {
			int cw = (int) (Ui.width(font, cat) * 0.7f) + 12;
			Ui.box(g, cx - cw / 2, y + 96, cw, 12, 6, 0x10FFFFFF, 0x1EFFFFFF);
			Ui.textScaled(g, font, cat, Ui.REG, cx - cw / 2 + 6, y + 98.6f, Ui.DIM, 0.7f);
		}
		// Schalter
		int ry = y + 116;
		Ui.box(g, x + 10, ry, w - 20, 26, 9, lerpColor(0x0AFFFFFF, Ui.blue(0x22), on), lerpColor(0x18FFFFFF, Ui.blue(0x60), on));
		Ui.text(g, font, m.enabled ? "Enabled" : "Disabled", Ui.BOLD, x + 19, ry + 9, m.enabled ? 0xFFFFFFFF : Ui.DIM);
		detToggle = new int[]{x + w - 48, ry + 6, 28, 14};
		toggle(g, detToggle[0], detToggle[1], 28, 14, on, in(mouseX, mouseY, detToggle), 1f);
		// Taste
		int ky = ry + 32;
		Ui.textScaled(g, font, "Hotkey", Ui.REG, x + 12, ky + 2, Ui.MUTE, 0.8f);
		String key = m.isBound() ? m.keyName() : "None";
		int kw = (int) (Ui.width(font, key) * 0.75f) + 10;
		Ui.box(g, x + w - 12 - kw, ky, kw, 12, 4, 0x12FFFFFF, 0x20FFFFFF);
		Ui.textScaled(g, font, key, Ui.REG, x + w - 7 - kw, ky + 2.5f, m.isBound() ? Ui.TEXT : Ui.MUTE, 0.75f);
		// Beschreibung
		int dy = ky + 22;
		g.fill(x + 12, dy - 5, x + w - 12, dy - 4, 0x12FFFFFF);
		if (m.description != null && !m.description.isBlank()) {
			List<String> lines = wrap(m.description, (int) ((w - 24) / 0.82f));
			for (int i = 0; i < Math.min(5, lines.size()); i++) {
				String l = i == 4 && lines.size() > 5 ? Ui.fit(font, lines.get(i) + " ...", (int) ((w - 24) / 0.82f)) : lines.get(i);
				Ui.textScaled(g, font, l, Ui.REG, x + 12, dy, Ui.DIM, 0.82f);
				dy += 10;
			}
			dy += 6;
		}
		// Einstellungen in Kurzform
		int btnY = y + h - 30;
		List<Setting> list = new ArrayList<>();
		for (Setting s : m.settings) {
			if (s.type != Setting.Type.HEADER && s.type != Setting.Type.BUTTON && s.isVisible()) {
				list.add(s);
			}
		}
		if (!list.isEmpty() && dy + 26 < btnY) {
			Ui.spaced(g, font, "SETTINGS  " + list.size(), Ui.BOLD, x + 12, dy, Ui.MUTE, 0.9f, 0.62f);
			dy += 11;
			int shown = 0;
			for (Setting s : list) {
				if (dy + 13 > btnY - 6) {
					break;
				}
				Ui.box(g, x + 10, dy, w - 20, 13, 4, 0x08FFFFFF, 0);
				int labelW = (int) ((w - 30) * 0.6f / 0.75f);
				Ui.textScaled(g, font, Ui.fit(font, s.label, labelW), Ui.REG, x + 15, dy + 3, Ui.TEXT, 0.75f);
				if (s.type == Setting.Type.COLOR) {
					Ui.swatch(g, x + w - 32, dy + 2, 16, 9, s);
				} else {
					String v = s.type == Setting.Type.BOOL ? (s.bool() ? "On" : "Off") : s.display();
					v = Ui.fit(font, v, (int) ((w - 30) * 0.38f / 0.75f));
					float vw = Ui.width(font, v) * 0.75f;
					int vc = s.type == Setting.Type.BOOL ? (s.bool() ? Ui.BLUE_TEXT : Ui.MUTE) : Ui.DIM;
					Ui.textScaled(g, font, v, Ui.REG, x + w - 15 - vw, dy + 3, vc, 0.75f);
				}
				dy += 15;
				shown++;
			}
			if (shown < list.size() && dy + 9 < btnY - 4) {
				Ui.textScaled(g, font, "+ " + (list.size() - shown) + " more", Ui.REG, x + 15, dy + 1, Ui.MUTE, 0.72f);
			}
		}
		// Knopf
		detOpen = new int[]{x + 10, btnY, w - 20, 20};
		boolean bh = in(mouseX, mouseY, detOpen);
		Ui.glow(g, cx, btnY + 10, w / 2, Ui.blue(bh ? 0x40 : 0x24));
		Ui.box(g, x + 10, btnY, w - 20, 20, 7, bh ? Ui.BLUE_HI : Ui.BLUE, 0x50FFFFFF);
		g.fill(x + 18, btnY + 1, x + w - 18, btnY + 2, 0x40FFFFFF);
		String bl = "Open settings";
		int bw = Ui.width(font, bl, Ui.BOLD) + 14;
		Ui.icon(g, "gear", cx - bw / 2, btnY + 5, 10, 0xFFFFFFFF);
		Ui.text(g, font, bl, Ui.BOLD, cx - bw / 2 + 14, btnY + 6, 0xFFFFFFFF);
		g.disableScissor();
	}

	private List<String> wrap(String text, int maxW) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			String t = line.length() == 0 ? word : line + " " + word;
			if (Ui.width(font, t) > maxW && line.length() > 0) {
				out.add(line.toString());
				line = new StringBuilder(word);
			} else {
				line = new StringBuilder(t);
			}
		}
		if (line.length() > 0) {
			out.add(line.toString());
		}
		return out;
	}

	private static String catLabel(ClientModule m) {
		if (m.menuHidden) {
			return "";
		}
		String c = ModIcons.CATEGORIES[ModIcons.categoryOf(m.id)];
		return c.charAt(0) + c.substring(1).toLowerCase(Locale.ROOT);
	}

	/** Kleines Schild (Kategorie, Taste); gibt die Breite zurueck. */
	private int tag(GuiGraphicsExtractor g, String s, int x, int y, int color, float vis) {
		int w = (int) (Ui.width(font, s) * 0.68f) + 8;
		Ui.box(g, x, y, w, 10, 4, mulA(0x10FFFFFF, vis), mulA(0x1CFFFFFF, vis));
		Ui.textScaled(g, font, s, Ui.REG, x + 4, y + 2.2f, mulA(color, vis), 0.68f);
		return w;
	}

	/** Zurueck-Pfeil links neben dem Titel und Schliessen-Knopf ganz rechts. */
	private void renderHeadButtons(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int y = searchY();
		boolean hb = in(mouseX, mouseY, f.cx, y, 20, 20);
		Ui.fill(g, f.cx, y, 20, 20, 10, hb ? 0x1CFFFFFF : 0x0AFFFFFF);
		Ui.icon(g, "chevron_left", f.cx + 5, y + 5, 10, hb ? 0xFFFFFFFF : Ui.DIM);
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
			Ui.text(g, font, "Search mods", sx + 24, sy + 6, Ui.MUTE);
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

	/** Fusszeile: kurze Hilfe (ohne Detail-Spalte: Beschreibung des Mods unter der Maus). */
	private void renderFooter(GuiGraphicsExtractor g) {
		int y = f.py + f.ph - 10 - FOOT_H + 5;
		if (detW == 0 && hovered != null && hovered.description != null && !hovered.description.isBlank()) {
			String n = hovered.name + "  ";
			Ui.textScaled(g, font, n, Ui.BOLD, gx, y, 0xFFFFFFFF, 0.8f);
			int nw = (int) (Ui.width(font, n, Ui.BOLD) * 0.8f);
			Ui.textScaled(g, font, Ui.fit(font, hovered.description, (int) ((gw - nw) / 0.8f)), Ui.REG, gx + nw, y, Ui.DIM, 0.8f);
		} else {
			Ui.textScaled(g, font, Ui.fit(font, "Click: on / off   ·   Right-click or gear: settings   ·   Star: favorite   ·   Just type to search", (int) (gw / 0.75f)),
					Ui.REG, gx, y, Ui.MUTE, 0.75f);
		}
	}

	/** Breite Karte: Symbol-Kachel, Name, Beschreibung, Schilder (Kategorie / Taste), Zahnrad und Schalter. */
	private void renderCard(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		float hov = a[1];
		boolean sel = m == detail && detW > 0;
		int ring = sel ? Ui.blue(0xA0) : lerpColor(0x18FFFFFF, 0x36FFFFFF, hov);
		if (sel) {
			Ui.glow(g, x + w / 2, y + CARD_H / 2, w / 2, mulA(Ui.blue(0x14), vis));
		}
		Ui.box(g, x, y, w, CARD_H, 12, mulA(lerpColor(0x09FFFFFF, 0x14FFFFFF, hov), vis), mulA(ring, vis));
		g.fill(x + 12, y, x + w - 12, y + 1, mulA(0x10FFFFFF, vis));
		// Symbol-Kachel: aus = Glas, an = Akzentfarbe mit Schein
		int ts = 38;
		int tx = x + 10;
		int ty = y + (CARD_H - ts) / 2;
		if (on > 0.02f) {
			Ui.glow(g, tx + ts / 2, ty + ts / 2, 32, mulA(Ui.blue(0x40), on * vis));
		}
		Ui.box(g, tx, ty, ts, ts, 11, mulA(lerpColor(0x10FFFFFF, Ui.BLUE, on), vis), mulA(lerpColor(0x1CFFFFFF, 0x70FFFFFF, on), vis));
		if (on > 0.02f) {
			g.fill(tx + 9, ty + 1, tx + ts - 9, ty + 2, mulA(0x60FFFFFF, on * vis));
		}
		ModIcons.draw(g, m.id, tx + 8, ty + 8 - Math.round(hov), 22, mulA(lerpColor(0xFFC8CFDB, 0xFFFFFFFF, Math.max(on, hov)), vis));
		// Text
		int textX = tx + ts + 10;
		int tw = gearX(x) - 4 - textX;
		Ui.text(g, font, Ui.fit(font, m.name, tw), Ui.BOLD, textX, y + 11, mulA(0xFFFFFFFF, vis));
		String desc = m.description == null ? "" : m.description;
		Ui.textScaled(g, font, Ui.fit(font, desc, (int) ((gearX(x) - 4 - textX) / 0.76f)), Ui.REG, textX, y + 23, mulA(Ui.DIM, vis), 0.76f);
		int bx = textX;
		String cat = catLabel(m);
		if (!cat.isEmpty()) {
			bx += tag(g, cat, bx, y + 37, Ui.MUTE, vis) + 4;
		}
		if (m.isBound() && bx + 30 < switchX(x)) {
			Ui.icon(g, "dot", bx, y + 39, 6, mulA(Ui.BLUE_TEXT, vis));
			tag(g, Ui.fit(font, m.keyName(), 50), bx + 8, y + 37, Ui.TEXT, vis);
		}
		// Zahnrad (bei Hover) + Schalter
		boolean gearHover = in(mouseX, mouseY, gearX(x), switchY(y) - 1, 16, 16);
		if (hov > 0.05f) {
			Ui.fill(g, gearX(x), switchY(y) - 1, 16, 16, 8, mulA(gearHover ? 0x30FFFFFF : 0x0CFFFFFF, hov * vis));
			Ui.icon(g, "gear", gearX(x) + 3, switchY(y) + 2, 10, mulA(gearHover ? 0xFFFFFFFF : Ui.DIM, hov * vis));
		}
		boolean swHover = in(mouseX, mouseY, switchX(x), switchY(y), 26, 14);
		toggle(g, switchX(x), switchY(y), 26, 14, on, swHover, vis);
		// Stern oben rechts (Favorit bleibt sichtbar)
		boolean fav = isFav(m);
		if (fav || hov > 0.05f) {
			boolean sh = in(mouseX, mouseY, starX(x) - 3, y + 2, 14, 12);
			int sc = fav ? (sh ? 0xFFFFD27A : 0xFFFFC24D) : (sh ? 0xFFFFFFFF : mulA(0x50FFFFFF, hov));
			Ui.icon(g, "star", starX(x), y + 5, 8, mulA(sc, vis));
		}
	}

	/** Schalter mit gleitendem Knopf (on = 0..1 animiert). */
	private static void toggle(GuiGraphicsExtractor g, int x, int y, int w, int h, float on, boolean hover, float vis) {
		int off = hover ? 0x40FFFFFF : 0x26FFFFFF;
		if (on > 0.02f) {
			Ui.glow(g, x + w / 2, y + h / 2, w / 2 + 4, mulA(Ui.blue(0x50), on * vis));
		}
		Ui.fill(g, x, y, w, h, h / 2, mulA(lerpColor(off, hover ? Ui.BLUE_HI : Ui.BLUE, on), vis));
		int d = h - 4;
		int kx = Math.round(x + 2 + (w - d - 4) * on);
		Ui.fill(g, kx, y + 2, d, d, d / 2, mulA(lerpColor(0xFFC9D0DC, 0xFFFFFFFF, on), vis));
	}

	/** Kompakte Zeile (Listen-Ansicht): Symbol, Name, Beschreibung, Taste, Zahnrad und Schalter. */
	private void renderTile(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY, float[] a, float vis) {
		float on = a[0];
		float hov = a[1];
		boolean sel = m == detail && detW > 0;
		Ui.box(g, x, y, w, TILE_H, 10, mulA(lerpColor(0x08FFFFFF, 0x13FFFFFF, hov), vis),
				mulA(sel ? Ui.blue(0xA0) : lerpColor(0x14FFFFFF, 0x30FFFFFF, hov), vis));
		Ui.box(g, x + 6, y + 5, 24, 24, 7, mulA(lerpColor(0x10FFFFFF, Ui.BLUE, on), vis), mulA(lerpColor(0x18FFFFFF, 0x60FFFFFF, on), vis));
		ModIcons.draw(g, m.id, x + 10, y + 9, 16, mulA(lerpColor(0xFFC3CAD6, 0xFFFFFFFF, on), vis));
		int textX = x + 38;
		int room = gearX(x) - 6 - textX;
		String name = Ui.fit(font, m.name, room);
		Ui.text(g, font, name, Ui.BOLD, textX, y + 13, mulA(0xFFFFFFFF, vis));
		int nx = textX + Ui.width(font, name, Ui.BOLD) + 8;
		if (m.description != null && nx + 30 < textX + room) {
			Ui.textScaled(g, font, Ui.fit(font, m.description, (int) ((textX + room - nx) / 0.76f)), Ui.REG, nx, y + 14, mulA(Ui.MUTE, vis), 0.76f);
		}
		boolean gearHover = in(mouseX, mouseY, gearX(x), switchY(y) - 1, 16, 16);
		if (hov > 0.05f) {
			Ui.fill(g, gearX(x), switchY(y) - 1, 16, 16, 8, mulA(gearHover ? 0x30FFFFFF : 0x0CFFFFFF, hov * vis));
			Ui.icon(g, "gear", gearX(x) + 3, switchY(y) + 2, 10, mulA(gearHover ? 0xFFFFFFFF : Ui.DIM, hov * vis));
		} else if (m.isBound()) {
			String key = Ui.fit(font, m.keyName(), 40);
			int kw = (int) (Ui.width(font, key) * 0.68f) + 8;
			tag(g, key, gearX(x) + 16 - kw, switchY(y) + 2, Ui.TEXT, vis);
		}
		boolean swHover = in(mouseX, mouseY, switchX(x), switchY(y), 26, 14);
		toggle(g, switchX(x), switchY(y), 26, 14, on, swHover, vis);
		boolean fav = isFav(m);
		if (fav || hov > 0.05f) {
			boolean sh = in(mouseX, mouseY, starX(x) - 3, y + 2, 14, 12);
			Ui.icon(g, "star", starX(x), y + 4, 7, mulA(fav ? 0xFFFFC24D : sh ? 0xFFFFFFFF : mulA(0x50FFFFFF, hov), vis));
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
		if (button == 0 && in(mx, my, f.cx, searchY(), 20, 20)) {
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
		// Kategorien links
		int ri = button == 0 ? railHit(mx, my) : -1;
		if (ri >= 0) {
			MenuFrame.click();
			favorites = TAB_CAT[ri] < 0;
			if (!favorites) {
				category = TAB_CAT[ri];
			}
			searchText = "";
			resetAnim();
			return true;
		}
		// Detail-Spalte rechts
		if (detW > 0 && detail != null && in(mx, my, detX, listY, detW, f.py + f.ph - 12 - listY)) {
			if (button == 0 && in(mx, my, detToggle)) {
				detail.toggle();
				Settings.save();
				MenuFrame.click();
			} else if (button == 0 && in(mx, my, detOpen) || button == 1) {
				MenuFrame.click();
				minecraft.setScreen(new ModSettingsScreen(this, detail));
			} else if (button == 0 && in(mx, my, detStar)) {
				toggleFav(detail);
				MenuFrame.click();
			}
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
			detail = m;
			if (button == 1 || button == 0 && in(mx, my, gearX(x), switchY(y) - 1, 16, 16)) {
				MenuFrame.click();
				minecraft.setScreen(new ModSettingsScreen(this, m));
				return true;
			}
			if (button == 2 || button == 0 && in(mx, my, starX(x) - 3, y + 2, 14, 12)) {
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
