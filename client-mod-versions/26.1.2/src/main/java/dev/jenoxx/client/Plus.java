package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JXC+ und bezahlte Cosmetics: was der Spieler besitzt (vom Freunde-Server), Namens-Stil, Musik, Skin-Sync
 * anderer JenoXx-Spieler, Kaufen ueber den Browser und die Besitzer-Werkzeuge.
 */
public final class Plus {
	/** Namens-Effekte (Reihenfolge wie im Menue). */
	public static final String[] FX = {"shake", "wave", "bounce", "spin", "wobble", "pulse", "gradient", "rainbow",
			"metallic", "blink", "chromatic", "fire", "outline", "glow"};
	public static final String[] FX_NAMES = {"Shake", "Wave", "Bounce", "Spin", "Wobble", "Pulse", "Gradient", "Rainbow",
			"Metallic", "Blink", "Chromatic", "Fire", "Outline", "Glow"};

	/** Cosmetics, die etwas kosten (gleiche Liste wie auf dem Server). */
	public static final Set<String> PAID = Set.of("fairy_wings", "slime_pet", "bubble_aura", "frost_crown", "frost_cape",
			"frost_aura", "frost_boots", "comet_cape", "ember_dragon", "celestial_wings", "celestial_cape", "celestial_halo",
			"celestial_aura", "moon_pet");
	/** Besondere Cosmetics (6 EUR statt 2 EUR). */
	public static final Set<String> PREMIUM = Set.of("comet_cape", "ember_dragon", "celestial_wings", "celestial_cape",
			"celestial_halo", "celestial_aura", "moon_pet");

	public record Style(List<String> fx, String line2) {
		static final Style NONE = new Style(List.of(), "");

		boolean empty() {
			return fx.isEmpty() && line2.isEmpty();
		}
	}

	/** Was andere JenoXx-Spieler zeigen (aus JXEXTRA). */
	public record Extra(boolean plus, Style style, String musicTitle, String musicArtist, String skinUrl, boolean slim) {}

	private static volatile boolean plus, owner, shop, discordReady;
	private static volatile long until;
	private static volatile Set<String> items = Set.of(), free = Set.of();
	private static volatile Map<String, Integer> prices = Map.of();
	private static volatile Style style = Style.NONE;
	private static volatile String discord = "";
	private static volatile int maxFriends = 100;
	private static final Map<String, Extra> EXTRA = new ConcurrentHashMap<>();

	/** Was nach dem naechsten TOKEN geoeffnet werden soll. */
	private static volatile String pendingBuy = "", pendingFor = "";

	private Plus() {}

	// ---------- Abfragen ----------

	public static boolean active() {
		return plus;
	}

	public static boolean owner() {
		return owner;
	}

	public static long until() {
		return until;
	}

	public static boolean shopReady() {
		return shop;
	}

	public static boolean discordReady() {
		return discordReady;
	}

	public static String discord() {
		return discord;
	}

	public static int maxFriends() {
		return maxFriends;
	}

	public static Style myStyle() {
		return style;
	}

	/** Darf ich dieses Cosmetic tragen? */
	public static boolean owns(String id) {
		return !PAID.contains(id) || owner || items.contains(id) || free.contains(id);
	}

	/** Preis in Cent ("item:x", "set:x", "plus_month" ...). */
	public static int price(String key) {
		Integer p = prices.get(key);
		if (p != null) {
			return p;
		}
		return switch (key) {
			case "plus_month" -> 599;
			case "plus_year" -> 4499;
			case "set:frost" -> 450;
			case "set:celestial" -> 950;
			default -> key.startsWith("item:") && PREMIUM.contains(key.substring(5)) ? 600 : 200;
		};
	}

	public static String euro(int cents) {
		return String.format(Locale.GERMANY, "%d,%02d \u20AC", cents / 100, cents % 100);
	}

	public static Extra extra(String name) {
		return name == null ? null : EXTRA.get(name.toLowerCase(Locale.ROOT));
	}

	/** Stil eines Spielers (ich selbst: eigener Stil, andere: vom Server). */
	public static Style styleOf(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && name.equalsIgnoreCase(mc.player.getName().getString())) {
			return plus ? style : Style.NONE;
		}
		Extra e = extra(name);
		return e != null && e.plus() ? e.style() : Style.NONE;
	}

	/** Name -> Extra aller JenoXx-Spieler in der Naehe (fuer Namensschilder und Labels). */
	public static Map<String, Extra> extras() {
		return EXTRA;
	}

	public static boolean plusUser(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && name.equalsIgnoreCase(mc.player.getName().getString())) {
			return plus;
		}
		Extra e = extra(name);
		return e != null && e.plus();
	}

	// ---------- Vom Server ----------

	static void onPerks(String json) {
		try {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			plus = o.get("plus").getAsBoolean();
			owner = o.has("owner") && o.get("owner").getAsBoolean();
			until = o.has("until") ? o.get("until").getAsLong() : 0;
			items = strings(o.getAsJsonArray("items"));
			free = strings(o.getAsJsonArray("free"));
			maxFriends = o.has("maxFriends") ? o.get("maxFriends").getAsInt() : 100;
			shop = o.has("shop") && o.get("shop").getAsBoolean();
			discordReady = o.has("discordReady") && o.get("discordReady").getAsBoolean();
			discord = o.has("discord") ? o.get("discord").getAsString() : "";
			if (o.has("prices")) {
				Map<String, Integer> m = new HashMap<>();
				for (var e : o.getAsJsonObject("prices").entrySet()) {
					m.put(e.getKey(), e.getValue().getAsInt());
				}
				prices = m;
			}
			if (o.has("style")) {
				style = parseStyle(o.getAsJsonObject("style"));
			}
			Cosmetics.dropUnowned();
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Bad PERKS from friend server", e);
		}
	}

	static void onExtra(String json) {
		try {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			for (var en : o.entrySet()) {
				JsonObject e = en.getValue().getAsJsonObject();
				Style st = e.has("s") ? parseStyle(e.getAsJsonObject("s")) : Style.NONE;
				String mt = "", ma = "";
				if (e.has("m")) {
					mt = str(e.getAsJsonObject("m"), "t");
					ma = str(e.getAsJsonObject("m"), "a");
				}
				String ku = "";
				boolean slim = false;
				if (e.has("k")) {
					ku = str(e.getAsJsonObject("k"), "u");
					slim = e.getAsJsonObject("k").has("slim") && e.getAsJsonObject("k").get("slim").getAsBoolean();
				}
				EXTRA.put(en.getKey().toLowerCase(Locale.ROOT), new Extra(e.has("p"), st, mt, ma, ku, slim));
				SkinSync.remote(en.getKey(), ku, slim);
			}
			// wer nicht mehr dabei ist, verliert seine Zusatzinfos (nur Spieler, nach denen gefragt wurde, sind im JSON)
			EXTRA.keySet().removeIf(k -> o.keySet().stream().noneMatch(n -> n.equalsIgnoreCase(k)));
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Bad JXEXTRA from friend server", e);
		}
	}

	static void onToken(String purpose, String token) {
		String base = httpBase();
		if (base == null) {
			return;
		}
		String url;
		if (purpose.equals("discord")) {
			url = base + "/discord/login?t=" + token;
		} else if (purpose.equals("buy") && !pendingBuy.isEmpty()) {
			url = base + "/pay/checkout?t=" + token + "&item=" + enc(pendingBuy) + (pendingFor.isEmpty() ? "" : "&for=" + enc(pendingFor));
			pendingBuy = "";
			pendingFor = "";
		} else {
			return;
		}
		String u = url;
		Minecraft.getInstance().execute(() -> net.minecraft.util.Util.getPlatform().openUri(java.net.URI.create(u)));
	}

	private static Style parseStyle(JsonObject s) {
		List<String> fx = new ArrayList<>();
		if (s.has("fx")) {
			for (JsonElement e : s.getAsJsonArray("fx")) {
				fx.add(e.getAsString());
			}
		}
		return new Style(List.copyOf(fx), str(s, "l2"));
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}

	private static Set<String> strings(JsonArray a) {
		Set<String> out = new java.util.HashSet<>();
		if (a != null) {
			for (JsonElement e : a) {
				out.add(e.getAsString());
			}
		}
		return Set.copyOf(out);
	}

	private static String enc(String s) {
		return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	private static String b64(String s) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
	}

	/** https://... des Freunde-Servers (fuer Kauf- und Discord-Links). */
	static String httpBase() {
		String ws = FriendClient.serverBase();
		if (ws == null) {
			return null;
		}
		return ws.startsWith("wss://") ? "https://" + ws.substring(6) : "http://" + ws.substring(5);
	}

	// ---------- An den Server ----------

	/** Kaufen (oder fuer forName verschenken): oeffnet die Bezahlseite im Browser. */
	public static void buy(String key, String forName) {
		pendingBuy = key;
		pendingFor = forName == null ? "" : forName.trim();
		FriendClient.send("TOKEN", "buy");
	}

	public static void linkDiscord() {
		FriendClient.send("TOKEN", "discord");
	}

	public static void saveStyle(List<String> fx, String line2) {
		JsonObject o = new JsonObject();
		JsonArray a = new JsonArray();
		fx.stream().limit(3).forEach(a::add);
		o.add("fx", a);
		o.addProperty("l2", line2);
		style = new Style(List.copyOf(fx.subList(0, Math.min(3, fx.size()))), line2);
		FriendClient.send("STYLE", b64(o.toString()));
	}

	public static void admin(String... args) {
		String[] all = new String[args.length + 1];
		all[0] = "ADMIN";
		System.arraycopy(args, 0, all, 1, args.length);
		FriendClient.send(all);
	}

	private static String lastMusic = "";
	private static long lastMusicCheck;

	/** Jede Sekunde: gerade gespielter Song an den Server (nur mit JXC+ und wenn freigegeben). */
	public static void tick() {
		long now = System.currentTimeMillis();
		if (now - lastMusicCheck < 1000 || !FriendClient.connected()) {
			return;
		}
		lastMusicCheck = now;
		String want = "";
		if (plus && Settings.PLUS_MUSIC.bool() && MediaBridge.supported()) {
			MediaBridge.want();
			MediaBridge.Info i = MediaBridge.latest();
			if (i != null && i.playing() && i.title() != null && !i.title().isBlank()) {
				JsonObject o = new JsonObject();
				o.addProperty("t", i.title());
				o.addProperty("a", i.artist() == null ? "" : i.artist());
				want = o.toString();
			}
		}
		if (!want.equals(lastMusic)) {
			lastMusic = want;
			FriendClient.send("MUSIC", want.isEmpty() ? "" : b64(want));
		}
	}

	/** Neu verbunden: alles noch einmal schicken. */
	static void onConnected() {
		lastMusic = "";
		SkinSync.resend();
	}
}
