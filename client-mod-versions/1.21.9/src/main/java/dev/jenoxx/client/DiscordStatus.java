package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * "Spielt JenoXx Client" bei Discord: Die Discord-App auf demselben PC bekommt gesagt, was sie im Profil zeigen soll (dieselbe
 * Leitung wie bei anderen Clients). Der Name vom Minecraft-Server steht nur da, wenn man es selbst anschaltet.
 */
final class DiscordStatus {
	private static final String SITE = "https://client.jenoxx-client.workers.dev", VERSION = FabricLoader.getInstance().getModContainer("minecraft")
			.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
	private static final long SINCE = System.currentTimeMillis();
	private static volatile String state = "";
	private static Thread thread;

	private static volatile boolean shown;
	private static boolean told;

	private DiscordStatus() {}

	/** Geht gerade nicht, weil das offene Discord einem anderen Windows-Konto gehoert. */
	static boolean foreign() {
		return DiscordAccount.foreign && !shown;
	}

	private static int beat;
	private static boolean known, last;

	/** Derselbe Schalter steht im Launcher (Datei discord.txt im Launcher-Ordner: on oder off). Wer zuletzt umschaltet, gilt. */
	private static void shared() {
		if (beat++ % 20 != 0) {
			return;
		}
		java.nio.file.Path home = CloudSync.home();
		if (home == null) {
			return;
		}
		java.nio.file.Path f = home.resolve("discord.txt");
		boolean on = Settings.CL_DISCORD.bool();
		try {
			if (known && on != last || !java.nio.file.Files.exists(f)) { // hier umgeschaltet, oder der Launcher weiss es noch nicht
				java.nio.file.Files.writeString(f, on ? "on" : "off");
			} else {
				String s = java.nio.file.Files.readString(f).trim();
				if (s.equals("on") != on && (s.equals("on") || s.equals("off"))) {
					on = !on;
					Settings.CL_DISCORD.set(on ? 1 : 0);
					Settings.save();
				}
			}
		} catch (java.io.IOException | RuntimeException e) {
			return; // naechste Sekunde nochmal
		}
		last = on;
		known = true;
	}

	/** Jeden Tick: nur merken, was dastehen soll. "" = nichts zeigen. */
	static void tick(Minecraft mc) {
		shared();
		if (!Settings.CL_DISCORD.bool()) {
			state = "";
			return;
		}
		var server = mc.getCurrentServer();
		state = mc.level == null ? "In the menus" : mc.hasSingleplayerServer() ? "Singleplayer" : server != null && Settings.CL_DISCORD_SERVER.bool() && !server.ip.isBlank() ? "Playing on " + server.ip : "Multiplayer";
		if (foreign() && !told && mc.level != null) {
			told = true;
			JenoXxClient.LOGGER.warn("Discord ist in einem anderen Windows-Konto offen und kann dieses Spiel nicht anzeigen");
			FriendToasts.show("Discord", "Blocked: Discord is open in another Windows account.", "D", FriendToasts.GREY);
		}
		if (thread == null) {
			thread = new Thread(DiscordStatus::run, "JenoXx-Discord-Status");
			thread.setDaemon(true);
			thread.start();
		}
	}

	private static void run() {
		while (true) {
			try {
				String app = state.isEmpty() ? "" : app();
				if (!app.isEmpty()) {
					DiscordAccount.Line l = DiscordAccount.connect(app);
					if (l != null) {
						try (var p = l.pipe()) {
							talk(p);
						} finally {
							shown = false;
						}
					}
				}
			} catch (IOException | RuntimeException e) {
				JenoXxClient.LOGGER.info("Discord-Status: {}", e.toString()); // Discord zu: spaeter wieder
			}
			nap(15_000);
		}
	}

	/** Solange die Leitung steht: Aenderungen melden, hoechstens alle vier Sekunden (mehr erlaubt Discord nicht). */
	private static void talk(DiscordAccount.Pipe p) throws IOException {
		String sent = null;
		long at = 0;
		while (true) {
			String s = state;
			if (!s.equals(sent) || System.currentTimeMillis() - at > 60_000) {
				DiscordAccount.write(p, 1, packet(s).toString());
				answer(p);
				sent = s;
				at = System.currentTimeMillis();
				if (s.isEmpty()) {
					return;
				}
				nap(3000);
			}
			nap(1000);
		}
	}

	private static void answer(DiscordAccount.Pipe p) throws IOException {
		while (true) {
			DiscordAccount.Frame f = DiscordAccount.read(p);
			if (f.op() == 3) {
				DiscordAccount.write(p, 4, f.text());
			} else if (f.op() == 1) {
				if (f.text().contains("\"evt\":\"ERROR\"")) {
					JenoXxClient.LOGGER.warn("Discord nimmt den Status nicht an: {}", f.text());
				} else if (!shown && !state.isEmpty()) {
					shown = true;
					JenoXxClient.LOGGER.info("Discord zeigt jetzt: JenoXx Client");
				}
				return;
			} else {
				throw new IOException("Discord closed");
			}
		}
	}

	static JsonObject packet(String state) {
		JsonObject args = new JsonObject(), out = new JsonObject();
		args.addProperty("pid", ProcessHandle.current().pid());
		if (!state.isEmpty()) {
			JsonObject a = new JsonObject(), time = new JsonObject(), pic = new JsonObject(), b = new JsonObject();
			a.addProperty("name", "JenoXx Client"); // sonst steht dort der Name vom Bot
			a.addProperty("details", "Minecraft " + VERSION);
			a.addProperty("state", state.length() > 120 ? state.substring(0, 120) : state);
			time.addProperty("start", SINCE);
			a.add("timestamps", time);
			pic.addProperty("large_image", SITE + "/img/icon.png");
			pic.addProperty("large_text", "JenoXx Client");
			a.add("assets", pic);
			b.addProperty("label", "Get JenoXx Client");
			b.addProperty("url", SITE);
			JsonArray l = new JsonArray();
			l.add(b);
			a.add("buttons", l);
			a.addProperty("instance", false);
			args.add("activity", a);
		}
		out.addProperty("cmd", "SET_ACTIVITY");
		out.add("args", args);
		out.addProperty("nonce", java.util.UUID.randomUUID().toString());
		return out;
	}

	/** Nummer der JenoXx-App bei Discord: vom Freunde-Server, sonst die letzte, sonst einmal nachfragen. */
	private static String app() {
		String now = Plus.discordApp(), old = Settings.CL_DISCORD_APP.getText();
		if (now.isEmpty() && old.isEmpty()) {
			try {
				String base = Plus.httpBase();
				var r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create((base == null ? SITE : base) + "/discord/app")).timeout(Duration.ofSeconds(8)).build(), HttpResponse.BodyHandlers.ofString());
				now = r.statusCode() == 200 ? JsonParser.parseString(r.body()).getAsJsonObject().get("app").getAsString() : "";
			} catch (IOException | RuntimeException e) {
				now = "";
			} catch (InterruptedException e) {
				return "";
			}
			if (now.isEmpty()) {
				nap(300_000);
			}
		}
		if (now.matches("\\d{15,22}") && !now.equals(old)) {
			String id = now;
			Minecraft.getInstance().execute(() -> {
				Settings.CL_DISCORD_APP.setText(id);
				Settings.save();
			});
		}
		return now.matches("\\d{15,22}") ? now : old;
	}

	private static void nap(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
