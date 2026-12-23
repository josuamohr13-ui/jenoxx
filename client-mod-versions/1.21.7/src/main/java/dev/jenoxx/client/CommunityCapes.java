package dev.jenoxx.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Community-Capes: Umhaenge, die Spieler im Launcher hochladen und auswaehlen (friend-server/src/capes.js).
 * Sie ersetzen den Umhang im Skin (SkinSync.apply), Minecraft zeichnet sie dann wie einen normalen Umhang -
 * samt Elytren und Wavy Capes. Alles hier laeuft auf dem Render-Thread, nur das Laden nicht.
 */
public final class CommunityCapes {
	private static final long REFRESH = 5 * 60_000L, REFRESH_ME = 45_000L, RETRY = 30_000L;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
			.version(HttpClient.Version.HTTP_1_1).build();

	/** Name (klein) -> Umhang ("" = keiner). */
	private static final Map<String, String> WEARS = new HashMap<>();
	private static final Map<String, Long> ASKED = new HashMap<>();
	private static final Map<String, ResourceLocation> TEX = new HashMap<>();
	private static final Set<String> LOADING = new HashSet<>();
	private static int wait;
	private static boolean busy;
	private static long pauseUntil;

	private CommunityCapes() {}

	/** Umhang-Bild eines Spielers oder null. */
	static ResourceLocation of(String name) {
		if (WEARS.isEmpty() || !Settings.CO_COMMUNITY.bool()) {
			return null;
		}
		String id = WEARS.get(name.toLowerCase(Locale.ROOT));
		return id == null || id.isEmpty() ? null : TEX.get(id);
	}

	private static String base() {
		String s = FriendClient.serverBase();
		return s == null ? null : "http" + s.substring(2); // ws:// -> http://, wss:// -> https://
	}

	static void tick(Minecraft mc) {
		if (++wait < 60) {
			return;
		}
		wait = 0;
		long now = System.currentTimeMillis();
		if (busy || mc.level == null || mc.player == null || !Settings.CO_COMMUNITY.bool() || now < pauseUntil) {
			return;
		}
		String base = base();
		if (base == null) {
			return;
		}
		String me = mc.getUser().getName().toLowerCase(Locale.ROOT);
		Set<String> names = new HashSet<>();
		for (Player p : mc.level.players()) {
			String n = p.getName().getString().toLowerCase(Locale.ROOT);
			Long at = ASKED.get(n);
			if (names.size() < 200 && n.matches("[a-z0-9_]{1,16}") && (at == null || now - at > (n.equals(me) ? REFRESH_ME : REFRESH))) {
				names.add(n);
			}
		}
		if (names.isEmpty()) {
			return;
		}
		busy = true;
		String body = "[\"" + String.join("\",\"", names) + "\"]";
		HTTP.sendAsync(HttpRequest.newBuilder(URI.create(base + "/capes/of")).timeout(Duration.ofSeconds(15))
				.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
				HttpResponse.BodyHandlers.ofString()).whenComplete((r, err) -> mc.execute(() -> {
			busy = false;
			if (err != null || r.statusCode() != 200) {
				pauseUntil = System.currentTimeMillis() + RETRY;
				return;
			}
			try {
				var o = JsonParser.parseString(r.body()).getAsJsonObject();
				long t = System.currentTimeMillis();
				for (String n : names) {
					String id = o.has(n) ? o.get(n).getAsString() : "";
					ASKED.put(n, t);
					WEARS.put(n, id);
					if (n.equals(me)) {
						Cosmetics.communityCape(id);
					}
					if (id.matches("[0-9a-f]{20}")) {
						load(mc, base, id);
					}
				}
			} catch (RuntimeException e) {
				pauseUntil = System.currentTimeMillis() + RETRY;
			}
		}));
	}

	private static void load(Minecraft mc, String base, String id) {
		if (TEX.containsKey(id) || !LOADING.add(id)) {
			return;
		}
		HTTP.sendAsync(HttpRequest.newBuilder(URI.create(base + "/capes/img?id=" + id)).timeout(Duration.ofSeconds(20)).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray()).whenComplete((r, err) -> mc.execute(() -> {
			LOADING.remove(id);
			if (err != null || r.statusCode() != 200 || r.body().length > 256 << 10) {
				return;
			}
			try {
				NativeImage img = NativeImage.read(new ByteArrayInputStream(r.body()));
				if (img.getWidth() != img.getHeight() * 2 || img.getWidth() < 64 || img.getWidth() > 1024) {
					img.close();
					return;
				}
				elytra(mc, img);
				ResourceLocation tex = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "community_cape/" + id);
				mc.getTextureManager().register(tex, new DynamicTexture(() -> "jenoxx cape", img));
				TEX.put(id, tex);
			} catch (Exception e) {
				JenoXxClient.LOGGER.warn("Could not load community cape {}", id, e);
			}
		}));
	}

	/** Hat das Bild keinen Teil fuer die Elytren, werden sie aus dem Umhang gemacht: Form und Falten der normalen Fluegel, Bild vom Umhang. */
	private static void elytra(Minecraft mc, NativeImage img) {
		int k = img.getWidth() / 64, filled = 0;
		for (int y = 2; y < 22; y++) {
			for (int x = 36; x < 46; x++) {
				if (img.getPixel(x * k, y * k) >>> 24 > 127) {
					filled++;
				}
			}
		}
		if (filled > 40) {
			return;
		}
		for (String path : new String[] {"textures/entity/equipment/wings/elytra.png", "textures/entity/elytra.png"}) {
			var res = mc.getResourceManager().getResource(ResourceLocation.withDefaultNamespace(path));
			if (res.isEmpty()) {
				continue;
			}
			try (InputStream in = res.get().open(); NativeImage wings = NativeImage.read(in)) {
				for (int y = 0; y < 22 * k; y++) {
					for (int x = 22 * k; x < 46 * k; x++) {
						int w = wings.getPixel(x * wings.getWidth() / img.getWidth(), y * wings.getHeight() / img.getHeight());
						if (w >>> 24 < 128) {
							img.setPixel(x, y, 0);
							continue;
						}
						// aussen (36-46) wie der Umhang von hinten, innen (24-34) gespiegelt; Kanten nehmen den Rand
						float u = x < 24 * k ? 1 : x < 34 * k ? 1 - (x - 24f * k) / (10 * k) : x < 36 * k ? 0 : (x - 36f * k) / (10 * k);
						float v = Math.max(0, y - 2f * k) / (20 * k);
						int c = img.getPixel(k + Math.min(10 * k - 1, (int) (u * 10 * k)), k + Math.min(16 * k - 1, (int) (v * 16 * k)));
						float fold = 0.5f + 0.5f * Math.min(1.3f, (w >> 8 & 255) / 115f) - (y < 2 * k || x < 24 * k || x >= 34 * k && x < 36 * k ? 0.2f : 0);
						if (c >>> 24 < 128) {
							c = 0xFF26262A;
						}
						int out = 0xFF000000;
						for (int s = 0; s < 24; s += 8) {
							out |= Math.min(255, (int) ((c >> s & 255) * fold)) << s;
						}
						img.setPixel(x, y, out);
					}
				}
			} catch (Exception ignored) {
				// dann bleiben die Elytren ohne Bild
			}
			return;
		}
	}

	/** Beim Verlassen einer Welt: alles vergessen, was nicht mir gehoert. */
	static void clearOthers() {
		Minecraft mc = Minecraft.getInstance();
		String me = mc.getUser().getName().toLowerCase(Locale.ROOT);
		String mine = WEARS.getOrDefault(me, "");
		WEARS.keySet().removeIf(n -> !n.equals(me));
		ASKED.clear();
		TEX.entrySet().removeIf(e -> {
			if (e.getKey().equals(mine)) {
				return false;
			}
			mc.getTextureManager().release(e.getValue());
			return true;
		});
	}
}
