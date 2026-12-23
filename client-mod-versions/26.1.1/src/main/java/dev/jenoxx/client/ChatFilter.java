package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.Locale;
import java.util.regex.Pattern;

/** Ein Filter eines Chat-Tabs: entweder eine fertige Vorlage (TPA, privat, ...) oder ein eigener Text bzw. Spielername. */
final class ChatFilter {
	/** Fertige Vorlagen: Kennung und Anzeigename. */
	static final String[] PRESETS = {"tpa", "private", "mention", "players", "server", "joins", "all"};
	static final String[] PRESET_NAMES = {"TPA", "Private messages", "My name", "Player chat", "Server messages", "Joins & leaves", "Everything"};
	/** Eigene Filter. */
	static final String TEXT = "text", PLAYER = "player", NOT = "not";

	private static final int CI = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
	private static final Pattern TPA = Pattern.compile("\\btpa(here|ccept|deny|ll)?\\b|\\btp(yes|no|ahere)\\b|teleport\\S*[ -]*(request|anfrage)|(request|anfrage)\\S* .*teleport"
			+ "|(wants|would like|asked|requested|has requested) .*teleport|(möchte|will|würde) .*teleport|teleport\\S* .*(accept|deny|annehmen|ablehnen)", CI);
	private static final Pattern PRIVATE = Pattern.compile("whispers? to |flüster|^\\W*(from|to|von|an) \\S+ ?[:»>]|^\\W*(msg|pn|pm|dm)\\b"
			+ "|^\\W*\\[?[^:]{0,32}(->|→|➜|»|➔) ?(me|you|mir|dir|mich|dich)\\b|^\\W*(me|you|ich|du|mir) ?(->|→|➜|➔)", CI);
	private static final Pattern JOIN = Pattern.compile("(joined|left) the (game|server|lobby)|(joined|left)[.!]?$|hat (das spiel|den server|die lobby) (betreten|verlassen)|^\\W*\\[[+-]\\]", CI);
	private static final String SEPARATORS = ":>»›→|";

	final String type;
	final String value;

	ChatFilter(String type, String value) {
		this.type = type;
		this.value = value == null ? "" : value;
	}

	boolean preset() {
		for (String p : PRESETS) {
			if (p.equals(type)) {
				return true;
			}
		}
		return false;
	}

	/** Beschriftung in der Liste. */
	String label() {
		for (int i = 0; i < PRESETS.length; i++) {
			if (PRESETS[i].equals(type)) {
				return PRESET_NAMES[i];
			}
		}
		return (type.equals(PLAYER) ? "From " : type.equals(NOT) ? "Hide: " : "Contains: ") + value;
	}

	/** Trifft der Filter auf die Nachricht zu? */
	boolean test(Component c, String text) {
		return switch (type) {
			case "all" -> true;
			case "tpa" -> TPA.matcher(text).find();
			case "private" -> isPrivate(c, text);
			case "mention" -> mentionsMe(text);
			case "players" -> isPlayer(c, text) && !isPrivate(c, text);
			case "server" -> !isPlayer(c, text) && !isPrivate(c, text);
			case "joins" -> key(c).startsWith("multiplayer.player.") || JOIN.matcher(text).find();
			case PLAYER -> any(value, v -> from(text, v));
			default -> { // TEXT und NOT: einer der Texte (mit Komma getrennt) kommt vor
				String low = text.toLowerCase(Locale.ROOT);
				yield any(value, v -> low.contains(v.toLowerCase(Locale.ROOT)));
			}
		};
	}

	private static boolean any(String list, java.util.function.Predicate<String> p) {
		for (String v : list.split(",")) {
			if (!v.isBlank() && p.test(v.trim())) {
				return true;
			}
		}
		return false;
	}

	private static String key(Component c) {
		return c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
	}

	private static boolean isPrivate(Component c, String text) {
		return key(c).startsWith("commands.message.display") || PRIVATE.matcher(text).find();
	}

	private static boolean isPlayer(Component c, String text) {
		String k = key(c);
		if (k.startsWith("chat.type.text") || k.startsWith("chat.type.team") || k.equals("chat.type.emote")) {
			return true;
		}
		String s = ChatFeatures.senderOf(text);
		return s != null && from(text, s);
	}

	private static boolean mentionsMe(String text) {
		String me = Minecraft.getInstance().getUser().getName();
		return word(text, me, text.length()) >= 0 && !from(text, me);
	}

	/** Stelle des ganzen Wortes name in text (nur bis end), sonst -1. */
	private static int word(String text, String name, int end) {
		for (int i = indexOf(text, name, 0); i >= 0 && i + name.length() <= end; i = indexOf(text, name, i + 1)) {
			int b = i + name.length();
			if ((i == 0 || !nameChar(text.charAt(i - 1))) && (b >= text.length() || !nameChar(text.charAt(b)))) {
				return i;
			}
		}
		return -1;
	}

	private static int indexOf(String text, String name, int from) {
		for (int i = from; i + name.length() <= text.length(); i++) {
			if (text.regionMatches(true, i, name, 0, name.length())) {
				return i;
			}
		}
		return -1;
	}

	private static boolean nameChar(char ch) {
		return ch == '_' || ch >= '0' && ch <= '9' || ch >= 'a' && ch <= 'z' || ch >= 'A' && ch <= 'Z';
	}

	/**
	 * Hat dieser Spieler die Nachricht geschrieben? Der Name muss im Kopf der Nachricht stehen, also vor dem Trennzeichen
	 * zum eigentlichen Text - so zaehlt "Steve: hallo Alex" nicht als Nachricht von Alex.
	 */
	static boolean from(String text, String name) {
		int at = word(text, name, Math.min(text.length(), 64));
		if (at < 0) {
			return false;
		}
		int b = at + name.length();
		for (int i = 0; i < at; i++) {
			if (text.charAt(i) == ':' && i + 1 < text.length() && text.charAt(i + 1) == ' ') {
				return false; // der Text hat schon vorher angefangen
			}
		}
		for (int i = b; i < Math.min(text.length(), b + 24); i++) {
			if (SEPARATORS.indexOf(text.charAt(i)) >= 0) {
				return true;
			}
		}
		return text.startsWith("whispers", Math.min(text.length(), b + 1)) || text.startsWith("flüstert", Math.min(text.length(), b + 1));
	}
}
