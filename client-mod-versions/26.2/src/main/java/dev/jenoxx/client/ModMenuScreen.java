package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * JenoXx Mod-Menue: drei runde Glas-Kacheln pro Reihe. Oben Stern und Zahnrad, in der Mitte Symbol, Name und
 * Beschreibung, unten der breite Schalter. Eingeschaltete Mods leuchten heller. Klick auf die Kachel oeffnet
 * die Einstellungen.
 */
public class ModMenuScreen extends Screen {
	/** Menue wird auf eine feste Groesse skaliert (wirkt wie GUI-Groesse 2). */
	float uiScale = 1f;
	int vw, vh;

	public static final int TAB_MODS = 0;
	public static final int TAB_WAYPOINTS = 1;
	public static final int TAB_TODO = 2;
	private static final int GAP = 8;
	private static final int HEAD = 48;

	/** Zuletzt geoeffnete Seite / Kategorie (bleibt beim Wiederoeffnen erhalten). */
	static int tab = TAB_MODS;
	static int category = ModIcons.CAT_ALL;
	/** Zusaetzliche Chips hinter den Kategorien: nur eingeschaltete Mods bzw. Favoriten. */
	static final int CAT_ON = 7;
	static final int CAT_FAV = 8;

	static java.util.Set<String> favs() {
		java.util.Set<String> out = new java.util.LinkedHashSet<>();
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
		java.util.Set<String> s = favs();
		if (!s.remove(m.id)) {
			s.add(m.id);
		}
		Settings.CL_FAVORITES.setText(String.join(",", s));
		Settings.save();
	}

	private final Screen parent;
	private String searchText = "";
	private boolean searchFocused = false;
	private int scroll = 0;
	private final Glide glide = new Glide();
	private boolean dragBar = false;
	private int dragGrab = 0;
	private WaypointsTab waypointsTab;
	private ToDoTab todoTab;

	MenuFrame f;
	int listX, listY, listW, listH;

	public ModMenuScreen(Screen parent) {
		super(Component.literal("JenoXx Client"));
		this.parent = parent;
		int start = Settings.CL_START.get();
		if (start > 0 && !opened) {
			tab = TAB_MODS;
			category = start == 1 ? ModIcons.CAT_ALL : start == 2 ? CAT_ON : CAT_FAV;
		}
		opened = false;
	}

	/** Seite wurde beim Oeffnen gezielt gewaehlt (dann gilt "Menu opens with" nicht). */
	private static boolean opened;

	/** Oeffnet das Menue direkt auf einer Seite / Kategorie. */
	public static void open(Screen parent, int page, int cat) {
		tab = page;
		if (cat >= 0) {
			category = cat;
		}
		opened = true;
		net.minecraft.client.Minecraft.getInstance().gui.setScreen(new ModMenuScreen(parent));
	}

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		vw = (int) (width / uiScale);
		vh = (int) (height / uiScale);
		f = MenuFrame.layout(vw, vh);
		f.categories = tab == TAB_MODS;
		f.pages = true;
		listX = f.cx;
		listW = f.cw;
		listY = f.cy + HEAD + 8;
		listH = f.py + f.ph - 26 - listY;
		if (waypointsTab == null) {
			waypointsTab = new WaypointsTab(this);
		}
		if (todoTab == null) {
			todoTab = new ToDoTab(this);
		}
	}

	private List<ClientModule> filtered() {
		String q = searchText.trim().toLowerCase(Locale.ROOT);
		List<ClientModule> out = new ArrayList<>();
		for (ClientModule m : ClientModule.ALL) {
			if (m.menuHidden) {
				continue;
			}
			if (category == CAT_ON ? !m.enabled : category == CAT_FAV ? !isFav(m) : category != ModIcons.CAT_ALL && ModIcons.categoryOf(m.id) != category) {
				continue;
			}
			if (q.isEmpty() || m.name.toLowerCase(Locale.ROOT).contains(q)) {
				out.add(m);
			}
		}
		switch (Settings.CL_SORT.get()) {
			case 1 -> out.sort(java.util.Comparator.comparing(m -> m.name.toLowerCase(Locale.ROOT)));
			case 2 -> out.sort(java.util.Comparator.comparing(m -> !m.enabled));
			case 3 -> {
				java.util.Set<String> fav = favs();
				out.sort(java.util.Comparator.comparing(m -> !fav.contains(m.id)));
			}
			default -> { }
		}
		return out;
	}

	// ---- Raster ----

	private int columns() {
		return Settings.CL_TILES.get() == 1 && listW > 440 ? 4 : 3;
	}

	private int tileW() {
		return (listW - 8 - GAP * (columns() - 1)) / columns();
	}

	/** Fast quadratisch, bei kleinen Fenstern etwas flacher. */
	private int tileH() {
		return Mth.clamp(Math.round(tileW() * 0.64f), 104, 130);
	}

	private int tileX(int i) {
		return listX + (i % columns()) * (tileW() + GAP);
	}

	private int tileY(int i) {
		return listY + (i / columns()) * (tileH() + GAP) - scroll;
	}

	private int contentH(int count) {
		int rows = (count + columns() - 1) / columns();
		return Math.max(0, rows * (tileH() + GAP) - GAP);
	}

	private int maxScroll(int count) {
		return Math.max(0, contentH(count) - listH);
	}

	static boolean in(double mx, double my, int x, int y, int w, int h) {
		return Ui.in(mx, my, x, y, w, h);
	}

	private boolean inList(double mx, double my) {
		return in(mx, my, listX - 2, listY, listW + 4, listH);
	}

	private int barX() {
		return f.px + f.pw - 12;
	}

	// Elemente in einer Kachel: oben links der Stern, oben rechts das Zahnrad, unten der breite Schalter
	private static final int SW_H = 19, PAD = 8, MINI = 17;
	private int switchY(int y) { return y + tileH() - SW_H - PAD; }
	private int gearX(int x) { return x + tileW() - MINI - PAD; }
	private int starX(int x) { return x + PAD; }
	private boolean onSwitch(double mx, double my, int x, int y) {
		return in(mx, my, x + PAD, switchY(y) - 1, tileW() - 2 * PAD, SW_H + 2);
	}

	private int searchW() { return Math.max(70, Math.min(170, listX + listW - f.pagesEnd(font) - 10)); }
	private int searchX() { return listX + listW - searchW(); }
	private int searchY() { return f.cy + 1; }

	// ---- Zeichnen ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			if (!Liquid.on()) {
				extractBlurredBackground(g);
			}
			Ui.iosBackdrop(g, width, height);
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
		f.categories = tab == TAB_MODS;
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
		renderSearch(g, mouseX, mouseY);

		scroll = glide.step(scroll, maxScroll(mods.size()));
		if (mods.isEmpty()) {
			boolean favEmpty = category == CAT_FAV && searchText.isBlank();
			Ui.center(g, font, favEmpty ? "No favorites yet" : "No mods found", listX + listW / 2, listY + listH / 2 - 4, Ui.DIM);
			if (favEmpty) {
				Ui.center(g, font, "Click the star on a mod (or middle-click it) to pin it here.", listX + listW / 2, listY + listH / 2 + 8, Ui.MUTE);
			}
		}
		g.enableScissor(listX - 2, listY, listX + listW + 2, listY + listH);
		Gfx.push(g);
		Gfx.translate(g, 0, -glide.rest(uiScale));
		int w = tileW();
		for (int i = 0; i < mods.size(); i++) {
			int x = tileX(i);
			int y = tileY(i);
			if (y + tileH() < listY || y > listY + listH) {
				continue;
			}
			renderTile(g, mods.get(i), x, y, w, inList(mouseX, mouseY) && !dragBar ? mouseX : -1, mouseY);
		}
		Gfx.pop(g);
		g.disableScissor();

		f.footer(g, font, mods.size() + " mods  ·  " + on + " enabled  ·  Profile: " + Profiles.current(), Ui.MUTE);
		int max = maxScroll(mods.size());
		if (max > 0) {
			Ui.scrollbar(g, barX(), listY, listH, contentH(mods.size()), listH, scroll,
					dragBar || in(mouseX, mouseY, barX() - 3, listY, 10, listH));
		}
	}

	private void renderSearch(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int sx = searchX();
		int sw = searchW();
		int sy = searchY();
		Ui.box(g, sx, sy, sw, 20, 10, searchFocused ? Ui.TILE_HOVER : Ui.FIELD, searchFocused ? Look.alpha(Ui.BLUE, 0xB0) : Ui.LINE);
		Ui.icon(g, "search", sx + 8, sy + 5, 10, searchFocused ? Ui.TEXT : Ui.MUTE);
		if (searchText.isEmpty() && !searchFocused) {
			Ui.text(g, font, "Search mods", sx + 24, sy + 6, Ui.MUTE);
		} else {
			String shown = searchText;
			while (Ui.width(font, shown) > sw - 48 && shown.length() > 1) {
				shown = shown.substring(1);
			}
			boolean caret = searchFocused && (System.currentTimeMillis() / 450) % 2 == 0;
			Ui.text(g, font, shown + (caret ? "|" : ""), sx + 24, sy + 6, Ui.TEXT);
		}
		if (!searchText.isEmpty()) {
			FlatEditBox.drawClear(g, sx, sy, sw, 20, FlatEditBox.overClear(mouseX, mouseY, sx, sy, sw, 20));
		}
	}

	/** Weiche Uebergaenge je Mod: {hover, an} (0..1). */
	private static final java.util.Map<String, float[]> ANIM = new java.util.HashMap<>();

	private void renderTile(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY) {
		int h = tileH();
		boolean hover = in(mouseX, mouseY, x, y, w, h);
		float[] an = ANIM.computeIfAbsent(m.id, k -> new float[] {0, m.enabled ? 1 : 0});
		boolean smooth = Settings.TH_ANIM.bool();
		an[0] = smooth ? MenuFrame.approach(an[0], hover ? 1 : 0, 16) : hover ? 1 : 0;
		an[1] = smooth ? MenuFrame.approach(an[1], m.enabled ? 1 : 0, 16) : m.enabled ? 1 : 0;
		float on = an[1];
		Ui.iosTile(g, x, y, w, h, 20, an[0], on);

		// oben: Stern und Zahnrad
		boolean fav = isFav(m);
		if (fav || an[0] > 0.02f) {
			boolean starHover = in(mouseX, mouseY, starX(x), y + PAD, MINI, MINI);
			if (starHover) {
				Ui.fill(g, starX(x), y + PAD, MINI, MINI, MINI / 2, Ui.TILE_HOVER);
			}
			Ui.icon(g, "star", starX(x) + 3, y + PAD + 3, 11, fav ? Ui.pick(0xFFFFC24D, 0xFFB47A00) : Ui.fade(starHover ? Ui.TEXT : Ui.MUTE, an[0]));
		}
		boolean gearHover = in(mouseX, mouseY, gearX(x), y + PAD, MINI, MINI);
		if (gearHover) {
			Ui.fill(g, gearX(x), y + PAD, MINI, MINI, MINI / 2, Ui.TILE_HOVER);
		}
		Ui.icon(g, "gear", gearX(x) + 3, y + PAD + 3, 11, gearHover ? Ui.TEXT : Ui.argbMix(Ui.MUTE, Ui.DIM, an[0]));

		// Mitte: Symbol, Name und bis zu zwei Zeilen Beschreibung
		int mid = x + w / 2;
		int is = h < 116 ? 28 : 34;
		float ds = 0.72f;
		String[] d = Settings.CL_TILE_TEXT.bool() ? lines(m, (int) ((w - 18) / ds)) : new String[0];
		int block = is + 6 + 9 + (d.length == 0 ? 0 : 3 + d.length * 8);
		int by = y + 6 + Math.max(2, (switchY(y) - y - 6 - block) / 2);
		Ui.fill(g, mid - is / 2, by, is, is, is / 3, Ui.argbMix(Ui.TILE_HOVER, Ui.BLUE, on));
		int gs = is / 2;
		ModIcons.draw(g, m.id, mid - gs / 2, by + (is - gs) / 2, gs, Ui.argbMix(Ui.DIM, Ui.ON_ACCENT, on));

		int ty = by + is + 6;
		int textW = w - 16;
		int nw = Ui.width(font, m.name, Ui.BOLD);
		float sc = Mth.clamp(textW / (float) Math.max(1, nw), 0.75f, 1f);
		String n = nw * sc <= textW + 1 ? m.name : Ui.fit(font, m.name, (int) (textW / sc));
		Ui.textScaled(g, font, n, Ui.BOLD, mid - Ui.width(font, n, Ui.BOLD) * sc / 2, ty + (1 - sc) * 4, Ui.TEXT, sc);
		int dc = Ui.argbMix(Ui.MUTE, Ui.DIM, 0.5 + 0.5 * on);
		for (int i = 0; i < d.length; i++) {
			Ui.textScaled(g, font, d[i], Ui.REG, mid - Ui.width(font, d[i]) * ds / 2, ty + 13 + i * 8, dc, ds);
		}

		// unten: breiter Schalter
		int sx = x + PAD, sy = switchY(y), sw = w - 2 * PAD;
		boolean swHover = hover && !gearHover && !in(mouseX, mouseY, starX(x), y + PAD, MINI, MINI);
		String label = m.action != null ? "Open" : m.enabled ? "Enabled" : "Disabled";
		int fill = m.action != null ? (swHover ? Ui.TILE_HOVER : Ui.FIELD) : Ui.argbMix(swHover ? Ui.TILE_HOVER : Ui.FIELD, Ui.BLUE, on);
		Ui.box(g, sx, sy, sw, SW_H, SW_H / 2, fill, Ui.argbMix(Ui.LINE, Ui.BLUE, m.action != null ? 0 : on));
		int tc = m.action != null ? Ui.TEXT : Ui.argbMix(swHover ? Ui.TEXT : Ui.DIM, Ui.ON_ACCENT, on);
		float ls = 0.85f;
		Ui.textScaled(g, font, label, Ui.BOLD, mid - Ui.width(font, label, Ui.BOLD) * ls / 2, sy + 6.2f, tc, ls);
	}

	private static final java.util.Map<String, String[]> LINES = new java.util.HashMap<>();
	private static int linesW;

	/** Beschreibung in hoechstens zwei Zeilen (gemerkt, bis sich die Breite aendert). */
	private String[] lines(ClientModule m, int w) {
		if (w != linesW) {
			LINES.clear();
			linesW = w;
		}
		return LINES.computeIfAbsent(m.id, k -> {
			String d = m.description == null ? "" : m.description.trim();
			if (d.isEmpty()) {
				return new String[0];
			}
			if (Ui.width(font, d) <= w) {
				return new String[] {d};
			}
			int cut = -1;
			for (int i = d.indexOf(' '); i > 0; i = d.indexOf(' ', i + 1)) {
				if (Ui.width(font, d.substring(0, i)) > w) {
					break;
				}
				cut = i;
			}
			return cut < 0 ? new String[] {Ui.fit(font, d, w)} : new String[] {d.substring(0, cut), Ui.fit(font, d.substring(cut + 1), w)};
		});
	}

	// ---- Eingaben ----

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		mouseX /= uiScale;
		mouseY /= uiScale;
		if (tab == TAB_WAYPOINTS && waypointsTab.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		if (tab == TAB_TODO && todoTab.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		if ((button == 1 || button == 2) && tab == TAB_MODS && inList(mouseX, mouseY)) {
			List<ClientModule> ms = filtered();
			for (int i = 0; i < ms.size(); i++) {
				if (in(mouseX, mouseY, tileX(i), tileY(i), tileW(), tileH())) {
					MenuFrame.click();
					if (button == 1) { // Rechtsklick: Einstellungen
						minecraft.gui.setScreen(new ModSettingsScreen(this, ms.get(i)));
						return true;
					}
					toggleFav(ms.get(i));
					return true;
				}
			}
		}
		if (button != 0) {
			return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
		}
		int nav = f.sidebarHit(mouseX, mouseY);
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
				category = ModIcons.CAT_ALL;
				scroll = 0;
			} else if (nav >= MenuFrame.NAV_CATEGORY) {
				MenuFrame.click();
				tab = TAB_MODS;
				category = nav - MenuFrame.NAV_CATEGORY;
				scroll = 0;
			} else {
				MenuFrame.navigate(nav, this);
			}
			return true;
		}
		if (tab != TAB_MODS) {
			return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
		}

		searchFocused = in(mouseX, mouseY, searchX(), searchY(), searchW(), 20);
		if (searchFocused) {
			if (!searchText.isEmpty() && FlatEditBox.overClear(mouseX, mouseY, searchX(), searchY(), searchW(), 20)) {
				searchText = "";
				scroll = 0;
				MenuFrame.click();
			}
			return true;
		}

		List<ClientModule> mods = filtered();
		if (maxScroll(mods.size()) > 0 && in(mouseX, mouseY, barX() - 3, listY, 10, listH)) {
			int[] bar = thumb(mods.size());
			if (mouseY >= bar[0] && mouseY < bar[0] + bar[1]) {
				dragGrab = (int) (mouseY - bar[0]);
			} else {
				dragGrab = bar[1] / 2; // Klick auf die Leiste: Daumen springt dorthin
				scroll = Ui.scrollFromThumb(mouseY, listY, listH, contentH(mods.size()), listH, dragGrab);
			}
			dragBar = true;
			return true;
		}

		if (inList(mouseX, mouseY)) {
			int w = tileW();
			for (int i = 0; i < mods.size(); i++) {
				ClientModule m = mods.get(i);
				int x = tileX(i);
				int y = tileY(i);
				if (in(mouseX, mouseY, starX(x), y + PAD, MINI, MINI)) {
					toggleFav(m);
					MenuFrame.click();
					return true;
				}
				if (in(mouseX, mouseY, gearX(x) - 2, y + PAD - 2, MINI + 4, MINI + 4)) {
					// nur das Zahnrad oeffnet die Einstellungen
					MenuFrame.click();
					minecraft.gui.setScreen(new ModSettingsScreen(this, m));
					return true;
				}
				if (in(mouseX, mouseY, x, y, w, tileH())) {
					// die ganze Karte ist der Schalter
					m.toggle();
					Settings.save();
					MenuFrame.click();
					return true;
				}
			}
		}
		return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
	}

	private int[] thumb(int count) {
		int content = contentH(count);
		int thumbH = Math.max(18, (int) ((long) listH * listH / Math.max(1, content)));
		int max = Math.max(1, content - listH);
		int thumbY = listY + (int) ((listH - thumbH) * (scroll / (double) max));
		return new int[]{thumbY, thumbH};
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		mouseX /= uiScale;
		mouseY /= uiScale;
		if (tab == TAB_WAYPOINTS && waypointsTab.mouseDragged(mouseY)) {
			return true;
		}
		if (dragBar) {
			int n = filtered().size();
			scroll = Ui.scrollFromThumb(mouseY, listY, listH, contentH(n), listH, dragGrab);
			return true;
		}
		return super.mouseDragged(In.mb(mouseX, mouseY, button), dx, dy);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		mouseX /= uiScale;
		mouseY /= uiScale;
		dragBar = false;
		if (tab == TAB_WAYPOINTS) {
			waypointsTab.mouseReleased();
		}
		return super.mouseReleased(In.mb(mouseX, mouseY, button));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		mouseX /= uiScale;
		mouseY /= uiScale;
		if (tab == TAB_WAYPOINTS) {
			return waypointsTab.mouseScrolled(scrollY);
		}
		if (tab == TAB_TODO) {
			return true;
		}
		glide.wheel(scroll, -scrollY * 56, maxScroll(filtered().size()));
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char c = (char) jxChar.codepoint();
		int modifiers = 0;
		boolean done = false;
		if (tab == TAB_TODO) {
			return todoTab.charTyped(c) || super.charTyped(new net.minecraft.client.input.CharacterEvent(c));
		}
		if (searchFocused && tab == TAB_MODS) {
			if (c >= 32 && c != 127 && searchText.length() < 24) {
				searchText += c;
				scroll = 0;
			}
			return true;
		}
		if (tab == TAB_MODS && c > 32 && c != 127 && !searchFocused && Character.isLetterOrDigit(c)) {
			// einfach lostippen: Suche startet automatisch
			searchFocused = true;
			searchText += c;
			scroll = 0;
			return true;
		}
		return done || super.charTyped(new net.minecraft.client.input.CharacterEvent(c));
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int keyCode = jxKey.key(), scanCode = jxKey.scancode(), modifiers = jxKey.modifiers();
		if (keyCode == GLFW.GLFW_KEY_F && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
			SearchScreen.open();
			return true;
		}
		if (searchFocused && tab == TAB_MODS) {
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
				if (!searchText.isEmpty()) {
					searchText = searchText.substring(0, searchText.length() - 1);
					scroll = 0;
				}
				return true;
			}
			if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
				searchFocused = false;
				return true;
			}
			if (keyCode != GLFW.GLFW_KEY_LEFT_SHIFT && keyCode != GLFW.GLFW_KEY_RIGHT_SHIFT) {
				return true;
			}
		}
		if (tab == TAB_WAYPOINTS && waypointsTab.keyPressed(keyCode)) {
			return true;
		}
		if (tab == TAB_TODO && todoTab.keyPressed(keyCode)) {
			return true;
		}
		if (JenoXxClient.menuKey != null && JenoXxClient.menuKey.matches(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, 0))) {
			onClose();
			return true;
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, modifiers));
	}

	@Override
	public void onClose() {
		Settings.save();
		Waypoints.save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
