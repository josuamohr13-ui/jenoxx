package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Regeln und Computer-Gegner der neueren Mini Games, genauso wie auf dem Server (friend-server/src/games2.js). */
final class GameRules2 {
	static final List<String> KINDS = List.of("ships", "reversi", "checkers", "mill", "dots", "five");
	static final int[] FLEET = {5, 4, 3, 3, 2};
	static final int[][] MILLS = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {9, 10, 11}, {12, 13, 14}, {15, 16, 17}, {18, 19, 20}, {21, 22, 23}, {0, 9, 21}, {3, 10, 18}, {6, 11, 15}, {1, 4, 7}, {16, 19, 22}, {8, 12, 17},
			{5, 13, 20}, {2, 14, 23}};
	private static final String EMPTY = ".".repeat(100);

	private GameRules2() {}

	static boolean has(String kind) {
		return KINDS.contains(kind);
	}

	static String title(String kind) {
		return switch (kind) {
			case "ships" -> "Battleship";
			case "reversi" -> "Reversi";
			case "checkers" -> "Checkers";
			case "mill" -> "Nine Men's Morris";
			case "dots" -> "Dots and Boxes";
			default -> "Five in a Row";
		};
	}

	/** Kurze Erklaerung fuer das Spielfenster. */
	static String help(String kind) {
		return switch (kind) {
			case "ships" -> "Sink all five ships of the other player.";
			case "reversi" -> "Trap stones between yours to turn them over.";
			case "checkers" -> "If you can jump over a piece, you have to.";
			case "mill" -> "Three in a row let you take a stone.";
			case "dots" -> "Close a box to get it and draw again.";
			case "five" -> "Get five stones in a row.";
			default -> "";
		};
	}

	/** Bei Schiffen: deck = beide Flotten, board = Schuesse von 0 und von 1. Spieler sehen nur {@link #view}. */
	static void start(GameRules.State s, int first) {
		switch (s.kind) {
			case "ships" -> {
				s.turn = 2;
				s.white = first;
				s.deck = EMPTY + EMPTY;
				s.board = EMPTY + EMPTY;
			}
			case "reversi" -> {
				s.board = ".".repeat(27) + "10" + ".".repeat(6) + "01" + ".".repeat(27);
				s.score = new int[] {2, 2};
			}
			case "checkers" -> {
				StringBuilder b = new StringBuilder();
				for (int i = 0; i < 64; i++) {
					b.append(((i >> 3) + i) % 2 == 0 ? '.' : i < 24 ? 'b' : i > 39 ? 'a' : '.');
				}
				s.board = b.toString();
			}
			case "mill" -> {
				s.board = ".".repeat(24);
				s.castle = "99";
			}
			case "dots" -> s.board = ".".repeat(85);
			default -> s.board = ".".repeat(169);
		}
	}

	static String view(GameRules.State s, int who) {
		return s.deck.substring(who * 100, who * 100 + 100) + s.board.substring(100 - who * 100, 200 - who * 100) + s.board.substring(who * 100, who * 100 + 100)
				+ (s.win == -1 ? EMPTY : s.deck.substring(100 - who * 100, 200 - who * 100));
	}

	private static String put(String b, int i, char c) {
		return b.substring(0, i) + c + b.substring(i + 1);
	}

	private static int count(String b, char c) {
		return (int) b.chars().filter(x -> x == c).count();
	}

	private static int number(String s) {
		return s.matches("\\d{1,3}") ? Integer.parseInt(s) : -1;
	}

	// ---------- Schiffe ----------

	/** Flotte "0h,20v,..." als Brett, null = passt nicht oder beruehrt sich. */
	static String fleet(String text) {
		String[] p = text.split(",");
		if (p.length != FLEET.length) {
			return null;
		}
		String b = EMPTY;
		for (int n = 0; n < p.length; n++) {
			if (!p[n].matches("\\d{1,2}[hv]") || !fits(b, n, Integer.parseInt(p[n].substring(0, p[n].length() - 1)), p[n].endsWith("h"))) {
				return null;
			}
			b = place(b, n, Integer.parseInt(p[n].substring(0, p[n].length() - 1)), p[n].endsWith("h"));
		}
		return b;
	}

	static boolean fits(String b, int n, int at, boolean h) {
		int x = at % 10, y = at / 10;
		if ((h ? x : y) + FLEET[n] > 10) {
			return false;
		}
		for (int j = -1; j <= FLEET[n]; j++) {
			for (int k = -1; k < 2; k++) {
				int q = x + (h ? j : k), r = y + (h ? k : j);
				if (q >= 0 && q < 10 && r >= 0 && r < 10 && b.charAt(r * 10 + q) != '.' && b.charAt(r * 10 + q) != '0' + n) {
					return false;
				}
			}
		}
		return true;
	}

	static String place(String b, int n, int at, boolean h) {
		for (int j = 0; j < FLEET[n]; j++) {
			b = put(b, at + (h ? j : j * 10), (char) ('0' + n));
		}
		return b;
	}

	static String randomFleet() {
		while (true) {
			String b = EMPTY;
			StringBuilder out = new StringBuilder();
			for (int n = 0, tries = 0; n < FLEET.length && tries < 200; tries++) {
				int at = GameRules.RND.nextInt(100);
				boolean h = GameRules.RND.nextBoolean();
				if (fits(b, n, at, h)) {
					b = place(b, n++, at, h);
					out.append(out.isEmpty() ? "" : ",").append(at).append(h ? 'h' : 'v');
				}
			}
			if (out.toString().split(",").length == FLEET.length) {
				return out.toString();
			}
		}
	}

	// ---------- Regeln ----------

	static List<Integer> flips(String b, int who, int i) {
		List<Integer> out = new ArrayList<>();
		if (b.charAt(i) != '.') {
			return out;
		}
		for (int dx = -1; dx < 2; dx++) {
			for (int dy = -1; dy < 2; dy++) {
				List<Integer> l = new ArrayList<>();
				for (int x = i % 8 + dx, y = (i >> 3) + dy; (dx != 0 || dy != 0) && x >= 0 && x < 8 && y >= 0 && y < 8; x += dx, y += dy) {
					char c = b.charAt(y * 8 + x);
					if (c == '.') {
						break;
					}
					if (c == '0' + who) {
						out.addAll(l);
						break;
					}
					l.add(y * 8 + x);
				}
			}
		}
		return out;
	}

	private static boolean canFlip(String b, int who) {
		for (int i = 0; i < 64; i++) {
			if (!flips(b, who, i).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** Dame: alle Zuege. Schlagen ist Pflicht; only = nur dieser Stein darf weiter schlagen (-1 = alle). */
	static List<int[]> draughts(String b, int who, int only) {
		List<int[]> jump = new ArrayList<>(), step = new ArrayList<>();
		char man = who == 1 ? 'b' : 'a', king = Character.toUpperCase(man);
		String his = who == 1 ? "aA" : "bB";
		for (int f = 0; f < 64; f++) {
			char p = b.charAt(f);
			if (p != man && p != king || only >= 0 && f != only) {
				continue;
			}
			for (int dx = -1; dx < 2; dx += 2) {
				for (int dy = -1; dy < 2; dy += 2) {
					int x = f % 8 + dx, y = (f >> 3) + dy;
					if (p == man && dy != (who == 1 ? 1 : -1) || x < 0 || x > 7 || y < 0 || y > 7) {
						continue;
					}
					if (b.charAt(y * 8 + x) == '.') {
						step.add(new int[] {f, y * 8 + x});
					} else if (his.indexOf(b.charAt(y * 8 + x)) >= 0 && x + dx >= 0 && x + dx < 8 && y + dy >= 0 && y + dy < 8 && b.charAt((y + dy) * 8 + x + dx) == '.') {
						jump.add(new int[] {f, (y + dy) * 8 + x + dx});
					}
				}
			}
		}
		return !jump.isEmpty() || only >= 0 ? jump : step;
	}

	private static boolean inMill(String b, int i) {
		for (int[] m : MILLS) {
			if ((m[0] == i || m[1] == i || m[2] == i) && b.charAt(m[0]) == b.charAt(i) && b.charAt(m[1]) == b.charAt(i) && b.charAt(m[2]) == b.charAt(i)) {
				return true;
			}
		}
		return false;
	}

	static boolean near(int a, int b) {
		for (int[] m : MILLS) {
			if (m[1] == a && (m[0] == b || m[2] == b) || m[1] == b && (m[0] == a || m[2] == a)) {
				return true;
			}
		}
		return false;
	}

	static List<String> mill(GameRules.State s, int who) {
		List<String> out = new ArrayList<>();
		String b = s.board;
		char me = (char) ('0' + who), his = (char) ('1' - who);
		if (s.ep == 1) {
			for (int pass = 0; pass < 2 && out.isEmpty(); pass++) {
				for (int i = 0; i < 24; i++) {
					if (b.charAt(i) == his && (pass == 1 || !inMill(b, i))) {
						out.add("x" + i);
					}
				}
			}
			return out;
		}
		boolean hand = s.castle.charAt(who) != '0', fly = count(b, me) == 3;
		for (int f = 0; f < (hand ? 1 : 24); f++) {
			if (!hand && b.charAt(f) != me) {
				continue;
			}
			for (int t = 0; t < 24; t++) {
				if (b.charAt(t) == '.' && (hand || fly || near(f, t))) {
					out.add(hand ? String.valueOf(t) : f + "-" + t);
				}
			}
		}
		return out;
	}

	private static boolean box(String b, int n) {
		int x = n % 5, y = n / 5;
		return b.charAt(n) != '.' && b.charAt(n + 5) != '.' && b.charAt(30 + y * 6 + x) != '.' && b.charAt(31 + y * 6 + x) != '.';
	}

	private static List<Integer> five(String b, int i) {
		for (int[] d : new int[][] {{1, 0}, {0, 1}, {1, 1}, {-1, 1}}) {
			List<Integer> l = new ArrayList<>(List.of(i));
			for (int k = -1; k < 2; k += 2) {
				for (int x = i % 13 + d[0] * k, y = i / 13 + d[1] * k; x >= 0 && x < 13 && y >= 0 && y < 13 && b.charAt(y * 13 + x) == b.charAt(i); x += d[0] * k, y += d[1] * k) {
					l.add(y * 13 + x);
				}
			}
			if (l.size() > 4) {
				l.sort(null);
				return l;
			}
		}
		return null;
	}

	static boolean move(GameRules.State s, int who, String mv) {
		char me = (char) ('0' + who), his = (char) ('1' - who);
		int i = number(mv);
		switch (s.kind) {
			case "ships" -> {
				if (s.turn == 2) {
					String f = s.pick[who].isEmpty() ? fleet(mv) : null;
					if (f == null) {
						return false;
					}
					s.deck = who == 0 ? f + s.deck.substring(100) : s.deck.substring(0, 100) + f;
					s.pick[who] = "1";
					if (!s.pick[1 - who].isEmpty()) {
						s.turn = s.white;
					}
					return true;
				}
				String fleet = s.deck.substring(100 - who * 100, 200 - who * 100), b = s.board.substring(who * 100, who * 100 + 100);
				if (i < 0 || i > 99 || b.charAt(i) != '.') {
					return false;
				}
				char n = fleet.charAt(i);
				b = put(b, i, n == '.' ? 'o' : 'x');
				s.last = List.of(i, who);
				if (n == '.') {
					s.turn = 1 - who;
				} else {
					boolean sunk = true;
					for (int k = 0; k < 100; k++) {
						sunk &= fleet.charAt(k) != n || b.charAt(k) == 'x';
					}
					if (sunk) { // rundherum kann nichts sein
						for (int q = 0; q < 100; q++) {
							for (int k = 0; fleet.charAt(q) == n && k < 100; k++) {
								if (b.charAt(k) == '.' && Math.abs(q % 10 - k % 10) < 2 && Math.abs(q / 10 - k / 10) < 2) {
									b = put(b, k, 'o');
								}
							}
						}
						for (int k = 0; k < 100; k++) {
							if (fleet.charAt(k) == n) {
								b = put(b, k, n);
							}
						}
						if (++s.score[who] == FLEET.length) {
							s.win = who;
						}
					}
				}
				s.board = who == 0 ? b + s.board.substring(100) : s.board.substring(0, 100) + b;
			}
			case "reversi" -> {
				List<Integer> l = i < 0 || i > 63 ? List.of() : flips(s.board, who, i);
				if (l.isEmpty()) {
					return false;
				}
				List<Integer> last = new ArrayList<>(List.of(i));
				last.addAll(l);
				for (int k : last) {
					s.board = put(s.board, k, me);
				}
				s.last = last;
				s.score = new int[] {count(s.board, '0'), count(s.board, '1')};
				if (canFlip(s.board, 1 - who)) {
					s.turn = 1 - who;
				} else if (!canFlip(s.board, who)) {
					s.win = s.score[0] == s.score[1] ? 2 : s.score[0] > s.score[1] ? 0 : 1;
				}
			}
			case "checkers" -> {
				String[] p = mv.split("-");
				int f = number(p[0]), t = p.length == 2 ? number(p[1]) : -1;
				if (draughts(s.board, who, s.ep).stream().noneMatch(m -> m[0] == f && m[1] == t)) {
					return false;
				}
				char c = s.board.charAt(f);
				boolean jump = Math.abs((t >> 3) - (f >> 3)) == 2, man = c == 'a' || c == 'b', up = man && (who == 1 ? t > 55 : t < 8);
				s.board = put(put(s.board, t, up ? Character.toUpperCase(c) : c), f, '.');
				if (jump) {
					s.board = put(s.board, (f + t) / 2, '.');
					s.score[who]++;
				}
				s.last = jump ? List.of(f, t, (f + t) / 2) : List.of(f, t);
				s.quiet = jump || man ? 0 : s.quiet + 1;
				s.ep = -1;
				if (jump && !up && !draughts(s.board, who, t).isEmpty()) {
					s.ep = t;
				} else {
					s.turn = 1 - who;
					if (draughts(s.board, 1 - who, -1).isEmpty()) {
						s.win = who;
					} else if (s.quiet >= 60) {
						s.win = 2;
					}
				}
			}
			case "mill" -> {
				if (!mill(s, who).contains(mv)) {
					return false;
				}
				boolean mill = false;
				if (mv.charAt(0) == 'x') {
					int k = Integer.parseInt(mv.substring(1));
					s.board = put(s.board, k, '.');
					s.last = List.of(k);
					s.score[who]++;
					s.ep = -1;
					s.quiet = 0;
				} else {
					String[] p = mv.split("-");
					int t = number(p[p.length - 1]);
					if (p.length == 2) {
						s.board = put(s.board, number(p[0]), '.');
						s.last = List.of(number(p[0]), t);
					} else {
						s.castle = put(s.castle, who, (char) (s.castle.charAt(who) - 1));
						s.last = List.of(t);
					}
					s.board = put(s.board, t, me);
					s.quiet++;
					mill = inMill(s.board, t) && s.board.indexOf(his) >= 0;
				}
				if (mill) {
					s.ep = 1;
				} else {
					s.turn = 1 - who;
					if (s.castle.charAt(1 - who) == '0' && count(s.board, his) < 3 || mill(s, 1 - who).isEmpty()) {
						s.win = who;
					} else if (s.quiet >= 80) {
						s.win = 2;
					}
				}
			}
			case "dots" -> {
				if (i < 0 || i > 59 || s.board.charAt(i) != '.') {
					return false;
				}
				s.board = put(s.board, i, me);
				List<Integer> last = new ArrayList<>(List.of(i));
				for (int n = 0; n < 25; n++) {
					if (s.board.charAt(60 + n) == '.' && box(s.board, n)) {
						s.board = put(s.board, 60 + n, me);
						last.add(60 + n);
						s.score[who]++;
					}
				}
				s.last = last;
				if (s.score[0] + s.score[1] == 25) {
					s.win = s.score[0] > s.score[1] ? 0 : 1;
				} else if (last.size() == 1) {
					s.turn = 1 - who;
				}
			}
			default -> {
				if (i < 0 || i > 168 || s.board.charAt(i) != '.') {
					return false;
				}
				s.board = put(s.board, i, me);
				s.last = List.of(i);
				List<Integer> l = five(s.board, i);
				if (l != null) {
					s.line = l;
					s.win = who;
				} else if (s.board.indexOf('.') < 0) {
					s.win = 2;
				} else {
					s.turn = 1 - who;
				}
			}
		}
		return true;
	}

	// ---------- Computer ----------

	static List<String> options(GameRules.State s, int who) {
		List<String> out = new ArrayList<>();
		switch (s.kind) {
			case "reversi" -> {
				for (int i = 0; i < 64; i++) {
					if (!flips(s.board, who, i).isEmpty()) {
						out.add(String.valueOf(i));
					}
				}
			}
			case "checkers" -> draughts(s.board, who, s.ep).forEach(m -> out.add(m[0] + "-" + m[1]));
			case "mill" -> out.addAll(mill(s, who));
			case "dots" -> {
				for (int i = 0; i < 60; i++) {
					if (s.board.charAt(i) == '.') {
						out.add(String.valueOf(i));
					}
				}
			}
			default -> {
				for (int i = 0; i < 169; i++) {
					if (s.board.charAt(i) == '.') {
						out.add(String.valueOf(i));
					}
				}
			}
		}
		return out;
	}

	/** level 0 leicht, 1 normal, 2 schwer. Schaut nur auf das, was ein Spieler auch sehen wuerde. */
	static String think(GameRules.State s, int who, int level) {
		switch (s.kind) {
			case "ships" -> {
				return s.turn == 2 ? randomFleet() : String.valueOf(aim(s.board.substring(who * 100, who * 100 + 100), level));
			}
			case "five" -> {
				return String.valueOf(stone(s.board, who, level));
			}
			case "dots" -> {
				return dots(s, who, level);
			}
			default -> {
				List<String> all = options(s, who);
				if (all.size() == 1) {
					return all.get(0);
				}
				if (level == 0 && GameRules.RND.nextFloat() < 0.35f) {
					return all.get(GameRules.RND.nextInt(all.size()));
				}
				long end = System.nanoTime() + (level == 2 ? 900_000_000L : 250_000_000L);
				String best = all.get(0);
				for (int depth = 1; depth <= (level == 0 ? 1 : level == 1 ? 3 : 12); depth++) {
					double top = -1e9;
					String pick = null;
					Map<String, Double> value = new HashMap<>();
					for (String m : all) {
						GameRules.State n = copy(s);
						move(n, who, m);
						double v = search(n, who, depth - 1, top - 0.3, 1e9, end) + GameRules.RND.nextDouble() * 0.25;
						value.put(m, v);
						if (v > top) {
							top = v;
							pick = m;
						}
						if (System.nanoTime() > end) {
							break;
						}
					}
					if (System.nanoTime() > end && depth > 1) {
						break;
					}
					best = pick;
					all = new ArrayList<>(all);
					all.sort((a, b) -> Double.compare(value.getOrDefault(b, -1e9), value.getOrDefault(a, -1e9)));
					if (Math.abs(top) > 500) {
						break;
					}
				}
				return best;
			}
		}
	}

	private static GameRules.State copy(GameRules.State s) {
		GameRules.State n = s.copy();
		n.score = s.score.clone();
		return n;
	}

	/** Wert fuer who; wer dran ist, steht im Stand (man kann mehrmals dran sein). */
	private static double search(GameRules.State s, int who, int depth, double lo, double hi, long end) {
		if (s.win != -1) {
			return s.win == 2 ? 0 : s.win == who ? 1000 + depth : -1000 - depth;
		}
		if (depth <= 0 && s.ep < 0 || System.nanoTime() > end) {
			return value(s, who);
		}
		boolean mine = s.turn == who;
		double best = mine ? -1e9 : 1e9;
		for (String m : options(s, s.turn)) {
			GameRules.State n = copy(s);
			move(n, s.turn, m);
			double v = search(n, who, depth - 1, lo, hi, end);
			if (mine) {
				best = Math.max(best, v);
				lo = Math.max(lo, v);
			} else {
				best = Math.min(best, v);
				hi = Math.min(hi, v);
			}
			if (lo >= hi) {
				break;
			}
		}
		return best;
	}

	private static double value(GameRules.State s, int who) {
		double v = 0;
		String b = s.board;
		switch (s.kind) {
			case "reversi" -> {
				for (int i = 0; i < 64; i++) {
					if (b.charAt(i) != '.') {
						int x = Math.min(i % 8, 7 - i % 8), y = Math.min(i >> 3, 7 - (i >> 3));
						double w = x + y == 0 ? 25 : x + y == 1 || x == 1 && y == 1 ? -5 : x == 0 || y == 0 ? 3 : 0.2;
						v += b.charAt(i) == '0' + who ? w : -w;
					}
				}
				v += (options(s, who).size() - options(s, 1 - who).size()) * 1.2;
				if (s.score[0] + s.score[1] > 52) {
					v += (s.score[who] - s.score[1 - who]) * 2;
				}
			}
			case "checkers" -> {
				for (int i = 0; i < 64; i++) {
					char c = b.charAt(i);
					if (c != '.') {
						boolean a = c == 'a' || c == 'A', king = c < 'a';
						double w = king ? 1.9 + (3.5 - Math.abs(i % 8 - 3.5)) * 0.03 : 1 + (a ? 7 - (i >> 3) : i >> 3) * 0.03;
						v += a == (who == 0) ? w : -w;
					}
				}
			}
			default -> {
				v = (count(b, (char) ('0' + who)) - count(b, (char) ('1' - who)) + (s.castle.charAt(who) - s.castle.charAt(1 - who))) * 5;
				for (int[] m : MILLS) {
					int a = 0, h = 0;
					for (int i : m) {
						a += b.charAt(i) == '0' + who ? 1 : 0;
						h += b.charAt(i) == '1' - who ? 1 : 0;
					}
					v += h == 0 && a > 1 ? a == 3 ? 1.5 : 1 : a == 0 && h > 1 ? h == 3 ? -1.5 : -1 : 0;
				}
			}
		}
		return v;
	}

	/** Fuenf in einer Reihe: Wert eines Feldes aus eigenen und fremden Reihen. */
	private static int stone(String b, int who, int level) {
		if (b.equals(".".repeat(169))) {
			return 84;
		}
		double[] own = {0, 2, 14, 110, 9000}, foe = {0, 1.6, 11, 85, 4000};
		double top = -1;
		int best = 84;
		for (int i = 0; i < 169; i++) {
			if (b.charAt(i) != '.') {
				continue;
			}
			double v = 0;
			for (int[] d : new int[][] {{1, 0}, {0, 1}, {1, 1}, {-1, 1}}) {
				for (int k = -4; k <= 0; k++) { // alle Fuenfer-Fenster durch dieses Feld
					int me = 0, his = 0;
					boolean ok = true;
					for (int q = 0; q < 5; q++) {
						int x = i % 13 + d[0] * (k + q), y = i / 13 + d[1] * (k + q);
						if (x < 0 || x > 12 || y < 0 || y > 12) {
							ok = false;
							break;
						}
						char c = b.charAt(y * 13 + x);
						me += c == '0' + who ? 1 : 0;
						his += c == '1' - who ? 1 : 0;
					}
					if (ok && his == 0) {
						v += own[me];
					} else if (ok && me == 0) {
						v += foe[his] * (level == 0 ? 0.35 : 1);
					}
				}
			}
			v *= 1 + GameRules.RND.nextDouble() * (level == 0 ? 0.9 : level == 1 ? 0.25 : 0.03);
			if (v > top) {
				top = v;
				best = i;
			}
		}
		return best;
	}

	/** Schiffe: auf ein getroffenes Schiff weiter schiessen, sonst dorthin, wo am meisten hineinpasst. */
	private static int aim(String b, int level) {
		boolean[] sunk = new boolean[5];
		for (int n = 0; n < 5; n++) {
			sunk[n] = b.indexOf('0' + n) >= 0;
		}
		boolean hit = b.indexOf('x') >= 0;
		double[] w = new double[100];
		for (int n = 0; n < 5; n++) {
			for (int at = 0; !sunk[n] && at < 200; at++) {
				boolean h = at < 100, ok = (h ? at % 10 : at % 100 / 10) + FLEET[n] <= 10;
				int on = 0;
				for (int j = 0; ok && j < FLEET[n]; j++) {
					char c = b.charAt(at % 100 + (h ? j : j * 10));
					ok = c == '.' || c == 'x';
					on += c == 'x' ? 1 : 0;
				}
				for (int j = 0; ok && (!hit || on > 0) && j < FLEET[n]; j++) {
					w[at % 100 + (h ? j : j * 10)] += hit ? on * on * 10 : 1;
				}
			}
		}
		double top = -1;
		int best = b.indexOf('.');
		for (int i = 0; i < 100; i++) {
			if (b.charAt(i) == '.') {
				double v = level == 0 && !hit ? GameRules.RND.nextDouble() : w[i] * (1 + GameRules.RND.nextDouble() * (level == 2 ? 0.05 : 0.9));
				if (v > top) {
					top = v;
					best = i;
				}
			}
		}
		return best;
	}

	private static int sides(String b, int n) {
		int x = n % 5, y = n / 5;
		return (b.charAt(n) != '.' ? 1 : 0) + (b.charAt(n + 5) != '.' ? 1 : 0) + (b.charAt(30 + y * 6 + x) != '.' ? 1 : 0) + (b.charAt(31 + y * 6 + x) != '.' ? 1 : 0);
	}

	/** Kaesekaestchen: Kasten zumachen, sonst nichts verschenken, sonst das Kleinste hergeben. */
	private static String dots(GameRules.State s, int who, int level) {
		List<String> close = new ArrayList<>(), safe = new ArrayList<>(), all = options(s, who);
		for (String m : all) {
			String b = put(s.board, Integer.parseInt(m), 'e');
			boolean shut = false, gift = false;
			for (int n = 0; n < 25; n++) {
				if (s.board.charAt(60 + n) == '.') {
					shut |= sides(b, n) == 4;
					gift |= sides(b, n) == 3 && sides(s.board, n) != 3;
				}
			}
			if (shut) {
				close.add(m);
			} else if (!gift) {
				safe.add(m);
			}
		}
		if (level == 0 && GameRules.RND.nextFloat() < 0.3f) {
			return all.get(GameRules.RND.nextInt(all.size()));
		}
		if (!close.isEmpty()) {
			return close.get(GameRules.RND.nextInt(close.size()));
		}
		if (!safe.isEmpty()) {
			return safe.get(GameRules.RND.nextInt(safe.size()));
		}
		int least = 99;
		String best = all.get(0);
		for (String m : level == 2 ? all : all.subList(0, Math.min(3, all.size()))) { // wie viele Kaesten bekommt der andere danach?
			GameRules.State n = copy(s);
			move(n, who, m);
			int got = 0;
			for (boolean more = true; more && n.win == -1; ) {
				more = false;
				for (int i = 0; i < 60 && !more; i++) {
					if (n.board.charAt(i) == '.') {
						GameRules.State t = copy(n);
						move(t, 1 - who, String.valueOf(i));
						if (t.score[1 - who] > n.score[1 - who]) {
							got += t.score[1 - who] - n.score[1 - who];
							n = t;
							more = true;
						}
					}
				}
			}
			if (got < least) {
				least = got;
				best = m;
			}
		}
		return best;
	}

	static String text(GameRules.State s) {
		return s.kind + " " + s.board + " " + s.deck + " " + s.turn + " " + s.win + " " + s.ep + " " + s.castle + " " + Arrays.toString(s.score) + " " + s.line + " " + s.last + " " + s.quiet;
	}
}
