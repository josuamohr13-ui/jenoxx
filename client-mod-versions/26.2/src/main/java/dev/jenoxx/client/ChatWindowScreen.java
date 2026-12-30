package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Ein Chat-Fenster einrichten: Filter der Tabs (Stift) und Aussehen des Fensters (Zahnrad). */
public class ChatWindowScreen extends Screen {
	static final int FILTERS = 0, OWN = 1, WINDOW = 2;
	private static final String[] PAGES = {"Filters", "Own filters", "Window"};
	private static final String[] KINDS = {"Contains", "Word", "Starts with", "From player", "Pattern"};
	private static final String[] KIND_TYPES = {ChatFilter.TEXT, ChatFilter.WORD, ChatFilter.STARTS, ChatFilter.PLAYER, ChatFilter.REGEX};
	private static final String[] KIND_HINTS = {"e.g. tpa, trade", "e.g. gg, hello", "e.g. [Shop], Clan", "e.g. Paluten, Steve", "e.g. \\d+ coins"};
	private static final String[] KIND_HELP = {"The message has this text anywhere. Several texts: separate them with a comma.",
			"Only the whole word: \"gg\" does not match \"egg\". Several words: use a comma.",
			"The message begins with this text. Several beginnings: use a comma.",
			"Messages written by this player. Several players: use a comma.",
			"For experts: a regular expression."};
	private static final String[] SHOW_HIDE = {"Show", "Hide"};
	/** Fertige Tabs: Name und Filter. */
	private static final String[][] QUICK = {{"Clean chat", "all", "!ads", "!joins", "!deaths", "!advancements"}, {"Friends", "friends", "private"},
			{"Important", "mention", "private", "tpa"}, {"Trading", "trade", "money", "!ads"}};
	/** Beispiele fuer die Vorschau, solange noch kaum etwas geschrieben wurde. */
	private static final String[] EXAMPLES = {"Steve: hey, anyone here?", "Alex joined the game", "[Shop] Vote now and get 3 crate keys!", "Notch wants to teleport to you. /tpaccept",
			"From Alex: are you coming?", "[Clan] Steve: base raid at 8", "Alex: selling 64 diamonds for 500$", "Steve was slain by Zombie", "You received 250 coins"};

	private final Screen parent;
	private final ChatWindows.Win win;
	private int page;
	private int kind, mode;
	private int px, py, pw, ph;
	/** Breite der linken Spalte (rechts daneben die Vorschau, wenn genug Platz ist). */
	private int lw;
	private boolean preview;
	private int previewScroll;
	private FlatEditBox name, value;
	/** Angeklickte Nachricht der Vorschau: kleines Menue daneben. */
	private ChatWindows.Msg picked;
	private int pickX, pickY;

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
		pw = Math.min(width - 16, 484);
		ph = Math.min(height - 12, 264);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		preview = pw >= 430 && page != WINDOW;
		lw = preview ? pw - 32 - 172 : pw - 32;
		name = value = null;
		picked = null;
		if (page == FILTERS) {
			ChatWindows.Tab t = win.tab();
			name = new FlatEditBox(font, px + 66, py + 57, lw - 50, 17, Component.literal("Name of this tab"));
			name.setMaxLength(24);
			name.setValue(t.name);
			name.setResponder(s -> win.tab().name = s.isBlank() ? "Tab" : s.trim());
			addRenderableWidget(name);
		} else if (page == OWN) {
			int x = px + 16 + Ui.segmentedWidth(font, SHOW_HIDE) + 6;
			value = new FlatEditBox(font, x, py + 92, px + 16 + lw - 42 - x, 18, Component.literal(KINDS[kind]));
			value.setMaxLength(120);
			value.setHint(Component.literal(KIND_HINTS[kind]));
			addRenderableWidget(value);
			addRenderableWidget(new GlassButton(px + 16 + lw - 38, py + 92, 38, 18, "Add", 1, b -> add()));
		}
		addRenderableWidget(new GlassButton(px + pw - 16 - 70, py + ph - 27, 70, 18, "Done", 1, b -> onClose()));
	}

	private void add() {
		String v = value.getValue().trim();
		if (!v.isEmpty() && !(kind == 4 && ChatFilter.compile(v) == null)) {
			put(new ChatFilter(KIND_TYPES[kind], v, mode == 1));
			value.setValue("");
		}
	}

	/** Filter in den Tab legen; ein neuer Tab bekommt gleich einen passenden Namen. */
	private void put(ChatFilter f) {
		ChatWindows.Tab t = win.tab();
		if (f.hide && t.filters.isEmpty()) {
			t.add(new ChatFilter("all", "", false)); // alles ausser diesem
		}
		t.add(f);
		if (t.name.equals("New tab") && !f.hide) {
			rename(f.preset() ? f.label() : f.value);
		}
		ChatWindows.refill(t);
	}

	private void rename(String s) {
		win.tab().name = s.length() > 24 ? s.substring(0, 24) : s;
		if (name != null) {
			name.setValue(win.tab().name);
		}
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
		if (page == WINDOW) {
			window(g, mx, my);
			return;
		}
		tabs(g, mx, my);
		if (page == FILTERS) {
			filters(g, mx, my);
		} else {
			own(g, mx, my);
		}
		if (preview) {
			preview(g, mx, my);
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

	private void tabs(GuiGraphicsExtractor g, int mx, int my) {
		int x = px + 16, y = py + 37;
		for (int i = 0; i < win.tabs.size(); i++) {
			int n = i;
			x += chip(g, x, y, Ui.fit(font, win.tabs.get(i).name, 60), null, i == win.active, mx, my, () -> selectTab(n)) + 4;
		}
		if (win.tabs.size() < ChatWindows.MAX_TABS && x < px + pw - 60) {
			chip(g, x, y, "Tab", "plus", false, mx, my, () -> {
				ChatWindows.Tab t = new ChatWindows.Tab();
				t.name = "New tab";
				win.tabs.add(t);
				page = FILTERS;
				selectTab(win.tabs.size() - 1);
			});
		}
	}

	private static final int RED = 0xFFFF6B63;

	/** Vorlage: ein Klick = zeigen, noch einer = ausblenden, noch einer = aus. */
	private int preset(GuiGraphicsExtractor g, int x, int y, String title, int state, int mx, int my, Runnable r) {
		int w = Math.round(Ui.width(font, title) * 0.85f) + 14 + (state > 0 ? 10 : 0);
		boolean h = Ui.in(mx, my, x, y, w, 15);
		Ui.box(g, x, y, w, 15, 7, state == 1 ? Ui.BLUE : state == 2 ? 0x38FF5C54 : h ? Ui.TILE_HOVER : Ui.TILE, state == 1 ? Ui.BLUE : state == 2 ? RED : Ui.LINE);
		int c = state == 1 ? Ui.ON_ACCENT : state == 2 || h ? Ui.TEXT : Ui.DIM;
		if (state > 0) {
			Ui.icon(g, state == 1 ? "check" : "eye_off", x + 6, y + 4, 7, state == 2 ? RED : c);
		}
		Ui.textScaled(g, font, title, Ui.REG, x + (state > 0 ? 17 : 7), y + 4.2f, c, 0.85f);
		hit(x, y, w, 15, r);
		return w;
	}

	private void filters(GuiGraphicsExtractor g, int mx, int my) {
		ChatWindows.Tab t = win.tab();
		label(g, "Tab name", py + 62);
		int right = px + 16 + lw, x = px + 16, y = py + 91;
		label(g, "Click once: show    twice: hide    again: off", py + 80);
		for (int i = 0; i < ChatFilter.PRESETS.length; i++) {
			String id = ChatFilter.PRESETS[i], title = ChatFilter.PRESET_NAMES[i];
			int state = t.state(id), w = Math.round(Ui.width(font, title) * 0.85f) + 14 + (state > 0 ? 10 : 0);
			if (x + w > right) {
				x = px + 16;
				y += 17;
			}
			x += preset(g, x, y, title, state, mx, my, () -> {
				t.cycle(id);
				if (t.name.equals("New tab") && t.state(id) == 1) {
					rename(title);
				}
				ChatWindows.refill(t);
			}) + 4;
		}
		y += 20;
		if (t.filters.isEmpty() && y + 15 < py + ph - 75) { // neuer Tab: fertige Mischungen
			int qw = Math.round(Ui.width(font, "Or take:") * 0.85f);
			Ui.textScaled(g, font, "Or take:", Ui.REG, px + 18, y + 4.2f, Ui.DIM, 0.85f);
			x = px + 24 + qw;
			for (String[] q : QUICK) {
				if (x + Math.round(Ui.width(font, q[0]) * 0.85f) + 23 > right) {
					break;
				}
				x += chip(g, x, y, q[0], "plus", false, mx, my, () -> {
					for (int i = 1; i < q.length; i++) {
						t.add(ChatFilter.read(q[i]));
					}
					rename(q[0]);
					ChatWindows.refill(t);
				}) + 4;
			}
		}
		int tw = (lw - 6) / 2, ty = py + ph - 72;
		toggle(g, px + 16, ty, tw, "Not in the normal chat", t.hide, mx, my, () -> t.hide = !t.hide);
		toggle(g, px + 22 + tw, ty, tw, "Notice at the top", t.popup, mx, my, () -> t.popup = !t.popup);
		boolean h = Ui.in(mx, my, px + 16, ty + 22, tw, 20);
		Ui.box(g, px + 16, ty + 22, tw, 20, 8, h ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
		Ui.textScaled(g, font, "Sound", Ui.REG, px + 24, ty + 28.6f, Ui.TEXT, 0.85f);
		String s = ChatWindows.SOUNDS[t.sound];
		Ui.textScaled(g, font, s, Ui.BOLD, px + 16 + tw - 10 - Ui.width(font, s, Ui.BOLD) * 0.85f, ty + 28.6f, t.sound > 0 ? Ui.TEXT : Ui.MUTE, 0.85f);
		hit(px + 16, ty + 22, tw, 20, () -> {
			t.sound = (t.sound + 1) % ChatWindows.SOUNDS.length;
			ChatWindows.play(t.sound);
		});
		if (win.tabs.size() > 1) {
			chip(g, px + 16, py + ph - 24, "Delete tab", "trash", false, mx, my, () -> {
				win.tabs.remove(win.active);
				selectTab(Math.max(0, win.active - 1));
			});
		}
	}

	/** Eigene Filter: Art waehlen, zeigen oder ausblenden, Text eintippen. */
	private void own(GuiGraphicsExtractor g, int mx, int my) {
		ChatWindows.Tab t = win.tab();
		label(g, "Messages where the text...", py + 59);
		Ui.segmented(g, font, px + 16, py + 69, lw, 18, KINDS, kind, mx, my);
		int[] e = Ui.segmentEdges(font, px + 16, lw, KINDS);
		for (int i = 0; i < KINDS.length; i++) {
			int n = i;
			hit(e[i], py + 69, e[i + 1] - e[i], 18, () -> {
				kind = n;
				value.setHint(Component.literal(KIND_HINTS[n]));
				setFocused(value);
			});
		}
		int sw = Ui.segmentedWidth(font, SHOW_HIDE);
		Ui.segmented(g, font, px + 16, py + 92, sw, 18, SHOW_HIDE, mode, mx, my);
		int[] m = Ui.segmentEdges(font, px + 16, sw, SHOW_HIDE);
		for (int i = 0; i < 2; i++) {
			int n = i;
			hit(m[i], py + 92, m[i + 1] - m[i], 18, () -> mode = n);
		}
		boolean wrong = kind == 4 && !value.getValue().isBlank() && ChatFilter.compile(value.getValue().trim()) == null;
		int hy = py + 115;
		for (var line : font.split(Ui.c(wrong ? "This pattern has a mistake in it." : KIND_HELP[kind], Ui.REG), (int) (lw / 0.78f))) {
			Gfx.push(g);
			Gfx.translate(g, px + 18, hy);
			Gfx.scale(g, 0.78f);
			g.text(font, line, 0, 0, wrong ? RED : Ui.MUTE, false);
			Gfx.pop(g);
			hy += 9;
		}
		label(g, "Own filters of this tab", py + 138);
		int x = px + 16, y = py + 148;
		boolean any = false;
		for (ChatFilter f : List.copyOf(t.filters)) {
			if (f.preset()) {
				continue;
			}
			any = true;
			String s = Ui.fit(font, f.label(), 150);
			int w = Math.round(Ui.width(font, s) * 0.85f) + 24;
			if (x + w + 16 > px + 16 + lw) {
				x = px + 16;
				y += 17;
			}
			if (y > py + ph - 44) {
				break;
			}
			int cw = preset(g, x, y, s, f.hide ? 2 : 1, mx, my, () -> {
				f.hide = !f.hide;
				ChatWindows.refill(t);
			});
			x += cw + 1;
			x += chip(g, x, y, "", "close", false, mx, my, () -> {
				t.filters.remove(f);
				ChatWindows.refill(t);
			}) + 5;
		}
		Ui.textScaled(g, font, any ? "Click a filter to switch between show and hide." : preview ? "None yet. Tip: click a message on the right." : "None yet.", Ui.REG, px + 18,
				any ? py + ph - 21 : py + 152, Ui.MUTE, 0.78f);
	}

	private List<ChatWindows.Msg> samples() {
		List<ChatWindows.Msg> out = new ArrayList<>(ChatWindows.RECENT.subList(0, Math.min(80, ChatWindows.RECENT.size())));
		if (out.size() < 6) {
			for (String s : EXAMPLES) {
				out.add(new ChatWindows.Msg(Component.literal(s), s, 0));
			}
		}
		return out;
	}

	/** Rechts: die letzten Nachrichten. Hell = steht in diesem Tab. Ein Klick macht daraus einen Filter. */
	private void preview(GuiGraphicsExtractor g, int mx, int my) {
		ChatWindows.Tab t = win.tab();
		int x = px + 16 + lw + 10, y = py + 57, w = px + pw - 16 - x, h = ph - 57 - 34;
		Ui.box(g, x, y, w, h, 10, Ui.pick(0x50000000, 0x60FFFFFF), Ui.LINE);
		Ui.textScaled(g, font, "Preview - click a message", Ui.BOLD, x + 8, y + 7, Ui.DIM, 0.8f);
		List<ChatWindows.Msg> list = samples();
		int rows = (h - 24) / 11;
		previewScroll = Math.max(0, Math.min(previewScroll, list.size() - rows));
		int ry = y + 18;
		for (int i = previewScroll; i < Math.min(list.size(), previewScroll + rows); i++) {
			ChatWindows.Msg m = list.get(i);
			boolean on = t.wants(m.original, m.plain), hov = picked == null && Ui.in(mx, my, x + 3, ry, w - 6, 11);
			if (hov || picked == m) {
				Ui.fill(g, x + 3, ry, w - 6, 11, 5, Ui.TILE_HOVER);
			}
			Ui.fill(g, x + 7, ry + 4, 4, 4, 2, on ? 0xFF34C759 : Look.alpha(Ui.TEXT, 0x28));
			Ui.textScaled(g, font, Ui.fit(font, m.plain.replace('\n', ' '), (int) ((w - 24) / 0.75f)), Ui.REG, x + 15, ry + 2.8f, on ? Ui.TEXT : Look.alpha(Ui.TEXT, 0x60), 0.75f);
			int py2 = ry;
			hit(x + 3, ry, w - 6, 11, () -> {
				picked = m;
				pickX = x + 8;
				pickY = py2 + 12;
			});
			ry += 11;
		}
		if (picked != null) {
			menu(g, mx, my, x, w);
		}
	}

	private void menu(GuiGraphicsExtractor g, int mx, int my, int x, int w) {
		String text = picked.plain, sender = ChatFeatures.senderOf(text);
		List<ChatFilter> opts = new ArrayList<>();
		if (sender != null) {
			opts.add(new ChatFilter(ChatFilter.PLAYER, Nick.realName(sender), false));
			opts.add(new ChatFilter(ChatFilter.PLAYER, Nick.realName(sender), true));
		} else {
			opts.add(ChatFilter.similar(text, false));
			opts.add(ChatFilter.similar(text, true));
		}
		for (String p : ChatFilter.PRESETS) { // dazu die Vorlage, die am besten passt
			ChatFilter f = new ChatFilter(p, "", false);
			if (!List.of("all", "players", "server").contains(p) && opts.size() < 4 && f.test(picked.original, text)) {
				opts.add(f);
				opts.add(new ChatFilter(p, "", true));
			}
		}
		int h = opts.size() * 15 + 6, y = Math.min(pickY, py + ph - 8 - h);
		List<Hit> top = new ArrayList<>();
		Gfx.push(g);
		Gfx.raise(g);
		Ui.popup(g, pickX, y, w - 14, h, 9);
		for (int i = 0; i < opts.size(); i++) {
			ChatFilter f = opts.get(i);
			int oy = y + 3 + i * 15;
			boolean hov = Ui.in(mx, my, pickX + 3, oy, w - 20, 15);
			if (hov) {
				Ui.fill(g, pickX + 3, oy, w - 20, 15, 6, Ui.BLUE);
			}
			Ui.icon(g, f.hide ? "eye_off" : "eye", pickX + 8, oy + 4, 7, hov ? Ui.ON_ACCENT : f.hide ? RED : Ui.TEXT);
			String s = (f.hide ? "Hide: " : "Show: ") + f.label();
			Ui.textScaled(g, font, Ui.fit(font, s, (int) ((w - 42) / 0.8f)), Ui.REG, pickX + 19, oy + 4.4f, hov ? Ui.ON_ACCENT : Ui.TEXT, 0.8f);
			top.add(new Hit(pickX + 3, oy, w - 20, 15, () -> {
				put(f);
				picked = null;
			}, null));
		}
		Gfx.pop(g);
		top.add(new Hit(0, 0, width, height, () -> picked = null, null)); // daneben: Menue zu
		hits.addAll(0, top);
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
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		previewScroll = Math.max(0, previewScroll - (int) Math.signum(dy) * 3);
		picked = null;
		return true;
	}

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
