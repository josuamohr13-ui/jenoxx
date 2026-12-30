package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Was gerade laeuft, unter Linux und auf dem Mac.
 * Linux: MPRIS, das bieten fast alle Player und Browser an (abgefragt mit busctl aus systemd).
 * Mac: Spotify und Apple Music per osascript; macOS fragt dafuer einmal um Erlaubnis. Andere Player gibt Apple nicht frei.
 */
final class MediaUnix {
	/** status wie unter Windows: 4 = spielt, 5 = Pause. cover = Datei oder leer. */
	record Now(int status, long posMs, long durMs, String title, String artist, String app, String cover) {}

	static final boolean MAC = os().contains("mac");
	static final boolean LINUX = os().contains("linux");
	private static final String MPRIS = "org.mpris.MediaPlayer2.", OBJECT = "/org/mpris/MediaPlayer2", PLAYER = "org.mpris.MediaPlayer2.Player";
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build();

	/** Hinweis fuer das Overlay, leer = alles gut. */
	static volatile String problem = "";
	private static String coverUrl = "", coverFile = "";
	private static int coverCount;
	private static long blockedUntil;

	private MediaUnix() {}

	private static String os() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
	}

	/** Fragt ab, was laeuft; null = nichts. keywords: Kommaliste wie in Settings.musicKeywords(), leer = alle. */
	static Now poll(String keywords, Path dir) {
		return MAC ? pollMac(keywords, dir) : pollLinux(keywords, dir);
	}

	/** "toggle", "next" oder "prev". */
	static void command(String cmd, String keywords) {
		if (MAC) {
			String app = macApp(keywords);
			if (app != null) {
				run(5, "osascript", "-l", "JavaScript", "-e", "Application('" + app + "')."
						+ (cmd.equals("next") ? "nextTrack()" : cmd.equals("prev") ? "previousTrack()" : "playpause()"));
			}
			return;
		}
		Player p = pick(keywords);
		if (p != null) {
			run(3, "busctl", "--user", "call", p.bus, OBJECT, PLAYER, cmd.equals("next") ? "Next" : cmd.equals("prev") ? "Previous" : "PlayPause");
		}
	}

	private static boolean wanted(String name, String keywords) {
		if (keywords == null || keywords.isBlank()) {
			return true;
		}
		for (String k : keywords.toLowerCase(Locale.ROOT).split(",")) {
			if (!k.isBlank() && name.toLowerCase(Locale.ROOT).contains(k.trim())) {
				return true;
			}
		}
		return false;
	}

	// ---------- Linux ----------

	private record Player(String bus, JsonObject props) {}

	private static Player pick(String keywords) {
		String names = run(3, "busctl", "--user", "--json=short", "call", "org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "ListNames");
		if (names == null) {
			problem = "Music overlay needs systemd (busctl)";
			return null;
		}
		problem = "";
		Player first = null;
		for (JsonElement e : JsonParser.parseString(names).getAsJsonObject().getAsJsonArray("data").get(0).getAsJsonArray()) {
			String bus = e.getAsString();
			if (!bus.startsWith(MPRIS) || bus.endsWith(".playerctld") || !wanted(bus.substring(MPRIS.length()), keywords)) {
				continue;
			}
			String all = run(3, "busctl", "--user", "--json=short", "call", bus, OBJECT, "org.freedesktop.DBus.Properties", "GetAll", "s", PLAYER);
			if (all == null) {
				continue;
			}
			Player p = new Player(bus, JsonParser.parseString(all).getAsJsonObject().getAsJsonArray("data").get(0).getAsJsonObject());
			String status = text(p.props, "PlaybackStatus");
			if (status.equals("Playing")) {
				return p;
			}
			if (first == null && status.equals("Paused")) {
				first = p;
			}
		}
		return first;
	}

	private static Now pollLinux(String keywords, Path dir) {
		Player p = pick(keywords);
		JsonElement meta = p == null ? null : value(p.props, "Metadata");
		if (meta == null || !meta.isJsonObject()) {
			return null;
		}
		JsonObject m = meta.getAsJsonObject();
		String title = text(m, "xesam:title");
		if (title.isBlank()) {
			return null;
		}
		String app = p.bus.substring(MPRIS.length());
		return new Now(text(p.props, "PlaybackStatus").equals("Playing") ? 4 : 5, number(p.props, "Position") / 1000, number(m, "mpris:length") / 1000,
				title, text(m, "xesam:artist"), app, cover(text(m, "mpris:artUrl"), dir));
	}

	/** busctl schreibt Werte als {"type":"s","data":...}. */
	private static JsonElement value(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonObject() ? e.getAsJsonObject().get("data") : null;
	}

	private static String text(JsonObject o, String key) {
		JsonElement e = value(o, key);
		if (e == null || e.isJsonNull()) {
			return "";
		}
		if (e.isJsonArray()) { // mehrere Saenger
			List<String> l = new ArrayList<>();
			for (JsonElement x : (JsonArray) e) {
				l.add(x.getAsString());
			}
			return String.join(", ", l);
		}
		return e.isJsonPrimitive() ? e.getAsString() : "";
	}

	private static long number(JsonObject o, String key) {
		try {
			JsonElement e = value(o, key);
			return e == null ? 0 : Math.max(0, (long) e.getAsDouble());
		} catch (RuntimeException e) {
			return 0;
		}
	}

	// ---------- Mac ----------

	private static String macApp(String keywords) {
		String found = null;
		for (String app : new String[] {"Spotify", "Music"}) {
			// "Apple Music" hiess frueher iTunes; Browser und Amazon Music lassen sich auf dem Mac nicht abfragen
			if (!wanted(app.equals("Music") ? "apple music itunes applemusic" : "spotify", keywords)) {
				continue;
			}
			// Nur fragen, was schon laeuft: osascript wuerde die App sonst starten
			String end = "/" + app + ".app/Contents/MacOS/" + app;
			if (ProcessHandle.allProcesses().anyMatch(h -> h.info().command().map(c -> c.endsWith(end)).orElse(false))) {
				String s = run(60, "osascript", "-l", "JavaScript", "-e", "Application('" + app + "').playerState()");
				if (s == null) {
					problem = "Allow JenoXx in System Settings > Privacy & Security > Automation";
					blockedUntil = System.currentTimeMillis() + 30_000;
					return null;
				}
				problem = "";
				if (s.trim().equals("playing")) {
					return app;
				}
				if (found == null && s.trim().equals("paused")) {
					found = app;
				}
			}
		}
		return found;
	}

	private static Now pollMac(String keywords, Path dir) {
		if (System.currentTimeMillis() < blockedUntil) {
			return null;
		}
		String app = macApp(keywords);
		if (app == null) {
			return null;
		}
		String json = run(10, "osascript", "-l", "JavaScript", "-e", "var a=Application('" + app + "'),t=a.currentTrack;"
				+ "JSON.stringify({s:a.playerState(),p:a.playerPosition(),d:t.duration(),t:t.name(),a:t.artist(),u:" + (app.equals("Spotify") ? "t.artworkUrl()" : "''") + "})");
		if (json == null) {
			return null;
		}
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		double dur = o.get("d").getAsDouble();
		String url = o.get("u").isJsonNull() ? "" : o.get("u").getAsString();
		return new Now(o.get("s").getAsString().equals("playing") ? 4 : 5, (long) (o.get("p").getAsDouble() * 1000), (long) (app.equals("Spotify") ? dur : dur * 1000),
				o.get("t").getAsString(), o.get("a").getAsString(), app, cover(url, dir));
	}

	// ---------- Cover ----------

	private static String cover(String url, Path dir) {
		if (url.equals(coverUrl)) {
			return coverFile;
		}
		coverUrl = url;
		coverFile = "";
		try {
			if (url.startsWith("file:")) {
				Path f = Path.of(URI.create(url));
				coverFile = Files.isRegularFile(f) ? f.toString() : "";
			} else if (url.startsWith("https://") || url.startsWith("http://")) {
				HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder(URI.create(url.replace("https://open.spotify.com/image/", "https://i.scdn.co/image/")))
						.timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofByteArray());
				if (r.statusCode() == 200 && r.body().length > 16 && r.body().length < 8_000_000) {
					Files.createDirectories(dir);
					Files.deleteIfExists(dir.resolve("cover_" + coverCount + ".img"));
					Path f = dir.resolve("cover_" + ++coverCount + ".img");
					Files.write(f, r.body());
					coverFile = f.toString();
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (IOException | RuntimeException e) {
			coverFile = ""; // dann sucht das Overlay selbst online
		}
		return coverFile;
	}

	// ---------- Bild kopieren ----------

	/** @return null = ok, sonst Fehlertext. */
	static String copyImage(Path png) {
		String f = png.toAbsolutePath().toString();
		if (MAC) {
			return run(10, "osascript", "-l", "JavaScript", "-e", "ObjC.import('AppKit');function run(a){var i=$.NSImage.alloc.initWithContentsOfFile(a[0]),"
					+ "p=$.NSPasteboard.generalPasteboard;p.clearContents;if(!p.writeObjects($([i])))throw 'x'}", f) != null ? null : "Copy failed.";
		}
		List<String[]> tools = new ArrayList<>();
		if (System.getenv("WAYLAND_DISPLAY") != null) {
			tools.add(new String[] {"wl-copy", "--type", "image/png"});
		}
		tools.add(new String[] {"xclip", "-selection", "clipboard", "-t", "image/png", "-i", f});
		for (String[] cmd : tools) {
			try {
				ProcessBuilder pb = new ProcessBuilder(cmd).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
				if (cmd[0].equals("wl-copy")) {
					pb.redirectInput(png.toFile());
				}
				Process p = pb.start();
				if (!p.waitFor(5, TimeUnit.SECONDS) || p.exitValue() == 0) { // beide geben die Zwischenablage im Hintergrund weiter
					return null;
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} catch (IOException e) {
				// nicht installiert: das naechste versuchen
			}
		}
		return "To copy pictures, install wl-clipboard or xclip.";
	}

	/** Ausgabe des Programms; null = Fehler, fehlt oder dauert zu lange. */
	private static String run(int seconds, String... cmd) {
		Process p = null;
		try {
			p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
			p.getOutputStream().close();
			Process q = p;
			Thread stop = new Thread(() -> {
				try {
					if (!q.waitFor(seconds, TimeUnit.SECONDS)) {
						q.destroyForcibly();
					}
				} catch (InterruptedException e) {
					q.destroyForcibly();
				}
			}, "JenoXx-Media-Timeout");
			stop.setDaemon(true);
			stop.start();
			String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			return p.waitFor() == 0 ? out : null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			p.destroyForcibly();
			return null;
		} catch (IOException e) {
			return null;
		}
	}
}
