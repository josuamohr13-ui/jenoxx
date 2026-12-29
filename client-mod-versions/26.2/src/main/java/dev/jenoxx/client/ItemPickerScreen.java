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
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Item-Auswahl fuer Text-Einstellungen: alle Items als Bilder mit Suche, anklicken statt eintippen. */
public class ItemPickerScreen extends Screen {
	private static final int CELL = 22;

	/** Ein Eintrag der Liste: Item-ID ("diamond" bzw. "mod:item"), Bild und Name. */
	private record Entry(String id, ItemStack stack, String name) {}

	private static List<Entry> cache;

	private final Screen parent;
	private final Setting setting;
	private final boolean multi;
	private final Set<String> picked = new LinkedHashSet<>();
	private String search = "";
	private boolean searchFocus = true;
	private int scroll;
	private final Glide glide = new Glide();
	private boolean dragBar;
	private int dragGrab;
	private String hoverName = "";
	private int px, py, pw, ph, gridX, gridY, gridW, gridH, cols;

	public ItemPickerScreen(Screen parent, Setting setting) {
		super(Component.literal("Items"));
		this.parent = parent;
		this.setting = setting;
		this.multi = setting.itemPicker == 2;
		picked.addAll(parse(setting.getText()));
	}

	public static void open(Setting s) {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new ItemPickerScreen(mc.gui.screen(), s));
	}

	// ---------- Daten ----------

	private static List<Entry> all() {
		if (cache == null) {
			List<Entry> out = new ArrayList<>();
			for (Item item : BuiltInRegistries.ITEM) {
				if (item == Items.AIR) {
					continue;
				}
				ItemStack st = new ItemStack(item);
				out.add(new Entry(shortId(ItemModel.idOf(item)), st, st.getHoverName().getString()));
			}
			cache = out;
		}
		return cache;
	}

	/** "minecraft:diamond" -> "diamond", andere Mods behalten ihren Namensraum. */
	private static String shortId(String id) {
		return id.startsWith("minecraft:") ? id.substring(10) : id;
	}

	private static List<String> parse(String text) {
		List<String> out = new ArrayList<>();
		for (String p : text.split(",")) {
			p = p.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
			if (!p.isEmpty()) {
				out.add(shortId(p));
			}
		}
		return out;
	}

	private static String nameOf(String id) {
		for (Entry e : all()) {
			if (e.id.equals(id)) {
				return e.name;
			}
		}
		return id;
	}

	/** Anzeige im Einstellungsfeld: Name(n) der gewaehlten Items. */
	public static String summary(Setting s) {
		List<String> ids = parse(s.getText());
		if (ids.isEmpty()) {
			return s.itemPicker == 2 ? "None - click to choose" : "Click to choose";
		}
		if (s.itemPicker == 1 || ids.size() == 1) {
			return nameOf(ids.get(0));
		}
		StringBuilder b = new StringBuilder(ids.size() + ": ");
		for (int i = 0; i < ids.size(); i++) {
			b.append(i == 0 ? "" : ", ").append(nameOf(ids.get(i)));
		}
		return b.toString();
	}

	private List<Entry> filtered() {
		String q = search.trim().toLowerCase(Locale.ROOT);
		List<Entry> out = new ArrayList<>();
		for (Entry e : all()) {
			if (q.isEmpty() || e.name.toLowerCase(Locale.ROOT).contains(q) || e.id.contains(q.replace(' ', '_'))) {
				out.add(e);
			}
		}
		return out;
	}

	private void save() {
		if (multi) {
			setting.setText(String.join(", ", picked));
		} else {
			String id = picked.isEmpty() ? "" : picked.iterator().next();
			setting.setText(id.isEmpty() || id.contains(":") ? id : "minecraft:" + id);
		}
		Settings.save();
	}

	// ---------- Aufbau ----------

	@Override
	protected void init() {
		pw = Math.min(Mth.clamp((int) (width * 0.62), 360, 560), width - 12);
		ph = Math.min(Mth.clamp((int) (height * 0.8), 240, 400), height - 12);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		gridX = px + 16;
		gridY = py + 50;
		cols = Math.max(4, (pw - 44) / CELL);
		gridW = cols * CELL;
		gridX = px + (pw - 12 - gridW) / 2;
		gridH = py + ph - 40 - gridY;
	}

	private int rows(int n) { return (n + cols - 1) / cols; }
	private int contentH(int n) { return rows(n) * CELL; }
	private int maxScroll(int n) { return Math.max(0, contentH(n) - gridH); }
	private int barX() { return px + pw - 12; }
	private int doneX() { return px + pw - 16 - 70; }
	private int clearX() { return doneX() - 8 - 60; }
	private int footY() { return py + ph - 30; }

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			if (!Liquid.on()) {
				extractBlurredBackground(g);
			}
			Ui.veil(g, width, height, 0x40);
		} else {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		Ui.shadow(g, px, py, pw, ph, 14);
		Ui.glass(g, px, py, pw, ph, 18, Ui.BG);
		g.enableScissor(px + 2, py + 2, px + pw - 2, py + ph - 2);
		Ui.glow(g, px + 60, py, 140, Ui.blue(0x28));
		g.disableScissor();

		boolean back = Ui.in(mouseX, mouseY, px + 14, py + 14, 20, 20);
		Ui.iconButton(g, "chevron_left", px + 14, py + 14, 20, back, Ui.TILE_HOVER, Ui.TEXT);
		Ui.textScaled(g, font, multi ? "Choose items" : "Choose an item", Ui.BOLD, px + 42, py + 15, Ui.TEXT, 1.35f);
		Ui.textScaled(g, font, Ui.fit(font, setting.label, 200), Ui.REG, px + 42, py + 29, Ui.MUTE, 0.8f);

		// Suche
		int sw = Math.min(170, pw - 260);
		int sx = px + pw - 16 - sw;
		Ui.box(g, sx, py + 15, sw, 18, 9, Ui.FIELD, searchFocus ? Ui.blue(0xA0) : Ui.LINE);
		Ui.icon(g, "search", sx + 7, py + 19, 9, Ui.MUTE);
		String shown = search.isEmpty() && !searchFocus ? "Search" : search + (searchFocus && (System.currentTimeMillis() / 450) % 2 == 0 ? "|" : "");
		if (!search.isEmpty()) {
			FlatEditBox.drawClear(g, sx, py + 15, sw, 18, FlatEditBox.overClear(mouseX, mouseY, sx, py + 15, sw, 18));
		}
		Ui.text(g, font, Ui.fit(font, shown, sw - 40), sx + 21, py + 20, search.isEmpty() && !searchFocus ? Ui.MUTE : Ui.TEXT);

		// Raster
		List<Entry> list = filtered();
		scroll = glide.step(scroll, maxScroll(list.size()));
		hoverName = "";
		g.enableScissor(gridX - 2, gridY, gridX + gridW + 2, gridY + gridH);
		for (int i = 0; i < list.size(); i++) {
			int x = gridX + (i % cols) * CELL;
			int y = gridY + (i / cols) * CELL - scroll;
			if (y + CELL < gridY || y > gridY + gridH) {
				continue;
			}
			Entry e = list.get(i);
			boolean on = picked.contains(e.id);
			boolean hov = Ui.in(mouseX, mouseY, x, y, CELL, CELL) && mouseY >= gridY && mouseY < gridY + gridH;
			if (on || hov) {
				Ui.box(g, x + 1, y + 1, CELL - 2, CELL - 2, 5, on ? Ui.blue(0x55) : Ui.TILE_HOVER, on ? Ui.blue(0xD0) : Ui.LINE);
			}
			if (hov) {
				hoverName = e.name + "  (" + e.id + ")";
			}
			g.item(e.stack, x + 3, y + 3);
		}
		g.disableScissor();
		if (list.isEmpty()) {
			Ui.center(g, font, "No item found", px + pw / 2, gridY + 30, Ui.MUTE);
		}
		if (maxScroll(list.size()) > 0) {
			Ui.scrollbar(g, barX(), gridY, gridH, contentH(list.size()), gridH, scroll,
					dragBar || Ui.in(mouseX, mouseY, barX() - 3, gridY, 10, gridH));
		}

		// Fusszeile: Name unter der Maus bzw. Auswahl, Knoepfe
		String info = !hoverName.isEmpty() ? hoverName
				: picked.isEmpty() ? "Nothing chosen" : (multi ? picked.size() + " chosen" : nameOf(picked.iterator().next()));
		Ui.text(g, font, Ui.fit(font, info, clearX() - px - 30), px + 18, footY() + 5, hoverName.isEmpty() ? Ui.MUTE : Ui.TEXT);
		boolean ch = Ui.in(mouseX, mouseY, clearX(), footY(), 60, 18);
		Ui.box(g, clearX(), footY(), 60, 18, 9, ch ? Ui.TILE_HOVER : Ui.TILE, Ui.LINE);
		Ui.center(g, font, "Clear", clearX() + 30, footY() + 5, Ui.TEXT);
		boolean dh = Ui.in(mouseX, mouseY, doneX(), footY(), 70, 18);
		Ui.fill(g, doneX(), footY(), 70, 18, 9, dh ? Ui.BLUE_HI : Ui.BLUE);
		Ui.center(g, font, "Done", doneX() + 35, footY() + 5, Ui.ON_ACCENT);
	}

	// ---------- Eingabe ----------

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (button != 0) {
			return super.mouseClicked(In.mb(mx, my, button), In.dbl);
		}
		if (Ui.in(mx, my, px + 14, py + 14, 20, 20) || Ui.in(mx, my, doneX(), footY(), 70, 18)) {
			MenuFrame.click();
			onClose();
			return true;
		}
		if (Ui.in(mx, my, clearX(), footY(), 60, 18)) {
			MenuFrame.click();
			picked.clear();
			save();
			return true;
		}
		int sw = Math.min(170, pw - 260);
		searchFocus = Ui.in(mx, my, px + pw - 16 - sw, py + 15, sw, 18) || searchFocus && !Ui.in(mx, my, gridX, gridY, gridW, gridH);
		if (!search.isEmpty() && FlatEditBox.overClear(mx, my, px + pw - 16 - sw, py + 15, sw, 18)) {
			search = "";
			scroll = 0;
			MenuFrame.click();
			return true;
		}
		List<Entry> list = filtered();
		if (maxScroll(list.size()) > 0 && Ui.in(mx, my, barX() - 3, gridY, 10, gridH)) {
			int content = contentH(list.size());
			int thumbH = Math.max(18, (int) ((long) gridH * gridH / Math.max(1, content)));
			int thumbY = gridY + (int) ((gridH - thumbH) * (scroll / (double) Math.max(1, maxScroll(list.size()))));
			dragGrab = my >= thumbY && my < thumbY + thumbH ? (int) (my - thumbY) : thumbH / 2;
			scroll = Ui.scrollFromThumb(my, gridY, gridH, content, gridH, dragGrab);
			dragBar = true;
			return true;
		}
		if (!Ui.in(mx, my, gridX, gridY, gridW, gridH)) {
			return true;
		}
		int col = (int) ((mx - gridX) / CELL);
		int row = (int) ((my - gridY + scroll) / CELL);
		int i = row * cols + col;
		if (col < 0 || col >= cols || i < 0 || i >= list.size()) {
			return true;
		}
		String id = list.get(i).id;
		MenuFrame.click();
		if (multi) {
			if (!picked.remove(id)) {
				picked.add(id);
			}
			save();
		} else {
			picked.clear();
			picked.add(id);
			save();
			onClose();
		}
		return true;
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (dragBar) {
			scroll = Ui.scrollFromThumb(my, gridY, gridH, contentH(filtered().size()), gridH, dragGrab);
			return true;
		}
		return super.mouseDragged(In.mb(mx, my, button), dx, dy);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		dragBar = false;
		return super.mouseReleased(In.mb(mx, my, button));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		glide.wheel(scroll, -sy * CELL * 2.5, maxScroll(filtered().size()));
		return true;
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent jxChar) {
		char c = (char) jxChar.codepoint();
		int modifiers = 0;
		if (c >= 32 && c != 127 && search.length() < 30) {
			searchFocus = true;
			search += c;
			scroll = 0;
			return true;
		}
		return super.charTyped(new net.minecraft.client.input.CharacterEvent(c));
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key(), scan = jxKey.scancode(), mods = jxKey.modifiers();
		if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
			search = search.substring(0, search.length() - 1);
			scroll = 0;
			return true;
		}
		if (key == GLFW.GLFW_KEY_ENTER && !multi) {
			List<Entry> list = filtered();
			if (!list.isEmpty()) {
				picked.clear();
				picked.add(list.get(0).id);
				save();
				onClose();
			}
			return true;
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, mods));
	}

	@Override
	public void onClose() {
		save();
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
