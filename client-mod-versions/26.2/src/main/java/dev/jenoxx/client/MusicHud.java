package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.nio.file.Files;
import java.nio.file.Path;

/** Musik-Overlay: Cover, Titel, Fortschrittsbalken und Zurueck / Play-Pause / Weiter. */
public final class MusicHud {
	private static final int COVER = 38;
	private static final int BTN = 12;
	private static final int BTN_GAP = 2;

	private static String loadedThumb = "";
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
	/** Wann zuletzt Musik lief: beim Wechsel zum naechsten Lied kurz stehen bleiben. */
	private static long heardAt;

	private MusicHud() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		MediaBridge.want();
		MediaBridge.Info info = MediaBridge.latest();
		boolean sample = false;
		// im Chat ist es immer da, damit man auf Play druecken kann
		boolean chat = mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
		if (info == null) {
			if (HudEditorScreen.active) {
				// Beispiel fuer Editor und Vorschau
				info = new MediaBridge.Info(4, 83_000, 215_000, "Song title", "Artist name", "sample", "", System.currentTimeMillis());
				sample = true;
			} else if (Settings.MUSIC_HIDE_IDLE.bool() && !chat) {
				hasButtons = false;
				return;
			} else {
				info = new MediaBridge.Info(0, 0, 0, "Nothing playing", "", "", "", System.currentTimeMillis());
				sample = true;
			}
		}

		long clock = System.currentTimeMillis();
		if (!sample && info.playing()) {
			heardAt = clock;
		}
		if (Settings.MUSIC_HIDE_PAUSED.bool() && !sample && !info.playing() && !chat && !HudEditorScreen.active && Preview.hud == null && clock - heardAt > 1200) {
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
		c.data = info.title().equals("Nothing playing") && sample ? null : sample ? CoverArt.sample() : coverData;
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
		c.accent = Settings.MUSIC_TINT.bool() ? bright(tint(c)) : Settings.MUSIC_BAR_COLOR.argb();
		switch (Settings.MUSIC_STYLE.get()) {
			case 1 -> capsule(c);
			case 2 -> poster(c);
			case 3 -> classic(c);
			case 4 -> compact(c);
			case 5 -> vinyl(c);
			case 6 -> bigCover(c);
			case 7 -> colourCard(c);
			case 8 -> waveform(c);
			case 9 -> textOnly(c);
			default -> player(c);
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
		int width, color, accent;
		long now, pos;
		float frac;
		/** Bild-Datei des Covers (Beispiel in Editor und Vorschau); null = keins. */
		byte[] data;

		void begin(int w, int h, boolean background) {
			HudRenderer.begin(g, hud, w, h);
			if (background && !backdrop(w, h, hud.cornerRadius())) {
				HudRenderer.background(g, hud, w, h);
			}
		}

		/** Karte der neuen Designs mit runderen Ecken; r = Vorgabe, die sich mit "Corner radius" mitaendert. */
		void card(int w, int h, int r) {
			HudRenderer.begin(g, hud, w, h);
			r = hud.shape.get() == 0 ? 0 : Math.min(Math.min(w, h) / 2, Math.max(2, r + (hud.radius.get() - 3) * 2));
			if (!backdrop(w, h, r) && hud.background.bool()) {
				Ui.fillRaw(g, 0, 0, w, h, r, hud.backgroundColor());
				Ui.ringRaw(g, 0, 0, w, h, r, hud.border.bool() ? hud.borderColor.argb() : 0x26FFFFFF);
			}
		}

		/** Verschwommenes Cover als Hintergrund; false = aus oder noch keins da. */
		boolean backdrop(int w, int h, int r) {
			Identifier t = Settings.MUSIC_BACK.bool() ? art(w, h, r, CoverArt.BLUR, Settings.MUSIC_BACK_DARK.get()) : null;
			if (t == null) {
				return false;
			}
			Gfx.blit(g, t, 0, 0, w, h);
			Ui.ringRaw(g, 0, 0, w, h, r, hud.border.bool() ? hud.borderColor.argb() : 0x30FFFFFF);
			return true;
		}

		/** Bild aus dem Cover in w x h (HUD-Einheiten), gerechnet in echten Pixeln. */
		Identifier art(int w, int h, int r, int kind, int dark) {
			double px = Ui.pixelScale(g);
			return CoverArt.get(mc, data, (int) Math.round(w * px), (int) Math.round(h * px), (int) Math.round(r * px), kind, dark);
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
			for (int i = 0; controls && i < 3; i++) {
				int lx = x + i * (BTN + gap);
				boolean hover = hit(i, lx, y, BTN);
				Ui.fillRaw(g, lx, y, BTN, BTN, 4, hover ? 0x90FFFFFF : 0x40FFFFFF);
				symbol(i, lx + 1.5f, y + 1.5f, BTN - 3, 0xFFFFFFFF);
			}
		}

		/** Klickflaeche des Knopfs merken (0 zurueck, 1 Play, 2 weiter); true = Maus darueber. */
		boolean hit(int i, int lx, int ly, int size) {
			if (Preview.hud != null) {
				return false;
			}
			int s = Math.round(size * hud.bs), bx = hud.bx + Math.round(lx * hud.bs), by = hud.by + Math.round(ly * hud.bs);
			btn[i * 4] = bx;
			btn[i * 4 + 1] = by;
			btn[i * 4 + 2] = s;
			btn[i * 4 + 3] = s;
			hasButtons = true;
			double[] mouse = mc.gui.screen() != null ? mouseGui(mc) : null;
			return mouse != null && mouse[0] >= bx && mouse[0] < bx + s && mouse[1] >= by && mouse[1] < by + s;
		}

		void symbol(int i, float x, float y, int size, int argb) {
			Identifier t = CoverArt.icon(mc, i == 1 && info.playing() ? 3 : i, (int) Math.round(size * Ui.pixelScale(g)), argb);
			Gfx.push(g);
			Gfx.translate(g, x, y);
			Gfx.blit(g, t, 0, 0, size, size);
			Gfx.pop(g);
		}

		/** Runder Play-Knopf in der Hauptfarbe, Mitte (cx, cy). */
		void play(int cx, int cy, int size) {
			boolean hover = hit(1, cx - size / 2, cy - size / 2, size);
			Ui.fillRaw(g, cx - size / 2, cy - size / 2, size, size, size / 2, hover ? 0xFFFFFFFF : accent);
			int s = size * 6 / 10;
			symbol(1, cx - s / 2f, cy - s / 2f, s, 0xFF101014);
		}

		/** Zurueck oder Weiter ohne Kasten, Mitte (cx, cy). */
		void skip(int i, int cx, int cy, int size) {
			boolean hover = hit(i, cx - size / 2, cy - size / 2, size);
			symbol(i, cx - size / 2f, cy - size / 2f, size, hover ? 0xFFFFFFFF : 0xD8FFFFFF);
		}

		/** Balken mit Knopf an der Stelle, die gerade laeuft. */
		void slider(int x, int cy, int w) {
			if (Settings.MUSIC_BAR.bool()) {
				int at = Math.round((w - 6) * frac);
				Ui.fillRaw(g, x, cy - 1, w, 3, 1, 0x50FFFFFF);
				Ui.fillRaw(g, x, cy - 1, at + 3, 3, 1, accent);
				Ui.fillRaw(g, x + at, cy - 3, 7, 7, 3, 0xFFFFFFFF);
			}
		}

		int buttonsWidth(int gap) {
			return controls ? 3 * BTN + 2 * gap : 0;
		}

		/** Cover mit runden Ecken; ohne Bild eine Note. */
		void picture(int x, int y, int size) {
			picture(x, y, size, Math.max(2, size / 7));
		}

		void picture(int x, int y, int size, int r) {
			Identifier t = art(size, size, r, CoverArt.PLAIN, 0);
			if (t != null) {
				Gfx.blit(g, t, x, y, size, size);
			} else {
				Ui.fillRaw(g, x, y, size, size, r, 0xFF2A2C3A);
				if (size >= 12) {
					Txt.drawString(g, font, "\u266A", x + size / 2 - 3, y + size / 2 - 4, 0xFF8A8D9C, false);
				}
			}
		}
	}

	/** Karte wie ein kleiner Musikspieler: Cover, runder Play-Knopf und eine Leiste mit den Zeiten daneben. */
	private static void player(Card c) {
		boolean low = Settings.MUSIC_BAR.bool() || Settings.MUSIC_TIME.bool();
		int w = c.width, h = low ? 70 : 56, x = c.cover ? 57 : 11, tw = w - x - 9;
		c.card(w, h, 12);
		if (c.cover) {
			c.picture(8, 8, 40, 7);
		}
		int ty = c.controls ? 9 : 16;
		marquee(c.g, c.font, c.title, x, c.artist.isEmpty() ? ty + 4 : ty, tw, c.color, c.shadow, c.now);
		if (!c.artist.isEmpty()) {
			marquee(c.g, c.font, c.artist, x, ty + 11, tw, 0xFFB9BCC6, false, c.now + 700);
		}
		if (c.controls) {
			int cx = x + tw / 2 - 2;
			c.skip(0, cx - 25, 39, 12);
			c.play(cx, 39, 18);
			c.skip(2, cx + 25, 39, 12);
		}
		if (low) {
			int l = 9, r = w - 9;
			if (Settings.MUSIC_TIME.bool()) {
				String right = c.info.durMs() > 0 ? fmt(c.info.durMs()) : "--:--";
				Txt.drawString(c.g, c.font, fmt(c.pos), l, 56, 0xFFC8CBD4, false);
				Txt.drawString(c.g, c.font, right, r - c.font.width(right), 56, 0xFFC8CBD4, false);
				l += Math.max(26, c.font.width(fmt(c.pos)) + 6);
				r -= c.font.width(right) + 6;
			}
			c.slider(l, 59, r - l);
		}
	}

	private static final int RING = 56;

	/** Kapsel: rundes Cover, um das der Fortschritt als Ring laeuft. */
	private static void capsule(Card c) {
		int w = c.width, h = 40, x = c.cover ? 43 : 16, right = c.controls ? 50 : 14;
		c.card(w, h, 20);
		if (c.cover) {
			c.picture(6, 6, 28, 14);
			if (Settings.MUSIC_BAR.bool()) {
				for (int i = 0; i < RING; i++) {
					boolean on = i < RING * c.frac;
					Gfx.push(c.g);
					Gfx.translate(c.g, 20, 20);
					Gfx.rotate(c.g, i * 360f / RING);
					Gfx.scale(c.g, 0.5f);
					c.g.fill(-2, -35, 2, on ? -31 : -32, on ? c.accent : 0x40FFFFFF);
					Gfx.pop(c.g);
				}
			}
		}
		int tw = w - x - right;
		marquee(c.g, c.font, c.title, x, 10, tw, c.color, c.shadow, c.now);
		String low = Settings.MUSIC_TIME.bool() ? fmt(c.pos) + (c.info.durMs() > 0 ? " / " + fmt(c.info.durMs()) : "") : "";
		low = c.artist.isEmpty() ? low : low.isEmpty() ? c.artist : c.artist + "  \u00B7  " + low;
		marquee(c.g, c.font, low, x, 22, tw, 0xFFB9BCC6, false, c.now + 700);
		if (c.controls) {
			c.play(w - 34, 20, 18);
			c.skip(2, w - 15, 20, 11);
		}
	}

	/** Das Cover ist die ganze Karte, der Text steht unten darauf. */
	private static void poster(Card c) {
		int n = Math.max(96, c.width * 6 / 10), r = c.hud.shape.get() == 0 ? 0 : 14 + (c.hud.radius.get() - 3) * 2;
		HudRenderer.begin(c.g, c.hud, n, n);
		Identifier t = c.art(n, n, r, CoverArt.POSTER, 0);
		if (t != null) {
			Gfx.blit(c.g, t, 0, 0, n, n);
		} else {
			Ui.gradient(c.g, 0, 0, n, n, r, 0xFF3A3D4C, 0xFF15161C);
			Txt.drawString(c.g, c.font, "\u266A", n / 2 - 3, n / 3, 0xFF8A8D9C, false);
		}
		Ui.ringRaw(c.g, 0, 0, n, n, r, c.hud.border.bool() ? c.hud.borderColor.argb() : 0x38FFFFFF);
		int in = n - 18, y = n - 11;
		if (Settings.MUSIC_BAR.bool()) {
			c.bar(9, y, in, 3, 0x50FFFFFF, c.accent);
			y -= 4;
		} else {
			y += 2;
		}
		// Knoepfe nur, wenn man sie auch anklicken kann - beim Spielen bleibt das Bild frei
		boolean keys = c.controls && (net.minecraft.client.Minecraft.getInstance().gui.screen() != null || Preview.hud != null);
		if (Settings.MUSIC_TIME.bool()) {
			y -= 8;
			c.times(9, y, in, 0xFFC8CBD4);
			y -= 2;
		}
		if (!c.artist.isEmpty()) {
			y -= 9;
			marquee(c.g, c.font, c.artist, 9, y, in, 0xFFD5D7DE, false, c.now + 700);
		}
		y -= 10;
		marquee(c.g, c.font, c.title, 9, y, in, c.color, c.shadow, c.now);
		if (keys) {
			int cy = Math.max(14, y / 2 + 2);
			c.skip(0, n / 2 - 27, cy, 14);
			c.play(n / 2, cy, 22);
			c.skip(2, n / 2 + 27, cy, 14);
		}
	}

	private static void classic(Card c) {
		int h = 44, textX = c.cover ? 3 + COVER + 5 : 6, btns = c.buttonsWidth(BTN_GAP);
		int textW = c.width - textX - (c.controls ? btns + 6 : 0) - 4;
		c.begin(c.width, h, true);
		if (c.cover) {
			c.picture(3, 3, COVER, 2);
		}
		marquee(c.g, c.font, c.title, textX, Settings.MUSIC_ARTIST.bool() ? 5 : 7, textW, c.color, c.shadow, c.now);
		if (!c.artist.isEmpty()) {
			marquee(c.g, c.font, c.artist, textX, 15, textW, 0xFFAAAAAA, false, c.now + 700);
		}
		if (Settings.MUSIC_BAR.bool()) {
			c.g.fill(textX, 28, textX + textW, 31, 0x80000000);
			c.g.fill(textX, 28, textX + Math.round(textW * c.frac), 31, c.accent);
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
		c.bar(x, 17, w, 2, 0x50FFFFFF, c.accent);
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
		c.bar(x, 30, w, 3, 0x40FFFFFF, c.accent);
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
			c.bar(6, y, in, 3, 0x40FFFFFF, c.accent);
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
		HudRenderer.begin(c.g, c.hud, c.width, h);
		if (!c.backdrop(c.width, h, 10)) {
			Ui.gradient(c.g, 0, 0, c.width, h, 10, 0xF0000000 | Ui.argbMix(0xFF000000 | col, 0xFFFFFFFF, 0.06f) & 0xFFFFFF, 0xF0000000 | Ui.argbMix(0xFF000000 | col, 0xFF000000, 0.55f) & 0xFFFFFF);
			Draw.roundedOutline(c.g, 0, 0, c.width, h, 10, 0x38FFFFFF);
		}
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
		int on = c.accent;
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

	/** Nur Text, ohne Kasten (mit "Cover als Hintergrund" auf einer Karte). */
	private static void textOnly(Card c) {
		String line = "\u266A " + (c.artist.isEmpty() ? c.title : c.title + " - " + c.artist);
		int tw = Math.min(c.width, c.font.width(line)), btns = c.buttonsWidth(BTN_GAP);
		String time = Settings.MUSIC_TIME.bool() ? fmt(c.pos) + (c.info.durMs() > 0 ? " / " + fmt(c.info.durMs()) : "") : "";
		int w = Math.max(tw, 60 + btns), h = time.isEmpty() && !c.controls ? 16 : 26;
		int p = Settings.MUSIC_BACK.bool() && c.data != null ? 6 : 0;
		HudRenderer.begin(c.g, c.hud, w + 2 * p, h + 2 * p);
		if (p > 0) {
			c.backdrop(w + 2 * p, h + 2 * p, 8);
		}
		marquee(c.g, c.font, line, p, p, w, c.color, c.shadow, c.now);
		c.bar(p, p + 10, w, 2, 0x60000000, c.accent);
		Txt.drawString(c.g, c.font, time, p, p + 15, 0xFFCCCCCC, c.shadow);
		c.buttons(p + w - btns, p + 14, BTN_GAP);
	}

	private static byte[] coverData;

	/** Helle, gut sichtbare Fassung einer Farbe (fuer Balken und Play-Knopf). */
	private static int bright(int c) {
		float[] h = Draw.rgbToHsl(c);
		return 0xFF000000 | Draw.hslToRgb(h[0], Math.min(0.9f, h[1] * 1.15f), Math.max(0.68f, h[2]));
	}

	/** Farbe des Covers (oder die Balkenfarbe, solange es keins gibt). */
	private static int tint(Card c) {
		int col = CoverArt.colour(c.data);
		return col != 0 ? col : 0xFF000000 | Ui.argbMix(0xFF000000 | Settings.MUSIC_BAR_COLOR.argb(), 0xFF101014, 0.45f) & 0xFFFFFF;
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
			if (coverData == null && !coverStatus.startsWith("search") && !coverStatus.startsWith("no cover")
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
			coverStatus = "loaded";
			try {
				Files.deleteIfExists(p);
			} catch (Exception ignored) {
				// egal
			}
		} catch (Throwable e) {
			coverStatus = "failed: " + e.getClass().getSimpleName() + " - see config/jenoxx-media/media.log";
			JenoXxClient.LOGGER.warn("Cover konnte nicht geladen werden", e);
			coverData = null;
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
		if (!Settings.MUSIC_ONLINE.bool() || coverData != null || info.title().isBlank()) {
			return;
		}
		String key = trackKey;
		byte[] data = onlineBytes;
		if (data != null && key.equals(onlineFor)) {
			onlineBytes = null;
			coverData = data;
			coverOnline = true;
			coverStatus = "loaded from the internet";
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
			return "Music overlay does not work on this system";
		}
		String err = MediaBridge.error();
		if (!err.isEmpty()) {
			return err;
		}
		return MediaBridge.latest() == null ? "No player found - start some music" : "Cover: " + coverStatus;
	}

	private static void releaseCover(Minecraft mc) {
		CoverArt.forget(mc, coverData);
		coverData = null;
		loadedThumb = "";
	}
}
