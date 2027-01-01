package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * Schalter fuer den Cloud-Sync des JenoXx-Launchers im Spiel.
 *
 * Der Launcher gibt beim Start seinen Ordner mit (-Djenoxx.home). Dort steht "cloud.off", wenn der Sync aus ist,
 * und "cloud-status.json" mit dem letzten Stand. Das Modul "Cloud Sync" spiegelt die Datei: im Spiel umschalten
 * legt sie an bzw. loescht sie; im Launcher umschalten wird hier uebernommen.
 */
public final class CloudSync {
	private static Path home;
	private static boolean checked, init, last;
	private static int ticks;
	private static String status = "";

	private CloudSync() {}

	/** Programm des Launchers (unter Linux und auf dem Mac sagt er es dem Spiel beim Start). */
	static Path launcher() {
		String exe = System.getProperty("jenoxx.exe", "");
		return exe.isEmpty() ? home().resolve("JenoXxClient.exe") : Paths.get(exe);
	}

	static Path home() {
		if (!checked) {
			checked = true;
			String h = System.getProperty("jenoxx.home", "");
			if (!h.isEmpty()) {
				try {
					Path p = Paths.get(h);
					if (Files.isDirectory(p)) home = p;
				} catch (Exception ignored) {
				}
			}
		}
		return home;
	}

	public static String status() {
		return status;
	}

	/** Jede Sekunde: Schalter und Datei abgleichen, Statuszeile auffrischen. */
	public static void tick(Minecraft mc) {
		if (++ticks % 20 != 0) return;
		Path h = home();
		if (h == null) {
			status = "Only works when the game is started from the JenoXx Launcher.";
			return;
		}
		Path off = h.resolve("cloud.off");
		boolean fileOn = !Files.exists(off);
		ClientModule m = Settings.CLOUD_SYNC;
		if (!init) {
			init = true;
			m.enabled = fileOn;
			last = fileOn;
		} else if (m.enabled != last) {
			// im Spiel umgeschaltet -> Datei fuer den Launcher
			try {
				if (m.enabled) Files.deleteIfExists(off);
				else Files.writeString(off, "Cloud sync turned off in game. Delete this file to turn it on again.\n");
			} catch (Exception e) {
				m.enabled = fileOn;
			}
			last = m.enabled;
		} else if (fileOn != last) {
			// im Launcher umgeschaltet
			m.enabled = fileOn;
			last = fileOn;
		}
		status = describe(h, m.enabled);
	}

	private static String describe(Path h, boolean on) {
		if (!on) return "Off - your profiles stay on this PC only.";
		try {
			Path f = h.resolve("cloud-status.json");
			if (!Files.exists(f)) return "On - changes upload when you close the game.";
			JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			String state = o.has("state") ? o.get("state").getAsString() : "";
			int count = o.has("count") ? o.get("count").getAsInt() : 0;
			String account = o.has("account") ? o.get("account").getAsString() : "";
			if ("login".equals(state)) return "On - sign in to the launcher to sync.";
			if ("paused".equals(state)) return "On - paused while you use a test version.";
			if ("error".equals(state)) return "On - last sync failed, the launcher tries again.";
			String ago = "";
			if (o.has("last")) {
				long min = Duration.between(OffsetDateTime.parse(o.get("last").getAsString()), OffsetDateTime.now()).toMinutes();
				ago = min < 1 ? " - synced just now" : min < 60 ? " - synced " + min + " min ago" : " - synced " + (min / 60) + " h ago";
			}
			return "On" + (account.isEmpty() ? "" : " (" + account + ")") + ": " + count + (count == 1 ? " profile" : " profiles") + " in the cloud" + ago + ". Changes upload when you close the game.";
		} catch (Exception e) {
			return "On - changes upload when you close the game.";
		}
	}
}
