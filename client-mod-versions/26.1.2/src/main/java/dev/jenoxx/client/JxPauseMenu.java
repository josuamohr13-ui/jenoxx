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
 * JenoXx-Pausemenue: das normale Esc-Menue im JenoXx-Stil. Oben links Stern + "JenoXx Client", in der Mitte
 * Glas-Knoepfe (alle Aktionen bleiben die von Minecraft, damit Speichern/Verlassen ueberall richtig laufen),
 * dazu ein waehlbarer animierter Hintergrund und zwei kleine Infokarten (Welt/Server und Uhr/Sitzung).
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
		List<Button.OnPress> actions = new ArrayList<>();
		for (Button b : rest) {
			labels.add(new String[]{b.getMessage().getString()});
			Button src = b;
			Button.OnPress op = ((ButtonAccessor) src).jenoxx$getOnPress();
			actions.add(x -> op.onPress(src));
			if (!b.active) {
				actions.set(actions.size() - 1, null);
			}
		}
		labels.add(new String[]{"JenoXx Mods"});
		actions.add(x -> ModMenuScreen.open(null, ModMenuScreen.TAB_MODS, ModIcons.CAT_ALL));
		labels.add(new String[]{"Friends"});
		actions.add(x -> mc.setScreen(new FriendsScreen(screen)));

		int cw = Math.min(width - 40, 244);
		int bh = 22, gap = 6;
		int rows = (labels.size() + 1) / 2;
		int total = bh + 10 + rows * (bh + gap) + 6 + bh;
		int x0 = (width - cw) / 2;
		int y0 = Math.max(46, (height - total) / 2 + 6);

		// Deko zuerst (liegt unter den Knoepfen)
		GlassButton decor = new GlassButton(0, 0, width, height, "", 9, b -> {});
		decor.active = false;
		int panelY = y0 - 14;
		int panelH = total + 28;
		decor.painter = g -> paint(g, mc, width, height, x0 - 14, panelY, cw + 28, panelH);
		list.add(decor);

		Button.OnPress backOp = ((ButtonAccessor) back).jenoxx$getOnPress();
		Button backSrc = back;
		list.add(new GlassButton(x0, y0, cw, bh, back.getMessage().getString(), 1, b -> backOp.onPress(backSrc)));
		int half = (cw - gap) / 2;
		for (int i = 0; i < labels.size(); i++) {
			int bx = x0 + (i % 2) * (half + gap);
			int by = y0 + bh + 10 + (i / 2) * (bh + gap);
			boolean last = i == labels.size() - 1 && labels.size() % 2 == 1;
			Button.OnPress op = actions.get(i);
			GlassButton gb = new GlassButton(bx, by, last ? cw : half, bh, labels.get(i)[0], 4, b -> {
				if (op != null) {
					op.onPress(b);
				}
			});
			gb.active = op != null;
			list.add(gb);
		}
		Button.OnPress quitOp = ((ButtonAccessor) quit).jenoxx$getOnPress();
		Button quitSrc = quit;
		int qy = y0 + bh + 10 + rows * (bh + gap) + 6;
		GlassButton q = new GlassButton(x0, qy, cw, bh, quit.getMessage().getString(), 3, b -> {
			quitOp.onPress(quitSrc);
			if (quitSrc.getMessage() != null && b instanceof GlassButton gb) {
				gb.setLabel(quitSrc.getMessage().getString()); // "Wirklich verlassen?" der Bestaetigung uebernehmen
			}
		});
		q.active = quit.active;
		list.add(q);
	}

	// ---------------- Zeichnen ----------------

	private static void paint(GuiGraphicsExtractor g, Minecraft mc, int w, int h, int px, int py, int pw, int ph) {
		long now = System.currentTimeMillis();
		float t = (now % 600000L) / 1000f;
		float in = Mth.clamp((now - openedAt) / 260f, 0f, 1f);
		in = 1f - (1f - in) * (1f - in);
		background(g, w, h, t, Settings.CL_PAUSE_BG.get(), in);
		Font font = mc.font;
		// Kopf oben links: Stern + JenoXx Client
		ModIcons.draw(g, "logo", 14, 13, 16, Draw.withAlpha(0xFFFFFFFF, in));
		Ui.textScaled(g, font, "JenoXx", Ui.BOLD, 36, 14, Draw.withAlpha(0xFFFFFFFF, in), 1.35f);
		Ui.textScaled(g, font, "Client", Ui.REG, 36 + Ui.width(font, "JenoXx", Ui.BOLD) * 1.35f + 5, 14, Draw.withAlpha(Ui.BLUE_TEXT, in), 1.35f);
		Ui.textScaled(g, font, VERSION + "  ·  Minecraft " + MC, Ui.REG, 37, 30, Draw.withAlpha(0xFF8C939E, in), 0.7f);
		// Glas-Panel hinter den Knoepfen
		int lift = Math.round((1f - in) * 10);
		Ui.shadow(g, px, py + lift, pw, ph, 16);
		Ui.box(g, px, py + lift, pw, ph, 16, Draw.withAlpha(0x8C07090D, in), Draw.withAlpha(0x2EFFFFFF, in));
		Ui.textScaled(g, font, "GAME MENU", Ui.BOLD, px + 14, py + lift - 12, Draw.withAlpha(0xFF9AA1AC, in), 0.7f);
		if (Settings.CL_PAUSE_INFO.bool() && h > 200) {
			cards(g, mc, font, w, h, in);
		}
	}

	/** Zwei kleine Karten unten: links Welt/Server, rechts Uhr und Sitzung. */
	private static void cards(GuiGraphicsExtractor g, Minecraft mc, Font font, int w, int h, float in) {
		int cw = 150, ch = 40, y = h - ch - 26;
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
		card(g, 12, y, cw, ch, in);
		Ui.icon(g, "globe", 22, y + 9, 10, Draw.withAlpha(Ui.BLUE_TEXT, in));
		Ui.textScaled(g, font, "PLAYING ON", Ui.BOLD, 37, y + 10, Draw.withAlpha(0xFF8C939E, in), 0.62f);
		Ui.text(g, font, Ui.fit(font, where, cw - 22), Ui.BOLD, 22, y + 21, Draw.withAlpha(0xFFFFFFFF, in));
		if (!sub.isEmpty()) {
			Ui.textScaled(g, font, Ui.fit(font, sub, (int) ((cw - 22) / 0.7f)), Ui.REG, 22, y + 31, Draw.withAlpha(0xFF9AA1AC, in), 0.7f);
		}
		// rechts: Uhrzeit, Sitzung, FPS
		int rx = w - cw - 12;
		card(g, rx, y, cw, ch, in);
		LocalTime now = LocalTime.now();
		String clock = String.format(Locale.ROOT, "%02d:%02d", now.getHour(), now.getMinute());
		Ui.textScaled(g, font, clock, Ui.BOLD, rx + 10, y + 9, Draw.withAlpha(0xFFFFFFFF, in), 1.6f);
		long min = Math.max(0, (System.currentTimeMillis() - sessionStart) / 60000);
		String session = (min >= 60 ? min / 60 + "h " + min % 60 + "m" : min + "m") + " played";
		Ui.textScaled(g, font, session, Ui.REG, rx + 10, y + 27, Draw.withAlpha(0xFF9AA1AC, in), 0.7f);
		String fps = mc.getFps() + " FPS";
		Ui.textScaled(g, font, fps, Ui.BOLD, rx + cw - 10 - Ui.width(font, fps, Ui.BOLD) * 0.7f, y + 27, Draw.withAlpha(0xFF7CE0A0, in), 0.7f);
	}

	private static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, float in) {
		Ui.box(g, x, y, w, h, 10, Draw.withAlpha(0x8C07090D, in), Draw.withAlpha(0x26FFFFFF, in));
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
