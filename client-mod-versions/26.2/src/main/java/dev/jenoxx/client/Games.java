package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Mini Games: das laufende Spiel (ueber den JenoXx-Server oder gegen den Computer), Einladungen und Zuege. */
final class Games {
	/** Laufendes Spiel oder null. Bei Memory steht in deck nur, was man sehen darf. */
	static GameRules.State now;
	static int me;
	static String[] names = {"", ""};
	static boolean computer;
	/** Ab wann Quick Draw gruen wird (System.nanoTime) und wann die Runde kam. */
	static long goAt;
	static long changed;
	private static int goRound;
	private static String id = "";
	/** Hinweis im Spiel-Fenster, z. B. dass der andere weg ist. */
	static String note = "";

	private static GameRules.State full;
	private static final Map<Integer, Character> SEEN = new HashMap<>();
	private static CompletableFuture<String> thinking;
	private static long thinkAt;
	private static int first;

	private Games() {}

	static boolean running() {
		return now != null;
	}

	static boolean myTurn() {
		return now != null && now.win == -1 && (now.turn == me || now.turn == 2 && now.pick[me].isEmpty());
	}

	// ---------- Einladen ----------

	static void invite(String name, String kind) {
		FriendClient.send("PLAY", "invite", name, kind);
	}

	static void onInvite(String gid, String from, String kind) {
		if (!Settings.GAMES.enabled || !Settings.MG_INVITES.bool()) {
			FriendClient.send("PLAY", "no", gid);
			return;
		}
		SharePopup.ask(from, from + " wants to play", GameRules.title(kind), "Play", () -> {
			leave();
			FriendClient.send("PLAY", "join", gid);
		}, () -> FriendClient.send("PLAY", "no", gid));
	}

	// ---------- Stand vom Server ----------

	static void onState(String raw, String left) {
		Minecraft mc = Minecraft.getInstance();
		if (raw.equals("-")) {
			if (!computer && now != null) {
				if (!left.isEmpty()) {
					note = left + " left the game.";
					if (!(mc.gui.screen() instanceof GameScreen)) {
						FriendClient.notify(net.minecraft.network.chat.Component.literal(note), true);
					}
				}
				now = null;
				id = "";
			}
			return;
		}
		JsonObject o;
		try {
			o = JsonParser.parseString(FriendClient.unb64(raw)).getAsJsonObject();
		} catch (RuntimeException e) {
			return;
		}
		GameRules.State s = new GameRules.State();
		s.kind = o.get("k").getAsString();
		s.board = o.get("b").getAsString();
		if (s.kind.equals("memory")) {
			String[] p = s.board.split("\\|");
			s.deck = p[0].toUpperCase(java.util.Locale.ROOT);
			s.board = p[1];
		}
		s.turn = o.get("t").getAsInt();
		s.win = o.get("w").getAsInt();
		s.score = ints(o.getAsJsonArray("s")).stream().mapToInt(i -> i).toArray();
		s.wins = ints(o.getAsJsonArray("wins")).stream().mapToInt(i -> i).toArray();
		s.line = ints(o.getAsJsonArray("line"));
		s.last = ints(o.getAsJsonArray("last"));
		me = o.get("me").getAsInt();
		names = new String[] {o.getAsJsonArray("names").get(0).getAsString(), o.getAsJsonArray("names").get(1).getAsString()};
		if (o.has("prev")) {
			s.prev = new String[] {text(o.getAsJsonArray("prev").get(0)), text(o.getAsJsonArray("prev").get(1))};
			s.pick[me] = text(o.get("mine"));
			s.pick[1 - me] = o.get("other").getAsInt() == 1 ? "?" : "";
			s.round = o.get("n").getAsInt();
			s.delay = o.get("d").getAsInt();
		}
		if (o.has("white")) {
			s.castle = o.get("c").getAsString();
			s.ep = o.get("e").getAsInt();
			s.white = o.get("white").getAsInt();
		}
		boolean fresh = !id.equals(o.get("id").getAsString());
		id = o.get("id").getAsString();
		computer = false;
		note = "";
		show(s, fresh);
		if (fresh) {
			mc.gui.setScreen(new GameScreen(null));
		} else if (!(mc.gui.screen() instanceof GameScreen) && myTurn()) {
			FriendClient.notify(net.minecraft.network.chat.Component.literal(GameRules.title(s.kind) + ": your turn against " + names[1 - me]), true);
		}
	}

	private static String text(JsonElement e) {
		String s = e.getAsString();
		return s.equals("-1") ? "" : s;
	}

	private static List<Integer> ints(JsonArray a) {
		List<Integer> l = new ArrayList<>();
		a.forEach(e -> l.add(e.getAsInt()));
		return l;
	}

	private static void show(GameRules.State s, boolean fresh) {
		GameRules.State old = fresh ? null : now;
		now = s;
		changed = System.currentTimeMillis();
		if (s.kind.equals("quick") && (fresh || old == null || goRound != s.round || old.win != -1 && s.win == -1)) {
			goRound = s.round;
			goAt = System.nanoTime() + s.delay * 1_000_000L;
		}
		if (old == null || !old.board.equals(s.board) || old.last.size() != s.last.size() || old.round != s.round) {
			if (s.kind.equals("ships") && s.win == -1 && s.last.size() == 2) {
				char p = s.board.charAt((s.last.get(1) == me ? 200 : 100) + s.last.get(0));
				sound(p == 'o' ? SoundEvents.GENERIC_SPLASH : SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, p == 'o' ? 1.2f : 0.7f);
				return;
			}
			sound(s.win == -1 || s.win == 2 ? SoundEvents.UI_BUTTON_CLICK.value() : s.win == me ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BASS.value(), s.win == -1 ? 1.5f : 1);
		}
	}

	static void sound(net.minecraft.sounds.SoundEvent e, float pitch) {
		if (Settings.MG_SOUND.bool()) {
			Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(e, pitch, 0.35f));
		}
	}

	// ---------- Zuege ----------

	static void move(String mv) {
		if (now == null) {
			return;
		}
		if (computer) {
			if (GameRules.move(full, me, mv)) {
				after();
			}
		} else {
			FriendClient.send("PLAY", "move", mv);
		}
	}

	static void again() {
		if (computer) {
			int[] wins = full.wins;
			first = 1 - first;
			full = GameRules.start(full.kind, first);
			full.wins = wins;
			SEEN.clear();
			thinking = null;
			publish(true);
		} else {
			FriendClient.send("PLAY", "again");
		}
	}

	static void leave() {
		if (now != null && !computer) {
			FriendClient.send("PLAY", "quit");
		}
		now = null;
		full = null;
		thinking = null;
		id = "";
		note = "";
	}

	// ---------- gegen den Computer ----------

	static void solo(String kind) {
		leave();
		computer = true;
		me = 0;
		first = 0;
		names = new String[] {Minecraft.getInstance().getUser().getName(), "Computer"};
		SEEN.clear();
		full = GameRules.start(kind, 0);
		publish(true);
		Minecraft.getInstance().gui.setScreen(new GameScreen(null));
	}

	private static void after() {
		if (full.win == 0 || full.win == 1) {
			full.wins[full.win]++;
		}
		if (full.kind.equals("memory")) { // er merkt sich nicht alles
			for (int i : full.last) {
				if (GameRules.RND.nextFloat() < 0.3f + 0.3f * Settings.MG_LEVEL.get()) {
					SEEN.put(i, full.deck.charAt(i));
				}
			}
		}
		publish(false);
	}

	private static void publish(boolean fresh) {
		GameRules.State s = full.copy();
		s.score = full.score.clone();
		s.wins = full.wins.clone();
		s.line = List.copyOf(full.line);
		s.last = List.copyOf(full.last);
		s.round = full.round;
		s.delay = full.delay;
		s.pick = new String[] {full.pick[0], full.pick[1].isEmpty() ? "" : "?"};
		s.prev = full.prev.clone();
		StringBuilder d = new StringBuilder();
		for (int i = 0; i < full.deck.length(); i++) {
			d.append(full.board.charAt(i) != '.' || full.last.contains(i) ? full.deck.charAt(i) : '?');
		}
		s.deck = d.toString();
		if (s.kind.equals("ships")) { // nur das, was der Spieler sehen darf
			s.board = GameRules2.view(full, 0);
			s.deck = "";
		}
		show(s, fresh);
		thinkAt = System.currentTimeMillis() + (full.kind.equals("memory") ? 1100 : full.kind.equals("ships") ? 800 : 450);
	}

	static void tick() {
		if (!computer || full == null || full.win != -1) {
			return;
		}
		boolean his = full.turn == 1 || full.turn == 2 && full.pick[1].isEmpty() && !full.pick[0].isEmpty();
		if (!his || System.currentTimeMillis() < thinkAt) {
			return;
		}
		if (thinking == null) {
			GameRules.State s = full;
			Map<Integer, Character> seen = new HashMap<>(SEEN);
			int level = Settings.MG_LEVEL.get();
			thinking = CompletableFuture.supplyAsync(() -> GameRules.think(s, 1, seen, level));
		} else if (thinking.isDone()) {
			String mv = thinking.isCompletedExceptionally() ? "giveup" : thinking.join();
			thinking = null;
			if (GameRules.move(full, 1, mv)) {
				after();
			}
		}
	}
}
