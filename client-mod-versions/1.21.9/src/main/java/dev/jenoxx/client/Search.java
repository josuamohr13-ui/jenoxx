package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Grosse Suche ueber alles: Mods, jede einzelne Einstellung, Seiten, Cosmetics und Emotes. Sie kennt Themen - wer
 * "fps" tippt, findet auch Schilder, Partikel oder das Neuberechnen der Cosmetics - und versteht deutsche Woerter.
 */
final class Search {
	static final int MOD = 1, SETTING = 2, PAGE = 3, LOOK = 4;

	/** Ein Treffer. module/setting je nach Art gesetzt, sonst open. */
	static final class Hit {
		final int kind;
		final String title, path, icon;
		final ClientModule module;
		final Setting setting;
		final Runnable open;
		/** Suchtexte: Name, naehere Umgebung, alles Weitere. */
		private final String name, near, wide;
		int score;

		Hit(int kind, String title, String path, String icon, ClientModule module, Setting setting, Runnable open, String near, String wide) {
			this.kind = kind;
			this.title = title;
			this.path = path;
			this.icon = icon;
			this.module = module;
			this.setting = setting;
			this.open = open;
			name = low(title);
			this.near = low(near);
			this.wide = low(wide);
		}
	}

	/** Themen: links, was man tippt; rechts, wonach dann auch gesucht wird. */
	private static final String[][] TOPICS = {
			{"fps lag laggy performance leistung ruckelt ruckeln schneller fast frames", "fps|performance|every frame|per second|frame rate|recalculate|skips|near me|always draw|memory|motion blur|particles|clouds|shadow|detail"},
			{"music musik song spotify lied lieder", "music|song|lyrics|spotify|cover"},
			{"sky himmel", "sky|clouds|horizon|fog|sun|moon|stars|time of day|weather"},
			{"sign schild schilder", "sign|shield"},
			{"keys keyboard tastatur tasten taste", "keystrokes|hotkey|key|mouse buttons|cps"},
			{"friends freunde freund", "friend|message|chat"},
			{"colour color colors farbe farben", "colour|color|rainbow"},
			{"voice mikrofon mic sprache sprechen", "voice|microphone"},
			{"sound sounds ton audio laut lautstaerke", "sound|volume|voice|music|chime"},
			{"coords koordinaten position", "coordinates|waypoint|direction|biome"},
			{"armor ruestung rüstung", "armor|durability|shield"},
			{"tier tiers rang rank mctiers", "tier"},
			{"pvp combat kampf", "tier|hitbox|crosshair|cps|combo|reach|keystrokes|potion|hit colour|armor|shield|saturation|low health"},
			{"chat nachrichten nachricht", "chat|message|mention|tab"},
			{"clip clips video aufnahme aufnehmen screenshot bild bilder", "clip|screenshot|picture|image|photo"},
			{"size groesse größe scale", "size|scale|width|height"},
			{"dark light dunkel hell theme design aussehen", "design|theme|dark|light|accent|corner|glass|background"},
			{"inventory inventar items kisten truhe", "inventory|shulker|chest|item"},
			{"cape umhang wings fluegel flügel pet haustier", "cape|wings|pet|cosmetic"},
			{"emote emotes tanz tanzen", "emote|dance"},
			{"server ip", "server|ping|tab editor|host"},
			{"time zeit uhr", "time|clock|timer|stopwatch|uptime|day counter"},
			{"weather wetter regen", "weather|rain|clouds|sky"},
			{"name nametag namen", "name|nick|tag"},
			{"map karte wegpunkt wegpunkte", "waypoint|coordinates|locator"},
			{"text schrift font", "text|font|label"},
	};

	private static List<Hit> all;
	private static long builtAt;

	private Search() {}

	private static String low(String s) {
		return s == null ? "" : s.toLowerCase(Locale.ROOT);
	}

	/** Alles einsammeln (kurz gemerkt - Einstellungen blenden sich gegenseitig ein und aus). */
	private static List<Hit> index() {
		if (all != null && System.currentTimeMillis() - builtAt < 1500) {
			return all;
		}
		List<Hit> out = new ArrayList<>();
		for (ClientModule m : ClientModule.ALL) {
			if (!m.menuHidden) {
				String cat = ModIcons.CATEGORIES[ModIcons.categoryOf(m.id)];
				out.add(new Hit(MOD, m.name, m.description, m.id, m, null, null, cat + " " + m.id.replace('_', ' '), m.description));
			}
			String head = "";
			for (Setting s : m.settings) {
				if (s.type == Setting.Type.HEADER) {
					head = s.label;
					continue;
				}
				if (s.label.isEmpty() || !s.isVisible()) {
					continue;
				}
				String more = s.choices == null ? "" : String.join(" ", s.choices);
				out.add(new Hit(SETTING, s.label, head.isEmpty() ? m.name : m.name + "  \u203A  " + head, m == Settings.DESIGN ? "palette_mod" : m.id, m, s, null,
						m.name + " " + head, more + " " + s.id.replace('_', ' ')));
			}
		}
		page(out, "Mods", "Every mod", "grid", MenuFrame.NAV_MODS, "module tiles");
		page(out, "Waypoints", "Places you saved", "pin", MenuFrame.NAV_WAYPOINTS, "map coordinates");
		page(out, "To-Do", "Your list", "list", MenuFrame.NAV_TODO, "tasks notes");
		page(out, "Profiles", "Different mods and HUDs", "layout", MenuFrame.NAV_PROFILES, "presets switch");
		page(out, "Cosmetics", "Wings, capes, hats and pets", "shirt", MenuFrame.NAV_COSMETICS, "skin shop");
		page(out, "Emotes", "Dances and moves", "emote", MenuFrame.NAV_EMOTES, "dance wheel");
		page(out, "Friends", "Chat and see who is online", "friends", MenuFrame.NAV_FRIENDS, "message");
		page(out, "MCStory", "Pictures of your day", "camera", MenuFrame.NAV_STORY, "photo story");
		page(out, "JenoXx+", "Everything around JenoXx+", "star", MenuFrame.NAV_PLUS, "plus music sign name");
		page(out, "Edit HUD", "Move everything on your screen", "layout", MenuFrame.NAV_HUD, "position editor");
		page(out, "Design", "Light, dark and colours", "palette", MenuFrame.NAV_DESIGN, "theme");
		page(out, "Settings", "General settings", "gear", MenuFrame.NAV_SETTINGS, "client options");
		page(out, "Switch account", "Play with another account", "user", MenuFrame.NAV_ACCOUNT, "login name");
		for (Cosmetics.Item it : Cosmetics.ITEMS) {
			String slot = it.slot().name().charAt(0) + low(it.slot().name()).substring(1);
			out.add(new Hit(LOOK, it.name(), "Cosmetic  \u203A  " + slot, "shirt", null, null, () -> MenuFrame.navigate(MenuFrame.NAV_COSMETICS, null), "cosmetic " + slot, it.desc()));
		}
		for (Emotes.Emote e : Emotes.ALL) {
			out.add(new Hit(LOOK, e.name(), "Emote", "emote", null, null, () -> MenuFrame.navigate(MenuFrame.NAV_EMOTES, null), "emote", ""));
		}
		builtAt = System.currentTimeMillis();
		return all = out;
	}

	private static void page(List<Hit> out, String name, String desc, String icon, int nav, String words) {
		out.add(new Hit(PAGE, name, desc, icon, null, null, () -> MenuFrame.navigate(nav, null), words, desc));
	}

	/** Beste Treffer zuerst. kind = 0 fuer alles. */
	static List<Hit> find(String query, int kind) {
		String[] words = low(query).trim().split("\\s+");
		List<Hit> out = new ArrayList<>();
		if (words[0].isEmpty()) {
			return out;
		}
		String[][] topics = new String[words.length][];
		for (int i = 0; i < words.length; i++) {
			topics[i] = topic(words[i]);
		}
		for (Hit h : index()) {
			if (kind != 0 && h.kind != kind) {
				continue;
			}
			int sum = 0;
			for (int i = 0; i < words.length && sum >= 0; i++) {
				int s = score(h, words[i], topics[i]);
				sum = s == 0 ? -1 : sum + s;
			}
			if (sum > 0) {
				h.score = sum + (h.kind == MOD ? 14 : h.kind == PAGE ? 10 : h.kind == SETTING ? 4 : 0);
				out.add(h);
			}
		}
		out.sort((a, b) -> b.score != a.score ? b.score - a.score : a.title.compareToIgnoreCase(b.title));
		return out;
	}

	private static String[] topic(String word) {
		if (word.length() < 2) {
			return new String[0];
		}
		for (String[] t : TOPICS) {
			for (String w : t[0].split(" ")) {
				if (w.equals(word) || word.length() >= 4 && w.startsWith(word)) {
					return t[1].split("\\|");
				}
			}
		}
		return new String[0];
	}

	private static int score(Hit h, String w, String[] topic) {
		if (h.name.equals(w)) {
			return 120;
		}
		if (h.name.startsWith(w)) {
			return 100;
		}
		if (h.name.contains(" " + w)) {
			return 80;
		}
		if (w.length() > 1 && h.name.contains(w)) {
			return 60;
		}
		if (starts(h.near, w)) {
			return 45;
		}
		if (w.length() > 2 && starts(h.wide, w)) {
			return 30;
		}
		for (int i = 0; i < topic.length; i++) {
			if (starts(h.name, topic[i])) {
				return 28 - Math.min(8, i);
			}
		}
		for (String t : topic) {
			if (starts(h.near, t) || h.kind != LOOK && starts(h.wide, t)) {
				return 12;
			}
		}
		return 0;
	}

	/** Kommt w am Anfang eines Wortes vor? */
	private static boolean starts(String text, String w) {
		for (int i = text.indexOf(w); i >= 0; i = text.indexOf(w, i + 1)) {
			if (i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1))) {
				return true;
			}
		}
		return false;
	}
}
