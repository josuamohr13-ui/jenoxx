package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Koepfe von Spielern mit runden Ecken, auch wenn sie auf einem anderen Server sind (Skin direkt von Mojang). */
final class Heads {
	private static final int SIZE = 72, CELL = SIZE / 8;
	private static final Map<String, int[]> PIXELS = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> ASKED = new ConcurrentHashMap<>();
	private static final Map<String, ResourceLocation> READY = new ConcurrentHashMap<>();
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "JenoXx-Heads");
		t.setDaemon(true);
		return t;
	});
	private static int counter;

	private Heads() {}

	/** Bild des Kopfes; null = noch nicht geladen oder kein Minecraft-Name. Nur im Render-Thread. */
	static ResourceLocation get(String name) {
		if (name == null || !name.matches("[A-Za-z0-9_]{3,16}")) {
			return null;
		}
		String key = name.toLowerCase(Locale.ROOT);
		ResourceLocation id = READY.get(key);
		if (id != null) {
			return id;
		}
		int[] px = PIXELS.remove(key);
		if (px == null) {
			if (ASKED.putIfAbsent(key, true) == null) {
				WORK.execute(() -> load(key));
			}
			return null;
		}
		DynamicTexture t = Gfx.texture(SIZE, SIZE);
		NativeImage img = t.getPixels();
		if (img == null) {
			return null;
		}
		for (int i = 0; i < px.length; i++) {
			Gfx.pixel(img, i % SIZE, i / SIZE, px[i]);
		}
		t.upload();
		id = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "dynamic/head_" + counter++);
		Minecraft.getInstance().getTextureManager().register(id, t);
		READY.put(key, id);
		return id;
	}

	private static void load(String name) {
		try {
			JsonObject who = json("https://api.mojang.com/users/profiles/minecraft/" + name);
			JsonObject profile = json("https://sessionserver.mojang.com/session/minecraft/profile/" + who.get("id").getAsString());
			String value = profile.getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
			JsonObject tex = JsonParser.parseString(new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures");
			String url = tex.getAsJsonObject("SKIN").get("url").getAsString().replace("http://", "https://");
			if (!url.startsWith("https://textures.minecraft.net/")) {
				return;
			}
			byte[] png = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofByteArray()).body();
			BufferedImage skin = javax.imageio.ImageIO.read(new ByteArrayInputStream(png));
			if (skin != null) {
				PIXELS.put(name, face(skin));
			}
		} catch (Exception e) {
			JenoXxClient.LOGGER.debug("Kopf von {} nicht geladen: {}", name, e.toString());
		}
	}

	private static JsonObject json(String url) throws Exception {
		return JsonParser.parseString(HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).build(),
				HttpResponse.BodyHandlers.ofString()).body()).getAsJsonObject();
	}

	/** Gesicht mit Hut-Ebene, scharf vergroessert, Ecken rund. */
	private static int[] face(BufferedImage skin) {
		int[] out = new int[SIZE * SIZE];
		// alte Skins (64 x 32) haben oft eine deckende schwarze Hut-Ebene: Minecraft laesst sie weg, wenn nichts durchsichtig ist
		boolean hats = skin.getHeight() >= 64;
		for (int i = 0; i < 64 && !hats; i++) {
			hats = skin.getRGB(40 + i % 8, 8 + i / 8) >>> 24 < 128;
		}
		float r = SIZE * 0.3f;
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				int px = x / CELL, py = y / CELL, c = skin.getRGB(8 + px, 8 + py) | 0xFF000000, hat = skin.getRGB(40 + px, 8 + py);
				if (hats) {
					c = Look.mix(c, hat, (hat >>> 24) / 255.0) | 0xFF000000;
				}
				float dx = Math.max(0, Math.max(r - x - 0.5f, x + 0.5f - (SIZE - r))), dy = Math.max(0, Math.max(r - y - 0.5f, y + 0.5f - (SIZE - r)));
				float a = Math.max(0, Math.min(1, r - (float) Math.sqrt(dx * dx + dy * dy) + 0.5f));
				out[y * SIZE + x] = Math.round(a * 255) << 24 | c & 0xFFFFFF;
			}
		}
		return out;
	}
}
