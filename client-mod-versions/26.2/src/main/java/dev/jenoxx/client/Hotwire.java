package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Mods, Resource Packs und Shader im Spiel dazuholen. Packs gehen immer sofort. Eine Mod geht sofort, wenn sie nur eigenen Code mitbringt:
 * dann meldet Hotwire sie beim Fabric Loader nach und startet sie. Mods, die den Code von Minecraft selbst aendern (Mixins), baut {@link HotwireLive}
 * ein, sobald keine Welt offen ist: dafuer einmal neu betreten. Was auch so nicht geht, liegt bereit und ist nach einem Schnell-Neustart da.
 * Es wird nie etwas ohne Klick geholt, und jede Datei von Modrinth wird mit ihrer Pruefsumme verglichen.
 */
public final class Hotwire {
	static final int MODS = 0, PACKS = 1, SHADERS = 2, FILES = 3;
	static final int NONE = 0, WORKING = 1, LIVE = 2, RESTART = 3, FAILED = 4, THERE = 5, REJOIN = 6;
	private static final String API = "https://api.modrinth.com/v2/", CDN = "https://cdn.modrinth.com/";
	private static final long MAX = 250L << 20;
	static HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-Hotwire");
		t.setDaemon(true);
		return t;
	});

	/** Ein Treffer der Suche. */
	record Found(String id, String name, String text, String author, long downloads, int color) {}

	/** Was aus einem Klick geworden ist. */
	static final class Item {
		volatile int state = NONE;
		volatile String text = "";
		final List<Path> added = new ArrayList<>();
		String pack = ""; // angeschaltetes Resource Pack
	}

	private static final Map<String, Item> ITEMS = new ConcurrentHashMap<>();
	/** Mods, die erst nach dem Neustart laufen, und solche, die hier schon gestartet wurden: id -> Name. */
	static final Map<String, String> WAITING = new ConcurrentHashMap<>(), STARTED = new ConcurrentHashMap<>();
	/** Solange eine neue Mod startet: ihre Tasten sammelt {@code HotwireKeysMixin} ein. */
	static volatile boolean starting;
	private static boolean newKeys;
	/** Womit Minecraft gestartet wurde; manche Mods wollen das in ihrem Start-Aufruf sehen. */
	public static net.minecraft.client.main.GameConfig config;

	/** Fertig geholte Mods, die beim naechsten Verlassen der Welt eingebaut werden. */
	private record Later(List<Part> all, List<Part> own, Item item) {}

	private static final List<Later> LATER = new java.util.concurrent.CopyOnWriteArrayList<>();
	/** Mods, die beim naechsten Betreten der Welt starten (damit andere schon auf sie bauen koennen). */
	private static final Map<String, Part> COMING = new ConcurrentHashMap<>();

	private Hotwire() {}

	static Item item(String id) {
		return ITEMS.computeIfAbsent(id, k -> new Item());
	}

	static Path game() {
		return Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize();
	}

	public static String status() {
		return !LATER.isEmpty() ? "Rejoin your world to start " + LATER.size() : !WAITING.isEmpty() ? WAITING.size() + " waiting for a restart" : !STARTED.isEmpty() ? STARTED.size() + " added without a restart" : "Add mods while you play";
	}

	// ---------- Modrinth ----------

	private static JsonElement get(String path) throws Exception {
		HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(API + path)).timeout(Duration.ofSeconds(20)).header("User-Agent", "JenoXxClient").build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() != 200) {
			throw new Problem("Modrinth does not answer. Try again in a moment.");
		}
		return JsonParser.parseString(r.body());
	}

	static final class Problem extends Exception {
		String mod; // die Mod, an der es liegt (falls bekannt)
		Problem(String m) {
			super(m);
		}
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	private static final Map<String, List<Found>> SEEN = new java.util.concurrent.ConcurrentHashMap<>();

	static CompletableFuture<List<Found>> search(int kind, String query, int from) {
		String key = kind + "|" + from + "|" + query.strip().toLowerCase(Locale.ROOT);
		List<Found> old = SEEN.get(key);
		if (old != null) {
			return CompletableFuture.completedFuture(old);
		}
		return CompletableFuture.supplyAsync(() -> {
			try {
				String mc = JenoMenus.mcVersion();
				String facets = "[[\"project_type:" + (kind == MODS ? "mod" : kind == PACKS ? "resourcepack" : "shader") + "\"],[\"versions:" + mc + "\"]"
						+ (kind == MODS ? ",[\"categories:fabric\"],[\"client_side:required\",\"client_side:optional\"]" : kind == SHADERS ? ",[\"categories:iris\"]" : "") + "]";
				JsonObject o = get("search?limit=20&offset=" + from + "&index=" + (query.isBlank() ? "downloads" : "relevance") + "&query=" + enc(query.strip()) + "&facets=" + enc(facets)).getAsJsonObject();
				List<Found> l = new ArrayList<>();
				for (JsonElement e : o.getAsJsonArray("hits")) {
					JsonObject h = e.getAsJsonObject();
					String id = SharePack.str(h, "project_id"), icon = SharePack.str(h, "icon_url");
					l.add(new Found(id, SharePack.str(h, "title"), SharePack.str(h, "description"), SharePack.str(h, "author"),
							h.has("downloads") ? h.get("downloads").getAsLong() : 0, h.has("color") && h.get("color").isJsonPrimitive() ? h.get("color").getAsInt() : 0x5A6270));
					if (icon.startsWith(CDN)) {
						HotwireIcons.want(id, icon);
					}
				}
				if (SEEN.size() > 60) {
					SEEN.clear();
				}
				SEEN.put(key, l);
				return l;
			} catch (Exception e) {
				throw new java.util.concurrent.CompletionException(e instanceof Problem ? e : new Problem("No connection to Modrinth."));
			}
		});
	}

	/** Das Original eines Bildes, falls die kleine Vorschau ein Format hat, das wir nicht lesen koennen. */
	static String original(String project) throws Exception {
		String u = SharePack.str(get("project/" + enc(project)).getAsJsonObject(), "raw_icon_url");
		return u.startsWith(CDN) && u.matches("(?i).*\\.(png|jpe?g|gif)") ? u : "";
	}

	private record File(String project, String name, String url, String sha512, long size, List<String> needs) {}

	/** Beste Datei eines Projekts fuer diese Minecraft-Version: lieber fertig als Beta. */
	private static File pick(int kind, String project) throws Exception {
		JsonArray all = get("project/" + enc(project) + "/version?game_versions=" + enc("[\"" + JenoMenus.mcVersion() + "\"]")
				+ (kind == PACKS ? "" : "&loaders=" + enc(kind == MODS ? "[\"fabric\"]" : "[\"iris\"]"))).getAsJsonArray();
		JsonObject best = null;
		for (JsonElement e : all) {
			JsonObject v = e.getAsJsonObject();
			if (best == null || !"release".equals(SharePack.str(best, "version_type")) && "release".equals(SharePack.str(v, "version_type"))) {
				best = v;
			}
		}
		if (best == null) {
			throw new Problem("There is no version for Minecraft " + JenoMenus.mcVersion() + ".");
		}
		JsonObject f = null;
		for (JsonElement e : best.getAsJsonArray("files")) {
			if (f == null || e.getAsJsonObject().get("primary").getAsBoolean()) {
				f = e.getAsJsonObject();
			}
		}
		if (f == null || !SharePack.str(f, "url").startsWith(CDN)) {
			throw new Problem("Modrinth has no file for it.");
		}
		List<String> needs = new ArrayList<>();
		if (kind == MODS) {
			for (JsonElement e : best.getAsJsonArray("dependencies")) {
				JsonObject d = e.getAsJsonObject();
				if ("required".equals(SharePack.str(d, "dependency_type")) && !SharePack.str(d, "project_id").isEmpty()) {
					needs.add(SharePack.str(d, "project_id"));
				}
			}
		}
		return new File(project, SharePack.str(f, "filename"), SharePack.str(f, "url"), SharePack.str(f.getAsJsonObject("hashes"), "sha512"), f.get("size").getAsLong(), needs);
	}

	private static final int PART = 256 << 10;
	private static final java.util.concurrent.ExecutorService PARTS = Executors.newFixedThreadPool(12, r -> {
		Thread t = new Thread(r, "JenoXx-Hotwire-Load");
		t.setDaemon(true);
		return t;
	});

	/** Viele Anschluesse bremsen jede einzelne Verbindung, darum kommt die Datei in mehreren Teilen gleichzeitig. */
	private static Path download(File f, Item it) throws Exception {
		if (f.size > MAX || f.size <= 0) {
			throw new Problem("The file is too big.");
		}
		byte[] all = new byte[(int) f.size];
		java.util.concurrent.atomic.AtomicLong done = new java.util.concurrent.atomic.AtomicLong();
		List<java.util.concurrent.Future<?>> jobs = new ArrayList<>();
		for (int at = 0; at < all.length; at += PART) {
			int from = at, to = Math.min(all.length, at + PART);
			jobs.add(PARTS.submit(() -> {
				for (int attempt = 1; ; attempt++) {
					try {
						part(f.url, all, from, to);
						it.text = "Loading " + Math.min(100, done.addAndGet(to - from) * 100 / f.size) + "%";
						return null;
					} catch (IOException e) {
						if (attempt == 3) {
							throw e;
						}
						Thread.sleep(400L * attempt);
					}
				}
			}));
		}
		try {
			for (var j : jobs) {
				j.get();
			}
		} catch (java.util.concurrent.ExecutionException e) {
			jobs.forEach(j -> j.cancel(true));
			throw e.getCause() instanceof Exception x ? x : e;
		}
		if (!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(all)).equalsIgnoreCase(f.sha512)) {
			throw new Problem("The download was damaged. Please try again.");
		}
		Path tmp = Files.createTempFile("jenoxx-hotwire", ".part");
		Files.write(tmp, all);
		return tmp;
	}

	private static void part(String url, byte[] all, int from, int to) throws IOException, InterruptedException {
		HttpResponse<InputStream> r = HotwireIcons.LINES.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).header("User-Agent", "JenoXxClient").header("Range", "bytes=" + from + "-" + (to - 1)).build(), HttpResponse.BodyHandlers.ofInputStream());
		try (InputStream in = r.body()) {
			if (r.statusCode() == 200) {
				in.skipNBytes(from); // dieser Server kennt keine Teile
			} else if (r.statusCode() != 206) {
				throw new IOException("HTTP " + r.statusCode());
			}
			if (in.readNBytes(all, from, to - from) != to - from) {
				throw new IOException("ended too early");
			}
		}
	}

	/** Dateiname ohne Ordner und Sonderzeichen. */
	private static String clean(String name, String ext) throws Problem {
		String n = name.replaceAll("[^A-Za-z0-9 ._+()\\[\\]-]", "_").strip();
		if (n.startsWith(".") || !n.toLowerCase(Locale.ROOT).endsWith(ext)) {
			throw new Problem("This file type does not work here.");
		}
		return n;
	}

	// ---------- Dazuholen ----------

	static void add(int kind, String project) {
		Item it = item(project);
		if (it.state == WORKING) {
			return;
		}
		it.state = WORKING;
		it.text = "Looking...";
		WORK.execute(() -> {
			try {
				if (kind == MODS) {
					mods(project, it);
				} else {
					pack(kind, project, it);
				}
			} catch (Exception e) {
				failed(it, e);
			}
		});
	}

	private static void failed(Item it, Exception e) {
		if (!(e instanceof Problem)) {
			JenoXxClient.LOGGER.warn("Hotwire", e);
		}
		it.text = e instanceof Problem ? e.getMessage() : "That did not work. Is the internet on?";
		it.state = FAILED;
	}

	private static void pack(int kind, String project, Item it) throws Exception {
		File f = pick(kind, project);
		Path tmp = download(f, it), dir = game().resolve(kind == PACKS ? "resourcepacks" : "shaderpacks");
		Files.createDirectories(dir);
		Path to = dir.resolve(clean(f.name, ".zip"));
		if (Files.exists(to)) {
			Files.delete(tmp);
		} else {
			Files.move(tmp, to);
			it.added.add(to);
		}
		if (!Settings.HW_PACKS.bool()) {
			it.text = "Saved. Turn it on in the options.";
			it.state = THERE;
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (kind == PACKS) {
				it.pack = "file/" + to.getFileName();
				usePack(mc, it.pack, true);
				it.text = "On now";
				it.state = LIVE;
			} else {
				boolean ok = useShader(to.getFileName().toString());
				it.text = ok ? "On now" : FabricLoader.getInstance().isModLoaded("iris") ? "Saved. Pick it in the shader menu." : "Saved. Shaders need the mod Iris.";
				it.state = ok ? LIVE : THERE;
			}
		});
	}

	private static void usePack(Minecraft mc, String id, boolean on) {
		var repo = mc.getResourcePackRepository();
		repo.reload();
		List<String> sel = new ArrayList<>(repo.getSelectedIds());
		sel.remove(id);
		if (on) {
			sel.add(id);
		}
		repo.setSelected(sel);
		mc.options.updateResourcePacks(repo);
	}

	/** Shader gleich anschalten; geht nur mit Iris. */
	private static boolean useShader(String file) {
		try {
			Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
			Object conf = iris.getMethod("getIrisConfig").invoke(null);
			conf.getClass().getMethod("setShaderPackName", String.class).invoke(conf, file);
			conf.getClass().getMethod("setShadersEnabled", boolean.class).invoke(conf, true);
			conf.getClass().getMethod("save").invoke(conf);
			iris.getMethod("reload").invoke(null);
			return true;
		} catch (ReflectiveOperationException | LinkageError e) {
			return false;
		}
	}

	/** Eine Mod mit allem, was sie braucht. */
	private static void mods(String project, Item it) throws Exception {
		Map<String, Path> got = new LinkedHashMap<>(); // erst das Noetige, dann die Mod selbst
		Map<Path, String> names = new HashMap<>();
		try {
			fetch(project, it, got, names, new ArrayList<>(), 0);
			install(got.values().stream().toList(), names, it);
		} finally {
			for (Path p : got.values()) {
				Files.deleteIfExists(p);
			}
		}
	}

	private static void fetch(String project, Item it, Map<String, Path> got, Map<Path, String> names, List<String> seen, int deep) throws Exception {
		if (seen.contains(project) || deep > 6 || seen.size() > 25) {
			return;
		}
		seen.add(project);
		if (project.equals("P7dR8mSH") && FabricLoader.getInstance().isModLoaded("fabric-api")) {
			return;
		}
		File f = pick(MODS, project);
		Path p = download(f, it);
		String id = SharePack.str(json(p), "id");
		if (deep > 0 && (FabricLoader.getInstance().isModLoaded(id) || WAITING.containsKey(id) || got.containsKey(id))) {
			Files.delete(p);
			return;
		}
		for (String n : f.needs) {
			fetch(n, it, got, names, seen, deep + 1);
		}
		got.put(id, p);
		names.put(p, clean(f.name, ".jar"));
	}

	/** Eine Jar, die auf das Fenster gezogen wurde oder schon im mods-Ordner liegt. */
	static void addFile(Path jar) {
		Item it = item(jar.toString());
		if (it.state == WORKING) {
			return;
		}
		it.state = WORKING;
		it.text = "Checking...";
		WORK.execute(() -> {
			try {
				install(List.of(jar), Map.of(jar, clean(jar.getFileName().toString(), ".jar")), it);
			} catch (Exception e) {
				failed(it, e);
			}
		});
	}

	static JsonObject json(Path jar) throws Exception {
		try (ZipFile z = new ZipFile(jar.toFile())) {
			ZipEntry e = z.getEntry("fabric.mod.json");
			if (e == null) {
				throw new Problem("This is not a Fabric mod.");
			}
			try (InputStream in = z.getInputStream(e)) {
				com.google.gson.stream.JsonReader r = new com.google.gson.stream.JsonReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
				r.setLenient(true); // manche Mods haben Zeilenumbrueche im Text
				return JsonParser.parseReader(r).getAsJsonObject();
			}
		} catch (java.util.zip.ZipException e) {
			throw new Problem("This file is damaged.");
		}
	}

	static String nameOf(JsonObject j) {
		String n = SharePack.str(j, "name");
		return n.isEmpty() ? SharePack.str(j, "id") : n;
	}

	private static void install(List<Path> jars, Map<Path, String> names, Item it) throws Exception {
		List<Part> parts = new ArrayList<>();
		for (Path p : jars) {
			parts.add(read(p));
		}
		for (Part p : parts) { // nichts ablegen, womit Minecraft danach nicht mehr startet
			fits(p, parts);
		}
		Path dir = game().resolve("mods");
		Files.createDirectories(dir);
		boolean live = Settings.HW_LIVE.bool();
		for (Part p : parts) {
			Path to = dir.resolve(names.get(p.jar));
			if (!p.jar.toAbsolutePath().normalize().equals(to)) {
				if (FabricLoader.getInstance().isModLoaded(p.id())) {
					throw new Problem(p.name() + " is already running. Update it in the launcher.");
				}
				if (!Files.exists(to)) {
					Files.copy(p.jar, to);
					it.added.add(to);
				}
			}
			live &= p.why.isEmpty() && !FabricLoader.getInstance().isModLoaded(p.id());
		}
		if (!live) {
			parts.forEach(p -> WAITING.put(p.id(), p.name()));
			String why = parts.stream().map(p -> p.why).filter(w -> !w.isEmpty()).findFirst().orElse("");
			it.text = why.isEmpty() ? "Ready after a restart" : why;
			it.state = RESTART;
			return;
		}
		// aus einer Kopie starten: so bleibt die Datei im mods-Ordner frei
		Path run = game().resolve(".jenoxx-hotwire");
		Files.createDirectories(run);
		List<Part> all = new ArrayList<>();
		for (Part p : parts) {
			unpack(p, run, all);
		}
		if (all.stream().anyMatch(p -> p.deep)) {
			all.forEach(p -> COMING.put(p.id(), p));
			parts.forEach(p -> COMING.put(p.id(), p));
		}
		Minecraft mc = Minecraft.getInstance();
		Later l = new Later(all, parts, it);
		mc.execute(() -> {
			if (all.stream().anyMatch(p -> p.deep) && mc.level != null) {
				LATER.add(l);
				it.text = "Rejoin your world to start it";
				it.state = REJOIN;
			} else {
				run(mc, l, false);
				finish(mc);
			}
		});
	}

	private static void run(Minecraft mc, Later l, boolean ready) {
		l.item.text = "Starting...";
		try {
			if (!ready) {
				prepare(l.all);
			}
			start(mc, l.all);
			l.own.forEach(p -> STARTED.put(p.id(), p.name()));
			again = mc.level != null;
			l.item.text = "Running now";
			l.item.state = LIVE;
		} catch (Throwable e) {
			JenoXxClient.LOGGER.warn("Hotwire could not start {}", l.own.get(l.own.size() - 1).id(), e);
			later(l);
			try { // ihr Umbau muss wieder heraus, sonst stuerzt Minecraft spaeter darueber ab
				List<net.fabricmc.loader.api.ModContainer> out = new ArrayList<>();
				l.own.forEach(p -> FabricLoader.getInstance().getModContainer(p.id()).ifPresent(out::add));
				if (l.all.stream().anyMatch(p -> p.deep) && !out.isEmpty()) {
					HotwireLive.undo(out);
				}
				Loader.remove(out);
			} catch (Throwable x) {
				JenoXxClient.LOGGER.warn("Hotwire undo", x);
			}
		}
	}

	/** Warten fertige Mods darauf, dass die Welt neu betreten wird? */
	static int rejoin() {
		return LATER.size();
	}

	private static void later(Later l) {
		l.own.forEach(p -> WAITING.put(p.id(), p.name()));
		l.item.text = "Ready after a restart";
		l.item.state = RESTART;
	}

	/** Die Mod id und alle, die ohne sie nicht gehen. */
	private static List<Later> needs(List<Later> all, String id) {
		List<Later> out = new ArrayList<>();
		if (id == null) {
			return out;
		}
		Set<String> gone = new java.util.HashSet<>(Set.of(id));
		for (boolean more = true; more; ) {
			more = false;
			for (Later l : all) {
				if (!out.contains(l) && (l.all.stream().anyMatch(p -> gone.contains(p.id())) || l.own.stream().flatMap(p -> p.meta.getDependencies().stream())
						.anyMatch(d -> d.getKind() == ModDependency.Kind.DEPENDS && gone.contains(d.getModId())))) {
					out.add(l);
					l.own.forEach(p -> gone.add(p.id()));
					more = true;
				}
			}
		}
		return out;
	}

	/** Keine Welt offen: jetzt alles einbauen, was wartet. */
	static void build(Minecraft mc) {
		List<Later> l = List.copyOf(LATER);
		LATER.clear();
		COMING.clear();
		if (l.isEmpty()) {
			return;
		}
		boolean ready = false;
		while (l.size() > 1 && !ready) { // alles auf einmal geht viel schneller; klappt das nicht, dann einzeln
			try {
				prepare(l.stream().flatMap(x -> x.all.stream()).toList());
				ready = true;
			} catch (Problem e) { // genau diese Mod (und was auf sie baut) wartet auf den Neustart
				List<Later> bad = needs(l, e.mod);
				if (bad.isEmpty()) {
					break;
				}
				bad.forEach(x -> later(x));
				l = l.stream().filter(x -> !bad.contains(x)).toList();
			} catch (Throwable e) {
				JenoXxClient.LOGGER.warn("Hotwire starts the mods one by one", e);
				break;
			}
		}
		for (Later x : l) {
			run(mc, x, ready);
		}
		finish(mc);
	}

	/** Alles, was dieser Klick abgelegt hat, wieder ausschalten (die Datei bleibt als .disabled liegen). */
	static void undo(Item it) {
		if (!it.pack.isEmpty()) { // ein Pack laesst sich sofort wieder ausschalten, die Datei bleibt fuer spaeter
			usePack(Minecraft.getInstance(), it.pack, false);
			it.pack = "";
			it.added.clear();
			it.text = "Turned off";
			it.state = THERE;
			return;
		}
		for (Path p : List.copyOf(it.added)) {
			try {
				String id = p.toString().endsWith(".jar") ? SharePack.str(json(p), "id") : "";
				Files.move(p, p.resolveSibling(p.getFileName() + ".disabled"), StandardCopyOption.REPLACE_EXISTING);
				WAITING.remove(id);
				LATER.removeIf(l -> l.item == it);
				COMING.clear();
				LATER.forEach(l -> l.all.forEach(q -> COMING.put(q.id(), q)));
			} catch (Exception e) {
				JenoXxClient.LOGGER.warn("Hotwire could not turn off {}", p, e);
			}
		}
		it.added.clear();
		it.text = it.state == LIVE ? "Off after the next start" : "";
		it.state = it.state == LIVE ? THERE : NONE;
	}

	// ---------- Geht es ohne Neustart? ----------

	/** Eine gelesene Mod; why = warum sie einen Neustart braucht, leer = geht sofort. */
	static final class Part {
		final Path jar;
		final JsonObject json;
		LoaderModMetadata meta;
		String why = "";
		boolean assets;
		boolean deep; // baut Minecraft selbst um: nur ohne offene Welt
		boolean fresh; // bringt neue Items, Bloecke, Toene ... mit
		final List<String> nested = new ArrayList<>();

		Part(Path jar, JsonObject json) {
			this.jar = jar;
			this.json = json;
		}

		String id() {
			return meta.getId();
		}

		String name() {
			return meta.getName();
		}
	}

	private static final String CODE = "Changes Minecraft itself: after a restart", NEW = "Adds new things: after a restart";
	/** Mods, die Minecraft von Grund auf umbauen und dabei schon beim Start dabei sein muessen. */
	private static final Set<String> ROOTS = Set.of("sodium", "iris", "lithium", "c2me", "ferritecore", "vulkanmod", "modernfix", "distanthorizons", "krypton", "immediatelyfast", "starlight", "scalablelux", "essential", "fabric-api");

	static Part read(Path jar) throws Exception {
		Part p = new Part(jar, json(jar));
		try (ZipFile z = new ZipFile(jar.toFile())) {
			p.meta = Loader.parse(z.getInputStream(z.getEntry("fabric.mod.json")), jar.toString());
			if (!p.meta.loadsInEnvironment(net.fabricmc.api.EnvType.CLIENT)) {
				throw new Problem(p.name() + " is only for servers.");
			}
			if (!p.meta.getMixinConfigs(net.fabricmc.api.EnvType.CLIENT).isEmpty() || p.json.has("accessWidener") || p.json.has("classTweaker")) {
				p.deep = true;
				p.why = HotwireLive.ready() && !ROOTS.contains(p.id()) ? "" : CODE;
			} else if (!HotwireLive.ready() && (!p.meta.getLanguageAdapterDefinitions().isEmpty() || p.meta.getEntrypointKeys().contains("preLaunch"))) {
				p.why = NEW;
			}
			boolean live = HotwireLive.ready();
			for (var e = z.entries(); e.hasMoreElements(); ) {
				ZipEntry f = e.nextElement();
				String n = f.getName();
				if (n.startsWith("assets/")) {
					p.assets = true;
				} else if (n.startsWith("data/") && !f.isDirectory()) {
					p.why = p.why.isEmpty() && n.contains("/worldgen/") && !live ? NEW : p.why;
					p.deep |= live; // Rezepte, Loot und Welt-Sachen liest Minecraft beim Betreten der Welt
				} else if (p.why.isEmpty() && !p.fresh && n.endsWith(".class") && f.getSize() < 8 << 20) {
					try (InputStream in = z.getInputStream(f)) {
						if (early(new String(in.readAllBytes(), StandardCharsets.ISO_8859_1))) {
							p.fresh = p.deep = true;
							p.why = live ? "" : NEW;
						}
					}
				}
			}
			if (p.json.has("jars")) {
				for (JsonElement e : p.json.getAsJsonArray("jars")) {
					p.nested.add(SharePack.str(e.getAsJsonObject(), "file"));
				}
			}
			for (String n : p.nested) {
				if (p.why.isEmpty()) {
					Path t = extract(z, n);
					try {
						Part q = read(t);
						if (!FabricLoader.getInstance().isModLoaded(q.id())) {
							p.why = q.why;
							p.deep |= q.deep;
							p.fresh |= q.fresh;
						}
					} finally {
						Files.deleteIfExists(t);
					}
				}
			}
		}
		return p;
	}

	/** Meldet die Klasse etwas an, das nur beim Start von Minecraft geht (Bloecke, Items, Start-Ereignisse)? */
	private static boolean early(String c) {
		return c.contains("FabricRegistryBuilder")
				|| c.contains("(Lnet/minecraft/class_2378;") || c.contains("(Lnet/minecraft/core/Registry;");
	}

	private static Path extract(ZipFile z, String name) throws IOException, Problem {
		ZipEntry e = z.getEntry(name);
		if (e == null) {
			throw new Problem("This file is damaged.");
		}
		Path t = Files.createTempFile("jenoxx-hotwire", ".jar");
		try (InputStream in = z.getInputStream(e)) {
			Files.copy(in, t, StandardCopyOption.REPLACE_EXISTING);
		}
		return t;
	}

	/** Passt die Mod zu Minecraft, Loader und den anderen Mods? */
	private static void fits(Part p, List<Part> with) throws Exception {
		for (ModDependency d : p.meta.getDependencies()) {
			ModDependency.Kind k = d.getKind();
			if (k != ModDependency.Kind.DEPENDS && k != ModDependency.Kind.BREAKS) {
				continue;
			}
			String id = d.getModId();
			var have = FabricLoader.getInstance().getModContainer(id).map(m -> m.getMetadata().getVersion())
					.or(() -> java.util.stream.Stream.concat(with.stream(), COMING.values().stream()).filter(o -> o.id().equals(id) || o.meta.getProvides().contains(id)).map(o -> (net.fabricmc.loader.api.Version) o.meta.getVersion()).findFirst());
			if (k == ModDependency.Kind.DEPENDS && !FabricLoader.getInstance().isModLoaded(id)) { // erst nach der Mod starten, die sie braucht
				p.deep |= COMING.containsKey(id);
				p.why = p.why.isEmpty() && WAITING.containsKey(id) ? CODE : p.why;
			}
			if (k == ModDependency.Kind.BREAKS) {
				if (have.isPresent() && d.matches(have.get())) {
					throw new Problem(p.name() + " does not work together with " + id + ".");
				}
			} else if (have.isEmpty()) {
				if (!WAITING.containsKey(id) && !inside(p, id)) {
					throw new Problem("Needs the mod " + id + " first.");
				}
			} else if (!d.matches(have.get())) {
				throw new Problem(id.equals("minecraft") ? "Made for another Minecraft version." : "Needs another version of " + id + ".");
			}
		}
	}

	private static boolean inside(Part p, String id) throws Exception {
		try (ZipFile z = new ZipFile(p.jar.toFile())) {
			for (String n : p.nested) {
				Path t = extract(z, n);
				try {
					JsonObject j = json(t);
					if (SharePack.str(j, "id").equals(id) || j.has("provides") && j.getAsJsonArray("provides").toString().contains("\"" + id + "\"") || j.has("jars") && inside(read(t), id)) {
						return true;
					}
				} finally {
					Files.deleteIfExists(t);
				}
			}
		}
		return false;
	}

	private static void unpack(Part p, Path dir, List<Part> out) throws Exception {
		if (FabricLoader.getInstance().isModLoaded(p.id()) || out.stream().anyMatch(o -> o.id().equals(p.id()))) {
			return;
		}
		Path to = Files.createTempFile(dir, p.id() + "-", ".jar");
		Files.copy(p.jar, to, StandardCopyOption.REPLACE_EXISTING);
		try (ZipFile z = new ZipFile(to.toFile())) {
			for (String n : p.nested) {
				Path t = extract(z, n);
				try {
					unpack(read(t), dir, out);
				} finally {
					Files.deleteIfExists(t);
				}
			}
		}
		Part q = new Part(to, p.json);
		q.meta = p.meta;
		q.assets = p.assets;
		q.deep = p.deep;
		q.fresh = p.fresh;
		out.add(q);
	}

	// ---------- Starten ----------

	private static void prepare(List<Part> parts) throws Throwable {
		List<net.fabricmc.loader.api.ModContainer> mods = new ArrayList<>();
		for (Part p : parts) {
			if (!FabricLoader.getInstance().isModLoaded(p.id())) { // zwei Mods koennen dieselbe Bibliothek mitbringen
				mods.add(Loader.add(p.jar, p.meta));
			}
		}
		try {
			Loader.languages(mods);
			if (parts.stream().anyMatch(p -> p.deep)) {
				HotwireLive.build(mods);
			}
			Loader.entries(mods);
		} catch (Throwable e) {
			Loader.remove(mods);
			throw e;
		}
	}

	private static final Set<String> RAN = new java.util.HashSet<>();
	private static boolean assets;

	private static void start(Minecraft mc, List<Part> parts) throws Throwable {
		List<net.fabricmc.loader.api.ModContainer> mods = new ArrayList<>();
		for (Part p : parts) {
			if (RAN.add(p.id())) {
				mods.add(FabricLoader.getInstance().getModContainer(p.id()).orElseThrow());
				assets |= p.assets;
			}
		}
		newKeys = false;
		starting = true;
		Object[] before = handlers();
		boolean fresh = mc.level == null || parts.stream().anyMatch(p -> p.fresh);
		try {
			if (fresh) {
				HotRegistry.all(true);
			}
			for (var m : mods) {
				Loader.run(m, "preLaunch", net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint.class, net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint::onPreLaunch);
			}
			for (var m : mods) {
				Loader.run(m, "main", net.fabricmc.api.ModInitializer.class, net.fabricmc.api.ModInitializer::onInitialize);
			}
			for (var m : mods) {
				Loader.run(m, "client", net.fabricmc.api.ClientModInitializer.class, net.fabricmc.api.ClientModInitializer::onInitializeClient);
			}
			HotwireLive.repeat(mods);
		} finally {
			starting = false;
			if (fresh) {
				HotRegistry.all(false);
			}
		}
		if (newKeys) { // Tasten eintragen und gespeicherte Belegung lesen
			mc.options.save();
			mc.options.load();
			KeyMapping.resetMapping();
		}
		List<Object> old = List.of(before);
		for (Object h : handlers()) { // "Minecraft ist gestartet" war schon: nur den neuen Mods noch sagen
			if (!old.contains(h)) {
				((net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.ClientStarted) h).onClientStarted(mc);
			}
		}
	}

	/** Bilder, Texte und Toene der neuen Mods laden. */
	private static void finish(Minecraft mc) {
		if (assets) {
			assets = false;
			mc.getResourcePackRepository().reload();
			mc.reloadResourcePacks();
		}
	}

	private static Object[] handlers() {
		try {
			var e = net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED;
			return ((Object[]) HotwireLive.field(e.getClass(), "handlers").get(e)).clone();
		} catch (ReflectiveOperationException | RuntimeException e) {
			return new Object[0];
		}
	}

	/** Eine neue Mod meldet waehrend des Spiels eine Taste an: Fabric wuerde das ablehnen, darum tragen wir sie selbst ein. true = erledigt. */
	@SuppressWarnings("unchecked")
	public static boolean key(KeyMapping k, Class<?> registry) {
		if (!starting) {
			return false;
		}
		try {
			for (var f : registry.getDeclaredFields()) {
				if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && Collection.class.isAssignableFrom(f.getType()) && f.getName().startsWith("MODDED")) {
					f.setAccessible(true);
					((Collection<KeyMapping>) f.get(null)).add(k);
					newKeys = true;
					return true;
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			JenoXxClient.LOGGER.warn("Hotwire key", e);
		}
		return false;
	}

	/** Der Fabric Loader hat dafuer keine offizielle Tuer; aendert er sich, faellt Hotwire auf den Neustart zurueck. */
	private static final class Loader {
		private static final Object LOADER = FabricLoader.getInstance();
		private static final String IMPL = "net.fabricmc.loader.impl.";

		private static java.lang.reflect.Method method(Class<?> c, String name, int count) throws NoSuchMethodException {
			for (var m : c.getDeclaredMethods()) {
				if (m.getName().equals(name) && m.getParameterCount() == count) {
					m.setAccessible(true);
					return m;
				}
			}
			throw new NoSuchMethodException(name);
		}

		private static Object field(String name) throws ReflectiveOperationException {
			var f = LOADER.getClass().getDeclaredField(name);
			f.setAccessible(true);
			return f.get(LOADER);
		}

		static LoaderModMetadata parse(InputStream in, String path) throws Exception {
			try (InputStream i = new ByteArrayInputStream(in.readAllBytes())) {
				Class<?> versions = Class.forName(IMPL + "metadata.VersionOverrides"), deps = Class.forName(IMPL + "metadata.DependencyOverrides");
				Object v = versions.getConstructor().newInstance(), d = deps.getConstructor(Path.class).newInstance(FabricLoader.getInstance().getConfigDir());
				return (LoaderModMetadata) method(Class.forName(IMPL + "metadata.ModMetadataParser"), "parseMetadata", 6).invoke(null, i, path, List.of(), v, d, false);
			} catch (java.lang.reflect.InvocationTargetException e) {
				throw new Problem("This mod file cannot be read.");
			}
		}

		static net.fabricmc.loader.api.ModContainer add(Path jar, LoaderModMetadata meta) throws Exception {
			Object candidate = method(Class.forName(IMPL + "discovery.ModCandidateImpl"), "createPlain", 4).invoke(null, List.of(jar), meta, false, List.of());
			method(LOADER.getClass(), "addMod", 1).invoke(LOADER, candidate);
			var mod = FabricLoader.getInstance().getModContainer(meta.getId()).orElseThrow();
			Class<?> base = Class.forName(IMPL + "launch.FabricLauncherBase");
			Object launcher = method(base, "getLauncher", 0).invoke(null);
			method(Class.forName(IMPL + "launch.FabricLauncher"), "addToClassPath", 2).invoke(launcher, jar, new String[0]);
			return mod;
		}

		/** Mods in anderen Sprachen (Kotlin) bringen ihren eigenen Starter mit. */
		@SuppressWarnings("unchecked")
		static void languages(List<net.fabricmc.loader.api.ModContainer> mods) throws Exception {
			var map = (Map<String, Object>) field("adapterMap");
			for (var m : mods) {
				for (var e : ((LoaderModMetadata) m.getMetadata()).getLanguageAdapterDefinitions().entrySet()) {
					if (!map.containsKey(e.getKey())) {
						map.put(e.getKey(), Class.forName(e.getValue(), true, Hotwire.class.getClassLoader()).getDeclaredConstructor().newInstance());
					}
				}
			}
		}

		static void entries(List<net.fabricmc.loader.api.ModContainer> mods) throws Exception {
			Object adapters = field("adapterMap"), storage = field("entrypointStorage");
			var put = method(storage.getClass(), "add", 4);
			for (var mod : mods) {
				LoaderModMetadata meta = (LoaderModMetadata) mod.getMetadata();
				for (String key : meta.getEntrypointKeys()) {
					for (Object e : meta.getEntrypoints(key)) {
						put.invoke(storage, mod, key, e, adapters);
					}
				}
			}
		}

		/** Hat nicht geklappt: so tun, als waere die Mod nie da gewesen. */
		static void remove(List<net.fabricmc.loader.api.ModContainer> mods) throws Exception {
			((Collection<?>) field("mods")).removeAll(mods);
			((Map<?, ?>) field("modMap")).values().removeAll(mods);
		}

		static <T> void run(net.fabricmc.loader.api.ModContainer mod, String key, Class<T> type, java.util.function.Consumer<T> go) {
			for (var e : FabricLoader.getInstance().getEntrypointContainers(key, type)) {
				if (e.getProvider() == mod) {
					go.accept(e.getEntrypoint());
				}
			}
		}
	}

	// ---------- Eigene Dateien ----------

	/** Jars im mods-Ordner, die noch nicht laufen. */
	static CompletableFuture<Map<Path, String>> idle() {
		return CompletableFuture.supplyAsync(() -> {
			Map<Path, String> out = new LinkedHashMap<>();
			Set<Path> on = new java.util.HashSet<>();
			for (var m : FabricLoader.getInstance().getAllMods()) {
				if (m.getOrigin().getKind() == ModOrigin.Kind.PATH) {
					m.getOrigin().getPaths().forEach(p -> on.add(p.toAbsolutePath().normalize()));
				}
			}
			try (var s = Files.list(game().resolve("mods"))) {
				for (Path p : s.filter(f -> f.getFileName().toString().endsWith(".jar") && !on.contains(f.toAbsolutePath().normalize())).sorted().toList()) {
					try {
						JsonObject j = json(p);
						if (WAITING.containsKey(SharePack.str(j, "id"))) {
							Item it = item(p.toString());
							it.text = "Ready after a restart";
							it.state = RESTART;
						}
						if (!STARTED.containsKey(SharePack.str(j, "id")) && !FabricLoader.getInstance().isModLoaded(SharePack.str(j, "id"))) {
							out.put(p, nameOf(j));
						}
					} catch (Exception ignored) {
						// keine Fabric-Mod
					}
				}
			} catch (IOException ignored) {
				// kein mods-Ordner
			}
			return out;
		});
	}

	/** Welche Projekte von Modrinth liegen schon im Ordner? */
	static CompletableFuture<Set<String>> owned(int kind) {
		return CompletableFuture.supplyAsync(() -> {
			Set<String> out = new java.util.HashSet<>();
			try (var s = Files.list(game().resolve(kind == MODS ? "mods" : kind == PACKS ? "resourcepacks" : "shaderpacks"))) {
				JsonArray a = new JsonArray();
				for (Path p : s.filter(f -> f.toString().endsWith(kind == MODS ? ".jar" : ".zip")).limit(400).toList()) {
					MessageDigest d = MessageDigest.getInstance("SHA-1");
					try (InputStream in = Files.newInputStream(p)) {
						byte[] b = new byte[1 << 16];
						for (int n; (n = in.read(b)) > 0; ) {
							d.update(b, 0, n);
						}
					}
					a.add(HexFormat.of().formatHex(d.digest()));
				}
				JsonObject q = new JsonObject();
				q.add("hashes", a);
				q.addProperty("algorithm", "sha1");
				var r = HTTP.send(HttpRequest.newBuilder(URI.create(API + "version_files")).timeout(Duration.ofSeconds(20)).header("Content-Type", "application/json").header("User-Agent", "JenoXxClient")
						.POST(HttpRequest.BodyPublishers.ofString(q.toString())).build(), HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 200) {
					JsonParser.parseString(r.body()).getAsJsonObject().entrySet().forEach(e -> out.add(SharePack.str(e.getValue().getAsJsonObject(), "project_id")));
				}
			} catch (Exception ignored) {
				// dann ohne Haken
			}
			return out;
		});
	}

	// ---------- Schnell-Neustart ----------

	/** Nur der JenoXx Launcher kann Minecraft danach gleich wieder oeffnen. */
	static boolean canRestart() {
		return "1".equals(System.getProperty("jenoxx.restart")) && !System.getProperty("jenoxx.home", "").isEmpty();
	}

	/** Minecraft schliessen; der Launcher oeffnet es wieder und geht auf denselben Server oder in dieselbe Welt. */
	static void restart() {
		Minecraft mc = Minecraft.getInstance();
		JsonObject o = new JsonObject();
		if (mc.getSingleplayerServer() != null) {
			o.addProperty("world", mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString());
		} else if (mc.getCurrentServer() != null && mc.level != null) {
			o.addProperty("server", mc.getCurrentServer().ip);
		}
		try {
			Files.writeString(game().resolve(".jenoxx-restart.json"), o.toString());
			mc.stop();
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Hotwire restart", e);
		}
	}

	// ---------- Mods aus dem Launcher ----------

	private static Set<Path> seen;
	private static final Map<Path, Long> FRESH = new HashMap<>();
	private static long folder;
	private static int ticks;
	/** Mods, die seit dem letzten Betreten der Welt gestartet wurden. */
	static boolean again;

	/** Alle drei Sekunden: liegt eine neue Mod im Ordner (zum Beispiel aus dem Launcher)? Dann wird sie gleich gestartet oder vorgemerkt. */
	public static void tick(Minecraft mc) {
		if (!LATER.isEmpty() && mc.level == null && mc.getSingleplayerServer() == null && mc.gui.overlay() == null && (mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen || mc.gui.screen() instanceof HotwireScreen)) {
			build(mc); // die Welt wurde von Hand verlassen
		}
		if (++ticks % 60 != 0 || !Settings.HOTWIRE.enabled) {
			return;
		}
		Path dir = game().resolve("mods");
		long at = dir.toFile().lastModified();
		if (at == folder && FRESH.isEmpty()) {
			return;
		}
		folder = at;
		Set<Path> now = new java.util.HashSet<>();
		try (var s = Files.list(dir)) {
			s.filter(f -> f.getFileName().toString().endsWith(".jar")).forEach(now::add);
		} catch (IOException e) {
			return;
		}
		if (seen == null) {
			seen = now;
			return;
		}
		for (Path p : now) {
			if (!seen.contains(p)) {
				long size = p.toFile().length();
				Long old = FRESH.put(p, size);
				if (old != null && old == size && size > 0) { // fertig geladen
					FRESH.remove(p);
					seen.add(p);
					arrived(mc, p);
				}
			}
		}
		FRESH.keySet().retainAll(now);
		seen.retainAll(now);
	}

	private static void arrived(Minecraft mc, Path p) {
		if (ITEMS.values().stream().anyMatch(i -> i.added.stream().anyMatch(a -> a.getFileName().equals(p.getFileName())))) {
			return; // gerade hier im Fenster geholt
		}
		String name, id;
		try {
			JsonObject j = json(p);
			name = nameOf(j);
			id = SharePack.str(j, "id");
		} catch (Exception e) {
			return; // keine Fabric-Mod
		}
		if (FabricLoader.getInstance().isModLoaded(id) || WAITING.containsKey(id) || STARTED.containsKey(id)) {
			return;
		}
		addFile(p);
		WORK.execute(() -> mc.execute(() -> mc.execute(() -> {
			Item it = item(p.toString());
			FriendToasts.show(name, it.state == LIVE ? "Added and running" : it.state == REJOIN ? "Rejoin your world to start it" : it.state == RESTART ? "Ready after a quick restart in Hotwire" : it.text, "H", it.state == FAILED ? FriendToasts.GREY : FriendToasts.GREEN);
		})));
	}

	/** Kopien vom letzten Mal wegraeumen (nur unser eigener Ordner). */
	public static void tidy() {
		WORK.execute(() -> {
			Path d = game().resolve(".jenoxx-hotwire");
			if (Files.isDirectory(d)) {
				try (var s = Files.list(d)) {
					for (Path p : s.filter(f -> f.toString().endsWith(".jar")).toList()) {
						Files.deleteIfExists(p);
					}
				} catch (IOException ignored) {
					// ein zweites Minecraft benutzt sie noch
				}
			}
		});
	}
}
