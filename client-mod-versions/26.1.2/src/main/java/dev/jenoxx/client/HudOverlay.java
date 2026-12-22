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

	private HudOverlay() {}

	/** Eigener FPS-Zaehler (zaehlt gerenderte HUD-Frames pro Sekunde). */
	private static void countFrame() {
		frames++;
		long now = System.nanoTime();
		if (now - windowStart >= 1_000_000_000L) {
			fps = frames;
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

	private static void render0(GuiGraphicsExtractor g, DeltaTracker tickCounter) {
		countFrame();
		HudRenderer.frame++;
		Minecraft mc = Minecraft.getInstance();
		if (Settings.MOTION_BLUR.enabled) {
			MotionBlur.render(g, mc);
		} else {
			MotionBlur.reset();
		}
		Pings.frame(mc);
		if (mc.options.hideGui || mc.player == null || mc.screen instanceof EmoteWheelScreen) {
			return;
		}
		LocalPlayer p = mc.player;
		if (Settings.LOW_HP.enabled) {
			ExtraMods.renderHealth(g, mc);
		}

		if (Settings.FPS.enabled) {
			String text = Settings.FPS_STYLE.get() == 0 ? fps + " FPS" : "FPS: " + fps;
			if (Settings.FPS_FRAMETIME.bool() && fps > 0) {
				text += String.format(Locale.ROOT, " (%.1f ms)", 1000f / fps);
			}
			int color = -1;
			if (Settings.FPS_COLOR.bool()) {
				color = fps >= 60 ? 0x55FF55 : fps >= 30 ? 0xFFAA00 : 0xFF5555;
			}
			HudRenderer.drawLines(g, mc, Settings.FPS_HUD, List.of(new HudRenderer.Line(text, color)));
		}

		if (Settings.COORDINATES.enabled && !Streamer.hideCoords()) {
			int d = Settings.COORD_DECIMALS.get();
			String f = "%." + d + "f";
			List<HudRenderer.Line> lines = new ArrayList<>();
			if (Settings.COORD_LAYOUT.get() == 0) {
				lines.add(new HudRenderer.Line(String.format(Locale.ROOT,
						"XYZ: " + f + " / " + f + " / " + f, p.getX(), p.getY(), p.getZ())));
			} else {
				lines.add(new HudRenderer.Line(String.format(Locale.ROOT, "X: " + f, p.getX())));
				lines.add(new HudRenderer.Line(String.format(Locale.ROOT, "Y: " + f, p.getY())));
				lines.add(new HudRenderer.Line(String.format(Locale.ROOT, "Z: " + f, p.getZ())));
			}
			if (Settings.COORD_BIOME.bool() && mc.level != null) {
				String biome = mc.level.getBiome(p.blockPosition()).unwrapKey()
						.map(k -> k.identifier().getPath()).orElse("unknown").replace('_', ' ');
				lines.add(new HudRenderer.Line("Biome: " + biome));
			}
			HudRenderer.drawLines(g, mc, Settings.COORD_HUD, lines);
		}

		if (Settings.DIRECTION.enabled && Settings.DIR_STYLE.get() == 0) {
			CompassHud.render(g, mc, p, tickCounter.getGameTimeDeltaPartialTick(true));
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
		if (Settings.ITEM_COUNTER.enabled) {
			ItemCounterHud.render(g, mc);
		}
		if (Settings.DAY_COUNTER.enabled) {
			DayCounterHud.render(g, mc);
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
		WorldLabels.render(g, mc, tickCounter.getGameTimeDeltaPartialTick(true));
		FriendToasts.render(g);
	}

	private static void renderClock(GuiGraphicsExtractor g, Minecraft mc) {
		boolean h12 = Settings.CLOCK_FORMAT.get() == 1;
		boolean sec = Settings.CLOCK_SECONDS.bool();
		String pattern = (h12 ? "hh:mm" : "HH:mm") + (sec ? ":ss" : "") + (h12 ? " a" : "");
		List<HudRenderer.Line> lines = new ArrayList<>();
		lines.add(new HudRenderer.Line(LocalTime.now().format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))));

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
		HudRenderer.drawLines(g, mc, Settings.CLOCK_HUD, lines);
	}
}
