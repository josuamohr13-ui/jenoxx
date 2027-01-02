package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Zeichnet die Felder der neueren Mini Games: Schiffe, Reversi, Dame, Muehle, Kaesekaestchen und Fuenf in einer Reihe. */
final class GameBoards {
	private static final int SEA = 0xFF0F3F73, SEA2 = 0xFF124A85, WOOD = 0xFFB98552, WOOD2 = 0xFFA87344, LINE = 0xFF5B3A1E;
	/** Muehle: Lage der 24 Punkte auf einem Gitter von 7 x 7. */
	private static final int[][] SPOTS = {{0, 0}, {3, 0}, {6, 0}, {1, 1}, {3, 1}, {5, 1}, {2, 2}, {3, 2}, {4, 2}, {0, 3}, {1, 3}, {2, 3}, {4, 3}, {5, 3}, {6, 3}, {2, 4}, {3, 4}, {4, 4}, {1, 5}, {3, 5}, {5, 5}, {0, 6},
			{3, 6}, {6, 6}};
	private final GameScreen on;
	private int picked = -1, ship = -1, grab;
	private String fleet = GameRules2.randomFleet();
	private boolean turned;

	GameBoards(GameScreen on) {
		this.on = on;
	}

	private static float since(float ms) {
		return Math.min(1, (System.currentTimeMillis() - Games.changed) / ms);
	}

	private static float ease(float k) {
		return 1 - (1 - k) * (1 - k) * (1 - k);
	}

	static void disc(GuiGraphicsExtractor g, int cx, int cy, int size, int color) {
		int r = size / 2;
		Ui.fill(g, cx - r, cy - r + 1, r * 2, r * 2, r, 0x50000000);
		Ui.fill(g, cx - r, cy - r, r * 2, r * 2, r, color);
		if (size > 9) {
			int in = Math.max(2, size / 6);
			Ui.ring(g, cx - r + in, cy - r + in, (r - in) * 2, (r - in) * 2, r - in, 0x55FFFFFF);
		}
	}

	void draw(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int w, int h, int mx, int my) {
		if (!Games.myTurn()) {
			picked = -1;
		}
		switch (s.kind) {
			case "ships" -> ships(g, s, x, y, w, h, mx, my);
			case "reversi" -> reversi(g, s, x, y, h / 8 * 8, mx, my);
			case "checkers" -> checkers(g, s, x, y, h / 8 * 8, mx, my);
			case "mill" -> mill(g, s, x, y, h, mx, my);
			case "dots" -> dots(g, s, x, y, h, mx, my);
			default -> five(g, s, x, y, h / 13 * 13, mx, my);
		}
	}

	// ---------- Schiffe versenken ----------

	static void sea(GuiGraphicsExtractor g, int x, int y, int c) {
		Ui.fill(g, x - 3, y - 3, c * 10 + 6, c * 10 + 6, 7, 0xFF0A2C52);
		double t = System.currentTimeMillis() / 900.0;
		for (int i = 0; i < 100; i++) {
			int cx = x + i % 10 * c, cy = y + i / 10 * c, a = (int) (13 + 13 * Math.sin(i % 10 * 0.9 + i / 10 * 0.6 + t));
			g.fill(cx, cy, cx + c, cy + c, (i % 10 + i / 10) % 2 == 0 ? SEA : SEA2);
			g.fill(cx, cy, cx + c, cy + c, a << 24 | 0xFFFFFF);
		}
	}

	/** Ein Schiff von oben: Rumpf mit Bug, Deck, Turm und Geschuetzen. */
	static void hull(GuiGraphicsExtractor g, int x, int y, int c, int len, boolean h, int tint) {
		int in = Math.max(1, c / 9), a = tint & 0xFF000000, lw = len * c - in * 2, th = c - in * 2, r = th / 2;
		boolean bad = (tint & 0xFFFFFF) != 0xFFFFFF;
		int dark = bad ? tint : a | 0x4A5468, deck = bad ? Look.alpha(tint, 0x90) : a | 0x8C98AE, top = bad ? Look.alpha(tint, 0xC0) : a | 0xC3CCDB;
		Ui.fill(g, x + in, y + in, h ? lw : th, h ? th : lw, r, dark);
		if (c < 9) {
			return;
		}
		int d = Math.max(1, c / 10);
		Ui.fill(g, x + in + d, y + in + d, (h ? lw : th) - d * 2, (h ? th : lw) - d * 2, r - d, deck);
		int mid = len * c / 2, t = Math.max(4, c / 2);
		Ui.fill(g, h ? x + mid - t / 2 - 1 : x + c / 2 - t / 2, h ? y + c / 2 - t / 2 : y + mid - t / 2 - 1, h ? t + 2 : t, h ? t : t + 2, 2, top);
		for (int i = 0; i < len; i++) {
			int q = i * c + c / 2;
			if (Math.abs(q - mid) < c * 2 / 3) {
				continue;
			}
			int k = Math.max(3, c / 3), cx = h ? x + q : x + c / 2, cy = h ? y + c / 2 : y + q, dir = q < mid ? -1 : 1;
			Ui.fill(g, cx - k / 2, cy - k / 2, k, k, k / 2, dark);
			int b = Math.max(1, k / 4);
			g.fill(h ? dir < 0 ? cx - k : cx : cx - b, h ? cy - b : dir < 0 ? cy - k : cy, h ? dir < 0 ? cx : cx + k : cx + b, h ? cy + b : dir < 0 ? cy : cy + k, dark);
		}
	}

	private static void hulls(GuiGraphicsExtractor g, String b, int x, int y, int c, int tint) {
		for (int n = 0; n < 5; n++) {
			int i = b.indexOf('0' + n);
			if (i >= 0) {
				hull(g, x + i % 10 * c, y + i / 10 * c, c, GameRules2.FLEET[n], i % 10 < 9 && b.charAt(i + 1) == '0' + n, tint);
			}
		}
	}

	private static void hitMark(GuiGraphicsExtractor g, int cx, int cy, int c, int seed, float k) {
		double t = System.currentTimeMillis() / 130.0 + seed * 1.7;
		int a = Math.round(c * (0.62f + 0.07f * (float) Math.sin(t)) * k), b = Math.round(c * (0.42f + 0.07f * (float) Math.sin(t * 1.3 + 1)) * k), d = Math.round(c * 0.2f * k);
		Ui.fill(g, cx - a / 2, cy - a / 2, a, a, a / 2, 0xFFE0352B);
		Ui.fill(g, cx - b / 2, cy - b / 2, b, b, b / 2, 0xFFFF9A2E);
		Ui.fill(g, cx - d / 2, cy - d / 2, d, d, d / 2, 0xFFFFF0B0);
	}

	/** Schuesse auf einem Feld; der letzte faellt erst vom Himmel. */
	private static void shots(GuiGraphicsExtractor g, GameRules.State s, String b, int x, int y, int c, int by) {
		int last = s.last.size() == 2 && s.last.get(1) == by ? s.last.get(0) : -1;
		float fall = since(260), boom = Math.max(0, Math.min(1, (System.currentTimeMillis() - Games.changed - 260) / 380f));
		for (int i = 0; i < 100; i++) {
			char p = b.charAt(i);
			if (p == '.' || i == last && fall < 1) {
				continue;
			}
			int cx = x + i % 10 * c + c / 2, cy = y + i / 10 * c + c / 2;
			if (p == 'o') {
				int r = Math.max(2, c / 5);
				Ui.fill(g, cx - r / 2, cy - r / 2, r, r, r / 2, 0xA0FFFFFF);
				if (c > 12) {
					Ui.ring(g, cx - r, cy - r, r * 2, r * 2, r, 0x40FFFFFF);
				}
			} else {
				hitMark(g, cx, cy, c, i, 1);
			}
		}
		if (last < 0) {
			return;
		}
		int cx = x + last % 10 * c + c / 2, cy = y + last / 10 * c + c / 2;
		if (fall < 1) {
			int r = Math.round(c * (1.5f - 1.1f * fall) / 2);
			Ui.fill(g, cx - r, cy - r, r * 2, r * 2, r, 0xFF20242E);
		} else if (boom < 1) {
			int r = Math.round(c * (0.4f + 1.1f * ease(boom)));
			Ui.ring(g, cx - r, cy - r, r * 2, r * 2, r, Look.alpha(b.charAt(last) == 'o' ? 0xFFBFE4FF : 0xFFFFB04A, Math.round(220 * (1 - boom))));
		}
	}

	private void ships(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int w, int h, int mx, int my) {
		int c = Math.min(h - 4, w - 116) / 10, small = 10, rx = x + c * 10 + 16;
		x += 3;
		y += 3;
		sea(g, x, y, c);
		if (s.turn == 2 && s.win == -1) {
			place(g, s, x, y, c, rx, mx, my);
			return;
		}
		String mine = s.board.substring(0, 100), got = s.board.substring(100, 200), shot = s.board.substring(200, 300), all = s.board.substring(300);
		if (s.win != -1) {
			hulls(g, all, x, y, c, 0xB0FFFFFF);
		}
		hulls(g, shot, x, y, c, 0xFFFFFFFF);
		shots(g, s, shot, x, y, c, Games.me);
		if (Games.myTurn() && Ui.in(mx, my, x, y, c * 10, c * 10)) {
			int i = (my - y) / c * 10 + (mx - x) / c;
			if (shot.charAt(i) == '.') {
				int cx = x + i % 10 * c, cy = y + i / 10 * c;
				g.fill(x, cy, x + c * 10, cy + c, 0x18FFFFFF);
				g.fill(cx, y, cx + c, y + c * 10, 0x18FFFFFF);
				Ui.ring(g, cx + 2, cy + 2, c - 4, c - 4, c / 2 - 2, 0xFFFFFFFF);
				on.hit(cx, cy, c, c, () -> Games.move(String.valueOf(i)));
			}
		}
		Ui.text(g, on.font(), "Your fleet", Ui.BOLD, rx, y - 1, Ui.TEXT);
		sea(g, rx + 3, y + 15, small);
		hulls(g, mine, rx + 3, y + 15, small, 0xFFFFFFFF);
		shots(g, s, got, rx + 3, y + 15, small, 1 - Games.me);
		Ui.text(g, on.font(), "Left to sink", Ui.BOLD, rx, y + 127, Ui.TEXT);
		int ly = y + 141;
		for (int n = 0; n < 5; n++) {
			boolean down = shot.indexOf('0' + n) >= 0;
			hull(g, rx + n % 2 * 56, ly + n / 2 * 15, 10, GameRules2.FLEET[n], true, down ? 0x60FF5A5F : 0xFFFFFFFF);
		}
	}

	private String[] parts() {
		return fleet.split(",");
	}

	private String without(int n) {
		String b = ".".repeat(100);
		String[] p = parts();
		for (int i = 0; i < 5; i++) {
			if (i != n) {
				b = GameRules2.place(b, i, Integer.parseInt(p[i].substring(0, p[i].length() - 1)), p[i].endsWith("h"));
			}
		}
		return b;
	}

	private void set(int n, int at, boolean h) {
		String[] p = parts();
		p[n] = at + (h ? "h" : "v");
		fleet = String.join(",", p);
	}

	/** Schiffe aufstellen: anklicken, hinlegen, mit Rechtsklick oder R drehen. */
	private void place(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int c, int rx, int mx, int my) {
		boolean ready = !s.pick[Games.me].isEmpty();
		if (ready) {
			hulls(g, s.board.substring(0, 100).contains("0") ? s.board.substring(0, 100) : GameRules2.fleet(fleet), x, y, c, 0xFFFFFFFF);
			on.small(g, "Ready! Waiting for", rx, y + 2, Ui.DIM, 104);
			on.small(g, Games.names[1 - Games.me] + " ...", rx, y + 13, Ui.DIM, 104);
			return;
		}
		String rest = without(ship);
		hulls(g, rest, x, y, c, 0xFFFFFFFF);
		boolean in = Ui.in(mx, my, x, y, c * 10, c * 10);
		if (ship >= 0) {
			long win = on.window();
			boolean down = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_R) == GLFW.GLFW_PRESS || GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
			String p = parts()[ship];
			boolean h = p.endsWith("h");
			if (down && !turned) {
				set(ship, Integer.parseInt(p.substring(0, p.length() - 1)), !h);
				h = !h;
			}
			turned = down;
			int len = GameRules2.FLEET[ship], tx = Math.max(0, Math.min(h ? 10 - len : 9, (mx - x) / c - (h ? grab : 0))), ty = Math.max(0, Math.min(h ? 9 : 10 - len, (my - y) / c - (h ? 0 : grab))), at = ty * 10 + tx;
			boolean ok = GameRules2.fits(rest, ship, at, h), way = h;
			if (in) {
				hull(g, x + tx * c, y + ty * c, c, len, h, ok ? 0xE0FFFFFF : 0xD0FF4A4A);
				on.hit(x, y, c * 10, c * 10, () -> {
					if (ok) {
						set(ship, at, way);
						ship = -1;
						Games.sound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.3f);
					}
				});
			}
		} else if (in) {
			int i = (my - y) / c * 10 + (mx - x) / c;
			char n = rest.charAt(i);
			if (n != '.') {
				int from = rest.indexOf(n);
				boolean h = parts()[n - '0'].endsWith("h");
				Ui.ring(g, x + from % 10 * c, y + from / 10 * c, h ? GameRules2.FLEET[n - '0'] * c : c, h ? c : GameRules2.FLEET[n - '0'] * c, c / 2, 0xFFFFFFFF);
				on.hit(x + i % 10 * c, y + i / 10 * c, c, c, () -> {
					ship = n - '0';
					grab = h ? i % 10 - from % 10 : i / 10 - from / 10;
				});
			}
		}
		Ui.text(g, on.font(), "Place your fleet", Ui.BOLD, rx, y - 1, Ui.TEXT);
		String[] text = {"Click a ship to", "pick it up.", "Right click or R", "turns it.", "Ships must not", "touch each other."};
		for (int i = 0; i < text.length; i++) {
			on.small(g, text[i], rx, y + 15 + i * 11 + i / 2 * 4, Ui.DIM, 106);
		}
		chip(g, rx, y + 100, 102, "Shuffle", false, mx, my, () -> {
			fleet = GameRules2.randomFleet();
			ship = -1;
		});
		if (ship < 0) {
			chip(g, rx, y + 126, 102, "Ready", true, mx, my, () -> Games.move(fleet));
		}
	}

	private void chip(GuiGraphicsExtractor g, int x, int y, int w, String text, boolean main, int mx, int my, Runnable go) {
		boolean h = Ui.in(mx, my, x, y, w, 20);
		Ui.box(g, x, y, w, 20, 10, main ? Ui.BLUE : h ? Ui.TILE_HOVER : Ui.TILE, h ? Look.alpha(Ui.TEXT, 0x90) : Ui.LINE);
		Ui.center(g, on.font(), text, x + w / 2, y + 6, main ? Ui.ON_ACCENT : Ui.TEXT);
		on.hit(x, y, w, 20, go);
	}

	// ---------- Reversi ----------

	private void reversi(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int size, int mx, int my) {
		int c = size / 8;
		Ui.fill(g, x - 4, y - 4, size + 8, size + 8, 9, 0xFF0C4A33);
		for (int i = 0; i < 64; i++) {
			int cx = x + i % 8 * c, cy = y + i / 8 * c, mid = c / 2;
			g.fill(cx, cy, cx + c, cy + c, (i % 8 + i / 8) % 2 == 0 ? 0xFF1B8157 : 0xFF19784F);
			char p = s.board.charAt(i);
			if (p != '.') {
				int turn = s.last.indexOf(i);
				float k = turn <= 0 ? 1 : Math.max(0, Math.min(1, (System.currentTimeMillis() - Games.changed - 60 * Math.min(turn, 6)) / 260f));
				int d = c - 5, wide = Math.max(2, Math.round(d * Math.abs(2 * k - 1))), who = k < 0.5f ? '1' - p : p - '0';
				if (k >= 1) {
					disc(g, cx + mid, cy + mid, turn == 0 ? GameScreen.pop(s, i, d) : d, GameScreen.COLOR[who]);
				} else {
					Ui.fill(g, cx + mid - wide / 2, cy + mid - d / 2, wide, d, wide / 2, GameScreen.COLOR[who]);
				}
				if (turn == 0) {
					Ui.fill(g, cx + mid - 2, cy + mid - 2, 4, 4, 2, 0xFFFFFFFF);
				}
			} else if (Games.myTurn() && !GameRules2.flips(s.board, Games.me, i).isEmpty()) {
				boolean h = Ui.in(mx, my, cx, cy, c, c);
				int d = h ? c - 6 : c / 3, n = i;
				Ui.fill(g, cx + mid - d / 2, cy + mid - d / 2, d, d, d / 2, Look.alpha(GameScreen.COLOR[Games.me], h ? 0xA0 : 0x60));
				on.hit(cx, cy, c, c, () -> Games.move(String.valueOf(n)));
			}
		}
	}

	// ---------- Dame ----------

	private void man(GuiGraphicsExtractor g, char p, int cx, int cy, int size) {
		disc(g, cx, cy, size, GameScreen.COLOR[p == 'a' || p == 'A' ? 0 : 1]);
		if (p < 'a') { // Krone
			int u = Math.max(1, size / 10), x = cx - u * 3, y = cy + u * 2;
			g.fill(x, y - u * 2, x + u * 6, y, 0xFFFFD34D);
			for (int i = 0; i < 3; i++) {
				g.fill(x + i * u * 5 / 2, y - u * 4, x + i * u * 5 / 2 + u, y - u * 2, 0xFFFFD34D);
			}
		}
	}

	private void checkers(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int size, int mx, int my) {
		int c = size / 8, slideTo = s.last.size() > 1 && since(200) < 1 ? s.last.get(1) : -1;
		boolean turn = Games.myTurn();
		List<int[]> can = turn ? GameRules2.draughts(s.board, Games.me, s.ep) : List.of();
		if (turn && s.ep >= 0) {
			picked = s.ep;
		}
		Ui.fill(g, x - 4, y - 4, size + 8, size + 8, 9, 0xFF3A2A1C);
		for (int i = 0; i < 64; i++) {
			int q = Games.me == 0 ? i : 63 - i, cx = x + i % 8 * c, cy = y + i / 8 * c;
			char p = s.board.charAt(q);
			g.fill(cx, cy, cx + c, cy + c, (i % 8 + i / 8) % 2 == 0 ? 0xFFEBD5B5 : 0xFF9A6A42);
			if (s.last.size() > 1 && (s.last.get(0) == q || s.last.get(1) == q)) {
				g.fill(cx, cy, cx + c, cy + c, 0x50FFD84A);
			}
			boolean mine = can.stream().anyMatch(m -> m[0] == q);
			if (p != '.' && q != slideTo) {
				if (mine) {
					int d = c - 1;
					Ui.ring(g, cx + (c - d) / 2, cy + (c - d) / 2, d, d, d / 2, q == picked ? 0xFFFFFFFF : 0x80FFFFFF);
				}
				man(g, p, cx + c / 2, cy + c / 2, c - 6);
			}
			if (picked >= 0 && can.stream().anyMatch(m -> m[0] == picked && m[1] == q)) {
				int d = Ui.in(mx, my, cx, cy, c, c) ? c / 2 : c / 3;
				Ui.fill(g, cx + (c - d) / 2, cy + (c - d) / 2, d, d, d / 2, 0xC0FFFFFF);
				on.hit(cx, cy, c, c, () -> {
					Games.move(picked + "-" + q);
					picked = -1;
				});
			} else if (mine) {
				on.hit(cx, cy, c, c, () -> picked = picked == q ? -1 : q);
			}
		}
		if (slideTo >= 0) {
			int f = Games.me == 0 ? s.last.get(0) : 63 - s.last.get(0), t = Games.me == 0 ? slideTo : 63 - slideTo;
			float k = ease(since(200));
			man(g, s.board.charAt(slideTo), Math.round(x + c / 2f + (f % 8 + (t % 8 - f % 8) * k) * c), Math.round(y + c / 2f + (f / 8 + (t / 8 - f / 8) * k) * c), c - 6);
		}
	}

	// ---------- Muehle ----------

	private void mill(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int size, int mx, int my) {
		int c = (size - 30) / 6, x0 = x + 14, y0 = y + 14, d = Math.min(c - 6, 26);
		Ui.fill(g, x, y, c * 6 + 28, c * 6 + 28, 14, WOOD);
		for (int[] m : GameRules2.MILLS) {
			int ax = x0 + SPOTS[m[0]][0] * c, ay = y0 + SPOTS[m[0]][1] * c, bx = x0 + SPOTS[m[2]][0] * c, by = y0 + SPOTS[m[2]][1] * c;
			g.fill(Math.min(ax, bx) - 1, Math.min(ay, by) - 1, Math.max(ax, bx) + 1, Math.max(ay, by) + 1, LINE);
		}
		List<String> can = Games.myTurn() ? GameRules2.mill(s, Games.me) : List.of();
		boolean take = s.ep == 1, hand = s.castle.charAt(Games.me) != '0';
		int slide = s.last.size() == 2 && since(200) < 1 ? s.last.get(1) : -1;
		for (int i = 0; i < 24; i++) {
			int cx = x0 + SPOTS[i][0] * c, cy = y0 + SPOTS[i][1] * c, n = i;
			char p = s.board.charAt(i);
			boolean h = Ui.in(mx, my, cx - c / 2, cy - c / 2, c, c);
			Ui.fill(g, cx - 3, cy - 3, 6, 6, 3, LINE);
			if (p != '.' && i != slide) {
				disc(g, cx, cy, s.last.size() == 1 ? GameScreen.pop(s, i, d) : d, GameScreen.COLOR[p - '0']);
				if (i == picked) {
					Ui.ring(g, cx - d / 2 - 2, cy - d / 2 - 2, d / 2 * 2 + 4, d / 2 * 2 + 4, d / 2 + 2, 0xFFFFFFFF);
				}
			}
			if (take && can.contains("x" + i)) {
				Ui.ring(g, cx - d / 2 - 2, cy - d / 2 - 2, d / 2 * 2 + 4, d / 2 * 2 + 4, d / 2 + 2, h ? 0xFFFFFFFF : 0xFFFFE08A);
				on.hit(cx - c / 2, cy - c / 2, c, c, () -> Games.move("x" + n));
			} else if (!take && (hand ? can.contains(String.valueOf(i)) : picked >= 0 && can.contains(picked + "-" + i))) {
				int k = h ? d - 4 : 9;
				Ui.fill(g, cx - k / 2, cy - k / 2, k, k, k / 2, Look.alpha(GameScreen.COLOR[Games.me], h ? 0xB0 : 0x90));
				on.hit(cx - c / 2, cy - c / 2, c, c, () -> {
					Games.move(hand ? String.valueOf(n) : picked + "-" + n);
					picked = -1;
				});
			} else if (!take && !hand && can.stream().anyMatch(m -> m.startsWith(n + "-"))) {
				on.hit(cx - c / 2, cy - c / 2, c, c, () -> picked = picked == n ? -1 : n);
			}
		}
		if (slide >= 0) {
			int[] f = SPOTS[s.last.get(0)], t = SPOTS[slide];
			float k = ease(since(200));
			disc(g, Math.round(x0 + (f[0] + (t[0] - f[0]) * k) * c), Math.round(y0 + (f[1] + (t[1] - f[1]) * k) * c), d, GameScreen.COLOR[s.board.charAt(slide) - '0']);
		}
	}

	// ---------- Kaesekaestchen ----------

	private void dots(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int size, int mx, int my) {
		int c = (size - 20) / 5, x0 = x + 10, y0 = y + 10;
		Ui.box(g, x, y, c * 5 + 20, c * 5 + 20, 14, Ui.TILE, Ui.LINE);
		for (int n = 0; n < 25; n++) {
			char p = s.board.charAt(60 + n);
			if (p != '.') {
				int cx = x0 + n % 5 * c + c / 2, cy = y0 + n / 5 * c + c / 2, d = GameScreen.pop(s, 60 + n, c - 8);
				Ui.fill(g, cx - d / 2, cy - d / 2, d, d, 7, Look.alpha(GameScreen.COLOR[p - '0'], 0xB0));
				Ui.icon(g, "star", cx - 6, cy - 6, 12, 0xD0FFFFFF);
			}
		}
		for (int i = 0; i < 60; i++) {
			boolean flat = i < 30;
			int a = flat ? i % 5 : (i - 30) % 6, b = flat ? i / 5 : (i - 30) / 6, n = i;
			int ex = x0 + a * c, ey = y0 + b * c, hx = flat ? ex + 5 : ex - 6, hy = flat ? ey - 6 : ey + 5, hw = flat ? c - 10 : 12, hh = flat ? 12 : c - 10;
			char p = s.board.charAt(i);
			boolean free = p == '.' && Games.myTurn(), h = free && Ui.in(mx, my, hx, hy, hw, hh);
			int color = p != '.' ? GameScreen.COLOR[p - '0'] : h ? Look.alpha(GameScreen.COLOR[Games.me], 0xA0) : Look.alpha(Ui.TEXT, 0x18), t = p != '.' || h ? 4 : 2;
			float k = s.last.contains(i) ? ease(since(200)) : 1;
			Ui.fill(g, flat ? ex + 4 : ex - t / 2, flat ? ey - t / 2 : ey + 4, flat ? Math.max(4, Math.round((c - 8) * k)) : t, flat ? t : Math.max(4, Math.round((c - 8) * k)), t / 2, color);
			if (free) {
				on.hit(hx, hy, hw, hh, () -> Games.move(String.valueOf(n)));
			}
		}
		for (int i = 0; i < 36; i++) {
			Ui.fill(g, x0 + i % 6 * c - 3, y0 + i / 6 * c - 3, 6, 6, 3, Ui.TEXT);
		}
	}

	// ---------- Fuenf in einer Reihe ----------

	private void five(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int size, int mx, int my) {
		int c = size / 13;
		Ui.fill(g, x - 3, y - 3, size + 6, size + 6, 9, WOOD);
		for (int i = 0; i < 13; i++) {
			g.fill(x + c / 2, y + i * c + c / 2, x + size - c / 2, y + i * c + c / 2 + 1, WOOD2);
			g.fill(x + i * c + c / 2, y + c / 2, x + i * c + c / 2 + 1, y + size - c / 2, WOOD2);
		}
		for (int i = 0; i < 169; i++) {
			int cx = x + i % 13 * c, cy = y + i / 13 * c, n = i;
			char p = s.board.charAt(i);
			if (p != '.') {
				disc(g, cx + c / 2, cy + c / 2, GameScreen.pop(s, i, c - 2), GameScreen.COLOR[p - '0']);
				if (s.line.contains(i) || s.last.contains(i)) {
					Ui.fill(g, cx + c / 2 - 2, cy + c / 2 - 2, 4, 4, 2, 0xFFFFFFFF);
				}
			} else if (Games.myTurn()) {
				if (Ui.in(mx, my, cx, cy, c, c)) {
					Ui.fill(g, cx + 2, cy + 2, c - 4, c - 4, c / 2 - 2, Look.alpha(GameScreen.COLOR[Games.me], 0x90));
				}
				on.hit(cx, cy, c, c, () -> Games.move(String.valueOf(n)));
			}
		}
	}

	// ---------- Auswahl ----------

	/** Kleines Bild im Auswahlfenster, Mitte bei 0, 0. */
	static void icon(GuiGraphicsExtractor g, String kind) {
		switch (kind) {
			case "ships" -> {
				Ui.fill(g, -27, -19, 54, 38, 7, SEA);
				hull(g, -23, -15, 12, 3, true, 0xFFFFFFFF);
				hull(g, -11, 3, 12, 3, true, 0xFFFFFFFF);
				hitMark(g, 7, 9, 12, 2, 1);
				Ui.fill(g, 17, -11, 4, 4, 2, 0xB0FFFFFF);
			}
			case "reversi" -> {
				Ui.fill(g, -19, -19, 38, 38, 7, 0xFF1B8157);
				disc(g, -8, -8, 14, GameScreen.COLOR[0]);
				disc(g, 8, -8, 14, GameScreen.COLOR[1]);
				disc(g, -8, 8, 14, GameScreen.COLOR[1]);
				disc(g, 8, 8, 14, GameScreen.COLOR[0]);
			}
			case "checkers" -> {
				for (int i = 0; i < 9; i++) {
					Ui.fill(g, -18 + i % 3 * 12, -18 + i / 3 * 12, 12, 12, 0, i % 2 == 0 ? 0xFF9A6A42 : 0xFFEBD5B5);
				}
				disc(g, -12, 12, 11, GameScreen.COLOR[0]);
				disc(g, 0, 0, 11, GameScreen.COLOR[1]);
				disc(g, 12, 12, 11, GameScreen.COLOR[0]);
			}
			case "mill" -> {
				Ui.fill(g, -19, -19, 38, 38, 7, WOOD);
				Ui.ring(g, -13, -13, 26, 26, 1, LINE);
				Ui.ring(g, -6, -6, 12, 12, 1, LINE);
				disc(g, -13, -13, 10, GameScreen.COLOR[0]);
				disc(g, 0, -13, 10, GameScreen.COLOR[0]);
				disc(g, 13, -13, 10, GameScreen.COLOR[0]);
				disc(g, 13, 13, 10, GameScreen.COLOR[1]);
			}
			case "dots" -> {
				Ui.fill(g, -14, -14, 13, 13, 3, Look.alpha(GameScreen.COLOR[0], 0xB0));
				Ui.fill(g, 2, 2, 13, 13, 3, Look.alpha(GameScreen.COLOR[1], 0xB0));
				for (int i = 0; i < 9; i++) {
					int cx = -16 + i % 3 * 16, cy = -16 + i / 3 * 16;
					if (i % 3 < 2) {
						Ui.fill(g, cx, cy - 1, 16, 2, 1, i == 2 || i == 6 ? Ui.LINE : GameScreen.COLOR[i < 4 ? 0 : 1]);
					}
					Ui.fill(g, cx - 2, cy - 2, 5, 5, 2, Ui.TEXT);
				}
			}
			default -> {
				Ui.fill(g, -19, -19, 38, 38, 7, WOOD);
				for (int i = 0; i < 5; i++) {
					disc(g, -14 + i * 7, 14 - i * 7, 7, GameScreen.COLOR[0]);
				}
				disc(g, -7, -7, 7, GameScreen.COLOR[1]);
				disc(g, 7, 7, 7, GameScreen.COLOR[1]);
			}
		}
	}

	/** Konfetti fuer den Gewinner. */
	static void confetti(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		float t = (System.currentTimeMillis() - Games.changed) / 1000f;
		if (t > 4) {
			return;
		}
		int[] c = {0xFF3E9BFF, 0xFFFF5A5F, 0xFFFFD34D, 0xFF34C759, 0xFFB36BFF, 0xFFFFFFFF};
		for (int i = 0; i < 90; i++) {
			double a = i * 2.399, r = (i * 37 % 90) / 90.0, fall = -14 + (t - r * 0.7) * (90 + i % 7 * 16);
			int px = (int) (x + 8 + (i * 61 % 90) / 90.0 * (w - 16) + Math.sin(t * 3 + a) * 7), py = (int) (y + fall), wide = (int) Math.round(1 + 3 * Math.abs(Math.sin(t * 6 + a)));
			if (fall > 2 && fall < h - 6) {
				g.fill(px, py, px + wide, py + 4, Look.alpha(c[i % 6], t > 3 ? Math.round(255 * (4 - t)) : 255));
			}
		}
	}
}
