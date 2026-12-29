package dev.jenoxx.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Rollen auf JenoXx: zeigen nur, dass jemand fuer den Client besonders ist (eigener Stern vor dem Namen), geben aber
 * keine Rechte. Vergeben werden sie vom Besitzer im JenoXx+ Menue, gespeichert auf dem Freunde-Server.
 */
public final class Roles {
	/** glyph = Zeichen der Icon-Schrift, rgb = Farbe des Sterns (laeuft in Weiss aus). */
	public record Role(String id, String name, String glyph, int rgb, String text) {}

	/** Ein Spieler mit Rolle (Liste fuer den Besitzer). */
	public record Member(String name, Role role) {}

	public static final Role OWNER = new Role("owner", "Owner", "\ue002", 0x3498DB, "Only you");
	/** Was der Besitzer vergeben kann. */
	public static final List<Role> GIVE = List.of(
			new Role("dev", "Developer", "\ue003", 0xFF2D3F, "Builds the client"),
			new Role("vip", "VIP", "\ue004", 0x9A35FF, "Very important"),
			new Role("special", "Special", "\ue005", 0xFFB400, "Someone special"),
			new Role("tester", "Tester", "\ue006", 0x3DEB6E, "Tests new things"),
			new Role("friend", "Friends", "\ue007", 0xFF4FA8, "Good friends"));
	/** Sterne, die nur der Besitzer fuer sich selbst waehlen kann: alle Rollen, dazu der schwarze und der weisse. */
	public static final List<Role> STARS = stars();

	private static volatile List<Member> members = List.of();

	private Roles() {}

	private static List<Role> stars() {
		List<Role> l = new ArrayList<>();
		l.add(OWNER);
		l.addAll(GIVE);
		l.add(new Role("plus", "JenoXx+", "\ue001", 0x8A90A0, "Black star"));
		l.add(new Role("white", "White", "\ue000", 0xFFFFFF, "White star"));
		return List.copyOf(l);
	}

	/** Rolle zur ID vom Server, null = keine. */
	public static Role of(String id) {
		if (id == null || id.isEmpty()) {
			return null;
		}
		for (Role r : STARS) {
			if (r.id().equals(id)) {
				return r;
			}
		}
		return null;
	}

	/** Alle Spieler mit Rolle, neueste zuerst (nur beim Besitzer gefuellt). */
	public static List<Member> members() {
		return members;
	}

	static void onList(String json) {
		try {
			List<Member> out = new ArrayList<>();
			for (JsonElement e : JsonParser.parseString(json).getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				Role r = of(o.get("r").getAsString());
				if (r != null) {
					out.add(new Member(o.get("n").getAsString(), r));
				}
			}
			members = List.copyOf(out);
		} catch (RuntimeException e) {
			JenoXxClient.LOGGER.warn("Bad ROLES from friend server", e);
		}
	}
}
