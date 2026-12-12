package dev.jenoxx.client;

import dev.jenoxx.client.mixin.ButtonAccessor;
import dev.jenoxx.client.mixin.PauseScreenAccessor;
import dev.jenoxx.client.mixin.ScreenTitleAccessor;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * JenoXx-Pausemenue im Onyx-Stil: links eine hohe Leiste aus schwarzem Glas mit Logo und Menue-Zeilen (Symbol + Text,
 * alle Aktionen bleiben die von Minecraft, damit Speichern/Verlassen ueberall richtig laufen), rechts unten zwei
 * gestapelte Infokarten (Uhr/Sitzung und Welt/Server), dahinter ein waehlbarer animierter Hintergrund.
 */
public final class JxPauseMenu {
	private JxPauseMenu() {}

	public static final String[] BACKGROUNDS = {"Blur only", "Aurora", "Night sky", "Sunset", "Ocean"};

	private static long openedAt;
	private static long sessionStart;
	private static Object sessionLevel;

	private static final String VERSION = FabricLoader.getInstance().getModContainer("jenoxxclient")
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
	private static final String MC = FabricLoader.getInstance().getModContainer("minecraft")
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");

	/** Jeder Tick: Beginn der Sitzung merken (neue Welt / neuer Server). */
	public static void tick(Minecraft mc) {
		if (mc.level != sessionLevel) {
			sessionLevel = mc.level;
			sessionStart = System.currentTimeMillis();
		}
	}

	private static String key(AbstractWidget w) {
		return w.getMessage().getContents() instanceof TranslatableContents tc ? tc.getKey() : "";
	}

	/** Von ScreenEvents.AFTER_INIT (nach Host-Knopf und Disconnect-Bestaetigung). */
	public static void onInit(Minecraft mc, Screen screen, int width, int height) {
		if (!Settings.CL_PAUSE.bool() || !(screen instanceof PauseScreen ps)) {
			return;
		}
		List<AbstractWidget> list = Screens.getWidgets(screen);
		List<Button> vanilla = new ArrayList<>();
		for (AbstractWidget w : list) {
			if (w instanceof Button b && w.visible) {
				vanilla.add(b);
			}
		}
		if (vanilla.size() < 2) {
			return;
		}
		Button quit = ((PauseScreenAccessor) ps).jenoxx$disconnectButton();
		Button back = null;
		List<Button> rest = new ArrayList<>();
		for (Button b : vanilla) {
			String k = key(b);
			if (k.equals("menu.returnToGame") && back == null) {
				back = b;
			} else if (b == quit || k.equals("menu.sendFeedback") || k.equals("menu.reportBugs")) {
				// Feedback/Bugs (Links zu Mojang) fallen weg; Verlassen kommt nach unten
			} else {
				rest.add(b);
			}
		}
		if (back == null) {
			back = vanilla.get(0);
			rest.remove(back);
		}
		if (quit == null) {
			quit = vanilla.get(vanilla.size() - 1);
			rest.remove(quit);
		}
		list.clear();
		((ScreenTitleAccessor) screen).jenoxx$setTitle(Component.empty());
		openedAt = System.currentTimeMillis();

		// eigene Knoepfe: JenoXx-Menue und Freunde
		List<String[]> labels = new ArrayList<>();
		List<String> icons = new ArrayList<>();
		List<Button.OnPress> actions = new ArrayList<>();
		for (Button b : rest) {
			labels.add(new String[]{b.getMessage().getString()});
			icons.add(iconFor(key(b), b.getMessage().getString()));
			Button src = b;
			Button.OnPress op = ((ButtonAccessor) src).jenoxx$getOnPress();
			actions.add(x -> op.onPress(src));
			if (!b.active) {
				actions.set(actions.size() - 1, null);
			}
		}
		labels.add(new String[]{"JenoXx Mods"});
		icons.add("grid");
		actions.add(x -> ModMenuScreen.open(null, ModMenuScreen.TAB_MODS, ModIcons.CAT_ALL));
		labels.add(new String[]{"Friends"});
		icons.add("friends");
		actions.add(x -> mc.setScreen(new FriendsScreen(screen)));

		// Leiste links: eine Spalte, wenn alles passt, sonst zwei (kleine Fenster)
		int n = labels.size();
		int top = 58;
		int room = height - top - 30;
		// groessere Zeilen: erst 24 hoch probieren, dann kleiner; reicht es einspaltig nicht, zwei Spalten
		int bh = 24, gap = 5;
		while (bh > 18 && bh + 12 + n * (bh + gap) + 8 + bh > room) {
			bh -= 2;
			gap = bh >= 22 ? 5 : 4;
		}
		boolean two = bh + 12 + n * (bh + gap) + 8 + bh > room;
		if (two) {
			bh = 22;
			gap = 4;
			int r2 = (n + 1) / 2;
			while (bh > 18 && bh + 12 + r2 * (bh + gap) + 8 + bh > room) {
				bh -= 2;
			}
		}
		int rows = two ? (n + 1) / 2 : n;
		// Breite nach dem laengsten Text, damit nichts abgeschnitten wird (Symbol + Abstaende + Platz fuer den Pfeil)
		int is = Math.min(12, bh - 10);
		// Zurueck/Verlassen gehen immer ueber die ganze Breite, die anderen Zeilen evtl. nur ueber eine halbe
		int pad = is + 17 + 18;
		int needFull = Math.max(Ui.width(mc.font, back.getMessage().getString(), Ui.BOLD), Ui.width(mc.font, quit.getMessage().getString(), Ui.BOLD)) + pad;
		int needRow = 0;
		for (String[] l : labels) {
			needRow = Math.max(needRow, Ui.width(mc.font, l[0], Ui.REG) + pad);
		}
		int railW = two ? Math.min(width - 24, Math.max(196, Math.max(needRow * 2 + gap, needFull) + 32))
				: Mth.clamp(Math.max((int) (width * 0.2f), Math.max(needRow, needFull) + 32), 164, Math.max(164, width / 2));
		int cw = railW - 32;
		int x0 = 8 + 16;
		int total = bh + 12 + rows * (bh + gap) + 8 + bh;
		int y0 = Math.max(top + 12, top + (height - top - 24 - total) / 2 + 8);

		// Deko zuerst (liegt unter den Knoepfen)
		GlassButton decor = new GlassButton(0, 0, width, height, "", 9, b -> {});
		decor.active = false;
		int ry0 = y0;
		int ryEnd = y0 + bh + 12 + rows * (bh + gap) + 8 + bh;
		decor.painter = g -> paint(g, mc, width, height, 8, 8, railW, height - 16, ry0, ryEnd);
		list.add(decor);

		Button.OnPress backOp = ((ButtonAccessor) back).jenoxx$getOnPress();
		Button backSrc = back;
		list.add(new GlassButton(x0, y0, cw, bh, "chevron_left|" + back.getMessage().getString(), 11, b -> backOp.onPress(backSrc)));
		int half = (cw - gap) / 2;
		for (int i = 0; i < n; i++) {
			int bx = two ? x0 + (i % 2) * (half + gap) : x0;
			int by = y0 + bh + 12 + (two ? i / 2 : i) * (bh + gap);
			boolean last = two && i == n - 1 && n % 2 == 1;
			Button.OnPress op = actions.get(i);
			GlassButton gb = new GlassButton(bx, by, two && !last ? half : cw, bh, icons.get(i) + "|" + labels.get(i)[0], 10, b -> {
				if (op != null) {
					op.onPress(b);
				}
			});
			gb.active = op != null;
			list.add(gb);
		}
		Button.OnPress quitOp = ((ButtonAccessor) quit).jenoxx$getOnPress();
		Button quitSrc = quit;
		int qy = y0 + bh + 12 + rows * (bh + gap) + 8;
		GlassButton q = new GlassButton(x0, qy, cw, bh, "close|" + quit.getMessage().getString(), 12, b -> {
			quitOp.onPress(quitSrc);
			if (quitSrc.getMessage() != null && b instanceof GlassButton gb) {
				gb.setLabel("close|" + quitSrc.getMessage().getString()); // "Wirklich verlassen?" der Bestaetigung uebernehmen
			}
		});
		q.active = quit.active;
		list.add(q);
	}

	/** Symbol einer Menue-Zeile nach dem Uebersetzungs-Schluessel (oder Text) des Minecraft-Knopfs. */
	private static String iconFor(String key, String text) {
		return switch (key) {
			case "gui.advancements" -> "star";
			case "gui.stats" -> "list";
			case "menu.options" -> "gear";
			case "menu.shareToLan" -> "globe";
			case "menu.playerReporting" -> "dots";
			case "menu.server_links" -> "share";
			default -> text.contains("World") || text.contains("Welt") ? "globe" : "dot";
		};
	}

	// ---------------- Zeichnen ----------------

	private static void paint(GuiGraphicsExtractor g, Minecraft mc, int w, int h, int px, int py, int pw, int ph, int buttonsY, int buttonsEnd) {
		long now = System.currentTimeMillis();
		float t = (now % 600000L) / 1000f;
		float in = Mth.clamp((now - openedAt) / 260f, 0f, 1f);
		in = 1f - (1f - in) * (1f - in);
		background(g, w, h, t, Settings.CL_PAUSE_BG.get(), in);
		Font font = mc.font;
		// Glas-Leiste links (gleitet beim Oeffnen leicht herein)
		int slide = Math.round((1f - in) * -10);
		int rx = px + slide;
		Ui.shadow(g, rx, py, pw, ph, 18);
		Ui.fill(g, rx, py, pw, ph, 18, Ui.fade(Ui.GLASS, in));
		g.enableScissor(rx + 1, py + 1, rx + pw - 1, py + ph - 1);
		Ui.glow(g, rx + 30, py + 10, 120, Ui.blue(Math.round(0x22 * in)));
		g.disableScissor();
		Ui.frost(g, rx, py, pw, ph, 18, in);
		// Kopf: Logo in runder Scheibe + JenoXx Client
		int lx = rx + 16, ly = py + 14;
		Ui.box(g, lx, ly, 24, 24, 12, Ui.fade(0x18FFFFFF, in), Ui.fade(0x2CFFFFFF, in));
		ModIcons.draw(g, "logo", lx + 5, ly + 5, 14, Ui.fade(0xFFFFFFFF, in));
		Ui.textScaled(g, font, "JenoXx", Ui.BOLD, lx + 31, ly + 2, Ui.fade(0xFFFFFFFF, in), 1.15f);
		Ui.textScaled(g, font, "Client", Ui.REG, lx + 31 + Ui.width(font, "JenoXx", Ui.BOLD) * 1.15f + 4, ly + 2, Ui.fade(Ui.BLUE_TEXT, in), 1.15f);
		Ui.textScaled(g, font, Ui.fit(font, VERSION + "  ·  " + MC, (int) ((pw - 60) / 0.62f)), Ui.REG, lx + 31, ly + 14.5f, Ui.fade(0xFF7A7A84, in), 0.62f);
		g.fill(rx + 16, ly + 32, rx + pw - 16, ly + 33, Ui.fade(0x14FFFFFF, in));
		Ui.textScaled(g, font, "GAME MENU", Ui.BOLD, rx + 17, buttonsY - 11, Ui.fade(0xFF7A7A84, in), 0.62f);
		// unten in der Leiste: kleiner Hinweis "ESC to resume" (nur wenn Platz ist)
		int hy = py + ph - 22;
		if (hy > buttonsEnd + 8) {
			Ui.fill(g, rx + 16, hy + 1, 24, 11, 4, Ui.fade(0x50000000, in));
			Ui.box(g, rx + 16, hy, 24, 11, 4, Ui.fade(0x16FFFFFF, in), Ui.fade(0x2AFFFFFF, in));
			Ui.textScaled(g, font, "ESC", Ui.BOLD, rx + 20.5f, hy + 2.8f, Ui.fade(0xFFA1A1AA, in), 0.6f);
			Ui.textScaled(g, font, "to resume", Ui.REG, rx + 45, hy + 2.6f, Ui.fade(0xFF6B6B76, in), 0.66f);
		}
		// Infokarten nur, wenn sie die Leiste nicht ueberdecken
		if (Settings.CL_PAUSE_INFO.bool() && h > 200 && px + pw + 12 <= w - 156 - 14) {
			cards(g, mc, font, w, h, in);
		}
	}

	/** Zwei gestapelte Karten rechts unten: oben Uhr und Sitzung, darunter Welt/Server. */
	private static void cards(GuiGraphicsExtractor g, Minecraft mc, Font font, int w, int h, float in) {
		int cw = 156, ch = 40;
		int rx = w - cw - 14;
		int y = h - ch - 14;
		int yc = y - ch - 6;
		// links: wo spielst du?
		String where;
		String sub;
		if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) {
			where = mc.getSingleplayerServer().getWorldData().getLevelName();
			sub = HostWorld.active() ? "Singleplayer · hosted for friends" : "Singleplayer";
		} else if (mc.getCurrentServer() != null) {
			where = mc.getCurrentServer().ip;
			int players = mc.getConnection() != null ? mc.getConnection().getOnlinePlayers().size() : 0;
			var me = mc.getConnection() != null && mc.player != null ? mc.getConnection().getPlayerInfo(mc.player.getUUID()) : null;
			sub = players + (players == 1 ? " player" : " players") + (me != null ? " · " + me.getLatency() + " ms" : "");
		} else {
			where = "Minecraft";
			sub = "";
		}
		// unten: wo spielst du? (Symbol in einer Kachel)
		card(g, rx, y, cw, ch, in);
		Ui.box(g, rx + 9, y + 9, 22, 22, 7, Ui.blue(Math.round(0x30 * in)), Ui.blue(Math.round(0x70 * in)));
		Ui.icon(g, "globe", rx + 15, y + 15, 10, Ui.fade(Ui.BLUE_TEXT, in));
		Ui.textScaled(g, font, "PLAYING ON", Ui.BOLD, rx + 38, y + 8, Ui.fade(0xFF7A7A84, in), 0.58f);
		Ui.text(g, font, Ui.fit(font, where, cw - 46), Ui.BOLD, rx + 38, y + 16, Ui.fade(0xFFFFFFFF, in));
		if (!sub.isEmpty()) {
			Ui.textScaled(g, font, Ui.fit(font, sub, (int) ((cw - 46) / 0.66f)), Ui.REG, rx + 38, y + 27.5f, Ui.fade(0xFF9A9AA2, in), 0.66f);
		}
		// oben: Uhrzeit, Sitzung, FPS
		card(g, rx, yc, cw, ch, in);
		LocalTime now = LocalTime.now();
		String clock = String.format(Locale.ROOT, "%02d:%02d", now.getHour(), now.getMinute());
		Ui.textScaled(g, font, clock, Ui.BOLD, rx + 11, yc + 9, Ui.fade(0xFFFFFFFF, in), 1.6f);
		long min = Math.max(0, (System.currentTimeMillis() - sessionStart) / 60000);
		String session = (min >= 60 ? min / 60 + "h " + min % 60 + "m" : min + "m") + " played";
		Ui.textScaled(g, font, session, Ui.REG, rx + 11, yc + 27, Ui.fade(0xFF9A9AA2, in), 0.7f);
		String fps = mc.getFps() + " FPS";
		int fw = (int) (Ui.width(font, fps, Ui.BOLD) * 0.66f) + 10;
		Ui.box(g, rx + cw - 10 - fw, yc + 10, fw, 11, 5, Ui.fade(0x2622B567, in), Ui.fade(0x6022B567, in));
		Ui.textScaled(g, font, fps, Ui.BOLD, rx + cw - 5 - fw, yc + 12.6f, Ui.fade(0xFF6EE7A0, in), 0.66f);
	}

	private static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, float in) {
		Ui.shadow(g, x, y, w, h, 12);
		Ui.fill(g, x, y, w, h, 12, Ui.fade(Ui.GLASS, in));
		Ui.frost(g, x, y, w, h, 12, in);
	}

	/** Animierte Hintergruende (ueber der normalen Unschaerfe). */
	private static void background(GuiGraphicsExtractor g, int w, int h, float t, int kind, float in) {
		if (kind == 0) {
			g.fillGradient(0, 0, w, h, (Math.round(0x30 * in) << 24) | 0x05070C, (Math.round(0x70 * in) << 24) | 0x05070C);
			return;
		}
		int top, bottom;
		int[] bands;
		switch (kind) {
			case 1 -> { top = 0x061024; bottom = 0x02060E; bands = new int[]{0x2EE6A0, 0x3D8BFF, 0x9B5CFF}; }
			case 3 -> { top = 0x2A0F3A; bottom = 0x120614; bands = new int[]{0xFF8A3D, 0xFF4F7A, 0xFFC857}; }
			case 4 -> { top = 0x02283A; bottom = 0x010E18; bands = new int[]{0x22D3EE, 0x3D8BFF, 0x14B8A6}; }
			default -> { top = 0x050816; bottom = 0x0B1030; bands = null; }
		}
		g.fillGradient(0, 0, w, h, (Math.round(0xD8 * in) << 24) | top, (Math.round(0xE8 * in) << 24) | bottom);
		if (bands == null) {
			// Sternenhimmel: feste Sterne, die sanft funkeln
			for (int i = 0; i < 140; i++) {
				int hx = Mth.murmurHash3Mixer(i * 2 + 1), hy = Mth.murmurHash3Mixer(i * 2 + 7919);
				int sx = Math.floorMod(hx, Math.max(1, w));
				int sy = Math.floorMod(hy, Math.max(1, h * 3 / 4));
				float tw = 0.45f + 0.55f * (0.5f + 0.5f * Mth.sin(t * (0.8f + i % 5 * 0.3f) + i));
				int sa = Math.round(tw * (i % 9 == 0 ? 255 : 170) * in);
				int s = i % 11 == 0 ? 2 : 1;
				g.fill(sx, sy, sx + s, sy + s, (sa << 24) | 0xFFFFFF);
			}
			g.fillGradient(0, h * 2 / 3, w, h, 0, (Math.round(0x60 * in) << 24) | 0x3D2B7A);
			return;
		}
		// Polarlicht-Baender: Wellen aus schmalen Streifen mit weichem Verlauf
		int step = 3;
		for (int b = 0; b < bands.length; b++) {
			float speed = 0.25f + b * 0.11f;
			float base = h * (0.28f + b * 0.12f);
			for (int x = 0; x < w; x += step) {
				float wave = Mth.sin(x * 0.011f + t * speed + b * 1.7f) * 18 + Mth.sin(x * 0.027f - t * speed * 1.4f + b) * 9;
				int cy = Math.round(base + wave);
				int len = 60 + Math.round(24 * Mth.sin(x * 0.02f + t * 0.5f + b));
				float pulse = 0.55f + 0.45f * Mth.sin(x * 0.006f + t * 0.35f + b * 2.1f);
				int ca = Math.round(0x58 * pulse * in);
				g.fillGradient(x, cy - len, x + step, cy, 0, (ca << 24) | bands[b]);
				g.fillGradient(x, cy, x + step, cy + len / 3, (ca << 24) | bands[b], 0);
			}
		}
		g.fillGradient(0, h - h / 4, w, h, 0, (Math.round(0x90 * in) << 24) | bottom);
	}
}
