package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Skins fuer die Galerie im Skins-Reiter: beliebte Spieler, eigene Favoriten und zuletzt benutzte Skins (mit Vorschau). */
final class SkinGallery {
	static final List<String> POPULAR = List.of("Notch", "jeb_", "Dinnerbone", "Technoblade", "Dream", "GeorgeNotFound",
			"Sapnap", "Grian", "MumboJumbo", "Ph1LzA", "TommyInnit", "Tubbo_", "Skeppy", "BadBoyHalo", "CaptainSparklez",
			"Illumina", "Purpled", "Fruitberries", "Quackity", "Ranboo", "Fundy", "Wilbursoot", "Antfrost", "xNestorio",
			"Stimpy", "Rewinside", "Paluten", "GommeHD", "BastiGHG", "Zombey", "Maudado", "LetsHugo");

	private static final Map<String, SkinTools.Skin> CACHE = new ConcurrentHashMap<>();
	private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();
	private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
	private static int running;

	private SkinGallery() {}

	/** Skin aus dem Speicher; startet sonst das Laden (hoechstens 4 gleichzeitig). */
	static SkinTools.Skin get(String name) {
		String k = name.toLowerCase(Locale.ROOT);
		SkinTools.Skin s = CACHE.get(k);
		if (s != null || FAILED.contains(k) || LOADING.contains(k) || running >= 4) {
			return s;
		}
		LOADING.add(k);
		running++;
		SkinTools.lookup(name).whenComplete((skin, err) -> net.minecraft.client.Minecraft.getInstance().execute(() -> {
			running--;
			LOADING.remove(k);
			if (skin != null) {
				CACHE.put(k, skin);
			} else {
				FAILED.add(k);
			}
		}));
		return null;
	}

	static boolean failed(String name) {
		return FAILED.contains(name.toLowerCase(Locale.ROOT));
	}

	static void put(SkinTools.Skin s) {
		CACHE.put(s.owner().toLowerCase(Locale.ROOT), s);
	}

	private static List<String> list(Setting st) {
		List<String> out = new ArrayList<>();
		for (String n : st.getText().split(",")) {
			if (n.matches("[A-Za-z0-9_]{1,16}")) {
				out.add(n);
			}
		}
		return out;
	}

	static List<String> favourites() {
		return list(Settings.CO_SKIN_FAVS);
	}

	static List<String> recent() {
		return list(Settings.CO_SKIN_RECENT);
	}

	static boolean isFavourite(String name) {
		return favourites().stream().anyMatch(n -> n.equalsIgnoreCase(name));
	}

	static void toggleFavourite(String name) {
		List<String> f = favourites();
		if (!f.removeIf(n -> n.equalsIgnoreCase(name))) {
			f.add(0, name);
		}
		Settings.CO_SKIN_FAVS.setText(String.join(",", f.subList(0, Math.min(60, f.size()))));
		Settings.save();
	}

	static void addRecent(String name) {
		List<String> r = recent();
		r.removeIf(n -> n.equalsIgnoreCase(name));
		r.add(0, name);
		Settings.CO_SKIN_RECENT.setText(String.join(",", r.subList(0, Math.min(24, r.size()))));
		Settings.save();
	}
}
