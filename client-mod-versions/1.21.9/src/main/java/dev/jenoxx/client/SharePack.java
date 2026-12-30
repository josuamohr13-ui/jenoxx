package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Das eigene Pack (Mods, Einstellungen, Ressourcenpakete, Shader, Welten) an einen Spieler schicken, als normale .mrpack-Datei.
 * Mods stehen nur als Link zu Modrinth drin - fremde Programmdateien werden nie von Spieler zu Spieler geschickt. Dateien, in
 * denen Zugangsdaten stehen koennten, bleiben draussen. Der Empfaenger prueft alles noch einmal selbst, bevor es gespeichert wird.
 */
public final class SharePack {
	public static final long MAX = 300L << 20;
	private static final long MAX_UNPACKED = 1500L << 20;
	private static final int CHUNK = 128 * 1024, WINDOW = 1 << 20;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private static final Set<String> CONFIG = Set.of("json", "json5", "jsonc", "toml", "properties", "txt", "cfg", "conf", "ini", "yml", "yaml", "snbt");
	/** So etwas gehoert in keine Welt. */
	private static final Set<String> BAD = Set.of("jar", "exe", "bat", "cmd", "com", "scr", "ps1", "vbs", "vbe", "js", "jse", "wsf", "hta", "msi", "lnk", "url", "dll", "pif", "reg", "class", "sh");
	private static final Pattern SECRET_NAME = Pattern.compile("account|token|auth|secret|passw|session|credential|login|cookie|discord|history|waypoint|xaero|voicechat-user", Pattern.CASE_INSENSITIVE);
	private static final Pattern SECRET_TEXT = Pattern.compile("(access|refresh|auth|bearer)[_-]?token|client[_-]?secret|passw(or)?d|api[_-]?key|session[_-]?id", Pattern.CASE_INSENSITIVE);
	/** Wo man gespielt hat und mit wem: Dateien je Server oder Welt, Listen von Screenshots und Spielern. */
	private static final Pattern PLACE_NAME = Pattern.compile("^litematica/|_dim_|^jei/world/|screencap|player-volumes|(^|/)servers?\\.|\\d{1,3}(\\.\\d{1,3}){3}|\\.(net|de|com|club|gg|org|eu|me|io|fr|tv|us|xyz|fun|host|at|ch|uk|pl|nl)([_./]|$)", Pattern.CASE_INSENSITIVE);
	private static final Pattern PLACE_TEXT = Pattern.compile("last[_-]?(server|ip|world)|server[_-]?(ip|address)|\\b\\d{1,3}(\\.\\d{1,3}){3}\\b|[\\\\/](users|home)[\\\\/]|[\"'= ]([a-z0-9-]+\\.)+(net|de|com|club|gg|org|eu|me|io|fr|tv|us|xyz|fun|host|at|ch|uk|pl|nl)(:\\d+)?[\"',\\s]", Pattern.CASE_INSENSITIVE);
	/** Persoenliches in unseren eigenen Einstellungen. */
	private static final Pattern OWN_PRIVATE = Pattern.compile("friend|discord|account|token|cloud|history|nick|chat_windows|waypoint|server|streamer|popup|skin_totem", Pattern.CASE_INSENSITIVE);

	/** Eine Welt oder ein Ordner mit Groesse. */
	public record World(String folder, long size) {}

	/** Was es zu teilen gibt. */
	public record Content(List<Path> mods, List<Path> packs, List<Path> shaders, List<World> worlds, long packSize, long shaderSize) {}

	/** Was mit soll. */
	public record Choice(String name, boolean settings, boolean packs, boolean shaders, Set<String> worlds) {}

	/** Laufende Uebertragung. step: 0 = packen, 1 = wartet auf Antwort, 2 = uebertragen, 3 = fertig, 4 = Fehler. */
	public static final class Job {
		public final String who;
		public volatile int step;
		public volatile long done, total;
		public volatile String text = "", error = "";
		public volatile List<String> missing = List.of();
		public volatile Path file;
		volatile boolean cancel;
		volatile String id = "", code = "";
		private WebSocket host;

		Job(String who) {
			this.who = who;
		}

		void fail(String why) {
			if (step < 3) {
				error = why;
				step = 4;
			}
		}

		public void cancel() {
			cancel = true;
			fail("Cancelled");
			close();
		}

		void close() {
			WebSocket w = host;
			host = null;
			if (w != null) {
				w.abort();
			}
			if (this == sending && file != null) {
				try {
					Files.deleteIfExists(file);
				} catch (IOException ignored) {
					// wird beim naechsten Mal ueberschrieben
				}
			}
		}
	}

	private static volatile Job sending;

	private SharePack() {}

	static String str(JsonObject o, String k) {
		return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
	}

	static int num(JsonObject o, String k) {
		try {
			return o.has(k) ? o.get(k).getAsInt() : 0;
		} catch (RuntimeException e) {
			return 0;
		}
	}

	public static String size(long b) {
		return b < 1 << 20 ? Math.max(1, b >> 10) + " KB" : String.format(Locale.ROOT, b < 10 << 20 ? "%.1f MB" : "%.0f MB", b / 1048576.0);
	}

	private static Path game() {
		return Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize();
	}

	/** Ordner fuer empfangene Packs: beim Launcher (der bietet sie an), sonst im Spielordner. */
	static Path inbox() {
		String home = System.getProperty("jenoxx.home", "");
		return home.isEmpty() ? game().resolve("jenoxx-shared") : Path.of(home, "shared");
	}

	static boolean launcher() {
		return !System.getProperty("jenoxx.home", "").isEmpty();
	}

	private static String ext(Path p) {
		return ext(p.getFileName().toString());
	}

	private static String ext(String n) {
		return n.contains(".") ? n.substring(n.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
	}

	private static List<Path> files(String dir, String ext) {
		Path d = game().resolve(dir);
		if (!Files.isDirectory(d)) {
			return List.of();
		}
		try (Stream<Path> s = Files.list(d)) {
			return s.filter(p -> Files.isRegularFile(p) && ext(p).equals(ext)).sorted().toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	private static long length(Path p) {
		try {
			return Files.size(p);
		} catch (IOException e) {
			return 0;
		}
	}

	private static List<Path> tree(Path dir) {
		try (Stream<Path> s = Files.walk(dir)) {
			return s.filter(Files::isRegularFile).toList();
		} catch (IOException | java.io.UncheckedIOException e) {
			return List.of();
		}
	}

	/** Nachsehen, was da ist (nicht im Haupt-Thread: Welten koennen gross sein). */
	public static Content scan() {
		List<Path> mods = files("mods", "jar").stream().filter(p -> !p.getFileName().toString().toLowerCase(Locale.ROOT).contains("jenoxx")).toList();
		List<Path> packs = files("resourcepacks", "zip"), shaders = files("shaderpacks", "zip");
		List<World> worlds = new ArrayList<>();
		Path saves = game().resolve("saves");
		if (Files.isDirectory(saves)) {
			try (Stream<Path> s = Files.list(saves)) {
				for (Path w : s.filter(p -> Files.isRegularFile(p.resolve("level.dat"))).sorted().toList()) {
					worlds.add(new World(w.getFileName().toString(), tree(w).stream().mapToLong(SharePack::length).sum()));
				}
			} catch (IOException ignored) {
				// dann ohne Welten
			}
		}
		return new Content(mods, packs, shaders, worlds, packs.stream().mapToLong(SharePack::length).sum(), shaders.stream().mapToLong(SharePack::length).sum());
	}

	// ---------- Packen ----------

	/** Packen und anbieten. Laeuft im Hintergrund, Stand im Job. */
	public static Job start(String to, Content c, Choice want) {
		Job old = sending;
		if (old != null) {
			old.cancel();
		}
		Job j = new Job(to);
		sending = j;
		if (!want.worlds().isEmpty()) { // offene Welt erst speichern
			var server = Minecraft.getInstance().getSingleplayerServer();
			if (server != null) {
				server.execute(() -> server.saveEverything(true, true, true));
			}
		}
		Thread t = new Thread(() -> {
			try {
				build(j, c, want);
			} catch (Exception e) {
				JenoXxClient.LOGGER.warn("Could not build the shared pack", e);
				j.fail(e instanceof Problem ? e.getMessage() : "The pack could not be built.");
				j.close();
			}
		}, "JenoXx-Share-Pack");
		t.setDaemon(true);
		t.start();
		return j;
	}

	private static final class Problem extends Exception {
		Problem(String m) {
			super(m);
		}
	}

	private static String hash(Path p, String algo) throws Exception {
		MessageDigest d = MessageDigest.getInstance(algo);
		try (InputStream in = Files.newInputStream(p)) {
			byte[] b = new byte[1 << 16];
			for (int n; (n = in.read(b)) > 0; ) {
				d.update(b, 0, n);
			}
		}
		return HexFormat.of().formatHex(d.digest());
	}

	/** Welche Dateien kennt Modrinth? Pruefsumme -> Datei mit Link. */
	private static JsonObject lookup(List<String> sha) throws Exception {
		JsonObject q = new JsonObject(), out = new JsonObject();
		JsonArray a = new JsonArray();
		sha.forEach(a::add);
		q.add("hashes", a);
		q.addProperty("algorithm", "sha1");
		HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create("https://api.modrinth.com/v2/version_files")).timeout(Duration.ofSeconds(25))
				.header("Content-Type", "application/json").header("User-Agent", "JenoXxClient").POST(HttpRequest.BodyPublishers.ofString(q.toString())).build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() != 200) {
			throw new Problem("Modrinth does not answer. Try again in a moment.");
		}
		for (var e : JsonParser.parseString(r.body()).getAsJsonObject().entrySet()) {
			for (JsonElement f : e.getValue().getAsJsonObject().getAsJsonArray("files")) {
				JsonObject o = f.getAsJsonObject();
				if (e.getKey().equals(str(o.getAsJsonObject("hashes"), "sha1")) && str(o, "url").startsWith("https://cdn.modrinth.com/")) {
					out.add(e.getKey(), o);
				}
			}
		}
		return out;
	}

	private static void build(Job j, Content c, Choice want) throws Exception {
		j.text = "Looking up your mods...";
		List<Path> linked = new ArrayList<>(c.mods());
		if (want.packs()) {
			linked.addAll(c.packs());
		}
		if (want.shaders()) {
			linked.addAll(c.shaders());
		}
		List<String> sha = new ArrayList<>();
		for (Path p : linked) {
			sha.add(hash(p, "SHA-1"));
			if (j.cancel) {
				return;
			}
		}
		JsonObject known = sha.isEmpty() ? new JsonObject() : lookup(sha);
		JsonArray files = new JsonArray();
		List<Path> raw = new ArrayList<>();
		List<String> missing = new ArrayList<>();
		int mods = 0;
		for (int i = 0; i < linked.size(); i++) {
			Path p = linked.get(i);
			String dir = p.getParent().getFileName().toString();
			JsonObject f = known.getAsJsonObject(sha.get(i));
			if (f == null) {
				if (dir.equals("mods")) {
					missing.add(p.getFileName().toString()); // nie die Datei selbst schicken
				} else {
					raw.add(p);
				}
				continue;
			}
			JsonObject o = new JsonObject(), h = new JsonObject(), env = new JsonObject();
			JsonArray dl = new JsonArray();
			dl.add(str(f, "url"));
			h.addProperty("sha1", sha.get(i));
			h.addProperty("sha512", str(f.getAsJsonObject("hashes"), "sha512"));
			env.addProperty("client", "required");
			env.addProperty("server", dir.equals("mods") ? "required" : "unsupported");
			o.addProperty("path", dir + "/" + p.getFileName());
			o.add("hashes", h);
			o.add("env", env);
			o.add("downloads", dl);
			o.addProperty("fileSize", Files.size(p));
			files.add(o);
			mods += dir.equals("mods") ? 1 : 0;
		}
		j.missing = missing;
		JsonObject idx = new JsonObject(), dep = new JsonObject();
		dep.addProperty("minecraft", JenoMenus.mcVersion());
		dep.addProperty("fabric-loader", net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("fabricloader").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse(""));
		idx.addProperty("formatVersion", 1);
		idx.addProperty("game", "minecraft");
		idx.addProperty("versionId", java.time.LocalDate.now().toString());
		idx.addProperty("name", want.name());
		idx.add("files", files);
		idx.add("dependencies", dep);

		Path game = game(), out = Files.createTempFile("jenoxx-share", ".mrpack");
		j.file = out;
		if (j.cancel) {
			Files.deleteIfExists(out);
			return;
		}
		j.text = "Packing...";
		j.total = raw.stream().mapToLong(SharePack::length).sum() + c.worlds().stream().filter(w -> want.worlds().contains(w.folder())).mapToLong(World::size).sum();
		try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(out)))) {
			z.putNextEntry(new ZipEntry("modrinth.index.json"));
			z.write(idx.toString().getBytes(StandardCharsets.UTF_8));
			z.closeEntry();
			if (want.settings()) {
				settings(z, game);
			}
			for (Path p : raw) {
				add(j, z, "overrides/" + p.getParent().getFileName() + "/" + p.getFileName(), p);
			}
			for (World w : c.worlds()) {
				if (!want.worlds().contains(w.folder())) {
					continue;
				}
				Path root = game.resolve("saves").resolve(w.folder());
				for (Path p : tree(root)) {
					String rel = root.relativize(p).toString().replace('\\', '/');
					if (!rel.equals("session.lock") && !BAD.contains(ext(p))) {
						add(j, z, "overrides/saves/" + w.folder() + "/" + rel, p);
					}
				}
			}
		}
		if (j.cancel) {
			Files.deleteIfExists(out);
			return;
		}
		long size = Files.size(out);
		if (size > MAX) {
			throw new Problem("Too big: " + size(size) + ". Up to " + size(MAX) + " work, so leave a world out.");
		}
		JsonObject o = new JsonObject();
		o.addProperty("n", want.name());
		o.addProperty("mc", JenoMenus.mcVersion());
		o.addProperty("mods", mods);
		o.addProperty("missing", missing.size());
		o.addProperty("rp", want.packs() ? c.packs().size() : 0);
		o.addProperty("sh", want.shaders() ? c.shaders().size() : 0);
		o.addProperty("set", want.settings() ? 1 : 0);
		JsonArray ws = new JsonArray();
		want.worlds().stream().limit(20).forEach(ws::add);
		o.add("w", ws);
		o.addProperty("size", size);
		o.addProperty("sha", hash(out, "SHA-256"));
		j.done = 0;
		j.total = size;
		j.text = "Waiting for " + j.who + "...";
		j.step = 1;
		Minecraft.getInstance().execute(() -> {
			if (!Share.send(j.who, "pack", o)) {
				j.fail("The pack could not be offered.");
			}
		});
	}

	private static void add(Job j, ZipOutputStream z, String name, Path p) throws Exception {
		if (j.cancel) {
			return;
		}
		try (InputStream in = Files.newInputStream(p)) {
			z.putNextEntry(new ZipEntry(name));
			byte[] b = new byte[1 << 16];
			for (int n; (n = in.read(b)) > 0; j.done += n) {
				z.write(b, 0, n);
			}
			z.closeEntry();
		} catch (java.nio.file.FileSystemException e) {
			JenoXxClient.LOGGER.warn("Share pack: skipped {}", name); // gerade gesperrt
		}
	}

	/** options.txt und config/, ohne alles, was nach Konto oder Privatem aussieht. */
	private static void settings(ZipOutputStream z, Path game) throws IOException {
		Path options = game.resolve("options.txt");
		if (Files.isRegularFile(options)) {
			text(z, "overrides/options.txt", Files.readAllLines(options).stream().filter(l -> !l.startsWith("lastServer:")).toList());
		}
		Path config = game.resolve("config");
		if (!Files.isDirectory(config)) {
			return;
		}
		for (Path p : tree(config)) {
			String rel = config.relativize(p).toString().replace('\\', '/');
			if (!CONFIG.contains(ext(p)) || SECRET_NAME.matcher(rel).find() || PLACE_NAME.matcher(rel).find() || rel.startsWith("jenoxx-") || Files.size(p) > 1 << 20) {
				continue;
			}
			String s;
			try {
				s = Files.readString(p);
			} catch (IOException e) {
				continue; // kein Text
			}
			if (rel.equals("jenoxxclient.properties")) {
				text(z, "overrides/config/" + rel, s.lines().filter(l -> !OWN_PRIVATE.matcher(l.split("=", 2)[0]).find() && !PLACE_TEXT.matcher(l).find()).toList());
			} else if (!SECRET_TEXT.matcher(s).find() && !PLACE_TEXT.matcher(s).find()) {
				text(z, "overrides/config/" + rel, s.lines().toList());
			}
		}
	}

	private static void text(ZipOutputStream z, String name, List<String> lines) throws IOException {
		z.putNextEntry(new ZipEntry(name));
		z.write(String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
		z.closeEntry();
	}

	// ---------- Senden ----------

	/** SHAREID id art code name: der Server hat das Angebot zugestellt. */
	static void onId(String[] p) {
		Job j = sending;
		if (p.length < 5 || !p[2].equals("pack") || j == null || j.step != 1) {
			return;
		}
		j.id = p[1];
		j.code = p[3];
		String base = FriendClient.serverBase();
		HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10)).buildAsync(URI.create(base + "/relay/host?code=" + j.code), new WebSocket.Listener() {
			@Override
			public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
				String m = data.toString();
				if (m.startsWith("OPEN\t") && j.step == 1) {
					j.step = 2;
					j.text = "Sending to " + j.who + "...";
					Thread t = new Thread(() -> upload(j, base, m.substring(5).trim()), "JenoXx-Share-Send");
					t.setDaemon(true);
					t.start();
				}
				ws.request(1);
				return null;
			}

			@Override
			public void onError(WebSocket ws, Throwable error) {
				j.fail("The connection was lost.");
			}
		}).whenComplete((ws, e) -> {
			if (e != null) {
				j.fail("The JenoXx server could not be reached.");
			} else {
				j.host = ws;
			}
		});
	}

	/** Der Server hat das Angebot abgelehnt (z. B. nicht online). */
	static void onError(String why) {
		Job j = sending;
		if (j != null && j.step == 1 && j.id.isEmpty()) {
			j.fail(why);
		}
	}

	/** Antwort des anderen; true = es ging um das Pack. */
	static boolean answered(String id, String how) {
		Job j = sending;
		if (j == null || !j.id.equals(id)) {
			return false;
		}
		if (how.equals("no") || how.equals("off")) {
			j.fail(how.equals("no") ? j.who + " said no thanks." : j.who + " does not want to get shared things.");
			j.close();
		} else if (how.equals("done")) {
			j.step = 3;
			j.close();
		}
		return true;
	}

	private static void upload(Job j, String base, String stream) {
		LinkedBlockingQueue<Long> acks = new LinkedBlockingQueue<>();
		WebSocket ws = null;
		try (InputStream in = new BufferedInputStream(Files.newInputStream(j.file))) {
			ws = HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10)).buildAsync(URI.create(base + "/relay/data?code=" + j.code + "&id=" + stream), new WebSocket.Listener() {
				@Override
				public CompletionStage<?> onText(WebSocket w, CharSequence data, boolean last) {
					try {
						acks.add(Long.parseLong(data.toString()));
					} catch (NumberFormatException ignored) {
						// nichts fuer uns
					}
					w.request(1);
					return null;
				}

				@Override
				public CompletionStage<?> onClose(WebSocket w, int code, String reason) {
					acks.add(-1L);
					return null;
				}

				@Override
				public void onError(WebSocket w, Throwable error) {
					acks.add(-1L);
				}
			}).get(15, TimeUnit.SECONDS);
			byte[] b = new byte[CHUNK];
			long sent = 0, got = 0;
			for (int n; (n = in.readNBytes(b, 0, CHUNK)) > 0; ) {
				ws.sendBinary(ByteBuffer.wrap(b, 0, n), true).get(60, TimeUnit.SECONDS);
				sent += n;
				// nicht mehr unterwegs haben, als der andere verarbeitet
				while (sent - got > WINDOW || sent == j.total && got < sent) {
					Long a = acks.poll(60, TimeUnit.SECONDS);
					if (a == null || a < 0 || j.cancel) {
						throw new IOException("stopped");
					}
					got = a;
					j.done = got;
				}
			}
			j.text = "Checking...";
		} catch (Exception e) {
			j.fail("The transfer stopped. Send it again.");
			j.close();
		} finally {
			if (ws != null) {
				ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
			}
		}
	}

	// ---------- Empfangen ----------

	/** Angebot annehmen: laden, pruefen, ablegen. */
	public static Job receive(Share.Offer o) {
		Job j = new Job(o.from());
		j.step = 2;
		j.text = "Getting the pack...";
		long size = 0;
		try {
			size = o.data().get("size").getAsLong();
		} catch (RuntimeException ignored) {
			// unten abgelehnt
		}
		if (size <= 0 || size > MAX || !o.code().matches("[a-f0-9]{24}")) {
			j.fail("This pack cannot be opened.");
			return j;
		}
		j.total = size;
		Thread t = new Thread(() -> {
			Path tmp = null;
			try {
				tmp = Files.createTempFile("jenoxx-shared", ".part");
				download(j, o.code(), tmp);
				if (!hash(tmp, "SHA-256").equalsIgnoreCase(str(o.data(), "sha"))) {
					throw new Problem("The file arrived damaged. Ask for it again.");
				}
				j.text = "Checking...";
				Path dir = inbox();
				Files.createDirectories(dir);
				String name = Share.clean(str(o.data(), "n"), 40).replaceAll("[^A-Za-z0-9._+()\\[\\] -]+", "_").trim();
				name = name.isEmpty() || name.startsWith(".") ? "Shared pack" : name;
				Path to = dir.resolve(name + ".mrpack");
				for (int i = 2; Files.exists(to); i++) {
					to = dir.resolve(name + " (" + i + ").mrpack");
				}
				Path part = dir.resolve(o.id().replaceAll("[^a-f0-9]", "") + ".part");
				try {
					sanitize(tmp, part);
					Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
				} finally {
					Files.deleteIfExists(part);
				}
				j.file = to;
				j.step = 3;
				Share.answer(o, "done");
			} catch (Exception e) {
				JenoXxClient.LOGGER.warn("Could not receive the shared pack", e);
				j.fail(e instanceof Problem ? e.getMessage() : "The transfer stopped. " + o.from() + " must stay online until it is done.");
			} finally {
				if (tmp != null) {
					try {
						Files.deleteIfExists(tmp);
					} catch (IOException ignored) {
						// Temp-Ordner
					}
				}
			}
		}, "JenoXx-Share-Receive");
		t.setDaemon(true);
		t.start();
		return j;
	}

	/** Die Leitung des Senders steht vielleicht noch nicht: ein paar Sekunden lang wieder versuchen. */
	private static WebSocket join(Job j, String code, WebSocket.Listener l) throws Exception {
		for (int i = 0; ; i++) {
			try {
				return HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10)).buildAsync(URI.create(FriendClient.serverBase() + "/relay/join?code=" + code), l).get(15, TimeUnit.SECONDS);
			} catch (java.util.concurrent.ExecutionException e) {
				if (i >= 7 || j.cancel) {
					throw e;
				}
				Thread.sleep(1000);
			}
		}
	}

	private static void download(Job j, String code, Path to) throws Exception {
		CompletableFuture<Void> end = new CompletableFuture<>();
		try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(to))) {
			WebSocket ws = join(j, code, new WebSocket.Listener() {
				@Override
				public CompletionStage<?> onBinary(WebSocket w, ByteBuffer data, boolean last) {
					byte[] b = new byte[data.remaining()];
					data.get(b);
					try {
						if (j.done + b.length > j.total) {
							throw new IOException("more than promised");
						}
						out.write(b);
						j.done += b.length;
						if (last) {
							w.sendText(String.valueOf(j.done), true);
						}
						if (j.done == j.total) {
							end.complete(null);
						}
					} catch (IOException e) {
						end.completeExceptionally(e);
					}
					w.request(1);
					return null;
				}

				@Override
				public CompletionStage<?> onClose(WebSocket w, int c, String reason) {
					end.completeExceptionally(new IOException("closed"));
					return null;
				}

				@Override
				public void onError(WebSocket w, Throwable error) {
					end.completeExceptionally(error);
				}
			});
			try {
				long seen = -1;
				while (!end.isDone()) { // solange etwas ankommt, darf es dauern
					try {
						end.get(45, TimeUnit.SECONDS);
					} catch (java.util.concurrent.TimeoutException e) {
						if (seen == j.done) {
							throw e;
						}
						seen = j.done;
					}
					if (j.cancel) {
						throw new IOException("cancelled");
					}
				}
				end.get();
			} finally {
				ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
			}
		}
	}

	private static boolean safePath(String s) {
		if (s.isEmpty() || s.length() > 400 || s.startsWith("/") || s.contains("\\") || s.contains(":")) {
			return false;
		}
		for (String seg : s.split("/", -1)) {
			if (seg.isEmpty() || seg.equals(".") || seg.equals("..") || seg.endsWith(".") || seg.endsWith(" ")) {
				return false;
			}
		}
		return s.chars().noneMatch(c -> c < 32);
	}

	/** Darf diese beigelegte Datei bleiben? Nie Programme, Einstellungen nur als Text. */
	static boolean allowed(String rel) {
		if (!safePath(rel)) {
			return false;
		}
		String e = ext(rel.substring(rel.lastIndexOf('/') + 1));
		if (rel.equals("options.txt")) {
			return true;
		}
		if (rel.startsWith("config/")) {
			return CONFIG.contains(e);
		}
		if (rel.startsWith("resourcepacks/") || rel.startsWith("shaderpacks/")) {
			return e.equals("zip") && rel.indexOf('/') == rel.lastIndexOf('/');
		}
		return rel.startsWith("saves/") && rel.split("/").length > 2 && !BAD.contains(e);
	}

	/** Neu zusammensetzen und dabei nur uebernehmen, was erlaubt ist. */
	static void sanitize(Path from, Path to) throws Exception {
		try (ZipFile zip = new ZipFile(from.toFile()); ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(to)))) {
			ZipEntry ie = zip.getEntry("modrinth.index.json");
			if (ie == null) {
				throw new Problem("This is not a pack.");
			}
			JsonObject idx;
			try (InputStream in = zip.getInputStream(ie)) {
				idx = JsonParser.parseString(new String(in.readNBytes(8 << 20), StandardCharsets.UTF_8)).getAsJsonObject();
			}
			JsonArray keep = new JsonArray();
			for (JsonElement e : idx.getAsJsonArray("files")) {
				JsonObject f = e.getAsJsonObject();
				String path = str(f, "path");
				boolean place = path.startsWith("mods/") && path.endsWith(".jar") || (path.startsWith("resourcepacks/") || path.startsWith("shaderpacks/")) && path.endsWith(".zip");
				boolean links = f.has("downloads") && !f.getAsJsonArray("downloads").isEmpty();
				for (JsonElement d : links ? f.getAsJsonArray("downloads") : new JsonArray()) {
					links &= "cdn.modrinth.com".equals(URI.create(d.getAsString()).getHost()) && d.getAsString().startsWith("https://");
				}
				if (place && links && safePath(path) && str(f.getAsJsonObject("hashes"), "sha1").matches("[a-f0-9]{40}")) {
					keep.add(f);
				}
			}
			idx.add("files", keep);
			idx.addProperty("name", Share.clean(str(idx, "name"), 40));
			out.putNextEntry(new ZipEntry("modrinth.index.json"));
			out.write(idx.toString().getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
			long total = 0;
			Set<String> seen = new HashSet<>();
			byte[] b = new byte[1 << 16];
			for (var en = zip.entries(); en.hasMoreElements(); ) {
				ZipEntry e = en.nextElement();
				String n = e.getName();
				if (e.isDirectory() || !n.startsWith("overrides/") || !allowed(n.substring(10)) || !seen.add(n.toLowerCase(Locale.ROOT))) {
					continue;
				}
				if (seen.size() > 60000) {
					throw new Problem("This pack has too many files.");
				}
				out.putNextEntry(new ZipEntry(n));
				try (InputStream in = zip.getInputStream(e)) {
					for (int r; (r = in.read(b)) > 0; ) {
						total += r;
						if (total > MAX_UNPACKED) {
							throw new Problem("This pack is too big.");
						}
						out.write(b, 0, r);
					}
				}
				out.closeEntry();
			}
		}
	}
}
