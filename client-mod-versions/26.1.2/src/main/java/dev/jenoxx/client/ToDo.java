package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** To-Do-Liste (bis zu 10 Eintraege): Daten + HUD. Bearbeitet wird sie im Mod-Menue (Seite "To-Do"). */
public final class ToDo {
	public static final int MAX = 10;

	public static final class Item {
		public boolean done;
		public String text;

		Item(boolean done, String text) {
			this.done = done;
			this.text = text;
		}
	}

	private static List<Item> items;
	private static String loadedFrom;

	private ToDo() {}

	/** "1|Text\n0|Text" */
	public static List<Item> parse(String data) {
		List<Item> out = new ArrayList<>();
		for (String line : data.split("\n")) {
			if (line.length() >= 2 && line.charAt(1) == '|' && out.size() < MAX) {
				out.add(new Item(line.charAt(0) == '1', line.substring(2)));
			}
		}
		return out;
	}

	public static String serialize(List<Item> list) {
		StringBuilder sb = new StringBuilder();
		for (Item i : list) {
			if (sb.length() > 0) {
				sb.append('\n');
			}
			sb.append(i.done ? '1' : '0').append('|').append(i.text.replace('\n', ' '));
		}
		return sb.toString();
	}

	public static List<Item> items() {
		String d = Settings.TD_DATA.getText();
		if (items == null || !d.equals(loadedFrom)) {
			items = parse(d);
			loadedFrom = d;
		}
		return items;
	}

	public static void save() {
		loadedFrom = serialize(items());
		Settings.TD_DATA.setText(loadedFrom);
		Settings.save();
	}

	public static boolean add(String text) {
		String t = text.trim();
		if (t.isEmpty() || items().size() >= MAX) {
			return false;
		}
		items().add(new Item(false, t.length() > 48 ? t.substring(0, 48) : t));
		save();
		return true;
	}

	public static int doneCount() {
		int n = 0;
		for (Item i : items()) {
			if (i.done) {
				n++;
			}
		}
		return n;
	}

	/** Kreis: hohl = offen, weiss gefuellt = erledigt. */
	public static void circle(GuiGraphicsExtractor g, int x, int y, int size, boolean done, int color) {
		if (done) {
			Ui.fillRaw(g, x, y, size, size, size / 2, color);
		} else {
			Ui.ringRaw(g, x, y, size, size, size / 2, color);
		}
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		Font font = mc.font;
		List<Item> shown = new ArrayList<>();
		for (Item i : items()) {
			if (!(i.done && Settings.TD_HIDE_DONE.bool())) {
				shown.add(i);
			}
		}
		if (shown.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			shown.add(new Item(false, "Your tasks appear here"));
			shown.add(new Item(true, "Done tasks look like this"));
		}
		boolean title = Settings.TD_TITLE.bool();
		int w = title ? font.width("To-Do") : 0;
		for (Item i : shown) {
			w = Math.max(w, font.width(i.text) + 12);
		}
		w += 8;
		int h = shown.size() * 11 + 4 + (title ? 12 : 0);
		HudSettings hud = Settings.TD_HUD;
		HudRenderer.begin(g, hud, w, h);
		HudRenderer.background(g, hud, w, h);
		int color = hud.color != null ? hud.color.argb() : 0xFFFFFFFF;
		boolean shadow = hud.shadow != null && hud.shadow.bool();
		int y = 3;
		if (title) {
			Txt.drawString(g, font, "To-Do", 4, y, color, shadow);
			y += 12;
		}
		for (Item i : shown) {
			int c = i.done ? Draw.withAlpha(color, 0.55f) : color;
			Txt.drawString(g, font, i.text, 4, y, c, shadow);
			if (i.done && Settings.TD_STRIKE.bool()) {
				g.fill(4, y + 4, 4 + font.width(i.text), y + 5, c);
			}
			circle(g, w - 11, y, 7, i.done, color);
			y += 11;
		}
		HudRenderer.end(g);
	}
}
