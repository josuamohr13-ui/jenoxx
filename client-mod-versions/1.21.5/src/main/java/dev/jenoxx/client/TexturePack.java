package dev.jenoxx.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Texture Studio: jedes Item selbst umpixeln. Die Bilder landen in einem eigenen Ressourcenpaket
 * ("JenoXx Textures"), das die Mod ganz oben einschaltet - so geht es in jeder Version gleich und ueberdeckt
 * auch andere Texture Packs.
 */
public final class TexturePack {
	static final String FOLDER = "JenoXx Textures";
	static final String PACK_ID = "file/" + FOLDER;

	/** Ein Bild: Textur-ID ("minecraft:item/diamond"), Groesse und Pixel (ARGB). */
	public record Tex(String id, int w, int h, int[] argb) {
		Tex copy() {
			return new Tex(id, w, h, argb.clone());
		}
	}

	private static Boolean lastEnabled;
	private static String status = "";

	private TexturePack() {}

	public static String status() {
		int n = edited().size();
		return !status.isEmpty() ? status : n == 0 ? "No textures changed yet." : n + (n == 1 ? " texture changed." : " textures changed.");
	}

	static Path dir() {
		return Minecraft.getInstance().getResourcePackDirectory().resolve(FOLDER);
	}

	static Path file(String texId) {
		String[] p = split(texId);
		return dir().resolve("assets").resolve(p[0]).resolve("textures").resolve(p[1] + ".png");
	}

	private static String[] split(String id) {
		int c = id.indexOf(':');
		return c < 0 ? new String[] {"minecraft", id} : new String[] {id.substring(0, c), id.substring(c + 1)};
	}

	private static ResourceLocation loc(String ns, String path) {
		return ResourceLocation.fromNamespaceAndPath(ns, path);
	}

	// ---------- Welche Textur gehoert zu einem Item? ----------

	private static final Pattern MODEL = Pattern.compile("\"model\"\\s*:\\s*\"([^\"]+)\"");

	/**
	 * Texturen eines Items (Ebenen der Reihe nach, z. B. Lederruestung: Grundfarbe + Overlay). Leer, wenn keine
	 * gefunden. itemId = "minecraft:diamond".
	 */
	public static List<String> texturesOf(String itemId) {
		String[] p = split(itemId);
		Set<String> out = new LinkedHashSet<>();
		List<String> models = new ArrayList<>();
		// ab 1.21.4: Item-Definition unter items/<id>.json zeigt auf ein oder mehrere Modelle
		String def = readText(loc(p[0], "items/" + p[1] + ".json"));
		if (def != null) {
			Matcher m = MODEL.matcher(def);
			while (m.find() && models.size() < 6) {
				if (!models.contains(m.group(1))) {
					models.add(m.group(1));
				}
			}
		}
		if (models.isEmpty()) {
			models.add(p[0] + ":item/" + p[1]);
			// bis 1.21.3 stehen gespannter Bogen und Co. als "overrides" im Modell
			String json = readText(loc(p[0], "models/item/" + p[1] + ".json"));
			int at = json == null ? -1 : json.indexOf("\"overrides\"");
			Matcher m = MODEL.matcher(at < 0 ? "" : json.substring(at));
			while (m.find() && models.size() < 6) {
				if (!models.contains(m.group(1))) {
					models.add(m.group(1));
				}
			}
		}
		for (String model : models) {
			out.addAll(modelTextures(model));
			if (out.size() >= 6) {
				break;
			}
		}
		// Notfall: Bild mit dem Namen des Items
		if (out.isEmpty() && exists(p[0] + ":item/" + p[1])) {
			out.add(p[0] + ":item/" + p[1]);
		}
		List<String> list = new ArrayList<>();
		for (String t : out) {
			if (exists(t)) {
				list.add(t);
			}
		}
		return list;
	}

	/** Texturen eines Modells: layer0, layer1 ... sonst die Hauptflaeche des Blocks. Eltern-Modelle werden gelesen. */
	private static List<String> modelTextures(String model) {
		JsonObject textures = new JsonObject();
		String cur = model;
		for (int depth = 0; depth < 8 && cur != null; depth++) {
			String[] p = split(cur);
			if (p[1].startsWith("builtin/")) {
				break;
			}
			String json = readText(loc(p[0], "models/" + p[1] + ".json"));
			if (json == null) {
				break;
			}
			JsonObject o;
			try {
				o = JsonParser.parseString(json).getAsJsonObject();
			} catch (Exception e) {
				break;
			}
			if (o.has("textures") && o.get("textures").isJsonObject()) {
				for (var e : o.getAsJsonObject("textures").entrySet()) {
					if (!textures.has(e.getKey())) {
						textures.add(e.getKey(), e.getValue());
					}
				}
			}
			cur = o.has("parent") ? o.get("parent").getAsString() : null;
		}
		List<String> out = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			String t = resolve(textures, "layer" + i);
			if (t != null) {
				out.add(t);
			}
		}
		if (out.isEmpty()) {
			for (String k : new String[] {"all", "front", "side", "top", "end", "bottom", "texture", "cross", "overlay", "plant", "pane"}) {
				String t = resolve(textures, k);
				if (t != null && !out.contains(t)) {
					out.add(t);
				}
			}
			String t = out.isEmpty() ? resolve(textures, "particle") : null;
			if (t != null) {
				out.add(t);
			}
		}
		if (out.isEmpty()) {
			for (String k : textures.keySet()) {
				String t = resolve(textures, k);
				if (t != null) {
					out.add(t);
					break;
				}
			}
		}
		return out;
	}

	private static String resolve(JsonObject textures, String key) {
		for (int i = 0; i < 8; i++) {
			JsonElement e = textures.get(key);
			if (e == null) {
				return null;
			}
			String v = e.isJsonObject() && e.getAsJsonObject().has("sprite") ? e.getAsJsonObject().get("sprite").getAsString() : e.getAsString();
			if (!v.startsWith("#")) {
				return v.contains(":") ? v : "minecraft:" + v;
			}
			key = v.substring(1);
		}
		return null;
	}

	/** Ist es ein ganzer Block? (Vorschau als Wuerfel) */
	static boolean cube(String itemId) {
		String[] p = split(itemId);
		String cur = p[0] + ":block/" + p[1];
		for (int depth = 0; depth < 8 && cur != null; depth++) {
			String[] q = split(cur);
			if (q[1].startsWith("block/cube") || q[1].startsWith("block/orientable")) {
				return true;
			}
			String json = readText(loc(q[0], "models/" + q[1] + ".json"));
			Matcher m = PARENT.matcher(json == null ? "" : json);
			cur = m.find() ? m.group(1) : null;
		}
		return p[1].equals("grass_block");
	}

	private static final Pattern PARENT = Pattern.compile("\"parent\"\\s*:\\s*\"([^\"]+)\"");

	static boolean exists(String texId) {
		String[] p = split(texId);
		return Minecraft.getInstance().getResourceManager().getResource(loc(p[0], "textures/" + p[1] + ".png")).isPresent();
	}

	private static String readText(ResourceLocation l) {
		Optional<Resource> r = Minecraft.getInstance().getResourceManager().getResource(l);
		if (r.isEmpty()) {
			return null;
		}
		try (InputStream in = r.get().open(); InputStreamReader rd = new InputStreamReader(in, StandardCharsets.UTF_8)) {
			StringBuilder sb = new StringBuilder();
			char[] buf = new char[4096];
			int n;
			while ((n = rd.read(buf)) > 0) {
				sb.append(buf, 0, n);
			}
			return sb.toString();
		} catch (Exception e) {
			return null;
		}
	}

	// ---------- Bilder lesen und schreiben ----------

	/** Das Bild ohne unsere Aenderung (aus dem Spiel oder den anderen Texture Packs). */
	public static Tex original(String texId) {
		String[] p = split(texId);
		List<Resource> stack = Minecraft.getInstance().getResourceManager().getResourceStack(loc(p[0], "textures/" + p[1] + ".png"));
		for (int i = stack.size() - 1; i >= 0; i--) {
			Resource r = stack.get(i);
			if (PACK_ID.equals(r.sourcePackId())) {
				continue;
			}
			try (InputStream in = r.open()) {
				return decode(texId, in.readAllBytes());
			} catch (Exception e) {
				JenoXxClient.LOGGER.warn("Texture Studio: {} nicht lesbar", texId, e);
			}
		}
		return null;
	}

	/** Das Bild, wie es gerade ist (mit unserer Aenderung, falls vorhanden). */
	public static Tex current(String texId) {
		Path f = file(texId);
		if (Files.exists(f)) {
			try {
				return decode(texId, Files.readAllBytes(f));
			} catch (Exception e) {
				JenoXxClient.LOGGER.warn("Texture Studio: {} nicht lesbar", f, e);
			}
		}
		return original(texId);
	}

	private static Tex decode(String id, byte[] data) throws java.io.IOException {
		BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
		if (img == null) {
			throw new java.io.IOException("not an image");
		}
		int w = img.getWidth(), h = img.getHeight();
		return new Tex(id, w, h, img.getRGB(0, 0, w, h, null, 0, w));
	}

	static byte[] png(int w, int h, int[] argb) throws java.io.IOException {
		BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		img.setRGB(0, 0, w, h, argb, 0, w);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	/** Bild speichern. Gleich wie das Original = unsere Aenderung loeschen. */
	public static void save(Tex t) throws java.io.IOException {
		Tex o = original(t.id());
		if (o != null && o.w() == t.w() && o.h() == t.h() && java.util.Arrays.equals(o.argb(), t.argb())) {
			reset(t.id());
			return;
		}
		Path f = file(t.id());
		Files.createDirectories(f.getParent());
		Files.writeString(dir().resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":34,\"supported_formats\":[0,999],\"min_format\":0,\"max_format\":999,"
				+ "\"description\":\"Made by JenoXx Client (Texture Studio)\"}}", StandardCharsets.UTF_8);
		Files.write(f, png(t.w(), t.h(), t.argb()));
		if (!Files.exists(dir().resolve("pack.png")) && t.w() == t.h()) {
			Files.write(dir().resolve("pack.png"), png(t.w(), t.h(), t.argb()));
		}
	}

	public static void reset(String texId) throws java.io.IOException {
		Files.deleteIfExists(file(texId));
	}

	/** Alle geaenderten Texturen ("minecraft:item/diamond"). */
	public static Set<String> edited() {
		Set<String> out = new TreeSet<>();
		Path assets = dir().resolve("assets");
		if (!Files.isDirectory(assets)) {
			return out;
		}
		try (Stream<Path> s = Files.walk(assets, 12)) {
			s.filter(f -> f.toString().toLowerCase(Locale.ROOT).endsWith(".png")).forEach(f -> {
				Path r = assets.relativize(f);
				if (r.getNameCount() < 3 || !r.getName(1).toString().equals("textures")) {
					return;
				}
				String path = r.subpath(2, r.getNameCount()).toString().replace('\\', '/');
				out.add(r.getName(0) + ":" + path.substring(0, path.length() - 4));
			});
		} catch (Exception ignored) {
		}
		return out;
	}

	// ---------- Paket ein-/ausschalten ----------

	/** Jeden Tick: Modul an/aus -> Paket an/aus (nur wenn sich etwas geaendert hat). */
	public static void tick(Minecraft mc) {
		boolean on = Settings.TEXTURES.enabled;
		if (lastEnabled != null && lastEnabled == on) {
			return;
		}
		if (mc.getOverlay() != null) {
			return;
		}
		boolean first = lastEnabled == null;
		lastEnabled = on;
		if (first && on && WornLook.upgrade()) {
			apply();
			return;
		}
		if (first && on == selected(mc)) {
			return;
		}
		if (on && edited().isEmpty()) {
			return;
		}
		setPack(mc, on);
	}

	/** Nach dem Speichern: Paket einschalten (falls noetig) und Texturen neu laden. */
	public static void apply() {
		Minecraft mc = Minecraft.getInstance();
		if (!Settings.TEXTURES.enabled) {
			Settings.TEXTURES.enabled = true;
			Settings.save();
		}
		lastEnabled = true;
		WornLook.forget();
		status = "";
		if (selected(mc)) {
			mc.getResourcePackRepository().reload();
			mc.reloadResourcePacks();
		} else {
			setPack(mc, true);
		}
	}

	static boolean selected(Minecraft mc) {
		return mc.getResourcePackRepository().getSelectedIds().contains(PACK_ID);
	}

	private static void setPack(Minecraft mc, boolean on) {
		var repo = mc.getResourcePackRepository();
		repo.reload();
		List<String> sel = new ArrayList<>(repo.getSelectedIds());
		boolean had = sel.remove(PACK_ID);
		if (on) {
			sel.add(PACK_ID);
		} else if (!had) {
			return;
		}
		repo.setSelected(sel);
		mc.options.updateResourcePacks(repo);
	}
}
