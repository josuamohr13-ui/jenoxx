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
	private static final double[] SPEEDS = new double[10];
	private static int speedIdx;
	private static double lastX = Double.NaN, lastY, lastZ;

	public static double speed() {
		double sum = 0;
		for (double v : SPEEDS) {
			sum += v;
		}
		return sum / SPEEDS.length;
	}

	public static void tick(Minecraft mc) {
		if (mc.player != null) {
			double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
			if (!Double.isNaN(lastX)) {
				double dx = x - lastX, dy = Settings.SP_VERTICAL.bool() ? y - lastY : 0, dz = z - lastZ;
				double v = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0; // Bloecke pro Sekunde
				SPEEDS[speedIdx++ % SPEEDS.length] = v > 200 ? 0 : v;  // Teleport ignorieren
			}
			lastX = x;
			lastY = y;
			lastZ = z;
		} else {
			lastX = Double.NaN;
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
		if (ping < 80) {
			return 0xFF55FF55;
		}
		if (ping < 150) {
			return 0xFFFFFF55;
		}
		if (ping < 300) {
			return 0xFFFFAA00;
		}
		return 0xFFFF5555;
	}

	public static void renderPing(GuiGraphicsExtractor g, Minecraft mc) {
		int p = ping(mc);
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
		double v = speed();
		boolean kmh = Settings.SP_UNIT.get() == 1;
		if (kmh) {
			v *= 3.6;
		}
		String num = String.format(java.util.Locale.ROOT, "%." + Settings.SP_DECIMALS.get() + "f", v);
		String text = num + (kmh ? " km/h" : " b/s");
		HudRenderer.drawLines(g, mc, Settings.SP_HUD, List.of(new HudRenderer.Line(text)));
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
		String text = Settings.UP_LABEL.bool() ? "Online " + t : t;
		HudRenderer.drawLines(g, mc, Settings.UP_HUD, List.of(new HudRenderer.Line(text)));
	}
}
