package dev.jenoxx.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Verteilt das Zeichnen aller HUD-Module. */
public final class HudOverlay {
	private static long windowStart = System.nanoTime();
	private static int frames = 0;
	private static int fps = 0;

	/** FPS der letzten 30 Sekunden (fuer Durchschnitt und Tiefstwert). */
	private static final int[] HISTORY = new int[30];
	private static int historyN;
	/** Ganzes JenoXx-HUD per Taste ausgeblendet. */
	private static boolean hidden;

	private HudOverlay() {}

	public static void toggleHidden() {
		hidden = !hidden;
	}

	private static boolean hiddenNow(Minecraft mc) {
		if (HudEditorScreen.active) {
			return false;
		}
		return hidden || (Settings.CL_HUD_CHAT.bool() && mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)
				|| (Settings.CL_HUD_F3.bool() && System.currentTimeMillis() - Hooks.f3At < 150);
	}

	/** Taste: Koordinaten in die Zwischenablage. */
	public static void copyCoords() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			String s = mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ();
			mc.keyboardHandler.setClipboard(s);
			mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("Copied: " + s), false);
		}
	}

	private static int fpsStat(boolean lowest) {
		int n = Math.min(historyN, HISTORY.length);
		if (n == 0) {
			return fps;
		}
		int sum = 0, min = Integer.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			sum += HISTORY[i];
			min = Math.min(min, HISTORY[i]);
		}
		return lowest ? min : sum / n;
	}

	/** Eigener FPS-Zaehler (zaehlt gerenderte HUD-Frames pro Sekunde). */
	private static void countFrame() {
		FpsCheck.frame();
		frames++;
		long now = System.nanoTime();
		if (now - windowStart >= 1_000_000_000L) {
			fps = frames;
			HISTORY[historyN++ % HISTORY.length] = fps;
			if (historyN > 1_000_000) {
				historyN = HISTORY.length;
			}
			frames = 0;
			windowStart = now;
		}
	}

	public static void render(GuiGraphicsExtractor g, DeltaTracker tickCounter) {
		// HUD nie umfaerben (heller Menue-Modus gilt nur fuer Menues)
		Ui.hud = true;
		try {
			render0(g, tickCounter);
		} finally {
			Ui.hud = false;
		}
	}

	static int fps() {
		return fps;
	}

	/** Was auch dann in jedem Frame laeuft, wenn das HUD als Bild wiederverwendet wird ({@link HudPicture}). */
	static void everyFrame(GuiGraphicsExtractor g) {
		countFrame();
		Minecraft mc = Minecraft.getInstance();
		if (Settings.MOTION_BLUR.enabled) {
			MotionBlur.render(g, mc);
		} else {
			MotionBlur.reset();
		}
		Pings.frame(mc);
		SkillPractice.frame(mc);
	}

	/** Wegpunkte und Schilder, die an der Welt kleben: immer in jedem Frame, sonst zittern sie beim Umschauen. */
	static void labels(GuiGraphicsExtractor g, DeltaTracker tickCounter) {
		WorldLabels.render(g, Minecraft.getInstance(), tickCounter.getGameTimeDeltaPartialTick(true));
	}

	private static void render0(GuiGraphicsExtractor g, DeltaTracker tickCounter) {
		HudRenderer.frame++;
		Minecraft mc = Minecraft.getInstance();
		if (!HudPicture.painting()) {
			everyFrame(g);
		}
		if (mc.gui.hud.isHidden() || mc.player == null || mc.gui.screen() instanceof EmoteWheelScreen) {
			return;
		}
		if (hiddenNow(mc)) {
			if (!HudPicture.painting()) {
				labels(g, tickCounter);
			}
			FriendToasts.render(g);
			return;
		}
		LocalPlayer p = mc.player;
		if (Settings.LOW_HP.enabled) {
			ExtraMods.renderHealth(g, mc);
		}

		modules(g, mc, p, tickCounter.getGameTimeDeltaPartialTick(true));
		if (!HudPicture.painting()) {
			labels(g, tickCounter);
		}
		FriendToasts.render(g);
	}

	static void tv(GuiGraphicsExtractor g, Minecraft mc) {
		boolean hud = Ui.hud;
		Ui.hud = true;
		try {
			if (!hiddenNow(mc)) {
				Tv.hud(g, mc);
			}
		} finally {
			Ui.hud = hud;
		}
	}

	/** Nur dieses eine HUD zeichnen (Vorschau in den Einstellungen). */
	static void only(GuiGraphicsExtractor g, ClientModule m) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		List<ClientModule> off = new ArrayList<>();
		boolean was = m.enabled, hud = Ui.hud;
		for (ClientModule o : ClientModule.ALL) {
			if (o != m && o.enabled) {
				o.enabled = false;
				off.add(o);
			}
		}
		m.enabled = true;
		Ui.hud = true;
		try {
			modules(g, mc, mc.player, 1f);
		} finally {
			Ui.hud = hud;
			m.enabled = was;
			for (ClientModule o : off) {
				o.enabled = true;
			}
		}
	}

	/** FPS der letzten Sekunden, die neueste zuletzt. */
	static int[] fpsHistory() {
		int n = Math.min(historyN, HISTORY.length);
		int[] out = new int[n];
		for (int i = 0; i < n; i++) {
			out[i] = HISTORY[Math.floorMod(historyN - n + i, HISTORY.length)];
		}
		return out;
	}

	private static void modules(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer p, float partialTick) {
		if (Settings.FPS.enabled) {
			String text = Settings.FPS_STYLE.get() == 0 ? fps + " FPS" : "FPS: " + fps;
			if (Settings.FPS_FRAMETIME.bool() && fps > 0) {
				text += String.format(Locale.ROOT, " (%.1f ms)", 1000f / fps);
			}
			int color = -1;
			if (Settings.FPS_COLOR.bool()) {
				color = fps >= Settings.FPS_GOOD.get() ? 0x55FF55 : fps >= Settings.FPS_BAD.get() ? 0xFFAA00 : 0xFF5555;
			}
			List<HudRenderer.Line> lines = new ArrayList<>();
			lines.add(new HudRenderer.Line(text, color));
			int extra = Settings.FPS_EXTRA.get();
			if (extra == 1 || extra == 3) {
				lines.add(new HudRenderer.Line("Avg " + fpsStat(false)));
			}
			if (extra >= 2) {
				lines.add(new HudRenderer.Line("Low " + fpsStat(true)));
			}
			HudRenderer.drawLines(g, mc, Settings.FPS_HUD, lines);
		}

		if (Settings.COORDINATES.enabled && !Streamer.hideCoords()) {
			HudRenderer.drawLines(g, mc, Settings.COORD_HUD, HudRenderer.cached(Settings.COORD_HUD, () -> {
			int d = Settings.COORD_DECIMALS.get();
			String f = "%." + d + "f";
			List<HudRenderer.Line> lines = new ArrayList<>();
			if (Settings.COORD_LAYOUT.get() == 0) {
				lines.add(new HudRenderer.Line(String.format(Locale.ROOT,
						(Settings.COORD_LABELS.bool() ? "XYZ: " : "") + f + " / " + f + " / " + f, p.getX(), p.getY(), p.getZ())));
			} else {
				lines.add(new HudRenderer.Line(String.format(Locale.ROOT, (Settings.COORD_LABELS.bool() ? "X: " : "") + f, p.getX())));
				lines.add(new HudRenderer.Line(String.format(Locale.ROOT, (Settings.COORD_LABELS.bool() ? "Y: " : "") + f, p.getY())));
				lines.add(new HudRenderer.Line(String.format(Locale.ROOT, (Settings.COORD_LABELS.bool() ? "Z: " : "") + f, p.getZ())));
			}
			if (Settings.COORD_OTHER.bool() && mc.level != null) {
				boolean nether = mc.level.dimension() == net.minecraft.world.level.Level.NETHER;
				if (nether || mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
					double k = nether ? 8 : 0.125;
					lines.add(new HudRenderer.Line((nether ? "Overworld: " : "Nether: ") + Mth.floor(p.getX() * k) + " / " + Mth.floor(p.getZ() * k),
							nether ? 0x8CE99A : 0xFF8F7A));
				}
			}
			if (Settings.COORD_CHUNK.bool()) {
				lines.add(new HudRenderer.Line("Chunk: " + (p.getBlockX() >> 4) + " / " + (p.getBlockZ() >> 4)
						+ " (" + (p.getBlockX() & 15) + " " + (p.getBlockZ() & 15) + ")"));
			}
			if (Settings.COORD_BIOME.bool() && mc.level != null) {
				String biome = mc.level.getBiome(p.blockPosition()).unwrapKey()
						.map(k -> k.identifier().getPath()).orElse("unknown").replace('_', ' ');
				lines.add(new HudRenderer.Line("Biome: " + biome));
			}
			return lines;
			}));
		}

		Settings.DIR_HUD.plain = Settings.DIR_STYLE.get() == 1;
		if (Settings.DIRECTION.enabled && Settings.DIR_STYLE.get() == 0) {
			CompassHud.render(g, mc, p, partialTick);
		} else if (Settings.DIRECTION.enabled) {
			String dir = p.getDirection().getName();
			dir = Character.toUpperCase(dir.charAt(0)) + dir.substring(1);
			String text = "Facing: " + dir;
			if (Settings.DIR_AXIS.bool() && p.getDirection().getAxis().isHorizontal()) {
				text += " (" + (p.getDirection().getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? "+" : "-")
						+ p.getDirection().getAxis().getName().toUpperCase(Locale.ROOT) + ")";
			}
			if (Settings.DIR_DEGREES.bool()) {
				text += String.format(Locale.ROOT, " (%.0f)", Mth.wrapDegrees(p.getYRot()));
			}
			HudRenderer.drawLines(g, mc, Settings.DIR_HUD, List.of(new HudRenderer.Line(text)));
		}

		if (Settings.CLOCK.enabled) {
			renderClock(g, mc);
		}
		if (Settings.TIMER.enabled) {
			TimerHud.render(g, mc);
		}
		if (Settings.STOPWATCH.enabled) {
			StopwatchHud.render(g, mc);
		}
		if (Settings.POTION.enabled) {
			PotionHud.render(g, mc);
		}
		if (Settings.VANILLA_POTIONS.enabled) {
			VanillaPotions.renderHud(g, mc);
		}
		if (Settings.ARMOR_STATUS.enabled) {
			ArmorStatusHud.render(g, mc);
		}
		if (Settings.SERVER_IP.enabled && !Streamer.hideIp()) {
			ServerIpHud.render(g, mc);
		}
		if (Settings.MUSIC.enabled) {
			MusicHud.render(g, mc);
		}
		if (Settings.KEYSTROKES.enabled) {
			Keystrokes.render(g, mc);
		}
		if (Settings.TV.enabled && !HudPicture.painting()) {
			Tv.hud(g, mc);
		}
		if (Settings.TEXT_BOX.enabled) {
			BoxHud.render(g, mc);
		}
		if (Settings.ITEM_COUNTER.enabled) {
			ItemCounterHud.render(g, mc);
		}
		if (Settings.AFK.enabled) {
			AfkTimer.render(g, mc);
		}
		if (Settings.DAY_COUNTER.enabled) {
			DayCounterHud.render(g, mc);
		}
		if (Settings.HORSE_STATS.enabled) {
			HorseStats.render(g, mc);
		}
		if (Settings.HEIGHT_LIMIT.enabled) {
			HeightLimitHud.render(g, mc);
		}
		if (Settings.CALCULATOR.enabled && Settings.CALC_SHOW_HUD.bool()) {
			Calculator.renderHud(g, mc);
		}
		if (Settings.SPEED.enabled) {
			InfoHuds.renderSpeed(g, mc);
		}
		if (Settings.TODO.enabled) {
			ToDo.render(g, mc);
		}
		if (Settings.PING.enabled) {
			InfoHuds.renderPing(g, mc);
		}
		if (Settings.MEMORY.enabled) {
			ExtraMods.renderMemory(g, mc);
		}
		if (Settings.DURABILITY.enabled) {
			ExtraMods.renderDurability(g, mc);
		}
		if (Settings.COMBO.enabled) {
			ExtraMods.renderCombo(g, mc);
		}
		NewMods.render(g, mc);
		if (Settings.UPTIME.enabled) {
			InfoHuds.renderUptime(g, mc);
		}
		if (Settings.LYRICS.enabled) {
			LyricsHud.render(g, mc);
		}
		if (Settings.CPS.enabled) {
			Clicks.render(g, mc);
		}
		if (Settings.MOUSE_TRACKER.enabled) {
			MouseTracker.render(g, mc);
		}
		if (Settings.SCOREBOARD.enabled && !Settings.SB_HIDE.bool()) {
			ScoreboardHud.render(g, mc);
		}
		if (Settings.INVENTORY.enabled && Settings.INV_HUD.bool()) {
			InventoryTools.renderHud(g, mc);
		}
		if (Settings.INVENTORY.enabled && Settings.INV_LOCK.bool()) {
			InventoryTools.renderHotbarLocks(g, mc);
		}
		if (Settings.TOGGLE_SNEAK.enabled) {
			ToggleSprint.renderStatus(g, mc);
		}
		if (Settings.ARMOR_HUD.enabled) {
			ArmorHud.render(g, mc);
		}
		if (Settings.STREAMER.enabled) {
			Streamer.render(g, mc);
		}
		JxHuds.render(g, mc);
		if (Preview.hud == null) {
			ChatWindows.renderHud(g, mc);
		}
	}

	private static void renderClock(GuiGraphicsExtractor g, Minecraft mc) {
		HudRenderer.drawLines(g, mc, Settings.CLOCK_HUD, HudRenderer.cached(Settings.CLOCK_HUD, () -> clockLines(mc)));
	}

	private static List<HudRenderer.Line> clockLines(Minecraft mc) {
		boolean h12 = Settings.CLOCK_FORMAT.get() == 1;
		boolean sec = Settings.CLOCK_SECONDS.bool();
		String pattern = (h12 ? "hh:mm" : "HH:mm") + (sec ? ":ss" : "") + (h12 ? " a" : "");
		List<HudRenderer.Line> lines = new ArrayList<>();
		lines.add(new HudRenderer.Line(LocalTime.now().format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))));

		if (Settings.CLOCK_WEEKDAY.bool()) {
			lines.add(new HudRenderer.Line(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))));
		}
		if (Settings.CLOCK_DATE.bool()) {
			String dp = switch (Settings.CLOCK_DATE_FORMAT.get()) {
				case 1 -> "MM/dd/yyyy";
				case 2 -> "yyyy-MM-dd";
				default -> "dd.MM.yyyy";
			};
			lines.add(new HudRenderer.Line(LocalDate.now().format(DateTimeFormatter.ofPattern(dp, Locale.ENGLISH))));
		}
		if (Settings.CLOCK_GAME.bool() && mc.level != null) {
			long t = mc.level.getOverworldClockTime() % 24000L;
			lines.add(new HudRenderer.Line("Game: " + Settings.formatDayTime((int) t)));
		}
		return lines;
	}
}
