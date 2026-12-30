package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lyrics: holt zeitlich passende Songtexte (lrclib.net, frei, ohne Konto) zum aktuell laufenden Lied
 * und zeigt die aktuelle Zeile passend zur Wiedergabe-Position. Ohne zeitlich passenden Text: nichts.
 */
public final class LyricsHud {
	private static final Pattern LINE = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)]\\s*(.*)");

	public record Lyric(long timeMs, String text) {}

	private static String trackKey = "";
	private static volatile List<Lyric> lyrics = List.of();
	private static volatile String status = "Waiting for music";

	private LyricsHud() {}

	public static String status() {
		return status;
	}

	/** "[01:02.50] Text" -> Liste nach Zeit sortiert (Teil wird auch im Test geprueft). */
	public static List<Lyric> parse(String lrc) {
		List<Lyric> out = new ArrayList<>();
		if (lrc == null) {
			return out;
		}
		for (String raw : lrc.split("\\r?\\n")) {
			Matcher m = LINE.matcher(raw.trim());
			if (m.matches()) {
				long ms = Long.parseLong(m.group(1)) * 60_000L + Math.round(Double.parseDouble(m.group(2)) * 1000);
				out.add(new Lyric(ms, m.group(3).trim()));
			}
		}
		out.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
		return out;
	}

	/** Index der Zeile, die bei pos laeuft (-1 = vor der ersten Zeile). */
	public static int indexAt(List<Lyric> list, long pos) {
		int idx = -1;
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i).timeMs <= pos) {
				idx = i;
			} else {
				break;
			}
		}
		return idx;
	}

	private static void fetch(String key, String title, String artist, long durMs) {
		status = "Searching lyrics...";
		lyrics = List.of();
		Thread t = new Thread(() -> {
			try {
				HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6))
						.followRedirects(HttpClient.Redirect.NORMAL).build();
				String url = "https://lrclib.net/api/get?track_name=" + enc(title) + "&artist_name=" + enc(artist)
						+ (durMs > 0 ? "&duration=" + Math.round(durMs / 1000.0) : "");
				String synced = null;
				HttpResponse<String> r = client.send(req(url), HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 200) {
					synced = syncedOf(JsonParser.parseString(r.body()));
				}
				if (synced == null) {
					String search = "https://lrclib.net/api/search?track_name=" + enc(title) + "&artist_name=" + enc(artist);
					HttpResponse<String> s = client.send(req(search), HttpResponse.BodyHandlers.ofString());
					if (s.statusCode() == 200) {
						JsonElement e = JsonParser.parseString(s.body());
						if (e.isJsonArray()) {
							for (JsonElement x : (JsonArray) e) {
								synced = syncedOf(x);
								if (synced != null) {
									break;
								}
							}
						}
					}
				}
				if (!key.equals(trackKey)) {
					return; // Lied hat inzwischen gewechselt
				}
				List<Lyric> list = parse(synced);
				lyrics = list;
				status = list.isEmpty() ? "No timed lyrics for this song" : "Lyrics found (" + list.size() + " lines)";
			} catch (Exception e) {
				status = "Lyrics search failed (" + e.getClass().getSimpleName() + ")";
			}
		}, "JenoXx-Lyrics");
		t.setDaemon(true);
		t.start();
	}

	private static String syncedOf(JsonElement e) {
		if (e == null || !e.isJsonObject()) {
			return null;
		}
		JsonObject o = e.getAsJsonObject();
		JsonElement s = o.get("syncedLyrics");
		return s == null || s.isJsonNull() || s.getAsString().isBlank() ? null : s.getAsString();
	}

	private static HttpRequest req(String url) {
		return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
				.header("User-Agent", "JenoXxClient (Minecraft mod)").build();
	}

	private static String enc(String s) {
		return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
	}

	// ---------- Woerter und ihre Zeiten ----------

	private static final Pattern WORD_TAG = Pattern.compile("<(\\d+):(\\d+(?:\\.\\d+)?)>");

	/** Eine Zeile in Woertern: Text ohne Zeit-Marken und Startzeit je Wort (geschaetzt, wenn das LRC keine Wort-Zeiten hat). */
	public record Words(String[] words, long[] start) {
		/** Index des Wortes, das bei pos gesungen wird (-1 = noch keins). */
		public int at(long pos) {
			int idx = -1;
			for (int i = 0; i < start.length; i++) {
				if (start[i] <= pos) {
					idx = i;
				}
			}
			return idx;
		}
	}

	/** Woerter der Zeile idx: Wort-Zeiten aus "<mm:ss.xx>" (erweitertes LRC), sonst nach Wortlaenge verteilt. */
	public static Words words(List<Lyric> list, int idx) {
		Lyric l = list.get(idx);
		List<String> ws = new ArrayList<>();
		List<Long> ts = new ArrayList<>();
		Matcher m = WORD_TAG.matcher(l.text);
		int last = 0;
		long tag = -1;
		boolean tagged = false;
		while (true) {
			boolean found = m.find();
			String seg = l.text.substring(last, found ? m.start() : l.text.length());
			for (String w : seg.trim().split("\\s+")) {
				if (!w.isEmpty()) {
					ws.add(w);
					ts.add(tag);
					tag = -1;
				}
			}
			if (!found) {
				break;
			}
			tagged = true;
			tag = Long.parseLong(m.group(1)) * 60_000L + Math.round(Double.parseDouble(m.group(2)) * 1000);
			last = m.end();
		}
		long t0 = l.timeMs;
		long gap = idx + 1 < list.size() ? Math.max(300, list.get(idx + 1).timeMs - t0) : 5000;
		int chars = 0;
		for (String w : ws) {
			chars += w.length() + 1;
		}
		// Gesungen wird meist schneller als bis zur naechsten Zeile (Pausen): grob 75 ms pro Buchstabe
		long dur = Math.min((long) (gap * 0.92), Math.max(700, chars * 75L + 300));
		long[] start = new long[ws.size()];
		int acc = 0;
		for (int i = 0; i < ws.size(); i++) {
			long est = t0 + dur * acc / Math.max(1, chars);
			start[i] = tagged && ts.get(i) >= 0 ? ts.get(i) : est;
			acc += ws.get(i).length() + 1;
		}
		for (int i = 1; i < start.length; i++) {
			start[i] = Math.max(start[i], start[i - 1]); // nie rueckwaerts
		}
		return new Words(ws.toArray(new String[0]), start);
	}

	/** Zeilentext ohne Wort-Zeitmarken. */
	public static String plain(String text) {
		return WORD_TAG.matcher(text).replaceAll("").replaceAll("\\s+", " ").trim();
	}

	// ---------- Anzeige ----------

	/** Eine gezeichnete Zeile: Woerter, Abstand zur aktuellen Zeile, ab welchem Wort "gesungen". */
	private record Row(String[] words, int from, int to, int dist, int sung, float scale) {}

	private static int shownIdx = Integer.MIN_VALUE;
	private static long shownAt;
	private static int wordShown = -1;
	private static long wordAt;
	private static final List<Lyric> PREVIEW = List.of(new Lyric(0, "Lyrics appear here"),
			new Lyric(1200, "This is the line being sung"), new Lyric(6000, "and this is the next one"), new Lyric(9000, "and the one after that"));

	/** Aktuelles Lied: Zeilen (leer = nichts zu zeigen) und Stelle in Millisekunden. */
	private static List<Lyric> now;
	private static long nowPos;

	private static void update() {
		MediaBridge.want();
		MediaBridge.Info info = MediaBridge.latest();
		now = List.of();
		nowPos = 0;
		if (info != null && !info.title().isBlank()) {
			String key = info.title() + "|" + info.artist();
			if (!key.equals(trackKey)) {
				trackKey = key;
				fetch(key, info.title(), info.artist(), info.durMs());
			}
			now = lyrics;
			nowPos = info.posMs() + (info.playing() ? System.currentTimeMillis() - info.receivedAt() : 0) + Settings.LY_OFFSET.get();
		} else if (!MediaBridge.supported()) {
			status = "Lyrics need Windows (same as the music overlay)";
		}
	}

	private static void preview() {
		now = PREVIEW;
		nowPos = 1200 + (System.currentTimeMillis() % 3000); // Karaoke laeuft durch
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (Settings.LY_PLACE.get() == 1 && Preview.hud == null) {
			return; // nur in der Luft
		}
		update();
		if (now.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			preview();
		}
		draw(g, mc, now, indexAt(now, nowPos), nowPos);
	}

	// ---------- In der Luft ----------

	/** Wo der Text gerade schwebt (Welt) und wohin er schaut. */
	private static double ax, ay, az;
	private static float ayaw;
	private static long airAt;
	private static Object airLevel;
	/** Zum Ausprobieren ohne Musik (Tests). */
	static boolean airDemo;

	/** Schwebt vor dem Spieler in der Welt: folgt weich oder bleibt stehen, jede Zeile an ihrem eigenen Platz im Raum. */
	static void air(GuiGraphicsExtractor g, Minecraft mc, net.minecraft.client.Camera cam, float partialTick) {
		if (Settings.LY_PLACE.get() == 0 || mc.player == null) {
			return;
		}
		if (airDemo) {
			preview();
			nowPos = System.currentTimeMillis() % 9000 + 1200;
		} else {
			update();
		}
		if (now.isEmpty()) {
			SPOTS.clear();
			airLevel = null; // naechstes Lied: wieder vor dem Spieler
			return;
		}
		var eye = mc.player.getEyePosition(partialTick);
		float yaw = mc.player.getViewYRot(partialTick);
		double dist = Settings.LY_AIR_DIST.get(), high = Settings.LY_AIR_HEIGHT.get() / 10.0;
		long time = System.currentTimeMillis();
		float dt = Math.min(0.1f, (time - airAt) / 1000f);
		airAt = time;
		if (Settings.LY_AIR_MOVE.get() == 0) {
			trail(g, mc, cam, eye.x, eye.y + high, eye.z, yaw, dist, time);
			return;
		}
		SPOTS.clear();
		boolean stay = Settings.LY_AIR_MOVE.get() == 1;
		double far = Math.sqrt((ax - eye.x) * (ax - eye.x) + (ay - eye.y - high) * (ay - eye.y - high) + (az - eye.z) * (az - eye.z));
		if (airLevel != mc.level || far > dist + (stay ? 14 : 10)) {
			airLevel = mc.level;
			ayaw = yaw;
			ax = eye.x - Math.sin(Math.toRadians(ayaw)) * dist;
			ay = eye.y + high;
			az = eye.z + Math.cos(Math.toRadians(ayaw)) * dist;
		} else if (!stay) {
			// erst nachkommen, wenn man deutlich woanders hinschaut, dann weich hinterher
			float diff = net.minecraft.util.Mth.wrapDegrees(yaw - ayaw), free = 16;
			if (Math.abs(diff) > free) {
				ayaw += (diff - Math.signum(diff) * free) * Math.min(1, dt * 3.2f);
			}
			float k = 1 - (float) Math.exp(-dt * 4.5f);
			ax += (eye.x - Math.sin(Math.toRadians(ayaw)) * dist - ax) * k;
			ay += (eye.y + high - ay) * k;
			az += (eye.z + Math.cos(Math.toRadians(ayaw)) * dist - az) * k;
		}
		paintAir(g, mc, cam, time);
	}

	/** Ein paar Zeilen an ihrem eigenen Platz in der Welt (from bis to, ohne to). died = seit wann sie verschwinden, 0 = noch da. */
	private static final class Spot {
		double x, y, z;
		float size = 1;
		int from, to;
		long born, died, stay;
	}

	private static final List<Spot> SPOTS = new ArrayList<>();

	/**
	 * Die Zeilen kommen mit: immer ein paar (normal 2) stehen in der Welt vor dem Spieler. Laeuft er weiter, erscheinen die
	 * naechsten dort, wo er dann ist; die alten bleiben zurueck und verblassen.
	 */
	private static void trail(GuiGraphicsExtractor g, Minecraft mc, net.minecraft.client.Camera cam, double ex, double ey, double ez, float yaw, double dist, long time) {
		int idx = indexAt(now, nowPos), n = Settings.LY_SHOW.get() == 2 ? 1 : Settings.LY_AIR_LINES.get(), group = Math.max(0, idx) / n;
		if (airLevel != mc.level) {
			airLevel = mc.level;
			SPOTS.clear();
		}
		Spot cur = SPOTS.isEmpty() ? null : SPOTS.get(SPOTS.size() - 1);
		double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
		boolean lost = false;
		if (cur != null) { // vorbeigelaufen oder weggedreht: dieselben Zeilen kommen nach
			double dx = cur.x - ex, dz = cur.z - ez, far = Math.sqrt(dx * dx + dz * dz), ahead = dx * fx + dz * fz;
			lost = time - cur.born > 1400 && (far > dist + 9 || Math.abs(cur.y - ey) > 7 || ahead < 1.6);
		}
		if (cur == null || cur.from != group * n || lost) {
			if (cur != null) {
				cur.died = time;
			}
			// wer rennt, bekommt sie etwas weiter vorn, sonst ist er gleich daran vorbei
			var v = mc.player.getVehicle() != null ? mc.player.getVehicle().getDeltaMovement() : mc.player.getDeltaMovement();
			double lead = Math.min(14, Math.max(0, (v.x * fx + v.z * fz) * 20 * 1.1));
			cur = new Spot();
			cur.size = (float) Math.min(2.4, (dist + lead) / dist); // weiter vorn = groesser, damit man es genauso gut lesen kann
			cur.x = ex + fx * (dist + lead);
			cur.y = ey;
			cur.z = ez + fz * (dist + lead);
			cur.from = group * n;
			cur.to = cur.from + n;
			cur.born = time;
			// alte Zeilen, die vor den neuen haengen, gehen schnell weg; die an der Seite bleiben noch da
			for (Spot s : SPOTS) {
				double ox = s.x - ex, oz = s.z - ez, far = Math.sqrt(ox * ox + oz * oz);
				boolean before = far < 0.5 || (ox * fx + oz * fz) / far > 0.75;
				s.stay = before ? Math.min(time - s.died + 260, s.stay > 0 ? s.stay : 260) : s.stay > 0 ? s.stay : Settings.LY_AIR_OLD.get() * 1000L + 500;
			}
			SPOTS.add(cur);
		}
		SPOTS.removeIf(s -> s.died > 0 && time - s.died > s.stay);
		while (SPOTS.size() > 6) {
			SPOTS.remove(0);
		}
		for (Spot s : SPOTS) {
			float in = Math.min(1, (time - s.born) / 420f), out = s.died == 0 ? 0 : Math.min(1, (time - s.died) / (float) s.stay);
			in = 1 - (1 - in) * (1 - in) * (1 - in);
			paintSpot(g, mc, cam, s, idx, in, out, time);
		}
	}

	private static void paintSpot(GuiGraphicsExtractor g, Minecraft mc, net.minecraft.client.Camera cam, Spot s, int idx, float in, float out, long time) {
		Font font = mc.font;
		int mode = Settings.LY_SHOW.get();
		List<Row> rows = layout(font, now, idx, nowPos, s.from, s.to);
		float unit = 0.04f * s.size * Settings.LY_AIR_SIZE.get() / 100f, all = 0;
		for (Row r : rows) {
			all += rowH(r);
		}
		boolean wave = Settings.LY_AIR_WAVE.bool();
		int base = 0xFF000000 | Settings.LY_HUD.color.rgb(), sung = 0xFF000000 | Settings.LY_SUNG.rgb();
		double gx = s.x - mc.player.getX(), gz = s.z - mc.player.getZ();
		float near = net.minecraft.util.Mth.clamp((float) (Math.sqrt(gx * gx + gz * gz) - 0.8) / 1.0f, 0, 1); // wer hindurchlaeuft, hat sie nicht gross im Gesicht
		float y = -all / 2;
		int i = 0;
		for (Row r : rows) {
			float rh = rowH(r), mid = y + rh / 2, sway = wave ? (float) Math.sin(time / 900.0 + i * 0.9 + s.from) : 0;
			y += rh;
			i++;
			// steigt beim Erscheinen leicht auf und schwebt am Ende davon
			float[] p = WorldLabels.project(mc, cam, s.x, s.y - mid * unit + sway * 0.03 - (1 - in) * 0.35 + out * 0.7, s.z, g.guiWidth(), g.guiHeight(), 700);
			if (p == null) {
				continue;
			}
			float a = (r.dist == 0 ? 1f : r.dist < 0 ? 0.7f : 0.5f) * in * (1 - out) * near;
			if (a < 0.03f) {
				continue;
			}
			int w = Math.max(8, (int) Math.ceil(rowWidth(font, r) * r.scale) + 8);
			Gfx.push(g);
			Gfx.translate(g, p[0], p[1]);
			Gfx.scale(g, Math.min(40, p[3] * unit) * (0.86f + 0.14f * in));
			if (wave) {
				Gfx.rotate(g, 1.2f * (float) Math.sin(time / 1100.0 + i));
			}
			Gfx.translate(g, -w / 2f, -rh / 2f);
			int gw = w / 2 + 12;
			Ui.sprite(g, "glow", w / 2 - gw, Math.round(rh / 2) - 13, gw * 2, 24, 128, Draw.withAlpha(0xFF000000, 0.34f * a)); // lesbar auch vor hellem Himmel
			drawRow(g, font, r, 1, w, base, sung, a, true, mode, time);
			Gfx.pop(g);
		}
	}

	private static void paintAir(GuiGraphicsExtractor g, Minecraft mc, net.minecraft.client.Camera cam, long time) {
		Font font = mc.font;
		int mode = Settings.LY_SHOW.get(), idx = indexAt(now, nowPos);
		if (idx != shownIdx) {
			shownAt = shownIdx == Integer.MIN_VALUE ? 0 : time;
			shownIdx = idx;
		}
		List<Row> rows = layout(font, now, idx, nowPos);
		float e = 1;
		if (mode != 2 && Settings.LY_SMOOTH.bool() && shownAt > 0) {
			float t = Math.min(1f, (time - shownAt) / 420f);
			e = 1f - (1f - t) * (1f - t) * (1f - t);
		}
		float unit = 0.03f * Settings.LY_AIR_SIZE.get() / 100f; // Bloecke pro Text-Pixel
		float above = 0;
		for (Row r : rows) {
			if (r.dist < 0) {
				above += rowH(r);
			}
		}
		float step = above > 0 ? 11 : 0, y = -above + (1 - e) * step;
		boolean wave = Settings.LY_AIR_WAVE.bool(), fade = Settings.LY_FADE.bool();
		int base = 0xFF000000 | Settings.LY_HUD.color.rgb(), sung = 0xFF000000 | Settings.LY_SUNG.rgb();
		double fx = -Math.sin(Math.toRadians(ayaw)), fz = Math.cos(Math.toRadians(ayaw)), rx = -fz, rz = fx;
		for (Row r : rows) {
			float rh = rowH(r), mid = y + rh / 2;
			y += rh;
			// weiter entfernte Zeilen schweben auch weiter hinten
			float back = 0.32f * Math.abs(r.dist - (1 - e) * -1) + 0.02f, sway = wave ? (float) Math.sin(time / 900.0 + r.dist * 0.9) : 0, lift = wave ? (float) Math.sin(time / 700.0 + r.dist * 1.3) : 0;
			double wx = ax + fx * back + rx * sway * 0.09, wy = ay - mid * unit + lift * 0.035, wz = az + fz * back + rz * sway * 0.09;
			float[] p = WorldLabels.project(mc, cam, wx, wy, wz, g.guiWidth(), g.guiHeight(), 700);
			if (p == null) {
				continue;
			}
			float a = r.dist == 0 ? 1f : fade ? Math.max(0.14f, 0.55f - 0.13f * (Math.abs(r.dist) - 1)) : 0.5f;
			if (r.dist == 0 && shownAt > 0) {
				a = 0.55f + 0.45f * e;
			}
			float k = Math.min(40, p[3] * unit);
			int w = Math.max(8, (int) Math.ceil(rowWidth(font, r) * r.scale) + 8);
			Gfx.push(g);
			Gfx.translate(g, p[0], p[1]);
			Gfx.scale(g, k);
			if (wave) {
				Gfx.rotate(g, 1.4f * (float) Math.sin(time / 1100.0 + r.dist));
			}
			Gfx.translate(g, -w / 2f, -rh / 2f);
			if (r.dist == 0) {
				int gw = w / 2 + 12;
				Ui.sprite(g, "glow", w / 2 - gw, Math.round(rh / 2) - 13, gw * 2, 24, 128, Draw.withAlpha(0xFF000000, 0.34f * a)); // lesbar auch vor hellem Himmel
			}
			drawRow(g, font, r, 1, w, base, sung, a, true, mode, time);
			Gfx.pop(g);
		}
	}

	/** Welche Reihen zu sehen sind (Zeilen davor und danach, umgebrochen, Karaoke-Stand). */
	private static List<Row> layout(Font font, List<Lyric> list, int idx, long pos) {
		return layout(font, list, idx, pos, idx - Settings.LY_BEFORE.get(), idx + Settings.LY_AFTER.get() + 1);
	}

	/** Die Zeilen from bis to (ohne to). */
	private static List<Row> layout(Font font, List<Lyric> list, int idx, long pos, int from, int to) {
		int mode = Settings.LY_SHOW.get();
		int maxW = Settings.LY_WIDTH.get();
		boolean wrap = Settings.LY_WRAP.bool();
		float big = Settings.LY_BIG.get() / 100f;
		long now = System.currentTimeMillis();
		List<Row> rows = new ArrayList<>();
		int curWord = -1;
		if (mode == 2) {
			// nur das gesungene Wort
			String word = "♪";
			if (idx >= 0 && !plain(list.get(idx).text).isEmpty()) {
				Words w = words(list, idx);
				curWord = Math.max(0, w.at(pos));
				word = w.words()[curWord];
			}
			if (curWord != wordShown) {
				wordShown = curWord;
				wordAt = now;
			}
			rows.add(new Row(new String[]{word}, 0, 1, 0, 1, big * 1.6f)); // einzelnes Wort gross
		} else {
			for (int i = from; i < to; i++) {
				int d = i - idx;
				String[] ws;
				int sung = Integer.MAX_VALUE;
				if (i < 0 || i >= list.size()) {
					ws = new String[0];
				} else if (d == 0) {
					Words w = words(list, i);
					ws = w.words();
					sung = w.at(pos) + 1;
					curWord = sung;
				} else {
					String p = plain(list.get(i).text);
					ws = p.isEmpty() ? new String[0] : p.split(" ");
				}
				if (ws.length == 0) {
					ws = new String[]{d == 0 ? "♪" : ""};
					sung = Integer.MAX_VALUE;
				}
				float sc = d == 0 ? big : 1f;
				int avail = (int) (maxW / sc);
				if (!wrap) {
					String whole = String.join(" ", ws);
					float fit = font.width(whole) > avail ? avail / (float) font.width(whole) : 1f;
					rows.add(new Row(ws, 0, ws.length, d, sung, sc * Math.max(0.5f, fit)));
					continue;
				}
				// Zeile umbrechen: Woerter auf mehrere Reihen verteilen
				int a = 0;
				while (a < ws.length) {
					int b = a + 1;
					int w = font.width(ws[a]);
					while (b < ws.length && w + font.width(" " + ws[b]) <= avail) {
						w += font.width(" " + ws[b]);
						b++;
					}
					rows.add(new Row(ws, a, b, d, sung, sc));
					a = b;
				}
			}
		}
		return rows;
	}

	private static void draw(GuiGraphicsExtractor g, Minecraft mc, List<Lyric> list, int idx, long pos) {
		Font font = mc.font;
		HudSettings hud = Settings.LY_HUD;
		int mode = Settings.LY_SHOW.get(), maxW = Settings.LY_WIDTH.get();
		long now = System.currentTimeMillis();
		if (idx != shownIdx) {
			shownAt = shownIdx == Integer.MIN_VALUE ? 0 : now;
			shownIdx = idx;
		}
		List<Row> rows = layout(font, list, idx, pos);

		// Groesse
		int w = 0;
		float h = 0;
		for (Row r : rows) {
			w = Math.max(w, (int) Math.ceil(rowWidth(font, r) * r.scale));
			h += rowH(r);
		}
		w = Math.min(Math.max(w, 20), maxW) + 8;
		int boxH = (int) Math.ceil(h) + 4;

		// weiches Scrollen: beim Zeilenwechsel rutscht alles von unten nach oben
		float shift = 0;
		if (mode != 2 && Settings.LY_SMOOTH.bool() && shownAt > 0) {
			float t = Math.min(1f, (now - shownAt) / 260f);
			float e = 1f - (1f - t) * (1f - t) * (1f - t);
			float moved = 0;
			for (Row r : rows) {
				if (r.dist == -1) {
					moved += rowH(r);
				}
			}
			if (moved == 0) {
				moved = 11;
			}
			shift = (1f - e) * moved;
		}

		HudRenderer.begin(g, hud, w, boxH);
		HudRenderer.background(g, hud, w, boxH);
		int base = hud.color != null ? hud.color.argb() : 0xFFFFFFFF;
		int sungColor = 0xFF000000 | Settings.LY_SUNG.rgb();
		boolean shadow = hud.shadow != null && hud.shadow.bool();
		boolean fade = Settings.LY_FADE.bool();
		float y = 3 + shift;
		for (Row r : rows) {
			float rh = rowH(r);
			float a = r.dist == 0 ? 1f : (fade ? Math.max(0.16f, 0.6f - 0.14f * (Math.abs(r.dist) - 1)) : 0.45f);
			// Reihen, die beim Scrollen ueber den Rand ragen, ausblenden
			if (y + rh > boxH) {
				a *= Math.max(0f, (boxH - y) / rh);
			}
			if (y < 1) {
				a *= Math.max(0f, 1f - (1 - y) / rh);
			}
			if (a > 0.02f) {
				drawRow(g, font, r, y, w, base, sungColor, a, shadow, mode, now);
			}
			y += rh;
		}
		HudRenderer.end(g);
	}

	private static float rowH(Row r) {
		return 11 * r.scale;
	}

	private static int rowWidth(Font font, Row r) {
		int w = 0;
		for (int i = r.from; i < r.to; i++) {
			w += font.width(r.words[i]) + (i > r.from ? font.width(" ") : 0);
		}
		return w;
	}

	private static void drawRow(GuiGraphicsExtractor g, Font font, Row r, float y, int boxW, int base, int sungColor, float alpha,
								 boolean shadow, int mode, long now) {
		float sc = r.scale;
		int end = r.to;
		if (mode == 3 && r.dist == 0 && r.sung != Integer.MAX_VALUE) {
			end = Math.min(r.to, Math.max(r.from, r.sung)); // Woerter bis jetzt
		}
		if (end <= r.from) {
			return;
		}
		int tw = 0;
		for (int i = r.from; i < end; i++) {
			tw += font.width(r.words[i]) + (i > r.from ? font.width(" ") : 0);
		}
		float pop = 1f;
		if (mode == 2) {
			float t = Math.min(1f, (now - wordAt) / 140f);
			pop = 1f + 0.18f * (1f - t); // kleiner "Hupfer" bei jedem neuen Wort
		}
		float s = sc * pop;
		float x = switch (Settings.LY_ALIGN.get()) {
			case 0 -> 4;
			case 2 -> boxW - 4 - tw * s;
			default -> (boxW - tw * s) / 2f;
		};
		float yy = y - (s - sc) * 4.5f;
		for (int i = r.from; i < end; i++) {
			String word = (i > r.from ? " " : "") + r.words[i];
			int color;
			if (r.dist != 0) {
				color = Draw.withAlpha(base, alpha);
			} else if (mode == 1 && r.sung != Integer.MAX_VALUE) {
				color = i < r.sung ? sungColor : Draw.withAlpha(base, 0.55f);
			} else {
				color = base;
			}
			text(g, font, word, x, yy, color, shadow, s);
			x += font.width(word) * s;
		}
	}

	private static void text(GuiGraphicsExtractor g, Font font, String s, float x, float y, int color, boolean shadow, float scale) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		Txt.drawString(g, font, s, 0, 0, color, shadow);
		g.pose().popMatrix();
	}
}
