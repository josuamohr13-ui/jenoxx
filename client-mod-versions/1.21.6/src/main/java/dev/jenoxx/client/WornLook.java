package dev.jenoxx.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Texture Studio: welche Bilder gehoeren ausser dem Symbol noch zu einem Item (Ruestung am Koerper, Elytra, Schild,
 * Dreizack in der Hand, gespannter Bogen ...), und wie bekommen sie dieselben Farben wie das umgemalte Symbol?
 */
final class WornLook {
	/**
	 * Ein Bild eines Items. area = Bereich {x0, y0, x1, y1} in einem 64 breiten Bild, der zu diesem Item gehoert
	 * (Helm, Brustplatte und Schuhe teilen sich eins); from = Symbol, dessen Farben es uebernimmt (null = keins).
	 */
	record Part(String tex, String label, int[] area, String from) {
		boolean covers(int x, int y, int w) {
			if (area == null) {
				return true;
			}
			int k = Math.max(1, w / 64);
			return x >= area[0] * k && x < area[2] * k && y >= area[1] * k && y < area[3] * k;
		}
	}

	private static final int[] HEAD = {0, 0, 64, 16}, CHEST = {16, 16, 64, 32}, FEET = {0, 16, 16, 32};
	private static final Map<String, List<Part>> PARTS = new HashMap<>();

	private WornLook() {}

	/** Nach dem Neuladen der Texture Packs koennen es andere Bilder sein. */
	static void forget() {
		PARTS.clear();
	}

	static List<Part> of(String itemId) {
		return PARTS.computeIfAbsent(itemId, WornLook::find);
	}

	private static List<Part> find(String itemId) {
		int c = itemId.indexOf(':');
		String ns = itemId.substring(0, c), item = itemId.substring(c + 1);
		List<String> icons = new ArrayList<>(TexturePack.texturesOf(itemId));
		List<Part> worn = new ArrayList<>();
		String icon = icons.isEmpty() || !icons.get(0).contains(":item/") ? null : icons.get(0);
		String icon2 = icons.stream().filter(t -> t.endsWith("_overlay")).findFirst().orElse(icon);
		String piece = item.substring(item.lastIndexOf('_') + 1);
		switch (piece) {
			case "helmet", "chestplate", "leggings", "boots" -> {
				String mat = item.substring(0, item.length() - piece.length() - 1);
				String m = mat.equals("golden") ? "gold" : mat.equals("turtle") ? "turtle_scute" : mat;
				boolean legs = piece.equals("leggings");
				int[] area = switch (piece) {
					case "helmet" -> HEAD;
					case "chestplate" -> CHEST;
					case "boots" -> FEET;
					default -> null;
				};
				String neu = ns + ":entity/equipment/" + (legs ? "humanoid_leggings/" : "humanoid/") + m;
				String old = ns + ":models/armor/" + (mat.equals("golden") ? "gold" : mat) + "_layer_" + (legs ? 2 : 1);
				add(worn, "On your body", area, icon, neu, old);
				add(worn, "Body overlay", area, icon2, neu + "_overlay", old + "_overlay");
			}
			case "elytra" -> add(worn, "On your back", null, icon, ns + ":entity/equipment/wings/elytra", ns + ":entity/elytra");
			case "shield" -> {
				add(worn, "Shield", null, icon, ns + ":entity/shield_base_nopattern", ns + ":entity/shield/shield_base_nopattern");
				String first = worn.isEmpty() ? null : worn.get(0).tex;
				add(worn, "With a banner", null, first, ns + ":entity/shield_base", ns + ":entity/shield/shield_base");
			}
			case "trident" -> add(worn, "In your hand", null, icon, ns + ":entity/trident", ns + ":entity/trident/trident");
			case "arrow" -> {
				String kind = item.equals("arrow") ? "" : item.substring(0, item.length() - 6);
				add(worn, "In the air", null, icon, ns + ":entity/projectiles/" + item, ns + ":entity/projectiles/arrow_" + kind);
			}
			case "armor" -> {
				if (item.equals("wolf_armor")) {
					add(worn, "On the wolf", null, icon, ns + ":entity/equipment/wolf_body/armadillo_scute", ns + ":entity/wolf/wolf_armor");
				} else if (item.endsWith("_horse_armor")) {
					String m = item.substring(0, item.length() - 12);
					m = m.equals("golden") ? "gold" : m;
					add(worn, "On the horse", null, icon, ns + ":entity/equipment/horse_body/" + m, ns + ":entity/horse/armor/horse_armor_" + m);
				}
			}
			case "bed" -> add(worn, "Bed", null, null, ns + ":entity/bed/" + cut(item, 4));
			case "box" -> {
				String col = item.equals("shulker_box") ? "" : "_" + cut(item, 12);
				add(worn, "Shulker box", null, null, ns + ":entity/shulker/shulker" + col);
			}
			case "chest" -> {
				String kind = item.equals("chest") ? "normal" : cut(item, 6).replace("waxed_", "");
				add(worn, "Chest", null, null, ns + ":entity/chest/" + kind);
				String first = worn.isEmpty() ? null : worn.get(0).tex;
				add(worn, "Left half", null, first, ns + ":entity/chest/" + kind + "_left");
				add(worn, "Right half", null, first, ns + ":entity/chest/" + kind + "_right");
			}
			case "sign" -> {
				boolean hang = item.endsWith("_hanging_sign");
				add(worn, "Placed", null, icon, ns + ":entity/signs/" + (hang ? "hanging/" + cut(item, 13) : cut(item, 5)));
			}
			case "boat", "raft" -> {
				boolean chest = item.contains("_chest_");
				add(worn, "On the water", null, icon, ns + ":entity/" + (chest ? "chest_boat/" : "boat/") + cut(item, chest ? 11 : 5));
			}
			default -> { }
		}
		// Kisten, Schilde und Co. haben kein eigenes Symbol, nur ein Bild fuer die Bruchstuecke
		if (!worn.isEmpty() && icon == null) {
			icons.clear();
		}
		List<Part> out = new ArrayList<>();
		String base = icon == null ? "" : icon.substring(icon.indexOf('/') + 1);
		for (String t : icons) {
			String name = t.substring(t.lastIndexOf('/') + 1);
			boolean first = out.isEmpty(), pose = !first && name.startsWith(base) && !base.isEmpty() && !name.endsWith("_overlay");
			String rest = name.startsWith(base) && !base.isEmpty() ? name.substring(base.length()) : name.startsWith(item) ? name.substring(item.length()) : "_" + name;
			String label = first ? t.contains(":item/") ? "Icon" : rest.isEmpty() ? "Block" : nice(rest) : rest.isEmpty() ? "Block" : nice(rest);
			out.add(new Part(t, label, null, pose ? icon : null));
		}
		out.addAll(worn);
		return out;
	}

	private static String cut(String s, int end) {
		return s.length() > end ? s.substring(0, s.length() - end) : s;
	}

	/** "_pulling_0" -> "Pulling 1". */
	private static String nice(String s) {
		s = s.replace('_', ' ').trim();
		if (s.matches(".* \\d")) {
			s = s.substring(0, s.length() - 1) + (s.charAt(s.length() - 1) - '0' + 1);
		}
		return s.isEmpty() ? "Picture" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static void add(List<Part> out, String label, int[] area, String from, String... names) {
		for (String n : names) {
			if (TexturePack.exists(n)) {
				out.add(new Part(n, label, area, from));
				return;
			}
		}
	}

	// ---------- Farben uebernehmen ----------

	private static int lum(int c) {
		return ((c >> 16 & 255) * 77 + (c >> 8 & 255) * 151 + (c & 255) * 28) >> 8;
	}

	/** Das Bild worn mit den Farben, die aus dem Symbol before das Symbol after gemacht haben (nur im Bereich des Items). */
	static int[] recolor(TexturePack.Tex before, TexturePack.Tex after, TexturePack.Tex worn, Part part) {
		int[] out = worn.argb().clone();
		// alte Farbe -> {Anzahl, Summe r, g, b der neuen}
		Map<Integer, int[]> map = new HashMap<>();
		for (int y = 0; y < before.h(); y++) {
			for (int x = 0; x < before.w(); x++) {
				int o = before.argb()[y * before.w() + x], n = after.argb()[y * after.h() / before.h() * after.w() + x * after.w() / before.w()];
				if (o >>> 24 > 40 && n >>> 24 > 40) {
					int[] s = map.computeIfAbsent(o & 0xFFFFFF, k -> new int[4]);
					s[0]++;
					s[1] += n >> 16 & 255;
					s[2] += n >> 8 & 255;
					s[3] += n & 255;
				}
			}
		}
		int[][] pairs = new int[map.size()][];
		int i = 0;
		for (var e : map.entrySet()) {
			int[] s = e.getValue();
			pairs[i++] = new int[] {e.getKey() >> 16 & 255, e.getKey() >> 8 & 255, e.getKey() & 255, s[1] / s[0], s[2] / s[0], s[3] / s[0], s[0]};
		}
		int[] fresh = null; // ganz neu gemaltes Symbol: Farben nach Helligkeit
		if (pairs.length == 0) {
			fresh = Arrays.stream(after.argb()).filter(c -> c >>> 24 > 40).boxed().sorted((a, b) -> lum(a) - lum(b)).mapToInt(c -> c).toArray();
			if (fresh.length == 0) {
				return out;
			}
		}
		Map<Integer, Integer> done = new HashMap<>();
		for (int k = 0; k < out.length; k++) {
			int c = out[k];
			if (c >>> 24 < 10 || !part.covers(k % worn.w(), k / worn.w(), worn.w())) {
				continue;
			}
			Integer to = done.get(c & 0xFFFFFF);
			if (to == null) {
				to = fresh != null ? fresh[Math.min(fresh.length - 1, lum(c) * fresh.length / 256)] & 0xFFFFFF : shift(c, pairs);
				done.put(c & 0xFFFFFF, to);
			}
			out[k] = c & 0xFF000000 | to;
		}
		return out;
	}

	private static int shift(int c, int[][] pairs) {
		int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
		double sum = 0;
		double[] old = new double[3], now = new double[3];
		for (int[] p : pairs) {
			double d = (p[0] - r) * (p[0] - r) + (p[1] - g) * (p[1] - g) + (p[2] - b) * (p[2] - b) + 12;
			double w = Math.sqrt(p[6]) / (d * d);
			sum += w;
			for (int k = 0; k < 3; k++) {
				old[k] += p[k] * w;
				now[k] += p[k + 3] * w;
			}
		}
		double lo = 0, big = 0;
		for (int k = 0; k < 3; k++) {
			old[k] /= sum;
			now[k] /= sum;
			lo += old[k] * new double[] {0.3, 0.59, 0.11}[k];
			big = Math.max(big, Math.abs(now[k] - old[k]));
		}
		// kleine Aenderung: verschieben; andere Farbe: neue Farbe mit der Helligkeit dieser Stelle
		double much = Math.min(1, big / 50), ratio = Math.max(0.45, Math.min(1.7, (lum(c) + 10) / (lo + 10)));
		int[] in = {r, g, b};
		int out = 0;
		for (int k = 0; k < 3; k++) {
			double v = (in[k] + now[k] - old[k]) * (1 - much) + now[k] * ratio * much;
			out = out << 8 | (int) Math.max(0, Math.min(255, Math.round(v)));
		}
		return out;
	}

	/** Gleich im Bereich des Items? */
	static boolean same(int[] a, int[] b, Part part, int w) {
		if (a.length != b.length) {
			return false;
		}
		for (int i = 0; i < a.length; i++) {
			if (a[i] != b[i] && part.covers(i % w, i / w, w)) {
				return false;
			}
		}
		return true;
	}

	/** Nur den Bereich des Items uebernehmen. */
	static int[] merge(int[] into, int[] region, Part part, int w) {
		int[] out = into.clone();
		for (int i = 0; i < out.length; i++) {
			if (part.covers(i % w, i / w, w)) {
				out[i] = region[i];
			}
		}
		return out;
	}

	/**
	 * Frueher umgemalte Symbole: die Ruestung am Koerper und Co. bekommen einmal dieselben Farben.
	 * @return true = es hat sich etwas geaendert (Texturen neu laden)
	 */
	static boolean upgrade() {
		Path mark = TexturePack.dir().resolve("worn.v1");
		if (Files.exists(mark) || !Files.isDirectory(TexturePack.dir())) {
			return false;
		}
		boolean changed = false;
		try {
			for (String id : TexturePack.edited()) {
				int at = id.indexOf(":item/");
				if (at < 0) {
					continue;
				}
				for (Part p : of(id.substring(0, at) + ":" + id.substring(at + 6))) {
					if (!id.equals(p.from)) {
						continue;
					}
					TexturePack.Tex now = TexturePack.current(p.tex), was = TexturePack.original(p.tex), a = TexturePack.original(id), b = TexturePack.current(id);
					if (now != null && was != null && a != null && b != null && now.w() == was.w() && same(now.argb(), was.argb(), p, was.w())) {
						TexturePack.save(new TexturePack.Tex(p.tex, now.w(), now.h(), merge(now.argb(), recolor(a, b, was, p), p, was.w())));
						changed = true;
					}
				}
			}
			Files.writeString(mark, "ok");
		} catch (Exception e) {
			JenoXxClient.LOGGER.warn("Texture Studio: getragene Texturen nicht angepasst", e);
		}
		return changed;
	}
}
