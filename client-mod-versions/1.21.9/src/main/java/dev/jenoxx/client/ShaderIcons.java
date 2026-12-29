package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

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
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Bilder zu Shaderpaketen. Die meisten Pakete enthalten kein Bild, darum: erst im Paket nachsehen, dann bei Modrinth
 * (ueber die Pruefsumme der Datei, sonst den Namen). Gefundene Bilder werden aufgehoben. Bis dahin - oder wenn es keins
 * gibt - ein selbst gemaltes Bild, dessen Farben zum Namen gehoeren.
 */
final class ShaderIcons {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
	private static final Map<String, CompletableFuture<byte[]>> JOBS = new HashMap<>();
	private static final Map<String, ResourceLocation> REAL = new HashMap<>(), DRAWN = new HashMap<>();
	private static int counter;

	private ShaderIcons() {}

	/** file = Name des Pakets im Ordner shaderpacks. */
	static ResourceLocation get(String file) {
		ResourceLocation real = REAL.get(file);
		if (real != null) {
			return real;
		}
		CompletableFuture<byte[]> job = JOBS.computeIfAbsent(file, f -> {
			CompletableFuture<byte[]> out = new CompletableFuture<>();
			Thread t = new Thread(() -> {
				try {
					out.complete(find(f));
				} catch (Throwable e) {
					out.complete(null);
				}
			}, "JenoXx-ShaderIcon");
			t.setDaemon(true);
			t.setPriority(Thread.MIN_PRIORITY);
			t.start();
			return out;
		});
		if (job.isDone() && job.join() != null) {
			try {
				real = upload(PackIcons.small(MusicHud.decode(job.join())));
			} catch (IOException | RuntimeException e) {
				real = drawn(file);
			}
			REAL.put(file, real);
			return real;
		}
		return drawn(file);
	}

	private static ResourceLocation upload(NativeImage img) {
		ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "shader_icon_" + counter++);
		Minecraft.getInstance().getTextureManager().register(tex, new DynamicTexture(() -> "JenoXx server", img));
		return tex;
	}

	/** Eigenes Bild: Sonne ueber Huegeln und Wasser, Farbton aus dem Namen. */
	static ResourceLocation drawn(String name) {
		return DRAWN.computeIfAbsent(name, k -> {
			int n = 64;
			float hue = Math.floorMod(k.hashCode(), 360) / 360f;
			int top = Draw.hslToRgb(hue, 0.6f, 0.3f), low = Draw.hslToRgb((hue + 0.1f) % 1f, 0.85f, 0.72f), hill = Draw.hslToRgb(hue, 0.5f, 0.14f);
			NativeImage img = new NativeImage(n, n, false);
			for (int y = 0; y < n; y++) {
				for (int x = 0; x < n; x++) {
					float my = y < 44 ? y : 88 - y; // unten spiegelt sich alles im Wasser
					int c = CustomSky.mix(top, low, Math.min(1, my / 40f));
					double d = Math.hypot(x - 38, my - 28);
					c = CustomSky.mix(c, 0xFFF6E0, (float) Math.max(0, Math.min(1, 10.5 - d)));
					c = CustomSky.mix(c, 0xFFF0D0, (float) Math.max(0, 0.45 - d / 60));
					double ridge = 33 + 6 * Math.sin(x * 0.11 + 1) + 2.5 * Math.sin(x * 0.29);
					c = CustomSky.mix(c, hill, (float) Math.max(0, Math.min(1, my - ridge)));
					if (y >= 44) {
						c = CustomSky.mix(c, top, 0.35f + (y % 5 == 0 ? 0.2f : 0));
					}
					Gfx.pixel(img, x, y, 0xFF000000 | c);
				}
			}
			return upload(img);
		});
	}

	// ---- Suche (laeuft nebenbei) ----

	private static byte[] find(String file) throws Exception {
		if (file.contains("..") || file.contains("/") || file.contains("\\")) {
			return null;
		}
		Path pack = FabricLoader.getInstance().getGameDir().resolve("shaderpacks").resolve(file);
		if (!Files.exists(pack)) {
			return null;
		}
		byte[] own = Files.isDirectory(pack) ? inFolder(pack) : inZip(pack);
		if (own != null) {
			return own;
		}
		String key = Files.isDirectory(pack) ? "" : sha1(pack);
		Path kept = FabricLoader.getInstance().getConfigDir().resolve("jenoxx-cache").resolve("shader-"
				+ (key.isEmpty() ? Integer.toHexString(file.hashCode()) : key) + ".img");
		if (Files.isRegularFile(kept)) {
			return Files.readAllBytes(kept);
		}
		String project = key.isEmpty() ? null : byHash(key);
		if (project == null) {
			project = byName(file);
		}
		byte[] pic = project == null ? null : picture(project);
		if (pic != null) {
			Files.createDirectories(kept.getParent());
			SafeFile.write(kept, pic);
		}
		return pic;
	}

	private static boolean isPicture(String path) {
		String p = path.toLowerCase(Locale.ROOT);
		return p.matches("(?:[^/]+/)?(?:shaders/)?(?:pack|logo|icon|thumbnail)\\.(?:png|jpe?g)");
	}

	private static byte[] inZip(Path zip) {
		try (ZipFile z = new ZipFile(zip.toFile())) {
			ZipEntry e = z.stream().map(o -> (ZipEntry) o).filter(o -> !o.isDirectory() && isPicture(o.getName())).findFirst().orElse(null);
			if (e == null) {
				return null;
			}
			try (InputStream in = z.getInputStream(e)) {
				return usable(in.readNBytes(8 << 20));
			}
		} catch (IOException | IllegalArgumentException e) {
			return null;
		}
	}

	private static byte[] inFolder(Path dir) throws IOException {
		try (Stream<Path> s = Files.walk(dir, 2)) {
			Path p = s.filter(f -> isPicture(dir.relativize(f).toString().replace('\\', '/'))).findFirst().orElse(null);
			return p == null || Files.size(p) > 8 << 20 ? null : usable(Files.readAllBytes(p));
		}
	}

	/** Nur Formate, die das Spiel lesen kann (kein WebP). */
	private static byte[] usable(byte[] d) {
		boolean png = d.length > 100 && (d[0] & 255) == 0x89 && d[1] == 'P', jpg = d.length > 100 && (d[0] & 255) == 0xFF && (d[1] & 255) == 0xD8;
		return png || jpg ? d : null;
	}

	private static String sha1(Path file) throws Exception {
		MessageDigest md = MessageDigest.getInstance("SHA-1");
		try (InputStream in = Files.newInputStream(file)) {
			byte[] buf = new byte[1 << 16];
			for (int n; (n = in.read(buf)) > 0; ) {
				md.update(buf, 0, n);
			}
		}
		return HexFormat.of().formatHex(md.digest());
	}

	private static byte[] load(String url, int max) throws IOException, InterruptedException {
		HttpResponse<InputStream> r = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.header("User-Agent", "JenoXxClient").build(), HttpResponse.BodyHandlers.ofInputStream());
		try (InputStream in = r.body()) {
			return r.statusCode() == 200 ? in.readNBytes(max) : null;
		}
	}

	private static JsonObject json(String url) throws IOException, InterruptedException {
		byte[] d = load(url, 4 << 20);
		return d == null ? null : JsonParser.parseString(new String(d, StandardCharsets.UTF_8)).getAsJsonObject();
	}

	private static String byHash(String sha1) throws IOException, InterruptedException {
		JsonObject o = json("https://api.modrinth.com/v2/version_file/" + sha1 + "?algorithm=sha1");
		return o == null ? null : o.get("project_id").getAsString();
	}

	/** Nur, wenn der Name wirklich passt - sonst lieber das gemalte Bild. */
	private static String byName(String file) throws IOException, InterruptedException {
		String q = file.replaceAll("(?i)\\.zip$", "").replaceAll("\\(.*?\\)", " ").replaceAll("([a-z])([A-Z])", "$1 $2")
				.replaceAll("[_+-]", " ").replaceAll("(?i)(?:^|\\s)[vr]?\\d[\\w.]*", " ").trim();
		if (plain(q).length() < 3) {
			return null;
		}
		JsonObject o = json("https://api.modrinth.com/v2/search?limit=5&facets=" + URLEncoder.encode("[[\"project_type:shader\"]]", StandardCharsets.UTF_8)
				+ "&query=" + URLEncoder.encode(q, StandardCharsets.UTF_8));
		JsonArray hits = o == null ? new JsonArray() : o.getAsJsonArray("hits");
		for (var h : hits) {
			JsonObject p = h.getAsJsonObject();
			if (List.of(plain(p.get("title").getAsString()), plain(p.get("slug").getAsString())).contains(plain(q))) {
				return p.get("project_id").getAsString();
			}
		}
		return null;
	}

	private static String plain(String s) {
		return s.toLowerCase(Locale.ROOT).replaceAll("shaders?|[^a-z0-9]", "");
	}

	private static byte[] picture(String project) throws IOException, InterruptedException {
		JsonObject p = json("https://api.modrinth.com/v2/project/" + project);
		if (p == null) {
			return null;
		}
		for (String key : new String[] {"raw_icon_url", "icon_url"}) {
			if (p.has(key) && !p.get(key).isJsonNull() && p.get(key).getAsString().startsWith("https://cdn.modrinth.com/")) {
				byte[] d = load(p.get(key).getAsString(), 8 << 20);
				if (d != null && usable(d) != null) {
					return d;
				}
			}
		}
		return null;
	}
}
