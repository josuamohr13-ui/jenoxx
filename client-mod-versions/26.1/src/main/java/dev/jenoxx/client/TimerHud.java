package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Timer-HUD: Countdown mit Start / Pause / Reset. */
public final class TimerHud {
	private static boolean running = false;
	private static long endAt = 0;
	/** Restzeit in ms, solange der Timer nicht laeuft; -1 = volle Dauer aus den Einstellungen. */
	private static long remaining = -1;
	private static long doneAt = 0;

	private TimerHud() {}

	public static long duration() {
		long s = (Settings.TIMER_HOURS.get() * 60L + Settings.TIMER_MINUTES.get()) * 60L + Settings.TIMER_SECONDS.get();
		return Math.max(1, s) * 1000L;
	}

	public static long remainingNow() {
		if (running) {
			return Math.max(0, endAt - System.currentTimeMillis());
		}
		return remaining < 0 ? duration() : remaining;
	}

	public static boolean isRunning() {
		return running;
	}

	public static void toggle() {
		long now = System.currentTimeMillis();
		if (running) {
			remaining = Math.max(0, endAt - now);
			running = false;
		} else {
			long r = (remaining <= 0) ? duration() : remaining;
			endAt = now + r;
			running = true;
			doneAt = 0;
		}
	}

	public static void reset() {
		running = false;
		remaining = -1;
		doneAt = 0;
	}

	/** Jeden Tick: erkennt, wenn der Timer abgelaufen ist (laeuft auch bei ausgeschaltetem HUD weiter). */
	public static void tick(Minecraft mc) {
		if (!running || System.currentTimeMillis() < endAt) {
			return;
		}
		running = false;
		remaining = 0;
		doneAt = System.currentTimeMillis();
		int mode = Settings.TIMER_DONE.get();
		if (mc.player != null && mode <= 1) {
			mc.player.sendOverlayMessage(Component.literal("Timer finished!"));
		}
		if (mode == 0) {
			mc.getSoundManager().play(switch (Settings.TIMER_SOUND.get()) {
				case 1 -> SimpleSoundInstance.forUI(SoundEvents.BELL_BLOCK, 1F);
				case 2 -> SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1F);
				case 3 -> SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 1F);
				default -> SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.2F);
			});
		}
		if (Settings.TIMER_REPEAT.bool()) {
			endAt = System.currentTimeMillis() + duration();
			running = true;
			remaining = -1;
		}
	}

	static String format(long ms) {
		long total = (ms + 999) / 1000; // aufrunden: 0:00 erst, wenn wirklich fertig
		long h = total / 3600;
		long m = (total / 60) % 60;
		long s = total % 60;
		return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) : String.format(Locale.ROOT, "%02d:%02d", m, s);
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		long rem = remainingNow();
		boolean finished = !running && remaining == 0 && doneAt > 0;
		List<HudRenderer.Line> lines = new ArrayList<>();
		String time = format(rem);
		int color = -1;
		if (finished && Settings.TIMER_FLASH.bool() && System.currentTimeMillis() - doneAt < 6000) {
			color = ((System.currentTimeMillis() / 300) % 2 == 0) ? 0xFF5555 : 0xFFFFFF;
		} else if (finished) {
			color = 0xFF5555;
		} else if (running && rem <= Settings.TIMER_WARN.get() * 1000L) {
			color = 0xFFAA00;
		}
		lines.add(new HudRenderer.Line((Settings.TIMER_LABEL.bool() ? "Timer " : "") + time, color));
		if (finished) {
			lines.add(new HudRenderer.Line("Finished!", 0xFF5555));
		} else if (!running && remaining > 0) {
			lines.add(new HudRenderer.Line("Paused", 0xAAAAAA));
		}
		HudRenderer.drawLines(g, mc, Settings.TIMER_HUD, lines);
	}

	/** Klick auf das HUD (nur wenn ein Bildschirm mit freier Maus offen ist). true = Klick verbraucht. */
	public static boolean handleClick(double mx, double my, int button) {
		HudSettings h = Settings.TIMER_HUD;
		if (!Settings.TIMER.enabled || !Settings.TIMER_CLICK.bool() || !HudRenderer.wasDrawn(h)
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
