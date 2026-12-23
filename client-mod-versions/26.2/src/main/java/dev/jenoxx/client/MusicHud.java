package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;

/** Musik-Overlay: Cover, Titel, Fortschrittsbalken und Zurueck / Play-Pause / Weiter. */
public final class MusicHud {
	private static final int COVER = 38;
	private static final int BTN = 12;
	private static final int BTN_GAP = 2;

	private static String loadedThumb = "";
	private static Identifier coverLoc;
	private static int coverW = 1;
	private static int coverH = 1;
	private static int coverCounter = 0;
	private static String coverStatus = "waiting";

	// Online-Cover (iTunes-Suche), falls die Musik-App selbst kein Cover liefert
	private static String trackKey = "";
	private static long trackSince = 0;
	private static boolean coverOnline = false;
	private static String onlineRequested = "";
	private static volatile String onlineFor = "";
	private static volatile byte[] onlineBytes;

	/** Klickflaechen der drei Knoepfe in Bildschirm-Koordinaten (x, y, w, h) x 3; gueltig, wenn bs > 0. */
	private static final int[] btn = new int[12];
	private static boolean hasButtons = false;

	private MusicHud() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		MediaBridge.want();
		MediaBridge.Info info = MediaBridge.latest();
		boolean sample = false;
		if (info == null) {
			if (HudEditorScreen.active) {
				info = new MediaBridge.Info(4, 83_000, 215_000, "Song title", "Artist name", "sample", "", System.currentTimeMillis());
				sample = true;
			} else if (Settings.MUSIC_HIDE_IDLE.bool()) {
				hasButtons = false;
				return;
			} else {
				info = new MediaBridge.Info(0, 0, 0, "Nothing playing", "", "", "", System.currentTimeMillis());
				sample = true;
			}
		}

		if (Settings.MUSIC_HIDE_PAUSED.bool() && !sample && info != null && !info.playing() && mc.gui.screen() == null) {
			hasButtons = false;
			return;
		}
		Font font = mc.font;
		HudSettings hud = Settings.MUSIC_HUD;
		boolean cover = Settings.MUSIC_COVER.bool();
		boolean artist = Settings.MUSIC_ARTIST.bool();
		boolean time = Settings.MUSIC_TIME.bool();
		boolean controls = Settings.MUSIC_CONTROLS.bool();

		int cardW = Settings.MUSIC_WIDTH.get();
		int cardH = 44;
		int textX = cover ? 3 + COVER + 5 : 6;
		int controlsW = controls ? 3 * BTN + 2 * BTN_GAP + 6 : 0;
		int textMaxW = cardW - textX - controlsW - 4;

		HudRenderer.begin(g, hud, cardW, cardH);
		HudRenderer.background(g, hud, cardW, cardH);

		boolean shadow = hud.shadow.bool();
		int textColor = hud.color.argb();
		long now = System.currentTimeMillis();

		// Cover
		if (cover) {
			if (!sample) {
				trackChanged(mc, info);
				updateCover(mc, info.thumbPath());
				onlineCover(mc, info);
			}
			if (!sample && coverLoc != null) {
				g.blit(RenderPipelines.GUI_TEXTURED, coverLoc, 3, 3, 0f, 0f, COVER, COVER, coverW, coverH, coverW, coverH);
			} else {
				g.fill(3, 3, 3 + COVER, 3 + COVER, 0xFF2A2C3A);
				Txt.drawString(g, font, "\u266A", 3 + COVER / 2 - 3, 3 + COVER / 2 - 4, 0xFF8A8D9C, false);
			}
		}

		// Titel (scrollt, wenn zu lang) und Kuenstler
		String title = info.title().isEmpty() ? "Unknown title" : info.title();
		int titleY = artist ? 5 : 7;
		marquee(g, font, title, textX, titleY, textMaxW, textColor, shadow, now);
		if (artist && !info.artist().isEmpty()) {
			marquee(g, font, info.artist(), textX, 15, textMaxW, 0xFFAAAAAA, false, now + 700);
		}

		// Fortschrittsbalken
		long pos = info.posMs();
		if (info.playing() && !sample) {
			pos += now - info.receivedAt();
		}
		if (info.durMs() > 0) {
			pos = Math.min(pos, info.durMs());
		}
		double frac = info.durMs() > 0 ? Math.max(0, Math.min(1, pos / (double) info.durMs())) : 0;
		int barY = 28;
		if (Settings.MUSIC_BAR.bool()) {
			g.fill(textX, barY, textX + textMaxW, barY + 3, 0x80000000);
			g.fill(textX, barY, textX + (int) Math.round(textMaxW * frac), barY + 3, Settings.MUSIC_BAR_COLOR.argb());
		}
		if (time) {
			String left = fmt(pos);
			String right = info.durMs() > 0 ? fmt(info.durMs()) : "--:--";
			Txt.drawString(g, font, left, textX, barY + 5, 0xFFBBBBBB, false);
			Txt.drawString(g, font, right, textX + textMaxW - font.width(right), barY + 5, 0xFFBBBBBB, false);
		}

		// Knoepfe
		hasButtons = false;
		if (controls) {
			int bx0 = cardW - 4 - (3 * BTN + 2 * BTN_GAP);
			int by0 = cardH / 2 - BTN / 2;
			double[] mouse = mouseGui(mc);
			for (int i = 0; i < 3; i++) {
				int lx = bx0 + i * (BTN + BTN_GAP);
				// Bildschirm-Rechteck fuer Klicks
				btn[i * 4] = hud.bx + Math.round(lx * hud.bs);
				btn[i * 4 + 1] = hud.by + Math.round(by0 * hud.bs);
				btn[i * 4 + 2] = Math.round(BTN * hud.bs);
				btn[i * 4 + 3] = Math.round(BTN * hud.bs);
				boolean hover = mc.gui.screen() != null && mouse[0] >= btn[i * 4] && mouse[0] < btn[i * 4] + btn[i * 4 + 2]
						&& mouse[1] >= btn[i * 4 + 1] && mouse[1] < btn[i * 4 + 1] + btn[i * 4 + 3];
				Draw.roundedFill(g, lx, by0, BTN, BTN, 2, hover ? 0x90FFFFFF : 0x40FFFFFF);
				drawIcon(g, i, lx, by0, info.playing());
			}
			hasButtons = true;
		}
		HudRenderer.end(g);
	}

	/** Klick auf einen der Knoepfe? (wird von Fabric fuer jeden Bildschirm abgefragt) */
	public static boolean handleClick(double mx, double my, int button) {
		if (button != 0 || !hasButtons || !Settings.MUSIC.enabled || !HudRenderer.wasDrawn(Settings.MUSIC_HUD)) {
			return false;
		}
		String[] cmds = {"prev", "toggle", "next"};
		for (int i = 0; i < 3; i++) {
			int x = btn[i * 4];
			int y = btn[i * 4 + 1];
			if (mx >= x && mx < x + btn[i * 4 + 2] && my >= y && my < y + btn[i * 4 + 3]) {
				MediaBridge.send(cmds[i]);
				return true;
			}
		}
		return false;
	}

	private static double[] mouseGui(Minecraft mc) {
		double mx = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / (double) mc.getWindow().getScreenWidth();
		double my = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / (double) mc.getWindow().getScreenHeight();
		return new double[]{mx, my};
	}

	private static final Identifier[] ICONS = new Identifier[4];

	/** Zeichnet das Symbol: 0 = Zurueck, 1 = Play/Pause, 2 = Weiter (einmal gemalt, danach ein fertiges Bild). */
	private static void drawIcon(GuiGraphicsExtractor g, int which, int x, int y, boolean playing) {
		int n = which == 1 && playing ? 3 : which;
		if (ICONS[n] == null) {
			DynamicTexture t = Gfx.texture(BTN, BTN);
			paintIcon((x0, y0, x1, y1, c) -> {
				for (int py = y0; py < y1; py++) {
					for (int px = x0; px < x1; px++) {
						Gfx.pixel(t.getPixels(), px, py, c);
					}
				}
			}, which, 0, 0, playing);
			t.upload();
			ICONS[n] = Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "music_icon_" + n);
			Minecraft.getInstance().getTextureManager().register(ICONS[n], t);
		}
		Gfx.blit(g, ICONS[n], x, y, BTN, BTN);
	}

	private interface Painter {
		void fill(int x0, int y0, int x1, int y1, int argb);
	}

	private static void paintIcon(Painter g, int which, int x, int y, boolean playing) {
		int c = 0xFFFFFFFF;
		int ty = y + 2; // Dreieck (7 Zeilen hoch) mittig in 12px
		if (which == 0) {
			g.fill(x + 3, y + 3, x + 4, y + 9, c);
			for (int r = 0; r < 7; r++) {
				int w = 4 - Math.abs(r - 3);
				g.fill(x + 8 - w, ty + r, x + 8, ty + r + 1, c);
			}
		} else if (which == 1) {
			if (playing) {
				g.fill(x + 3, y + 3, x + 5, y + 9, c);
				g.fill(x + 7, y + 3, x + 9, y + 9, c);
			} else {
				for (int r = 0; r < 7; r++) {
					int w = 4 - Math.abs(r - 3);
					g.fill(x + 4, ty + r, x + 4 + w, ty + r + 1, c);
				}
			}
		} else {
			for (int r = 0; r < 7; r++) {
				int w = 4 - Math.abs(r - 3);
				g.fill(x + 3, ty + r, x + 3 + w, ty + r + 1, c);
			}
			g.fill(x + 8, y + 3, x + 9, y + 9, c);
		}
	}

	private static void marquee(GuiGraphicsExtractor g, Font font, String text, int x, int y, int maxW,
								int color, boolean shadow, long now) {
		int w = font.width(text);
		if (w <= maxW || !Settings.MUSIC_SCROLL.bool()) {
			Txt.drawString(g, font, font.plainSubstrByWidth(text, maxW), x, y, color, shadow);
			return;
		}
		int gap = 24;
		int off = (int) ((now / 35) % (w + gap));
		g.enableScissor(x, y - 1, x + maxW, y + 10);
		Txt.drawString(g, font, text, x - off, y, color, shadow);
		Txt.drawString(g, font, text, x - off + w + gap, y, color, shadow);
		g.disableScissor();
	}

	private static String fmt(long ms) {
		long s = ms / 1000, r = s % 60;
		return s / 60 + (r < 10 ? ":0" : ":") + r;
	}

	private static void updateCover(Minecraft mc, String path) {
		if (path == null || path.isEmpty()) {
			if (!loadedThumb.isEmpty()) {
				releaseCover(mc);
			}
			if (coverLoc == null && !coverStatus.startsWith("search") && !coverStatus.startsWith("no cover")
					&& !coverStatus.startsWith("online")) {
				coverStatus = "waiting - the app has not provided a cover (yet)";
			}
			return;
		}
		if (path.equals(loadedThumb)) {
			return;
		}
		releaseCover(mc);
		coverOnline = false;
		loadedThumb = path; // auch bei Fehler merken, damit nicht jeden Frame neu versucht wird
		try {
			Path p = Path.of(path);
			if (!Files.exists(p)) {
				coverStatus = "file missing (" + p.getFileName() + ")";
				return;
			}
			byte[] data = Files.readAllBytes(p);
			NativeImage img = decode(data);
			coverW = img.getWidth();
			coverH = img.getHeight();
			coverLoc = Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "music_cover_" + (coverCounter++));
			mc.getTextureManager().register(coverLoc, new DynamicTexture(() -> "jenoxx_music_cover", img));
			coverStatus = "loaded (" + coverW + "x" + coverH + ")";
			try {
				Files.deleteIfExists(p);
			} catch (Exception ignored) {
				// egal
			}
		} catch (Throwable e) {
			coverStatus = "failed: " + e.getClass().getSimpleName() + " - see config/jenoxx-media/media.log";
			JenoXxClient.LOGGER.warn("Cover konnte nicht geladen werden", e);
			coverLoc = null;
		}
	}

	private static void trackChanged(Minecraft mc, MediaBridge.Info info) {
		String key = info.title() + "|" + info.artist();
		if (!key.equals(trackKey)) {
			trackKey = key;
			trackSince = System.currentTimeMillis();
			if (coverOnline) {
				releaseCover(mc);
				coverOnline = false;
			}
		}
	}

	/** Liefert die App nach 2,5 s kein Cover, wird es online gesucht (iTunes, ohne Konto). */
	private static void onlineCover(Minecraft mc, MediaBridge.Info info) {
		if (!Settings.MUSIC_ONLINE.bool() || coverLoc != null || info.title().isBlank()) {
			return;
		}
		String key = trackKey;
		byte[] data = onlineBytes;
		if (data != null && key.equals(onlineFor)) {
			onlineBytes = null;
			try {
				NativeImage img = decode(data);
				coverW = img.getWidth();
				coverH = img.getHeight();
				coverLoc = Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "music_cover_" + (coverCounter++));
				mc.getTextureManager().register(coverLoc, new DynamicTexture(() -> "jenoxx_music_cover", img));
				coverOnline = true;
				coverStatus = "loaded from the internet (" + coverW + "x" + coverH + ")";
			} catch (Throwable e) {
				coverStatus = "online cover failed: " + e.getClass().getSimpleName();
			}
			return;
		}
		if (System.currentTimeMillis() - trackSince < 2500 || key.equals(onlineRequested)) {
			return;
		}
		onlineRequested = key;
		coverStatus = "searching online...";
		Thread t = new Thread(() -> {
			try {
				byte[] bytes = findCover(info.title(), info.artist());
				if (bytes == null) {
					coverStatus = "no cover found online";
				} else {
					onlineFor = key;
					onlineBytes = bytes;
				}
			} catch (Exception e) {
				coverStatus = "online search failed (" + e.getClass().getSimpleName() + ")";
			}
		}, "JenoXx-Cover");
		t.setDaemon(true);
		t.start();
	}

	/** Albumbild zu einem Lied suchen (iTunes, ohne Konto); null, wenn es keins gibt. Nicht im Spiel-Thread aufrufen. */
	static byte[] findCover(String title, String artist) throws Exception {
		String term = (artist + " " + title).replaceAll("\\(.*?\\)|\\[.*?\\]", " ").trim();
		var client = java.net.http.HttpClient.newBuilder()
				.connectTimeout(java.time.Duration.ofSeconds(6))
				.followRedirects(java.net.http.HttpClient.Redirect.NORMAL).build();
		String url = "https://itunes.apple.com/search?media=music&entity=song&limit=8&term="
				+ java.net.URLEncoder.encode(term, java.nio.charset.StandardCharsets.UTF_8);
		var req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
				.timeout(java.time.Duration.ofSeconds(8)).header("User-Agent", "JenoXxClient").build();
		String json = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString()).body();
		var results = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("results");
		if (results == null || results.isEmpty()) {
			return null;
		}
		// bester Treffer: gleicher Titel und Saenger vor Remixen und Coverversionen
		com.google.gson.JsonObject best = null;
		int bestScore = -1;
		for (var e : results) {
			var o = e.getAsJsonObject();
			if (!o.has("artworkUrl100") || !o.has("trackName") || !o.has("artistName")) {
				continue;
			}
			String t = o.get("trackName").getAsString(), a = o.get("artistName").getAsString();
			int score = (t.equalsIgnoreCase(title.trim()) ? 4 : 0) + (a.equalsIgnoreCase(artist.trim()) ? 2 : 0)
					+ (!artist.isBlank() && a.toLowerCase(java.util.Locale.ROOT).contains(artist.trim().toLowerCase(java.util.Locale.ROOT)) ? 1 : 0);
			if (score > bestScore) {
				bestScore = score;
				best = o;
			}
		}
		if (best == null) {
			return null;
		}
		String art = best.get("artworkUrl100").getAsString().replace("100x100bb", "200x200bb");
		var imgReq = java.net.http.HttpRequest.newBuilder(java.net.URI.create(art))
				.timeout(java.time.Duration.ofSeconds(8)).build();
		byte[] bytes = client.send(imgReq, java.net.http.HttpResponse.BodyHandlers.ofByteArray()).body();
		return bytes != null && bytes.length > 64 ? bytes : null;
	}

	/** PNG direkt laden; alles andere (JPEG, BMP, GIF) ueber ImageIO nach PNG umwandeln. */
	static NativeImage decode(byte[] data) throws java.io.IOException {
		boolean png = data.length > 8 && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G';
		if (png) {
			return NativeImage.read(data);
		}
		java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
		if (src == null) {
			throw new java.io.IOException("unknown image format");
		}
		java.awt.image.BufferedImage argb = new java.awt.image.BufferedImage(
				src.getWidth(), src.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
		argb.getGraphics().drawImage(src, 0, 0, null);
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(argb, "png", out);
		return NativeImage.read(out.toByteArray());
	}

	/** Statuszeile fuer die Einstellungen des Musik-Moduls. */
	public static String statusLine() {
		if (!MediaBridge.supported()) {
			return "Music overlay needs Windows";
		}
		String err = MediaBridge.error();
		if (!err.isEmpty()) {
			return err;
		}
		return MediaBridge.latest() == null ? "No player found - start some music" : "Cover: " + coverStatus;
	}

	private static void releaseCover(Minecraft mc) {
		if (coverLoc != null) {
			mc.getTextureManager().release(coverLoc);
			coverLoc = null;
		}
		loadedThumb = "";
	}
}
