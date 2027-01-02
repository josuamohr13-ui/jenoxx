package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * Creator Codes: ein Creator hat ein eigenes Symbol neben dem Namen, alle mit seinem Code tragen es auch.
 * Was gilt, weiss der Freunde-Server; hier steht nur, was er zuletzt geschickt hat.
 */
final class Creators {
	/** So viele Symbole kennt diese Version (jedes fuer einen Creator gezeichnet). In der Schrift "icons": ab U+E010 der Koerper, der eingefaerbt wird, ab U+E040 die bunten Teile darueber. */
	static final int TOTAL = 1;
	/** Symbole ohne eigenen Koerper: sie liegen auf dem Stern, der seine Rollenfarbe behaelt. Zeichen ab U+E070. */
	private static final java.util.Set<Integer> STAR = java.util.Set.of(0);

	/** Jemand, der den eigenen Code benutzt, und seit wann (Millisekunden). */
	record Fan(String name, long since) {}

	/** Die letzten 20, neue zuerst; nur beim eigenen Creator-Eintrag bekannt. */
	static volatile List<Fan> fans = List.of();
	/** Wunsch fuer ein eigenes Symbol: open, work, no oder done. */
	record Wish(String name, String text, int rgb, String state) {}

	static volatile Wish wish;
	private static volatile List<Wish> wishes = List.of();
	/** fans = wie viele den Code benutzen, week = davon neu in den letzten sieben Tagen (nur beim eigenen Eintrag bekannt, sonst 0). */
	record Creator(String name, String code, int icon, int rgb, int fans, int week) {
		String people() {
			return fans == 1 ? "1 person uses it" : fans + " people use it";
		}
	}

	/** Eigener Eintrag (null = kein Creator) und der Creator, dessen Code man benutzt. */
	static volatile Creator own, fan;
	private static volatile List<Creator> all = List.of();

	private Creators() {}

	private static Creator read(JsonObject o, String name) {
		return new Creator(o.has("name") ? o.get("name").getAsString() : name, o.get("code").getAsString(), icon(o.get("icon").getAsInt()),
				o.get("rgb").getAsInt() & 0xFFFFFF, o.has("fans") ? o.get("fans").getAsInt() : 0, o.has("week") ? o.get("week").getAsInt() : 0);
	}

	/** -1 = noch keins, oder neuer als diese Version. */
	private static int icon(int i) {
		return i >= 0 && i < TOTAL ? i : -1;
	}

	static void onPerks(JsonObject o) {
		own = o.has("creator") ? read(o.getAsJsonObject("creator"), Minecraft.getInstance().getUser().getName()) : null;
		JsonObject c = own == null ? new JsonObject() : o.getAsJsonObject("creator");
		List<Fan> l = new ArrayList<>();
		if (c.has("last")) {
			for (var e : c.getAsJsonArray("last")) {
				l.add(new Fan(e.getAsJsonArray().get(0).getAsString(), e.getAsJsonArray().get(1).getAsLong()));
			}
		}
		fans = l;
		wish = c.has("wish") ? wish(c.getAsJsonObject("wish")) : null;
		fan = o.has("fan") ? read(o.getAsJsonObject("fan"), "") : null;
	}

	private static Wish wish(JsonObject o) {
		return new Wish(o.has("name") ? o.get("name").getAsString() : "", o.get("text").getAsString(), o.get("rgb").getAsInt() & 0xFFFFFF, o.get("state").getAsString());
	}

	/** Alle offenen Wuensche, fuer den Besitzer. */
	static void onWishes(String json) {
		try {
			List<Wish> l = new ArrayList<>();
			for (var e : JsonParser.parseString(json).getAsJsonArray()) {
				l.add(wish(e.getAsJsonObject()));
			}
			wishes = l;
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Bad WISHES from friend server", e);
		}
	}

	static List<Wish> wishes() {
		return wishes;
	}

	/** Liste fuer den Besitzer. */
	static void onList(String json) {
		try {
			List<Creator> l = new ArrayList<>();
			JsonArray a = JsonParser.parseString(json).getAsJsonArray();
			for (var e : a) {
				l.add(read(e.getAsJsonObject(), "?"));
			}
			all = l;
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Bad CREATORS from friend server", e);
		}
	}

	static List<Creator> all() {
		return all;
	}

	/** {Symbol, Farbe} neben dem Namen dieses Spielers, null = keins. */
	static int[] badge(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && name.equalsIgnoreCase(mc.player.getName().getString())) {
			Creator c = own != null ? own : fan;
			return c == null || c.icon() < 0 ? null : new int[]{c.icon(), c.rgb()};
		}
		Plus.Extra e = Plus.extra(name);
		return e == null ? null : e.badge();
	}

	static int[] badge(JsonObject extra) {
		if (!extra.has("c") || !extra.get("c").isJsonArray() || extra.getAsJsonArray("c").size() < 2) {
			return null;
		}
		JsonArray c = extra.getAsJsonArray("c");
		int i = icon(c.get(0).getAsInt());
		return i < 0 ? null : new int[]{i, c.get(1).getAsInt() & 0xFFFFFF};
	}

	/** Zwei Zeichen uebereinander: \ue0ff geht genau eine Zeichenbreite zurueck. */
	static MutableComponent glyph(int icon, int rgb) {
		var s = NameStyle.icon(null, false).getStyle();
		if (STAR.contains(icon)) {
			return on(NameStyle.icon(null, false), icon);
		}
		return Component.empty().append(Component.literal(String.valueOf((char) (0xE010 + icon))).withStyle(s.withColor(rgb)))
				.append(Component.literal("\ue0ff" + (char) (0xE040 + icon)).withStyle(Gfx.noShadow(s.withColor(0xFFFFFF))));
	}

	/** Schmaler Abstand zwischen Stern und Symbol. */
	static MutableComponent gap() {
		return Component.literal("\ue0fe").withStyle(NameStyle.icon(null, false).getStyle());
	}

	private static MutableComponent on(MutableComponent star, int icon) {
		return Component.empty().append(star).append(Component.literal("\ue0ff" + (char) (0xE070 + icon)).withStyle(Gfx.noShadow(NameStyle.icon(null, false).getStyle().withColor(0xFFFFFF))));
	}

	/**
	 * Was vor dem Namen steht, wenn man ein Creator-Symbol traegt: auf dem Stern liegt es direkt (die Rolle sieht man an seiner Farbe);
	 * andere Symbole ersetzen den Stern, dann zeigt ein kleines Plus die Farbe der Rolle oder JenoXx+.
	 */
	static MutableComponent sign(int icon, int rgb, MutableComponent star, Roles.Role role, boolean plus) {
		if (STAR.contains(icon)) {
			return on(star, icon);
		}
		MutableComponent out = glyph(icon, rgb);
		if (role != null || plus) {
			out.append(Component.literal("\ue0fc").withStyle(NameStyle.icon(null, false).getStyle().withColor(role != null ? role.rgb() : 0xFFFFFF)));
		}
		return out;
	}

	/** Stern oder Creator-Symbol, dann ein Abstand. */
	static MutableComponent mark(String who, MutableComponent star) {
		int[] b = who == null || !Settings.CL_CREATOR_ICON.bool() ? null : badge(who);
		if (b != null) {
			return Component.empty().append(sign(b[0], b[1], star, Plus.roleOf(who), Plus.plusUser(who))).append(gap()).append(gap()); // schmaler als ein Leerzeichen
		}
		return Component.empty().append(star).append(Component.literal(" "));
	}
}
