package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerList;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Log, Mod-Liste und Computer-Daten zu einem Fehlerbericht. Vorher kommt alles Private heraus: Chat, Server, Ordner- und
 * Windows-Namen, Spielername, IDs, Adressen, E-Mails und Schluessel. Dieselben Regeln stehen in launcher/bugreport.go.
 */
final class LogBundle {
	/** So viel nimmt der Server hoechstens an (12 Stuecke). */
	static final int PART = 7000, PARTS = 12;
	private static final int HEAD = 24_000, TAIL = 200_000;

	private static final Pattern SKIP = Pattern.compile("\\[CHAT]|Setting user:|Session ID|accessToken|--username|--uuid|UUID of player|logged in with entity|\\bissued server command\\b|<[A-Za-z0-9_]{2,16}> ");
	private static final Pattern HOME = Pattern.compile("(?i)([a-z]:)?[\\\\/]+(users|home|benutzer)[\\\\/]+[^\\\\/\\s:\"']+");
	private static final Pattern UUID = Pattern.compile("(?i)\\b[0-9a-f]{8}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{12}\\b");
	private static final Pattern IP4 = Pattern.compile("(?<![\\d.])(?!127\\.0\\.0\\.1)(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d+)?(?![\\d.])");
	private static final Pattern IP6 = Pattern.compile("(?i)(?<![\\w:])(?:[0-9a-f]{1,4}:){4,7}[0-9a-f]{1,4}(?![\\w:])");
	private static final Pattern MAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]{2,}");
	private static final Pattern HOST = Pattern.compile("(?i)(connecting to|connected to|verbinde mit|joining|server ip:?|address:?|host:?) *(?:[a-z0-9-]+\\.)+[a-z]{2,}(?:[,:] ?\\d+)?");
	private static final Pattern KEY = Pattern.compile("(?i)\\b(access_?token|token|api_?key|key|password|passwort|secret|session|authorization|bearer|code)([\"']?\\s*[=:]\\s*[\"']?)[^\\s\"',&}]{6,}");
	private static final Pattern LONG = Pattern.compile("(?<![\\w$./-])[A-Za-z0-9_-]{48,}(?![\\w$./-])");

	private LogBundle() {}

	/** Namen, die nur dieser Spieler kennt: seine Server, sein Spielername. */
	private static List<String[]> own() {
		List<String[]> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		TreeSet<String> hosts = new TreeSet<>(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
		try {
			ServerList l = new ServerList(mc);
			l.load();
			for (int i = 0; i < l.size(); i++) {
				hosts.add(l.get(i).ip);
				hosts.add(l.get(i).name);
			}
			if (mc.getCurrentServer() != null) {
				hosts.add(mc.getCurrentServer().ip);
			}
		} catch (RuntimeException e) {
			// ohne Liste greifen die allgemeinen Regeln
		}
		for (String h : hosts) {
			String n = h.replaceAll(":\\d+$", "").trim();
			if (n.length() >= 4 && !n.equalsIgnoreCase("Minecraft Server")) {
				out.add(new String[] {n, "<server>"});
			}
		}
		String home = System.getProperty("user.home", ""), win = Path.of(home).getFileName() == null ? "" : Path.of(home).getFileName().toString();
		if (home.length() > 4) { // auch Windows-Namen mit Leerzeichen
			out.add(0, new String[] {home, "~"});
			out.add(1, new String[] {home.replace('\\', '/'), "~"});
			out.add(2, new String[] {home.replace("\\", "\\\\"), "~"});
		}
		if (win.length() >= 4 && !win.matches("(?i)user|admin|administrator|root|public|home|minecraft|player")) {
			out.add(new String[] {win, "<user>"});
		}
		String me = mc.getUser().getName();
		if (me.length() >= 3) {
			out.add(new String[] {me, "<player>"});
		}
		return out;
	}

	static String clean(String text) {
		return clean(text, own());
	}

	static String clean(String text, List<String[]> own) {
		StringBuilder b = new StringBuilder(text.length());
		for (String l : text.split("\\R")) {
			if (SKIP.matcher(l).find()) {
				continue;
			}
			l = MAIL.matcher(l).replaceAll("<mail>");
			l = HOST.matcher(l).replaceAll("$1 <server>");
			for (String[] o : own) {
				l = Pattern.compile(Pattern.quote(o[0]), Pattern.CASE_INSENSITIVE).matcher(l).replaceAll(o[1]);
			}
			l = HOME.matcher(l).replaceAll("~");
			l = KEY.matcher(l).replaceAll("$1$2<hidden>");
			l = UUID.matcher(l).replaceAll("<id>");
			l = IP4.matcher(l).replaceAll("<ip>");
			l = IP6.matcher(l).replaceAll("<ip>");
			l = LONG.matcher(l).replaceAll("<hidden>");
			b.append(l.length() > 600 ? l.substring(0, 600) : l).append('\n');
		}
		return b.toString();
	}

	/** Das Log von diesem Start, oder (nach einem Absturz) das vom letzten. */
	static String log(boolean lastRun) {
		Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("logs");
		try {
			Path p = dir.resolve("latest.log");
			if (lastRun) {
				try (Stream<Path> s = Files.list(dir)) {
					p = s.filter(f -> f.getFileName().toString().matches("\\d{4}-.*\\.log\\.gz")).max(Comparator.comparingLong(f -> f.toFile().lastModified())).orElse(null);
				}
			}
			if (p == null || !Files.exists(p)) {
				return "";
			}
			byte[] raw;
			try (InputStream in = Files.newInputStream(p); InputStream z = lastRun ? new GZIPInputStream(in) : in) {
				raw = z.readNBytes(12_000_000);
			}
			String s = new String(raw, StandardCharsets.UTF_8);
			if (s.length() > HEAD + TAIL * 2) { // Anfang (Versionen, Grafikkarte) und Ende sind wichtig
				s = s.substring(0, HEAD) + "\n...\n" + s.substring(s.length() - TAIL * 2);
			}
			s = clean(s);
			return s.length() > HEAD + TAIL ? s.substring(0, HEAD) + "\n...\n" + s.substring(s.length() - TAIL) : s;
		} catch (IOException e) {
			return "";
		}
	}

	/** Alle Mods: Kennung, Name, Version. */
	static JsonArray mods() {
		JsonArray a = new JsonArray();
		FabricLoader.getInstance().getAllMods().stream().map(m -> m.getMetadata()).filter(m -> !m.getId().startsWith("fabric-") || m.getId().equals("fabric-api"))
				.filter(m -> !m.getId().equals("java")).sorted(Comparator.comparing(m -> m.getName().toLowerCase(java.util.Locale.ROOT))).forEach(m -> {
					JsonArray x = new JsonArray();
					x.add(m.getId());
					x.add(m.getName());
					x.add(m.getVersion().getFriendlyString());
					a.add(x);
				});
		return a;
	}

	static JsonObject info() {
		JsonObject o = new JsonObject();
		o.addProperty("System", System.getProperty("os.name") + " (" + System.getProperty("os.arch") + ")");
		o.addProperty("Java", System.getProperty("java.version"));
		Runtime r = Runtime.getRuntime();
		o.addProperty("RAM", (r.totalMemory() - r.freeMemory() >> 20) + " / " + (r.maxMemory() >> 20) + " MB");
		o.addProperty("Threads", String.valueOf(r.availableProcessors()));
		String packs = String.join(", ", Minecraft.getInstance().options.resourcePacks);
		if (!packs.isEmpty()) {
			o.addProperty("Resource Packs", clean(packs).trim());
		}
		ReportExtra.add(o);
		return o;
	}

	/** Alles zusammen, lesbar (fuer "See what is sent"). */
	static String readable(JsonObject o) {
		StringBuilder b = new StringBuilder("This is everything that is sent to the JenoXx team.\n\n");
		if (o.has("info")) {
			o.getAsJsonObject("info").entrySet().forEach(e -> b.append(e.getKey()).append(": ").append(e.getValue().getAsString()).append('\n'));
		}
		if (o.has("mods")) {
			b.append("\n--- Mods ---\n");
			o.getAsJsonArray("mods").forEach(m -> b.append(m.getAsJsonArray().get(1).getAsString()).append("  ").append(m.getAsJsonArray().get(2).getAsString()).append('\n'));
		}
		if (o.has("crash")) {
			b.append("\n--- Crash report ---\n").append(o.get("crash").getAsString());
		}
		if (o.has("log")) {
			b.append("\n--- Log ---\n").append(o.get("log").getAsString());
		}
		return b.toString();
	}

	static JsonObject collect(boolean log, boolean mods, Path crash) {
		JsonObject o = new JsonObject();
		o.add("info", info());
		if (mods) {
			o.add("mods", mods());
		}
		if (crash != null) {
			try {
				String c = clean(Files.readString(crash));
				o.addProperty("crash", c.length() > 60_000 ? c.substring(0, 60_000) : c);
			} catch (IOException e) {
				JenoXxClient.LOGGER.warn("Could not read the crash report", e);
			}
		}
		if (log) {
			o.addProperty("log", log(crash != null));
		}
		return o;
	}

	/** Gepackt in Stuecken fuer den Server; ein zu langes Log wird vorn gekuerzt. */
	static List<String> pack(JsonObject o) throws IOException {
		String s = zip(o);
		for (int i = 0; i < 8 && s.length() > PART * PARTS && o.has("log"); i++) {
			String l = o.get("log").getAsString();
			o.addProperty("log", l.length() < 2000 ? "" : "...\n" + l.substring(l.length() * 2 / 5));
			s = zip(o);
		}
		List<String> out = new ArrayList<>();
		for (int i = 0; i < s.length() && out.size() < PARTS; i += PART) {
			out.add(s.substring(i, Math.min(s.length(), i + PART)));
		}
		return out;
	}

	private static String zip(JsonObject o) throws IOException {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		try (GZIPOutputStream z = new GZIPOutputStream(b)) {
			z.write(o.toString().getBytes(StandardCharsets.UTF_8));
		}
		return Base64.getUrlEncoder().withoutPadding().encodeToString(b.toByteArray());
	}
}
