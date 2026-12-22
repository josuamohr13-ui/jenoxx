package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Better F3: Zeilen ausblenden und Bloecke verschieben. Vanilla trennt die F3-Bloecke durch leere Zeilen;
 * ein Block wird ueber den "Schluessel" seiner ersten Zeile erkannt (Text vor dem ':' bzw. erstes Wort).
 * Daten: "Reihenfolge links \u0002 versteckt links \u0002 Reihenfolge rechts \u0002 versteckt rechts", Eintraege mit \u0001 getrennt.
 */
public final class BetterF3 {
	public static final char SEP = '\u0001';
	public static final char PART = '\u0002';

	/** Zuletzt gesehene Vanilla-Zeilen (fuer den Editor). */
	public static volatile List<String> lastGame = List.of();
	public static volatile List<String> lastSystem = List.of();

	private BetterF3() {}

	public static String key(String line) {
		String t = line.trim();
		int c = t.indexOf(':');
		if (c > 0 && c <= 28) {
			return t.substring(0, c).trim();
		}
		int sp = t.indexOf(' ');
		String w = sp > 0 ? t.substring(0, sp) : t;
		return w.length() > 28 ? w.substring(0, 28) : w;
	}

	/** Teilt in Bloecke (getrennt durch leere Zeilen). */
	public static List<List<String>> blocks(List<String> lines) {
		List<List<String>> out = new ArrayList<>();
		List<String> cur = new ArrayList<>();
		for (String l : lines) {
			if (l == null || l.isEmpty()) {
				if (!cur.isEmpty()) {
					out.add(cur);
					cur = new ArrayList<>();
				}
			} else {
				cur.add(l);
			}
		}
		if (!cur.isEmpty()) {
			out.add(cur);
		}
		return out;
	}

	public static String[] parts() {
		String[] p = Settings.BF_DATA.getText().split(String.valueOf(PART), -1);
		String[] out = new String[]{"", "", "", ""};
		for (int i = 0; i < Math.min(4, p.length); i++) {
			out[i] = p[i];
		}
		return out;
	}

	public static List<String> list(String part) {
		List<String> out = new ArrayList<>();
		for (String s : part.split(String.valueOf(SEP))) {
			if (!s.isEmpty()) {
				out.add(s);
			}
		}
		return out;
	}

	public static void save(List<String> orderL, Set<String> hiddenL, List<String> orderR, Set<String> hiddenR) {
		Settings.BF_DATA.setText(String.join(String.valueOf(SEP), orderL) + PART + String.join(String.valueOf(SEP), hiddenL)
				+ PART + String.join(String.valueOf(SEP), orderR) + PART + String.join(String.valueOf(SEP), hiddenR));
		Settings.save();
	}

	/** Wendet Reihenfolge der Bloecke und versteckte Zeilen an. */
	public static List<String> apply(List<String> lines, List<String> order, Set<String> hidden, boolean keepBlank) {
		List<List<String>> blocks = blocks(lines);
		Map<List<String>, Integer> pos = new LinkedHashMap<>();
		for (int i = 0; i < blocks.size(); i++) {
			List<String> b = blocks.get(i);
			int idx = order.indexOf(key(b.get(0)));
			pos.put(b, idx >= 0 ? idx : 1000 + i);
		}
		List<List<String>> sorted = new ArrayList<>(blocks);
		sorted.sort((a, b) -> Integer.compare(pos.get(a), pos.get(b)));
		List<String> out = new ArrayList<>();
		for (List<String> b : sorted) {
			List<String> kept = new ArrayList<>();
			for (String l : b) {
				if (!hidden.contains(key(l))) {
					kept.add(l);
				}
			}
			if (kept.isEmpty()) {
				continue;
			}
			if (!out.isEmpty() && keepBlank) {
				out.add("");
			}
			out.addAll(kept);
		}
		return out;
	}

	/** Mixin: Rueckgabe von getGameInformation / getSystemInformation. */
	public static List<String> filter(List<String> lines, boolean left) {
		Hooks.f3 = true;
		Hooks.f3At = System.currentTimeMillis();
		if (left) {
			lastGame = List.copyOf(lines);
		} else {
			lastSystem = List.copyOf(lines);
		}
		if (!Settings.BETTER_F3.enabled) {
			return lines;
		}
		String[] p = parts();
		List<String> order = list(left ? p[0] : p[2]);
		Set<String> hidden = new LinkedHashSet<>(list(left ? p[1] : p[3]));
		return apply(lines, order, hidden, Settings.BF_BLANK.bool());
	}
}
