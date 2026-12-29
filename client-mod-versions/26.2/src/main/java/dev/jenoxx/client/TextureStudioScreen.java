package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Texture Studio: links alle Items, in der Mitte die Textur Pixel fuer Pixel, rechts Werkzeuge und Farben.
 * Gespeichert wird in das Paket "JenoXx Textures" (siehe {@link TexturePack}).
 */
public class TextureStudioScreen extends Screen {
	private static final int CELL = 20, LCOLS = 6;
	private static final String[] TOOLS = {"Pen", "Erase", "Fill", "Pick"}, MIRROR = {"No mirror", "Mirror"};
	private static final int SW = 13, SP = 15;
	private static final int[] BASE = {
			0xFF000000, 0xFF3F3F3F, 0xFF7F7F7F, 0xFFBFBFBF, 0xFFFFFFFF, 0xFF5A2E12, 0xFF8B5A2B, 0xFFC69C6D,
			0xFFB3261E, 0xFFFF4D4D, 0xFFFF9F1C, 0xFFFFE14D, 0xFF2E7D32, 0xFF6BD66B, 0xFF1EB5B5, 0xFF7FE8FF,
			0xFF1F4FD1, 0xFF6C8CFF, 0xFF6A2CC9, 0xFFB57BFF, 0xFFD6338A, 0xFFFF8AD0, 0xFF3D2B1F, 0xFFFFD8B0};

	private record Entry(String id, ItemStack stack, String name) {}

	private static List<Entry> items;
	/** Getragene Ruestung und Co. uebernimmt die Farben des Symbols von selbst. */
	private static boolean follow = true;
	private static final String[] FOLLOW = {"Worn: copy icon", "Own"}, FOLLOW_BLOCK = {"Others: copy", "Own"};

	private final Screen parent;
	private FlatEditBox search, hex;
	private boolean changedOnly;
	private int scroll, scrollMax;
	private final Glide glide = new Glide();
	private String hoverName = "";

	private String item;
	private List<WornLook.Part> layers = List.of();
	private boolean cube;
	/** Zuletzt selbst eingefaerbte Bereiche (Textur + Item -> Bild): nur die duerfen wieder ueberschrieben werden. */
	private final Map<String, int[]> copied = new HashMap<>();
	private final LiveImage live = new LiveImage();
	private long opened = System.nanoTime();
	private int layer;
	private TexturePack.Tex tex;
	/** Bearbeitete, noch nicht gespeicherte Bilder (Textur-ID -> Bild). */
	private final Map<String, TexturePack.Tex> drafts = new LinkedHashMap<>();
	private final ArrayDeque<int[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	private Set<String> edited = new LinkedHashSet<>();
	private int[] palette = new int[0];

	private int tool; // 0 Stift, 1 Radierer, 2 Fuellen, 3 Pipette
	private boolean mirror;
	private static int color = 0xFF6C8CFF;
	private int lastX = -1, lastY = -1;
	private boolean painting;
	private String status = "";

	private int px, py, pw, ph;

	public TextureStudioScreen(Screen parent) {
		super(Component.literal("Texture Studio"));
		this.parent = parent;
	}

	private float uiScale = 1;
	private boolean inScaled;

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new TextureStudioScreen(mc.gui.screen()));
	}

	// ---------- Layout ----------

	private int top() { return py + 42; }
	private int bottom() { return py + ph - 12; }
	private int lx() { return px + 12; }
	private int lw() { return LCOLS * CELL; }
	private int gridTop() { return top() + 40; }
	private int rw() { return 128; }
	private int rx() { return px + pw - 12 - rw(); }
	private int cl() { return lx() + lw() + 14; }
	private int cr() { return rx() - 14; }
	private int ctop() { return top() + (layers.size() > 1 ? 44 : 22); }
	private int cbot() { return bottom() - 16; }

	private int cellSize() {
		if (tex == null) {
			return 1;
		}
		return Math.max(1, Math.min((cr() - cl()) / tex.w(), (cbot() - ctop()) / tex.h()));
	}

	private int canvasX() { return cl() + (cr() - cl() - tex.w() * cellSize()) / 2; }
	private int canvasY() { return ctop() + (cbot() - ctop() - tex.h() * cellSize()) / 2; }

	@Override
	protected void init() {
		// so gross wie die anderen Menues, im kleinen Fenster noch etwas kleiner, damit alles Platz hat
		uiScale = Math.max(0.4f, Math.min(MenuFrame.scale(), Math.min(width / 640f, height / 392f)));
		int vw = (int) (width / uiScale), vh = (int) (height / uiScale);
		pw = Math.min(760, vw - 12);
		ph = Math.min(430, vh - 12);
		px = (vw - pw) / 2;
		py = (vh - ph) / 2;
		edited = TexturePack.edited();
		String q = search == null ? "" : search.getValue();
		search = new FlatEditBox(font, lx(), top(), lw(), 16, Component.literal("Search")).icon("search");
		search.setMaxLength(40);
		search.setHint(Component.literal("Search items"));
		search.setValue(q);
		search.setResponder(s -> scroll = 0);
		addRenderableWidget(search);

		int rx = rx(), rw = rw();
		String h = hex == null ? hexOf(color) : hex.getValue();
		hex = new FlatEditBox(font, rx + 22, top() + 40, rw - 22 - 40, 18, Component.literal("Colour"));
		hex.setMaxLength(9);
		hex.setValue(h);
		hex.setResponder(s -> {
			Integer c = parseHex(s);
			if (c != null) {
				color = c;
			}
		});
		addRenderableWidget(hex);
		addRenderableWidget(new GlassButton(rx + rw - 38, top() + 40, 18, 18, "+", 0, b -> shade(1.18f)));
		addRenderableWidget(new GlassButton(rx + rw - 18, top() + 40, 18, 18, "-", 0, b -> shade(0.82f)));

		int by = bottom() - 38, bw = (rw - 2) / 2;
		addRenderableWidget(new GlassButton(rx, by, bw, 16, "Original", 0, b -> resetToOriginal()));
		addRenderableWidget(new GlassButton(rx + bw + 2, by, rw - bw - 2, 16, "Clear", 3, b -> clearAll()));
		// Rueckgaengig / Wiederholen oben rechts ueber der Leinwand
		addRenderableWidget(new GlassButton(cr() - 84, top(), 40, 16, "Undo", 0, b -> undo()));
		addRenderableWidget(new GlassButton(cr() - 40, top(), 40, 16, "Redo", 0, b -> redo()));
		int n = dirtyCount();
		addRenderableWidget(new GlassButton(rx, by + 20, rw, 18, n == 0 ? "Saved" : "Save & apply (" + n + ")", n == 0 ? 0 : 2, b -> saveAll()));
		if (item == null) {
			select(firstHeld());
		}
	}

	/** Zum Start: das Item in der Hand, sonst ein Diamantschwert. */
	private static String firstHeld() {
		var p = Minecraft.getInstance().player;
		if (p != null && !p.getMainHandItem().isEmpty()) {
			return ItemModel.idOf(p.getMainHandItem().getItem());
		}
		return "minecraft:diamond_sword";
	}

	// ---------- Daten ----------

	private static List<Entry> all() {
		if (items == null) {
			List<Entry> out = new ArrayList<>();
			for (Item it : BuiltInRegistries.ITEM) {
				if (it == Items.AIR) {
					continue;
				}
				ItemStack st = new ItemStack(it);
				out.add(new Entry(ItemModel.idOf(it), st, st.getHoverName().getString()));
			}
			items = out;
		}
		return items;
	}

	/** Reiter ueber der Leinwand: Symbol, am Koerper ... */
	private int[] tabBox(int i) {
		int n = layers.size(), gap = 3, w = Math.min(86, (cr() - cl() - gap * (n - 1)) / n);
		return new int[] {cl() + i * (w + gap), top() + 21, w, 16};
	}

	/** Gibt es ein Bild, das die Farben des Symbols uebernehmen kann? */
	private String[] follows() {
		return layers.get(0).label().equals("Icon") ? FOLLOW : FOLLOW_BLOCK;
	}

	private boolean canFollow() {
		return layers.stream().anyMatch(p -> p.from() != null);
	}

	private TexturePack.Tex now(String id) {
		TexturePack.Tex d = drafts.get(id);
		return d != null ? d : cache.computeIfAbsent(id, k -> java.util.Optional.ofNullable(TexturePack.current(k))).orElse(null);
	}

	private final Map<String, java.util.Optional<TexturePack.Tex>> cache = new HashMap<>();

	/** Nach jedem Strich am Symbol: die getragenen Bilder bekommen dieselben Farben. force = auch selbst gemalte. */
	private void copyColours(boolean force) {
		for (WornLook.Part p : layers) {
			if (p.from() == null || !drafts.containsKey(p.from()) && !force) {
				continue;
			}
			TexturePack.Tex a = TexturePack.original(p.from()), b = now(p.from()), was = TexturePack.original(p.tex()), cur = now(p.tex());
			if (a == null || b == null || was == null || cur == null || was.w() != cur.w() || was.h() != cur.h()) {
				continue;
			}
			String key = p.tex() + "|" + item;
			int[] mine = copied.get(key);
			if (mine == null) {
				mine = WornLook.recolor(a, java.util.Objects.requireNonNullElse(TexturePack.current(p.from()), a), was, p);
			}
			if (!force && !WornLook.same(cur.argb(), was.argb(), p, was.w()) && !WornLook.same(cur.argb(), mine, p, was.w())) {
				continue; // von Hand bemalt
			}
			int[] px = WornLook.recolor(a, b, was, p);
			copied.put(key, px);
			drafts.put(p.tex(), new TexturePack.Tex(p.tex(), cur.w(), cur.h(), WornLook.merge(cur.argb(), px, p, was.w())));
		}
	}

	private void painted() {
		if (follow && tex != null && layers.stream().anyMatch(p -> tex.id().equals(p.from()))) {
			int before = drafts.size();
			copyColours(false);
			if (drafts.size() != before) {
				rebuildWidgets();
			}
		}
	}

	private boolean isEdited(String itemId) {
		// geteilte Bilder (Ruestung am Koerper) zaehlen nur beim Item, dessen Symbol geaendert ist
		if (edited.isEmpty() && drafts.isEmpty()) {
			return false;
		}
		List<WornLook.Part> parts = WornLook.of(itemId);
		for (int i = 0; i < parts.size(); i++) {
			WornLook.Part p = parts.get(i);
			if ((edited.contains(p.tex()) || drafts.containsKey(p.tex())) && (i == 0 || p.area() == null)) {
				return true;
			}
		}
		return false;
	}

	private List<Entry> filtered() {
		String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
		List<Entry> out = new ArrayList<>();
		for (Entry e : all()) {
			if ((q.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(q) || e.id.contains(q.replace(' ', '_')))
					&& (!changedOnly || isEdited(e.id))) {
				out.add(e);
			}
		}
		return out;
	}

	private void select(String itemId) {
		item = itemId;
		layers = WornLook.of(itemId);
		layer = 0;
		cube = TexturePack.cube(itemId);
		opened = System.nanoTime();
		loadLayer();
		rebuildWidgets();
	}

	private void loadLayer() {
		undo.clear();
		redo.clear();
		tex = null;
		palette = new int[0];
		if (layers.isEmpty()) {
			status = "This item has no texture that can be painted (it is drawn by code).";
			return;
		}
		String id = layers.get(layer).tex();
		TexturePack.Tex d = drafts.get(id);
		tex = d != null ? d : TexturePack.current(id);
		if (tex == null) {
			status = "Could not read " + id + ".";
			return;
		}
		if (tex.w() * tex.h() > 256 * 256) {
			status = "This texture is too big to paint here (" + tex.w() + "x" + tex.h() + ").";
			tex = null;
			return;
		}
		status = "";
		palette = colorsOf(TexturePack.original(id));
	}

	/** Die haeufigsten Farben der Original-Textur (fuer passende Pixel-Art). */
	private static int[] colorsOf(TexturePack.Tex t) {
		if (t == null) {
			return new int[0];
		}
		Map<Integer, Integer> count = new HashMap<>();
		for (int c : t.argb()) {
			if ((c >>> 24) > 40) {
				count.merge(c, 1, Integer::sum);
			}
		}
		return count.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(16)
				.mapToInt(Map.Entry::getKey).toArray();
	}

	private TexturePack.Tex draft() {
		String id = tex.id();
		TexturePack.Tex d = drafts.get(id);
		if (d == null) {
			d = tex.copy();
			drafts.put(id, d);
			tex = d;
			rebuildWidgets();
		}
		return d;
	}

	private int dirtyCount() {
		return drafts.size();
	}

	// ---------- Malen ----------

	private void pushUndo() {
		if (tex == null) {
			return;
		}
		undo.push(tex.argb().clone());
		while (undo.size() > 80) {
			undo.removeLast();
		}
		redo.clear();
	}

	private void undo() {
		if (tex == null || undo.isEmpty()) {
			return;
		}
		TexturePack.Tex d = draft();
		redo.push(d.argb().clone());
		System.arraycopy(undo.pop(), 0, d.argb(), 0, d.argb().length);
		painted();
	}

	private void redo() {
		if (tex == null || redo.isEmpty()) {
			return;
		}
		TexturePack.Tex d = draft();
		undo.push(d.argb().clone());
		System.arraycopy(redo.pop(), 0, d.argb(), 0, d.argb().length);
		painted();
	}

	private void resetToOriginal() {
		if (tex == null) {
			return;
		}
		TexturePack.Tex o = TexturePack.original(tex.id());
		if (o == null) {
			return;
		}
		pushUndo();
		TexturePack.Tex d = draft();
		if (o.w() == d.w() && o.h() == d.h()) {
			System.arraycopy(o.argb(), 0, d.argb(), 0, o.argb().length);
		} else {
			drafts.put(o.id(), o.copy());
			tex = drafts.get(o.id());
			undo.clear();
		}
		painted();
		status = "Back to the original - press Save to keep it.";
	}

	private void clearAll() {
		if (tex == null) {
			return;
		}
		pushUndo();
		java.util.Arrays.fill(draft().argb(), 0);
		painted();
	}

	private void set(int x, int y, int c) {
		TexturePack.Tex d = draft();
		if (x < 0 || y < 0 || x >= d.w() || y >= d.h()) {
			return;
		}
		d.argb()[y * d.w() + x] = c;
		if (mirror) {
			d.argb()[y * d.w() + (d.w() - 1 - x)] = c;
		}
	}

	private int[] pixelAt(double mx, double my) {
		if (tex == null) {
			return null;
		}
		int cs = cellSize();
		int x = (int) Math.floor((mx - canvasX()) / cs), y = (int) Math.floor((my - canvasY()) / cs);
		return x < 0 || y < 0 || x >= tex.w() || y >= tex.h() ? null : new int[] {x, y};
	}

	/** Ein Klick bzw. Ziehen auf der Leinwand. Linie vom letzten Punkt, damit beim schnellen Ziehen nichts fehlt. */
	private void stroke(int x, int y, boolean erase) {
		int c = erase || tool == 1 ? 0 : color;
		if (lastX < 0) {
			set(x, y, c);
		} else {
			int dx = Math.abs(x - lastX), dy = -Math.abs(y - lastY), sx = lastX < x ? 1 : -1, sy = lastY < y ? 1 : -1, err = dx + dy;
			int cx = lastX, cy = lastY;
			while (true) {
				set(cx, cy, c);
				if (cx == x && cy == y) {
					break;
				}
				int e2 = 2 * err;
				if (e2 >= dy) {
					err += dy;
					cx += sx;
				}
				if (e2 <= dx) {
					err += dx;
					cy += sy;
				}
			}
		}
		lastX = x;
		lastY = y;
	}

	private void fill(int x, int y, int c) {
		TexturePack.Tex d = draft();
		int w = d.w(), h = d.h();
		int target = d.argb()[y * w + x];
		if (target == c) {
			return;
		}
		ArrayDeque<int[]> q = new ArrayDeque<>();
		q.add(new int[] {x, y});
		while (!q.isEmpty()) {
			int[] p = q.poll();
			if (p[0] < 0 || p[1] < 0 || p[0] >= w || p[1] >= h || d.argb()[p[1] * w + p[0]] != target) {
				continue;
			}
			d.argb()[p[1] * w + p[0]] = c;
			if (mirror) {
				int mxp = w - 1 - p[0];
				if (d.argb()[p[1] * w + mxp] == target) {
					q.add(new int[] {mxp, p[1]});
				}
			}
			q.add(new int[] {p[0] + 1, p[1]});
			q.add(new int[] {p[0] - 1, p[1]});
			q.add(new int[] {p[0], p[1] + 1});
			q.add(new int[] {p[0], p[1] - 1});
		}
	}

	private void pickColor(int c) {
		if ((c >>> 24) == 0) {
			return;
		}
		color = c;
		hex.setValue(hexOf(c));
	}

	private void shade(float f) {
		int a = color >>> 24, r = (color >> 16) & 255, g = (color >> 8) & 255, b = color & 255;
		if (f > 1) {
			r += (int) ((255 - r) * (f - 1));
			g += (int) ((255 - g) * (f - 1));
			b += (int) ((255 - b) * (f - 1));
		} else {
			r = (int) (r * f);
			g = (int) (g * f);
			b = (int) (b * f);
		}
		pickColor(a << 24 | Mth.clamp(r, 0, 255) << 16 | Mth.clamp(g, 0, 255) << 8 | Mth.clamp(b, 0, 255));
	}

	private static String hexOf(int c) {
		return (c >>> 24) == 255 ? String.format("#%06X", c & 0xFFFFFF) : String.format("#%08X", c);
	}

	private static Integer parseHex(String s) {
		s = s.trim().replace("#", "");
		try {
			if (s.length() == 6) {
				return 0xFF000000 | Integer.parseInt(s, 16);
			}
			if (s.length() == 8) {
				return (int) Long.parseLong(s, 16);
			}
		} catch (NumberFormatException ignored) {
		}
		return null;
	}

	private void saveAll() {
		if (drafts.isEmpty()) {
			return;
		}
		int n = 0;
		try {
			for (TexturePack.Tex t : drafts.values()) {
				TexturePack.save(t);
				n++;
			}
		} catch (Exception e) {
			status = "Could not save: " + e.getMessage();
			return;
		}
		drafts.clear();
		cache.clear();
		edited = TexturePack.edited();
		status = n + (n == 1 ? " texture saved" : " textures saved") + " - reloading ...";
		TexturePack.apply();
		rebuildWidgets();
	}

	// ---------- Zeichnen ----------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (inScaled) { // hier ist schon verkleinert: fuer den Hintergrund zurueck auf den ganzen Bildschirm
			Gfx.push(g);
			Gfx.scale(g, 1 / uiScale);
			behind(g, Math.round(mouseX * uiScale), Math.round(mouseY * uiScale), partialTick);
			Gfx.pop(g);
		} else {
			behind(g, mouseX, mouseY, partialTick);
		}
		panel(g);
	}

	private void behind(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			if (!Liquid.on()) {
				extractBlurredBackground(g);
			}
			g.fill(0, 0, width, height, 0x40000000);
		} else {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
	}

	private void panel(GuiGraphicsExtractor g) {
		Gfx.push(g);
		if (!inScaled) {
			Gfx.scale(g, uiScale);
		}
		Ui.shadow(g, px, py, pw, ph, 14);
		Ui.glass(g, px, py, pw, ph, 18, Ui.BG);
		g.enableScissor(px + 2, py + 2, px + pw - 2, py + ph - 2);
		Ui.glow(g, px + 60, py, 140, Ui.blue(0x28));
		g.disableScissor();
		Ui.textScaled(g, font, "Texture Studio", Ui.BOLD, px + 16, py + 13, Ui.TEXT, 1.25f);
		Ui.textScaled(g, font, "Repaint any item - saved as the \"JenoXx Textures\" pack", Ui.REG, px + 16, py + 27, Ui.MUTE, 0.8f);
		g.fill(px + 12, py + 37, px + pw - 12, py + 38, Ui.LINE);
		Gfx.pop(g);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int realX, int realY, float partialTick) {
		int mouseX = (int) (realX / uiScale), mouseY = (int) (realY / uiScale);
		Gfx.push(g);
		Gfx.scale(g, uiScale);
		inScaled = true;
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		inScaled = false;
		Ui.iconButton(g, "close", px + pw - 30, py + 10, 20, Ui.in(mouseX, mouseY, px + pw - 30, py + 10, 20, 20), Ui.TILE_HOVER, Ui.DIM);
		renderList(g, mouseX, mouseY);
		renderCanvas(g, mouseX, mouseY);
		renderTools(g, mouseX, mouseY);
		Gfx.pop(g);
	}

	private void renderList(GuiGraphicsExtractor g, int mx, int my) {
		Ui.segmented(g, font, lx(), top() + 20, lw(), 15, new String[] {"All", "Changed"}, changedOnly ? 1 : 0, mx, my);
		List<Entry> list = filtered();
		int gh = bottom() - gridTop();
		int content = (list.size() + LCOLS - 1) / LCOLS * CELL;
		scrollMax = Math.max(0, content - gh);
		scroll = glide.step(scroll, scrollMax);
		hoverName = "";
		g.enableScissor(lx() - 2, gridTop(), lx() + lw() + 2, bottom());
		for (int i = 0; i < list.size(); i++) {
			int x = lx() + (i % LCOLS) * CELL, y = gridTop() + (i / LCOLS) * CELL - scroll;
			if (y + CELL < gridTop() || y > bottom()) {
				continue;
			}
			Entry e = list.get(i);
			boolean on = e.id.equals(item);
			boolean hov = Ui.in(mx, my, x, y, CELL, CELL) && my >= gridTop() && my < bottom();
			if (on || hov) {
				Ui.box(g, x, y, CELL - 1, CELL - 1, 5, on ? Ui.blue(0x55) : Ui.TILE_HOVER, on ? Ui.blue(0xD0) : Ui.LINE);
			}
			if (hov) {
				hoverName = e.name;
			}
			g.item(e.stack, x + 2, y + 2);
			if (isEdited(e.id)) {
				g.fill(x + CELL - 5, y + 1, x + CELL - 2, y + 4, 0xFF3DDC84);
			}
		}
		g.disableScissor();
		if (list.isEmpty()) {
			Ui.center(g, font, changedOnly ? "Nothing changed yet" : "No item found", lx() + lw() / 2, gridTop() + 20, Ui.MUTE);
		}
	}

	private void renderCanvas(GuiGraphicsExtractor g, int mx, int my) {
		String title = hoverName.isEmpty() ? (item == null ? "" : nameOf(item)) : hoverName;
		Ui.text(g, font, Ui.fit(font, title, cr() - cl() - 92), Ui.BOLD, cl(), top() + 4, Ui.TEXT);
		if (layers.size() > 1) {
			for (int i = 0; i < layers.size(); i++) {
				int[] b = tabBox(i);
				boolean on = i == layer, hov = Ui.in(mx, my, b[0], b[1], b[2], b[3]);
				Ui.fill(g, b[0], b[1], b[2], b[3], 8, on ? 0xE6FFFFFF : hov ? Ui.TILE_HOVER : Ui.TILE);
				Ui.center(g, font, Ui.fit(font, layers.get(i).label(), b[2] - 8), b[0] + b[2] / 2, b[1] + 4, on ? 0xFF101014 : Ui.TEXT);
				if (drafts.containsKey(layers.get(i).tex()) || edited.contains(layers.get(i).tex())) {
					g.fill(b[0] + b[2] - 6, b[1] + 3, b[0] + b[2] - 3, b[1] + 6, 0xFF3DDC84);
				}
			}
		}
		if (tex == null) {
			Ui.center(g, font, Ui.fit(font, status, cr() - cl()), (cl() + cr()) / 2, (ctop() + cbot()) / 2, Ui.MUTE);
			return;
		}
		int cs = cellSize(), x0 = canvasX(), y0 = canvasY(), w = tex.w(), h = tex.h();
		Ui.fill(g, x0 - 4, y0 - 4, w * cs + 8, h * cs + 8, 6, 0x50000000);
		int checker = Math.max(1, cs / 2);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int c = tex.argb()[y * w + x];
				int sx = x0 + x * cs, sy = y0 + y * cs;
				if ((c >>> 24) < 255) {
					if (checker * 2 == cs && cs >= 4) {
						g.fill(sx, sy, sx + cs, sy + cs, 0xFF2A2F3A);
						g.fill(sx, sy, sx + checker, sy + checker, 0xFF3A404D);
						g.fill(sx + checker, sy + checker, sx + cs, sy + cs, 0xFF3A404D);
					} else {
						g.fill(sx, sy, sx + cs, sy + cs, ((x + y) & 1) == 0 ? 0xFF2A2F3A : 0xFF3A404D);
					}
				}
				if ((c >>> 24) > 0) {
					g.fill(sx, sy, sx + cs, sy + cs, c);
				}
			}
		}
		// Bild, das sich mehrere Teile teilen: was nicht zu diesem Item gehoert, abdunkeln
		WornLook.Part part = layers.get(layer);
		if (part.area() != null) {
			int k = Math.max(1, w / 64), ax = part.area()[0] * k, ay = part.area()[1] * k, bx = Math.min(w, part.area()[2] * k), by = Math.min(h, part.area()[3] * k);
			g.fill(x0, y0, x0 + w * cs, y0 + ay * cs, 0xB0101014);
			g.fill(x0, y0 + by * cs, x0 + w * cs, y0 + h * cs, 0xB0101014);
			g.fill(x0, y0 + ay * cs, x0 + ax * cs, y0 + by * cs, 0xB0101014);
			g.fill(x0 + bx * cs, y0 + ay * cs, x0 + w * cs, y0 + by * cs, 0xB0101014);
			Ui.ring(g, x0 + ax * cs - 1, y0 + ay * cs - 1, (bx - ax) * cs + 2, (by - ay) * cs + 2, 0, Ui.blue(0xC0));
		}
		if (cs >= 8) {
			for (int x = 1; x < w; x++) {
				g.fill(x0 + x * cs, y0, x0 + x * cs + 1, y0 + h * cs, 0x16000000);
			}
			for (int y = 1; y < h; y++) {
				g.fill(x0, y0 + y * cs, x0 + w * cs, y0 + y * cs + 1, 0x16000000);
			}
		}
		if (mirror) {
			int mxl = x0 + w * cs / 2;
			g.fill(mxl, y0 - 4, mxl + 1, y0 + h * cs + 4, Ui.blue(0xA0));
		}
		int[] p = pixelAt(mx, my);
		if (p != null) {
			int sx = x0 + p[0] * cs, sy = y0 + p[1] * cs;
			Ui.ring(g, sx - 1, sy - 1, cs + 2, cs + 2, 0, 0xFFFFFFFF);
		}
		String id = tex.id();
		String info = (p != null ? p[0] + ", " + p[1] + "   " : "Left click paints, right click erases - keys B E G I M   ") + w + "x" + h + "   " + id
				+ (id.contains(":block/") ? "  (block texture - the block changes too)" : part.area() != null ? "  (the dark part belongs to other armor)" : "");
		Ui.textScaled(g, font, Ui.fit(font, status.isEmpty() ? info : status, (int) ((cr() - cl()) / 0.8f)), Ui.REG, cl(), bottom() - 8,
				status.isEmpty() ? Ui.MUTE : Ui.GREEN, 0.8f);
	}

	private static String nameOf(String itemId) {
		for (Entry e : all()) {
			if (e.id.equals(itemId)) {
				return e.name;
			}
		}
		return itemId;
	}

	private void renderTools(GuiGraphicsExtractor g, int mx, int my) {
		int rx = rx(), rw = rw(), t = top();
		Ui.segmented(g, font, rx, t, rw, 16, TOOLS, tool, mx, my);
		Ui.segmented(g, font, rx, t + 20, rw, 16, MIRROR, mirror ? 1 : 0, mx, my);
		Ui.fill(g, rx, t + 40, 18, 18, 5, 0xFF2A2F3A);
		Ui.fill(g, rx, t + 40, 18, 18, 5, color);
		// Farben: Grundfarben, darunter die Farben der Original-Textur
		int[] all = colours();
		for (int i = 0; i < all.length; i++) {
			int[] p = swatchPos(i);
			swatch(g, all[i], p[0], p[1], mx, my);
		}
		int end = swatchPos(all.length - 1)[1] + SW + 6;
		if (canFollow()) {
			Ui.segmented(g, font, rx, end, rw, 16, follows(), follow ? 0 : 1, mx, my);
			end += 20;
		}
		// so sieht es im Spiel aus
		int room = bottom() - 42 - end;
		if (item != null && !layers.isEmpty() && room >= 44) {
			Ui.fill(g, rx, end, rw, room, 12, 0x38000000);
			String id = item;
			List<WornLook.Part> parts = layers;
			boolean block = cube;
			SkinTools.Skin skin = ItemFigure.skin();
			Map<String, TexturePack.Tex> snap = new HashMap<>();
			for (WornLook.Part p : parts) {
				snap.put(p.tex(), now(p.tex()));
			}
			float angle = 24 + (System.nanoTime() - opened) / 1e9f * 32 % 360;
			live.draw(g, rx + 2, end + 2, rw - 4, room - 4, 420, (w, h) -> ItemFigure.paint(w, h, id, parts, block, snap::get, skin, angle));
		}
	}

	private int[] colours() {
		int[] all = java.util.Arrays.copyOf(BASE, BASE.length + palette.length);
		System.arraycopy(palette, 0, all, BASE.length, palette.length);
		return all;
	}

	/** Position der Farbe i: 8 je Reihe, die Farben der Textur mit etwas Abstand darunter. */
	private int[] swatchPos(int i) {
		int base = i < BASE.length ? 0 : 4;
		int row = i < BASE.length ? i / 8 : (BASE.length + 7) / 8 + (i - BASE.length) / 8;
		int col = i < BASE.length ? i % 8 : (i - BASE.length) % 8;
		return new int[] {rx() + col * SP + 1, top() + 64 + row * SP + base};
	}

	private void swatch(GuiGraphicsExtractor g, int c, int x, int y, int mx, int my) {
		boolean on = c == color;
		Ui.fill(g, x, y, SW, SW, 3, c);
		if (on) {
			Ui.ring(g, x - 1, y - 1, SW + 2, SW + 2, 4, 0xFFFFFFFF);
		} else if (Ui.in(mx, my, x, y, SW, SW)) {
			Ui.ring(g, x - 1, y - 1, SW + 2, SW + 2, 4, 0x80FFFFFF);
		}
	}

	private int swatchAt(double mx, double my) {
		int[] all = colours();
		for (int i = 0; i < all.length; i++) {
			int[] p = swatchPos(i);
			if (Ui.in(mx, my, p[0], p[1], SW, SW)) {
				return all[i];
			}
		}
		return 0;
	}

	// ---------- Eingabe ----------

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		if (Ui.in(mx, my, px + pw - 30, py + 10, 20, 20)) {
			onClose();
			return true;
		}
		if (super.mouseClicked(In.mb(mx, my, button), In.dbl)) {
			return true;
		}
		setFocused(null);
		int rx = rx(), rw = rw(), t = top();
		int s = Ui.segmentAt(font, rx, t, rw, 16, TOOLS, mx, my);
		if (s >= 0) {
			tool = s;
			return true;
		}
		s = Ui.segmentAt(font, rx, t + 20, rw, 16, MIRROR, mx, my);
		if (s >= 0) {
			mirror = s == 1;
			return true;
		}
		s = Ui.segmentAt(font, lx(), t + 20, lw(), 15, new String[] {"All", "Changed"}, mx, my);
		if (s >= 0) {
			changedOnly = s == 1;
			scroll = 0;
			return true;
		}
		if (canFollow()) {
			s = Ui.segmentAt(font, rx, swatchPos(colours().length - 1)[1] + SW + 6, rw, 16, follows(), mx, my);
			if (s >= 0) {
				follow = s == 0;
				if (follow) {
					copyColours(true);
					loadLayer();
					rebuildWidgets();
				}
				MenuFrame.click();
				return true;
			}
		}
		for (int i = 0; i < layers.size() && layers.size() > 1; i++) {
			int[] b = tabBox(i);
			if (Ui.in(mx, my, b[0], b[1], b[2], b[3])) {
				MenuFrame.click();
				layer = i;
				loadLayer();
				rebuildWidgets();
				return true;
			}
		}
		int sw = swatchAt(mx, my);
		if (sw != 0) {
			pickColor(sw);
			return true;
		}
		if (my >= gridTop() && my < bottom() && Ui.in(mx, my, lx(), gridTop(), lw(), bottom() - gridTop())) {
			int i = (int) ((my - gridTop() + scroll) / CELL) * LCOLS + (int) ((mx - lx()) / CELL);
			List<Entry> list = filtered();
			if (i >= 0 && i < list.size()) {
				MenuFrame.click();
				select(list.get(i).id);
			}
			return true;
		}
		int[] p = pixelAt(mx, my);
		if (p != null) {
			int c = tex.argb()[p[1] * tex.w() + p[0]];
			if (tool == 3 && button == 0) {
				pickColor(c);
				return true;
			}
			pushUndo();
			if (tool == 2 && button == 0) {
				fill(p[0], p[1], color);
				painted();
				return true;
			}
			painting = true;
			lastX = -1;
			stroke(p[0], p[1], button == 1);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		if (painting) {
			int[] p = pixelAt(mx, my);
			if (p != null) {
				stroke(p[0], p[1], button == 1);
			} else {
				lastX = -1;
			}
			return true;
		}
		return super.mouseDragged(In.mb(mx, my, button), dx, dy);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		if (painting) {
			painted();
		}
		painting = false;
		lastX = -1;
		return super.mouseReleased(In.mb(mx, my, button));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		mx /= uiScale;
		my /= uiScale;
		if (mx < lx() + lw() + 6) {
			glide.wheel(scroll, -sy * CELL * 2.5, scrollMax);
		}
		return true;
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key(), scan = jxKey.scancode(), mods = jxKey.modifiers();
		boolean typing = getFocused() instanceof FlatEditBox;
		boolean ctrl = (mods & 2) != 0;
		if (ctrl && key == 90) { // Z
			if ((mods & 1) != 0) {
				redo();
			} else {
				undo();
			}
			return true;
		}
		if (ctrl && key == 89) { // Y
			redo();
			return true;
		}
		if (ctrl && key == 83) { // S
			saveAll();
			return true;
		}
		if (!typing) {
			int t = switch (key) {
				case 66 -> 0; // B
				case 69 -> 1; // E
				case 71 -> 2; // G
				case 73 -> 3; // I
				default -> -1;
			};
			if (t >= 0) {
				tool = t;
				return true;
			}
			if (key == 77) { // M
				mirror = !mirror;
				return true;
			}
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, mods));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		if (!drafts.isEmpty()) {
			saveAll();
		}
		live.close();
		minecraft.gui.setScreen(parent);
	}
}
