package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * Calculator: Taschenrechner. Rechnet + - * / % ^ und Klammern. Den gleichen Rechner gibt es als Fenster
 * (CalculatorScreen) und als HUD, das man bei offenem Chat anklicken kann.
 */
public final class Calculator {
	/** Tasten des HUDs (5 Zeilen x 4 Spalten). */
	static final String[][] KEYS = {
			{"C", "(", ")", "/"},
			{"7", "8", "9", "*"},
			{"4", "5", "6", "-"},
			{"1", "2", "3", "+"},
			{"0", ".", "<", "="}};

	/** Aktuelle Eingabe und letztes Ergebnis (geteilt zwischen Fenster und HUD). */
	static String expr = "";
	static String last = "";

	private Calculator() {}

	// ---------- Rechnen ----------

	/** Ergebnis als Text, "" bei leerer Eingabe, "Error" bei Fehler. */
	public static String evaluate(String s) {
		String in = s.replace('x', '*').replace('X', '*').replace('×', '*').replace('÷', '/')
				.replace('−', '-').replace(',', '.').replace(" ", "");
		if (in.isEmpty()) {
			return "";
		}
		try {
			Parser p = new Parser(in);
			double v = p.sum();
			if (p.pos != in.length()) {
				return "Error";
			}
			return format(v);
		} catch (RuntimeException e) {
			return "Error";
		}
	}

	static String format(double v) {
		if (Double.isNaN(v) || Double.isInfinite(v)) {
			return "Error";
		}
		if (v == Math.rint(v) && Math.abs(v) < 1e15) {
			return String.valueOf((long) v);
		}
		String t = new BigDecimal(v).round(new MathContext(12)).stripTrailingZeros().toPlainString();
		return t.length() > 18 ? String.format(java.util.Locale.ROOT, "%.6e", v) : t;
	}

	private static final class Parser {
		final String s;
		int pos;

		Parser(String s) {
			this.s = s;
		}

		boolean eat(char c) {
			if (pos < s.length() && s.charAt(pos) == c) {
				pos++;
				return true;
			}
			return false;
		}

		double sum() {
			double v = product();
			while (true) {
				if (eat('+')) {
					v += product();
				} else if (eat('-')) {
					v -= product();
				} else {
					return v;
				}
			}
		}

		double product() {
			double v = power();
			while (true) {
				if (eat('*')) {
					v *= power();
				} else if (eat('/')) {
					v /= power();
				} else if (eat('%')) {
					// 50% -> 0.5, 7%3 -> Rest
					if (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '(' || s.charAt(pos) == '.')) {
						v %= power();
					} else {
						v /= 100;
					}
				} else if (pos < s.length() && s.charAt(pos) == '(') {
					v *= power(); // 2(3+4)
				} else {
					return v;
				}
			}
		}

		double power() {
			double b = unary();
			if (eat('^')) {
				return Math.pow(b, power());
			}
			return b;
		}

		double unary() {
			if (eat('-')) {
				return -unary();
			}
			if (eat('+')) {
				return unary();
			}
			return atom();
		}

		double atom() {
			if (eat('(')) {
				double v = sum();
				eat(')'); // fehlende Klammer am Ende ist ok
				return v;
			}
			if (s.startsWith("sqrt", pos)) {
				pos += 4;
				return Math.sqrt(atom());
			}
			if (s.startsWith("pi", pos)) {
				pos += 2;
				return Math.PI;
			}
			if (s.startsWith("ans", pos)) {
				pos += 3;
				String l = last.isEmpty() || last.equals("Error") ? "0" : last;
				return Double.parseDouble(l);
			}
			int start = pos;
			while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) {
				pos++;
			}
			if (start == pos) {
				throw new IllegalArgumentException("number expected");
			}
			return Double.parseDouble(s.substring(start, pos));
		}
	}

	/** Eine Taste (vom HUD oder Fenster). */
	static void press(String key) {
		switch (key) {
			case "C" -> {
				expr = "";
				last = "";
			}
			case "<" -> {
				if (!expr.isEmpty()) {
					expr = expr.substring(0, expr.length() - 1);
				}
			}
			case "=" -> {
				String r = evaluate(expr);
				if (!r.isEmpty()) {
					last = r;
					expr = r.equals("Error") ? "" : r;
				}
			}
			default -> {
				if (expr.length() < 64) {
					expr += key;
				}
			}
		}
	}

	// ---------- HUD ----------

	private static final int PAD = 4, BW = 19, BH = 14, GAP = 2, DISP = 22;
	static final int HUD_W = PAD * 2 + BW * 4 + GAP * 3;
	static final int HUD_H = PAD + DISP + PAD + BH * 5 + GAP * 4 + PAD;

	/** Taste an einer Stelle im HUD (lokale Koordinaten) oder null. */
	private static String keyAt(double lx, double ly) {
		for (int r = 0; r < KEYS.length; r++) {
			for (int c = 0; c < 4; c++) {
				int x = PAD + c * (BW + GAP), y = PAD + DISP + PAD + r * (BH + GAP);
				if (lx >= x && lx < x + BW && ly >= y && ly < y + BH) {
					return KEYS[r][c];
				}
			}
		}
		return null;
	}

	public static void renderHud(GuiGraphicsExtractor g, Minecraft mc) {
		HudSettings h = Settings.CALC_HUD;
		// Maus nur bei offenem Chat (dann kann man klicken)
		double mx = -1, my = -1;
		if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen) {
			mx = mc.mouseHandler.xpos() * g.guiWidth() / mc.getWindow().getScreenWidth();
			my = mc.mouseHandler.ypos() * g.guiHeight() / mc.getWindow().getScreenHeight();
		}
		HudRenderer.begin(g, h, HUD_W, HUD_H);
		HudRenderer.background(g, h, HUD_W, HUD_H);
		String hover = mx < 0 ? null : keyAt((mx - h.bx) / h.bs, (my - h.by) / h.bs);
		var font = mc.font;
		Ui.fill(g, PAD, PAD, HUD_W - PAD * 2, DISP, 3, 0x66000000);
		String preview = evaluate(expr);
		String small = !expr.isEmpty() && !preview.isEmpty() && !preview.equals(expr) && !preview.equals("Error") ? "= " + preview : last.isEmpty() ? "" : "ans " + last;
		Ui.right(g, font, Ui.fit(font, small, HUD_W - PAD * 2 - 4), HUD_W - PAD - 2, PAD + 2, 0xFF8FA0BC);
		String shown = expr.isEmpty() ? "0" : expr;
		while (shown.length() > 1 && Ui.width(font, shown) > HUD_W - PAD * 2 - 4) {
			shown = shown.substring(1); // Anfang abschneiden, Ende bleibt sichtbar
		}
		Ui.right(g, font, shown, HUD_W - PAD - 2, PAD + 12, 0xFFFFFFFF);
		for (int r = 0; r < KEYS.length; r++) {
			for (int c = 0; c < 4; c++) {
				String k = KEYS[r][c];
				int x = PAD + c * (BW + GAP), y = PAD + DISP + PAD + r * (BH + GAP);
				boolean op = c == 3 || r == 0;
				int fill = k.equals("=") ? 0xFF3D7BFF : k.equals("C") ? 0xCCB04050 : op ? 0x664C6A9A : 0x55FFFFFF;
				if (k.equals(hover)) {
					fill = k.equals("=") ? 0xFF5A90FF : 0x99FFFFFF;
				}
				Ui.fill(g, x, y, BW, BH, 3, fill);
				Ui.center(g, font, k, x + BW / 2, y + 3, 0xFFFFFFFF);
			}
		}
		HudRenderer.end(g);
	}

	/** Klick bei offenem Chat. true = verbraucht. */
	public static boolean handleClick(double mx, double my, int button) {
		HudSettings h = Settings.CALC_HUD;
		if (!Settings.CALCULATOR.enabled || !Settings.CALC_SHOW_HUD.bool() || !HudRenderer.wasDrawn(h)
				|| mx < h.bx || mx >= h.bx + h.bw || my < h.by || my >= h.by + h.bh) {
			return false;
		}
		if (button == 0) {
			String k = keyAt((mx - h.bx) / h.bs, (my - h.by) / h.bs);
			if (k != null) {
				press(k);
				Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
						net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
			}
		}
		return true;
	}
}
