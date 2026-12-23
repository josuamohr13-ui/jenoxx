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

	public static void renderWorld(GuiGraphicsExtractor g, Minecraft mc, Camera cam) {
		if (!Settings.WAYPOINTS.enabled || mc.player == null || !cam.isInitialized()) {
			return;
		}
		ensureLoaded();
		int dim = currentDim(mc);
		double max = Settings.WP_MAX_DIST.get();
		int gw = g.guiWidth();
		int gh = g.guiHeight();
		for (Waypoint w : LIST) {
			if (w.dim != dim || !w.visible) {
				continue;
			}
			float[] p = WorldLabels.project(mc, cam, w.x + 0.5, w.y + 1.5, w.z + 0.5, gw, gh);
			if (p == null) {
				continue;
			}
			if (max > 0 && p[2] > max) {
				continue;
			}
			drawLabel(g, mc, w, p[0], p[1], p[2]);
		}
	}

	private static String distanceText(double d) {
		return d >= 1000 ? String.format(Locale.ROOT, "%.1fkm", d / 1000.0) : (int) d + "m";
	}

	private static void drawLabel(GuiGraphicsExtractor g, Minecraft mc, Waypoint w, float sx, float sy, double dist) {
		Font font = mc.font;
		float s = Settings.WP_SCALE.get() / 100f;
		if (Settings.WP_SHRINK.bool()) {
			// nah: volle Groesse, 100 m: ~70 %, 1000 m und weiter: ~45 %
			double f = 1.0 - Math.log10(Math.max(dist, 10.0) / 10.0) * 0.28;
			s *= (float) Math.max(0.45, Math.min(1.0, f));
		}
		float alpha = 1f;
		if (Settings.WP_FADE.bool()) {
			float dx = sx - g.guiWidth() / 2f;
			float dy = sy - g.guiHeight() / 2f;
			float d = (float) Math.sqrt(dx * dx + dy * dy);
			if (d < 40f) {
				alpha = 0.35f + 0.65f * (d / 40f);
			}
		}
		int rgb = COLORS[w.color];
		String info = "";
		if (Settings.WP_DISTANCE.bool()) {
			info = distanceText(dist);
		}
		if (Settings.WP_COORDS.bool()) {
			info += (info.isEmpty() ? "" : "  ") + w.x + " " + w.y + " " + w.z;
		}
		int style = Settings.WP_STYLE.get();
		if (style >= 1) {
			info = w.name + (info.isEmpty() ? "" : "  \u00b7  " + info);
		}
		boolean bg = Settings.WP_BG.bool();

		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(sx, sy);
		pose.scale(s, s);

		int markerBottom;
		if (style <= 1) {
			// Kuerzel als kleine Pille in der Waypoint-Farbe
			String abbr = abbrOf(w);
			float ts = 0.85f;
			int tw = (int) Math.ceil(Ui.width(font, abbr, Ui.BOLD) * ts);
			int bw = Math.max(13, tw + 9);
			int bh = 12;
			Ui.fillRaw(g, -bw / 2 - 1, -bh / 2 - 1, bw + 2, bh + 2, (bh + 2) / 2, Draw.withAlpha(0xFF000000, 0.35f * alpha));
			Ui.fillRaw(g, -bw / 2, -bh / 2, bw, bh, bh / 2, Draw.withAlpha(0xFF000000 | rgb, alpha));
			int lum = ((rgb >> 16) & 255) * 299 + ((rgb >> 8) & 255) * 587 + (rgb & 255) * 114;
			int textColor = lum > 150_000 ? 0xFF0E141E : 0xFFFFFFFF;
			Ui.textScaled(g, font, abbr, Ui.BOLD, -tw / 2f, -3.6f, Draw.withAlpha(textColor, alpha), ts);
			markerBottom = bh / 2 + 3;
		} else {
			// kleine Raute
			int c = Draw.withAlpha(0xFF000000 | rgb, alpha);
			int e = Draw.withAlpha(0xFF000000, 0.5f * alpha);
			for (int r = -4; r <= 4; r++) {
				int half = 4 - Math.abs(r);
				g.fill(-half - 1, r, half + 2, r + 1, e);
			}
			for (int r = -3; r <= 3; r++) {
				int half = 3 - Math.abs(r);
				g.fill(-half, r, half + 1, r + 1, c);
			}
			markerBottom = 7;
		}

		if (!info.isEmpty()) {
			float ts = 0.75f;
			int tw = (int) Math.ceil(Ui.width(font, info) * ts);
			int ih = 10;
			if (bg) {
				Ui.fillRaw(g, -tw / 2 - 4, markerBottom, tw + 8, ih, ih / 2, Draw.withAlpha(0xFF000000, 0.45f * alpha));
			}
			Ui.textScaled(g, font, info, Ui.REG, -tw / 2f, markerBottom + 2.2f, Draw.withAlpha(0xFFF2F5FA, alpha), ts);
		}
		pose.popMatrix();
	}
}
