package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Skins: Skin eines anderen Spielers per Name holen und uebernehmen, eigene PNG hochladen, zuruecksetzen.
 * Laeuft ueber die offiziellen Mojang-Schnittstellen mit dem Login des eigenen Kontos (wie im Minecraft Launcher).
 */
public final class SkinTools {
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
			.version(HttpClient.Version.HTTP_1_1) // HTTP/2 bricht bei Mojang oft mit "GOAWAY" ab
			.followRedirects(HttpClient.Redirect.NORMAL).build();
	private static final String SKINS_API = "https://api.minecraftservices.com/minecraft/profile/skins";

	/** Geladener Skin: Pixel als ARGB (64 breit, 32 oder 64 hoch). */
	public record Skin(String owner, String url, boolean slim, int width, int height, int[] argb) {
		public int pixel(int x, int y) {
			return x < 0 || y < 0 || x >= width || y >= height ? 0 : argb[y * width + x];
		}
	}

	private SkinTools() {}

	/** Anfrage mit einem zweiten Versuch (Mojang schliesst Verbindungen manchmal mitten drin). */
	private static <T> HttpResponse<T> send(HttpRequest req, HttpResponse.BodyHandler<T> body) throws Exception {
		try {
			return HTTP.send(req, body);
		} catch (java.io.IOException e) {
			Thread.sleep(500);
			return HTTP.send(req, body);
		}
	}

	private static String get(String url) throws Exception {
		HttpResponse<String> r = send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.header("User-Agent", "JenoXxClient").build(), HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() == 404 || r.statusCode() == 204) {
			throw new IllegalArgumentException("not found");
		}
		if (r.statusCode() != 200) {
			throw new IllegalStateException("HTTP " + r.statusCode());
		}
		return r.body();
	}

	/** Skin eines Spielers (Name) holen. */
	public static CompletableFuture<Skin> lookup(String name) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				if (!name.matches("[A-Za-z0-9_]{1,16}")) {
					throw new IllegalArgumentException("That is not a valid Minecraft name.");
				}
				JsonObject who;
				try {
					who = JsonParser.parseString(get("https://api.mojang.com/users/profiles/minecraft/" + name)).getAsJsonObject();
				} catch (IllegalArgumentException e) {
					throw new IllegalArgumentException("No player called \"" + name + "\".");
				}
				String id = who.get("id").getAsString();
				String realName = who.get("name").getAsString();
				JsonObject prof = JsonParser.parseString(get("https://sessionserver.mojang.com/session/minecraft/profile/" + id))
						.getAsJsonObject();
				String texB64 = null;
				for (var p : prof.getAsJsonArray("properties")) {
					JsonObject o = p.getAsJsonObject();
					if ("textures".equals(o.get("name").getAsString())) {
						texB64 = o.get("value").getAsString();
					}
				}
				if (texB64 == null) {
					throw new IllegalStateException(realName + " has no skin data.");
				}
				JsonObject tex = JsonParser.parseString(new String(Base64.getDecoder().decode(texB64), StandardCharsets.UTF_8))
						.getAsJsonObject().getAsJsonObject("textures");
				if (tex == null || !tex.has("SKIN")) {
					throw new IllegalStateException(realName + " uses the default skin.");
				}
				JsonObject skin = tex.getAsJsonObject("SKIN");
				String url = skin.get("url").getAsString().replace("http://", "https://");
				boolean slim = skin.has("metadata") && "slim".equals(skin.getAsJsonObject("metadata").get("model").getAsString());
				byte[] png = send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).build(),
						HttpResponse.BodyHandlers.ofByteArray()).body();
				return decode(realName, url, slim, png);
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException("Mojang is not reachable right now (" + e.getMessage() + ").");
			}
		});
	}

	/** PNG -> Skin (ueber STB aus LWJGL, in jeder Minecraft-Version gleich). */
	public static Skin decode(String owner, String url, boolean slim, byte[] png) {
		ByteBuffer buf = MemoryUtil.memAlloc(png.length);
		try (MemoryStack st = MemoryStack.stackPush()) {
			buf.put(png).flip();
			IntBuffer w = st.mallocInt(1), h = st.mallocInt(1), comp = st.mallocInt(1);
			ByteBuffer pixels = STBImage.stbi_load_from_memory(buf, w, h, comp, 4);
			if (pixels == null) {
				throw new IllegalArgumentException("This file is not a PNG image.");
			}
			try {
				int width = w.get(0), height = h.get(0);
				if (width != 64 || (height != 64 && height != 32)) {
					throw new IllegalArgumentException("A skin must be 64x64 (or 64x32) pixels - this one is " + width + "x" + height + ".");
				}
				int[] argb = new int[width * height];
				for (int i = 0; i < argb.length; i++) {
					int r = pixels.get(i * 4) & 0xFF, g = pixels.get(i * 4 + 1) & 0xFF, b = pixels.get(i * 4 + 2) & 0xFF,
							a = pixels.get(i * 4 + 3) & 0xFF;
					argb[i] = (a << 24) | (r << 16) | (g << 8) | b;
				}
				return new Skin(owner, url, slim, width, height, argb);
			} finally {
				STBImage.stbi_image_free(pixels);
			}
		} finally {
			MemoryUtil.memFree(buf);
		}
	}

	private static String token() {
		String t = Minecraft.getInstance().getUser().getAccessToken();
		if (t == null || t.isBlank() || t.length() < 20) {
			throw new IllegalStateException("You need to be logged in with a real Minecraft account.");
		}
		return t;
	}

	private static String check(HttpResponse<String> r) {
		if (r.statusCode() == 200 || r.statusCode() == 204) {
			return "Done! Your new skin is active. Other players see it after you rejoin the world or server.";
		}
		if (r.statusCode() == 401) {
			throw new IllegalStateException("Your login has expired - restart the game from the launcher.");
		}
		if (r.statusCode() == 429) {
			throw new IllegalStateException("Too many skin changes - wait a minute and try again.");
		}
		throw new IllegalStateException("Mojang refused the skin (HTTP " + r.statusCode() + reason(r.body()) + ").");
	}

	/** Adresse des aktiven Skins aus der Mojang-Antwort (https), sonst "". */
	static String activeSkinUrl(String body) {
		if (body == null) {
			return "";
		}
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"url\"\\s*:\\s*\"(https?://textures\\.minecraft\\.net/texture/[0-9a-f]+)\"").matcher(body);
		return m.find() ? m.group(1).replaceFirst("^http:", "https:") : "";
	}

	/** Grund aus der Mojang-Antwort ("errorMessage"), falls vorhanden. */
	private static String reason(String body) {
		if (body == null) {
			return "";
		}
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"(errorMessage|developerMessage|error)\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
		return m.find() ? ": " + m.group(2) : "";
	}

	/**
	 * Skin eines anderen Spielers als eigenen Skin setzen. Mojang lehnt Links zu fremden Skins oft ab (HTTP 403),
	 * deshalb laden wir das Bild herunter und schicken es wie eine eigene PNG-Datei.
	 */
	public static CompletableFuture<String> applyUrl(String url, boolean slim) {
		return CompletableFuture.supplyAsync(() -> {
			byte[] png;
			try {
				HttpResponse<byte[]> r = send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build(),
						HttpResponse.BodyHandlers.ofByteArray());
				if (r.statusCode() != 200) {
					throw new IllegalStateException("Could not download that skin (HTTP " + r.statusCode() + ").");
				}
				png = r.body();
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException("Could not download that skin (" + e.getMessage() + ").");
			}
			return uploadNow(png, slim);
		});
	}

	/** Eigene PNG-Datei hochladen. */
	public static CompletableFuture<String> upload(byte[] png, boolean slim) {
		return CompletableFuture.supplyAsync(() -> uploadNow(png, slim));
	}

	private static String uploadNow(byte[] png, boolean slim) {
			try {
				decode("you", "", slim, png); // Groesse/Format pruefen
				String boundary = "----JenoXx" + UUID.randomUUID().toString().replace("-", "");
				byte[] head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n"
						+ (slim ? "slim" : "classic") + "\r\n--" + boundary
						+ "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n")
						.getBytes(StandardCharsets.UTF_8);
				byte[] tail = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
				byte[] body = new byte[head.length + png.length + tail.length];
				System.arraycopy(head, 0, body, 0, head.length);
				System.arraycopy(png, 0, body, head.length, png.length);
				System.arraycopy(tail, 0, body, head.length + png.length, tail.length);
				HttpResponse<String> r = send(HttpRequest.newBuilder(URI.create(SKINS_API)).timeout(Duration.ofSeconds(30))
						.header("Authorization", "Bearer " + token())
						.header("Content-Type", "multipart/form-data; boundary=" + boundary)
						.POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(), HttpResponse.BodyHandlers.ofString());
				String msg = check(r);
				// JenoXx-Spieler sehen den neuen Skin sofort (Skin-Sync ueber den Freunde-Server)
				String url = activeSkinUrl(r.body());
				if (!url.isEmpty()) {
					SkinSync.setMine(url, slim);
					return "Done! Your new skin is active - JenoXx players see it right away, others after you rejoin.";
				}
				return msg;
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException("Could not reach Mojang (" + e.getMessage() + ").");
			}
	}

	/** Zurueck zum Standard-Skin. */
	public static CompletableFuture<String> reset() {
		return CompletableFuture.supplyAsync(() -> {
			try {
				check(send(HttpRequest.newBuilder(URI.create(SKINS_API + "/active")).timeout(Duration.ofSeconds(20))
						.header("Authorization", "Bearer " + token()).DELETE().build(), HttpResponse.BodyHandlers.ofString()));
				SkinSync.setMine("", false);
				return "Your skin was reset to the default skin.";
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IllegalStateException("Could not reach Mojang (" + e.getMessage() + ").");
			}
		});
	}

	/** Dateiauswahl fuer eine PNG (Windows-Dialog). null = abgebrochen. */
	public static Path pickPng() {
		try (MemoryStack st = MemoryStack.stackPush()) {
			PointerBuffer filters = st.mallocPointer(1);
			filters.put(st.UTF8("*.png"));
			filters.flip();
			String r = TinyFileDialogs.tinyfd_openFileDialog("Choose a skin (64x64 PNG)", "", filters, "PNG skin", false);
			return r == null ? null : Path.of(r);
		}
	}

	public static byte[] read(Path p) throws Exception {
		if (Files.size(p) > 2_000_000) {
			throw new IllegalArgumentException("That file is too big for a skin.");
		}
		return Files.readAllBytes(p);
	}

	/** Lesbare Fehlermeldung aus einer CompletableFuture-Ausnahme. */
	public static String message(Throwable t) {
		while (t.getCause() != null && (t instanceof java.util.concurrent.CompletionException
				|| t instanceof java.util.concurrent.ExecutionException)) {
			t = t.getCause();
		}
		return t.getMessage() != null ? t.getMessage() : t.toString();
	}
}
