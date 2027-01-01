package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Zusammen schauen: ein Raum mit einem Gastgeber. Ueber den JenoXx-Server gehen nur Seite, Stelle und Pause, nie Bild oder Ton. */
final class TvRoom {
	private static String id = "", host = "";
	private static boolean mine, free;
	private static List<String> who = List.of();
	/** Wer eingeladen wird, sobald der Raum offen ist. */
	private static final List<String> TO_INVITE = new ArrayList<>();
	/** Schon eingeladen (Haken in der Liste). */
	static final java.util.Set<String> ASKED = new java.util.HashSet<>();
	/** Letzte Antwort vom Server auf etwas, das ich hier getan habe. */
	private static String answer = "";
	private static boolean bad;
	private static long answerAt, didAt, invitedAt;
	/** Letzte Einladung. */
	private static String invId = "", invFrom = "", invUrl = "", invTitle = "";
	private static String sentUrl = "";
	private static boolean sentOn;
	private static double sentPos;
	private static long sentAt, askAt;
	private static int ticks;

	private TvRoom() {}

	static boolean open() {
		return !id.isEmpty();
	}

	static boolean mine() {
		return mine;
	}

	static boolean free() {
		return free;
	}

	static String host() {
		return host;
	}

	static List<String> who() {
		return who;
	}

	/** Darf ich gerade Pause druecken, spulen und eine andere Seite oeffnen? */
	static boolean steer() {
		return !open() || mine || free;
	}

	// ---------- Seite ohne persoenliche Zusaetze ----------

	/** Nur das, was man braucht, um dasselbe zu sehen: keine Konto-, Such- oder Werbe-Zusaetze. Leer = wird nicht geteilt. */
	static String clean(String url) {
		try {
			URI u = URI.create(url);
			String h = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT).replaceFirst("^(www|m)\\.", ""), p = u.getPath() == null ? "/" : u.getPath();
			if (!"https".equals(u.getScheme()) || h.isEmpty()) {
				return "";
			}
			if (h.equals("youtu.be")) {
				return "https://www.youtube.com/watch?v=" + p.substring(1);
			}
			if (h.equals("youtube.com") || h.equals("music.youtube.com")) {
				String base = h.equals("youtube.com") ? "https://www.youtube.com" : "https://music.youtube.com";
				String v = param(u.getRawQuery(), "v");
				return !v.isEmpty() ? base + "/watch?v=" + v : p.matches("/(shorts|live)/.+") ? base + p : "";
			}
			if (h.equals("open.spotify.com")) {
				return p.matches("(/intl-[a-z]+)?/(track|episode)/.+") ? "https://" + h + p.replaceFirst("^/intl-[a-z]+", "") : "";
			}
			if (p.matches("/?(settings|account|login|messages|inbox|wallet|profile)(/.*)?")) {
				return "";
			}
			return "https://" + u.getHost() + p;
		} catch (RuntimeException e) {
			return "";
		}
	}

	private static String param(String q, String name) {
		if (q != null) {
			for (String s : q.split("&")) {
				if (s.startsWith(name + "=")) {
					return s.substring(name.length() + 1).replaceAll("[^A-Za-z0-9_-]", "");
				}
			}
		}
		return "";
	}

	private static String json(Tv.Now n) {
		JsonObject o = new JsonObject();
		o.addProperty("u", clean(n.url()));
		o.addProperty("t", Tv.title());
		o.addProperty("p", Math.round(Tv.position() * 10) / 10.0);
		o.addProperty("d", n.dur());
		o.addProperty("on", n.on() ? 1 : 0);
		return FriendClient.b64(o.toString());
	}

	// ---------- was ich tue ----------

	static void invite(String name) {
		if (!FriendClient.connected()) {
			say("Turn on JenoXx Friends to watch with others.", true);
			return;
		}
		if (!TO_INVITE.contains(name)) {
			TO_INVITE.add(name);
			ASKED.add(name);
		}
		didAt = System.currentTimeMillis();
		if (!open()) {
			FriendClient.send("TOG", "open", json(Tv.now()));
		} else {
			next();
		}
	}

	/** Eine Einladung nach der anderen: der Server nimmt hoechstens alle 1,5 Sekunden eine. */
	private static void next() {
		long t = System.currentTimeMillis();
		if (open() && !TO_INVITE.isEmpty() && t - invitedAt > 1700) {
			invitedAt = didAt = t;
			FriendClient.send("TOG", "invite", TO_INVITE.remove(0));
		}
	}

	private static void say(String s, boolean error) {
		answer = s;
		bad = error;
		answerAt = System.currentTimeMillis();
		if (error) {
			ASKED.clear();
		}
	}

	/** Fehler oder Hinweis vom Server: gehoert er zu dem, was ich hier gerade getan habe, steht er auch im Fenster. */
	static void heard(String s, boolean error) {
		if (System.currentTimeMillis() - didAt < 4000 || s.endsWith(" joined you.") || s.endsWith(" does not want to join right now.")) {
			say(s, error);
		}
	}

	static String answer() {
		return System.currentTimeMillis() - answerAt < 9000 ? answer : "";
	}

	static boolean bad() {
		return bad;
	}

	/** Test-Versionen haben einen eigenen Server: dort sind nur andere Test-Versionen. */
	static boolean testServer() {
		return FriendClient.serverAddress().contains("client-test.");
	}

	static void setFree(boolean on) {
		FriendClient.send("TOG", "free", on ? "1" : "0");
	}

	static void kick(String name) {
		FriendClient.send("TOG", "kick", name);
	}

	static void makeHost(String name) {
		FriendClient.send("TOG", "host", name);
	}

	static void leave() {
		if (open()) {
			FriendClient.send("TOG", "leave");
		}
		reset();
	}

	private static void reset() {
		id = "";
		host = "";
		mine = false;
		free = false;
		who = List.of();
		sentUrl = "";
		ASKED.clear();
	}

	/** Gast hat etwas geaendert (Pause, Stelle, andere Seite): der Gastgeber bekommt es als Wunsch. */
	static void ask(String url, double pos, boolean on) {
		if (open() && !mine && free) {
			JsonObject o = new JsonObject();
			o.addProperty("u", clean(url));
			o.addProperty("p", pos);
			o.addProperty("on", on ? 1 : 0);
			FriendClient.send("TOG", "ask", FriendClient.b64(o.toString()));
			askAt = System.currentTimeMillis();
		}
	}

	static void tick(Minecraft mc) {
		ticks++;
		if (ticks % 5 == 0) {
			next();
		}
		if (open() && !FriendClient.connected() && ticks % 100 == 0) {
			reset();
		}
		if (!open() || !mine || who.size() < 2 && TO_INVITE.isEmpty() || !Tv.running() || ticks % 5 != 0) {
			return;
		}
		Tv.Now n = Tv.now();
		String url = clean(n.url());
		if (url.isEmpty() || !n.media() || !Tv.status.isEmpty()) { // bei mir gestoppt: bei den anderen laeuft es weiter
			return; // Startseite, Suche, Einstellungen: geht niemanden etwas an
		}
		long t = System.currentTimeMillis();
		double expected = sentOn ? sentPos + (t - sentAt) / 1000.0 : sentPos;
		if (!url.equals(sentUrl) || n.on() != sentOn || n.dur() > 0 && Math.abs(Tv.position() - expected) > 1 || t - sentAt > 8000) {
			state();
		}
	}

	private static void state() {
		Tv.Now n = Tv.now();
		sentUrl = clean(n.url());
		sentOn = n.on();
		sentPos = Tv.position();
		sentAt = System.currentTimeMillis();
		FriendClient.send("TOG", "state", json(n));
	}

	// ---------- was vom Server kommt (Spiel-Faden) ----------

	static void onRoom(String s) {
		if (s.equals("-")) {
			boolean was = open() && !mine;
			reset();
			if (was) {
				Tv.want(new Tv.Now("", "", false, 0, 0, false, false));
			}
			return;
		}
		JsonObject o = JsonParser.parseString(FriendClient.unb64(s)).getAsJsonObject();
		id = o.get("id").getAsString();
		host = o.get("host").getAsString();
		mine = o.get("mine").getAsBoolean();
		free = o.get("free").getAsBoolean();
		List<String> l = new ArrayList<>();
		o.getAsJsonArray("who").forEach(e -> l.add(e.getAsString()));
		who = List.copyOf(l);
		ASKED.removeAll(l);
		next();
	}

	static Tv.Now parse(String s) {
		JsonObject o = JsonParser.parseString(FriendClient.unb64(s)).getAsJsonObject();
		String u = o.has("u") ? o.get("u").getAsString() : "";
		return new Tv.Now(u.startsWith("https://") ? u : "", o.has("t") ? o.get("t").getAsString() : "", true, o.has("p") ? o.get("p").getAsDouble() : 0,
				o.has("d") ? o.get("d").getAsDouble() : 0, o.has("on") && o.get("on").getAsInt() == 1, false);
	}

	static void onState(String s) {
		if (open() && !mine && System.currentTimeMillis() - askAt > 700) {
			Tv.want(parse(s));
		}
	}

	/** Jemand ist dazugekommen: sofort die genaue Stelle. */
	static void onHi() {
		if (mine && !clean(Tv.now().url()).isEmpty()) {
			state();
		}
	}

	static void onAsk(String s) {
		if (mine && free) {
			Tv.remote(parse(s));
		}
	}

	static void onInvite(String room, String from, String s) {
		if (!Settings.TV_INVITES.bool()) {
			FriendClient.send("TOG", "no", room);
			return;
		}
		Tv.Now n = parse(s);
		invId = room;
		invFrom = from;
		invUrl = n.url();
		invTitle = n.title();
		SharePopup.ask(from, from + (listens(invUrl) ? " wants to listen with you" : " wants to watch with you"), (invTitle.isEmpty() ? "" : invTitle + "  -  ") + (invUrl.isEmpty() ? "Watch Together" : Tv.site(invUrl)),
				"Join", TvRoom::join, () -> FriendClient.send("TOG", "no", room));
	}

	static boolean listens(String url) {
		return url.contains("spotify.com") || url.contains("music.youtube.com") || url.contains("soundcloud.com");
	}

	private static void join() {
		Settings.TV.enabled = true;
		if (open()) {
			reset();
		}
		FriendClient.send("TOG", "join", invId);
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.gui.setScreen(TvScreen.joined())); // man sieht sofort, dass es losgeht, und kann im Bild gleich auf alles antworten
	}
}
