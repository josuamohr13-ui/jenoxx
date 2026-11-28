package dev.jenoxx.client;

/** Farb-Helfer (in Minecraft ab 1.21.2 als net.minecraft.util.ARGB vorhanden). */
public final class Argb {
	private Argb() {}

	public static int color(int a, int r, int g, int b) {
		return (a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF);
	}

	/** NativeImage in 1.21.1 speichert ABGR; der Rest der Mod rechnet mit ARGB. */
	public static int fromAbgr(int abgr) {
		return (abgr & 0xFF00FF00) | (abgr & 0xFF) << 16 | (abgr >> 16 & 0xFF);
	}

	public static int toAbgr(int argb) {
		return fromAbgr(argb);
	}

	public static int white(float alpha) {
		return color(Math.round(alpha * 255f), 255, 255, 255);
	}
}
