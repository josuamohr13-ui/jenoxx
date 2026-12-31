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
	/** Symbole in der Schrift "icons": ab \ue010 der Koerper (wird eingefaerbt), ab \ue040 die bunten Teile darueber. */
	static final int ICONS = 40;

	/** fans = wie viele den Code benutzen (nur beim eigenen Eintrag bekannt, sonst 0). */
	record Creator(String name, String code, int icon, int rgb, int fans) {}

	/** Eigener Eintrag (null = kein Creator) und der Creator, dessen Code man benutzt. */
	static volatile Creator own, fan;
	private static volatile List<Creator> all = List.of();

	private Creators() {}

	private static Creator read(JsonObject o, String name) {
		return new Creator(o.has("name") ? o.get("name").getAsString() : name, o.get("code").getAsString(), icon(o.get("icon").getAsInt()),
				o.get("rgb").getAsInt() & 0xFFFFFF, o.has("fans") ? o.get("fans").getAsInt() : 0);
	}

	private static int icon(int i) {
		return Math.max(0, Math.min(ICONS - 1, i));
	}

	static void onPerks(JsonObject o) {
		own = o.has("creator") ? read(o.getAsJsonObject("creator"), Minecraft.getInstance().getUser().getName()) : null;
		fan = o.has("fan") ? read(o.getAsJsonObject("fan"), "") : null;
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
			return c == null ? null : new int[]{c.icon(), c.rgb()};
		}
		Plus.Extra e = Plus.extra(name);
		return e == null ? null : e.badge();
	}

	static int[] badge(JsonObject extra) {
		if (!extra.has("c") || !extra.get("c").isJsonArray() || extra.getAsJsonArray("c").size() < 2) {
			return null;
		}
		JsonArray c = extra.getAsJsonArray("c");
		return new int[]{icon(c.get(0).getAsInt()), c.get(1).getAsInt() & 0xFFFFFF};
	}

	/** Zwei Zeichen uebereinander: \ue0ff geht genau eine Zeichenbreite zurueck. */
	static MutableComponent glyph(int icon, int rgb) {
		var s = NameStyle.icon(null, false).getStyle();
		return Component.empty().append(Component.literal(String.valueOf((char) (0xE010 + icon))).withStyle(s.withColor(rgb)))
				.append(Component.literal("\ue0ff" + (char) (0xE040 + icon)).withStyle(Gfx.noShadow(s.withColor(0xFFFFFF))));
	}

	/** Schmaler Abstand zwischen Stern und Symbol. */
	static MutableComponent gap() {
		return Component.literal("\ue0fe").withStyle(NameStyle.icon(null, false).getStyle());
	}

	/** Stern, dahinter das Creator-Symbol (falls es eins gibt), dann ein Leerzeichen. */
	static MutableComponent mark(String who, MutableComponent star) {
		MutableComponent out = Component.empty().append(star);
		int[] b = who == null || !Settings.CL_CREATOR_ICON.bool() ? null : badge(who);
		if (b != null) {
			return out.append(gap()).append(glyph(b[0], b[1])).append(gap()).append(gap()); // schmaler als ein Leerzeichen
		}
		return out.append(Component.literal(" "));
	}
}
