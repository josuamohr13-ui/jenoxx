package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Stoppuhr-HUD mit Start / Pause / Runde / Reset. */
public final class StopwatchHud {
	private static boolean running = false;
	private static long startedAt = 0;
	private static long accumulated = 0;
	/** Rundenzeiten (Dauer jeder Runde), neueste zuerst. */
	private static final List<Long> LAPS = new ArrayList<>();
	private static long lastLapAt = 0;

	private StopwatchHud() {}

	public static long elapsed() {
		return accumulated + (running ? System.currentTimeMillis() - startedAt : 0);
	}

	public static void toggle() {
		long now = System.currentTimeMillis();
		if (running) {
			accumulated += now - startedAt;
			running = false;
		} else {
			startedAt = now;
			running = true;
		}
	}

	public static void lap() {
		long e = elapsed();
		if (e <= 0) {
			return;
		}
		LAPS.add(0, e - lastLapAt);
		lastLapAt = e;
		while (LAPS.size() > 30) {
			LAPS.remove(LAPS.size() - 1);
		}
	}

	public static void reset() {
		running = false;
		accumulated = 0;
		lastLapAt = 0;
		LAPS.clear();
	}

	static String format(long ms, int precision) {
		long total = Math.max(0, ms);
		long h = total / 3_600_000L;
		long m = (total / 60_000L) % 60;
		long s = (total / 1000L) % 60;
		String base = h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) : String.format(Locale.ROOT, "%02d:%02d", m, s);
		return switch (precision) {
			case 1 -> base + String.format(Locale.ROOT, ".%d", (total % 1000) / 100);
			case 2 -> base + String.format(Locale.ROOT, ".%02d", (total % 1000) / 10);
			default -> base;
		};
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (Settings.SW_HIDE.bool() && !running && accumulated == 0 && !HudEditorScreen.active) {
			return;
		}
		int precision = Settings.SW_PRECISION.get();
		long best = LAPS.size() > 1 && Settings.SW_BEST.bool() ? java.util.Collections.min(LAPS) : -1;
		List<HudRenderer.Line> lines = new ArrayList<>();
		int color = running ? -1 : (accumulated > 0 ? 0xAAAAAA : -1);
		lines.add(new HudRenderer.Line((Settings.SW_LABEL.bool() ? "Stopwatch " : "") + format(elapsed(), precision), color));
		int shown = Math.min(Settings.SW_LAPS.get(), LAPS.size());
		for (int i = 0; i < shown; i++) {
			int number = LAPS.size() - i;
			lines.add(new HudRenderer.Line("Lap " + number + "  " + format(LAPS.get(i), precision), LAPS.get(i) == best ? 0x5DE37A : 0x9FB3D1));
		}
		HudRenderer.drawLines(g, mc, Settings.SW_HUD, lines);
	}

	public static boolean handleClick(double mx, double my, int button) {
		HudSettings h = Settings.SW_HUD;
		if (!Settings.STOPWATCH.enabled || !Settings.SW_CLICK.bool() || !HudRenderer.wasDrawn(h)
				|| mx < h.bx || mx >= h.bx + h.bw || my < h.by || my >= h.by + h.bh) {
			return false;
		}
		if (button == 0) {
			toggle();
			return true;
		}
		if (button == 1) {
			reset();
			return true;
		}
		return false;
	}
}
