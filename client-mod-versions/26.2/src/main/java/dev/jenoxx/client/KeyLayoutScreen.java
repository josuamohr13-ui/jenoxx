package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Eigene Tasten-Anordnung bauen: "Add key" und eine Taste druecken, dann mit der Maus hinschieben. Mausrad aendert die
 * Breite (mit Shift die Hoehe), Rechtsklick entfernt.
 */
public class KeyLayoutScreen extends Screen {
	/** Passt sich an kleine Fenster an: u = Groesse einer Taste. */
	private int pw = 400, ph = 268, u = 24;
	private final Screen parent;
	private final List<KeyBoard.Key> keys = new ArrayList<>();
	private int px, py, drag = -1;
	private float grabX, grabY;
	private boolean listening;

	public KeyLayoutScreen(Screen parent) {
		super(Component.literal("Key layout"));
		this.parent = parent;
		keys.addAll(KeyBoard.own());
	}

	public static void open() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		mc.gui.setScreen(new KeyLayoutScreen(mc.gui.screen()));
	}

	@Override
	protected void init() {
		u = Math.max(12, Math.min(24, Math.min((height - 112) / ROWS, (width - 52) / COLS)));
		pw = Math.max(390, COLS * u + 40);
		ph = ROWS * u + 100;
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		int by = py + ph - 30;
		addRenderableWidget(new GlassButton(px + 16, by, 74, 20, "Add key", 2, b -> listening = true));
		addRenderableWidget(new GlassButton(px + 94, by, 60, 20, "WASD", 0, b -> preset(KeyBoard.START)));
		addRenderableWidget(new GlassButton(px + 158, by, 60, 20, "Clear", 0, b -> keys.clear()));
		addRenderableWidget(new GlassButton(px + pw - 16 - 74, by, 74, 20, "Save", 1, b -> {
			Settings.KS_OWN.setText(KeyBoard.write(keys));
			Settings.KS_LAYOUT.set(3);
			Settings.save();
			onClose();
		}));
		addRenderableWidget(new GlassButton(px + pw - 16 - 74 - 72, by, 68, 20, "Cancel", 0, b -> onClose()));
	}

	private void preset(String s) {
		keys.clear();
		keys.addAll(KeyBoard.parse(s));
	}

	private int gx() {
		return px + (pw - COLS * u) / 2;
	}

	private int gy() {
		return py + 48;
	}

	private static final int COLS = 15, ROWS = 7;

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
		Look.update();
		Ui.iosGlass(g, px, py, pw, ph, 22);
		Ui.textScaled(g, font, "Build your own layout", Ui.BOLD, px + 18, py + 14, Ui.TEXT, 1.25f);
		Ui.textScaled(g, font, "Drag to move  \u00b7  Mouse wheel: wider (Shift: taller)  \u00b7  Right click: remove", Ui.REG, px + 18, py + 30, Ui.DIM, 0.8f);
		Ui.fill(g, gx() - 6, gy() - 6, COLS * u + 12, ROWS * u + 12, 12, Ui.FIELD);
		for (int x = 0; x <= COLS; x++) {
			for (int y = 0; y <= ROWS; y++) {
				g.fill(gx() + x * u, gy() + y * u, gx() + x * u + 1, gy() + y * u + 1, Ui.LINE | 0x30000000);
			}
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		if (drag >= 0 && drag < keys.size()) {
			KeyBoard.Key k = keys.get(drag);
			float nx = Math.round(((mouseX - gx()) / (float) u - grabX) * 4) / 4f, ny = Math.round(((mouseY - gy()) / (float) u - grabY) * 4) / 4f;
			keys.set(drag, k.at(Math.max(0, Math.min(COLS - k.w(), nx)), Math.max(0, Math.min(ROWS - k.h(), ny)), k.w()));
		}
		int over = hit(mouseX, mouseY);
		for (int i = 0; i < keys.size(); i++) {
			KeyBoard.Key k = keys.get(i);
			int x = gx() + Math.round(k.x() * u), y = gy() + Math.round(k.y() * u), w = Math.round(k.w() * u) - 2, h = Math.round(k.h() * u) - 2;
			boolean lit = i == drag || i == over;
			Ui.box(g, x, y, w, h, 7, lit ? Ui.BLUE : Ui.TILE_HOVER, Ui.PANEL_RING);
			String l = KeyBoard.label(k.code());
			float s = Math.min(1f, (w - 4) / (float) Math.max(1, Ui.width(font, l)));
			Ui.textScaled(g, font, l, Ui.REG, x + (w - Ui.width(font, l) * s) / 2f, y + (h - 8 * s) / 2f, lit ? Ui.ON_ACCENT : Ui.TEXT, s);
		}
		if (listening) {
			Ui.pill(g, font, px + pw / 2 - 90, gy() + ROWS * u / 2 - 11, 180, 22, "Press a key or mouse button...", Ui.BLUE, 0, Ui.ON_ACCENT);
		} else if (keys.isEmpty()) {
			Ui.center(g, font, "Click \"Add key\" to start", px + pw / 2, gy() + ROWS * u / 2 - 4, Ui.MUTE);
		}
	}

	private int hit(double mx, double my) {
		for (int i = keys.size() - 1; i >= 0; i--) {
			KeyBoard.Key k = keys.get(i);
			if (mx >= gx() + k.x() * u && mx < gx() + (k.x() + k.w()) * u && my >= gy() + k.y() * u && my < gy() + (k.y() + k.h()) * u) {
				return i;
			}
		}
		return -1;
	}

	/** Neue Taste auf den ersten freien Platz legen. */
	private void add(int code) {
		listening = false;
		float w = code == GLFW.GLFW_KEY_SPACE ? 3 : 1;
		for (int y = 0; y < ROWS; y++) {
			for (int x = 0; x + w <= COLS; x++) {
				boolean free = true;
				for (KeyBoard.Key k : keys) {
					free &= x + w <= k.x() || x >= k.x() + k.w() || y + 1 <= k.y() || y >= k.y() + k.h();
				}
				if (free) {
					keys.add(new KeyBoard.Key(code, x, y, w, 1));
					return;
				}
			}
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		if (listening) {
			add(KeyBoard.MOUSE + button);
			return true;
		}
		int i = hit(mouseX, mouseY);
		if (i >= 0) {
			if (button == 1) {
				keys.remove(i);
			} else if (button == 0) {
				KeyBoard.Key k = keys.remove(i);
				keys.add(k); // nach vorn
				drag = keys.size() - 1;
				grabX = (float) ((mouseX - gx()) / u - k.x());
				grabY = (float) ((mouseY - gy()) / u - k.y());
			}
			return true;
		}
		return super.mouseClicked(In.mb(mouseX, mouseY, button), In.dbl);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		double mouseX = jxEvent.x(), mouseY = jxEvent.y();
		int button = jxEvent.button();
		drag = -1;
		return super.mouseReleased(In.mb(mouseX, mouseY, button));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int i = hit(mouseX, mouseY);
		if (i >= 0) {
			KeyBoard.Key k = keys.get(i);
			float d = scrollX + scrollY > 0 ? 0.25f : -0.25f;
			boolean tall = KeyBoard.down(minecraft, GLFW.GLFW_KEY_LEFT_SHIFT);
			keys.set(i, new KeyBoard.Key(k.code(), k.x(), k.y(), tall ? k.w() : Math.max(0.5f, Math.min(COLS - k.x(), k.w() + d)),
					tall ? Math.max(0.5f, Math.min(ROWS - k.y(), k.h() + d)) : k.h()));
		}
		return true;
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int keyCode = jxKey.key(), scanCode = jxKey.scancode(), modifiers = jxKey.modifiers();
		if (listening) {
			if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
				listening = false;
			} else if (keyCode > 0 && keyCode < 400) {
				add(keyCode);
			}
			return true;
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(keyCode, scanCode, modifiers));
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
