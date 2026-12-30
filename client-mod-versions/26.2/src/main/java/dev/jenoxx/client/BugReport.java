package dev.jenoxx.client;

import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Fehler an das JenoXx-Team melden, auf Wunsch mit Log und Mod-Liste (LogBundle): von Hand (Einstellungen), nach einem Absturz
 * oder von selbst, wenn der Spieler "Always" gewaehlt hat. Gefragt wird einmal beim Start. Alles Private kommt vorher heraus.
 */
public final class BugReport {
	private static final int MAX = 3600;
	/** Absturzbericht, nach dem noch gefragt werden muss. */
	private static Path open;
	private static final List<String> WAITING = new java.util.ArrayList<>();
	/** Fehler ohne Absturz, bevor klar ist, ob sie verschickt werden duerfen. */
	private static final List<String> CAUGHT = new java.util.ArrayList<>();
	private static boolean looked, askedNow;

	private BugReport() {}

	private static Path mark() {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxx-crash.txt");
	}

	private static Path asked() {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxx-bugs-asked.txt");
	}

	/** Darf ohne Nachfrage geschickt werden? Seit es Logs gibt, muss der Spieler dem einmal neu zugestimmt haben. */
	static boolean always() {
		return Settings.CL_CRASH.get() == 1 && Files.exists(asked());
	}

	/** Antwort auf die Frage beim Start (oder nach einem Absturz). */
	static void answer(boolean always) {
		Settings.CL_CRASH.set(always ? 1 : 0);
		Settings.save();
		try {
			Files.writeString(asked(), "1");
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Could not save the answer", e);
		}
		flush();
	}

	/** Ein Fehler ohne Absturz (von jedem Thread). */
	static void caught(String text) {
		synchronized (CAUGHT) {
			CAUGHT.add(text);
		}
		flush();
	}

	private static void flush() {
		if (!always()) {
			return;
		}
		List<String> l;
		synchronized (CAUGHT) {
			l = List.copyOf(CAUGHT);
			CAUGHT.clear();
		}
		l.forEach(t -> post("error", shorten(t), true, true, null));
	}

	/** Beim Start: gibt es einen neuen Absturzbericht (hoechstens 3 Tage alt)? */
	static void look() {
		if (looked || Settings.CL_CRASH.get() == 2) {
			return;
		}
		looked = true;
		Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("crash-reports");
		if (!Files.isDirectory(dir)) {
			return;
		}
		try (Stream<Path> s = Files.list(dir)) {
			Path p = s.filter(f -> f.getFileName().toString().matches("crash-.*\\.txt")).max(Comparator.comparing(f -> f.getFileName().toString())).orElse(null);
			String seen = Files.exists(mark()) ? Files.readString(mark()).trim() : "";
			if (p == null || p.getFileName().toString().equals(seen)) {
				return;
			}
			Files.writeString(mark(), p.getFileName().toString());
			if (System.currentTimeMillis() - Files.getLastModifiedTime(p).toMillis() < 3 * 86400_000L) {
				if (always()) {
					send(p);
				} else {
					open = p;
				}
			}
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Could not look for crash reports", e);
		}
	}

	static void onScreen(Minecraft mc, Screen s) {
		if (open != null && (s instanceof TitleScreen || s instanceof JenoTitleScreen)) {
			Path p = open;
			open = null;
			mc.execute(() -> {
				if (mc.gui.screen() == s) {
					mc.gui.setScreen(new BugScreen(s, p));
				}
			});
		} else if (!askedNow && Settings.CL_CRASH.get() < 2 && (s instanceof TitleScreen || s instanceof JenoTitleScreen) && !Files.exists(asked())) {
			askedNow = true;
			mc.execute(() -> {
				if (mc.gui.screen() == s) {
					mc.gui.setScreen(BugScreen.ask(s));
				}
			});
		}
	}

	/** Beschreibung, Fehler und die Stellen im Code. Ohne Ordner, Windows- und Spielernamen. */
	static String shorten(String report) {
		StringBuilder b = new StringBuilder();
		boolean in = false;
		int at = 0;
		for (String line : report.split("\\R")) {
			String l = line.trim();
			if (l.startsWith("Description:")) {
				b.append(l.substring(12).trim()).append('\n');
				in = true;
			} else if (l.startsWith("A detailed walkthrough")) {
				break;
			} else if (in && !l.isEmpty()) {
				at = l.startsWith("at ") ? at + 1 : 0;
				if (at <= 14 || l.contains("dev.jenoxx")) {
					b.append(l).append('\n');
				}
			}
			if (b.length() > MAX) {
				break;
			}
		}
		return clean(b.length() > MAX ? b.substring(0, MAX) : b.toString());
	}

	static String clean(String s) {
		return LogBundle.clean(s).trim();
	}

	static void send(Path p) {
		try {
			post("crash", shorten(Files.readString(p)), true, true, p);
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Could not read the crash report", e);
		}
	}

	/** Derselbe Absturz bekommt im Spiel und im Launcher dieselbe Nummer (launcher/bugreport.go) und zaehlt so nur einmal. */
	private static String id(Path crash) {
		if (crash != null) {
			try {
				byte[] h = java.security.MessageDigest.getInstance("SHA-256").digest((Minecraft.getInstance().getUser().getName().toLowerCase(java.util.Locale.ROOT) + "|" + crash.getFileName()).getBytes(StandardCharsets.UTF_8));
				return java.util.HexFormat.of().formatHex(h, 0, 8);
			} catch (java.security.NoSuchAlgorithmException e) {
				// dann eben zufaellig
			}
		}
		return String.format("%016x", new java.security.SecureRandom().nextLong());
	}

	/** kind: crash, report oder error. Log und Mods werden im Hintergrund gesammelt; ohne Verbindung geht es raus, sobald sie da ist. */
	static void post(String kind, String text, boolean log, boolean mods, Path crash) {
		JsonObject o = new JsonObject();
		String id = id(crash);
		o.addProperty("r", id);
		o.addProperty("t", text);
		o.addProperty("v", JenoMenus.clientVersion());
		o.addProperty("mc", JenoMenus.mcVersion());
		if (crash != null && always()) {
			o.addProperty("q", 1); // kein Hinweis, wenn es von selbst geht
		}
		String msg = "BUG\t" + kind + "\t" + Base64.getUrlEncoder().withoutPadding().encodeToString(o.toString().getBytes(StandardCharsets.UTF_8));
		Thread t = new Thread(() -> {
			List<String> out = new java.util.ArrayList<>(List.of(msg));
			try {
				List<String> parts = LogBundle.pack(LogBundle.collect(log, mods, crash));
				for (int i = 0; i < parts.size(); i++) {
					out.add("BUGLOG\t" + id + "\t" + i + "\t" + parts.get(i));
				}
			} catch (IOException | RuntimeException e) {
				JenoXxClient.LOGGER.warn("Could not collect the log: {}", e.toString());
			}
			synchronized (WAITING) {
				WAITING.addAll(out);
			}
			onConnected();
		}, "JenoXx-Report");
		t.setDaemon(true);
		t.start();
	}

	static void onConnected() {
		if (!FriendClient.connected()) {
			return;
		}
		List<String> l;
		synchronized (WAITING) {
			l = List.copyOf(WAITING);
			WAITING.clear();
		}
		l.forEach(FriendClient::send);
	}
}
