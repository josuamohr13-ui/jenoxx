package dev.jenoxx.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.ProfileKeyPair;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.Signature;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Verbindung zum JenoXx Friend Server: Freunde, Anfragen, Gruppen, Chats, Welt-Einladungen.
 * Laeuft in einem eigenen Thread; Anmeldung mit dem Minecraft-Konto (wie bei einem normalen Server).
 * Standard ist der JenoXx-Cloud-Server (WebSocket, Adresse kommt beim Bauen in friend_server.txt);
 * eigene Server gehen weiter mit host:port (TCP) oder ws(s)://...
 */
public final class FriendClient {
	// ---- Daten vom Server (per Gson aus SYNC) ----
	public static final class Friend {
		public String name = "";
		public boolean online;
		public String where = "";
		public String host = "";
		public int hostMode;
		public boolean invites, messages;
	}

	public static final class Member {
		public String name = "";
		public boolean online;
	}

	public static final class Group {
		public String id = "", name = "", owner = "";
		public List<Member> members = new ArrayList<>();
		public List<String> invited = new ArrayList<>();
	}

	public static final class GroupInvite {
		public String id = "", name = "", owner = "";
		public int size;
	}

	public static final class State {
		public String me = "";
		public List<Friend> friends = new ArrayList<>();
		public List<String> sent = new ArrayList<>();
		public List<String> requests = new ArrayList<>();
		public List<Group> groups = new ArrayList<>();
		public List<GroupInvite> groupInvites = new ArrayList<>();
	}

	public record Message(String from, long time, String text) {}

	public record WorldInvite(String from, String address, long time) {}

	private static final Gson GSON = new Gson();
	private static volatile State state = new State();
	private static volatile String status = "Not connected";
	private static volatile boolean connected;
	private static final Map<String, List<Message>> CHATS = new HashMap<>();
	private static final Map<String, Integer> UNREAD = new HashMap<>();
	public static final List<WorldInvite> INVITES = new ArrayList<>();
	/** Gerade geoeffnete Unterhaltung (dort gibt es keine "ungelesen"-Zaehlung). */
	public static volatile String openConv = "";

	private static Thread thread;
	private static volatile PrintWriter out;
	private static volatile Socket socket;
	private static volatile WebSocket webSocket;
	/** Wird fertig, sobald die WebSocket-Verbindung weg ist. */
	private static volatile CompletableFuture<Void> wsClosed;
	/** Letzte Nachricht vom Server (die Verbindung kann still sterben, z. B. nach Standby oder WLAN-Wechsel). */
	private static volatile long lastReceived;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	/** Sendet der Reihe nach im Hintergrund - das Spiel wartet nie auf das Internet. */
	private static final ExecutorService SENDER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-Friends-Send");
		t.setDaemon(true);
		return t;
	});
	private static final String BUILT_IN = readBuiltIn();
	private static String lastStatus = "";
	private static volatile String lastError = "";
	private static String lastPrivacy = "";
	private static long lastPing;
	private static String connectedTo = "";

	private FriendClient() {}

	// ---- Server-Adresse ----

	private static String readBuiltIn() {
		try (var in = FriendClient.class.getResourceAsStream("/assets/jenoxxclient/friend_server.txt")) {
			if (in == null) {
				return "";
			}
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
				line = line.trim();
				if (!line.isEmpty() && !line.startsWith("#")) {
					return line;
				}
			}
		} catch (Exception ignored) {
			// keine eingebaute Adresse
		}
		return "";
	}

	/** Einstellung; leer, "auto" oder die alte Vorgabe localhost:25600 = eingebauter JenoXx-Server. */
	public static String serverAddress() {
		String s = Settings.FR_SERVER.getText().trim();
		if (s.isEmpty() || s.equalsIgnoreCase("auto") || s.equals("localhost:25600")) {
			s = BUILT_IN;
		}
		return s;
	}

	/** ws(s)://host ohne Pfad, wenn der Server WebSocket spricht (sonst null = alter TCP-Server, kein Relay). */
	public static String serverBase() {
		String s = serverAddress();
		if (s.startsWith("https://")) {
			s = "wss://" + s.substring(8);
		} else if (s.startsWith("http://")) {
			s = "ws://" + s.substring(7);
		}
		if (!s.startsWith("ws://") && !s.startsWith("wss://")) {
			return null;
		}
		s = s.replaceAll("/+$", "");
		if (s.endsWith("/friends")) {
			s = s.substring(0, s.length() - "/friends".length());
		}
		return s;
	}

	/** Kurzform fuer die Anzeige. */
	public static String serverLabel() {
		String s = serverAddress();
		if (s.isEmpty()) {
			return "not set up";
		}
		return s.replaceFirst("^[a-z]+://", "").replaceAll("/.*$", "");
	}

	public static void requestRelay() { send("RELAY"); }

	public static State state() { return state; }
	public static String status() { return status; }
	public static boolean connected() { return connected; }

	public static int unread() {
		synchronized (CHATS) {
			int n = 0;
			for (int v : UNREAD.values()) {
				n += v;
			}
			return n + state.requests.size() + state.groupInvites.size() + Share.offers().size();
		}
	}

	public static int unread(String conv) {
		synchronized (CHATS) {
			return UNREAD.getOrDefault(conv, 0);
		}
	}

	public static List<Message> chat(String conv) {
		synchronized (CHATS) {
			return new ArrayList<>(CHATS.getOrDefault(conv, List.of()));
		}
	}

	public static void markRead(String conv) {
		synchronized (CHATS) {
			UNREAD.remove(conv);
		}
	}

	/** Unterhaltungs-ID mit einem Freund (wie auf dem Server). */
	public static String friendConv(String other) {
		String a = state.me.toLowerCase(java.util.Locale.ROOT);
		String b = other.toLowerCase(java.util.Locale.ROOT);
		return "f:" + (a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a);
	}

	// ---- Senden ----

	static String b64(String s) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
	}

	static String unb64(String s) {
		return new String(Base64.getUrlDecoder().decode(s), StandardCharsets.UTF_8);
	}

	public static void send(String... parts) {
		WebSocket ws = webSocket;
		if (ws != null) {
			String msg = String.join("\t", parts);
			SENDER.execute(() -> {
				if (ws != webSocket) {
					return; // inzwischen neu verbunden
				}
				try {
					ws.sendText(msg, true).get(10, TimeUnit.SECONDS);
				} catch (Exception e) {
					dropWs(ws); // Verbindung weg - der Lese-Thread verbindet neu
				}
			});
			return;
		}
		PrintWriter w = out;
		if (w != null) {
			synchronized (FriendClient.class) {
				w.println(String.join("\t", parts));
			}
		}
	}

	/** Tote Verbindung beenden, damit neu verbunden wird. */
	private static void dropWs(WebSocket ws) {
		if (ws != null && ws == webSocket) {
			CompletableFuture<Void> c = wsClosed;
			ws.abort();
			if (c != null) {
				c.complete(null);
			}
		}
	}

	public static void addFriend(String name) { send("FREQ", name.trim()); }
	public static void accept(String name) { send("FACCEPT", name); }
	public static void deny(String name) { send("FDENY", name); }
	public static void cancel(String name) { send("FCANCEL", name); }
	public static void remove(String name) { send("FREMOVE", name); }
	public static void message(String name, String text) { send("MSG", name, b64(text)); }
	public static void groupMessage(String id, String text) { send("GMSG", id, b64(text)); }
	public static void createGroup(String name) { send("GCREATE", b64(name)); }
	public static void inviteToGroup(String id, String name) { send("GINVITE", id, name); }
	public static void acceptGroup(String id) { send("GACCEPT", id); }
	public static void denyGroup(String id) { send("GDENY", id); }
	public static void leaveGroup(String id) { send("GLEAVE", id); }
	public static void kick(String id, String name) { send("GKICK", id, name); }
	public static void inviteToWorld(String name) { send("WINVITE", name); }

	public static void history(String conv) {
		if (conv.startsWith("g:")) {
			send("HISTORY", conv);
		} else {
			String[] p = conv.substring(2).split("\\|");
			String me = state.me.toLowerCase(java.util.Locale.ROOT);
			send("HISTORY", p[0].equals(me) && p.length > 1 ? p[1] : p[0]);
		}
	}

	// ---- Verbindung ----

	/** Jeden Tick: verbinden / trennen, Status und Privatsphaere senden, Ping. */
	public static void tick(Minecraft mc) {
		boolean want = Settings.FR_ON.bool();
		String addr = serverAddress();
		if (want && connected && !addr.equals(connectedTo)) {
			disconnect(); // Adresse geaendert
		}
		if (!want) {
			if (thread != null) {
				disconnect();
			}
			status = "Friends are turned off in Settings";
			return;
		}
		if (thread == null || !thread.isAlive()) {
			thread = new Thread(FriendClient::loop, "JenoXx-Friends");
			thread.setDaemon(true);
			thread.start();
		}
		if (!connected) {
			return;
		}
		String privacy = bit(Settings.FR_SHOW_SERVER) + bit(Settings.FR_INVITES) + bit(Settings.FR_MESSAGES)
				+ bit(Settings.FR_REQUESTS) + bit(Settings.FR_GROUPS) + bit(Settings.FR_INVISIBLE) + bit(Settings.FR_MSG_ALL);
		if (!privacy.equals(lastPrivacy)) {
			lastPrivacy = privacy;
			send("PRIVACY", privacy);
		}
		String where = where(mc);
		String host = HostWorld.active() ? HostWorld.address() : "";
		int mode = HostWorld.active() ? (HostWorld.publicMode() ? 1 : 2) : 0;
		String st = where + "|" + host + "|" + mode;
		if (!st.equals(lastStatus)) {
			lastStatus = st;
			send("STATUS", b64(where), b64(host), String.valueOf(mode));
		}
		if (webSocket != null && System.currentTimeMillis() - lastReceived > 95_000) {
			dropWs(webSocket); // drei Pings ohne Antwort
			return;
		}
		if (System.currentTimeMillis() - lastPing > 30_000) {
			lastPing = System.currentTimeMillis();
			send("PING");
			RelayTunnel.ping();
		}
		queryJenoXxUsers(mc);
		if (webSocket != null) {
			String cos = Cosmetics.localCode();
			if (!cos.equals(lastCosSent)) {
				lastCosSent = cos;
				send("COS", cos);
			}
		}
	}

	// ---------- Cosmetics & Emotes fuer andere JenoXx-Spieler ----------

	private static volatile String lastCosSent = null;

	/** Eigener Ping an die JenoXx-Spieler in der Naehe (bzw. nur an Freunde). */
	public static void sendPing(String dim, double x, double y, double z, int entityId, String label, int lifeSec, int rgb,
								boolean friendsOnly) {
		if (connected && webSocket != null) {
			send("MARK", dim, String.format(java.util.Locale.ROOT, "%.2f", x), String.format(java.util.Locale.ROOT, "%.2f", y),
					String.format(java.util.Locale.ROOT, "%.2f", z), String.valueOf(entityId), b64(label), String.valueOf(lifeSec),
					Integer.toHexString(rgb & 0xFFFFFF), friendsOnly ? "1" : "0");
		}
	}

	/** Ist der Spieler in meiner Freundesliste? */
	public static boolean isFriend(String name) {
		for (Friend f : state.friends) {
			if (f.name.equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}

	/** Duo-Emote: Einladung / Zusage / Abbruch an einen Spieler in der Naehe. */
	public static void sendDuo(String name, String action, String kind) {
		if (connected && webSocket != null) {
			send("DUO", name, action, kind);
		}
	}

	/** Eigenes Emote an die JenoXx-Spieler in der Naehe ("" = beendet). */
	public static void sendEmote(String id) {
		if (connected && webSocket != null) {
			send("EMOTE", id);
		}
	}

	// ---------- Wer nutzt JenoXx? (Icon vor dem Namensschild) ----------

	private static final java.util.Set<String> JX_USERS = java.util.concurrent.ConcurrentHashMap.newKeySet();
	private static long lastWho;
	private static String lastWhoNames = "";

	/** Fragt alle 5 s (bzw. sofort bei neuen Spielern in der Naehe) beim Cloud-Server nach, wer davon JenoXx nutzt. */
	private static void queryJenoXxUsers(Minecraft mc) {
		if (webSocket == null || mc.level == null || mc.player == null) {
			return;
		}
		java.util.TreeSet<String> names = new java.util.TreeSet<>();
		String me = mc.player.getName().getString();
		for (var p : mc.level.players()) {
			String n = p.getName().getString();
			if (!n.equalsIgnoreCase(me) && n.matches("[A-Za-z0-9_]{1,16}")) {
				names.add(n);
			}
			if (names.size() >= 200) {
				break;
			}
		}
		String joined = String.join(",", names);
		long now = System.currentTimeMillis();
		if (joined.isEmpty() || (joined.equals(lastWhoNames) && now - lastWho < 5_000) || now - lastWho < 1_000) {
			return;
		}
		lastWho = now;
		lastWhoNames = joined;
		send("WHO", joined);
	}

	/** Spieler in der Naehe, die gerade JenoXx nutzen. */
	static List<String> near() {
		return new ArrayList<>(JX_USERS);
	}

	/** Spielt dieser Spieler in meiner Naehe mit JenoXx? */
	static boolean usesJenoXx(String name) {
		return JX_USERS.contains(name);
	}

	/** Steht im Text (Namensschild) der Name eines Spielers, der gerade JenoXx nutzt? */
	public static boolean jenoxxUserIn(String text) {
		if (!connected) {
			return false;
		}
		for (String n : JX_USERS) {
			int i = text.indexOf(n);
			while (i >= 0) {
				boolean before = i == 0 || !isNameChar(text.charAt(i - 1));
				int end = i + n.length();
				boolean after = end >= text.length() || !isNameChar(text.charAt(end));
				if (before && after) {
					return true;
				}
				i = text.indexOf(n, i + 1);
			}
		}
		return false;
	}

	private static boolean isNameChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}

	private static String bit(Setting s) {
		return s.bool() ? "1" : "0";
	}

	private static String where(Minecraft mc) {
		if (mc.level == null) {
			return "In the menu";
		}
		if (HostWorld.active()) {
			return "Hosting a world";
		}
		if (mc.hasSingleplayerServer()) {
			return "Singleplayer";
		}
		var server = mc.getCurrentServer();
		if (server == null) {
			return "On a server";
		}
		// Adressen, mit denen Freunde nichts anfangen koennen
		return server.isRealm() ? "On a Realm" : server.isLan() ? "On a LAN world" : server.ip.startsWith("127.") ? "In a friend's world" : server.ip;
	}

	/** Anderes Konto: neu anmelden (die Verbindung wird im naechsten Tick wieder aufgebaut). */
	static void relogin() {
		disconnect();
		state = new State();
	}

	private static void disconnect() {
		connected = false;
		WebSocket w = webSocket;
		if (w != null) {
			w.abort();
		}
		Socket s = socket;
		if (s != null) {
			try {
				s.close();
			} catch (Exception ignored) {
				// egal
			}
		}
		Thread t = thread;
		thread = null;
		if (t != null) {
			t.interrupt();
		}
	}

	private static void loop() {
		while (Settings.FR_ON.bool() && Thread.currentThread() == thread) {
			String addr = serverAddress();
			try {
				if (addr.isEmpty()) {
					status = "Friend server is not set up yet";
				} else if (serverBase() != null) {
					runWs(addr, serverBase());
				} else {
					run(addr);
				}
			} catch (Exception e) {
				status = "Friend server not reachable (" + serverLabel() + ")";
			}
			connected = false;
			out = null;
			try {
				Thread.sleep(10_000);
			} catch (InterruptedException e) {
				return;
			}
		}
	}

	/** JenoXx-Cloud-Server: gleiches Protokoll wie ueber TCP, aber als WebSocket (geht durch jede Firewall). */
	private static void runWs(String addr, String base) throws Exception {
		status = "Connecting to the friend server...";
		CompletableFuture<Void> closed = new CompletableFuture<>();
		wsClosed = closed;
		lastReceived = System.currentTimeMillis();
		WebSocket ws = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(8))
				.buildAsync(URI.create(base + "/friends"), new WebSocket.Listener() {
					private final StringBuilder buf = new StringBuilder();

					@Override
					public void onOpen(WebSocket w) {
						w.request(1);
					}

					@Override
					public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
						lastReceived = System.currentTimeMillis();
						buf.append(data);
						if (last) {
							String msg = buf.toString();
							buf.setLength(0);
							for (String line : msg.split("\n")) {
								if (!line.isEmpty()) {
									try {
										handle(line.split("\t", -1), addr);
									} catch (Exception ignored) {
										// kaputte Zeile ignorieren
									}
								}
							}
						}
						w.request(1);
						return null;
					}

					@Override
					public CompletionStage<?> onClose(WebSocket w, int code, String reason) {
						closed.complete(null);
						return null;
					}

					@Override
					public void onError(WebSocket w, Throwable error) {
						closed.complete(null);
					}
				}).get(15, TimeUnit.SECONDS);
		webSocket = ws;
		try {
			Minecraft mc = Minecraft.getInstance();
			send("HELLO", mc.getUser().getName(), String.valueOf(mc.getUser().getProfileId()), "2");
			closed.get();
		} finally {
			webSocket = null;
			ws.abort();
			connected = false;
			lastStatus = "";
			lastPrivacy = "";
		}
	}

	private static void run(String addr) throws Exception {
		String host = addr;
		int port = 25600;
		int c = addr.lastIndexOf(':');
		if (c > 0) {
			host = addr.substring(0, c);
			port = Integer.parseInt(addr.substring(c + 1));
		}
		status = "Connecting to " + addr + "...";
		try (Socket s = new Socket()) {
			socket = s;
			s.connect(new InetSocketAddress(host, port), 6000);
			s.setSoTimeout(120_000);
			BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
			out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
			Minecraft mc = Minecraft.getInstance();
			send("HELLO", mc.getUser().getName(), String.valueOf(mc.getUser().getProfileId()), "1");
			String line;
			while ((line = in.readLine()) != null) {
				handle(line.split("\t", -1), addr);
			}
		} finally {
			socket = null;
			connected = false;
			lastStatus = "";
			lastPrivacy = "";
		}
	}

	/**
	 * Anmeldung ohne Mojang-Anfrage des Servers: signiert die Challenge mit dem Spieler-Schluessel, den Mojang
	 * jedem echten Konto ausstellt (wie fuer signierten Chat), und schickt Mojangs Zertifikat und die von Mojang
	 * signierten Profil-Daten mit. Der Server prueft alles mit Mojangs oeffentlichen Schluesseln.
	 * null, wenn kein Schluessel verfuegbar ist (z. B. Offline-/Dev-Konto).
	 */
	private static String[] keyAuth(String challenge) {
		try {
			Minecraft mc = Minecraft.getInstance();
			Optional<ProfileKeyPair> kp = mc.getProfileKeyPairManager().prepareKeyPair().get(15, TimeUnit.SECONDS);
			if (kp.isEmpty()) {
				return null;
			}
			String uuid = mc.getUser().getProfileId().toString().replace("-", "");
			HttpResponse<String> r = HTTP.send(
					HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid + "?unsigned=false"))
							.timeout(Duration.ofSeconds(10)).build(),
					HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) {
				return null;
			}
			String texValue = null;
			String texSig = null;
			for (var e : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("properties")) {
				JsonObject o = e.getAsJsonObject();
				if ("textures".equals(o.get("name").getAsString()) && o.has("signature")) {
					texValue = o.get("value").getAsString();
					texSig = o.get("signature").getAsString();
				}
			}
			if (texValue == null) {
				return null;
			}
			var data = kp.get().publicKey().data();
			Signature sig = Signature.getInstance("SHA256withRSA");
			sig.initSign(kp.get().privateKey());
			sig.update(("JenoXx-Friends:" + challenge).getBytes(StandardCharsets.UTF_8));
			Base64.Encoder b = Base64.getEncoder();
			return new String[] {"AUTH_KEY", uuid, b.encodeToString(data.key().getEncoded()), String.valueOf(data.expiresAt().toEpochMilli()),
					b.encodeToString(data.keySignature()), b.encodeToString(sig.sign()), texValue, texSig};
		} catch (Exception e) {
			return null;
		}
	}

	private static void handle(String[] p, String addr) {
		Minecraft mc = Minecraft.getInstance();
		switch (p[0]) {
			case "CHALLENGE" -> {
				boolean serverOffline = p.length > 2 && p[2].equals("offline");
				boolean ok = false;
				if (!serverOffline) {
					// Cloud-Server: Mojang sperrt dessen Anfragen, daher Beweis mit dem Mojang-Spieler-Schluessel
					String[] keyAuth = webSocket != null ? keyAuth(p[1]) : null;
					if (keyAuth != null) {
						send(keyAuth);
						return;
					}
					try {
						// beweist dem Server ueber Mojang, dass wir wirklich dieses Konto sind (Token bleibt bei Mojang)
						mc.getMinecraftSessionService().joinServer(mc.getUser().getProfileId(), mc.getUser().getAccessToken(), p[1]);
						ok = true;
					} catch (Exception e) {
						status = "Login failed - you need a real Minecraft account (dev accounts only work on --offline servers)";
					}
				}
				send(ok ? "AUTH" : "AUTH_OFFLINE");
			}
			case "WELCOME" -> {
				connected = true;
				lastError = "";
				lastCosSent = null; // nach (Neu-)Verbindung eigene Cosmetics erneut melden
				connectedTo = addr;
				Hooks.friends = true;
				status = "Connected as " + unb64(p[1]);
				Plus.onConnected();
			}
			case "SYNC" -> {
				State s = GSON.fromJson(p[1], State.class);
				if (s != null) {
					State old = state;
					state = s;
					for (Friend f : s.friends) {
						for (Friend o : old.friends) {
							if (!o.name.equals(f.name)) {
								continue;
							}
							if (!o.online && f.online) {
								notify("Friend online", f.name + " joined the game", f.name, FriendToasts.GREEN,
										Component.literal(f.name + " is now online."), false);
							} else if (o.online && !f.online) {
								notify("Friend offline", f.name + " left the game", f.name, FriendToasts.GREY,
										Component.literal(f.name + " is now offline."), false);
							} else if (f.online && !String.valueOf(o.where).equals(String.valueOf(f.where))) {
								String now = f.where == null ? "" : f.where;
								String was = o.where == null ? "" : o.where;
								String text = now.isEmpty() ? f.name + " left " + was : f.name + " joined " + now;
								notify(now.isEmpty() ? "Left a server" : "Joined a server", text, f.name, FriendToasts.BLUE,
										Component.literal(text + "."), false);
							}
						}
					}
				}
			}
			case "CHAT" -> {
				JsonObject o = JsonParser.parseString(p[1]).getAsJsonObject();
				String conv = o.get("conv").getAsString();
				Message m = new Message(o.get("from").getAsString(), o.get("time").getAsLong(), o.get("text").getAsString());
				synchronized (CHATS) {
					CHATS.computeIfAbsent(conv, k -> new ArrayList<>()).add(m);
					boolean mine = m.from().equalsIgnoreCase(state.me);
					if (!mine && !conv.equals(openConv)) {
						UNREAD.merge(conv, 1, Integer::sum);
					}
				}
				if (!m.from().equalsIgnoreCase(state.me) && !conv.equals(openConv)) {
					String where = conv.startsWith("g:") ? groupName(conv.substring(2)) + " · " : "";
					notify(where + m.from(), m.text(), m.from(), FriendToasts.BLUE,
							Component.literal(where + m.from() + ": ").withStyle(ChatFormatting.AQUA)
							.append(Component.literal(m.text()).withStyle(ChatFormatting.WHITE)), true);
				}
			}
			case "HIST" -> {
				JsonObject o = JsonParser.parseString(p[1]).getAsJsonObject();
				String conv = o.get("conv").getAsString();
				List<Message> list = new ArrayList<>();
				for (var e : o.getAsJsonArray("messages")) {
					JsonObject m = e.getAsJsonObject();
					list.add(new Message(m.get("from").getAsString(), m.get("time").getAsLong(), m.get("text").getAsString()));
				}
				synchronized (CHATS) {
					CHATS.put(conv, list);
				}
			}
			case "WINVITE" -> {
				JsonObject o = JsonParser.parseString(p[1]).getAsJsonObject();
				String from = o.get("from").getAsString();
				String address = o.get("address").getAsString();
				synchronized (INVITES) {
					INVITES.removeIf(i -> i.from().equals(from));
					INVITES.add(new WorldInvite(from, address, System.currentTimeMillis()));
				}
				Component join = Component.literal(" [Join]").withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN).withBold(true)
						.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/jenoxx-join " + address)));
				notify("World invite", from + " invited you - open Friends to join", from, FriendToasts.GOLD,
						Component.literal(from + " invited you to their world.").append(join), true);
			}
			// Alles, was Spiel-Zustand, Texturen oder den Chat anfasst, gehoert in den Haupt-Thread
			case "JXCOS" -> mc.execute(() -> Cosmetics.setRemote(p.length > 1 ? p[1] : ""));
			case "JXEXTRA" -> mc.execute(() -> Plus.onExtra(p.length > 1 ? p[1] : "{}"));
			case "PERKS" -> mc.execute(() -> Plus.onPerks(p.length > 1 ? p[1] : "{}"));
			case "PLAYER" -> GiftPage.onPlayer(p[1]);
			case "GIFT" -> mc.execute(() -> GiftPage.onGifts(p[1]));
			case "CREATORS" -> mc.execute(() -> Creators.onList(p.length > 1 ? p[1] : "[]"));
			case "WISHES" -> mc.execute(() -> Creators.onWishes(p.length > 1 ? p[1] : "[]"));
			case "ROLES" -> mc.execute(() -> Roles.onList(p.length > 1 ? p[1] : "[]"));
			case "TOKEN" -> Plus.onToken(p.length > 1 ? p[1] : "", p.length > 2 ? p[2] : "");
			case "MARK" -> {
				if (p.length > 1) {
					mc.execute(() -> Pings.onRemote(p[1], p));
				}
			}
			case "DUO" -> {
				if (p.length > 3) {
					mc.execute(() -> DuoEmotes.onRemote(p[1], p[2], p[3]));
				}
			}
			case "EMOTE" -> {
				if (p.length > 1) {
					mc.execute(() -> Emotes.onRemote(p[1], p.length > 2 ? p[2] : ""));
				}
			}
			case "JXUSERS" -> {
				JX_USERS.clear();
				for (String n : p.length > 1 ? p[1].split(",") : new String[0]) {
					if (!n.isEmpty()) {
						JX_USERS.add(n);
					}
				}
			}
			case "NOTICE" -> {
				mc.execute(() -> TvRoom.heard(unb64(p[1]), false));
				notify(Component.literal(unb64(p[1])), true);
			}
			case "WEBLOGIN" -> mc.execute(() -> WebLogin.onAsk(p));
			case "WEBDONE" -> mc.execute(() -> WebLogin.onDone(p.length > 1 ? p[1] : ""));
			case "GAMEST" -> mc.execute(() -> Games.onState(p[1], p.length > 2 ? p[2] : ""));
			case "GAMEINV" -> mc.execute(() -> Games.onInvite(p[1], p[2], p[3]));
			case "TOGROOM" -> mc.execute(() -> TvRoom.onRoom(p[1]));
			case "TOGINV" -> mc.execute(() -> TvRoom.onInvite(p[1], p[2], p[3]));
			case "TOGSTATE" -> mc.execute(() -> TvRoom.onState(p[1]));
			case "TOGHI" -> mc.execute(TvRoom::onHi);
			case "TOGASK" -> mc.execute(() -> TvRoom.onAsk(p[2]));
			case "SHARED" -> mc.execute(() -> Share.onShared(p));
			case "SHAREID" -> mc.execute(() -> SharePack.onId(p));
			case "SHAREANS" -> mc.execute(() -> Share.onAnswer(p));
			case "RELAYCODE" -> HostWorld.onRelayCode(p[1]);
			case "ERROR" -> {
				String msg = unb64(p[1]);
				if (!connected) {
					status = msg;
					if (msg.equals(lastError)) {
						return;
					}
					lastError = msg;
				}
				SharePack.onError(msg);
				mc.execute(() -> TvRoom.heard(msg, true));
				notify("JenoXx Friends", msg, "!", FriendToasts.RED, Component.literal(msg).withStyle(ChatFormatting.RED), false);
			}
			default -> {
				// PONG und Unbekanntes
			}
		}
	}

	public static String groupName(String id) {
		for (Group g : state.groups) {
			if (g.id.equals(id)) {
				return g.name;
			}
		}
		return "Group";
	}

	static void notify(Component text, boolean sound) {
		notify("JenoXx Friends", text.getString(), "!", FriendToasts.BLUE, text, sound);
	}

	/** Meldung: als kleines Fenster oben rechts und/oder im Chat (Einstellung "Friend notifications"). */
	static void notify(String title, String text, String who, int color, Component chat, boolean sound) {
		Minecraft mc = Minecraft.getInstance();
		int where = Settings.FR_CHAT.get(); // 0 = oben rechts, 1 = Chat, 2 = beides
		if (where != 1 && Settings.FR_TOASTS.bool()) {
			FriendToasts.show(title, text, who, color);
		}
		mc.execute(() -> {
			if (mc.player != null && where != 0) {
				mc.player.displayClientMessage(Component.literal("[JenoXx Friends] ").withStyle(ChatFormatting.BLUE).append(chat), false);
			}
			if (sound && Settings.FR_SOUND.bool()) {
				mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.6F, 0.6F));
			}
		});
	}
}
