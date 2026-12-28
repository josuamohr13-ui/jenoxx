package dev.jenoxx.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;

/**
 * Tier Tagger: zeigt den PvP-Rang eines Spielers (HT1 bis LT5) an seinem Namen. Die Raenge kommen von den oeffentlichen
 * Listen MCTiers, PvPTiers und SubTiers. Gefragt wird nur nach Spielern, die man gerade sieht, hoechstens fuenf je
 * Sekunde, und jede Antwort wird zehn Minuten gemerkt.
 */
public final class TierTagger {
	private TierTagger() {}

	/** Ein Rang: tier 1 (bester) bis 5, high = "High Tier". */
	private record Rank(int tier, boolean high, int peakTier, boolean peakHigh, boolean retired) {
		int score(boolean peak) {
			return peak ? peakTier * 2 - (peakHigh ? 1 : 0) : tier * 2 - (high ? 1 : 0);
		}
	}

	/** Spielmodus: Name im Menue, Schluessel bei der Liste, Zeichen in der Schrift "tiers" (0 = keins). */
	private record Mode(String name, String key, char icon) {}

	private static final Mode[][] MODES = {
			{new Mode("Vanilla", "vanilla", '\uF900'), new Mode("Sword", "sword", '\uF901'), new Mode("Axe", "axe", '\uF902'), new Mode("Pot", "pot", '\uF903'),
					new Mode("NethPot", "nethop", '\uF904'), new Mode("UHC", "uhc", '\uF905'), new Mode("SMP", "smp", '\uF906'), new Mode("Mace", "mace", '\uF907')},
			{new Mode("Crystal", "crystal", '\uF900'), new Mode("Sword", "sword", '\uF901'), new Mode("Axe", "axe", '\uF902'), new Mode("Pot", "pot", '\uF903'),
					new Mode("NethPot", "neth_pot", '\uF904'), new Mode("UHC", "uhc", '\uF905'), new Mode("SMP", "smp", '\uF906'), new Mode("Mace", "mace", '\uF907'),
					new Mode("Elytra", "elytra", '\uF908')},
			{new Mode("Trident", "trident", '\uF909'), new Mode("Bed", "bed", (char) 0), new Mode("Minecart", "minecart", '\uF90A'), new Mode("Creeper", "creeper", '\uF90B'),
					new Mode("Diamond SMP", "dia_smp", '\uF90C'), new Mode("Diamond Vanilla", "dia_crystal", '\uF90D'), new Mode("Elytra", "elytra", '\uF908'),
					new Mode("Manhunt", "manhunt", '\uF90E'), new Mode("OG Vanilla", "og_vanilla", '\uF90F'), new Mode("Speed", "speed", '\uF910'),
					new Mode("Bow", "bow", '\uF911'), new Mode("DeBuff", "debuff", '\uF912')},
	};
	private static final String[] URLS = {"https://mctiers.net/api/v2/profile/%s/rankings", "https://pvptiers.com/api/rankings/%s", "https://subtiers.net/api/v2/profile/%s/rankings"};
	static final String[] LISTS = {"MCTiers", "PvPTiers", "SubTiers"};
	private static final Identifier ICONS = Identifier.fromNamespaceAndPath("jenoxxclient", "tiers");
	/** Farben fuer Tier 1 bis 5 (je High / Low). */
	private static final int[] COLOURS = {0xFFCB45, 0xE0B25A, 0x5FD8FF, 0x6FAECB, 0xC58BFF, 0xA083C2, 0x6FE08A, 0x7DA98A, 0xB9BEC9, 0x8D929E};

	/** Auswahl im Menue: "Best tier" und danach die Modi der Liste. */
	static String[] names(int list) {
		String[] out = new String[MODES[list].length + 1];
		out[0] = "Best tier";
		for (int i = 0; i < MODES[list].length; i++) {
			out[i + 1] = MODES[list][i].name;
		}
		return out;
	}

	private static Setting mode() {
		return new Setting[] {Settings.TT_MODE, Settings.TT_MODE_PVP, Settings.TT_MODE_SUB}[Settings.TT_LIST.get()];
	}

	// ---- Abfragen ----

	private static final class Entry {
		volatile Map<String, Rank> ranks; // null = noch keine Antwort
		volatile long again;              // ab wann neu gefragt wird
		volatile boolean asked;
		Component tag;
		int look = -1;
	}

	private record Ask(UUID id, int list, Entry entry) {}

	private static final Map<UUID, Entry[]> KNOWN = new ConcurrentHashMap<>();
	private static final LinkedBlockingDeque<Ask> QUEUE = new LinkedBlockingDeque<>(400);
	private static volatile String status = "";
	private static boolean running;

	/** Was wir ueber diesen Spieler wissen; fragt bei Bedarf nach (neueste zuerst). */
	private static Entry entry(UUID id, int list) {
		if (id == null || id.version() != 4) {
			return null; // kein echtes Minecraft-Konto (NPC, Offline-Server)
		}
		if (KNOWN.size() > 1500) {
			KNOWN.clear();
		}
		Entry[] all = KNOWN.computeIfAbsent(id, k -> new Entry[] {new Entry(), new Entry(), new Entry()});
		Entry e = all[list];
		if (!e.asked && System.currentTimeMillis() > e.again) {
			e.asked = QUEUE.offerFirst(new Ask(id, list, e));
			if (!running) {
				running = true;
				Thread t = new Thread(TierTagger::work, "JenoXx-Tiers");
				t.setDaemon(true);
				t.start();
			}
		}
		return e;
	}

	private static void work() {
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).followRedirects(HttpClient.Redirect.NORMAL).build();
		while (true) {
			Ask a;
			try {
				a = QUEUE.takeFirst();
			} catch (InterruptedException e) {
				continue;
			}
			long wait = 200;
			try {
				var res = http.send(HttpRequest.newBuilder(URI.create(String.format(URLS[a.list], a.id.toString().replace("-", ""))))
						.timeout(Duration.ofSeconds(8)).header("User-Agent", "JenoXxClient").build(), HttpResponse.BodyHandlers.ofString());
				int code = res.statusCode();
				if (code == 200 || code == 404 || code == 422) {
					a.entry.ranks = code == 200 ? read(res.body()) : Map.of(); // 404 = steht nicht auf der Liste
					a.entry.look = -1;
					a.entry.again = System.currentTimeMillis() + 600_000;
					status = "";
				} else {
					a.entry.again = System.currentTimeMillis() + 60_000;
					status = LISTS[a.list] + " does not answer right now (" + code + ")";
					wait = code == 429 ? 15_000 : 1000;
				}
			} catch (Exception e) {
				a.entry.again = System.currentTimeMillis() + 60_000;
				status = LISTS[a.list] + " cannot be reached right now";
				wait = 1000;
			}
			a.entry.asked = false;
			try {
				Thread.sleep(wait);
			} catch (InterruptedException e) {
				// weiter
			}
		}
	}

	private static Map<String, Rank> read(String body) {
		Map<String, Rank> out = new HashMap<>();
		JsonObject o = JsonParser.parseString(body).getAsJsonObject();
		for (var e : o.entrySet()) {
			if (!e.getValue().isJsonObject()) {
				continue;
			}
			JsonObject r = e.getValue().getAsJsonObject();
			int tier = num(r, "tier", 0), pos = num(r, "pos", 1);
			if (tier >= 1 && tier <= 5) {
				int peak = Math.max(1, Math.min(5, num(r, "peak_tier", tier)));
				out.put(e.getKey(), new Rank(tier, pos == 0, peak, num(r, "peak_pos", pos) == 0, r.has("retired") && !r.get("retired").isJsonNull() && r.get("retired").getAsBoolean()));
			}
		}
		return out;
	}

	private static int num(JsonObject o, String k, int def) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsInt() : def;
	}

	static String status() {
		return status.isEmpty() ? "Tiers from " + LISTS[Settings.TT_LIST.get()] : status;
	}

	// ---- Anzeige am Namen ----

	private static int look() {
		int l = Settings.TT_LIST.get() * 31 + mode().get();
		for (Setting s : new Setting[] {Settings.TT_BEST, Settings.TT_ICON, Settings.TT_PEAK, Settings.TT_RETIRED, Settings.TT_COLOURS, Settings.TT_BRACKETS}) {
			l = l * 5 + s.get();
		}
		return (l * 31 + Settings.TT_COLOUR.get()) & 0x7FFFFFFF;
	}

	private static String text(Rank r, boolean peak) {
		return (r.retired ? "R" : "") + ((peak ? r.peakHigh : r.high) ? "HT" : "LT") + (peak ? r.peakTier : r.tier);
	}

	private static int colour(Rank r, boolean peak) {
		return Settings.TT_COLOURS.get() == 1 ? Settings.TT_COLOUR.argb() & 0xFFFFFF : COLOURS[Math.max(0, Math.min(9, r.score(peak) - 1))];
	}

	/** Rang als Text mit Zeichen des Modus, z. B. "HT3"; null = keiner. */
	private static Component make(Map<String, Rank> ranks) {
		Mode[] modes = MODES[Settings.TT_LIST.get()];
		boolean peak = Settings.TT_PEAK.bool();
		int want = mode().get() - 1;
		Mode m = want >= 0 ? modes[want] : null;
		Rank r = m == null ? null : ranks.get(m.key);
		if (r != null && r.retired && !Settings.TT_RETIRED.bool()) {
			r = null;
		}
		if (r == null && (want < 0 || Settings.TT_BEST.bool())) {
			for (Mode o : modes) {
				Rank q = ranks.get(o.key);
				if (q != null && (!q.retired || Settings.TT_RETIRED.bool()) && (r == null || q.score(peak) < r.score(peak))) {
					r = q;
					m = o;
				}
			}
		}
		return r == null ? null : tag(m, r, peak);
	}

	private static Component tag(Mode m, Rank r, boolean peak) {
		int col = colour(r, peak);
		String t = text(r, peak);
		MutableComponent c = Component.empty();
		if (Settings.TT_ICON.bool() && m.icon != 0) {
			c.append(Component.literal(String.valueOf(m.icon)).withStyle(s -> s.withFont(new net.minecraft.network.chat.FontDescription.Resource(ICONS)).withColor(0xFFFFFF).withItalic(false).withBold(false))).append(Component.literal(" "));
		}
		return c.append(Component.literal(Settings.TT_BRACKETS.bool() ? "[" + t + "]" : t).withStyle(s -> s.withColor(col).withItalic(false)));
	}

	/** Fuer die Vorschau in den Einstellungen. */
	static Component example() {
		int want = mode().get() - 1;
		Mode[] m = MODES[Settings.TT_LIST.get()];
		return tag(m[want < 0 ? 1 % m.length : want], new Rank(3, true, 2, false, false), Settings.TT_PEAK.bool());
	}

	/** Haengt den Rang vor oder hinter den Namen. */
	static Component join(Component tag, Component name) {
		Component line = Component.literal(" | ").withStyle(s -> s.withColor(0x8A8F99).withItalic(false));
		return Settings.TT_SIDE.get() == 0 ? Component.empty().append(tag).append(line).append(name) : Component.empty().append(name).append(line).append(tag);
	}

	private static Component with(Component name, UUID id) {
		Entry e = entry(id, Settings.TT_LIST.get());
		Map<String, Rank> r = e == null ? null : e.ranks;
		if (r == null || r.isEmpty()) {
			return name;
		}
		int look = look();
		if (e.look != look) {
			e.look = look;
			e.tag = make(r);
		}
		return e.tag == null ? name : join(e.tag, name);
	}

	/** Namensschild ueber dem Kopf. */
	public static Component nameTag(Component name, net.minecraft.world.entity.Entity e) {
		if (!Settings.TIER_TAGGER.enabled || !Settings.TT_TAG.bool() || !(e instanceof AbstractClientPlayer) || e == Minecraft.getInstance().player && !Settings.TT_SELF.bool()) {
			return name;
		}
		return with(name, e.getUUID());
	}

	/** Tab-Liste. */
	public static Component tab(Component name, UUID id) {
		if (!Settings.TIER_TAGGER.enabled || !Settings.TT_TAB.bool() || name == null) {
			return name;
		}
		var me = Minecraft.getInstance().player;
		return me != null && me.getUUID().equals(id) && !Settings.TT_SELF.bool() ? name : with(name, id);
	}

	// ---- Tasten ----

	/** Naechster Modus. */
	static void next() {
		if (Settings.TIER_TAGGER.enabled) {
			Setting m = mode();
			m.cycle(1);
			Settings.save();
			Minecraft.getInstance().gui.hud.setOverlayMessage(Component.literal("Tier Tagger: " + m.display()), false);
		}
	}

	private static UUID shown;
	private static String shownName;
	private static long shownAt;

	/** Alle Raenge des Spielers zeigen, den man ansieht (sonst die eigenen). */
	static void inspect() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return;
		}
		Vec3 eye = mc.player.getEyePosition(), dir = mc.player.getViewVector(1f);
		AbstractClientPlayer best = mc.player;
		double score = 0.985; // knapp zehn Grad
		for (AbstractClientPlayer p : mc.level.players()) {
			Vec3 to = p.getEyePosition().subtract(eye);
			double d = to.length(), dot = d < 0.1 ? 0 : to.dot(dir) / d;
			if (p != mc.player && d < 96 && dot > score && !p.isInvisibleTo(mc.player)) {
				score = dot;
				best = p;
			}
		}
		shown = best.getUUID();
		shownName = best.getName().getString();
		shownAt = System.currentTimeMillis();
	}

	/** Karte mit allen Raengen, oben in der Mitte. */
	static void render(GuiGraphicsExtractor g, Minecraft mc) {
		long age = System.currentTimeMillis() - shownAt;
		if (shown == null || age > 7000 || Preview.hud != null) {
			return;
		}
		int list = Settings.TT_LIST.get();
		Entry e = entry(shown, list);
		Map<String, Rank> ranks = e == null ? Map.of() : e.ranks;
		List<Mode> rows = new ArrayList<>();
		if (ranks != null) {
			for (Mode m : MODES[list]) {
				if (ranks.containsKey(m.key)) {
					rows.add(m);
				}
			}
		}
		Font f = mc.font;
		String note = ranks == null ? "Loading..." : rows.isEmpty() ? "No tiers on " + LISTS[list] : LISTS[list];
		int cols = rows.size() > 4 ? 2 : 1, cw = list == 2 ? 130 : 112, lines = (rows.size() + cols - 1) / cols;
		int w = Math.max(cols * cw + 12, Math.max(Ui.width(f, shownName, Ui.BOLD), Ui.width(f, note)) + 44), h = 34 + (lines == 0 ? 0 : lines * 13 + 6);
		float in = Math.min(1, age / 200f), out = Math.max(0, (age - 6800) / 200f), k = 1 - (1 - in) * (1 - in) - out;
		int x = (g.guiWidth() - w) / 2, y = Math.round(8 - (1 - k) * (h + 12));
		Ui.fillRaw(g, x, y, w, h, 12, 0xD8121317);
		Ui.ringRaw(g, x, y, w, h, 12, 0x34FFFFFF);
		if (!Gfx.face(g, shown, x + 9, y + 8, 18)) {
			Ui.fillRaw(g, x + 9, y + 8, 18, 18, 4, 0xFF3A3D48);
		}
		Ui.text(g, f, shownName, Ui.BOLD, x + 34, y + 8, 0xFFFFFFFF);
		Ui.text(g, f, note, x + 34, y + 19, 0xFFA6ABB8);
		for (int i = 0; i < rows.size(); i++) {
			Mode m = rows.get(i);
			Rank r = ranks.get(m.key);
			int rx = x + 10 + i % cols * cw, ry = y + 36 + i / cols * 13, rw = cols == 1 ? w - 20 : cw - 14;
			if (m.icon != 0) {
				Gfx.text(g, f, Component.literal(String.valueOf(m.icon)).withStyle(s -> s.withFont(new net.minecraft.network.chat.FontDescription.Resource(ICONS))), rx, ry, 0xFFFFFFFF, false);
			}
			Ui.text(g, f, m.name, rx + 13, ry, 0xFFD6D9E0);
			Ui.right(g, f, text(r, false), rx + rw, ry, 0xFF000000 | COLOURS[r.score(false) - 1]);
		}
	}
}
