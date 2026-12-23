package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Taschenrechner als Fenster: tippen oder Tasten klicken, Enter rechnet. */
public class CalculatorScreen extends Screen {
	private static final List<String> HISTORY = new ArrayList<>();
	private static final String[][] KEYS = {
			{"C", "(", ")", "%", "/"},
			{"7", "8", "9", "^", "*"},
			{"4", "5", "6", "sqrt", "-"},
			{"1", "2", "3", "ans", "+"},
			{"0", ".", "<", "pi", "="}};

	private final Screen parent;
	private FlatEditBox box;
	private int px, py, pw, ph;

	public CalculatorScreen(Screen parent) {
		super(Component.literal("Calculator"));
		this.parent = parent;
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new CalculatorScreen(mc.gui.screen()));
	}

	@Override
	protected void init() {
		pw = Math.min(width - 20, 340);
		ph = Math.min(height - 12, 232);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		int padW = 5 * 34 + 4 * 4; // Tastenfeld links
		box = new FlatEditBox(font, px + 14, py + 40, padW, 20, Component.literal("Calculation"));
		box.setMaxLength(64);
		box.setValue(Calculator.expr);
		box.setResponder(v -> Calculator.expr = v);
		addRenderableWidget(box);
		setInitialFocus(box);
		int bh = Math.max(16, Math.min(22, (ph - 70 - 16) / 5 - 4));
		for (int r = 0; r < KEYS.length; r++) {
			for (int c = 0; c < 5; c++) {
				String k = KEYS[r][c];
				int kind = k.equals("=") ? 1 : k.equals("C") ? 3 : 0;
				addRenderableWidget(new GlassButton(px + 14 + c * 38, py + 66 + r * (bh + 4), 34, bh, k, kind, b -> key(k)));
			}
		}
		addRenderableWidget(new GlassButton(px + pw - 14 - 70, py + ph - 28, 70, 20, "Done", 1, b -> onClose()));
	}

	private void key(String k) {
		if (k.equals("=")) {
			calc();
			return;
		}
		Calculator.press(k.equals("sqrt") ? "sqrt(" : k);
		box.setValue(Calculator.expr);
		setFocused(box);
	}

	private void calc() {
		String in = Calculator.expr;
		String r = Calculator.evaluate(in);
		if (r.isEmpty()) {
			return;
		}
		HISTORY.add(0, in + " = " + r);
		while (HISTORY.size() > 30) {
			HISTORY.remove(HISTORY.size() - 1);
		}
		Calculator.press("=");
		box.setValue(Calculator.expr);
		setFocused(box);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key();
		if (key == 257 || key == 335) { // Enter
			calc();
			return true;
		}
		return super.keyPressed(jxKey);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.dim(g, width, height);
		Theme.panel(g, px, py, pw, ph);
		Txt.drawString(g, font, "CALCULATOR", px + 16, py + 14, Theme.TEXT, false);
		String preview = Calculator.evaluate(Calculator.expr);
		Txt.drawString(g, font, preview.isEmpty() ? "Type or click - Enter calculates" : "= " + preview,
				px + 16, py + 27, preview.equals("Error") ? 0xFFFF7070 : Theme.TEXT_MUTE, false);
		int hx = px + 14 + 5 * 38 + 6;
		int hw = px + pw - 14 - hx;
		if (hw > 60) {
			Txt.drawString(g, font, "HISTORY", hx, py + 44, Theme.ACCENT, false);
			int y = py + 58;
			for (String h : HISTORY) {
				if (y > py + ph - 40) {
					break;
				}
				Txt.drawString(g, font, Ui.fit(font, h, hw), hx, y, Theme.TEXT, false);
				y += 12;
			}
		}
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
