package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Regeln der Mini Games: genauso wie auf dem Server (friend-server/src/games.js). Hier fuer Spiele gegen den Computer und zum Anzeigen erlaubter Zuege. */
final class GameRules {
	static final String[] KINDS = {"ships", "chess", "four", "checkers", "reversi", "mill", "five", "dots", "memory", "ttt", "rps", "quick"};
	static final Random RND = new Random();

	/** Stand eines Spiels. turn 2 = beide gleichzeitig, win -1 = laeuft noch, 2 = unentschieden. */
	static final class State {
		String kind = "", board = "", deck = "", castle = "";
		int turn, win = -1, ep = -1, white, quiet, round = 1, delay;
		int[] score = {0, 0}, wins = {0, 0};
		List<Integer> line = new ArrayList<>(), last = new ArrayList<>();
		/** Gleichzeitige Spiele: was gewaehlt wurde, und was es in der letzten Runde war. */
		String[] pick = {"", ""}, prev = {"", ""};

		State copy() {
			State s = new State();
			s.kind = kind;
			s.board = board;
			s.castle = castle;
			s.deck = deck;
			s.turn = turn;
			s.win = win;
			s.ep = ep;
			s.white = white;
			s.quiet = quiet;
			return s;
		}
	}

	private GameRules() {}

	static String title(String kind) {
		return switch (kind) {
			case "ttt" -> "Tic Tac Toe";
			case "four" -> "Connect Four";
			case "chess" -> "Chess";
			case "memory" -> "Memory";
			case "rps" -> "Rock Paper Scissors";
			case "quick" -> "Quick Draw";
			default -> GameRules2.title(kind);
		};
	}

	static State start(String kind, int first) {
		State s = new State();
		s.kind = kind;
		s.turn = first;
		switch (kind) {
			case "ttt" -> s.board = ".".repeat(9);
			case "four" -> s.board = ".".repeat(42);
			case "memory" -> {
				List<String> d = new ArrayList<>(List.of("ABCDEFGHIJABCDEFGHIJ".split("")));
				Collections.shuffle(d, RND);
				s.deck = String.join("", d);
				s.board = ".".repeat(20);
			}
			case "chess" -> {
				s.board = "rnbqkbnrpppppppp" + ".".repeat(32) + "PPPPPPPPRNBQKBNR";
				s.castle = "KQkq";
				s.white = first;
			}
			case "ships", "reversi", "checkers", "mill", "dots", "five" -> GameRules2.start(s, first);
			default -> {
				s.turn = 2;
				s.delay = delay(1200);
			}
		}
		return s;
	}

	private static int delay(int more) {
		return more + 1800 + RND.nextInt(3200);
	}

	static boolean move(State s, int who, String mv) {
		if (s.win != -1) {
			return false;
		}
		if (mv.equals("giveup")) {
			s.win = 1 - who;
			return true;
		}
		if (s.turn != 2 && s.turn != who) {
			return false;
		}
		if (GameRules2.has(s.kind)) {
			return GameRules2.move(s, who, mv);
		}
		char me = (char) ('0' + who);
		switch (s.kind) {
			case "ttt", "four" -> {
				boolean four = s.kind.equals("four");
				int c = four ? drop(s.board, Integer.parseInt(mv)) : Integer.parseInt(mv);
				if (c < 0 || s.board.charAt(c) != '.') {
					return false;
				}
				s.board = put(s.board, c, me);
				s.last = List.of(c);
				List<Integer> l = four ? lines(s.board, 7, 6, 4) : lines(s.board, 3, 3, 3);
				if (l != null) {
					s.line = l;
					s.win = who;
				} else if (s.board.indexOf('.') < 0) {
					s.win = 2;
				} else {
					s.turn = 1 - who;
				}
			}
			case "memory" -> {
				int i = Integer.parseInt(mv);
				if (s.board.charAt(i) != '.') {
					return false;
				}
				List<Integer> open = new ArrayList<>(s.last.size() == 2 ? List.of() : s.last);
				if (open.contains(i)) {
					return false;
				}
				open.add(i);
				s.last = open;
				if (open.size() < 2) {
					return true;
				}
				int a = open.get(0), b = open.get(1);
				if (s.deck.charAt(a) == s.deck.charAt(b)) {
					s.board = put(put(s.board, a, me), b, me);
					s.score[who]++;
					s.last = new ArrayList<>();
					if (s.board.indexOf('.') < 0) {
						s.win = s.score[0] == s.score[1] ? 2 : s.score[0] > s.score[1] ? 0 : 1;
					}
				} else {
					s.turn = 1 - who;
				}
			}
			case "chess" -> {
				String[] p = mv.split("-");
				int f = Integer.parseInt(p[0]), t = Integer.parseInt(p[1]);
				boolean w = who == s.white;
				if (moves(s, w).stream().noneMatch(m -> m[0] == f && m[1] == t)) {
					return false;
				}
				apply(s, f, t);
				s.last = List.of(f, t);
				s.turn = 1 - who;
				if (moves(s, !w).isEmpty()) {
					s.win = check(s.board, !w) ? who : 2;
				} else if (s.quiet >= 100 || s.board.matches("[.kK]*[bnBN]?[.kK]*")) {
					s.win = 2;
				}
			}
			default -> {
				if (!s.pick[who].isEmpty()) {
					return false;
				}
				s.pick[who] = mv;
				if (s.pick[0].isEmpty() || s.pick[1].isEmpty()) {
					return true;
				}
				String a = s.pick[0], b = s.pick[1];
				int win = a.equals(b) ? 2 : s.kind.equals("rps") ? "rs sp pr".contains(a + b) ? 0 : 1 : Integer.parseInt(a) < Integer.parseInt(b) ? 0 : 1;
				if (win < 2 && ++s.score[win] == 3) {
					s.win = win;
				}
				s.prev = new String[] {a, b};
				s.pick = new String[] {"", ""};
				s.round++;
				s.delay = delay(2600);
			}
		}
		return true;
	}

	/** Vier gewinnt: Feld, auf dem ein Stein in dieser Spalte landet (-1 = voll). */
	static int drop(String b, int col) {
		for (int c = 35 + col; c >= 0; c -= 7) {
			if (b.charAt(c) == '.') {
				return c;
			}
		}
		return -1;
	}

	private static String put(String b, int i, char c) {
		return b.substring(0, i) + c + b.substring(i + 1);
	}

	private static List<Integer> lines(String b, int w, int h, int n) {
		int[][] dirs = {{1, 0}, {0, 1}, {1, 1}, {-1, 1}};
		for (int i = 0; i < w * h; i++) {
			if (b.charAt(i) == '.') {
				continue;
			}
			for (int[] d : dirs) {
				int ex = i % w + d[0] * (n - 1), ey = i / w + d[1] * (n - 1);
				if (ex < 0 || ex >= w || ey >= h) {
					continue;
				}
				List<Integer> l = new ArrayList<>();
				for (int k = 0; k < n && b.charAt(i + k * (d[1] * w + d[0])) == b.charAt(i); k++) {
					l.add(i + k * (d[1] * w + d[0]));
				}
				if (l.size() == n) {
					return l;
				}
			}
		}
		return null;
	}

	// ---------- Schach ----------

	static boolean white(char c) {
		return c >= 'A' && c <= 'Z';
	}

	private static final int[][] KNIGHT = {{1, 2}, {2, 1}, {-1, 2}, {-2, 1}, {1, -2}, {2, -1}, {-1, -2}, {-2, -1}};

	private static boolean is(String b, int x, int y, boolean w, String set) {
		if (x < 0 || x > 7 || y < 0 || y > 7) {
			return false;
		}
		char c = b.charAt(y * 8 + x);
		return c != '.' && white(c) == w && set.indexOf(Character.toLowerCase(c)) >= 0;
	}

	private static boolean attacked(String b, int sq, boolean byWhite) {
		int x = sq % 8, y = sq >> 3, d = byWhite ? 1 : -1;
		if (is(b, x - 1, y + d, byWhite, "p") || is(b, x + 1, y + d, byWhite, "p")) {
			return true;
		}
		for (int[] k : KNIGHT) {
			if (is(b, x + k[0], y + k[1], byWhite, "n")) {
				return true;
			}
		}
		for (int i = -1; i < 2; i++) {
			for (int j = -1; j < 2; j++) {
				if (i == 0 && j == 0) {
					continue;
				}
				if (is(b, x + i, y + j, byWhite, "k")) {
					return true;
				}
				for (int k = 1; k < 8; k++) {
					int q = x + i * k, r = y + j * k;
					if (q < 0 || q > 7 || r < 0 || r > 7) {
						break;
					}
					if (b.charAt(r * 8 + q) != '.') {
						if (is(b, q, r, byWhite, i != 0 && j != 0 ? "bq" : "rq")) {
							return true;
						}
						break;
					}
				}
			}
		}
		return false;
	}

	static boolean check(String b, boolean w) {
		return attacked(b, b.indexOf(w ? 'K' : 'k'), !w);
	}

	private static void add(State s, List<int[]> out, int f, int t, boolean w) {
		State n = s.copy();
		apply(n, f, t);
		if (!check(n.board, w)) {
			out.add(new int[] {f, t});
		}
	}

	/** Alle erlaubten Zuege: von, nach. */
	static List<int[]> moves(State s, boolean w) {
		List<int[]> out = new ArrayList<>();
		String b = s.board;
		for (int f = 0; f < 64; f++) {
			char c = b.charAt(f);
			if (c == '.' || white(c) != w) {
				continue;
			}
			int x = f % 8, y = f >> 3;
			char p = Character.toLowerCase(c);
			if (p == 'p') {
				int d = w ? -1 : 1;
				if (b.charAt(f + d * 8) == '.') {
					add(s, out, f, f + d * 8, w);
					if (y == (w ? 6 : 1) && b.charAt(f + d * 16) == '.') {
						add(s, out, f, f + d * 16, w);
					}
				}
				for (int i = -1; i < 2; i += 2) {
					int t = f + d * 8 + i;
					if (x + i >= 0 && x + i < 8 && (t == s.ep || b.charAt(t) != '.' && white(b.charAt(t)) != w)) {
						add(s, out, f, t, w);
					}
				}
			} else if (p == 'n') {
				for (int[] k : KNIGHT) {
					if (free(b, x + k[0], y + k[1], w)) {
						add(s, out, f, (y + k[1]) * 8 + x + k[0], w);
					}
				}
			} else {
				for (int i = -1; i < 2; i++) {
					for (int j = -1; j < 2; j++) {
						boolean slant = i != 0 && j != 0;
						if (i == 0 && j == 0 || p == 'b' && !slant || p == 'r' && slant) {
							continue;
						}
						for (int k = 1; k < (p == 'k' ? 2 : 8) && free(b, x + i * k, y + j * k, w); k++) {
							int t = (y + j * k) * 8 + x + i * k;
							add(s, out, f, t, w);
							if (b.charAt(t) != '.') {
								break;
							}
						}
					}
				}
				if (p == 'k' && !attacked(b, f, !w)) {
					if (s.castle.indexOf(w ? 'K' : 'k') >= 0 && b.charAt(f + 1) == '.' && b.charAt(f + 2) == '.' && !attacked(b, f + 1, !w)) {
						add(s, out, f, f + 2, w);
					}
					if (s.castle.indexOf(w ? 'Q' : 'q') >= 0 && b.charAt(f - 1) == '.' && b.charAt(f - 2) == '.' && b.charAt(f - 3) == '.' && !attacked(b, f - 1, !w)) {
						add(s, out, f, f - 2, w);
					}
				}
			}
		}
		return out;
	}

	private static boolean free(String b, int x, int y, boolean w) {
		return x >= 0 && x < 8 && y >= 0 && y < 8 && (b.charAt(y * 8 + x) == '.' || white(b.charAt(y * 8 + x)) != w);
	}

	private static void apply(State s, int f, int t) {
		String b = s.board;
		char p = b.charAt(f), l = Character.toLowerCase(p);
		boolean w = white(p), took = b.charAt(t) != '.';
		b = put(put(b, f, '.'), t, l == 'p' && (t < 8 || t > 55) ? w ? 'Q' : 'q' : p);
		if (l == 'p' && t == s.ep) {
			b = put(b, t + (w ? 8 : -8), '.');
		}
		s.ep = l == 'p' && Math.abs(t - f) == 16 ? (f + t) / 2 : -1;
		if (l == 'k' && Math.abs(t - f) == 2) {
			b = t > f ? put(put(b, t + 1, '.'), t - 1, w ? 'R' : 'r') : put(put(b, t - 2, '.'), t + 1, w ? 'R' : 'r');
		}
		for (int q : new int[] {f, t}) {
			String gone = q == 60 ? "KQ" : q == 4 ? "kq" : q == 63 ? "K" : q == 56 ? "Q" : q == 7 ? "k" : q == 0 ? "q" : "";
			for (char c : gone.toCharArray()) {
				s.castle = s.castle.replace(String.valueOf(c), "");
			}
		}
		s.quiet = took || l == 'p' ? 0 : s.quiet + 1;
		s.board = b;
	}

	// ---------- Computer ----------

	/** Zug vom Computer (Spieler who). seen = Karten, die er sich gemerkt hat (Memory). */
	/** level 0 leicht, 1 normal, 2 schwer. */
	static String think(State s, int who, java.util.Map<Integer, Character> seen, int level) {
		if (GameRules2.has(s.kind)) {
			return GameRules2.think(s, who, level);
		}
		return switch (s.kind) {
			case "ttt", "four" -> {
				boolean four = s.kind.equals("four");
				int best = -1;
				double top = -1e9;
				for (int i = 0; i < (four ? 7 : 9); i++) {
					int c = four ? drop(s.board, i) : s.board.charAt(i) == '.' ? i : -1;
					if (c < 0) {
						continue;
					}
					double v = -search(put(s.board, c, (char) ('0' + who)), 1 - who, four ? 1 + level * 3 : level * 4, -1e9, 1e9, four) + RND.nextDouble() * (level == 0 ? four ? 3 : 150 : four ? 0.4 : 0.9);
					if (v > top) {
						top = v;
						best = i;
					}
				}
				yield String.valueOf(best);
			}
			case "memory" -> {
				List<Integer> free = new ArrayList<>();
				for (int i = 0; i < 20; i++) {
					if (s.board.charAt(i) == '.' && !(s.last.size() == 1 && s.last.contains(i))) {
						free.add(i);
					}
				}
				if (s.last.size() == 1) {
					char want = s.deck.charAt(s.last.get(0));
					for (int i : free) {
						if (Character.valueOf(want).equals(seen.get(i))) {
							yield String.valueOf(i);
						}
					}
				} else {
					for (int i : free) {
						for (int k : free) {
							if (i != k && seen.get(i) != null && seen.get(i).equals(seen.get(k))) {
								yield String.valueOf(i);
							}
						}
					}
				}
				List<Integer> unknown = free.stream().filter(i -> !seen.containsKey(i)).toList();
				List<Integer> from = unknown.isEmpty() ? free : unknown;
				yield String.valueOf(from.get(RND.nextInt(from.size())));
			}
			case "chess" -> {
				boolean w = who == s.white;
				int[] best = null;
				double top = -1e9;
				for (int[] m : moves(s, w)) {
					State n = s.copy();
					apply(n, m[0], m[1]);
					double v = -chess(n, !w, level, -1e9, 1e9) + RND.nextDouble() * (level == 0 ? 1.5 : 0.25);
					if (v > top) {
						top = v;
						best = m;
					}
				}
				yield best == null ? "giveup" : best[0] + "-" + best[1];
			}
			case "rps" -> String.valueOf("rps".charAt(RND.nextInt(3)));
			default -> String.valueOf((level == 0 ? 330 : level == 1 ? 230 : 180) + RND.nextInt(170));
		};
	}

	private static double search(String b, int who, int depth, double lo, double hi, boolean four) {
		if ((four ? lines(b, 7, 6, 4) : lines(b, 3, 3, 3)) != null) {
			return -100 - depth; // der andere hat gerade gewonnen
		}
		if (b.indexOf('.') < 0 || depth == 0) {
			if (!four) {
				return 0;
			}
			double v = 0; // Mitte ist mehr wert
			for (int i = 0; i < 42; i++) {
				if (b.charAt(i) != '.') {
					v += (b.charAt(i) - '0' == who ? 1 : -1) * (3 - Math.abs(i % 7 - 3)) * 0.1;
				}
			}
			return v;
		}
		double best = -1e9;
		for (int i = 0; i < (four ? 7 : 9); i++) {
			int c = four ? drop(b, i) : b.charAt(i) == '.' ? i : -1;
			if (c < 0) {
				continue;
			}
			best = Math.max(best, -search(put(b, c, (char) ('0' + who)), 1 - who, depth - 1, -hi, -lo, four));
			lo = Math.max(lo, best);
			if (lo >= hi) {
				break;
			}
		}
		return best;
	}

	private static double worth(char c) {
		return switch (Character.toLowerCase(c)) {
			case 'p' -> 1;
			case 'n', 'b' -> 3.1;
			case 'r' -> 5;
			case 'q' -> 9;
			default -> 0;
		};
	}

	private static double chess(State s, boolean w, int depth, double lo, double hi) {
		List<int[]> all = moves(s, w);
		if (all.isEmpty()) {
			return check(s.board, w) ? -1000 - depth : 0;
		}
		if (depth == 0) {
			double v = 0;
			for (int i = 0; i < 64; i++) {
				char c = s.board.charAt(i);
				if (c != '.') {
					int x = i % 8, y = i >> 3;
					double mid = (3.5 - Math.abs(x - 3.5)) * 0.03 + (Character.toLowerCase(c) == 'p' ? (white(c) ? 6 - y : y - 1) * 0.06 : (3.5 - Math.abs(y - 3.5)) * 0.03);
					v += (worth(c) + (Character.toLowerCase(c) == 'k' ? -mid : mid)) * (white(c) == w ? 1 : -1);
				}
			}
			return v;
		}
		all.sort((a, b) -> Double.compare(worth(s.board.charAt(b[1])), worth(s.board.charAt(a[1]))));
		double best = -1e9;
		for (int[] m : all) {
			State n = s.copy();
			apply(n, m[0], m[1]);
			best = Math.max(best, -chess(n, !w, depth - 1, -hi, -lo));
			lo = Math.max(lo, best);
			if (lo >= hi) {
				break;
			}
		}
		return best;
	}
}
