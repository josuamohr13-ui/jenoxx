package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Streamer Utils:
 * - erkennt OBS / Streamlabs (laeuft das Programm?) und die Plattform aus den OBS-Einstellungen (Twitch, YouTube, Kick)
 * - Streamer-Modus: blendet Koordinaten und Server-IP aus, solange gestreamt wird (oder immer)
 * - HUD: LIVE-Anzeige mit Plattform und Stream-Zeit, Twitch-Chat im Spiel und Alerts (Subs, Raids, Bits, neue Chatter)
 * Der Twitch-Chat wird anonym gelesen (ohne Login, wie ein Zuschauer, der nicht angemeldet ist).
 */
public final class Streamer {
	private static final Set<String> STREAM_APPS = Set.of("obs64.exe", "obs32.exe", "obs.exe", "obs",
			"streamlabs obs.exe", "streamlabs desktop.exe", "twitchstudio.exe", "xsplit.core.exe");

	private static volatile boolean obsRunning;
	private static volatile Instant obsSince;
	private static volatile String platform = "";
	private static long lastScan;
	private static Instant timerStart;

	private record ChatLine(String name, int color, String text) {}

	private record Alert(String title, String text, int color, long created) {}

	private static final Deque<ChatLine> CHAT = new ConcurrentLinkedDeque<>();
	private static final Deque<Alert> ALERTS = new ConcurrentLinkedDeque<>();
	private static volatile WebSocket twitch;
	private static volatile String twitchChannel = "";
	private static volatile String twitchStatus = "";
	private static long lastConnectTry;

	private Streamer() {}

	// ---------- Zustand ----------

	/** Wird gerade (vermutlich) gestreamt? */
	public static boolean live() {
		return obsRunning;
	}

	/** Streamer-Modus aktiv (Aus / wenn OBS laeuft / immer)? */
	public static boolean streamerMode() {
		if (!Settings.STREAMER.enabled) {
			return false;
		}
		return switch (Settings.ST_MODE.get()) {
			case 2 -> true;
			case 1 -> obsRunning;
			default -> false;
		};
	}

	public static boolean hideCoords() {
		return streamerMode() && Settings.ST_HIDE_COORDS.bool();
	}

	public static boolean hideIp() {
		return streamerMode() && Settings.ST_HIDE_IP.bool();
	}

	private static String platformName() {
		return switch (Settings.ST_PLATFORM.get()) {
			case 1 -> "Twitch";
			case 2 -> "YouTube";
			case 3 -> "Kick";
			default -> platform.isEmpty() ? "OBS" : platform;
		};
	}

	public static void resetTimer() {
		timerStart = Instant.now();
	}

	// ---------- Jeden Tick ----------

	public static void tick(Minecraft mc) {
		if (!Settings.STREAMER.enabled) {
			disconnectTwitch();
			return;
		}
		long now = System.currentTimeMillis();
		if (now - lastScan > 5000) {
			lastScan = now;
			Thread t = new Thread(Streamer::scan, "JenoXx-Streamer");
			t.setDaemon(true);
			t.start();
		}
		String ch = Settings.ST_CHANNEL.getText().trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
		if (!ch.equals(twitchChannel)) {
			disconnectTwitch();
			twitchChannel = ch;
			CHAT.clear();
		}
		if (!ch.isEmpty() && twitch == null && now - lastConnectTry > 10_000) {
			lastConnectTry = now;
			connectTwitch(ch);
		}
		long keep = 6000;
		ALERTS.removeIf(a -> now - a.created() > keep);
	}

	/** Laeuft OBS o. ae.? Seit wann? Welche Plattform ist in OBS eingestellt? (im Hintergrund) */
	private static void scan() {
		Optional<Instant> since = Optional.empty();
		boolean found = false;
		try {
			for (ProcessHandle ph : (Iterable<ProcessHandle>) ProcessHandle.allProcesses()::iterator) {
				Optional<String> cmd = ph.info().command();
				if (cmd.isEmpty()) {
					continue;
				}
				String exe = Path.of(cmd.get()).getFileName().toString().toLowerCase(Locale.ROOT);
				if (STREAM_APPS.contains(exe)) {
					found = true;
					Optional<Instant> st = ph.info().startInstant();
					if (st.isPresent() && (since.isEmpty() || st.get().isBefore(since.get()))) {
						since = st;
					}
				}
			}
		} catch (RuntimeException ignored) {
			// Prozessliste nicht lesbar
		}
		if (found && !obsRunning) {
			timerStart = since.orElse(Instant.now());
		}
		obsRunning = found;
		obsSince = since.orElse(null);
		if (found) {
			platform = obsPlatform();
		}
	}

	/**
	 * Plattform aus den OBS-Einstellungen (service.json des zuletzt benutzten Profils). Gelesen wird nur der
	 * Name des Dienstes - der Stream-Schluessel in derselben Datei wird nicht verwendet.
	 */
	private static String obsPlatform() {
		String appData = System.getenv("APPDATA");
		if (appData == null) {
			return "";
		}
		Path profiles = Path.of(appData, "obs-studio", "basic", "profiles");
		try (var dirs = Files.list(profiles)) {
			Path newest = null;
			long t = 0;
			for (Path d : (Iterable<Path>) dirs::iterator) {
				Path f = d.resolve("service.json");
				if (Files.isRegularFile(f) && Files.getLastModifiedTime(f).toMillis() > t) {
					t = Files.getLastModifiedTime(f).toMillis();
					newest = f;
				}
			}
			if (newest == null) {
				return "";
			}
			JsonObject root = JsonParser.parseString(Files.readString(newest)).getAsJsonObject();
			String service = root.has("settings") && root.getAsJsonObject("settings").has("service")
					? root.getAsJsonObject("settings").get("service").getAsString().toLowerCase(Locale.ROOT) : "";
			if (service.contains("twitch")) {
				return "Twitch";
			}
			if (service.contains("youtube")) {
				return "YouTube";
			}
			if (service.contains("kick")) {
				return "Kick";
			}
			return service.isEmpty() ? "" : "Live";
		} catch (Exception e) {
			return "";
		}
	}

	// ---------- Twitch-Chat (anonym) ----------

	private static void disconnectTwitch() {
		WebSocket ws = twitch;
		twitch = null;
		if (ws != null) {
			ws.abort();
		}
	}

	private static void connectTwitch(String channel) {
		twitchStatus = "Connecting to Twitch chat...";
		HttpClient.newHttpClient().newWebSocketBuilder().connectTimeout(Duration.ofSeconds(8))
				.buildAsync(URI.create("wss://irc-ws.chat.twitch.tv:443"), new WebSocket.Listener() {
					private final StringBuilder buf = new StringBuilder();

					@Override
					public void onOpen(WebSocket w) {
						twitch = w;
						w.sendText("CAP REQ :twitch.tv/tags twitch.tv/commands\r\n", true);
						w.sendText("PASS SCHMOOPIIE\r\n", true);
						w.sendText("NICK justinfan" + (10000 + (int) (Math.random() * 80000)) + "\r\n", true);
						w.sendText("JOIN #" + channel + "\r\n", true);
						twitchStatus = "Twitch chat: #" + channel;
						w.request(1);
					}

					@Override
					public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
						buf.append(data);
						if (last) {
							for (String line : buf.toString().split("\r\n")) {
								if (!line.isEmpty()) {
									handleIrc(w, line);
								}
							}
							buf.setLength(0);
						}
						w.request(1);
						return null;
					}

					@Override
					public CompletionStage<?> onClose(WebSocket w, int code, String reason) {
						if (twitch == w) {
							twitch = null;
						}
						twitchStatus = "Twitch chat disconnected - retrying";
						return CompletableFuture.completedFuture(null);
					}

					@Override
					public void onError(WebSocket w, Throwable error) {
						if (twitch == w) {
							twitch = null;
						}
						twitchStatus = "Twitch chat not reachable - retrying";
					}
				});
	}

	/** IRC-Zeile: "@tags :prefix COMMAND #channel :text" */
	static void handleIrc(WebSocket w, String line) {
		if (line.startsWith("PING")) {
			w.sendText("PONG :tmi.twitch.tv\r\n", true);
			return;
		}
		Map<String, String> tags = new HashMap<>();
		String rest = line;
		if (rest.startsWith("@")) {
			int sp = rest.indexOf(' ');
			for (String kv : rest.substring(1, sp).split(";")) {
				int eq = kv.indexOf('=');
				if (eq > 0) {
					tags.put(kv.substring(0, eq), unescape(kv.substring(eq + 1)));
				}
			}
			rest = rest.substring(sp + 1);
		}
		String[] parts = rest.split(" ", 4);
		if (parts.length < 3) {
			return;
		}
		String cmd = parts[1];
		String text = parts.length > 3 && parts[3].startsWith(":") ? parts[3].substring(1) : "";
		String name = tags.getOrDefault("display-name", "");
		if (name.isEmpty() && parts[0].startsWith(":")) {
			int ex = parts[0].indexOf('!');
			name = ex > 1 ? parts[0].substring(1, ex) : "";
		}
		int color = parseColor(tags.get("color"));
		switch (cmd) {
			case "PRIVMSG" -> {
				CHAT.addLast(new ChatLine(name, color, text));
				while (CHAT.size() > 30) {
					CHAT.pollFirst();
				}
				String bits = tags.get("bits");
				if (bits != null && !bits.isEmpty()) {
					alert("Bits", name + " cheered " + bits + " bits!", 0xFFB06CFF);
				} else if ("1".equals(tags.get("first-msg"))) {
					alert("New chatter", name + " is new in the chat - say hi!", 0xFF5CB8FF);
				}
			}
			case "USERNOTICE" -> {
				String id = tags.getOrDefault("msg-id", "");
				String sys = tags.getOrDefault("system-msg", name);
				switch (id) {
					case "sub", "resub" -> alert("Subscriber", sys, 0xFFFFD54A);
					case "subgift", "submysterygift", "giftpaidupgrade" -> alert("Gift sub", sys, 0xFFFF7AB8);
					case "raid" -> alert("Raid", sys, 0xFFFF5A5A);
					case "announcement" -> alert("Announcement", name + ": " + text, 0xFF8CE0A8);
					default -> { }
				}
			}
			default -> { }
		}
	}

	private static String unescape(String s) {
		return s.replace("\\s", " ").replace("\\:", ";").replace("\\\\", "\\").replace("\\r", "").replace("\\n", "");
	}

	private static int parseColor(String c) {
		try {
			return c != null && c.startsWith("#") ? 0xFF000000 | Integer.parseInt(c.substring(1), 16) : 0xFF9147FF;
		} catch (NumberFormatException e) {
			return 0xFF9147FF;
		}
	}

	private static void alert(String title, String text, int color) {
		if (!Settings.ST_ALERTS.bool()) {
			return;
		}
		ALERTS.addLast(new Alert(title, text, color, System.currentTimeMillis()));
		while (ALERTS.size() > 3) {
			ALERTS.pollFirst();
		}
		if (Settings.ST_SOUND.bool()) {
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.4f, 0.6f)));
		}
	}

	// ---------- HUD ----------

	public static void render(GuiGraphics g, Minecraft mc) {
		HudSettings h = Settings.ST_HUD;
		Font font = mc.font;
		int w = Settings.ST_WIDTH.get();
		boolean showChat = Settings.ST_CHAT.bool() && !twitchChannel.isEmpty();
		List<ChatLine> lines = new java.util.ArrayList<>(CHAT);
		int n = showChat ? Math.min(Settings.ST_LINES.get(), lines.size()) : 0;
		List<Alert> alerts = new java.util.ArrayList<>(ALERTS);
		int hgt = 14 + (showChat ? 4 + Math.max(1, n) * 10 : 0) + alerts.size() * 24;
		int tc = 0xFF000000 | (h.color.rainbow() ? Draw.rainbowRgb(0.5f) : h.color.rgb());
		boolean shadow = h.shadow.bool();

		HudRenderer.begin(g, h, w, hgt);
		if (h.background.bool()) {
			Draw.roundedFill(g, 0, 0, w, hgt, h.cornerRadius(), h.backgroundColor());
		}
		// Kopfzeile: LIVE-Punkt + Plattform + Zeit
		boolean live = obsRunning;
		boolean pulse = (System.currentTimeMillis() / 600) % 2 == 0;
		int dot = live ? (pulse ? 0xFFFF3B3B : 0xFFB02020) : 0xFF6E778B;
		Ui.fill(g, 4, 4, 6, 6, 3, dot);
		String head = live ? "LIVE  " + platformName() : Settings.ST_PLATFORM.get() == 0 ? "Offline" : "Offline  " + platformName();
		if (live && Settings.ST_TIMER.bool() && timerStart != null) {
			long s = Math.max(0, Duration.between(timerStart, Instant.now()).getSeconds());
			head += String.format(Locale.ROOT, "  %d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
		}
		if (streamerMode()) {
			head += "  ·  Streamer mode";
		}
		g.drawString(font, Ui.fit(font, head, w - 16), 13, 3, tc, shadow);
		int y = 14;
		// Alerts (neueste oben, gleiten herein)
		for (int i = alerts.size() - 1; i >= 0; i--) {
			Alert a = alerts.get(i);
			float age = (System.currentTimeMillis() - a.created()) / 1000f;
			int slide = Math.round(Math.max(0, 1 - age / 0.25f) * 20);
			float fade = Math.min(1f, (6f - age) / 0.6f);
			int x0 = 3 + slide;
			g.fill(x0, y + 1, w - 3, y + 22, Draw.withAlpha(0xFF0E141E, 0.85f * fade));
			g.fill(x0, y + 1, x0 + 2, y + 22, Draw.withAlpha(a.color(), fade));
			g.drawString(font, a.title(), x0 + 6, y + 3, Draw.withAlpha(a.color(), fade), shadow);
			g.drawString(font, Ui.fit(font, a.text(), w - x0 - 10), x0 + 6, y + 12, Draw.withAlpha(0xFFFFFFFF, fade), shadow);
			y += 24;
		}
		// Twitch-Chat
		if (showChat) {
			y += 2;
			g.fill(4, y, w - 4, y + 1, 0x30FFFFFF);
			y += 3;
			if (lines.isEmpty()) {
				g.drawString(font, Ui.fit(font, twitchStatus, w - 8), 4, y, 0xFF9AA3B5, shadow);
			}
			for (int i = lines.size() - n; i < lines.size(); i++) {
				ChatLine c = lines.get(i);
				String nm = c.name() + ": ";
				int nw = font.width(nm);
				g.drawString(font, nm, 4, y, c.color(), shadow);
				g.drawString(font, Ui.fit(font, c.text(), w - 8 - nw), 4 + nw, y, tc, shadow);
				y += 10;
			}
		}
		HudRenderer.end(g);
	}
}
