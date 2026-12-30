package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Ein Filter eines Chat-Tabs: eine fertige Vorlage (TPA, privat, ...) oder etwas Eigenes (Text, Wort, Anfang, Spieler,
 * Muster). Jeder Filter zeigt passende Nachrichten oder blendet sie aus ({@link #hide}).
 */
final class ChatFilter {
	/** Fertige Vorlagen: Kennung und Anzeigename. */
	static final String[] PRESETS = {"all", "players", "friends", "private", "mention", "tpa", "trade", "money", "party", "team",
			"joins", "deaths", "advancements", "server", "links", "questions", "ads"};
	static final String[] PRESET_NAMES = {"Everything", "Player chat", "My friends", "Private messages", "My name", "TPA", "Trades", "Money", "Party & clan", "Team & staff",
			"Joins & leaves", "Deaths", "Advancements", "Server messages", "Links", "Questions", "Ads & votes"};
	/** Eigene Filter. */
	static final String TEXT = "text", WORD = "word", STARTS = "starts", PLAYER = "player", REGEX = "regex";

	private static final int CI = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
	private static final Pattern TPA = Pattern.compile("\\btpa(here|ccept|deny|ll)?\\b|\\btp(yes|no|ahere)\\b|teleport\\S*[ -]*(request|anfrage)|(request|anfrage)\\S* .*teleport"
			+ "|(wants|would like|asked|requested|has requested) .*teleport|(möchte|will|würde) .*teleport|teleport\\S* .*(accept|deny|annehmen|ablehnen)", CI);
	private static final Pattern PRIVATE = Pattern.compile("whispers? to |flüster|^\\W*(from|to|von|an) \\S+ ?[:»>]|^\\W*(msg|pn|pm|dm)\\b"
			+ "|^\\W*\\[?[^:]{0,32}(->|→|➜|»|➔) ?(me|you|mir|dir|mich|dich)\\b|^\\W*(me|you|ich|du|mir) ?(->|→|➜|➔)", CI);
	private static final Pattern JOIN = Pattern.compile("(joined|left) the (game|server|lobby)|(joined|left)[.!]?$|hat (das spiel|den server|die lobby) (betreten|verlassen)|^\\W*\\[[+-]\\]", CI);
	private static final Pattern TRADE = Pattern.compile("\\b(trade|trading|tausch\\w*|handel\\w*|verkauf\\w*|kauf\\w*|sell\\w*|buy\\w*|wts|wtb|wtt|suche|biete|auction|auktion|ah|gs)\\b", CI);
	private static final Pattern MONEY = Pattern.compile("[$€]\\s?\\d|\\d\\s?[$€]|\\b(coins?|money|geld|balance|kontostand|paid|bezahlt|überwiesen|erhalten|received|payout)\\b", CI);
	private static final Pattern PARTY = Pattern.compile("^\\W*(party|clan|guild|gilde|squad|gang|faction|crew|p|cc)\\b\\W|\\[(party|clan|guild|gilde|squad|gang|faction|crew)[^\\]]*\\]"
			+ "|\\b(party|clan|guild|gilde|squad)\\b.*(invite|einladung|eingeladen|joined|left|beigetreten|verlassen)", CI);
	private static final Pattern STAFF = Pattern.compile("^\\W*(owner|inhaber|admin\\w*|dev\\w*|sr\\.?mod\\w*|mod\\w*|supp\\w*|helper|builder|staff|team|content)\\b[^:»>]{0,24}[:»>|\\])]|staff ?chat|teamchat", CI);
	private static final Pattern DEATH = Pattern.compile("\\b(was (slain|shot|killed|blown up|fireballed|pummeled|squashed|impaled|pricked|burnt)|drowned|blew up|fell (from|off|out)|hit the ground too hard|died"
			+ "|burned to death|went up in flames|tried to swim in lava|starved to death|suffocated in|withered away|wurde (von|durch) .*(getötet|erschlagen|erschossen|besiegt)|ist (gestorben|ertrunken|verbrannt|verhungert)|starb)\\b", CI);
	private static final Pattern ADVANCE = Pattern.compile("has (made the advancement|completed the challenge|reached the goal)|hat (den fortschritt|die aufgabe|das ziel) ", CI);
	private static final Pattern LINK = Pattern.compile("https?://|\\bwww\\.|\\bdiscord\\.gg\\b|\\b[a-z0-9-]{2,}\\.(de|com|net|org|gg|io|eu|me|tv|shop|xyz)\\b", CI);
	private static final Pattern ADS = Pattern.compile("\\b(vote|votes|voted|voting|abstimm\\w*|gevotet|store|shop|webshop|sale|rabatt|angebot|discount|crate ?keys?|giveaway|gewinnspiel|\\d+ ?%)\\b|/vote|/store|/shop|\\bdiscord\\.gg\\b", CI);
	private static final String SEPARATORS = ":>»›→|";

	final String type;
	final String value;
	/** true = passende Nachrichten ausblenden statt zeigen. */
	boolean hide;
	private Pattern pattern;

	ChatFilter(String type, String value, boolean hide) {
		this.type = type;
		this.value = value == null ? "" : value;
		this.hide = hide;
		if (type.equals(REGEX)) {
			pattern = compile(this.value);
		}
	}

	/** Muster lesen; null = Schreibfehler darin. */
	static Pattern compile(String s) {
		try {
			return Pattern.compile(s, CI);
		} catch (java.util.regex.PatternSyntaxException e) {
			return null;
		}
	}

	/** Aus den gespeicherten Daten: "!" davor = ausblenden ("not:" stammt aus aelteren Versionen). */
	static ChatFilter read(String s) {
		boolean hide = s.startsWith("!");
		if (hide) {
			s = s.substring(1);
		}
		int c = s.indexOf(':');
		String type = c < 0 ? s : s.substring(0, c), value = c < 0 ? "" : s.substring(c + 1);
		return type.equals("not") ? new ChatFilter(TEXT, value, true) : new ChatFilter(type, value, hide);
	}

	String write() {
		return (hide ? "!" : "") + (value.isEmpty() ? type : type + ":" + value);
	}

	boolean preset() {
		return java.util.Arrays.asList(PRESETS).contains(type);
	}

	/** Beschriftung in der Liste. */
	String label() {
		for (int i = 0; i < PRESETS.length; i++) {
			if (PRESETS[i].equals(type)) {
				return PRESET_NAMES[i];
			}
		}
		return switch (type) {
			case PLAYER -> "From " + value;
			case WORD -> "Word: " + value;
			case STARTS -> "Starts: " + value;
			case REGEX -> "Pattern: " + value;
			default -> "Contains: " + value;
		};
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
			case "friends" -> {
				String s = ChatFeatures.senderOf(text);
				yield s != null && FriendClient.isFriend(Nick.realName(s));
			}
			case "trade" -> TRADE.matcher(text).find();
			case "money" -> MONEY.matcher(text).find();
			case "party" -> key(c).startsWith("chat.type.team") || PARTY.matcher(text).find();
			case "team" -> STAFF.matcher(text).find();
			case "deaths" -> key(c).startsWith("death.") || !isPlayer(c, text) && DEATH.matcher(text).find();
			case "advancements" -> key(c).startsWith("chat.type.advancement") || ADVANCE.matcher(text).find();
			case "links" -> LINK.matcher(text).find();
			case "questions" -> isPlayer(c, text) && text.indexOf('?') >= 0;
			case "ads" -> !isPrivate(c, text) && ADS.matcher(text).find();
			case PLAYER -> any(value, v -> from(text, v));
			case WORD -> any(value, v -> word(text, v, text.length()) >= 0);
			case STARTS -> {
				String t = text.stripLeading();
				yield any(value, v -> t.regionMatches(true, 0, v, 0, v.length()));
			}
			case REGEX -> pattern != null && pattern.matcher(text.length() > 400 ? text.substring(0, 400) : text).find();
			default -> { // TEXT: einer der Texte (mit Komma getrennt) kommt vor
				String low = text.toLowerCase(Locale.ROOT);
				yield any(value, v -> low.contains(v.toLowerCase(Locale.ROOT)));
			}
		};
	}

	/** Woran man "solche" Nachrichten erkennt: der Anfang in Klammern ("[Shop]") oder die ersten festen Woerter. */
	static ChatFilter similar(String text, boolean hide) {
		String t = text.strip();
		int close = t.isEmpty() ? -1 : t.indexOf(t.charAt(0) == '[' ? ']' : t.charAt(0) == '(' ? ')' : '\0');
		if (close > 1 && close < 24) {
			return new ChatFilter(STARTS, t.substring(0, close + 1), hide);
		}
		StringBuilder b = new StringBuilder();
		int n = 0;
		for (String w : t.split(" ")) {
			if (n >= 2 || w.matches(".*[0-9,].*")) {
				break;
			}
			b.append(n++ > 0 ? " " : "").append(w);
		}
		return b.length() >= 3 ? new ChatFilter(STARTS, b.toString(), hide) : new ChatFilter(TEXT, t.replace(",", " ").substring(0, Math.min(24, t.length())).strip(), hide);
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
