package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.List;

/** Kleine Info-HUDs: Ping und Uptime. */
public final class InfoHuds {
	/** Start des Spiels (Laden der Mod) bzw. Betreten der aktuellen Welt. */
	private static final long GAME_START = System.currentTimeMillis();
	private static long worldStart = 0;
	private static boolean wasInWorld = false;

	private InfoHuds() {}

	// Geschwindigkeit: Mittel ueber die letzten Ticks
	private static final double[] SPEEDS = new double[20];
	private static int speedIdx;
	private static double lastX = Double.NaN, lastY, lastZ;

	public static double speed() {
		double sum = 0;
		int n = Math.max(1, Math.min(SPEEDS.length, Settings.SP_SMOOTH.get()));
		for (int i = 1; i <= n; i++) {
			sum += SPEEDS[Math.floorMod(speedIdx - i, SPEEDS.length)];
		}
		return sum / n;
	}

	private static double topSpeed;
	private static final int[] PINGS = new int[60];
	private static int pingN, pingTick;
	private static long breakAt;

	/** Uhr: nach der eingestellten Spielzeit an eine Pause erinnern. */
	private static void breakReminder(Minecraft mc) {
		int min = Settings.CLOCK.enabled ? Settings.CLOCK_BREAK.get() : 0;
		long now = System.currentTimeMillis();
		if (min == 0 || breakAt == 0) {
			breakAt = now;
		} else if (now - breakAt >= min * 60_000L && mc.player != null) {
			breakAt = now;
			FriendToasts.show("Time for a break", "You have been playing for " + min + " minutes.", "B", FriendToasts.GOLD);
		}
	}

	public static void tick(Minecraft mc) {
		breakReminder(mc);
		if (++pingTick >= 20) {
			pingTick = 0;
			int p = ping(mc);
			if (p >= 0) {
				PINGS[pingN++ % PINGS.length] = p;
			} else {
				pingN = 0;
			}
		}
		if (mc.player != null) {
			double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
			if (!Double.isNaN(lastX)) {
				double dx = x - lastX, dy = Settings.SP_VERTICAL.bool() ? y - lastY : 0, dz = z - lastZ;
				double v = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0; // Bloecke pro Sekunde
				SPEEDS[speedIdx++ % SPEEDS.length] = v > 200 ? 0 : v;  // Teleport ignorieren
				topSpeed = Math.max(topSpeed, speed());
			}
			lastX = x;
			lastY = y;
			lastZ = z;
		} else {
			lastX = Double.NaN;
			topSpeed = 0;
		}
		boolean in = mc.level != null;
		if (in && !wasInWorld) {
			worldStart = System.currentTimeMillis();
		}
		wasInWorld = in;
	}

	/** Ping des eigenen Spielers (-1 = unbekannt, z. B. im Einzelspieler 0). */
	public static int ping(Minecraft mc) {
		if (mc.getConnection() == null || mc.player == null) {
			return -1;
		}
		PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return info == null ? -1 : info.getLatency();
	}

	public static int pingColor(int ping) {
		if (ping < 0) {
			return 0xFFAAAAAA;
		}
		int good = Settings.PING_GOOD.get(), bad = Math.max(good + 1, Settings.PING_BAD.get());
		if (ping < good) {
			return 0xFF55FF55;
		}
		if (ping >= bad) {
			return 0xFFFF5555;
		}
		return ping < good + (bad - good) / 3 ? 0xFFFFFF55 : 0xFFFFAA00;
	}

	public static void renderPing(GuiGraphicsExtractor g, Minecraft mc) {
		if (Settings.PING_HIDE_SP.bool() && mc.hasSingleplayerServer() && !HudEditorScreen.active) {
			return;
		}
		int p = ping(mc);
		int n = Math.min(pingN, PINGS.length);
		if (Settings.PING_SMOOTH.bool() && n > 0 && p >= 0) {
			int sum = 0;
			for (int i = 0; i < n; i++) {
				sum += PINGS[i];
			}
			p = sum / n;
		}
		if (HudEditorScreen.active && p < 0) {
			p = 42;
		}
		String v = p < 0 ? "?" : String.valueOf(p);
		String text = switch (Settings.PING_FORMAT.get()) {
			case 1 -> "Ping: " + v;
			case 2 -> v;
			default -> v + " ms";
		};
		int color = Settings.PING_COLOR.bool() ? pingColor(p) : -1;
		HudRenderer.drawLines(g, mc, Settings.PING_HUD, List.of(new HudRenderer.Line(text, color)));
	}

	public static void renderSpeed(GuiGraphicsExtractor g, Minecraft mc) {
		List<HudRenderer.Line> lines = new java.util.ArrayList<>();
		lines.add(new HudRenderer.Line((Settings.SP_LABEL.bool() ? "Speed: " : "") + speedText(speed())));
		if (Settings.SP_TOP.bool()) {
			lines.add(new HudRenderer.Line("Top: " + speedText(topSpeed), 0xAAAAAA));
		}
		HudRenderer.drawLines(g, mc, Settings.SP_HUD, lines);
	}

	private static String speedText(double v) {
		int unit = Settings.SP_UNIT.get();
		v *= unit == 1 ? 3.6 : unit == 2 ? 2.236936 : 1;
		return String.format(java.util.Locale.ROOT, "%." + Settings.SP_DECIMALS.get() + "f", v) + (unit == 1 ? " km/h" : unit == 2 ? " mph" : " b/s");
	}

	public static String duration(long ms) {
		long s = Math.max(0, ms / 1000);
		long h = s / 3600;
		long m = (s / 60) % 60;
		long sec = s % 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%02d:%02d", m, sec);
	}

	public static void renderUptime(GuiGraphicsExtractor g, Minecraft mc) {
		long since = Settings.UP_MODE.get() == 1 && worldStart > 0 ? worldStart : GAME_START;
		String t = duration(System.currentTimeMillis() - since);
		if (!Settings.UP_SECONDS.bool()) {
			long min = (System.currentTimeMillis() - since) / 60_000L;
			t = min >= 60 ? min / 60 + " h " + min % 60 + " min" : min + " min";
		}
		List<HudRenderer.Line> lines = new java.util.ArrayList<>();
		lines.add(new HudRenderer.Line(Settings.UP_LABEL.bool() ? "Online " + t : t));
		if (Settings.UP_START.bool()) {
			lines.add(new HudRenderer.Line("Since " + new java.text.SimpleDateFormat("HH:mm").format(new java.util.Date(since)), 0xAAAAAA));
		}
		HudRenderer.drawLines(g, mc, Settings.UP_HUD, lines);
	}
}
