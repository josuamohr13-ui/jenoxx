package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

/**
 * FPS Boost zusammen mit Sodium: welche Chunks man sieht, rechnet Sodium sonst nach jeder kleinen Kamerabewegung und nach jedem
 * gebauten Chunk neu aus - bei grosser Sichtweite ist das der teuerste Teil eines Bildes. Hier reicht dieselbe Liste fuer
 * wenige Millisekunden (je teurer die Suche, desto laenger), solange man sich kaum gedreht oder bewegt hat. Damit am Rand nichts fehlt, wird etwas breiter gesucht.
 */
public final class TerrainPace {
	/** Zwischen 20 und 50 ms: die Suche darf hoechstens etwa ein Zehntel der Zeit brauchen. */
	static long least = 20_000_000L, most = 50_000_000L;
	private static long keep = least, begunAt;
	static float move = 0.9f, turnMost = 3.5f;
	private static final float WIDER = 0.085f; // Grad, und wie viel breiter gesucht wird (etwa 4.9 Grad)
	static boolean mapOn;
	private static boolean on, wide, widened, force;
	private static long madeAt;
	private static double x, y, z;
	private static float yaw, pitch;
	private static long mapAt;
	private static int spriteTick = -1, tick;
	/** Nur fuer Messungen. */
	static boolean off;
	static int kept, made;

	private TerrainPace() {}

	/** Einmal je Tick. Mit Shadern (eigene Schatten-Liste) bleibt alles, wie es ist. */
	static void tick() {
		tick++;
		mapOn = Settings.FPS_BOOST.enabled && Settings.FB_TERRAIN.bool() && !off;
		String s = JxHuds.shader();
		on = Settings.FPS_BOOST.enabled && Settings.FB_TERRAIN.bool() && !off && (s == null || s.isEmpty());
	}

	/** Bewegte Texturen wechseln nur einmal je Tick: oefter muss Sodium die sichtbaren nicht zusammensuchen. */
	public static boolean spritesDone() {
		if (!on) {
			return false;
		}
		if (spriteTick == tick) {
			return true;
		}
		spriteTick = tick;
		return false;
	}

	/** Weltkarte von Xaero: sie arbeitet nach der Uhr, 125 mal je Sekunde reicht also genauso wie in jedem Bild. */
	public static boolean mapDone() {
		if (!mapOn || Minecraft.getInstance().screen != null) {
			return false;
		}
		long now = System.nanoTime();
		if (now - mapAt < 16_000_000L) {
			return true;
		}
		mapAt = now;
		return false;
	}

	/** Sodium will neu suchen. true = die Liste von eben reicht noch. */
	public static boolean keep() {
		if (!on || !widened || force || System.nanoTime() - madeAt > keep) {
			return false;
		}
		Camera c = Minecraft.getInstance().gameRenderer.getMainCamera();
		var p = c.getPosition();
		if (Math.abs(p.x - x) > move || Math.abs(p.y - y) > move || Math.abs(p.z - z) > move
				|| (int) Math.floor(p.x) >> 4 != (int) Math.floor(x) >> 4 || (int) Math.floor(p.y) >> 4 != (int) Math.floor(y) >> 4 || (int) Math.floor(p.z) >> 4 != (int) Math.floor(z) >> 4) {
			return false;
		}
		float turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(c.getYRot() - yaw));
		if (turn > turnMost || Math.abs(c.getXRot() - pitch) > turnMost) {
			return false;
		}
		kept++;
		return true;
	}

	/** Vor der Suche. */
	public static void begin() {
		wide = on;
		begunAt = System.nanoTime();
		widened = false;
	}

	/** Nach der Suche: Kamera merken. */
	public static void end() {
		wide = false;
		force = false;
		made++;
		Camera c = Minecraft.getInstance().gameRenderer.getMainCamera();
		var p = c.getPosition();
		x = p.x;
		y = p.y;
		z = p.z;
		yaw = c.getYRot();
		pitch = c.getXRot();
		madeAt = System.nanoTime();
		keep = Math.max(least, Math.min(most, (madeAt - begunAt) * 10));
	}

	/** Ein Chunk ist weg: die alte Liste darf nicht weiter benutzt werden. */
	public static void gone() {
		force = true;
	}

	/** Halbe Kantenlaenge, mit der ein Chunk-Abschnitt in dieser Entfernung geprueft wird; 0 = nicht breiter suchen. */
	public static float reach(float dx, float dy, float dz) {
		if (!wide) {
			return 0;
		}
		widened = true;
		return 9.625f + (float) Math.sqrt(dx * dx + dy * dy + dz * dz) * WIDER;
	}
}
