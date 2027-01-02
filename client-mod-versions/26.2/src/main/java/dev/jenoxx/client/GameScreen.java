package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** Das Spielfeld: links das Brett, rechts die beiden Spieler und die Knoepfe. Schliessen beendet das Spiel nicht. */
final class GameScreen extends PanelScreen {
	static final int[] COLOR = {0xFF3E9BFF, 0xFFFF5A5F};
	static final int LIGHT = 0xFFE9EDF5, DARK = 0xFF7C8FB5;
	private static final ItemStack[] CARDS = {new ItemStack(Items.DIAMOND), new ItemStack(Items.EMERALD), new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.TNT), new ItemStack(Items.CAKE),
			new ItemStack(Items.ENDER_PEARL), new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.CREEPER_HEAD), new ItemStack(Items.AXOLOTL_BUCKET), new ItemStack(Items.NETHER_STAR)};
	private int picked = -1;
	private boolean over, early;
	private int earlyRound;
	private final GameBoards boards = new GameBoards(this);

	GameScreen(Screen parent) {
		super(parent, "Mini Games", 500, 312);
	}

	@Override
	protected void build() {
		int x = px + pw - 14 - 108;
		over = Games.now == null || Games.now.win != -1;
		if (Games.now == null) {
			button(x, py + ph - 32, 108, "Other games", 1, () -> minecraft.gui.setScreen(new GamePickScreen(parent, null)));
			return;
		}
		button(x, py + ph - 32, 108, over ? "Leave" : "Give up", 0, () -> {
			if (over) {
				Games.leave();
				onClose();
			} else {
				Games.move("giveup");
			}
		});
		if (over) {
			button(x, py + ph - 56, 108, "Play again", 1, Games::again);
		}
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		GameRules.State s = Games.now;
		if (over != (s == null || s.win != -1)) {
			rebuild();
		}
		if (s == null) {
			Ui.center(g, font, Games.note.isEmpty() ? "No game is running." : Games.note, px + pw / 2, py + ph / 2 - 10, Ui.TEXT);
			return;
		}
		int side = Math.min(ph - 50, pw - 160), bx = px + 18, by = py + 36;
		Ui.text(g, font, Ui.fit(font, GameRules.title(s.kind), 104), Ui.BOLD, px + pw - 122, py + 15, Ui.DIM);
		small(g, GameRules2.help(s.kind), px + 100, py + 18, Ui.DIM, pw - 240);
		players(g, s, px + pw - 122);
		switch (s.kind) {
			case "ttt" -> ttt(g, s, bx + (pw - 160 - side) / 2, by, side, mx, my);
			case "four" -> four(g, s, bx, by, pw - 160, side, mx, my);
			case "chess" -> chess(g, s, bx + (pw - 160 - side) / 2, by, side / 8 * 8, mx, my);
			case "memory" -> memory(g, s, bx, by, pw - 160, side, mx, my);
			case "rps" -> rps(g, s, bx, by, pw - 160, side, mx, my);
			case "quick" -> quick(g, s, bx, by, pw - 160, side);
			case "ships" -> boards.draw(g, s, bx, by, pw - 160, side, mx, my);
			default -> boards.draw(g, s, bx + (pw - 160 - side) / 2, by, pw - 160, side, mx, my);
		}
		if (s.win == Games.me) {
			GameBoards.confetti(g, px, py, pw, ph);
		}
	}

	net.minecraft.client.gui.Font font() {
		return font;
	}

	long window() {
		return org.lwjgl.glfw.GLFW.glfwGetCurrentContext();
	}

	private void players(GuiGraphicsExtractor g, GameRules.State s, int x) {
		int y = py + 36;
		for (int i : new int[] {1 - Games.me, Games.me}) {
			boolean turn = s.win == -1 && (s.turn == i || s.turn == 2 && s.pick[i].isEmpty()), won = s.win == i;
			Ui.box(g, x, y, 108, 42, 10, Ui.TILE, turn ? Ui.BLUE : won ? OK : Ui.LINE);
			int c = s.kind.equals("chess") ? i == s.white ? 0xFFF6F7FB : 0xFF2A2F3C : COLOR[i];
			Ui.fill(g, x + 8, y + 8, 10, 10, 5, c);
			Ui.text(g, font, Ui.fit(font, i == Games.me ? "You" : Games.names[i], 78), Ui.BOLD, x + 23, y + 9, Ui.TEXT);
			String n = switch (s.kind) {
				case "memory" -> s.score[i] + " pairs   ";
				case "rps", "quick" -> s.score[i] + " of 3   ";
				case "ships" -> s.score[i] + " sunk   ";
				case "reversi" -> s.score[i] + " stones   ";
				case "dots" -> s.score[i] + " boxes   ";
				case "checkers" -> s.score[i] + " taken   ";
				case "mill" -> s.castle.charAt(i) != '0' ? s.castle.charAt(i) + " to place   " : s.score[i] + " taken   ";
				default -> "";
			};
			small(g, n + "Wins " + s.wins[i], x + 9, y + 27, Ui.DIM, 92);
			y += 48;
		}
		String t = s.win == 2 ? "Draw!" : s.win == Games.me ? "You won!" : s.win != -1 ? "You lost" : Games.myTurn() ? s.kind.equals("mill") && s.ep == 1 ? "Take a stone" : s.turn == 2 ? s.kind.equals("ships") ? "Place your ships" : "Make your choice" : "Your turn" : "Waiting ...";
		Ui.text(g, font, t, Ui.BOLD, x + 2, y + 2, s.win == Games.me ? OK : s.win >= 0 && s.win < 2 ? RED : Games.myTurn() ? Ui.TEXT : Ui.DIM);
		if (s.kind.equals("chess") && s.win == -1 && GameRules.check(s.board, s.turn == s.white)) {
			small(g, "Check!", x + 2, y + 15, RED, 100);
		}
	}

	/** Kreuz (0) oder Kreis (1), Mitte bei (cx, cy). */
	static void mark(GuiGraphicsExtractor g, int who, int cx, int cy, int size) {
		Ui.icon(g, who == 0 ? "game_cross" : "game_ring", cx - size / 2, cy - size / 2, size, COLOR[who]);
	}

	static void piece(GuiGraphicsExtractor g, char p, int cx, int cy, int size) {
		Ui.icon(g, "chess_" + (GameRules.white(p) ? "w" : "b") + Character.toLowerCase(p), cx - size / 2, cy - size / 2, size, 0xFFFFFFFF);
	}

	static void hand(GuiGraphicsExtractor g, String what, int cx, int cy, float k) {
		ItemStack s = new ItemStack(what.startsWith("r") ? Items.COBBLESTONE : what.startsWith("p") ? Items.PAPER : Items.SHEARS);
		Gfx.push(g);
		Gfx.translate(g, cx, cy);
		Gfx.scale(g, k);
		Gfx.item(g, s, -8, -8);
		Gfx.pop(g);
	}

	private void ttt(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int size, int mx, int my) {
		int c = (size - 12) / 3;
		for (int i = 0; i < 9; i++) {
			int cx = x + i % 3 * (c + 6), cy = y + i / 3 * (c + 6), n = i;
			boolean free = s.board.charAt(i) == '.' && Games.myTurn(), h = free && Ui.in(mx, my, cx, cy, c, c);
			Ui.box(g, cx, cy, c, c, 12, h ? Ui.TILE_HOVER : Ui.TILE, s.line.contains(i) ? OK : h ? Look.alpha(Ui.TEXT, 0x70) : Ui.LINE);
			if (s.board.charAt(i) != '.') {
				mark(g, s.board.charAt(i) - '0', cx + c / 2, cy + c / 2, pop(s, i, c * 6 / 10));
			}
			if (free) {
				hit(cx, cy, c, c, () -> Games.move(String.valueOf(n)));
			}
		}
	}

	/** Neuer Stein springt kurz auf. */
	static int pop(GameRules.State s, int i, int size) {
		float k = (System.currentTimeMillis() - Games.changed) / 180f;
		return s.last.contains(i) && k < 1 ? Math.max(2, Math.round(size * (0.4f + 0.6f * k + 0.25f * (float) Math.sin(k * Math.PI)))) : size;
	}

	private void four(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int w, int h, int mx, int my) {
		int c = Math.min((w - 12) / 7, (h - 12) / 6), bw = c * 7 + 12, bh = c * 6 + 12, r = c - 4;
		Ui.fill(g, x, y, bw, bh, 14, 0xFF2F6BFF);
		float k = Math.min(1, (System.currentTimeMillis() - Games.changed) / 260f);
		int hover = Games.myTurn() && Ui.in(mx, my, x + 6, y, c * 7, bh) ? (mx - x - 6) / c : -1, land = hover < 0 ? -1 : GameRules.drop(s.board, hover);
		for (int i = 0; i < 42; i++) {
			int cx = x + 8 + i % 7 * c, cy = y + 8 + i / 7 * c;
			char p = s.board.charAt(i);
			Ui.fill(g, cx, cy, r, r, r / 2, 0xFF12204A);
			if (p != '.') {
				int fall = s.last.contains(i) ? Math.round((1 - k * k) * (i / 7) * c) : 0;
				Ui.fill(g, cx, cy - fall, r, r, r / 2, COLOR[p - '0']);
				if (s.line.contains(i)) {
					Ui.fill(g, cx + r / 2 - 3, cy + r / 2 - 3, 6, 6, 3, 0xFFFFFFFF);
				}
			} else if (i == land) {
				Ui.fill(g, cx, cy, r, r, r / 2, Look.alpha(COLOR[Games.me], 0x60));
			}
		}
		if (Games.myTurn()) {
			for (int i = 0; i < 7; i++) {
				int n = i;
				if (GameRules.drop(s.board, i) >= 0) {
					hit(x + 6 + i * c, y, c, bh, () -> Games.move(String.valueOf(n)));
				}
			}
		}
	}

	private void chess(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int size, int mx, int my) {
		int c = size / 8;
		boolean w = Games.me == s.white, turn = Games.myTurn();
		if (!turn) {
			picked = -1;
		}
		List<int[]> can = turn ? GameRules.moves(s, w) : List.of();
		float k = s.last.size() == 2 ? Math.min(1, (System.currentTimeMillis() - Games.changed) / 190f) : 1;
		for (int i = 0; i < 64; i++) {
			int q = w ? i : 63 - i, cx = x + i % 8 * c, cy = y + i / 8 * c;
			boolean lit = (i % 8 + i / 8) % 2 == 0;
			char p = s.board.charAt(q);
			g.fill(cx, cy, cx + c, cy + c, lit ? LIGHT : DARK);
			if (s.last.contains(q)) {
				g.fill(cx, cy, cx + c, cy + c, 0x66FFD84A);
			}
			if (q == picked) {
				g.fill(cx, cy, cx + c, cy + c, 0x883E9BFF);
			}
			if (Character.toLowerCase(p) == 'k' && GameRules.check(s.board, GameRules.white(p))) {
				g.fill(cx, cy, cx + c, cy + c, 0x99FF4040);
			}
			if (p != '.' && (k >= 1 || q != s.last.get(1))) {
				piece(g, p, cx + c / 2, cy + c / 2, c);
			}
			boolean to = picked >= 0 && can.stream().anyMatch(m -> m[0] == picked && m[1] == q);
			if (to) {
				int d = p == '.' ? c / 3 : c - 4;
				if (p == '.') {
					Ui.fill(g, cx + (c - d) / 2, cy + (c - d) / 2, d, d, d / 2, 0x703E9BFF);
				} else {
					Ui.box(g, cx + 1, cy + 1, c - 2, c - 2, 5, 0x303E9BFF, 0xFF3E9BFF);
				}
				hit(cx, cy, c, c, () -> {
					Games.move(picked + "-" + q);
					picked = -1;
				});
			} else if (turn && p != '.' && GameRules.white(p) == w) {
				hit(cx, cy, c, c, () -> picked = picked == q ? -1 : q);
			}
		}
		if (k < 1) {
			int f = w ? s.last.get(0) : 63 - s.last.get(0), t = w ? s.last.get(1) : 63 - s.last.get(1);
			float e = 1 - (1 - k) * (1 - k);
			piece(g, s.board.charAt(s.last.get(1)), Math.round(x + c / 2f + (f % 8 + (t % 8 - f % 8) * e) * c), Math.round(y + c / 2f + (f / 8 + (t / 8 - f / 8) * e) * c), c);
		}
	}

	private void memory(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int w, int h, int mx, int my) {
		int c = Math.min((w - 16) / 5, (h - 12) / 4);
		for (int i = 0; i < 20; i++) {
			int cx = x + i % 5 * (c + 4), cy = y + i / 5 * (c + 4), n = i;
			char own = s.board.charAt(i), card = s.deck.charAt(i);
			boolean up = card != '?', free = own == '.' && Games.myTurn() && !(s.last.size() == 1 && s.last.contains(i)), on = free && Ui.in(mx, my, cx, cy, c, c);
			if (up) {
				Ui.box(g, cx, cy, c, c, 9, own == '.' ? 0xFFF4F4F8 : Look.alpha(0xFFF4F4F8, 0x50), own == '.' ? 0xFFFFFFFF : COLOR[own - '0']);
				Gfx.push(g);
				Gfx.translate(g, cx + c / 2f, cy + c / 2f);
				Gfx.scale(g, c / 26f);
				Gfx.item(g, CARDS[card - 'A'], -8, -8);
				Gfx.pop(g);
			} else {
				Ui.box(g, cx, cy, c, c, 9, on ? Ui.TILE_HOVER : Ui.TILE, on ? Look.alpha(Ui.TEXT, 0x70) : Ui.LINE);
				Ui.icon(g, "star", cx + c / 2 - 6, cy + c / 2 - 6, 12, Look.alpha(Ui.TEXT, on ? 0x90 : 0x40));
			}
			if (free) {
				hit(cx, cy, c, c, () -> Games.move(String.valueOf(n)));
			}
		}
	}

	private void rps(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int w, int h, int mx, int my) {
		String mine = s.prev[Games.me], his = s.prev[1 - Games.me];
		if (!mine.isEmpty()) {
			boolean mePicked = !s.pick[Games.me].isEmpty();
			float k = mePicked ? 2.6f : 3.4f;
			hand(g, mine, x + w / 4, y + h / 3 - 8, k);
			hand(g, his, x + w * 3 / 4, y + h / 3 - 8, k);
			String r = mine.equals(his) ? "Same!" : "rs sp pr".contains(mine + his) ? "Point for you" : "Point for " + Games.names[1 - Games.me];
			Ui.center(g, font, r, x + w / 2, y + h / 3 + 34, Ui.TEXT);
		} else {
			Ui.center(g, font, "Rock beats scissors, scissors beat paper, paper beats rock.", x + w / 2, y + h / 3 - 10, Ui.DIM);
		}
		String[] k = {"r", "p", "s"}, n = {"Rock", "Paper", "Scissors"};
		int c = (w - 16) / 3, top = y + h - 78;
		for (int i = 0; i < 3; i++) {
			int cx = x + i * (c + 8), q = i;
			boolean can = Games.myTurn(), on = can && Ui.in(mx, my, cx, top, c, 74), chose = s.pick[Games.me].equals(k[i]);
			Ui.box(g, cx, top, c, 74, 12, on ? Ui.TILE_HOVER : Ui.TILE, chose ? Ui.BLUE : on ? Look.alpha(Ui.TEXT, 0x70) : Ui.LINE);
			hand(g, k[i], cx + c / 2, top + 30, on || chose ? 2.4f : 2);
			Ui.center(g, font, n[i], cx + c / 2, top + 58, Ui.TEXT);
			if (can) {
				hit(cx, top, c, 74, () -> Games.move(k[q]));
			}
		}
	}

	private void quick(GuiGraphicsExtractor g, GameRules.State s, int x, int y, int w, int h) {
		long now = System.nanoTime();
		boolean mine = s.pick[Games.me].isEmpty() && s.win == -1, go = now >= Games.goAt, result = now < Games.goAt - 1_500_000_000L && !s.prev[0].isEmpty() || s.win != -1;
		if (early && earlyRound != s.round) {
			early = false;
		}
		int c = !mine || result ? Ui.TILE : go ? 0xFF2FBF5B : 0xFFD8453E;
		Ui.fill(g, x, y, w, h - 2, 16, c);
		String a = s.win != -1 ? s.win == Games.me ? "You were faster!" : Games.names[1 - Games.me] + " was faster" : result ? "Next round ..." : !mine ? early ? "Too early!" : s.pick[Games.me] + " ms" : go ? "CLICK!" : "Wait for green ...";
		Gfx.push(g);
		Gfx.translate(g, x + w / 2f, y + h / 2f - 20);
		Gfx.scale(g, 1.8f);
		Ui.center(g, font, a, 0, 0, !mine || result ? Ui.TEXT : 0xFFFFFFFF);
		Gfx.pop(g);
		if (!s.prev[0].isEmpty() && (result || !mine)) {
			Ui.center(g, font, "You " + time(s.prev[Games.me]) + "   -   " + Games.names[1 - Games.me] + " " + time(s.prev[1 - Games.me]), x + w / 2, y + h / 2 + 12, Ui.DIM);
		} else if (mine) {
			Ui.center(g, font, "Click as soon as it turns green.", x + w / 2, y + h / 2 + 12, 0xD0FFFFFF);
		}
		if (mine && !result) {
			hit(x, y, w, h, () -> {
				long ms = (System.nanoTime() - Games.goAt) / 1_000_000L;
				early = ms < 60; // so schnell kann keiner sein
				earlyRound = s.round;
				Games.move(String.valueOf(early ? 9999 : Math.min(9000, ms)));
			});
		}
	}

	private static String time(String ms) {
		return ms.equals("9999") ? "too early" : ms + " ms";
	}
}
