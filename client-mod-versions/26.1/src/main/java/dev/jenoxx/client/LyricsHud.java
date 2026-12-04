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

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		MediaBridge.want();
		MediaBridge.Info info = MediaBridge.latest();
		List<Lyric> list = List.of();
		long pos = 0;
		if (info != null && !info.title().isBlank()) {
			String key = info.title() + "|" + info.artist();
			if (!key.equals(trackKey)) {
				trackKey = key;
				fetch(key, info.title(), info.artist(), info.durMs());
			}
			list = lyrics;
			pos = info.posMs() + (info.playing() ? System.currentTimeMillis() - info.receivedAt() : 0) + Settings.LY_OFFSET.get();
		} else if (!MediaBridge.supported()) {
			status = "Lyrics need Windows (same as the music overlay)";
		}
		if (list.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			list = PREVIEW;
			pos = 1200 + (System.currentTimeMillis() % 3000); // Vorschau im HUD-Editor: Karaoke laeuft durch
		}
		draw(g, mc, list, indexAt(list, pos), pos);
	}

	private static void draw(GuiGraphicsExtractor g, Minecraft mc, List<Lyric> list, int idx, long pos) {
		Font font = mc.font;
		HudSettings hud = Settings.LY_HUD;
		int mode = Settings.LY_SHOW.get();
		int maxW = Settings.LY_WIDTH.get();
		boolean wrap = Settings.LY_WRAP.bool();
		float big = Settings.LY_BIG.get() / 100f;
		long now = System.currentTimeMillis();
		if (idx != shownIdx) {
			shownAt = shownIdx == Integer.MIN_VALUE ? 0 : now;
			shownIdx = idx;
		}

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
			int before = Settings.LY_BEFORE.get();
			int after = Settings.LY_AFTER.get();
			for (int i = idx - before; i <= idx + after; i++) {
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
				int from = 0;
				while (from < ws.length) {
					int to = from + 1;
					int w = font.width(ws[from]);
					while (to < ws.length && w + font.width(" " + ws[to]) <= avail) {
						w += font.width(" " + ws[to]);
						to++;
					}
					rows.add(new Row(ws, from, to, d, sung, sc));
					from = to;
				}
			}
		}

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
