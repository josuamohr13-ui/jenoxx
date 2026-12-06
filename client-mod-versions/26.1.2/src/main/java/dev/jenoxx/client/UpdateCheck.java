package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Meldet im Spiel, wenn eine neuere JenoXx-Version veroeffentlicht wurde. Der Launcher spielt neue Mods nur beim
 * Spielstart ein; wer das Spiel lange offen hat, merkt sonst nicht, dass er noch die alte Version spielt.
 */
public final class UpdateCheck {
	private static volatile String notified = "";

	private UpdateCheck() {}

	private static String version(String mod) {
		return FabricLoader.getInstance().getModContainer(mod)
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
	}

	public static void start() {
		Thread t = new Thread(() -> {
			try {
				Thread.sleep(45_000);
				while (true) {
					check();
					Thread.sleep(10 * 60_000);
				}
			} catch (InterruptedException ignored) {
				// Ende
			}
		}, "JenoXx-UpdateCheck");
		t.setDaemon(true);
		t.start();
	}

	private static void check() {
		try {
			String own = version(JenoXxClient.MOD_ID);
			String mc = version("minecraft");
			String base = FriendClient.serverBase();
			if (own.isEmpty() || own.contains("dev") || base == null || !base.startsWith("wss://")) {
				return;
			}
			String channel = own.contains("beta") ? "beta" : "stable";
			String url = "https://" + base.substring(6) + "/" + channel + "/update.json";
			HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
			HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() != 200) {
				return;
			}
			JsonObject mods = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonObject("mods");
			if (mods == null || !mods.has(mc)) {
				return;
			}
			String latest = mods.getAsJsonObject(mc).get("version").getAsString();
			if (latest.isEmpty() || latest.equals(own) || latest.equals(notified) || !newer(latest, own)) {
				return;
			}
			notified = latest;
			FriendToasts.show("Update " + latest + " ist da",
					(ExtraMods.standalone() ? "Lade die neue JenoXx Mod und ersetze die alte Datei. Du spielst noch "
							: "Starte Minecraft neu - der Launcher laedt es beim Start. Du spielst noch ") + own + ".", "J", 0xFF3D8BFF);
		} catch (Exception ignored) {
			// offline oder Server nicht erreichbar: spaeter nochmal
		}
	}

	/** "1.0.0-beta.56" > "1.0.0-beta.50" (Zahlen der Reihe nach vergleichen). */
	static boolean newer(String a, String b) {
		String[] x = a.split("[^0-9]+"), y = b.split("[^0-9]+");
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			long p = i < x.length && !x[i].isEmpty() ? Long.parseLong(x[i]) : 0;
			long q = i < y.length && !y[i].isEmpty() ? Long.parseLong(y[i]) : 0;
			if (p != q) {
				return p > q;
			}
		}
		return false;
	}
}
