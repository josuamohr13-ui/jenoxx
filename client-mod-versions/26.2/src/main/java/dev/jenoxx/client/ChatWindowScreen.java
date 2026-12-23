package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Ein Chat-Fenster einrichten: Filter der Tabs (Stift) und Aussehen des Fensters (Zahnrad). */
public class ChatWindowScreen extends Screen {
	static final int FILTERS = 0, WINDOW = 1;
	private static final String[] PAGES = {"Filters", "Window"};
	private static final String[] KINDS = {"Contains", "From player", "Hide"};
	private static final String[] KIND_TYPES = {ChatFilter.TEXT, ChatFilter.PLAYER, ChatFilter.NOT};
	private static final String[] KIND_HINTS = {"e.g. tpa, trade", "e.g. Paluten", "e.g. vote, shop"};

	private final Screen parent;
	private final ChatWindows.Win win;
	private int page;
	private int kind;
	private int px, py, pw, ph;
	private FlatEditBox name, value;

	/** Anklickbare Flaeche; wird bei jedem Zeichnen neu gesammelt. */
	private record Hit(int x, int y, int w, int h, Runnable action, IntConsumer slide) {}

	private final List<Hit> hits = new ArrayList<>();
	private Hit sliding;

	public ChatWindowScreen(Screen parent, Object win, int page) {
		super(Component.literal("Chat window"));
		this.parent = parent;
		this.win = (ChatWindows.Win) win;
		this.page = page;
	}

	/** Aus den Einstellungen der Mod: das erste Fenster (oder gleich ein neues). */
	static void openFirst() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		Settings.CHAT_WINDOWS.set(1);
		ChatWindows.Win w = ChatWindows.all().isEmpty() ? ChatWindows.create() : ChatWindows.all().get(0);
		mc.gui.setScreen(new ChatWindowScreen(mc.gui.screen(), w, FILTERS));
	}

	@Override
	protected void init() {
		pw = Math.min(width - 16, 372);
		ph = Math.min(height - 12, 246);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		name = value = null;
		if (page == FILTERS) {
			ChatWindows.Tab t = win.tab();
			name = new FlatEditBox(font, px + 66, py + 62, pw - 82, 18, Component.literal("Name of this tab"));
			name.setMaxLength(24);
			name.setValue(t.name);
			name.setResponder(s -> win.tab().name = s.isBlank() ? "Tab" : s.trim());
			addRenderableWidget(name);
			int x = px + 16 + Ui.segmentedWidth(font, KINDS) + 6;
			value = new FlatEditBox(font, x, py + 130, px + pw - 16 - 42 - x, 18, Component.literal(KINDS[kind]));
			value.setMaxLength(100);
			value.setHint(Component.literal(KIND_HINTS[kind]));
			addRenderableWidget(value);
			addRenderableWidget(new GlassButton(px + pw - 16 - 38, py + 130, 38, 18, "Add", 1, b -> add()));
		}
		addRenderableWidget(new GlassButton(px + pw - 16 - 70, py + ph - 27, 70, 18, "Done", 1, b -> onClose()));
	}

	private void add() {
		String v = value.getValue().trim();
		if (!v.isEmpty()) {
			ChatWindows.Tab t = win.tab();
			t.filters.removeIf(f -> f.type.equals(KIND_TYPES[kind]) && f.value.equalsIgnoreCase(v));
			t.filters.add(new ChatFilter(KIND_TYPES[kind], v));
			if (t.name.equals("New tab")) { // Name gleich mit vorschlagen
				rename(v);
			}
			value.setValue("");
		}
	}

	private void rename(String s) {
		name.setValue(s.length() > 24 ? s.substring(0, 24) : s);
	}

	private void selectTab(int i) {
		win.active = i;
		rebuild();
	}

	private void rebuild() {
		clearWidgets();
		init();
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key();
		if ((key == 257 || key == 335) && value != null && value.isFocused()) { // Enter
			add();
			return true;
		}
		return super.keyPressed(jxKey);
	}

	// ---------- Zeichnen ----------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		hits.clear();
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Ui.fill(g, px, py, pw, ph, 16, Ui.pick(0x70101014, 0x70F4F4F8)); // mehr Kontrast fuer die kleine Schrift
		Ui.text(g, font, "Chat window", Ui.BOLD, px + 18, py + 15, Ui.TEXT);
		int sw = Ui.segmentedWidth(font, PAGES);
		int sx = px + pw - 16 - sw;
		Ui.segmented(g, font, sx, py + 10, sw, 18, PAGES, page, mx, my);
		int[] e = Ui.segmentEdges(font, sx, sw, PAGES);
		for (int i = 0; i < PAGES.length; i++) {
			int n = i;
			hit(e[i], py + 10, e[i + 1] - e[i], 18, () -> {
				page = n;
				rebuild();
			});
		}
		if (page == FILTERS) {
			filters(g, mx, my);
		} else {
			window(g, mx, my);
		}
	}

	private void hit(int x, int y, int w, int h, Runnable r) {
		hits.add(new Hit(x, y, w, h, r, null));
	}

	/** Kleine runde Schaltflaeche; gibt ihre Breite zurueck. */
	private int chip(GuiGraphicsExtractor g, int x, int y, String label, String icon, boolean on, int mx, int my, Runnable r) {
		float s = 0.85f;
		int w = Math.round(Ui.width(font, label) * s) + 14 + (icon != null ? 9 : 0) - (label.isEmpty() ? 4 : 0);
		boolean h = Ui.in(mx, my, x, y, w, 15);
		Ui.box(g, x, y, w, 15, 7, on ? Ui.BLUE : h ? Ui.TILE_HOVER : Ui.TILE, on ? Ui.BLUE : Ui.LINE);
		int c = on ? Ui.ON_ACCENT : h ? Ui.TEXT : Ui.DIM;
		Ui.textScaled(g, font, label, Ui.REG, x + 7, y + 4.2f, c, s);
		if (icon != null) {
			Ui.icon(g, icon, x + w - 12, y + 4, 7, c);
		}
		hit(x, y, w, 15, r);
		return w;
	}

	private void label(GuiGraphicsExtractor g, String s, int y) {
		Ui.textScaled(g, font, s, Ui.BOLD, px + 18, y, Ui.DIM, 0.85f);
	}

	private void filters(GuiGraphicsExtractor g, int mx, int my) {
		// Tabs
		int x = px + 16, y = py + 38;
		for (int i = 0; i < win.tabs.size(); i++) {
			int n = i;
			x += chip(g, x, y, Ui.fit(font, win.tabs.get(i).name, 60), null, i == win.active, mx, my, () -> selectTab(n)) + 4;
		}
		if (win.tabs.size() < ChatWindows.MAX_TABS && x < px + pw - 60) {
			chip(g, x, y, "Tab", "plus", false, mx, my, () -> {
				ChatWindows.Tab t = new ChatWindows.Tab();
				t.name = "New tab";
				win.tabs.add(t);
				selectTab(win.tabs.size() - 1);
			});
		}
		ChatWindows.Tab t = win.tab();
		label(g, "Tab name", py + 68);

		// Vorlagen
		label(g, "Show in this tab", py + 86);
		x = px + 16;
		y = py + 96;
		for (int i = 0; i < ChatFilter.PRESETS.length; i++) {
			String id = ChatFilter.PRESETS[i], title = ChatFilter.PRESET_NAMES[i];
			int w = Math.round(Ui.width(font, title) * 0.85f) + 14;
			if (x + w > px + pw - 14) {
				x = px + 16;
				y += 17;
			}
			x += chip(g, x, y, title, null, t.has(id), mx, my, () -> {
				if (!t.filters.removeIf(f -> f.type.equals(id))) {
					t.filters.add(new ChatFilter(id, ""));
					if (t.name.equals("New tab")) {
						rename(title);
					}
				}
			}) + 4;
		}

		// eigene Filter
		int sw = Ui.segmentedWidth(font, KINDS);
		Ui.segmented(g, font, px + 16, py + 130, sw, 18, KINDS, kind, mx, my);
		int[] e = Ui.segmentEdges(font, px + 16, sw, KINDS);
		for (int i = 0; i < KINDS.length; i++) {
			int n = i;
			hit(e[i], py + 130, e[i + 1] - e[i], 18, () -> {
				kind = n;
				value.setHint(Component.literal(KIND_HINTS[n]));
				setFocused(value);
			});
		}
		x = px + 16;
		y = py + 153;
		boolean any = false;
		for (ChatFilter f : List.copyOf(t.filters)) {
			if (f.preset()) {
				continue;
			}
			any = true;
			String s = Ui.fit(font, f.label(), 150);
			int w = Math.round(Ui.width(font, s) * 0.85f) + 23;
			if (x + w > px + pw - 14) {
				x = px + 16;
				y += 17;
			}
			if (y > py + 172) {
				break;
			}
			x += chip(g, x, y, s, "close", false, mx, my, () -> t.filters.remove(f)) + 4;
		}
		if (!any) {
			Ui.textScaled(g, font, "Several words: separate them with a comma", Ui.REG, px + 18, py + 157, Ui.MUTE, 0.8f);
		}

		// Schalter
		toggle(g, px + 16, py + ph - 52, (pw - 38) / 2, "Hide from the normal chat", t.hide, mx, my, () -> t.hide = !t.hide);
		toggle(g, px + 16 + (pw - 38) / 2 + 6, py + ph - 52, (pw - 38) / 2, "Sound on new messages", t.sound, mx, my, () -> t.sound = !t.sound);
		if (win.tabs.size() > 1) {
			chip(g, px + 16, py + ph - 25, "Delete tab", "trash", false, mx, my, () -> {
				win.tabs.remove(win.active);
				selectTab(Math.max(0, win.active - 1));
			});
		}
	}

	private void window(GuiGraphicsExtractor g, int mx, int my) {
		int x = px + 16, w = pw - 32, y = py + 40;
		slider(g, x, y, w, "Background", win.opacity, 0, 100, "%", mx, my, v -> win.opacity = v);
		slider(g, x, y + 24, w, "Text size", win.scale, 50, 150, "%", mx, my, v -> win.scale = v / 5 * 5);
		slider(g, x, y + 48, w, "Width", win.w, 110, 600, " px", mx, my, v -> win.w = v);
		slider(g, x, y + 72, w, "Height", win.h, 45, 400, " px", mx, my, v -> win.h = v);
		toggle(g, x, y + 100, (w - 6) / 2, "Always show messages", win.always, mx, my, () -> win.always = !win.always);
		toggle(g, x + (w - 6) / 2 + 6, y + 100, (w - 6) / 2, "Lock position", win.locked, mx, my, () -> win.locked = !win.locked);
		Ui.textScaled(g, font, Ui.fit(font, "Open the chat to move the window (drag its top bar) or to resize it (bottom right corner).", (int) (w / 0.8f)),
				Ui.REG, x + 2, y + 127, Ui.MUTE, 0.8f);
		int cw = chip(g, x, py + ph - 25, "Delete window", "trash", false, mx, my, () -> {
			ChatWindows.all().remove(win);
			onClose();
		});
		if (ChatWindows.all().size() < ChatWindows.MAX) {
			chip(g, x + cw + 4, py + ph - 25, "New window", "plus", false, mx, my, () -> {
				ChatWindows.save();
				ChatWindows.Win n = ChatWindows.create();
				if (n != null) {
					minecraft.gui.setScreen(new ChatWindowScreen(parent, n, FILTERS));
				}
			});
		}
	}

	private void toggle(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean on, int mx, int my, Runnable r) {
		boolean h = Ui.in(mx, my, x, y, w, 20);
		Ui.box(g, x, y, w, 20, 8, h ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
		Ui.textScaled(g, font, Ui.fit(font, label, (int) ((w - 42) / 0.85f)), Ui.REG, x + 8, y + 6.6f, Ui.TEXT, 0.85f);
		Ui.toggle(g, x + w - 30, y + 3, 24, 14, on, h);
		hit(x, y, w, 20, r);
	}

	private void slider(GuiGraphicsExtractor g, int x, int y, int w, String label, int v, int min, int max, String unit, int mx, int my, IntConsumer set) {
		int tx = x + 92, tw = w - 92 - 46;
		Ui.textScaled(g, font, label, Ui.REG, x + 2, y + 5.5f, Ui.TEXT, 0.9f);
		double k = Math.max(0, Math.min(1, (v - min) / (double) (max - min)));
		Ui.fill(g, tx, y + 7, tw, 4, 2, Ui.TRACK);
		Ui.fill(g, tx, y + 7, Math.max(4, (int) (tw * k)), 4, 2, Ui.BLUE);
		Ui.fill(g, tx + (int) ((tw - 10) * k), y + 4, 10, 10, 5, Ui.pick(0xFFFFFFFF, 0xFF1C1C1E));
		String s = v + unit;
		Ui.textScaled(g, font, s, Ui.REG, x + w - 2 - Ui.width(font, s) * 0.85f, y + 5.8f, Ui.DIM, 0.85f);
		hits.add(new Hit(tx - 4, y, tw + 8, 18, null, m -> set.accept(min + (int) Math.round(Math.max(0, Math.min(1, (m - tx) / (double) tw)) * (max - min)))));
	}

	// ---------- Maus ----------

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (button == 0) {
			for (Hit h : List.copyOf(hits)) {
				if (Ui.in(mx, my, h.x, h.y, h.w, h.h)) {
					if (h.slide != null) {
						sliding = h;
						h.slide.accept((int) mx);
					} else {
						MenuFrame.click();
						h.action.run();
					}
					return true;
				}
			}
		}
		return super.mouseClicked(jxEvent, jxDouble);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		double mx = jxEvent.x();
		if (sliding != null) {
			sliding.slide.accept((int) mx);
			return true;
		}
		return super.mouseDragged(jxEvent, dx, dy);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		sliding = null;
		return super.mouseReleased(jxEvent);
	}

	@Override
	public void onClose() {
		ChatWindows.save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void removed() {
		ChatWindows.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
