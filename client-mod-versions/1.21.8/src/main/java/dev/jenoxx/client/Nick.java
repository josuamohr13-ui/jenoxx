package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nick Name: ersetzt Spielernamen (dich und andere) ueberall, wo der Mod es darf (Nametags, Tab, Chat, Scoreboard).
 * Nur fuer dich sichtbar. Ersetzt wird nur das ganze Wort (Name), Farben und Klick-Aktionen bleiben erhalten.
 */
public final class Nick {
	private static String builtFrom = null;
	private static Map<String, String> map = Map.of();
	private static Pattern pattern;

	private Nick() {}

	/** "Name=Nick, Name2=Nick2" -> Map (auch mit ; oder Zeilen getrennt). */
	public static Map<String, String> parse(String others, String me, String myNick) {
		Map<String, String> m = new LinkedHashMap<>();
		if (me != null && !me.isBlank() && myNick != null && !myNick.isBlank()) {
			m.put(me, myNick.trim());
		}
		for (String part : others.split("[,;\\n]")) {
			int eq = part.indexOf('=');
			if (eq > 0) {
				String a = part.substring(0, eq).trim();
				String b = part.substring(eq + 1).trim();
				if (!a.isEmpty() && !b.isEmpty() && !m.containsKey(a)) {
					m.put(a, b);
				}
			}
		}
		return m;
	}

	private static void ensure() {
		Minecraft mc = Minecraft.getInstance();
		String me = mc.getUser() != null ? mc.getUser().getName() : "";
		String key = me + "|" + Settings.NK_SELF.getText() + "|" + Settings.NK_OTHERS.getText();
		if (key.equals(builtFrom)) {
			return;
		}
		builtFrom = key;
		map = parse(Settings.NK_OTHERS.getText(), me, Settings.NK_SELF.getText());
		pattern = compile(map);
	}

	static Pattern compile(Map<String, String> m) {
		if (m.isEmpty()) {
			return null;
		}
		StringBuilder sb = new StringBuilder("(?<![A-Za-z0-9_])(");
		boolean first = true;
		for (String k : m.keySet()) {
			if (!first) {
				sb.append('|');
			}
			sb.append(Pattern.quote(k));
			first = false;
		}
		return Pattern.compile(sb.append(")(?![A-Za-z0-9_])").toString());
	}

	/** Nick -> echter Name (z. B. fuer /msg); unbekannt = unveraendert. */
	public static String realName(String name) {
		if (name == null || !Settings.NICK.enabled) {
			return name;
		}
		ensure();
		for (Map.Entry<String, String> e : map.entrySet()) {
			if (e.getValue().equals(name)) {
				return e.getKey();
			}
		}
		return name;
	}

	public static Component apply(Component c) {
		if (!Settings.NICK.enabled || c == null) {
			return c;
		}
		ensure();
		return replace(c, map, pattern);
	}

	/** Baut die Nachricht Stueck fuer Stueck neu (Stil jedes Stuecks bleibt). */
	static Component replace(Component c, Map<String, String> m, Pattern p) {
		if (p == null || !p.matcher(c.getString()).find()) {
			return c;
		}
		MutableComponent out = Component.empty();
		c.visit((Style style, String text) -> {
			Matcher mt = p.matcher(text);
			StringBuilder sb = new StringBuilder();
			while (mt.find()) {
				mt.appendReplacement(sb, Matcher.quoteReplacement(m.get(mt.group(1))));
			}
			mt.appendTail(sb);
			out.append(Component.literal(sb.toString()).withStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}
}
