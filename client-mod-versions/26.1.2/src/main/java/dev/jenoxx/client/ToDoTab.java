package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Seite "To-Do" im Mod-Menue: Aufgaben anlegen, abhaken (Kreis), bearbeiten (Text anklicken), loeschen. */
public class ToDoTab {
	private static final int ROW_H = 24;
	private final ModMenuScreen screen;
	private final Minecraft mc = Minecraft.getInstance();
	private String input = "";
	private boolean inputFocus = true;
	private int editing = -1;
	private String editText = "";

	ToDoTab(ModMenuScreen screen) {
		this.screen = screen;
	}

	private int x() { return screen.listX; }
	private int w() { return screen.listW - 8; }
	private int fieldY() { return screen.f.cy + 36; }
	private int rowsY() { return fieldY() + 30; }
	private int hudX() { return x() + w() - 26; }

	void render(GuiGraphicsExtractor g, int mx, int my) {
		Font font = mc.font;
		List<ToDo.Item> items = ToDo.items();
		screen.f.title(g, font, "To-Do", items.isEmpty() ? "Up to " + ToDo.MAX + " tasks"
				: ToDo.doneCount() + " of " + items.size() + " done", x(), Ui.MUTE);
		// HUD an/aus
		Ui.right(g, font, "Show on HUD", hudX() - 6, screen.f.cy + 7, Ui.DIM);
		Ui.toggle(g, hudX(), screen.f.cy + 4, 26, 14, Settings.TODO.enabled, Ui.in(mx, my, hudX(), screen.f.cy + 4, 26, 14));

		// Eingabe
		boolean full = items.size() >= ToDo.MAX;
		int fw = w() - 30;
		Ui.box(g, x(), fieldY(), fw, 22, 11, Ui.FIELD, inputFocus && editing < 0 ? Look.alpha(Ui.BLUE, 0xB0) : Ui.LINE);
		String shown = full ? "The list is full (10 tasks)" : input.isEmpty() && !(inputFocus && editing < 0) ? "Add a task..." : input
				+ (inputFocus && editing < 0 && (System.currentTimeMillis() / 450) % 2 == 0 ? "|" : "");
		Ui.text(g, font, Ui.fit(font, shown, fw - 20), x() + 10, fieldY() + 7, input.isEmpty() ? Ui.MUTE : Ui.TEXT);
		boolean ah = !full && Ui.in(mx, my, x() + fw + 6, fieldY(), 22, 22);
		Ui.fill(g, x() + fw + 6, fieldY(), 22, 22, 11, full ? Ui.TILE : (ah ? Ui.BLUE_HI : Ui.BLUE));
		Ui.icon(g, "plus", x() + fw + 12, fieldY() + 6, 10, Ui.ON_ACCENT);

		for (int i = 0; i < items.size(); i++) {
			ToDo.Item it = items.get(i);
			int y = rowsY() + i * (ROW_H + 3);
			boolean hov = Ui.in(mx, my, x(), y, w(), ROW_H);
			Ui.fill(g, x(), y, w(), ROW_H, 9, hov ? Ui.TILE_HOVER : Ui.TILE);
			int tw = w() - 80;
			if (editing == i) {
				Ui.box(g, x() + 6, y + 3, tw, 18, 8, Ui.FIELD, Look.alpha(Ui.BLUE, 0xB0));
				String t = editText + ((System.currentTimeMillis() / 450) % 2 == 0 ? "|" : "");
				Ui.text(g, font, Ui.fit(font, t, tw - 12), x() + 12, y + 8, Ui.TEXT);
			} else {
				int col = it.done ? Ui.MUTE : Ui.TEXT;
				String t = Ui.fit(font, it.text, tw);
				Ui.text(g, font, t, x() + 12, y + 8, col);
				if (it.done) {
					g.fill(x() + 12, y + 12, x() + 12 + Ui.width(font, t), y + 13, Ui.MUTE);
				}
			}
			int cx = x() + w() - 58;
			boolean ch = Ui.in(mx, my, cx - 3, y + 3, 18, 18);
			ToDo.circle(g, cx, y + 6, 12, it.done, ch ? Ui.TEXT : (it.done ? Ui.TEXT : Ui.DIM));
			int dx = x() + w() - 30;
			Ui.iconButton(g, "trash", dx, y + 3, 18, Ui.in(mx, my, dx, y + 3, 18, 18), Look.alpha(Ui.RED, 0xD0), Ui.MUTE);
		}
		if (items.isEmpty()) {
			Ui.center(g, font, "No tasks yet. Write one above and press Enter.", x() + w() / 2, rowsY() + 30, Ui.DIM);
		}
	}

	boolean mouseClicked(double mx, double my, int button) {
		if (button != 0) {
			return false;
		}
		if (Ui.in(mx, my, hudX(), screen.f.cy + 4, 26, 14)) {
			Settings.TODO.toggle();
			Settings.save();
			MenuFrame.click();
			return true;
		}
		commitEdit();
		List<ToDo.Item> items = ToDo.items();
		int fw = w() - 30;
		if (Ui.in(mx, my, x() + fw + 6, fieldY(), 22, 22)) {
			if (ToDo.add(input)) {
				input = "";
				MenuFrame.click();
			}
			return true;
		}
		inputFocus = Ui.in(mx, my, x(), fieldY(), fw, 22);
		for (int i = 0; i < items.size(); i++) {
			int y = rowsY() + i * (ROW_H + 3);
			int cx = x() + w() - 58;
			if (Ui.in(mx, my, cx - 3, y + 3, 18, 18)) {
				items.get(i).done = !items.get(i).done;
				ToDo.save();
				MenuFrame.click();
				return true;
			}
			int dx = x() + w() - 30;
			if (Ui.in(mx, my, dx, y + 3, 18, 18)) {
				items.remove(i);
				ToDo.save();
				MenuFrame.click();
				return true;
			}
			if (Ui.in(mx, my, x(), y, w() - 80, ROW_H)) {
				editing = i;
				editText = items.get(i).text;
				inputFocus = false;
				return true;
			}
		}
		return inputFocus;
	}

	private void commitEdit() {
		if (editing >= 0) {
			List<ToDo.Item> items = ToDo.items();
			if (editing < items.size()) {
				String t = editText.trim();
				if (t.isEmpty()) {
					items.remove(editing);
				} else {
					items.get(editing).text = t;
				}
				ToDo.save();
			}
			editing = -1;
		}
	}

	boolean charTyped(char c) {
		if (c < 32 || c == 127) {
			return false;
		}
		if (editing >= 0) {
			if (editText.length() < 48) {
				editText += c;
			}
			return true;
		}
		if (inputFocus && input.length() < 48) {
			input += c;
			return true;
		}
		return false;
	}

	boolean keyPressed(int key) {
		if (editing >= 0) {
			if (key == GLFW.GLFW_KEY_BACKSPACE && !editText.isEmpty()) {
				editText = editText.substring(0, editText.length() - 1);
			} else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
				commitEdit();
			}
			return true;
		}
		if (inputFocus) {
			if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (!input.isEmpty()) {
					input = input.substring(0, input.length() - 1);
				}
				return true;
			}
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				if (ToDo.add(input)) {
					input = "";
				}
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				inputFocus = false;
				return true;
			}
			return key != GLFW.GLFW_KEY_LEFT_SHIFT && key != GLFW.GLFW_KEY_RIGHT_SHIFT;
		}
		return false;
	}
}
