package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Wo spielen meine Freunde gerade? Offene Welten und Server von JenoXx-Freunden stehen als normale Eintraege in der
 * Server-Liste. Zeigt nur, was ein Freund teilt.
 */
public final class FriendGames {
	/** locked = Welt nur mit Einladung (die Adresse kennt dann nur, wer eingeladen ist). */
	record Game(String title, String address, boolean world, boolean locked, List<String> who) {
		String key() {
			return world ? "world:" + who.get(0) : address;
		}
	}

	static final class Info {
		volatile ServerPreview.Result result;
		volatile long at;
		ServerPreview.Result shown;
		ResourceLocation icon;
	}

	private static final Map<String, Info> INFO = new HashMap<>();
	private static final Map<String, Long> ASKED = new HashMap<>();

	private FriendGames() {}

	// ---------- Was gibt es gerade ----------

	static List<Game> list() {
		List<Game> out = new ArrayList<>();
		Map<String, Game> servers = new java.util.TreeMap<>();
		for (FriendClient.Friend f : FriendClient.state().friends) {
			if (!f.online) {
				continue;
			}
			if (!f.host.isEmpty() || f.hostMode == 2) {
				out.add(new Game(f.name + "'s world", f.host, true, f.host.isEmpty(), List.of(f.name)));
			} else if (joinable(f.where)) {
				String a = clean(f.where);
				servers.computeIfAbsent(a, k -> new Game(k, k, false, false, new ArrayList<>())).who().add(f.name);
			}
		}
		List<Game> s = new ArrayList<>(servers.values());
		s.sort((a, b) -> b.who().size() - a.who().size());
		out.addAll(s);
		return out;
	}

	private static String clean(String a) {
		String s = a.trim().toLowerCase(Locale.ROOT);
		return s.endsWith(":25565") ? s.substring(0, s.length() - 6) : s;
	}

	/** Ist das die Adresse eines Servers, auf den man auch selbst kommt (kein Text wie "Singleplayer", kein Heimnetz)? */
	static boolean joinable(String where) {
		String a = where == null ? "" : clean(where);
		if (!a.matches("[a-z0-9_.-]+\\.[a-z0-9-]+(:\\d{1,5})?|\\[[0-9a-f:]+](:\\d{1,5})?")) {
			return false;
		}
		return !a.matches("(127|10)\\..*|192\\.168\\..*|172\\.(1[6-9]|2\\d|3[01])\\..*|169\\.254\\..*|0\\..*|.*\\.local(:\\d+)?|\\[(::1|fe80|f[cd]).*");
	}

	/** Spiele ich schon dort? */
	private static boolean here(Game g) {
		var s = Minecraft.getInstance().getCurrentServer();
		return !g.world() && Minecraft.getInstance().level != null && s != null && clean(s.ip).equals(g.address());
	}

	static void join(Game g) {
		if (g.locked()) {
			String who = g.who().get(0);
			if (asked(who) == 0) {
				ASKED.put(who, System.currentTimeMillis());
				FriendClient.message(who, "Can I join your world?");
			}
			return;
		}
		if (g.world()) {
			HostWorld.join(g.address());
		} else {
			HostWorld.joinServer(g.address());
		}
	}

	private static long asked(String who) {
		Long t = ASKED.get(who);
		return t == null || System.currentTimeMillis() - t > 60_000 ? 0 : t;
	}

	static Info info(String address) {
		Info i = INFO.computeIfAbsent(address, k -> new Info());
		if (System.currentTimeMillis() - i.at > 45_000) {
			i.at = System.currentTimeMillis();
			Thread t = new Thread(() -> i.result = ServerPreview.ask(address), "JenoXx-FriendServer");
			t.setDaemon(true);
			t.start();
		}
		if (i.shown != i.result) {
			i.shown = i.result;
			if (i.shown.icon() != null && i.icon == null) {
				i.icon = ServerPreview.texture(i.shown.icon());
			}
		}
		return i;
	}

	static String action(Game g) {
		return here(g) ? "Here" : !g.locked() ? "Join" : asked(g.who().get(0)) != 0 ? "Asked" : "Ask";
	}

	// ---------- In der normalen Server-Liste ----------

	/** Vom Mixin in die Server-Liste eingebaut: Eintraege neu aufstellen. */
	public interface Entries {
		void jenoxx$refresh();
	}

	/** So erkennt der Knopf "Beitreten" die Eintraege von Freunden. */
	static final String MARK = "jenoxx-friend:";
	private static List<FriendEntry> shown = List.of();
	private static String state = "";
	private static long checked;

	private static String state(List<Game> l) {
		return Settings.CL_FRIEND_GAMES.bool() ? l.toString() : "";
	}

	/** Die eigenen Server und dahinter alles, wo gerade Freunde spielen. */
	public static List<Object> withFriends(JoinMultiplayerScreen on, List<Object> own) {
		List<Object> out = new ArrayList<>(own);
		try {
			List<Game> all = list();
			state = state(all);
			List<FriendEntry> now = new ArrayList<>();
			if (Settings.CL_FRIEND_GAMES.bool()) {
				for (Game a : all) { // schon gezeigte Eintraege bleiben dieselben, sonst geht die Auswahl verloren
					FriendEntry e = shown.stream().filter(f -> f.on == on && f.game.key().equals(a.key())).findFirst().orElse(null);
					if (e == null) {
						e = new FriendEntry(on, a);
					}
					e.game = a;
					now.add(e);
				}
			}
			shown = now;
			out.addAll(now);
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Friends in the server list: {}", e.toString());
		}
		return out;
	}

	/** Kommt oder geht ein Freund, aendert sich die offene Liste von selbst. */
	static void tick(Screen s) {
		long now = System.currentTimeMillis();
		if (!(s instanceof JoinMultiplayerScreen) || now - checked < 500) {
			return;
		}
		checked = now;
		if (!state(list()).equals(state)) {
			for (var c : s.children()) {
				if (c instanceof Entries e) {
					e.jenoxx$refresh();
				}
			}
		}
	}

	/** true = war ein Eintrag von Freunden, JenoXx kuemmert sich. */
	public static boolean takeJoin(String address) {
		if (address == null || !address.startsWith(MARK)) {
			return false;
		}
		for (FriendEntry e : shown) {
			if (address.equals(MARK + e.game.key())) {
				join(e.game);
				break;
			}
		}
		return true;
	}
}
