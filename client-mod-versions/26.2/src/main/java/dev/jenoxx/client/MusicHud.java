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
				// Beispiel fuer Editor und Vorschau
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

		if (Settings.MUSIC_HIDE_PAUSED.bool() && !sample && !info.playing() && mc.gui.screen() == null) {
			hasButtons = false;
			return;
		}
		Card c = new Card();
		c.g = g;
		c.mc = mc;
		c.font = mc.font;
		c.info = info;
		c.sample = sample;
		c.now = System.currentTimeMillis();
		c.title = info.title().isEmpty() ? "Unknown title" : info.title();
		c.artist = Settings.MUSIC_ARTIST.bool() ? info.artist() : "";
		c.cover = Settings.MUSIC_COVER.bool();
		c.controls = Settings.MUSIC_CONTROLS.bool();
		c.width = Settings.MUSIC_WIDTH.get();
		c.color = c.hud.color.argb();
		c.shadow = c.hud.shadow.bool();
		c.pos = info.posMs() + (info.playing() && !sample ? c.now - info.receivedAt() : 0);
		if (info.durMs() > 0) {
			c.pos = Math.min(c.pos, info.durMs());
			c.frac = (float) Math.max(0, Math.min(1, c.pos / (double) info.durMs()));
		}
		if (!sample) {
			trackChanged(mc, info);
			updateCover(mc, info.thumbPath());
			onlineCover(mc, info);
		}
		if (Preview.hud == null) {
			hasButtons = false;
		}
		switch (Settings.MUSIC_STYLE.get()) {
			case 1 -> compact(c);
			case 2 -> vinyl(c);
			case 3 -> bigCover(c);
			case 4 -> colourCard(c);
			case 5 -> waveform(c);
			case 6 -> textOnly(c);
			default -> classic(c);
		}
		HudRenderer.end(g);
	}

	/** Alles, was die Designs zum Zeichnen brauchen. */
	private static final class Card {
		GuiGraphicsExtractor g;
		Minecraft mc;
		Font font;
		final HudSettings hud = Settings.MUSIC_HUD;
		MediaBridge.Info info;
		boolean sample, cover, controls, shadow;
		String title, artist;
		int width, color;
		long now, pos;
		float frac;

		void begin(int w, int h, boolean background) {
			HudRenderer.begin(g, hud, w, h);
			if (background) {
				HudRenderer.background(g, hud, w, h);
			}
		}

		void bar(int x, int y, int w, int h, int back, int front) {
			if (Settings.MUSIC_BAR.bool()) {
				Draw.roundedFill(g, x, y, w, h, h / 2, back);
				int f = Math.round(w * frac);
				if (f > 0) {
					Draw.roundedFill(g, x, y, Math.max(h, f), h, h / 2, front);
				}
			}
		}

		void times(int x, int y, int w, int col) {
			if (Settings.MUSIC_TIME.bool()) {
				String right = info.durMs() > 0 ? fmt(info.durMs()) : "--:--";
				Txt.drawString(g, font, fmt(pos), x, y, col, false);
				Txt.drawString(g, font, right, x + w - font.width(right), y, col, false);
			}
		}

		/** Titel und Kuenstler untereinander. */
		void text(int x, int y, int w, int artistColor) {
			marquee(g, font, title, x, artist.isEmpty() ? y + 3 : y, w, color, shadow, now);
			if (!artist.isEmpty()) {
				marquee(g, font, artist, x, y + 10, w, artistColor, false, now + 700);
			}
		}

		/** Die drei Knoepfe ab (x, y). */
		void buttons(int x, int y, int gap) {
			if (!controls) {
				return;
			}
			boolean live = Preview.hud == null;
			double[] mouse = live && mc.gui.screen() != null ? mouseGui(mc) : null;
			for (int i = 0; i < 3; i++) {
				int lx = x + i * (BTN + gap);
				boolean hover = false;
				if (live) {
					int s = Math.round(BTN * hud.bs), bx = hud.bx + Math.round(lx * hud.bs), by = hud.by + Math.round(y * hud.bs);
					btn[i * 4] = bx;
					btn[i * 4 + 1] = by;
					btn[i * 4 + 2] = s;
					btn[i * 4 + 3] = s;
					hover = mouse != null && mouse[0] >= bx && mouse[0] < bx + s && mouse[1] >= by && mouse[1] < by + s;
					hasButtons = true;
				}
				Draw.roundedFill(g, lx, y, BTN, BTN, 2, hover ? 0x90FFFFFF : 0x40FFFFFF);
				drawIcon(g, i, lx, y, info.playing());
			}
		}

		int buttonsWidth(int gap) {
			return controls ? 3 * BTN + 2 * gap : 0;
		}

		/** Cover mit runden Ecken; ohne Bild eine Note. */
		void picture(int x, int y, int size) {
			Art a = sample || coverLoc == null ? null : art(mc, Math.round(size * hud.scale.get() / 100f * (float) mc.getWindow().getGuiScale()));
			if (a != null && a.round != null) {
				Gfx.blit(g, a.round, x, y, size, size);
			} else {
				Draw.roundedFill(g, x, y, size, size, Math.max(2, size / 7), 0xFF2A2C3A);
				if (size >= 12) {
					Txt.drawString(g, font, "\u266A", x + size / 2 - 3, y + size / 2 - 4, 0xFF8A8D9C, false);
				}
			}
		}
	}

	private static void classic(Card c) {
		int h = 44, textX = c.cover ? 3 + COVER + 5 : 6, btns = c.buttonsWidth(BTN_GAP);
		int textW = c.width - textX - (c.controls ? btns + 6 : 0) - 4;
		c.begin(c.width, h, true);
		if (c.cover) {
			if (!c.sample && coverLoc != null) {
				c.g.blit(RenderPipelines.GUI_TEXTURED, coverLoc, 3, 3, 0f, 0f, COVER, COVER, coverW, coverH, coverW, coverH);
			} else {
				c.g.fill(3, 3, 3 + COVER, 3 + COVER, 0xFF2A2C3A);
				Txt.drawString(c.g, c.font, "\u266A", 3 + COVER / 2 - 3, 3 + COVER / 2 - 4, 0xFF8A8D9C, false);
			}
		}
		marquee(c.g, c.font, c.title, textX, Settings.MUSIC_ARTIST.bool() ? 5 : 7, textW, c.color, c.shadow, c.now);
		if (!c.artist.isEmpty()) {
			marquee(c.g, c.font, c.artist, textX, 15, textW, 0xFFAAAAAA, false, c.now + 700);
		}
		if (Settings.MUSIC_BAR.bool()) {
			c.g.fill(textX, 28, textX + textW, 31, 0x80000000);
			c.g.fill(textX, 28, textX + Math.round(textW * c.frac), 31, Settings.MUSIC_BAR_COLOR.argb());
		}
		c.times(textX, 33, textW, 0xFFBBBBBB);
		c.buttons(c.width - 4 - btns, h / 2 - BTN / 2, BTN_GAP);
	}

	/** Eine schmale Zeile, der Fortschritt laeuft unten entlang. */
	private static void compact(Card c) {
		int h = 22, x = c.cover ? 23 : 7, btns = c.buttonsWidth(1);
		c.begin(c.width, h, true);
		if (c.cover) {
			c.picture(3, 3, 16);
		}
		int w = c.width - x - (c.controls ? btns + 8 : 6);
		String line = c.artist.isEmpty() ? c.title : c.title + "  \u00B7  " + c.artist;
		marquee(c.g, c.font, line, x, 6, w, c.color, c.shadow, c.now);
		c.bar(x, 17, w, 2, 0x50FFFFFF, Settings.MUSIC_BAR_COLOR.argb());
		c.buttons(c.width - btns - 4, 5, 1);
	}

	private static float slide;
	private static float turn;
	private static long slideAt;

	/** Schallplatte, die beim Abspielen aus der Huelle rutscht und sich dreht. */
	private static void vinyl(Card c) {
		float dt = Math.min(100, c.now - slideAt) / 1000f;
		slideAt = c.now;
		slide = Math.max(0, Math.min(1, slide + (c.info.playing() ? dt : -dt) * 2.5f));
		turn = (turn + (c.info.playing() ? dt * 200 : 0)) % 360;
		int h = 48, cs = 40, out = Math.round(18 * slide * (2 - slide)), x = c.cover ? cs + 30 : 8, btns = c.buttonsWidth(BTN_GAP);
		c.begin(c.width, h, true);
		if (c.cover) {
			int cx = 4 + cs / 2 + out + 2, cy = h / 2, r = 18;
			Draw.roundedFill(c.g, cx - r, cy - r, 2 * r, 2 * r, r, 0xFF0C0C0E);
			Draw.roundedOutline(c.g, cx - r + 3, cy - r + 3, 2 * r - 6, 2 * r - 6, r - 3, 0x22FFFFFF);
			Draw.roundedOutline(c.g, cx - r + 6, cy - r + 6, 2 * r - 12, 2 * r - 12, r - 6, 0x1CFFFFFF);
			Gfx.push(c.g);
			Gfx.translate(c.g, cx, cy);
			Gfx.rotate(c.g, turn);
			c.g.fill(-1, -r + 2, 1, -8, 0x30FFFFFF); // Glanz: macht die Drehung sichtbar
			c.g.fill(-1, 8, 1, r - 2, 0x30FFFFFF);
			Draw.roundedFill(c.g, -7, -7, 14, 14, 7, tint(c));
			c.g.fill(-1, -5, 1, -3, 0xB0FFFFFF);
			Gfx.pop(c.g);
			Draw.roundedFill(c.g, cx - 1, cy - 1, 2, 2, 1, 0xFF0C0C0E);
			c.picture(4, 4, cs);
		}
		int w = c.width - x - (c.controls ? btns + 8 : 6);
		c.text(x, 6, w, 0xFFAAAAAA);
		c.bar(x, 30, w, 3, 0x40FFFFFF, Settings.MUSIC_BAR_COLOR.argb());
		c.times(x, 36, w, 0xFFBBBBBB);
		c.buttons(c.width - 5 - btns, h / 2 - BTN / 2, BTN_GAP);
	}

	/** Hochkant mit grossem Cover, wie auf dem Handy. */
	private static void bigCover(Card c) {
		int w = Math.max(96, c.width * 6 / 10), in = w - 12, y = 6;
		boolean bar = Settings.MUSIC_BAR.bool(), time = Settings.MUSIC_TIME.bool();
		int h = 6 + (c.cover ? in + 5 : 0) + (c.artist.isEmpty() ? 14 : 22) + (bar ? 7 : 0) + (time ? 11 : 0) + (c.controls ? BTN + 5 : 0) + 2;
		c.begin(w, h, true);
		if (c.cover) {
			c.picture(6, y, in);
			y += in + 5;
		}
		middle(c, c.title, y, in, c.color, c.shadow, 0);
		y += 10;
		if (!c.artist.isEmpty()) {
			middle(c, c.artist, y, in, 0xFFAAAAAA, false, 700);
			y += 10;
		}
		y += 2;
		if (bar) {
			c.bar(6, y, in, 3, 0x40FFFFFF, Settings.MUSIC_BAR_COLOR.argb());
			y += 7;
		}
		if (time) {
			c.times(6, y, in, 0xFFBBBBBB);
			y += 11;
		}
		c.buttons((w - c.buttonsWidth(8)) / 2, y, 8);
	}

	private static void middle(Card c, String s, int y, int in, int color, boolean shadow, int shift) {
		int tw = c.font.width(s);
		marquee(c.g, c.font, s, 6 + Math.max(0, (in - tw) / 2), y, in, color, shadow, c.now + shift);
	}

	/** Karte in der Farbe des Covers. */
	private static void colourCard(Card c) {
		int h = 52, x = c.cover ? 52 : 10, btns = c.buttonsWidth(BTN_GAP), col = tint(c);
		c.begin(c.width, h, false);
		Ui.gradient(c.g, 0, 0, c.width, h, 10, 0xF0000000 | Ui.argbMix(0xFF000000 | col, 0xFFFFFFFF, 0.06f) & 0xFFFFFF, 0xF0000000 | Ui.argbMix(0xFF000000 | col, 0xFF000000, 0.55f) & 0xFFFFFF);
		Draw.roundedOutline(c.g, 0, 0, c.width, h, 10, 0x38FFFFFF);
		if (c.cover) {
			c.picture(6, 6, 40);
		}
		int w = c.width - x - 10;
		c.text(x, 7, w - (c.controls ? btns + 4 : 0), 0xD0FFFFFF);
		c.buttons(c.width - 8 - btns, 9, BTN_GAP);
		c.bar(x, 31, w, 4, 0x48FFFFFF, 0xFFFFFFFF);
		c.times(x, 38, w, 0xD0FFFFFF);
	}

	/** Der Fortschritt als Wellenform; jedes Lied hat sein eigenes Muster. */
	private static void waveform(Card c) {
		int h = 48, btns = c.buttonsWidth(BTN_GAP), w = c.width - 12, x = 6;
		c.begin(c.width, h, true);
		int tx = c.cover ? 28 : 6;
		if (c.cover) {
			c.picture(6, 5, 18);
		}
		c.text(tx, 5, c.width - tx - 6 - (c.controls ? btns + 4 : 0), 0xFFAAAAAA);
		c.buttons(c.width - 6 - btns, 7, BTN_GAP);
		int side = Settings.MUSIC_TIME.bool() ? 28 : 0, n = (w - 2 * side) / 3, seed = c.title.hashCode() * 31 + c.artist.hashCode();
		int on = Settings.MUSIC_BAR_COLOR.argb();
		for (int i = 0; i < n; i++) {
			int r = seed + i * 0x9E3779B9;
			r ^= r >>> 15;
			r *= 0x85EBCA6B;
			r ^= r >>> 13;
			float v = 0.25f + 0.45f * ((r & 0xFF) / 255f) + 0.3f * Math.abs((float) Math.sin(i * 0.35 + (seed & 7)));
			boolean past = i < n * c.frac;
			if (past && c.info.playing() && i + 1 >= n * c.frac) {
				v = 0.6f + 0.4f * (float) Math.sin(c.now / 90.0); // die Stelle, die gerade laeuft
			}
			int bh = Math.max(2, Math.round(16 * v)), by = 36 - bh / 2;
			c.g.fill(x + side + i * 3, by, x + side + i * 3 + 2, by + bh, past ? on : 0x50FFFFFF);
		}
		c.times(x, 33, w, 0xFFBBBBBB);
	}

	/** Nur Text, ohne Kasten. */
	private static void textOnly(Card c) {
		String line = "\u266A " + (c.artist.isEmpty() ? c.title : c.title + " - " + c.artist);
		int tw = Math.min(c.width, c.font.width(line)), btns = c.buttonsWidth(BTN_GAP);
		String time = Settings.MUSIC_TIME.bool() ? fmt(c.pos) + (c.info.durMs() > 0 ? " / " + fmt(c.info.durMs()) : "") : "";
		int w = Math.max(tw, 60 + btns), h = time.isEmpty() && !c.controls ? 16 : 26;
		c.begin(w, h, false);
		marquee(c.g, c.font, line, 0, 0, w, c.color, c.shadow, c.now);
		c.bar(0, 10, w, 2, 0x60000000, Settings.MUSIC_BAR_COLOR.argb());
		Txt.drawString(c.g, c.font, time, 0, 15, 0xFFCCCCCC, c.shadow);
		c.buttons(w - btns, 14, BTN_GAP);
	}

	// ---- Bilder aus dem Cover ----

	/** Cover mit runden Ecken genau in Bildschirm-Groesse, dazu seine Farbe. */
	private static final class Art {
		byte[] from;
		int size, colour;
		Identifier round;
		volatile int[] pixels;
	}

	private static byte[] coverData;
	private static Art art;

	private static Art art(Minecraft mc, int size) {
		size = Math.max(16, Math.min(384, size));
		byte[] data = coverData;
		if (data == null) {
			return null;
		}
		if (art == null || art.from != data || art.size != size && Preview.hud == null) {
			Art n = new Art();
			n.from = data;
			n.size = size;
			if (art != null && art.from == data) {
				n.colour = art.colour;
			}
			if (art != null && art.round != null) {
				mc.getTextureManager().release(art.round);
			}
			art = n;
			Thread t = new Thread(() -> paint(n), "JenoXx-CoverArt");
			t.setDaemon(true);
			t.start();
		}
		Art a = art;
		int[] px = a.pixels;
		if (px != null) {
			a.pixels = null;
			DynamicTexture t = Gfx.texture(a.size, a.size);
			for (int i = 0; i < px.length; i++) {
				Gfx.pixel(t.getPixels(), i % a.size, i / a.size, px[i]);
			}
			t.upload();
			a.round = Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "music_art_" + (coverCounter++));
			mc.getTextureManager().register(a.round, t);
		}
		return a;
	}

	private static void paint(Art a) {
		try {
			var src = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(a.from));
			if (src == null) {
				return;
			}
			int n = a.size, side = Math.min(src.getWidth(), src.getHeight()), ox = (src.getWidth() - side) / 2, oy = (src.getHeight() - side) / 2;
			var img = new java.awt.image.BufferedImage(n, n, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			var g = img.createGraphics();
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.drawImage(src, 0, 0, n, n, ox, oy, ox + side, oy + side, null);
			g.dispose();
			int[] px = img.getRGB(0, 0, n, n, null, 0, n);
			float r = n * 0.14f;
			double sr = 0, sg = 0, sb = 0, sum = 1e-6;
			for (int i = 0; i < px.length; i++) {
				int x = i % n, y = i / n, p = px[i], pr = p >> 16 & 255, pg = p >> 8 & 255, pb = p & 255;
				int max = Math.max(pr, Math.max(pg, pb)), min = Math.min(pr, Math.min(pg, pb));
				double k = 0.02 + (max - min) / 255.0; // kraeftige Farben zaehlen mehr
				sr += pr * k;
				sg += pg * k;
				sb += pb * k;
				sum += k;
				float dx = Math.max(0, Math.max(r - x - 0.5f, x + 0.5f - (n - r))), dy = Math.max(0, Math.max(r - y - 0.5f, y + 0.5f - (n - r)));
				float cut = Math.max(0, Math.min(1, r + 0.5f - (float) Math.sqrt(dx * dx + dy * dy)));
				px[i] = Math.round((p >>> 24) * cut) << 24 | p & 0xFFFFFF;
			}
			float[] hsb = java.awt.Color.RGBtoHSB((int) (sr / sum), (int) (sg / sum), (int) (sb / sum), null);
			a.colour = 0xFF000000 | java.awt.Color.HSBtoRGB(hsb[0], Math.min(0.75f, hsb[1] * 1.25f), Math.max(0.3f, Math.min(0.62f, hsb[2])));
			a.pixels = px;
		} catch (Throwable e) {
			// ohne Bild bleibt die Note stehen
		}
	}

	/** Farbe des Covers (oder die Balkenfarbe, solange es keins gibt). */
	private static int tint(Card c) {
		if (!c.sample && coverLoc != null && art != null && art.from == coverData && art.colour != 0) {
			return art.colour;
		}
		return 0xFF000000 | Ui.argbMix(0xFF000000 | Settings.MUSIC_BAR_COLOR.argb(), 0xFF101014, 0.45f) & 0xFFFFFF;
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
		if (off < w) {
			Txt.drawString(g, font, text, x - off, y, color, shadow);
		}
		if (off > w + gap - maxW) {
			Txt.drawString(g, font, text, x - off + w + gap, y, color, shadow); // zweite Kopie nur, wenn sie schon zu sehen ist
		}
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
			coverData = data;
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
			coverData = data;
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
		coverData = null;
		if (coverLoc != null) {
			mc.getTextureManager().release(coverLoc);
			coverLoc = null;
		}
		loadedThumb = "";
	}
}
