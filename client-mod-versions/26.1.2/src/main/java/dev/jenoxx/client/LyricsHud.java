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

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		MediaBridge.want();
		MediaBridge.Info info = MediaBridge.latest();
		List<String> lines = new ArrayList<>();
		int current = 0;
		if (info != null && !info.title().isBlank()) {
			String key = info.title() + "|" + info.artist();
			if (!key.equals(trackKey)) {
				trackKey = key;
				fetch(key, info.title(), info.artist(), info.durMs());
			}
			List<Lyric> list = lyrics;
			if (!list.isEmpty()) {
				long pos = info.posMs() + (info.playing() ? System.currentTimeMillis() - info.receivedAt() : 0)
						+ Settings.LY_OFFSET.get();
				int idx = indexAt(list, pos);
				int mode = Settings.LY_LINES.get();
				if (mode == 2) {
					lines.add(idx > 0 ? list.get(idx - 1).text : "");
					current = 1;
				}
				lines.add(idx >= 0 ? list.get(idx).text : "♪");
				if (mode >= 1) {
					lines.add(idx + 1 < list.size() ? list.get(idx + 1).text : "");
				}
			}
		} else if (!MediaBridge.supported()) {
			status = "Lyrics need Windows (same as the music overlay)";
		}
		if (lines.isEmpty()) {
			if (!HudEditorScreen.active) {
				return;
			}
			lines = List.of("♪ Lyrics appear here", "next line");
		}
		draw(g, mc, lines, current);
	}

	private static void draw(GuiGraphicsExtractor g, Minecraft mc, List<String> lines, int current) {
		Font font = mc.font;
		HudSettings hud = Settings.LY_HUD;
		int maxW = Settings.LY_WIDTH.get();
		int w = 0;
		List<String> fitted = new ArrayList<>();
		for (String l : lines) {
			String f = l.isEmpty() ? " " : l;
			while (font.width(f) > maxW && f.length() > 2) {
				f = f.substring(0, f.length() - 2) + "…";
			}
			fitted.add(f);
			w = Math.max(w, font.width(f));
		}
		w += 8;
		int h = fitted.size() * 11 + 4;
		HudRenderer.begin(g, hud, w, h);
		HudRenderer.background(g, hud, w, h);
		int textColor = hud.color != null ? hud.color.argb() : 0xFFFFFFFF;
		boolean shadow = hud.shadow != null && hud.shadow.bool();
		for (int i = 0; i < fitted.size(); i++) {
			String s = fitted.get(i);
			int tw = font.width(s);
			int x = switch (Settings.LY_ALIGN.get()) {
				case 0 -> 4;
				case 2 -> w - 4 - tw;
				default -> (w - tw) / 2;
			};
			int col = i == current ? textColor : Draw.withAlpha(textColor, 0.45f);
			Txt.drawString(g, font, s, x, 3 + i * 11, col, shadow);
		}
		HudRenderer.end(g);
	}
}
