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
 * JenoXx-Pausemenue im Mono-Stil: eine deckende Karte in der Mitte mit Kopf (Logo, Uhrzeit), der hellen Zeile
 * "Zurueck zum Spiel", den uebrigen Zeilen in zwei Spalten, Verlassen und einer Statuszeile. Alle Aktionen bleiben die
 * von Minecraft, damit Speichern/Verlassen ueberall richtig laufen. Dahinter ein waehlbarer animierter Hintergrund.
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

		// Karte in der Mitte: oben Kopf, dann "Zurueck", darunter die Zeilen in zwei Spalten, unten Verlassen + Status
		int n = labels.size();
		boolean info = Settings.CL_PAUSE_INFO.bool();
		int pad = 14;
		int headH = 24;
		int bh = 22, gap = 4;
		int is0 = Math.min(12, bh - 10);
		int padTxt = is0 + 17 + 18;
		int needFull = Math.max(Ui.width(mc.font, back.getMessage().getString(), Ui.BOLD), Ui.width(mc.font, quit.getMessage().getString(), Ui.BOLD)) + padTxt;
		int needRow = 0;
		for (String[] l : labels) {
			needRow = Math.max(needRow, Ui.width(mc.font, l[0], Ui.REG) + padTxt);
		}
		int maxW = width - 24 - pad * 2;
		boolean two = needRow * 2 + gap <= maxW;
		int cw = Math.min(maxW, Math.max(two ? needRow * 2 + gap : needRow, Math.max(needFull, 236)));
		int rows = two ? (n + 1) / 2 : n;
		int statusH = info ? 22 : 0;
		while (bh > 16 && headH + 10 + bh + 8 + rows * (bh + gap) - gap + 8 + bh + statusH + pad * 2 > height - 16) {
			bh -= 2;
			gap = bh >= 20 ? 4 : 3;
		}
		int total = headH + 10 + bh + 8 + rows * (bh + gap) - gap + 8 + bh + statusH;
		int pw = cw + pad * 2;
		int ph = total + pad * 2;
		int px = (width - pw) / 2;
		int py = Math.max(8, (height - ph) / 2);
		int x0 = px + pad;
		int y0 = py + pad + headH + 10;

		// Deko zuerst (liegt unter den Knoepfen)
		GlassButton decor = new GlassButton(0, 0, width, height, "", 9, b -> {});
		decor.active = false;
		int qy = y0 + bh + 8 + rows * (bh + gap) - gap + 8;
		int sy = qy + bh;
		decor.painter = g -> paint(g, mc, width, height, px, py, pw, ph, sy, info);
		list.add(decor);

		Button.OnPress backOp = ((ButtonAccessor) back).jenoxx$getOnPress();
		Button backSrc = back;
		list.add(new GlassButton(x0, y0, cw, bh, "chevron_left|" + back.getMessage().getString(), 11, b -> backOp.onPress(backSrc)));
		int half = (cw - gap) / 2;
		for (int i = 0; i < n; i++) {
			int bx = two ? x0 + (i % 2) * (half + gap) : x0;
			int by = y0 + bh + 8 + (two ? i / 2 : i) * (bh + gap);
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

	private static void paint(GuiGraphicsExtractor g, Minecraft mc, int w, int h, int px, int py, int pw, int ph, int statusY, boolean info) {
		long now = System.currentTimeMillis();
		float t = (now % 600000L) / 1000f;
		float in = Mth.clamp((now - openedAt) / 220f, 0f, 1f);
		in = 1f - (1f - in) * (1f - in);
		background(g, w, h, t, Settings.CL_PAUSE_BG.get(), in);
		Font font = mc.font;
		// deckende Karte mit feinem Rand (rutscht beim Oeffnen leicht hoch)
		int y = py + Math.round((1f - in) * 8);
		Ui.shadow(g, px, y, pw, ph, 6);
		Ui.fill(g, px, y, pw, ph, 6, Ui.fade(Ui.PANEL, in));
		Ui.ring(g, px, y, pw, ph, 6, Ui.fade(Ui.PANEL_RING, in));
		// Kopf: helles Logo-Feld, Name, rechts Uhrzeit
		int lx = px + 14, ly = y + 14;
		Ui.fill(g, lx, ly, 20, 20, 4, Ui.fade(Ui.WHITE, in));
		ModIcons.draw(g, "logo", lx + 4, ly + 4, 12, Ui.fade(Ui.INK, in));
		Ui.text(g, font, "JenoXx", Ui.BOLD, lx + 27, ly + 2, Ui.fade(Ui.TEXT, in));
		Ui.spaced(g, font, "GAME PAUSED", Ui.BOLD, lx + 27, ly + 13, Ui.fade(Ui.MUTE, in), 1f, 0.58f);
		LocalTime lt = LocalTime.now();
		String clock = String.format(Locale.ROOT, "%02d:%02d", lt.getHour(), lt.getMinute());
		int cwid = (int) (Ui.width(font, clock, Ui.BOLD) * 1.4f);
		Ui.textScaled(g, font, clock, Ui.BOLD, px + pw - 14 - cwid, ly + 4, Ui.fade(Ui.TEXT, in), 1.4f);
		Ui.hline(g, px + 14, px + pw - 14, ly + 28, Ui.fade(Ui.LINE, in));
		if (!info) {
			return;
		}
		// Statuszeile: Welt/Server, Spielzeit, FPS, Version
		int sy = statusY + Math.round((1f - in) * 8);
		Ui.hline(g, px + 14, px + pw - 14, sy + 8, Ui.fade(Ui.LINE, in));
		String where;
		if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) {
			where = mc.getSingleplayerServer().getWorldData().getLevelName() + (HostWorld.active() ? " · hosted" : "");
		} else if (mc.getCurrentServer() != null) {
			var me = mc.getConnection() != null && mc.player != null ? mc.getConnection().getPlayerInfo(mc.player.getUUID()) : null;
			where = mc.getCurrentServer().ip + (me != null ? " · " + me.getLatency() + " ms" : "");
		} else {
			where = "Minecraft";
		}
		long min = Math.max(0, (now - sessionStart) / 60000);
		String played = min >= 60 ? min / 60 + "h " + min % 60 + "m" : min + "m";
		String right = played + "  ·  " + mc.getFps() + " FPS";
		float sc = 0.7f;
		int rw = (int) (Ui.width(font, right) * sc);
		int ty = sy + 15;
		Ui.fill(g, px + 14, ty + 1, 4, 4, 1, Ui.fade(Ui.GREEN, in));
		Ui.textScaled(g, font, Ui.fit(font, where, (int) ((pw - 28 - rw - 18) / sc)), Ui.BOLD, px + 22, ty, Ui.fade(Ui.TEXT, in), sc);
		Ui.textScaled(g, font, right, Ui.REG, px + pw - 14 - rw, ty, Ui.fade(Ui.DIM, in), sc);
		// Version unter der Karte
		String ver = "JenoXx " + VERSION + "  ·  Minecraft " + MC;
		Ui.textScaled(g, font, ver, Ui.REG, (w - Ui.width(font, ver) * 0.62f) / 2f, y + ph + 6, Ui.fade(Ui.pick(0x90FFFFFF, 0xFF6A6A70), in), 0.62f);
	}

	/** Animierte Hintergruende (ueber der normalen Unschaerfe). */
	private static void background(GuiGraphicsExtractor g, int w, int h, float t, int kind, float in) {
		if (kind == 0 && Ui.light()) {
			Ui.veil(g, w, h, Math.round(0x50 * in));
			return;
		}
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
