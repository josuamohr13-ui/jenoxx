package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Waypoints: Speicherung pro Welt/Server, Anzeige in der Welt, Teilen per Chat.
 * Geteilt wird als normale Chat-Nachricht mit einem Code am Ende; Spieler mit dem Client sehen daraus
 * die Nachricht "Name" shared Waypoint "Name" click to Add (Add = gruen, per Klick hinzufuegen).
 */
public final class Waypoints {
	public static final class Waypoint {
		public String name;
		public int x;
		public int y;
		public int z;
		public int dim;
		public int color;
		public boolean visible = true;
		/** Kuerzel (0-3 Zeichen); leer = automatisch aus dem Namen. */
		public String abbr = "";

		public Waypoint(String name, int x, int y, int z, int dim, int color) {
			this.name = name;
			this.x = x;
			this.y = y;
			this.z = z;
			this.dim = dim;
			this.color = color;
		}
	}

	/** Kuerzel eines Waypoints: das eigene oder automatisch (Anfangsbuchstaben bzw. die ersten zwei Buchstaben). */
	public static String abbrOf(Waypoint w) {
		if (w.abbr != null && !w.abbr.isEmpty()) {
			return w.abbr;
		}
		String[] words = w.name.trim().split("[^A-Za-z0-9]+");
		StringBuilder sb = new StringBuilder();
		int n = 0;
		for (String word : words) {
			if (!word.isEmpty() && n < 3) {
				sb.append(Character.toUpperCase(word.charAt(0)));
				n++;
			}
		}
		if (n == 1) {
			String only = words[0].isEmpty() ? words[words.length - 1] : words[0];
			if (only.length() >= 2) {
				return ("" + Character.toUpperCase(only.charAt(0)) + Character.toLowerCase(only.charAt(1)));
			}
		}
		return sb.length() == 0 ? "?" : sb.toString();
	}

	/** Bereinigt eine Eingabe zu 0-3 Zeichen (Buchstaben/Ziffern). */
	public static String cleanAbbr(String s) {
		if (s == null) {
			return "";
		}
		String t = s.trim().replaceAll("[^A-Za-z0-9]", "");
		return t.length() > 3 ? t.substring(0, 3) : t;
	}

	public static final String[] DIM_NAMES = {"Overworld", "Nether", "End"};
	private static final String[] DIM_IDS = {"ov", "ne", "en"};
	public static final int[] COLORS = {0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5599FF, 0xFF55FF, 0xFFFFFF};
	public static final String[] COLOR_NAMES = {"Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Pink", "White"};
	public static final int MAX_NAME = 24;
	private static final int LIMIT = 30_000_000;

	private static final String COMMAND = "jxwadd";
	private static final String BODY =
			"v[12]:(ov|ne|en):(-?\\d{1,9}):(-?\\d{1,9}):(-?\\d{1,9}):(\\d{1,2}):([A-Za-z0-9_-]{0,64})(?::([A-Za-z0-9_-]{0,16}))?";
	private static final Pattern TOKEN = Pattern.compile("\\{(jxwp:" + BODY + ")\\}");
	private static final Pattern PAYLOAD = Pattern.compile("^jxwp:" + BODY + "$");

	private static final List<Waypoint> LIST = new ArrayList<>();
	private static String loadedKey = "";
	private static Object checkedLevel;
	private static long checkedAt;
	private static boolean wasDead = false;

	private Waypoints() {}

	// ================= Welt / Speicher =================

	public static int currentDim(Minecraft mc) {
		if (mc.level == null) {
			return 0;
		}
		if (Level.NETHER.equals(mc.level.dimension())) {
			return 1;
		}
		if (Level.END.equals(mc.level.dimension())) {
			return 2;
		}
		return 0;
	}

	private static String sanitize(String s) {
		String t = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
		return t.length() > 60 ? t.substring(0, 60) : t;
	}

	private static String worldKey(Minecraft mc) {
		ServerData sd = mc.getCurrentServer();
		if (sd != null && sd.ip != null) {
			return "srv_" + sanitize(sd.ip);
		}
		IntegratedServer is = mc.getSingleplayerServer();
		if (is != null) {
			return "sp_" + sanitize(folder(is));
		}
		return "unknown";
	}

	/** Ordner der Welt: zwei Welten koennen gleich heissen, ihr Ordner ist immer verschieden. */
	private static String folder(IntegratedServer is) {
		Path p = is.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
		return p == null ? is.getWorldData().getLevelName() : p.toString();
	}

	private static Path file(String key) {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxx-waypoints").resolve(key + ".txt");
	}

	/** Laedt die Waypoints der aktuellen Welt (falls noch nicht geschehen / Welt gewechselt). */
	public static void ensureLoaded() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		long now = System.currentTimeMillis();
		if (mc.level == checkedLevel && now - checkedAt < 500 && now >= checkedAt) {
			return;
		}
		checkedLevel = mc.level;
		checkedAt = now;
		String key = worldKey(mc);
		if (key.equals(loadedKey)) {
			return;
		}
		loadedKey = key;
		LIST.clear();
		Path f = file(key);
		if (!Files.exists(f) && mc.getSingleplayerServer() != null && mc.getCurrentServer() == null) {
			// bis beta.89 hiess die Datei nach dem Weltnamen
			f = file("sp_" + sanitize(mc.getSingleplayerServer().getWorldData().getLevelName()));
		}
		if (!Files.exists(f)) {
			return;
		}
		try {
			for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
				String[] p = line.split("\\|", -1);
				if (p.length < 8 || !(p[0].equals("1") || p[0].equals("2"))) {
					continue;
				}
				try {
					Waypoint w = new Waypoint(decodeName(p[7]), Integer.parseInt(p[4]), Integer.parseInt(p[5]),
							Integer.parseInt(p[6]), clamp(Integer.parseInt(p[1]), 0, 2),
							clamp(Integer.parseInt(p[2]), 0, COLORS.length - 1));
					w.visible = p[3].equals("1");
					if (p[0].equals("2") && p.length > 8) {
						w.abbr = cleanAbbr(decodeRaw(p[8]));
					}
					LIST.add(w);
				} catch (NumberFormatException ignored) {
					// kaputte Zeile ueberspringen
				}
			}
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Waypoints konnten nicht geladen werden", e);
		}
	}

	public static void save() {
		if (loadedKey.isEmpty()) {
			return;
		}
		try {
			Path f = file(loadedKey);
			List<String> lines = new ArrayList<>();
			for (Waypoint w : LIST) {
				lines.add("2|" + w.dim + "|" + w.color + "|" + (w.visible ? 1 : 0) + "|" + w.x + "|" + w.y + "|" + w.z
						+ "|" + encodeName(w.name) + "|" + encodeName(w.abbr == null ? "" : w.abbr));
			}
			SafeFile.write(f, lines.isEmpty() ? "" : String.join("\n", lines) + "\n");
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Waypoints konnten nicht gespeichert werden", e);
		}
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	public static List<Waypoint> inDim(int dim) {
		ensureLoaded();
		List<Waypoint> out = new ArrayList<>();
		for (Waypoint w : LIST) {
			if (w.dim == dim) {
				out.add(w);
			}
		}
		return out;
	}

	public static Waypoint add(String name, int x, int y, int z, int dim, int color) {
		return add(name, "", x, y, z, dim, color);
	}

	public static Waypoint add(String name, String abbr, int x, int y, int z, int dim, int color) {
		ensureLoaded();
		String n = name == null ? "" : name.trim();
		if (n.isEmpty()) {
			n = "Waypoint";
		}
		if (n.length() > MAX_NAME) {
			n = n.substring(0, MAX_NAME);
		}
		Waypoint w = new Waypoint(n, clamp(x, -LIMIT, LIMIT), clamp(y, -2048, 4096), clamp(z, -LIMIT, LIMIT),
				clamp(dim, 0, 2), clamp(color, 0, COLORS.length - 1));
		w.abbr = cleanAbbr(abbr);
		LIST.add(w);
		save();
		return w;
	}

	public static void remove(Waypoint w) {
		LIST.remove(w);
		save();
	}

	public static boolean exists(String name, int x, int y, int z, int dim) {
		ensureLoaded();
		for (Waypoint w : LIST) {
			if (w.dim == dim && w.x == x && w.y == y && w.z == z && w.name.equals(name)) {
				return true;
			}
		}
		return false;
	}

	/** Hotkey / Knopf: oeffnet dasselbe Menue wie im Mod-Menue zum Anlegen eines Waypoints (an deiner Position). */
	public static void addHere() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		ensureLoaded();
		mc.gui.setScreen(new WaypointEditScreen(mc.gui.screen(), null, currentDim(mc)));
	}

	/** Pro Tick: legt bei Bedarf einen Todes-Waypoint an. */
	public static void tick(Minecraft mc) {
		if (mc.player == null) {
			wasDead = false;
			return;
		}
		boolean dead = mc.player.isDeadOrDying();
		if (dead && !wasDead && Settings.WP_DEATH.bool()) {
			ensureLoaded();
			int dim = currentDim(mc);
			LIST.removeIf(w -> w.dim == dim && w.name.equals("Death"));
			add("Death", (int) Math.floor(mc.player.getX()), (int) Math.floor(mc.player.getY()),
					(int) Math.floor(mc.player.getZ()), dim, 0);
			info(mc, "Death waypoint created.");
		}
		wasDead = dead;
	}

	// ================= Teilen =================

	private static String encodeName(String s) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
	}

	private static String decodeRaw(String s) {
		try {
			return new String(Base64.getUrlDecoder().decode(s), StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			return "";
		}
	}

	private static String decodeName(String s) {
		try {
			String n = new String(Base64.getUrlDecoder().decode(s), StandardCharsets.UTF_8).trim();
			if (n.isEmpty()) {
				return "Waypoint";
			}
			return n.length() > MAX_NAME ? n.substring(0, MAX_NAME) : n;
		} catch (IllegalArgumentException e) {
			return "Waypoint";
		}
	}

	private static String payload(Waypoint w) {
		String base = "jxwp:v2:" + DIM_IDS[w.dim] + ":" + w.x + ":" + w.y + ":" + w.z + ":" + w.color + ":" + encodeName(w.name);
		return w.abbr == null || w.abbr.isEmpty() ? base : base + ":" + encodeName(w.abbr);
	}

	/** Schickt den Waypoint als Chat-Nachricht ab. Spieler mit dem Client sehen den klickbaren Link. */
	public static void share(Waypoint w) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null || mc.player == null) {
			return;
		}
		String text = "Waypoint \"" + w.name + "\" " + w.x + " " + w.y + " " + w.z + " (" + DIM_NAMES[w.dim] + ") {"
				+ payload(w) + "}";
		mc.getConnection().sendChat(text);
	}

	/** Erkennt geteilte Waypoints in eingehenden Nachrichten und zeigt statt dessen den Link. true = Nachricht ersetzt. */
	public static boolean intercept(Component message, String senderName) {
		Minecraft mc = Minecraft.getInstance();
		String plain = message.getString();
		if (!plain.contains("{jxwp:")) {
			return false;
		}
		Matcher m = TOKEN.matcher(plain);
		if (!m.find()) {
			return false;
		}
		String sender = senderName != null && !senderName.isEmpty() ? senderName : guessSender(plain.substring(0, m.start()));
		String name = decodeName(m.group(7));
		int color = clamp(Integer.parseInt(m.group(6)), 0, COLORS.length - 1);
		int dim = dimFromId(m.group(2));
		String where = m.group(3) + ", " + m.group(4) + ", " + m.group(5) + " (" + DIM_NAMES[dim] + ")";

		Style addStyle = Style.EMPTY.withColor(ChatFormatting.GREEN).withBold(true).withUnderlined(true)
				.withClickEvent(new ClickEvent.RunCommand("/" + COMMAND + " " + m.group(1)))
				.withHoverEvent(new HoverEvent.ShowText(
						Component.literal("Add \"" + name + "\" at " + where)));
		MutableComponent out = Component.literal("\"" + sender + "\"").withStyle(ChatFormatting.AQUA)
				.append(Component.literal(" shared Waypoint ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal("\"" + name + "\"").withStyle(Style.EMPTY.withColor(COLORS[color])))
				.append(Component.literal(" click to ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal("Add").withStyle(addStyle));
		mc.gui.hud.getChat().addClientSystemMessage(out);
		return true;
	}

	private static int dimFromId(String id) {
		for (int i = 0; i < DIM_IDS.length; i++) {
			if (DIM_IDS[i].equals(id)) {
				return i;
			}
		}
		return 0;
	}

	/** Versucht, den Absender aus dem Text vor dem Code zu erraten (fuer Server ohne signierten Chat). */
	private static String guessSender(String prefix) {
		Matcher angle = Pattern.compile("<([^>]{1,40})>").matcher(prefix);
		String last = null;
		while (angle.find()) {
			last = angle.group(1);
		}
		if (last != null) {
			String[] parts = last.trim().split("\\s+");
			return parts[parts.length - 1];
		}
		Matcher name = Pattern.compile("([A-Za-z0-9_]{3,16})\\s*[:>\\u00BB]").matcher(prefix);
		while (name.find()) {
			last = name.group(1);
		}
		return last != null ? last : "Someone";
	}

	/** Befehl /jxwadd <code> (Klick auf "Add"). true = verarbeitet (nichts an den Server senden). */
	public static boolean handleCommand(String cmd) {
		if (cmd == null) {
			return false;
		}
		String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
		if (!c.startsWith(COMMAND + " ")) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		Matcher m = PAYLOAD.matcher(c.substring(COMMAND.length() + 1).trim());
		if (!m.matches()) {
			info(mc, "This waypoint link is not valid.");
			return true;
		}
		try {
			int dim = dimFromId(m.group(1));
			int x = Integer.parseInt(m.group(2));
			int y = Integer.parseInt(m.group(3));
			int z = Integer.parseInt(m.group(4));
			int color = clamp(Integer.parseInt(m.group(5)), 0, COLORS.length - 1);
			String name = decodeName(m.group(6));
			String abbr = m.group(7) == null || m.group(7).isEmpty() ? "" : cleanAbbr(decodeRaw(m.group(7)));
			if (exists(name, x, y, z, dim)) {
				info(mc, "You already have the waypoint \"" + name + "\".");
			} else {
				add(name, abbr, x, y, z, dim, color);
				info(mc, "Waypoint \"" + name + "\" added (" + DIM_NAMES[dim] + ").");
			}
		} catch (NumberFormatException e) {
			info(mc, "This waypoint link is not valid.");
		}
		return true;
	}

	public static void info(Minecraft mc, String text) {
		if (mc.gui == null) {
			return;
		}
		mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[JenoXx Client] ").withStyle(ChatFormatting.AQUA)
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}

	// ================= Anzeige in der Welt =================

	/** Ein Wegpunkt auf dem Bildschirm: p = {x, y, Entfernung, Pixel pro Block}. */
	private record Spot(Waypoint w, float[] p) {}

	public static void renderWorld(GuiGraphicsExtractor g, Minecraft mc, Camera cam) {
		if (!Settings.WAYPOINTS.enabled || mc.player == null || !cam.isInitialized()) {
			return;
		}
		ensureLoaded();
		int dim = currentDim(mc);
		double max = Settings.WP_MAX_DIST.get();
		int gw = g.guiWidth(), gh = g.guiHeight();
		List<Spot> spots = new ArrayList<>();
		for (Waypoint w : LIST) {
			if (w.dim != dim || !w.visible) {
				continue;
			}
			// grosser Rand: der Lichtstrahl ist auch zu sehen, wenn der Punkt selbst unter dem Bild liegt
			float[] p = WorldLabels.project(mc, cam, w.x + 0.5, w.y + 1.5, w.z + 0.5, gw, gh, 4000);
			if (p != null && (max <= 0 || p[2] <= max)) {
				spots.add(new Spot(w, p));
			}
		}
		spots.sort((a, b) -> Float.compare(b.p[2], a.p[2])); // nahe zuletzt, also vorn
		if (Settings.WP_BEAM.bool()) {
			for (Spot s : spots) {
				beam(g, mc, cam, s.w, s.p, gw, gh);
			}
		}
		spots.removeIf(s -> s.p[0] < -60 || s.p[0] > gw + 60 || s.p[1] < -60 || s.p[1] > gh + 60);
		// Schilder, die hinter einem naeheren laegen, nicht zeigen: sonst liest man keins von beiden
		List<float[]> used = new ArrayList<>();
		boolean[] text = new boolean[spots.size()];
		for (int i = spots.size() - 1; i >= 0; i--) {
			Spot s = spots.get(i);
			float k = size(s.p[2]), half = labelWidth(mc.font, s.w, s.p[2], looking(g, s.p)) * k / 2, x = s.p[0], y = s.p[1] + 5 * k;
			float[] r = {x - half, y, x + half, y + 13 * k};
			text[i] = used.stream().noneMatch(o -> r[0] < o[2] && r[2] > o[0] && r[1] < o[3] && r[3] > o[1]);
			if (text[i]) {
				used.add(r);
			}
		}
		for (int i = 0; i < spots.size(); i++) {
			Spot s = spots.get(i);
			drawLabel(g, mc, s.w, s.p[0], s.p[1], s.p[2], looking(g, s.p), text[i]);
		}
	}

	/** Groesse des Zeichens je nach Entfernung. */
	private static float size(double dist) {
		float s = Settings.WP_SCALE.get() / 100f;
		if (Settings.WP_SHRINK.bool()) {
			// nah: volle Groesse, 100 m: ~70 %, 1000 m und weiter: ~45 %
			s *= (float) Math.max(0.45, Math.min(1.0, 1.0 - Math.log10(Math.max(dist, 10.0) / 10.0) * 0.28));
		}
		return s;
	}

	private static boolean looking(GuiGraphicsExtractor g, float[] p) {
		return Math.hypot(p[0] - g.guiWidth() / 2f, p[1] - g.guiHeight() / 2f) < 34;
	}

	private static String title(Waypoint w, boolean looking) {
		return Settings.WP_NAME.get() == 0 || Settings.WP_NAME.get() == 1 && looking ? w.name : "";
	}

	private static String info(Waypoint w, double dist) {
		String info = Settings.WP_DISTANCE.bool() ? distanceText(dist) : "";
		return Settings.WP_COORDS.bool() ? info + (info.isEmpty() ? "" : "  ") + w.x + " " + w.y + " " + w.z : info;
	}

	private static float labelWidth(Font font, Waypoint w, double dist, boolean looking) {
		return Ui.width(font, title(w, looking), Ui.BOLD) * 0.8f + Ui.width(font, info(w, dist)) * 0.7f + 25;
	}

	/** Lichtstrahl vom Boden in den Himmel, unten mit einem Lichtkreis. */
	private static void beam(GuiGraphicsExtractor g, Minecraft mc, Camera cam, Waypoint w, float[] p, int gw, int gh) {
		float[] a = WorldLabels.project(mc, cam, w.x + 0.5, w.y, w.z + 0.5, gw, gh, 8000), b = null;
		for (double h = 160; h >= 2 && b == null; h /= 2) { // so weit nach oben, wie es noch vor der Kamera liegt
			b = WorldLabels.project(mc, cam, w.x + 0.5, w.y + h, w.z + 0.5, gw, gh, 40000);
		}
		if (a == null || b == null) {
			return;
		}
		float dx = b[0] - a[0], dy = b[1] - a[1], len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 4) {
			return;
		}
		int rgb = COLORS[w.color];
		float near = (float) Math.min(1, Math.max(0, (p[2] - 1.5) / 4)); // steht man drin, blendet er aus
		float wide = Math.max(7, Math.min(70, a[3] * 1.5f)), pulse = Settings.WP_MOVE.bool() ? 0.86f + 0.14f * (float) Math.sin(System.currentTimeMillis() / 420.0 + w.x) : 1;
		len = Math.min(len, gh * 1.6f);
		if (a[3] > 5) { // Lichtkreis am Boden, von oben rund, von der Seite flach
			int rw = Math.round(Math.min(160, a[3] * 1.5f)), rh = Math.max(2, Math.round(rw * Math.abs(cam.forwardVector().y())));
			Ui.sprite(g, "glow", Math.round(a[0]) - rw, Math.round(a[1]) - rh, rw * 2, rh * 2, 128, Draw.withAlpha(0xFF000000 | rgb, 0.55f * near * pulse));
		}
		Gfx.push(g);
		Gfx.translate(g, a[0], a[1]);
		Gfx.rotate(g, (float) Math.toDegrees(Math.atan2(dx, -dy)));
		int l = Math.round(len), bw = Math.round(wide);
		Ui.sprite(g, "wp_beam", -bw, -l, bw * 2, l, 72, Draw.withAlpha(0xFF000000 | rgb, 0.62f * near * pulse));
		int core = Math.max(2, Math.round(bw * 0.3f));
		Ui.sprite(g, "wp_beam", -core, -l, core * 2, l, 72, Draw.withAlpha(0xFFFFFFFF, 0.6f * near * pulse));
		Gfx.pop(g);
	}

	/** Zeichen in der Farbe des Wegpunkts: faerbbares Bild und darueber der weisse Glanz. */
	private static void marker(GuiGraphicsExtractor g, String pic, String shine, float y, int size, int rgb, float alpha) {
		Gfx.push(g);
		Gfx.translate(g, -size / 2f, y);
		Ui.sprite(g, pic, 0, 0, size, size, 72, Draw.withAlpha(0xFF000000 | rgb, alpha));
		Ui.sprite(g, shine, 0, 0, size, size, 72, Draw.withAlpha(0xFFFFFFFF, 0.9f * alpha));
		Gfx.pop(g);
	}


	private static String distanceText(double d) {
		return d >= 1000 ? String.format(Locale.ROOT, "%.1fkm", d / 1000.0) : (int) d + "m";
	}

	private static void drawLabel(GuiGraphicsExtractor g, Minecraft mc, Waypoint w, float sx, float sy, double dist, boolean looking, boolean text) {
		Font font = mc.font;
		float s = size(dist);
		float dx = sx - g.guiWidth() / 2f, dy = sy - g.guiHeight() / 2f, off = (float) Math.sqrt(dx * dx + dy * dy);
		float alpha = 1f;
		if (Settings.WP_FADE.bool() && off < 26 && dist < 24) { // nur nah dran im Weg
			alpha = 0.45f + 0.55f * (off / 26f);
		}
		int rgb = COLORS[w.color], style = Settings.WP_STYLE.get();
		boolean move = Settings.WP_MOVE.bool();
		long now = System.currentTimeMillis();
		float bob = move ? 1.6f * (float) Math.sin(now / 480.0 + w.x * 0.7 + w.z) : 0;

		Gfx.push(g);
		Gfx.translate(g, sx, sy);
		Gfx.scale(g, s);
		float below = 5;
		if (Settings.WP_MARKER.bool()) {
			switch (style) {
				case 0 -> {
					int f = move ? (int) (now / 70 + (w.x & 15)) & 15 : 3;
					Ui.glow(g, 0, Math.round(-13 + bob), 20, Draw.withAlpha(0xFF000000 | rgb, 0.4f * alpha));
					marker(g, "wp_gem_" + f, "wp_gem_hi_" + f, -28 + bob, 30, rgb, alpha);
				}
				case 1 -> {
					Ui.glow(g, 0, 2, 9, Draw.withAlpha(0xFF000000, 0.5f * alpha));
					marker(g, "wp_pin", "wp_pin_hi", -25 + 0.8f * bob, 27, rgb, alpha);
					String abbr = abbrOf(w);
					float ts = Math.min(0.85f, 12f / Math.max(1, Ui.width(font, abbr, Ui.BOLD)));
					Ui.textScaled(g, font, abbr, Ui.BOLD, -Ui.width(font, abbr, Ui.BOLD) * ts / 2f, -14.5f - 4 * ts + 0.8f * bob, Draw.withAlpha(onColor(rgb), alpha), ts);
				}
				case 2 -> {
					Ui.glow(g, 0, -10, 15, Draw.withAlpha(0xFF000000 | rgb, 0.35f * alpha));
					for (int i = 0; i < 2; i++) { // zwei Pfeile laufen nach unten
						float f = move ? (float) ((now / 1100.0 + i * 0.5) % 1) : 0.35f + i * 0.4f;
						marker(g, "wp_arrow", "wp_arrow_hi", -30 + 16 * f, 20, rgb, alpha * (float) Math.sin(Math.PI * Math.min(1, 0.12 + f * 0.86)));
					}
				}
				case 3 -> {
					// Kuerzel als kleine Pille in der Waypoint-Farbe
					String abbr = abbrOf(w);
					float ts = 0.85f;
					int tw = (int) Math.ceil(Ui.width(font, abbr, Ui.BOLD) * ts), bw = Math.max(14, tw + 9);
					Ui.fillRaw(g, -bw / 2 - 1, -10, bw + 2, 14, 7, Draw.withAlpha(0xFF000000, 0.35f * alpha));
					Ui.fillRaw(g, -bw / 2, -9, bw, 12, 6, Draw.withAlpha(0xFF000000 | rgb, alpha));
					Ui.textScaled(g, font, abbr, Ui.BOLD, -tw / 2f, -6.6f, Draw.withAlpha(onColor(rgb), alpha), ts);
					below = 6;
				}
				default -> {
					marker(g, "wp_gem_3", "wp_gem_hi_3", -8, 12, rgb, alpha);
				}
			}
		}

		String title = title(w, looking), info = info(w, dist);
		if (text && !(title.isEmpty() && info.isEmpty())) {
			float ts = 0.8f, is = 0.7f;
			float nw = Ui.width(font, title, Ui.BOLD) * ts, iw = Ui.width(font, info) * is, gap = title.isEmpty() || info.isEmpty() ? 0 : 5;
			int tw = (int) Math.ceil(nw + gap + iw), x = -tw / 2, y = Math.round(below);
			if (Settings.WP_BG.bool()) { // dunkles Glas mit Lichtkante und Farbpunkt
				Ui.fillRaw(g, x - 12, y - 1, tw + 20, 14, 7, Draw.withAlpha(0xFFFFFFFF, 0.2f * alpha));
				Ui.fillRaw(g, x - 11, y, tw + 18, 12, 6, Draw.withAlpha(0xFF0D0F14, 0.72f * alpha));
				Ui.fillRaw(g, x - 7, y + 4, 4, 4, 2, Draw.withAlpha(0xFF000000 | rgb, alpha));
			}
			if (!title.isEmpty()) {
				Ui.textScaled(g, font, title, Ui.BOLD, x, y + 2.7f, Draw.withAlpha(0xFFFFFFFF, alpha), ts);
			}
			if (!info.isEmpty()) {
				Ui.textScaled(g, font, info, Ui.REG, x + nw + gap, y + 3.2f, Draw.withAlpha(0xFFC4CBD8, alpha), is);
			}
		}
		Gfx.pop(g);
	}

	/** Lesbare Schrift auf dieser Farbe. */
	private static int onColor(int rgb) {
		return ((rgb >> 16) & 255) * 299 + ((rgb >> 8) & 255) * 587 + (rgb & 255) * 114 > 150_000 ? 0xFF0E141E : 0xFFFFFFFF;
	}

}
