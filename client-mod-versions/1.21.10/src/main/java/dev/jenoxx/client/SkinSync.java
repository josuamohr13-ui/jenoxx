package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Skin sofort fuer alle JenoXx-Spieler: nach einem Skin-Wechsel schickt der Client die neue Skin-Adresse an den
 * Freunde-Server; andere JenoXx-Clients laden das Bild und zeigen es, ohne dass jemand neu beitreten muss.
 */
public final class SkinSync {
	private record Loaded(String url, ResourceLocation tex, boolean slim) {}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
			.version(HttpClient.Version.HTTP_1_1).build();
	/** Name (klein) -> geladener Skin. */
	private static final Map<String, Loaded> SKINS = new ConcurrentHashMap<>();
	private static final Map<String, String> LOADING = new ConcurrentHashMap<>();
	private static volatile String myUrl = "";
	private static volatile boolean mySlim;
	private static int counter;

	private SkinSync() {}

	/** Eigener neuer Skin (nach Upload): selbst sofort sehen und an alle schicken. */
	public static void setMine(String url, boolean slim) {
		myUrl = url == null ? "" : url;
		mySlim = slim;
		FriendClient.send("SKIN", myUrl, slim ? "1" : "0");
		Minecraft mc = Minecraft.getInstance();
		String me = mc.getUser().getName();
		remote(me, myUrl, slim);
	}

	static void resend() {
		if (!myUrl.isEmpty()) {
			FriendClient.send("SKIN", myUrl, mySlim ? "1" : "0");
		}
	}

	/** Skin-Adresse eines anderen Spielers (leer = keiner). */
	static void remote(String name, String url, boolean slim) {
		String key = name.toLowerCase(Locale.ROOT);
		if (url == null || url.isEmpty()) {
			Loaded old = SKINS.remove(key);
			if (old != null) {
				release(old.tex());
			}
			return;
		}
		Loaded cur = SKINS.get(key);
		if (cur != null && cur.url().equals(url) && cur.slim() == slim) {
			return;
		}
		if (url.equals(LOADING.get(key))) {
			return;
		}
		LOADING.put(key, url);
		HTTP.sendAsync(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray()).whenComplete((r, err) -> {
			if (err != null || r.statusCode() != 200) {
				LOADING.remove(key);
				return;
			}
			byte[] png = r.body();
			Minecraft.getInstance().execute(() -> {
				LOADING.remove(key);
				try {
					NativeImage img = NativeImage.read(new java.io.ByteArrayInputStream(png));
					if (img.getWidth() != 64 || img.getHeight() != 64) {
						img.close();
						return;
					}
					ResourceLocation tex = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "skins/" + key.replaceAll("[^a-z0-9_]", "") + "_" + (++counter));
					register(tex, img);
					Loaded old = SKINS.put(key, new Loaded(url, tex, slim));
					if (old != null) {
						release(old.tex());
					}
				} catch (Exception e) {
					JenoXxClient.LOGGER.warn("Could not load synced skin of {}", name, e);
				}
			});
		});
	}

	private static void register(ResourceLocation tex, NativeImage img) {
		Minecraft.getInstance().getTextureManager().register(tex, new DynamicTexture(() -> "jenoxx synced skin", img));
	}

	private static void release(ResourceLocation tex) {
		Minecraft.getInstance().getTextureManager().release(tex);
	}

	/** Hat der Spieler einen Umhang aus seinem Skin (Minecraft-Umhang oder von einem anderen Client wie NoRisk)? */
	public static boolean hasCape(int entityId) {
		var level = Minecraft.getInstance().level;
		if (level == null || !(level.getEntity(entityId) instanceof net.minecraft.client.player.AbstractClientPlayer p)) {
			return false;
		}
		try {
			return p.getSkin().cape() != null;
		} catch (RuntimeException e) {
			return false;
		}
	}

	/** Vom Mixin (AbstractClientPlayer.getSkin): ersetzter Skin oder null. */
	public static PlayerSkin apply(String name, PlayerSkin orig) {
		if (orig == null) {
			return null;
		}
		Loaded l = SKINS.isEmpty() ? null : SKINS.get(name.toLowerCase(Locale.ROOT));
		ResourceLocation cape = CommunityCapes.of(name);
		if (l == null && cape == null) {
			return null;
		}
		var tex = l == null ? orig.body() : new net.minecraft.core.ClientAsset.ResourceTexture(l.tex(), l.tex());
		return new PlayerSkin(tex, cape == null ? orig.cape() : new net.minecraft.core.ClientAsset.ResourceTexture(cape, cape),
				cape == null ? orig.elytra() : null, l == null ? orig.model() : l.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE, orig.secure());
	}

	/** Beim Verlassen einer Welt: fremde Skins vergessen (eigener bleibt). */
	public static void clearOthers() {
		String me = Minecraft.getInstance().getUser().getName().toLowerCase(Locale.ROOT);
		SKINS.entrySet().removeIf(e -> {
			if (e.getKey().equals(me)) {
				return false;
			}
			release(e.getValue().tex());
			return true;
		});
	}
}
