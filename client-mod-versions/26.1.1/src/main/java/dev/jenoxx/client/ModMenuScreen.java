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
 * JenoXx Mod-Menue: drei Glas-Kacheln pro Reihe. Oben Symbol und Schalter, darunter Name und Kurzbeschreibung.
 * Eingeschaltete Mods leuchten heller. Klick auf die Kachel oeffnet die Einstellungen.
 */
public class ModMenuScreen extends Screen {
	/** Menue wird auf eine feste Groesse skaliert (wirkt wie GUI-Groesse 2). */
	float uiScale = 1f;
	int vw, vh;

	public static final int TAB_MODS = 0;
	public static final int TAB_WAYPOINTS = 1;
	public static final int TAB_TODO = 2;
	private static final int TILE_H = 64;
	private static final int GAP = 8;
	private static final int HEAD = 50;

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
	private boolean dragBar = false;
	private int dragGrab = 0;
	private WaypointsTab waypointsTab;
	private ToDoTab todoTab;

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
		}
		net.minecraft.client.Minecraft.getInstance().setScreen(new ModMenuScreen(parent));
	}

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		vw = (int) (width / uiScale);
		vh = (int) (height / uiScale);
		f = MenuFrame.layout(vw, vh);
		f.categories = tab == TAB_MODS;
		listX = f.cx;
		listW = f.cw;
		listY = f.cy + HEAD + 8;
		listH = f.py + f.ph - 12 - listY;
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
		return out;
	}

	// ---- Raster ----

	private int columns() {
		return 3;
	}

	private int tileW() {
		return (listW - 8 - GAP * (columns() - 1)) / columns();
	}

	private int tileX(int i) {
		return listX + (i % columns()) * (tileW() + GAP);
	}

	private int tileY(int i) {
		return listY + (i / columns()) * (TILE_H + GAP) - scroll;
	}

	private int contentH(int count) {
		int rows = (count + columns() - 1) / columns();
		return Math.max(0, rows * (TILE_H + GAP) - GAP);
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
		return f.px + f.pw - 10;
	}

	// Elemente in einer Karte: oben rechts Stern, Zahnrad und Schalter
	private static final int SW_W = 26, SW_H = 15;
	private int switchX(int x) { return x + tileW() - SW_W - 9; }
	private int gearX(int x) { return switchX(x) - 21; }
	private int starX(int x) { return gearX(x) - 18; }

	private int searchW() { return listW < 420 ? 120 : 170; }
	private int searchX() { return listX + listW - searchW(); }
	private int searchY() { return f.cy + 2; }
	/** Profil-Knopf links neben der Suche: zeigt das aktive Profil, Klick oeffnet die Profile. */
	private String profName() { return Ui.fit(font, Profiles.current(), 70); }
	private int profW() { return Ui.width(font, profName()) + 30; }
	private int profX() { return searchX() - 6 - profW(); }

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
		String title = category == ModIcons.CAT_ALL ? "Mods" : category == CAT_ON ? "Enabled" : category == CAT_FAV ? "Favorites"
				: ModIcons.CATEGORIES[category].charAt(0) + ModIcons.CATEGORIES[category].substring(1).toLowerCase(Locale.ROOT);
		if (category == ModIcons.CAT_HUD) {
			title = "HUD";
		}
		f.title(g, font, title, mods.size() + " mods  ·  " + on + " enabled", listX, Ui.MUTE);
		renderSearch(g);

		scroll = Mth.clamp(scroll, 0, maxScroll(mods.size()));
		if (mods.isEmpty()) {
			boolean favEmpty = category == CAT_FAV && searchText.isBlank();
			Ui.center(g, font, favEmpty ? "No favorites yet" : "No mods found", listX + listW / 2, listY + listH / 2 - 4, Ui.DIM);
			if (favEmpty) {
				Ui.center(g, font, "Click the star on a mod (or middle-click it) to pin it here.", listX + listW / 2, listY + listH / 2 + 8, Ui.MUTE);
			}
		}
		g.enableScissor(listX - 2, listY, listX + listW + 2, listY + listH);
		int w = tileW();
		for (int i = 0; i < mods.size(); i++) {
			int x = tileX(i);
			int y = tileY(i);
			if (y + TILE_H < listY || y > listY + listH) {
				continue;
			}
			renderTile(g, mods.get(i), x, y, w, inList(mouseX, mouseY) && !dragBar ? mouseX : -1, mouseY);
		}
		g.disableScissor();

		int max = maxScroll(mods.size());
		if (max > 0) {
			Ui.scrollbar(g, barX(), listY, listH, contentH(mods.size()), listH, scroll,
					dragBar || in(mouseX, mouseY, barX() - 3, listY, 10, listH));
		}
	}

	private void renderSearch(GuiGraphicsExtractor g) {
		int sx = searchX();
		int sw = searchW();
		int sy = searchY();
		int px = profX();
		Ui.box(g, px, sy, profW(), 20, 10, Ui.FIELD, Ui.LINE);
		Ui.icon(g, "users", px + 8, sy + 5, 10, Ui.DIM);
		Ui.text(g, font, profName(), px + 22, sy + 6, Ui.TEXT);
		Ui.box(g, sx, sy, sw, 20, 10, searchFocused ? Ui.TILE_HOVER : Ui.FIELD, searchFocused ? Look.alpha(Ui.BLUE, 0xB0) : Ui.LINE);
		Ui.icon(g, "search", sx + 8, sy + 5, 10, searchFocused ? Ui.TEXT : Ui.MUTE);
		if (searchText.isEmpty() && !searchFocused) {
			Ui.text(g, font, "Search mods", sx + 24, sy + 6, Ui.MUTE);
		} else {
			String shown = searchText;
			while (Ui.width(font, shown) > sw - 34 && shown.length() > 1) {
				shown = shown.substring(1);
			}
			boolean caret = searchFocused && (System.currentTimeMillis() / 450) % 2 == 0;
			Ui.text(g, font, shown + (caret ? "|" : ""), sx + 24, sy + 6, Ui.TEXT);
		}
	}

	/** Weiche Uebergaenge je Mod: {hover, an} (0..1). */
	private static final java.util.Map<String, float[]> ANIM = new java.util.HashMap<>();

	private void renderTile(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY) {
		boolean hover = in(mouseX, mouseY, x, y, w, TILE_H);
		float[] an = ANIM.computeIfAbsent(m.id, k -> new float[] {0, m.enabled ? 1 : 0});
		boolean smooth = Settings.TH_ANIM.bool();
		an[0] = smooth ? MenuFrame.approach(an[0], hover ? 1 : 0, 16) : hover ? 1 : 0;
		an[1] = smooth ? MenuFrame.approach(an[1], m.enabled ? 1 : 0, 16) : m.enabled ? 1 : 0;
		float on = an[1];
		Ui.iosTile(g, x, y, w, TILE_H, 14, an[0], on);

		// oben: Symbol links, Schalter rechts
		int is = 24;
		Ui.fill(g, x + 9, y + 9, is, is, 8, Ui.argbMix(Ui.TILE_HOVER, Ui.BLUE, on));
		ModIcons.draw(g, m.id, x + 14, y + 14, 14, Ui.argbMix(Ui.DIM, Ui.ON_ACCENT, on));
		boolean swHover = in(mouseX, mouseY, switchX(x) - 3, y + 8, SW_W + 8, SW_H + 8);
		if (m.action != null) {
			Ui.box(g, switchX(x), y + 12, SW_W, SW_H, SW_H / 2, swHover ? Ui.TILE_HOVER : Ui.FIELD, Ui.LINE);
			Ui.icon(g, "play", switchX(x) + SW_W / 2 - 4, y + 12 + SW_H / 2 - 4, 8, Ui.TEXT);
		} else {
			Ui.toggle(g, switchX(x), y + 12, SW_W, SW_H, on, swHover);
		}

		// Zahnrad und Stern: dezent, beim Drueberfahren deutlich
		boolean gearHover = in(mouseX, mouseY, gearX(x), y + 11, 16, 16);
		if (an[0] > 0.02f) {
			Ui.fill(g, gearX(x), y + 11, 16, 16, 8, Ui.fade(gearHover ? Ui.TILE_HOVER : Ui.TILE, an[0]));
			Ui.icon(g, "gear", gearX(x) + 3, y + 14, 10, Ui.fade(gearHover ? Ui.TEXT : Ui.DIM, an[0]));
		}
		boolean fav = isFav(m);
		if (fav || an[0] > 0.02f) {
			boolean starHover = in(mouseX, mouseY, starX(x), y + 11, 16, 16);
			int sc = fav ? 0xFFFFC24D : Ui.fade(starHover ? Ui.TEXT : Ui.MUTE, an[0]);
			// ohne Hover rueckt der Stern an den Platz des Zahnrads
			int sx = Math.round(fav ? Mth.lerp(an[0], gearX(x), starX(x)) : starX(x));
			Ui.icon(g, "star", sx + 3, y + 14, 10, sc);
		}

		// unten: Name (immer ganz ausgeschrieben, wenn noetig etwas kleiner), Beschreibung, Taste
		int textW = w - 20;
		int keyW = 0;
		if (m.isBound()) {
			String key = Ui.fit(font, m.keyName(), 40);
			keyW = (int) (Ui.width(font, key) * 0.7f) + 9;
			Ui.box(g, x + w - keyW - 8, y + 38, keyW, 10, 5, Ui.FIELD, Ui.LINE);
			Ui.textScaled(g, font, key, Ui.REG, x + w - keyW - 3.5f, y + 40.2f, Ui.DIM, 0.7f);
			keyW += 4;
		}
		int nw = Ui.width(font, m.name, Ui.BOLD);
		float sc = Mth.clamp((textW - keyW) / (float) Math.max(1, nw), 0.75f, 1f);
		String n = nw * sc <= textW - keyW + 1 ? m.name : Ui.fit(font, m.name, (int) ((textW - keyW) / sc));
		Ui.textScaled(g, font, n, Ui.BOLD, x + 10, y + 39 + (1 - sc) * 4, Ui.TEXT, sc);
		if (m.description != null && !m.description.isEmpty()) {
			float ds = 0.74f;
			Ui.textScaled(g, font, Ui.fit(font, m.description, (int) (textW / ds)), Ui.REG, x + 10, y + 51, Ui.argbMix(Ui.argbMix(Ui.MUTE, Ui.DIM, 0.5f), Ui.DIM, on), ds);
		}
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
		if (button == 2 && tab == TAB_MODS && inList(mouseX, mouseY)) {
			List<ClientModule> ms = filtered();
			for (int i = 0; i < ms.size(); i++) {
				if (in(mouseX, mouseY, tileX(i), tileY(i), tileW(), TILE_H)) {
					toggleFav(ms.get(i));
					MenuFrame.click();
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

		if (in(mouseX, mouseY, profX(), searchY(), profW(), 20)) {
			MenuFrame.click();
			searchFocused = false;
			minecraft.setScreen(new ProfilesScreen(this));
			return true;
		}
		searchFocused = in(mouseX, mouseY, searchX(), searchY(), searchW(), 20);
		if (searchFocused) {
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
				if (in(mouseX, mouseY, starX(x), y + 11, 16, 16)) {
					toggleFav(m);
					MenuFrame.click();
					return true;
				}
				if (in(mouseX, mouseY, switchX(x) - 3, y + 8, SW_W + 8, SW_H + 8)) {
					m.toggle();
					Settings.save();
					MenuFrame.click();
					return true;
				}
				if (in(mouseX, mouseY, x, y, w, TILE_H)) {
					// Zahnrad oder Karte selbst: Einstellungen oeffnen
					MenuFrame.click();
					minecraft.setScreen(new ModSettingsScreen(this, m));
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
		scroll = Mth.clamp(scroll - (int) (scrollY * 34), 0, maxScroll(filtered().size()));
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
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
