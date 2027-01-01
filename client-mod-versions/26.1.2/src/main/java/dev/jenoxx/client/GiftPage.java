package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Verschenken (nur Besitzer): Spieler waehlen, sehen was er schon hat, Bilder anklicken, schenken. Auch der Empfang
 * von Geschenken: der Server hebt sie auf, bis das Spiel sie gezeigt hat.
 */
final class GiftPage {
	static final String[] KINDS = {"JenoXx+", "Sets", "Cosmetics", "Emotes", "Credit"};
	/** Guthaben zum Verschenken in Cent. */
	private static final int[] CREDIT = {100, 200, 300, 500, 600, 1000, 1500, 2000, 3000, 5000};
	/** Zeiten fuer JenoXx+: Titel, Untertitel, Tage. */
	private static final Object[][] TIMES = {{"1 day", "to try it", 1d}, {"7 days", "one week", 7d}, {"31 days", "one month", 31d}, {"6 months", "half a year", 183d},
			{"1 year", "366 days", 366d}, {"Forever", "never ends", -1d}};

	/** Was der Server ueber einen Spieler weiss. */
	record Info(String name, boolean known, boolean online, boolean plus, long until, Set<String> items, Roles.Role role, String discord, int waiting, int credit) {}

	private record Tile(String key, String name, String send, int price) {}

	private static volatile Info info;
	private static String asked = "";
	private static long askAt;
	static String name = "", search = "";
	/** Eigene Zeit fuer JenoXx+: Zahl und Einheit. */
	static String amount = "3";
	private static int unit = 1;
	private static final String[] UNITS = {"hours", "days", "weeks", "months", "years"};
	private static final double[] UNIT_DAYS = {1 / 24d, 1, 7, 31, 365};
	private static int kind = 1, scroll, max;
	private static final Glide GLIDE = new Glide();
	private static final Set<String> chosen = new LinkedHashSet<>();
	private static List<Tile> tiles;
	private static String done = "";
	private static long doneAt;
	/** Zweiter Klick noetig (wegnehmen, fuer alle freigeben). */
	private static String sure = "";
	private static long sureAt;

	private GiftPage() {}

	// ---------- Vom Server ----------

	static void onPlayer(String b64) {
		try {
			JsonObject o = json(b64).getAsJsonObject();
			Set<String> items = new HashSet<>();
			for (JsonElement e : o.getAsJsonArray("items")) {
				items.add(e.getAsString());
			}
			info = new Info(o.get("n").getAsString(), o.get("known").getAsBoolean(), o.get("on").getAsBoolean(), o.get("plus").getAsBoolean(), o.get("until").getAsLong(), items,
					Roles.of(o.get("role").getAsString()), o.get("discord").getAsString(), o.get("waiting").getAsInt(), o.has("credit") ? o.get("credit").getAsInt() : 0);
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Bad PLAYER from friend server", e);
		}
	}

	/** Geschenke fuer mich: als Meldung mit Bild zeigen und dem Server sagen, dass sie angekommen sind. */
	static void onGifts(String b64) {
		if (Minecraft.getInstance().player == null) {
			later = b64; // im Hauptmenue sieht man die Meldung nicht: erst in der Welt zeigen
			return;
		}
		later = "";
		try {
			JsonArray all = json(b64).getAsJsonArray();
			long last = 0;
			for (JsonElement e : all) {
				JsonObject o = e.getAsJsonObject();
				last = Math.max(last, o.get("id").getAsLong());
				FriendToasts.gift("A gift from " + o.get("src").getAsString() + "!", o.get("text").getAsString(), o.get("item").getAsString());
			}
			if (last > 0) {
				FriendClient.send("GIFTSEEN", String.valueOf(last));
			}
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Bad GIFT from friend server", e);
		}
	}

	private static String later = "";

	/** Jede Sekunde: aufgehobene Geschenke zeigen, sobald man in einer Welt ist. */
	static void deliver() {
		if (!later.isEmpty() && Minecraft.getInstance().player != null && Minecraft.getInstance().player.tickCount > 60) {
			onGifts(later);
		}
	}

	private static JsonElement json(String b64) {
		return JsonParser.parseString(new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8));
	}

	/** Bild zu "set:x", "item:x", "emote:x" oder "plus". */
	static void picture(GuiGraphicsExtractor g, String key, int x, int y, int size) {
		String id = key.substring(key.indexOf(':') + 1);
		if (key.startsWith("set:")) {
			List<String> show = pieces(id);
			int n = Math.min(4, show.size()), half = size / 2;
			for (int i = 0; i < n; i++) {
				CosmeticThumbs.draw(g, show.get(i), x + i % 2 * half, y + i / 2 * half, half);
			}
		} else if (key.startsWith("item:")) {
			CosmeticThumbs.draw(g, id, x, y, size);
		} else if (key.startsWith("credit:")) {
			coin(g, x + size / 8, y + size / 8, size * 3 / 4);
		} else {
			int s = Math.round(size * 0.7f), o = (size - s) / 2;
			if (key.startsWith("emote:")) {
				Ui.icon(g, "emote", x + o, y + o, s, Ui.TEXT);
			} else {
				ModIcons.draw(g, "logo", x + o, y + o, s, 0xFFFFFFFF);
			}
		}
	}

	/** Goldmuenze mit Euro-Zeichen: Guthaben. */
	static void coin(GuiGraphicsExtractor g, int x, int y, int size) {
		Font font = Minecraft.getInstance().font;
		Ui.fill(g, x, y, size, size, size / 2, 0xFFE0992A);
		int in = Math.max(1, size / 12);
		Ui.fill(g, x + in, y + in, size - 2 * in, size - 2 * in, (size - 2 * in) / 2, 0xFFFFCB57);
		float k = size / 13f;
		Ui.textScaled(g, font, "\u20AC", Ui.BOLD, x + size / 2f - Ui.width(font, "\u20AC", Ui.BOLD) * k / 2, y + size / 2f - 4 * k, 0xFF7A4A08, k);
	}

	/** Teile eines Sets, die auffaelligsten zuerst. */
	private static List<String> pieces(String id) {
		List<String> out = new ArrayList<>();
		for (Cosmetics.Set s : Cosmetics.SETS) {
			if (s.id().equals(id)) {
				for (Cosmetics.Slot slot : Cosmetics.Slot.values()) {
					String p = s.pieces().get(slot);
					if (p != null && CosmeticThumbs.has(p)) {
						out.add(p);
					}
				}
			}
		}
		return out;
	}

	// ---------- Daten ----------

	private static List<Tile> all() {
		if (tiles == null) {
			List<Tile> out = new ArrayList<>();
			for (Cosmetics.Set s : Cosmetics.SETS) {
				if (s.pieces().values().stream().anyMatch(Plus.PAID::contains)) {
					out.add(new Tile("set:" + s.id(), s.name(), s.id(), Plus.price("set:" + s.id())));
				}
			}
			for (Cosmetics.Item it : Cosmetics.ITEMS) {
				if (Plus.PAID.contains(it.id())) {
					out.add(new Tile("item:" + it.id(), it.name(), it.id(), Plus.price("item:" + it.id())));
				}
			}
			for (Emotes.Emote e : Emotes.ALL) {
				if (Plus.PAID_EMOTES.contains(e.id())) {
					out.add(new Tile("emote:" + e.id(), e.name(), "emote_" + e.id(), Plus.price("emote:" + e.id())));
				}
			}
			for (int c : CREDIT) {
				out.add(new Tile("credit:" + c, Plus.euro(c), String.valueOf(c), c));
			}
			tiles = out;
		}
		return tiles;
	}

	private static List<Tile> shown() {
		String q = search.trim().toLowerCase(Locale.ROOT), want = kind == 1 ? "set:" : kind == 2 ? "item:" : kind == 4 ? "credit:" : "emote:";
		List<Tile> out = new ArrayList<>();
		for (Tile t : all()) {
			// mit Suche alles auf einmal, sonst nur die gewaehlte Art
			if (q.isEmpty() ? t.key().startsWith(want) : t.name().toLowerCase(Locale.ROOT).contains(q) || t.key().contains(q.replace(' ', '_'))) {
				out.add(t);
			}
		}
		return out;
	}

	/** Alle Teile in dieser Liste? (Sets bestehen aus mehreren) */
	private static boolean in(Set<String> list, Tile t) {
		if (!t.key().startsWith("set:")) {
			return list.contains(t.send());
		}
		for (Cosmetics.Set s : Cosmetics.SETS) {
			if (s.id().equals(t.send())) {
				return s.pieces().values().stream().filter(Plus.PAID::contains).allMatch(list::contains);
			}
		}
		return false;
	}

	private static Info current() {
		Info i = info;
		return i != null && i.name().equalsIgnoreCase(name) ? i : null;
	}

	private static boolean valid() {
		return name.matches("[A-Za-z0-9_]{3,16}");
	}

	/** Schnellwahl: Spieler auf dem Server, dann Freunde (online zuerst). */
	private static List<String> people() {
		Minecraft mc = Minecraft.getInstance();
		Set<String> out = new LinkedHashSet<>();
		List<FriendClient.Friend> friends = new ArrayList<>(FriendClient.state().friends);
		friends.sort((a, b) -> a.online != b.online ? (a.online ? -1 : 1) : a.name.compareToIgnoreCase(b.name));
		for (FriendClient.Friend f : friends) {
			if (f.online) {
				out.add(f.name);
			}
		}
		if (mc.level != null) {
			for (var p : mc.level.players()) { // wer gerade in der Naehe ist
				String n = p.getName().getString();
				if (n.matches("[A-Za-z0-9_]{3,16}")) {
					out.add(n);
				}
			}
		}
		for (FriendClient.Friend f : friends) {
			out.add(f.name);
		}
		out.removeIf(n -> n.equalsIgnoreCase(mc.getUser().getName()));
		return new ArrayList<>(out);
	}

	/** Nach dem Tippen kurz warten, dann den Server fragen. */
	static void named(String v) {
		String n = v.replaceAll("[^A-Za-z0-9_]", "");
		if (!n.equals(name)) {
			name = n;
			askAt = System.currentTimeMillis() + 350;
		}
	}

	private static void tick() {
		if (valid() && !name.equalsIgnoreCase(asked) && System.currentTimeMillis() > askAt) {
			asked = name;
			Plus.admin("PLAYER", name);
		}
	}

	static void open() {
		asked = "";
		sure = "";
		done = "";
	}

	private static void say(String s) {
		done = s;
		doneAt = System.currentTimeMillis();
	}

	// ---------- Aufbau ----------

	private static int x, y, w, h;

	static void layout(int cx, int top, int cw, int bottom) {
		x = cx;
		y = top;
		w = cw;
		h = bottom - top;
	}

	static int[] nameBox() {
		return new int[]{x + 30, y, 138, 22};
	}

	static int[] searchBox() {
		int from = x + Ui.segmentedWidth(Minecraft.getInstance().font, KINDS) + 10, sw = Math.min(170, x + w - from);
		return new int[]{x + w - sw, y + 62, sw, 20};
	}

	/** Eigene Zeit rechts oben (statt der Suche): Zahl, Einheit, auswaehlen. */
	static int[] own(int i) {
		int[] r = searchBox();
		return i == 0 ? new int[]{r[0], r[1], 40, 20} : i == 1 ? new int[]{r[0] + 44, r[1], 54, 20} : new int[]{r[0] + 102, r[1], r[2] - 102, 20};
	}

	/** Eigene Zeit in Tagen (Stunden als Bruchteil), 0 = ungueltig. */
	private static double ownDays() {
		try {
			double n = Double.parseDouble(amount.replace(',', '.'));
			return n > 0 && n <= 100000 ? n * UNIT_DAYS[unit] : 0;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	static boolean timePage() {
		return times();
	}

	private static int gridTop() {
		return y + 88;
	}

	private static int gridBottom() {
		return y + h - 30;
	}

	private static int cols() {
		return Math.max(3, w / (kind == 0 && search.isBlank() ? 130 : 92));
	}

	private static int tileH() {
		return kind == 0 && search.isBlank() ? 41 : 82;
	}

	private static int[] tile(int i) {
		int n = cols(), tw = (w - 6 * (n - 1)) / n;
		return new int[]{x + i % n * (tw + 6), gridTop() + i / n * (tileH() + 6) - scroll, tw, tileH()};
	}

	private static int[] person(int i) {
		return new int[]{x + 178 + i * 25, y, 22, 22};
	}

	private static int personRoom() {
		return Math.max(0, (w - 178) / 25);
	}

	/** Knoepfe unten: 0 schenken, 1 wegnehmen, 2 frei fuer alle. */
	private static int[] button(int i) {
		int a = Math.round(w * 0.46f), b = (w - a - 12) / 2, top = y + h - 24;
		return i == 0 ? new int[]{x, top, a, 22} : new int[]{x + a + 6 + (i - 1) * (b + 6), top, b, 22};
	}

	private static boolean times() {
		return kind == 0 && search.isBlank();
	}

	private static int count() {
		return times() ? TIMES.length : shown().size();
	}

	private static String timeKey(int i) {
		return "time:" + i;
	}

	// ---------- Zeichnen ----------

	static void render(GuiGraphicsExtractor g, Font font, int mx, int my) {
		tick();
		head(g, font, name, x, y, 22);
		List<String> people = people();
		String tip = "";
		for (int i = 0; i < Math.min(personRoom(), people.size()); i++) {
			int[] r = person(i);
			boolean on = people.get(i).equalsIgnoreCase(name), hov = Ui.in(mx, my, r[0], r[1], r[2], r[3]);
			head(g, font, people.get(i), r[0], r[1], 22);
			if (on || hov) {
				Ui.ring(g, r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, 7, on ? 0xFFFFFFFF : 0x90FFFFFF);
			}
			if (hov) {
				tip = people.get(i);
			}
		}
		status(g, font, tip);
		Ui.segmented(g, font, x, y + 62, Ui.segmentedWidth(font, KINDS), 20, KINDS, search.isBlank() ? kind : -1, mx, my);
		if (times()) {
			boolean on = chosen.contains("time:own");
			pill(g, font, own(1), UNITS[unit], 0, Ui.TEXT, mx, my, true);
			pill(g, font, own(2), on ? "Chosen" : "Choose", on ? 0xFFFFFFFF : 0, on ? 0xFF101014 : ownDays() > 0 ? Ui.TEXT : Ui.MUTE, mx, my, ownDays() > 0);
		}
		Info who = current();
		int rows = (count() + cols() - 1) / cols();
		max = Math.max(0, rows * (tileH() + 6) - 6 - (gridBottom() - gridTop()));
		scroll = GLIDE.step(scroll, max);
		g.enableScissor(x - 2, gridTop() - 1, x + w + 2, gridBottom());
		if (times()) {
			for (int i = 0; i < TIMES.length; i++) {
				int[] r = tile(i);
				boolean on = chosen.contains(timeKey(i)), hov = Ui.in(mx, my, r[0], r[1], r[2], r[3]);
				Ui.iosTile(g, r[0], r[1], r[2], r[3], 14, hov ? 1f : 0f, on ? 0.7f : 0f);
				Ui.text(g, font, (String) TIMES[i][0], Ui.BOLD, r[0] + 13, r[1] + 10, Ui.TEXT);
				Ui.textScaled(g, font, (String) TIMES[i][1], Ui.REG, r[0] + 13, r[1] + 23, Ui.MUTE, 0.85f);
				if (on) {
					check(g, r);
				}
			}
		} else {
			List<Tile> list = shown();
			for (int i = 0; i < list.size(); i++) {
				int[] r = tile(i);
				if (r[1] + r[3] < gridTop() || r[1] > gridBottom()) {
					continue;
				}
				Tile t = list.get(i);
				boolean on = chosen.contains(t.key()), hov = Ui.in(mx, my, r[0], r[1], r[2], r[3]) && my >= gridTop() && my < gridBottom();
				Ui.iosTile(g, r[0], r[1], r[2], r[3], 14, hov ? 1f : 0f, on ? 0.7f : 0f);
				int mid = r[0] + r[2] / 2;
				if (t.key().startsWith("emote:")) {
					emote(g, i, t.key().substring(6), r);
				} else {
					picture(g, t.key(), mid - 23, r[1] + 5, 46);
				}
				String label = Ui.fit(font, t.name(), Math.round((r[2] - 10) / 0.88f));
				Ui.textScaled(g, font, label, Ui.BOLD, mid - Ui.width(font, label, Ui.BOLD) * 0.44f, r[1] + 55, Ui.TEXT, 0.88f);
				boolean has = who != null && in(who.items(), t), free = in(Plus.freeItems(), t);
				String sub = has ? "Has it" : free ? "Free for all" : t.key().startsWith("credit:") ? "Credit" : Plus.euro(t.price());
				Ui.textScaled(g, font, sub, Ui.REG, mid - Ui.width(font, sub) * 0.4f, r[1] + 67, has || free ? Ui.GREEN : Ui.MUTE, 0.8f);
				if (on) {
					check(g, r);
				}
			}
			if (list.isEmpty()) {
				Ui.center(g, font, "Nothing found", x + w / 2, gridTop() + 24, Ui.MUTE);
			}
		}
		g.disableScissor();
		buttons(g, font, mx, my);
	}

	private static void check(GuiGraphicsExtractor g, int[] r) {
		Ui.ring(g, r[0], r[1], r[2], r[3], 14, 0xF0FFFFFF);
		Ui.fill(g, r[0] + r[2] - 18, r[1] + 5, 13, 13, 6, 0xFFFFFFFF);
		Ui.icon(g, "check", r[0] + r[2] - 15, r[1] + 8, 7, 0xFF101014);
	}

	/** Wenige Figuren gleichzeitig: jede Kachel hat ihren festen Platz im Vorrat. */
	private static void emote(GuiGraphicsExtractor g, int i, String id, int[] r) {
		for (Emotes.Emote e : Emotes.ALL) {
			if (e.id().equals(id)) {
				if (!EmotePreview.draw(g, 40 + i % (cols() * 5), e, r[0] + 4, r[1] + 3, r[0] + r[2] - 4, r[1] + 53, 19, i % 2 == 0 ? 0.35f : -0.35f)) {
					picture(g, "emote:" + id, r[0] + r[2] / 2 - 23, r[1] + 5, 46);
				}
				return;
			}
		}
	}

	private static void head(GuiGraphicsExtractor g, Font font, String who, int hx, int hy, int size) {
		Identifier tex = Heads.get(who);
		if (tex != null) {
			Gfx.blit(g, tex, hx, hy, size, size);
			return;
		}
		Ui.fill(g, hx, hy, size, size, 7, Ui.TILE_HOVER);
		Ui.center(g, font, who.isEmpty() ? "?" : who.substring(0, 1).toUpperCase(Locale.ROOT), hx + size / 2, hy + size / 2 - 4, Ui.DIM);
	}

	/** Karte unter dem Namen: was hat der Spieler schon? */
	private static void status(GuiGraphicsExtractor g, Font font, String tip) {
		int top = y + 28;
		Ui.iosTile(g, x, top, w, 28, 12, 0f, 0.1f);
		Info i = current();
		String a, b;
		int col = Ui.TEXT;
		if (!tip.isEmpty()) {
			a = tip;
			b = "Click to choose this player";
		} else if (name.isEmpty()) {
			a = "Who gets the gift?";
			b = "Type a name or click a head. It also works while the player is offline.";
		} else if (!valid()) {
			a = name;
			b = "Names have 3 to 16 letters";
			col = Ui.DIM;
		} else if (i == null) {
			a = name;
			b = FriendClient.connected() ? "Looking up..." : "Not connected to the JenoXx server";
		} else {
			a = i.name();
			List<String> parts = new ArrayList<>();
			if (!i.known()) {
				parts.add("New here - gifts wait until the first start of JenoXx");
			} else {
				parts.add(i.online() ? "Online" : "Offline");
			}
			parts.add(!i.plus() ? "no JenoXx+" : i.until() < 0 ? "JenoXx+ forever" : "JenoXx+ until " + new java.text.SimpleDateFormat("dd.MM.yyyy").format(new java.util.Date(i.until())));
			parts.add(i.items().size() + (i.items().size() == 1 ? " item" : " items"));
			if (i.credit() != 0) {
				parts.add(Plus.euro(i.credit()) + " credit");
			}
			if (i.role() != null) {
				parts.add(i.role().name());
			}
			if (!i.discord().isEmpty()) {
				parts.add("Discord linked");
			}
			b = String.join("  \u00B7  ", parts);
		}
		boolean dot = tip.isEmpty() && i != null && i.online();
		if (dot) {
			Ui.fill(g, x + 11, top + 11, 6, 6, 3, Ui.GREEN);
		}
		int tx = x + (dot ? 23 : 12);
		Ui.text(g, font, a, Ui.BOLD, tx, top + 10, col);
		int nx = tx + Ui.width(font, a, Ui.BOLD) + 10;
		Ui.textScaled(g, font, Ui.fit(font, b, Math.round((x + w - 10 - nx) / 0.9f)), Ui.REG, nx, top + 10.5f, Ui.DIM, 0.9f);
	}

	private static void buttons(GuiGraphicsExtractor g, Font font, int mx, int my) {
		long now = System.currentTimeMillis();
		if (now - sureAt > 3500) {
			sure = "";
		}
		boolean time = times();
		int n = chosen.size();
		String what = n == 0 ? "" : n == 1 ? label(chosen.iterator().next()) : n + " gifts";
		boolean ready = n > 0 && valid() && FriendClient.connected();
		String give = now - doneAt < 3000 && !done.isEmpty() ? done : n == 0 ? time ? "Choose a time" : "Choose a gift" : !valid() ? "Choose a player" : "Give " + what + " to " + name;
		boolean ok = now - doneAt < 3000 && !done.isEmpty();
		pill(g, font, button(0), give, ready || ok ? 0xFFFFFFFF : 0, ready || ok ? 0xFF101014 : Ui.MUTE, mx, my, ready);
		boolean plusOff = time && current() != null && current().plus();
		boolean can = valid() && FriendClient.connected() && (time ? plusOff : n > 0);
		pill(g, font, button(1), sure.equals("take") ? "Really?" : time ? "Remove JenoXx+" : "Take away", 0, can ? Ui.RED : Ui.MUTE, mx, my, can);
		boolean money = chosen.stream().anyMatch(k -> k.startsWith("credit:"));
		boolean free = !time && n > 0 && freeAll();
		pill(g, font, button(2), sure.equals("free") ? "Really for everyone?" : free ? "Make it paid" : "Free for all", 0, !time && !money && n > 0 ? Ui.TEXT : Ui.MUTE, mx, my, !time && !money && n > 0);
	}

	private static void pill(GuiGraphicsExtractor g, Font font, int[] r, String s, int fill, int text, int mx, int my, boolean active) {
		boolean hov = active && Ui.in(mx, my, r[0], r[1], r[2], r[3]);
		if (fill != 0) {
			Ui.fill(g, r[0], r[1], r[2], r[3], 11, hov ? 0xFFDFE3EA : fill);
		} else {
			Ui.iosTile(g, r[0], r[1], r[2], r[3], 11, hov ? 1f : 0f, 0f);
		}
		Ui.center(g, font, Ui.fit(font, s, r[2] - 14), r[0] + r[2] / 2, r[1] + 7, text);
	}

	private static String label(String key) {
		if (key.equals("time:own")) {
			return "JenoXx+ for " + amount + " " + UNITS[unit];
		}
		if (key.startsWith("time:")) {
			Object[] t = TIMES[Integer.parseInt(key.substring(5))];
			return "JenoXx+ " + (((Double) t[2]) < 0 ? "forever" : "for " + t[0]);
		}
		for (Tile t : all()) {
			if (t.key().equals(key)) {
				return key.startsWith("credit:") ? t.name() + " credit" : t.name();
			}
		}
		return key;
	}

	private static List<Tile> picked() {
		List<Tile> out = new ArrayList<>();
		for (Tile t : all()) {
			if (chosen.contains(t.key())) {
				out.add(t);
			}
		}
		return out;
	}

	private static boolean freeAll() {
		List<Tile> p = picked();
		return !p.isEmpty() && p.stream().allMatch(t -> in(Plus.freeItems(), t));
	}

	// ---------- Eingabe ----------

	/** true = Klick verbraucht; danach muessen die Eingabefelder neu gebaut werden, wenn sich der Name geaendert hat. */
	static boolean click(Font font, double mx, double my) {
		List<String> people = people();
		for (int i = 0; i < Math.min(personRoom(), people.size()); i++) {
			int[] r = person(i);
			if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
				name = people.get(i);
				askAt = 0;
				MenuFrame.click();
				return true;
			}
		}
		int s = Ui.segmentAt(font, x, y + 62, Ui.segmentedWidth(font, KINDS), 20, KINDS, mx, my);
		if (s >= 0) {
			if ((s == 0) != (kind == 0)) {
				chosen.clear();
			}
			kind = s;
			search = "";
			scroll = 0;
			sure = "";
			MenuFrame.click();
			return true;
		}
		if (times()) {
			int[] u = own(1), c = own(2);
			if (Ui.in(mx, my, u[0], u[1], u[2], u[3])) {
				unit = (unit + 1) % UNITS.length;
				MenuFrame.click();
				return true;
			}
			if (Ui.in(mx, my, c[0], c[1], c[2], c[3]) && ownDays() > 0) {
				boolean had = chosen.contains("time:own");
				chosen.clear();
				if (!had) {
					chosen.add("time:own");
				}
				MenuFrame.click();
				return true;
			}
		}
		for (int i = 0; i < 3; i++) {
			int[] r = button(i);
			if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
				press(i);
				return true;
			}
		}
		if (my >= gridTop() && my < gridBottom()) {
			List<Tile> list = times() ? List.of() : shown();
			for (int i = 0; i < count(); i++) {
				int[] r = tile(i);
				if (Ui.in(mx, my, r[0], r[1], r[2], r[3])) {
					String key = times() ? timeKey(i) : list.get(i).key();
					boolean had = chosen.contains(key);
					chosen.removeIf(k -> k.startsWith("time:")); // immer nur eine Zeit, nie zusammen mit Cosmetics
					if (had) {
						chosen.remove(key);
					} else {
						if (times()) {
							chosen.clear();
						}
						chosen.add(key);
					}
					done = "";
					sure = "";
					MenuFrame.click();
					return true;
				}
			}
		}
		return false;
	}

	private static void press(int i) {
		boolean time = times();
		if (!FriendClient.connected() || i < 2 && !valid() || (i != 1 || !time) && chosen.isEmpty()) {
			return;
		}
		MenuFrame.click();
		if (i == 0) {
			String what = chosen.size() == 1 ? label(chosen.iterator().next()) : chosen.size() + " gifts";
			for (String key : chosen) {
				if (key.startsWith("time:")) {
					double d = key.equals("time:own") ? ownDays() : (Double) TIMES[Integer.parseInt(key.substring(5))][2];
					Plus.admin("PLUS", name, d < 0 ? "-1" : String.format(Locale.ROOT, "%.5f", d));
				}
			}
			for (Tile t : picked()) {
				Plus.admin(t.key().startsWith("credit:") ? "CREDIT" : "ITEM", name, t.send());
			}
			say("Sent: " + what);
			chosen.clear();
			return;
		}
		if (i == 2 && (time || chosen.stream().anyMatch(k -> k.startsWith("credit:")))) {
			return;
		}
		String ask = i == 1 ? "take" : "free";
		boolean paid = i == 2 && freeAll();
		if (!paid && !sure.equals(ask)) {
			sure = ask;
			sureAt = System.currentTimeMillis();
			return;
		}
		sure = "";
		if (i == 1 && time) {
			Plus.admin("PLUS", name, "0");
			say("JenoXx+ removed");
			return;
		}
		for (Tile t : picked()) {
			if (i == 1 && t.key().startsWith("credit:")) {
				Plus.admin("CREDIT", name, "-" + t.send());
			} else if (i == 1) {
				Plus.admin("UNITEM", name, t.send());
			} else {
				Plus.admin(paid ? "UNFREE" : "FREE", t.send());
			}
		}
		say(i == 1 ? "Taken away" : paid ? "Costs money again" : "Free for everyone now");
		chosen.clear();
	}

	static void wheel(double dy) {
		GLIDE.wheel(scroll, -dy * 44, max);
	}
}
