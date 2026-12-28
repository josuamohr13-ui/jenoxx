package dev.jenoxx.client;

/** Ab 26.1 zeichnet Minecraft das HUD selbst getrennt von der Welt; das HUD-Bild gibt es dort nicht. */
public final class HudPicture {
	private HudPicture() {}

	public static boolean painting() {
		return false;
	}
}
