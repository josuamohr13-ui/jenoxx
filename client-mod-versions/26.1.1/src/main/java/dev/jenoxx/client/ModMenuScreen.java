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
 * JenoXx Mod-Menue: schwarzes Glas, Blau als Zweitfarbe, Seitenleiste mit Seiten und Kategorien.
 * Jedes Modul ist eine kompakte Kachel mit Schalter (ein/aus) und Zahnrad (Einstellungen).
 */
public class ModMenuScreen extends Screen {
	/** Menue wird auf eine feste Groesse skaliert (wirkt wie GUI-Groesse 2). */
	float uiScale = 1f;
	int vw, vh;

	public static final int TAB_MODS = 0;
	public static final int TAB_WAYPOINTS = 1;
	public static final int TAB_TODO = 2;
	private static final int TILE_H = 40;
	private static final int GAP = 6;
	private static final int HEAD = 36;

	/** Zuletzt geoeffnete Seite / Kategorie (bleibt beim Wiederoeffnen erhalten). */
	static int tab = TAB_MODS;
	static int category = ModIcons.CAT_ALL;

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
			if (category != ModIcons.CAT_ALL && ModIcons.categoryOf(m.id) != category) {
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
		return listW >= 560 ? 3 : 2;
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

	// Elemente in einer Kachel
	private int switchX(int x) { return x + tileW() - 32; }
	private int gearX(int x) { return x + tileW() - 54; }

	private int searchW() { return listW < 380 ? 110 : 150; }
	private int searchX() { return listX + listW - searchW(); }
	private int searchY() { return f.cy + 4; }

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
		String title = category == ModIcons.CAT_ALL ? "Mods"
				: ModIcons.CATEGORIES[category].charAt(0) + ModIcons.CATEGORIES[category].substring(1).toLowerCase(Locale.ROOT);
		if (category == ModIcons.CAT_HUD) {
			title = "HUD";
		}
		f.title(g, font, title, mods.size() + " mods  ·  " + on + " enabled", listX, Ui.MUTE);
		renderSearch(g);

		scroll = Mth.clamp(scroll, 0, maxScroll(mods.size()));
		if (mods.isEmpty()) {
			Ui.center(g, font, "No mods found", listX + listW / 2, listY + listH / 2 - 4, Ui.DIM);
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
		Ui.box(g, sx, sy, sw, 20, 10, 0x40000000, searchFocused ? Ui.blue(0xA0) : 0x1EFFFFFF);
		Ui.icon(g, "search", sx + 8, sy + 5, 10, searchFocused ? 0xFFFFFFFF : Ui.MUTE);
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

	private void renderTile(GuiGraphicsExtractor g, ClientModule m, int x, int y, int w, int mouseX, int mouseY) {
		boolean hover = in(mouseX, mouseY, x, y, w, TILE_H);
		Ui.fill(g, x, y, w, TILE_H, 10, hover ? Ui.TILE_HOVER : Ui.TILE);
		Ui.ring(g, x, y, w, TILE_H, 10, m.enabled ? Ui.blue(0x60) : 0x10FFFFFF);

		// Symbol
		Ui.fill(g, x + 6, y + 6, 28, 28, 8, m.enabled ? Ui.blue(0x38) : 0x12FFFFFF);
		ModIcons.draw(g, m.id, x + 10, y + 10, 20, m.enabled ? 0xFFFFFFFF : 0xFFC9D2E2);

		// Name + Zustand
		int textW = gearX(x) - (x + 42) - 6;
		// Name immer ganz ausschreiben: wenn noetig etwas kleiner
		int nw = Ui.width(font, m.name);
		if (nw <= textW) {
			Ui.text(g, font, m.name, x + 42, y + 10, 0xFFFFFFFF);
		} else {
			float sc = Math.max(0.72f, textW / (float) nw);
			String n = nw * sc <= textW ? m.name : Ui.fit(font, m.name, (int) (textW / sc));
			Ui.textScaled(g, font, n, Ui.REG, x + 42, y + 10 + (1 - sc) * 4, 0xFFFFFFFF, sc);
		}
		String state = m.enabled ? "Enabled" : "Disabled";
		Ui.textScaled(g, font, state, Ui.LIGHT, x + 42, y + 23, m.enabled ? Ui.BLUE_TEXT : Ui.MUTE, 0.8f);
		if (m.isBound()) {
			int sw = (int) (Ui.width(font, state, Ui.LIGHT) * 0.8f);
			String key = Ui.fit(font, m.keyName(), Math.max(10, textW - sw - 18));
			int kw = (int) (Ui.width(font, key) * 0.75f) + 8;
			int kx = x + 42 + sw + 6;
			Ui.fill(g, kx, y + 22, kw, 9, 4, 0x1CFFFFFF);
			Ui.textScaled(g, font, key, Ui.REG, kx + 4, y + 23.5f, Ui.DIM, 0.75f);
		}

		// Zahnrad + Schalter
		boolean gearHover = in(mouseX, mouseY, gearX(x), y + 11, 18, 18);
		Ui.iconButton(g, "gear", gearX(x), y + 11, 18, gearHover, 0x40FFFFFF, Ui.DIM);
		boolean swHover = in(mouseX, mouseY, switchX(x), y + 13, 24, 14);
		Ui.toggle(g, switchX(x), y + 13, 24, 14, m.enabled, swHover);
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
				if (in(mouseX, mouseY, switchX(x) - 2, y + 11, 28, 18)) {
					m.toggle();
					Settings.save();
					MenuFrame.click();
					return true;
				}
				if (in(mouseX, mouseY, gearX(x) - 1, y + 10, 20, 20)) {
					MenuFrame.click();
					minecraft.setScreen(new ModSettingsScreen(this, m));
					return true;
				}
				if (in(mouseX, mouseY, x, y, w, TILE_H)) {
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
		scroll = Mth.clamp(scroll - (int) (scrollY * 26), 0, maxScroll(filtered().size()));
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char c = (char) jxChar.codepoint();
		int modifiers = 0;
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
		return super.charTyped(new net.minecraft.client.input.CharacterEvent(c));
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
