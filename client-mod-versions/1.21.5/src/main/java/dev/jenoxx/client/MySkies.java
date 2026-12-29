package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Selbst gemachte Himmel fuer Custom Sky: ein fertiger Himmel ({@link SkyScenes}) mit eigenen Farben und eigenem Namen.
 * Sie stehen in der Auswahl hinter den fertigen Himmeln und gelten fuer alle Profile.
 */
public final class MySkies {
	/** id = feste Kennung, base = Nummer des fertigen Himmels, auf dem er beruht. */
	public record Sky(int id, String name, int base, SkyScenes.Edit edit) {}

	static final int MAX = 30, NAME = 24, BUILT_IN = SkyScenes.ALL.length;

	private static List<Sky> own = List.of();
	/** Grundfarben zu jeder Nummer der Auswahl. */
	private static SkyScenes.Scene[] scenes = SkyScenes.ALL;

	private MySkies() {}

	/** Liste aus den Einstellungen lesen und die Auswahl erweitern. */
	static void refresh() {
		List<Sky> list = new ArrayList<>();
		for (String line : Settings.MY_SKIES.getText().split("\\|")) {
			Sky s = read(line);
			if (s != null && list.size() < MAX && list.stream().noneMatch(o -> o.id() == s.id())) {
				list.add(s);
			}
		}
		own = List.copyOf(list);
		String[] names = java.util.Arrays.copyOf(SkyScenes.names(), BUILT_IN + own.size());
		SkyScenes.Scene[] all = java.util.Arrays.copyOf(SkyScenes.ALL, names.length);
		for (int i = 0; i < own.size(); i++) {
			Sky s = own.get(i);
			names[BUILT_IN + i] = s.name();
			all[BUILT_IN + i] = SkyScenes.scene(s.name(), s.base(), s.edit());
		}
		scenes = all;
		Settings.SKY_SCENE.setChoices(names);
	}

	private static Sky read(String line) {
		String[] p = line.split(";");
		if (p.length != 13) {
			return null;
		}
		try {
			int[] v = new int[p.length];
			for (int i = 0; i < p.length; i++) {
				v[i] = i == 1 ? 0 : Integer.parseInt(p[i].trim());
			}
			if (v[2] < 1 || v[2] >= BUILT_IN || p[1].isBlank()) {
				return null;
			}
			return new Sky(v[0], clean(p[1]), v[2], new SkyScenes.Edit(v[3] & 0xFFFFFF, in(v[4], 0, 100), in(v[5], -180, 180), in(v[6], 0, 200),
					in(v[7], 0, 250), in(v[8], 40, 220), in(v[9], 0, 300), color(v[10]), color(v[11]), color(v[12])));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static int in(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	private static int color(int v) {
		return v < 0 ? -1 : v & 0xFFFFFF;
	}

	static String clean(String name) {
		String n = name.replaceAll("[|;\\p{Cntrl}\u00A7]", "").trim();
		return n.length() > NAME ? n.substring(0, NAME).trim() : n;
	}

	private static void write(List<Sky> list) {
		StringBuilder sb = new StringBuilder();
		for (Sky s : list) {
			SkyScenes.Edit e = s.edit();
			sb.append(sb.isEmpty() ? "" : "|").append(s.id()).append(';').append(s.name());
			for (int v : new int[] {s.base(), e.color(), e.strength(), e.hue(), e.sat(), e.bright(), e.contrast(), e.stars(), e.top(), e.horizon(), e.cloud()}) {
				sb.append(';').append(v);
			}
		}
		Settings.MY_SKIES.setText(sb.toString());
	}

	/** Himmel zur Nummer der Auswahl (auch die fertigen); null = nur Farben. */
	static Sky at(int index) {
		if (index >= BUILT_IN && index - BUILT_IN < own.size()) {
			return own.get(index - BUILT_IN);
		}
		return index > 0 && index < BUILT_IN ? new Sky(0, SkyScenes.ALL[index].name(), index, SkyScenes.Edit.NONE) : null;
	}

	static SkyScenes.Scene scene(int index) {
		return index > 0 && index < scenes.length ? scenes[index] : null;
	}

	static boolean isOwn(int index) {
		return index >= BUILT_IN && index - BUILT_IN < own.size();
	}

	/** Eindeutige Nummer fuer das fertige Bild: aendert sich mit jeder Bearbeitung. */
	static int key(int index) {
		return isOwn(index) ? java.util.Objects.hash(at(index).base(), at(index).edit()) & 0x3FFFFFFF | 0x40000000 : index;
	}

	static boolean full() {
		return own.size() >= MAX;
	}

	/** Speichern und auswaehlen; id 0 = als neuen Himmel anlegen. */
	static void save(int id, String name, int base, SkyScenes.Edit edit) {
		List<Sky> list = new ArrayList<>(own);
		int at = -1, next = 1;
		for (int i = 0; i < list.size(); i++) {
			at = list.get(i).id() == id ? i : at;
			next = Math.max(next, list.get(i).id() + 1);
		}
		String n = clean(name).isEmpty() ? "My sky" : clean(name);
		if (at >= 0) {
			list.set(at, new Sky(id, n, base, edit));
		} else if (!full()) {
			at = list.size();
			list.add(new Sky(next, n, base, edit));
		} else {
			return;
		}
		write(list);
		Settings.SKY_SCENE.set(BUILT_IN + at);
		Settings.save();
	}

	static void delete(int id) {
		int now = Settings.SKY_SCENE.get();
		Sky chosen = isOwn(now) ? at(now) : null, gone = null;
		List<Sky> list = new ArrayList<>(own);
		for (Sky s : own) {
			gone = s.id() == id ? s : gone;
		}
		if (gone == null) {
			return;
		}
		list.remove(gone);
		write(list);
		if (chosen != null) {
			Settings.SKY_SCENE.set(chosen.id() == id ? gone.base() : BUILT_IN + list.indexOf(chosen));
		}
		Settings.save();
	}

	/** Vor dem Speichern: Kennung des gewaehlten Himmels merken. */
	static void remember() {
		int i = Settings.SKY_SCENE.get();
		Settings.SKY_OWN.setText(isOwn(i) ? String.valueOf(at(i).id()) : "");
	}

	/** Nach dem Laden (auch eines Profils): den gemerkten Himmel wieder waehlen. */
	static void restore() {
		String id = Settings.SKY_OWN.getText();
		if (id.isEmpty()) {
			return;
		}
		for (int i = 0; i < own.size(); i++) {
			if (String.valueOf(own.get(i).id()).equals(id)) {
				Settings.SKY_SCENE.set(BUILT_IN + i);
				return;
			}
		}
		Settings.SKY_SCENE.set(1); // wurde inzwischen geloescht
	}
}
