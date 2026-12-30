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
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Fehler an das JenoXx-Team melden: von Hand (Einstellungen) oder nach einem Absturz. Abstuerze nur, wenn der Spieler zustimmt.
 * Ordner- und Windows-Namen werden vorher entfernt.
 */
public final class BugReport {
	private static final int MAX = 3600;
	/** Absturzbericht, nach dem noch gefragt werden muss. */
	private static Path open;
	private static String waiting;
	private static boolean looked;

	private BugReport() {}

	private static Path mark() {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxx-crash.txt");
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
				if (Settings.CL_CRASH.get() == 1) {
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
		s = s.replaceAll("(?i)([a-z]:)?[\\\\/](users|home)[\\\\/][^\\\\/\\s:\"']+", "~");
		String me = Minecraft.getInstance().getUser().getName();
		return me.length() < 3 ? s : s.replace(me, "<player>");
	}

	static void send(Path p) {
		try {
			post("crash", shorten(Files.readString(p)));
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Could not read the crash report", e);
		}
	}

	/** kind: crash oder report. Ohne Verbindung geht es raus, sobald sie da ist. */
	static void post(String kind, String text) {
		JsonObject o = new JsonObject();
		o.addProperty("t", text);
		o.addProperty("v", JenoMenus.clientVersion());
		o.addProperty("mc", JenoMenus.mcVersion());
		List<String> mods = FabricLoader.getInstance().getAllMods().stream().map(m -> m.getMetadata()).filter(m -> !m.getId().startsWith("fabric-") && !m.getId().equals("java"))
				.map(m -> m.getId() + " " + m.getVersion().getFriendlyString()).sorted().toList();
		String all = mods.stream().collect(Collectors.joining(", "));
		o.addProperty("mods", all.length() > 1100 ? all.substring(0, 1100) : all);
		waiting = kind + "\t" + Base64.getUrlEncoder().withoutPadding().encodeToString(o.toString().getBytes(StandardCharsets.UTF_8));
		onConnected();
	}

	static void onConnected() {
		if (waiting != null && FriendClient.connected()) {
			String[] p = waiting.split("\t");
			waiting = null;
			FriendClient.send("BUG", p[0], p[1]);
		}
	}
}
