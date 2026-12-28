package dev.jenoxx.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Tastatur-Ansichten fuer Keystrokes: ganze Tastatur, Hotbar und wichtige Tasten oder eine selbst gebaute Anordnung.
 * Masse in Tasten-Breiten; Tasten ab MOUSE sind Maustasten.
 */
final class KeyBoard {
	/** code = GLFW-Taste oder MOUSE + Maustaste. */
	record Key(int code, float x, float y, float w, float h) {
		Key at(float nx, float ny, float nw) {
			return new Key(code, nx, ny, nw, h);
		}
	}

	static final int MOUSE = 1000;
	private static final List<Key> FULL = full();
	private static final long[] DOWN = new long[1100];
	private static List<Key> bound = List.of(), own = List.of();
	private static long boundAt;
	private static int boundLook = -1;
	private static String ownFrom;

	private KeyBoard() {}

	private static void row(List<Key> out, float x, float y, Object... k) {
		for (int i = 0; i < k.length; i += 2) {
			int code = (Integer) k[i];
			float w = ((Number) k[i + 1]).floatValue();
			if (code != 0) {
				out.add(new Key(code, x, y, w, 1));
			}
			x += w;
		}
	}

	private static List<Key> full() {
		List<Key> o = new ArrayList<>();
		row(o, 0, 0, GLFW.GLFW_KEY_ESCAPE, 1, 0, 1, GLFW.GLFW_KEY_F1, 1, GLFW.GLFW_KEY_F2, 1, GLFW.GLFW_KEY_F3, 1, GLFW.GLFW_KEY_F4, 1, 0, 0.5, GLFW.GLFW_KEY_F5, 1,
				GLFW.GLFW_KEY_F6, 1, GLFW.GLFW_KEY_F7, 1, GLFW.GLFW_KEY_F8, 1, 0, 0.5, GLFW.GLFW_KEY_F9, 1, GLFW.GLFW_KEY_F10, 1, GLFW.GLFW_KEY_F11, 1, GLFW.GLFW_KEY_F12, 1);
		row(o, 0, 1.2f, GLFW.GLFW_KEY_GRAVE_ACCENT, 1, GLFW.GLFW_KEY_1, 1, GLFW.GLFW_KEY_2, 1, GLFW.GLFW_KEY_3, 1, GLFW.GLFW_KEY_4, 1, GLFW.GLFW_KEY_5, 1, GLFW.GLFW_KEY_6, 1,
				GLFW.GLFW_KEY_7, 1, GLFW.GLFW_KEY_8, 1, GLFW.GLFW_KEY_9, 1, GLFW.GLFW_KEY_0, 1, GLFW.GLFW_KEY_MINUS, 1, GLFW.GLFW_KEY_EQUAL, 1, GLFW.GLFW_KEY_BACKSPACE, 2);
		row(o, 0, 2.2f, GLFW.GLFW_KEY_TAB, 1.5, GLFW.GLFW_KEY_Q, 1, GLFW.GLFW_KEY_W, 1, GLFW.GLFW_KEY_E, 1, GLFW.GLFW_KEY_R, 1, GLFW.GLFW_KEY_T, 1, GLFW.GLFW_KEY_Y, 1,
				GLFW.GLFW_KEY_U, 1, GLFW.GLFW_KEY_I, 1, GLFW.GLFW_KEY_O, 1, GLFW.GLFW_KEY_P, 1, GLFW.GLFW_KEY_LEFT_BRACKET, 1, GLFW.GLFW_KEY_RIGHT_BRACKET, 1, GLFW.GLFW_KEY_BACKSLASH, 1.5);
		row(o, 0, 3.2f, GLFW.GLFW_KEY_CAPS_LOCK, 1.75, GLFW.GLFW_KEY_A, 1, GLFW.GLFW_KEY_S, 1, GLFW.GLFW_KEY_D, 1, GLFW.GLFW_KEY_F, 1, GLFW.GLFW_KEY_G, 1, GLFW.GLFW_KEY_H, 1,
				GLFW.GLFW_KEY_J, 1, GLFW.GLFW_KEY_K, 1, GLFW.GLFW_KEY_L, 1, GLFW.GLFW_KEY_SEMICOLON, 1, GLFW.GLFW_KEY_APOSTROPHE, 1, GLFW.GLFW_KEY_ENTER, 2.25);
		row(o, 0, 4.2f, GLFW.GLFW_KEY_LEFT_SHIFT, 2.25, GLFW.GLFW_KEY_Z, 1, GLFW.GLFW_KEY_X, 1, GLFW.GLFW_KEY_C, 1, GLFW.GLFW_KEY_V, 1, GLFW.GLFW_KEY_B, 1, GLFW.GLFW_KEY_N, 1,
				GLFW.GLFW_KEY_M, 1, GLFW.GLFW_KEY_COMMA, 1, GLFW.GLFW_KEY_PERIOD, 1, GLFW.GLFW_KEY_SLASH, 1, GLFW.GLFW_KEY_RIGHT_SHIFT, 2.75);
		row(o, 0, 5.2f, GLFW.GLFW_KEY_LEFT_CONTROL, 1.5, GLFW.GLFW_KEY_LEFT_SUPER, 1.25, GLFW.GLFW_KEY_LEFT_ALT, 1.25, GLFW.GLFW_KEY_SPACE, 6.5, GLFW.GLFW_KEY_RIGHT_ALT, 1.5,
				GLFW.GLFW_KEY_MENU, 1.25, GLFW.GLFW_KEY_RIGHT_CONTROL, 1.75);
		row(o, 15.4f, 5.2f, GLFW.GLFW_KEY_LEFT, 1, GLFW.GLFW_KEY_DOWN, 1, GLFW.GLFW_KEY_RIGHT, 1);
		row(o, 16.4f, 4.2f, GLFW.GLFW_KEY_UP, 1);
		return o;
	}

	private static List<Key> mouse(float x, float y) {
		return List.of(new Key(MOUSE, x, y, 1.4f, 1.9f), new Key(MOUSE + 1, x + 1.6f, y, 1.4f, 1.9f));
	}

	/** Tasten der gewaehlten Ansicht (1 = ganze Tastatur, 2 = Hotbar und wichtige, 3 = eigene). */
	static List<Key> keys(Minecraft mc, int layout) {
		if (layout == 3) {
			return own();
		}
		if (layout == 1) {
			List<Key> out = new ArrayList<>(FULL);
			if (Settings.KS_MOUSE.bool()) {
				out.addAll(mouse(15.4f, 1.2f));
			}
			return out;
		}
		int look = (Settings.KS_MOUSE.bool() ? 1 : 0) + (Settings.KS_HOTBAR.bool() ? 2 : 0) + (Settings.KS_EXTRA.bool() ? 4 : 0);
		if (look != boundLook || System.currentTimeMillis() - boundAt > 1000) {
			boundAt = System.currentTimeMillis();
			boundLook = look;
			bound = important(mc.options, Settings.KS_HOTBAR.bool(), Settings.KS_EXTRA.bool(), Settings.KS_MOUSE.bool());
		}
		return bound;
	}

	/** Die eigenen Tasten dort, wo sie auf der echten Tastatur liegen; Luecken dazwischen sind gefuellt, damit die Reihen stimmen. */
	private static List<Key> important(net.minecraft.client.Options o, boolean hotbar, boolean extra, boolean mouse) {
		java.util.Set<Integer> want = new java.util.LinkedHashSet<>();
		if (hotbar) {
			for (KeyMapping k : o.keyHotbarSlots) {
				want.add(code(k));
			}
		}
		if (extra) {
			for (KeyMapping k : new KeyMapping[]{o.keyDrop, o.keyInventory, o.keySwapOffhand, o.keyPlayerList}) {
				want.add(code(k));
			}
		}
		for (KeyMapping k : new KeyMapping[]{o.keyUp, o.keyLeft, o.keyDown, o.keyRight, o.keySprint, o.keyShift, o.keyJump}) {
			want.add(code(k));
		}
		List<Key> out = new ArrayList<>();
		float block = 0, right = 0; // rechter Rand der Buchstaben, rechter Rand von allem
		for (float y = 0; y < 6; y += y == 0 ? 1.2f : 1) {
			float from = 99, to = -1;
			for (Key k : FULL) {
				if (Math.abs(k.y - y) < 0.1f && k.x < 15 && want.contains(k.code)) {
					from = Math.min(from, k.x);
					to = Math.max(to, k.x);
				}
			}
			if (to < 0) {
				continue;
			}
			if (y > 2) {
				from = 0; // Buchstaben-Reihen beginnen links am Rand, wie auf der Tastatur
			}
			for (Key k : FULL) {
				if (Math.abs(k.y - y) < 0.1f && k.x >= from - 0.01f && k.x <= to + 0.01f) {
					out.add(k);
					right = Math.max(right, k.x + k.w);
					if (y > 2 && k.code != GLFW.GLFW_KEY_SPACE) {
						block = Math.max(block, k.x + k.w);
					}
				}
			}
		}
		for (Key k : FULL) { // Pfeiltasten: unten rechts daneben
			if (k.x > 15 && want.contains(k.code)) {
				out.add(k.at(k.x - 15.4f + right + 0.4f, k.y, k.w));
			}
		}
		if (mouse) {
			// Maustasten in die freie Flaeche ueber der Leertaste, sonst rechts daneben
			boolean inside = right - block > 3.4f;
			float x = block + 0.4f, w = inside ? (right - x) / 2 : 1.6f;
			add(out, o.keyAttack, x, 2.2f, w, 2);
			add(out, o.keyUse, x + w, 2.2f, w, 2);
			int side = 0;
			for (int code : want) { // Seitentasten, wenn etwas darauf liegt
				if (code >= MOUSE + 2 && side < 2) {
					out.add(new Key(code, x + w * side++, 4.2f, w, 1));
				}
			}
		}
		return out;
	}

	private static int code(KeyMapping k) {
		var key = com.mojang.blaze3d.platform.InputConstants.getKey(k.saveString());
		int code = key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE ? MOUSE + key.getValue() : key.getValue();
		return code > 0 && code < DOWN.length ? code : -1;
	}

	/** Eine Taste mit der Belegung aus den Minecraft-Einstellungen; nicht belegte fehlen. */
	private static void add(List<Key> out, KeyMapping k, float x, float y, float w, float h) {
		int code = code(k);
		if (code > 0) {
			out.add(new Key(code, x, y, w, h));
		}
	}

	static boolean down(Minecraft mc, int code) {
		return ClientModule.isDown(mc.getWindow().handle(), input(code));
	}

	static com.mojang.blaze3d.platform.InputConstants.Key input(int code) {
		return code >= MOUSE ? com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(code - MOUSE) : ClientModule.keyboard(code);
	}

	// ---- eigene Anordnung ----

	static final String START = "87,1,0,1,1;65,0,1,1,1;83,1,1,1,1;68,2,1,1,1;32,0,2,3,0.7;1000,0,2.7,1.5,1.2;1001,1.5,2.7,1.5,1.2";

	static List<Key> own() {
		String s = Settings.KS_OWN.getText();
		if (!s.equals(ownFrom)) {
			ownFrom = s;
			own = parse(s);
		}
		return own;
	}

	static List<Key> parse(String s) {
		List<Key> out = new ArrayList<>();
		for (String p : s.split(";")) {
			String[] q = p.split(",");
			try {
				int code = Integer.parseInt(q[0]);
				if (code > 0 && code < DOWN.length) {
					out.add(new Key(code, Float.parseFloat(q[1]), Float.parseFloat(q[2]), clamp(Float.parseFloat(q[3])), clamp(Float.parseFloat(q[4]))));
				}
			} catch (RuntimeException e) {
				// kaputter Eintrag: weglassen
			}
		}
		return out;
	}

	private static float clamp(float v) {
		return Math.max(0.5f, Math.min(8, v));
	}

	static String write(List<Key> keys) {
		StringBuilder b = new StringBuilder();
		for (Key k : keys) {
			b.append(b.isEmpty() ? "" : ";").append(k.code).append(',').append(num(k.x)).append(',').append(num(k.y)).append(',').append(num(k.w)).append(',').append(num(k.h));
		}
		return b.toString();
	}

	private static String num(float v) {
		return String.format(Locale.ROOT, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
	}

	/** Aufdruck wie auf der echten Tastatur (z. B. Z und Y auf deutschen Tastaturen richtig herum). */
	static String label(int code) {
		String s = switch (code) {
			case MOUSE -> "LMB";
			case MOUSE + 1 -> "RMB";
			case MOUSE + 2 -> "MMB";
			case GLFW.GLFW_KEY_SPACE -> "SPACE";
			case GLFW.GLFW_KEY_ESCAPE -> "ESC";
			case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> "SHIFT";
			case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> "CTRL";
			case GLFW.GLFW_KEY_LEFT_ALT -> "ALT";
			case GLFW.GLFW_KEY_RIGHT_ALT -> "ALT";
			case GLFW.GLFW_KEY_LEFT_SUPER -> "WIN";
			case GLFW.GLFW_KEY_MENU -> "\u2261";
			case GLFW.GLFW_KEY_TAB -> "TAB";
			case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
			case GLFW.GLFW_KEY_ENTER -> "ENTER";
			case GLFW.GLFW_KEY_BACKSPACE -> "\u2190";
			case GLFW.GLFW_KEY_LEFT -> "\u25C0";
			case GLFW.GLFW_KEY_RIGHT -> "\u25B6";
			case GLFW.GLFW_KEY_UP -> "\u25B2";
			case GLFW.GLFW_KEY_DOWN -> "\u25BC";
			default -> null;
		};
		return s != null ? s : code >= MOUSE ? "M" + (code - MOUSE + 1) : big(input(code).getDisplayName().getString());
	}

	private static String big(String s) {
		return s.equals("\u00DF") ? s : s.toUpperCase(Locale.ROOT); // aus dem ss-Zeichen wuerde sonst "SS"
	}

	/** Beschriftungen einmal nachschlagen, nicht in jedem Bild. */
	private static final String[] LABELS = new String[1100];

	private static String known(int code) {
		if (LABELS[code] == null) {
			LABELS[code] = label(code);
		}
		return LABELS[code];
	}

	static void render(GuiGraphicsExtractor g, Minecraft mc, int layout) {
		List<Key> keys = keys(mc, layout);
		if (keys.isEmpty()) {
			return;
		}
		float minX = 99, minY = 99, maxX = -99, maxY = -99;
		for (Key k : keys) {
			minX = Math.min(minX, k.x);
			minY = Math.min(minY, k.y);
			maxX = Math.max(maxX, k.x + k.w);
			maxY = Math.max(maxY, k.y + k.h);
		}
		// die ganze Tastatur ist breit: dort sind die Tasten kleiner
		float unit = Settings.KS_SIZE.get() * (layout == 3 ? 1f : 0.68f) + Settings.KS_GAP.get();
		int gap = Settings.KS_GAP.get();
		HudSettings hud = Settings.KS_HUD;
		HudRenderer.begin(g, hud, Math.round((maxX - minX) * unit) - gap, Math.round((maxY - minY) * unit) - gap);
		boolean playing = mc.gui.screen() == null; // beim Tippen im Chat nichts zeigen
		int demo = Preview.hud == null ? -1 : keys.get((int) (System.currentTimeMillis() / 350 % keys.size())).code; // Vorschau: Tasten der Reihe nach
		for (Key k : keys) {
			int x = Math.round((k.x - minX) * unit), y = Math.round((k.y - minY) * unit);
			int w = Math.round((k.x + k.w - minX) * unit) - gap - x, h = Math.round((k.y + k.h - minY) * unit) - gap - y;
			boolean down = k.code == demo || playing && down(mc, k.code);
			String cps = Settings.KS_CPS.bool() && k.code <= MOUSE + 1 && k.code >= MOUSE && h > 17 ? String.valueOf(k.code == MOUSE ? Clicks.left() : Clicks.right()) : null;
			key(g, mc.font, hud, k.code, x, y, w, h, known(k.code), down, cps);
		}
		HudRenderer.end(g);
	}

	private static void key(GuiGraphicsExtractor g, Font font, HudSettings hud, int code, int x, int y, int w, int h, String label, boolean down, String sub) {
		long now = System.currentTimeMillis();
		if (down) {
			DOWN[code] = now;
		}
		int fade = Settings.KS_FADE.get();
		Keystrokes.box(g, font, hud, x, y, w, h, label, down ? 1f : fade == 0 ? 0f : Math.max(0f, 1f - (now - DOWN[code]) / (float) fade), sub);
	}
}
