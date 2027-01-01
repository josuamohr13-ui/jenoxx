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
 * JenoXx+ und bezahlte Cosmetics: was der Spieler besitzt (vom Freunde-Server), Namens-Stil, Musik, Skin-Sync
 * anderer JenoXx-Spieler, Kaufen ueber den Browser und die Besitzer-Werkzeuge.
 */
public final class Plus {
	/** Namens-Effekte (Reihenfolge wie im Menue, in Gruppen: Bewegung, Drehen, Licht, Farbe, Form). */
	public static final String[] FX = {
			"wave", "hop", "ripple", "float", "drop", "zigzag", "bounce", "jump", "shake", "wobble", "glitch",
			"flip", "twirl", "roll", "spin", "tumble", "domino", "swing", "pop", "swell",
			"pulse", "heartbeat", "blink", "glow", "sparkle", "shimmer", "typewriter", "neon",
			"rainbow", "aurora", "ocean", "sunset", "fire", "frost", "toxic", "candy", "gold", "metallic", "chromatic",
			"outline", "slant"};
	public static final String[] FX_NAMES = {
			"Wave", "Hop", "Ripple", "Float", "Drop", "Zigzag", "Bounce", "Jump", "Shake", "Wobble", "Glitch",
			"Flip", "Twirl", "Roll", "Spin", "Tumble", "Domino", "Swing", "Pop", "Swell",
			"Pulse", "Heartbeat", "Blink", "Glow", "Sparkle", "Shimmer", "Typewriter", "Neon",
			"Rainbow", "Aurora", "Ocean", "Sunset", "Fire", "Frost", "Toxic", "Candy", "Gold", "Metallic", "Chroma",
			"Bold", "Italic"};
	/** Wo im FX-Feld eine neue Gruppe beginnt, und ihr Name. */
	public static final int[] FX_GROUP_START = {0, 11, 20, 28, 39};
	public static final String[] FX_GROUP_NAMES = {"MOTION", "TURN", "LIGHT", "COLOUR", "SHAPE"};
	/** So viele Effekte gleichzeitig. */
	public static final int MAX_FX = 4;

	/** Cosmetics, die etwas kosten (gleiche Liste wie auf dem Server). */
	public static final Set<String> PAID = Set.of("fairy_wings", "slime_pet", "bubble_aura", "frost_crown", "frost_cape",
			"frost_aura", "frost_boots", "comet_cape", "ember_dragon", "celestial_wings", "celestial_cape", "celestial_halo",
			"celestial_aura", "moon_pet",
			"fire_wings", "fire_cape", "fire_horns", "fire_claws", "fire_serpent", "fire_whelp", "ice_wings", "ice_cape", "ice_horns", "ice_claws", "ice_serpent", "ice_whelp", "sun_wings", "sun_cape", "sun_tiara", "sun_boots", "sun_dust", "sun_moth",
			"soul_wings", "soul_cape", "soul_skull", "soul_boots", "soul_wisps", "soul_imp", "forest_wings", "forest_cape", "antler_crown", "moss_boots", "forest_glade", "forest_frog",
			"seraph_wings", "heaven_cape", "seraph_halo", "winged_sandals", "feather_fall", "cloud_lamb", "fallen_wings", "fallen_cape", "broken_halo", "fallen_boots", "ash_fall", "night_raven",
			"glass_wings", "glass_cape", "koi", "obsidian_wings", "kitsune_tails", "fir_wings", "santa_cape",
			"christmas_lights", "reindeer", "kitsune_mask", "glass_medallion", "glass_sneakers", "paper_crane", "ink_cape",
			"astro_helmet", "santa_hat", "jingle_bell", "candy_cane", "santa_boots",
			"aurora_wings", "aurora_cape", "rocket_boots", "solar_system", "planet_pet", "raven_wings", "chrome_cape", "rain_cloud", "storm_aura",
			"duck_hat", "duck_ring", "duck_slippers", "balloons", "teddy", "music_aura", "corgi", "balloon_pet", "drone_pet");
	/** Emotes, die etwas kosten (2,99 EUR); alle anderen sind gratis. */
	public static final Set<String> PAID_EMOTES = Set.of("guitar_solo", "air_guitar", "dj", "rocket", "disco", "confetti", "jump_rope", "meditate", "superhero", "dodge",
			"windmill", "bench", "anvil", "campfire", "magic", "light_blade", "basketball", "tornado", "throne",
			"six_seven", "ufo", "power_up", "hoverboard", "piano", "balloon_ride", "trophy", "painter");
	/** Besondere Cosmetics (6 EUR statt 2 EUR). */
	public static final Set<String> PREMIUM = Set.of("comet_cape", "ember_dragon", "celestial_wings", "celestial_cape",
			"celestial_halo", "celestial_aura", "moon_pet",
			"fire_wings", "fire_cape", "fire_serpent", "fire_whelp", "ice_wings", "ice_cape", "ice_serpent", "ice_whelp", "sun_wings", "sun_cape", "sun_dust", "sun_moth",
			"soul_wings", "soul_cape", "soul_wisps", "soul_imp", "forest_wings", "forest_cape", "forest_glade", "forest_frog",
			"seraph_wings", "heaven_cape", "feather_fall", "cloud_lamb", "fallen_wings", "fallen_cape", "ash_fall", "night_raven",
			"glass_wings", "glass_cape", "koi", "obsidian_wings", "kitsune_tails", "fir_wings", "santa_cape",
			"christmas_lights", "reindeer",
			"aurora_wings", "aurora_cape", "solar_system", "planet_pet", "raven_wings", "storm_aura", "balloons");

	/**
	 * Namens-Stil. nc: Namensfarbe 0 = normal, 1 = eigene Farbe (n1), 2 = Verlauf n1 -> n2 (na = laeuft).
	 */
	public record Style(List<String> fx, int nc, int n1, int n2, boolean na) {
		public static final Style NONE = new Style(List.of(), 0, 0xFFFFFF, 0x5C9DFF, true);

		boolean empty() {
			return fx.isEmpty() && nc == 0;
		}

		public Style withFx(List<String> f) {
			return new Style(List.copyOf(f), nc, n1, n2, na);
		}

		public Style withName(int mode, int a, int b, boolean anim) {
			return new Style(fx, mode, a, b, anim);
		}
	}

	/** Was andere JenoXx-Spieler zeigen (aus JXEXTRA). */
	public record Extra(boolean plus, Roles.Role role, Style style, String musicTitle, String musicArtist, String skinUrl, boolean slim, int[] badge) {}

	private static volatile boolean plus, owner, shop, discordReady;
	/** role = der Stern, den alle sehen; realRole = die vergebene Rolle. */
	private static volatile Roles.Role role, realRole;
	private static volatile long until;
	private static volatile Set<String> items = Set.of(), free = Set.of();
	private static volatile Map<String, Integer> prices = Map.of();
	private static volatile Style style = Style.NONE;
	private static volatile String discord = "", discordApp = "";
	/** In Discord mit /unlink getrennt: nicht von selbst wieder verbinden. */
	private static volatile boolean discordOff;
	private static volatile int maxFriends = 100, maxGroups = 10, discount, credit;
	private static final Map<String, Extra> EXTRA = new ConcurrentHashMap<>();

	/** Was nach dem naechsten TOKEN geoeffnet werden soll. */
	private static volatile String pendingBuy = "", pendingFor = "";
	private static volatile String kofi = "";

	private Plus() {}

	// ---------- Abfragen ----------

	public static boolean active() {
		return plus;
	}

	public static boolean owner() {
		return owner;
	}

	/** Eigene Rolle, null = keine. */
	public static Roles.Role role() {
		return role;
	}

	/** Die vergebene Rolle, egal welchen Stern man gerade zeigt; null = keine. */
	public static Roles.Role realRole() {
		return realRole;
	}

	/** Gibt es einen besonderen Stern, zwischen dem und dem weissen man wechseln kann? */
	static boolean hasStars() {
		return !owner && (realRole != null || plus);
	}

	/** Traegt man gerade einen besonderen (nicht den weissen) Stern? */
	public static boolean specialStar() {
		return role != null ? !role.id().equals("white") : plus;
	}

	/** Welchen eigenen Stern alle sehen: role, plus oder white. */
	static void pickStar(String pick) {
		FriendClient.send("STAR", pick);
	}

	/** Rolle eines Spielers in der Naehe (oder die eigene), null = keine. */
	public static Roles.Role roleOf(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && name.equalsIgnoreCase(mc.player.getName().getString())) {
			return role;
		}
		Extra e = extra(name);
		return e == null ? null : e.role();
	}

	public static long until() {
		return until;
	}

	/** Kann man gerade Guthaben aufladen (Bezahlseite oder Ko-fi)? */
	static boolean topUp() {
		return shop || !kofi.isEmpty();
	}

	/** Bezahlt wird nur mit Guthaben, aufgeladen ueber Ko-fi. */
	static boolean viaKofi() {
		return !shop && !kofi.isEmpty();
	}

	/** Der Text fuer die Nachricht auf Ko-fi: daran erkennt der Server den Spieler. */
	static String kofiNote() {
		return "Minecraft: " + Minecraft.getInstance().getUser().getName();
	}

	static void openKofi() {
		Minecraft.getInstance().keyboardHandler.setClipboard(kofiNote());
		net.minecraft.util.Util.getPlatform().openUri(java.net.URI.create("https://ko-fi.com/" + kofi));
	}

	public static boolean shopReady() {
		return shop;
	}

	public static boolean discordReady() {
		return discordReady;
	}

	/** ID der JenoXx-App bei Discord (fuer die Frage an die Discord-App). */
	static String discordApp() {
		return discordApp;
	}

	/** Hat JenoXx+, aber der Server kennt das Discord-Konto noch nicht. */
	static boolean wantsDiscord() {
		return plus && discordReady && !discordOff && discord.isEmpty() && !discordApp.isEmpty();
	}

	public static String discord() {
		return discord;
	}

	/** -1 = unbegrenzt (JenoXx+). */
	public static int maxFriends() {
		return maxFriends;
	}

	public static int maxGroups() {
		return maxGroups;
	}

	/** Rabatt im Shop in Prozent (JenoXx+: 15). */
	public static int discount() {
		return discount;
	}

	/** Was ich fuer ein Cosmetic/Set wirklich zahle (mit JenoXx+-Rabatt, nicht auf JenoXx+ selbst). */
	public static int myPrice(String key) {
		int p = price(key);
		if (discount <= 0 || key.startsWith("plus_") || key.startsWith("credit:")) {
			return p;
		}
		return Math.round(p * (100 - discount) / 100f);
	}

	/** Guthaben in Cent. */
	public static int credit() {
		return credit;
	}

	public static Style myStyle() {
		return style;
	}

	/** Darf ich dieses Cosmetic tragen? */
	public static boolean owns(String id) {
		return !PAID.contains(id) || owner || items.contains(id) || free.contains(id);
	}

	/** Bezahltes, das gerade alle benutzen duerfen. */
	static Set<String> freeItems() {
		return free;
	}

	/** Darf ich dieses Emote abspielen? (in der Besitz-Liste steht "emote_" davor) */
	public static boolean ownsEmote(String id) {
		return !PAID_EMOTES.contains(id) || owner || items.contains("emote_" + id) || free.contains("emote_" + id);
	}

	/** Preis in Cent ("item:x", "emote:x", "set:x", "plus_month" ...). */
	public static int price(String key) {
		Integer p = prices.get(key);
		if (p != null) {
			return p;
		}
		return switch (key) {
			case "plus_month" -> 599;
			case "plus_year" -> 4499;
			case "credit:500", "credit:1000", "credit:2000", "credit:5000" -> Integer.parseInt(key.substring(7));
			case "set:frost", "set:duck" -> 450;
			case "set:soul", "set:forest", "set:fire_dragon", "set:ice_dragon", "set:sunwing", "set:angel", "set:dark_angel", "set:celestial", "set:mono", "set:christmas", "set:space", "set:storm" -> 950;
			default -> key.startsWith("emote:") ? 299 : key.startsWith("item:") && PREMIUM.contains(key.substring(5)) ? 600 : 200;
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
			role = Roles.of(str(o, "role"));
			realRole = o.has("ownRole") ? Roles.of(str(o, "ownRole")) : role;
			until = o.has("until") ? o.get("until").getAsLong() : 0;
			items = strings(o.getAsJsonArray("items"));
			free = strings(o.getAsJsonArray("free"));
			maxFriends = o.has("maxFriends") ? o.get("maxFriends").getAsInt() : 100;
			maxGroups = o.has("maxGroups") ? o.get("maxGroups").getAsInt() : 10;
			discount = o.has("discount") ? o.get("discount").getAsInt() : 0;
			credit = o.has("credit") ? o.get("credit").getAsInt() : 0;
			shop = o.has("shop") && o.get("shop").getAsBoolean();
			kofi = o.has("kofi") && o.get("kofi").getAsString().matches("[A-Za-z0-9_]{2,40}") ? o.get("kofi").getAsString() : "";
			discordReady = o.has("discordReady") && o.get("discordReady").getAsBoolean();
			discord = o.has("discord") ? o.get("discord").getAsString() : "";
			discordApp = o.has("discordApp") ? o.get("discordApp").getAsString() : "";
			discordOff = o.has("discordOff") && o.get("discordOff").getAsBoolean();
			DiscordAccount.reset();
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
			Creators.onPerks(o);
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
				EXTRA.put(en.getKey().toLowerCase(Locale.ROOT), new Extra(e.has("p"), Roles.of(str(e, "r")), st, mt, ma, ku, slim, Creators.badge(e)));
				SkinSync.remote(en.getKey(), ku, slim);
			}
			// wer nicht mehr dabei ist, verliert seine Zusatzinfos (nur Spieler, nach denen gefragt wurde, sind im JSON)
			EXTRA.keySet().removeIf(k -> o.keySet().stream().noneMatch(n -> n.equalsIgnoreCase(k)));
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Bad JXEXTRA from friend server", e);
		}
	}

	static void onToken(String purpose, String token) {
		if (purpose.equals("story")) {
			McStory.onToken(token);
			return;
		}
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
		Style d = Style.NONE;
		return new Style(List.copyOf(fx), num(s, "nc", 0), num(s, "n1", d.n1()), num(s, "n2", d.n2()), num(s, "na", 1) != 0);
	}

	private static int num(JsonObject o, String k, int def) {
		try {
			return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsInt() : def;
		} catch (RuntimeException e) {
			return def;
		}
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

	/** Mit Guthaben kaufen (oder fuer forName verschenken); der Server zieht ab und meldet sich. */
	static void payCredit(String key, String forName) {
		FriendClient.send("PAYCREDIT", key, forName == null || forName.isBlank() ? "-" : forName.trim());
	}

	/** Rolle holen oder das Discord-Konto wechseln: fragt die Discord-App; ist sie nicht offen, geht es im Browser mit einem Code. */
	public static void linkDiscord() {
		DiscordAccount.choose(() -> FriendClient.send("TOKEN", "discord"));
	}

	public static void saveStyle(Style st) {
		List<String> fx = List.copyOf(st.fx().subList(0, Math.min(MAX_FX, st.fx().size())));
		JsonObject o = new JsonObject();
		JsonArray a = new JsonArray();
		fx.forEach(a::add);
		o.add("fx", a);
		o.addProperty("nc", st.nc());
		o.addProperty("n1", st.n1() & 0xFFFFFF);
		o.addProperty("n2", st.n2() & 0xFFFFFF);
		o.addProperty("na", st.na() ? 1 : 0);
		style = st.withFx(fx);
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

	/** Jede Sekunde: gerade gespielter Song an den Server (nur mit JenoXx+ und wenn freigegeben). */
	public static void tick() {
		long now = System.currentTimeMillis();
		if (now - lastMusicCheck < 1000 || !FriendClient.connected()) {
			return;
		}
		lastMusicCheck = now;
		GiftPage.deliver();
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
		FriendClient.send("GAME", JenoMenus.clientVersion(), JenoMenus.mcVersion());
		BugReport.onConnected();
		FriendClient.send("GIFTS");
	}
}
