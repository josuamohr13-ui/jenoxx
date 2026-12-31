package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

/**
 * FPS Boost zusammen mit Sodium: welche Chunks man sieht, rechnet Sodium sonst nach jeder kleinen Kamerabewegung und nach jedem
 * gebauten Chunk neu aus - bei grosser Sichtweite ist das der teuerste Teil eines Bildes. Hier reicht dieselbe Liste fuer
 * wenige Millisekunden, solange man sich kaum gedreht oder bewegt hat. Damit am Rand nichts fehlt, wird etwas breiter gesucht.
 */
public final class TerrainPace {
	private static final long KEEP = 20_000_000L; // 20 ms
	private static final float TURN = 2.5f, WIDER = 0.085f; // Grad, und wie viel breiter gesucht wird (etwa 4.9 Grad)
	private static boolean on, wide, widened, force;
	private static long madeAt;
	private static double x, y, z;
	private static float yaw, pitch;
	private static int spriteTick = -1, tick;
	/** Nur fuer Messungen. */
	static boolean off;
	static int kept, made;

	private TerrainPace() {}

	/** Einmal je Tick. Mit Shadern (eigene Schatten-Liste) bleibt alles, wie es ist. */
	static void tick() {
		tick++;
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

	/** Sodium will neu suchen. true = die Liste von eben reicht noch. */
	public static boolean keep() {
		if (!on || !widened || force || System.nanoTime() - madeAt > KEEP) {
			return false;
		}
		Camera c = Minecraft.getInstance().gameRenderer.getMainCamera();
		var p = c.getPosition();
		if (Math.abs(p.x - x) > 0.4 || Math.abs(p.y - y) > 0.4 || Math.abs(p.z - z) > 0.4
				|| (int) Math.floor(p.x) >> 4 != (int) Math.floor(x) >> 4 || (int) Math.floor(p.y) >> 4 != (int) Math.floor(y) >> 4 || (int) Math.floor(p.z) >> 4 != (int) Math.floor(z) >> 4) {
			return false;
		}
		float turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(c.getYRot() - yaw));
		if (turn > TURN || Math.abs(c.getXRot() - pitch) > TURN) {
			return false;
		}
		kept++;
		return true;
	}

	/** Vor der Suche. */
	public static void begin() {
		wide = on;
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
		return 9.125f + (float) Math.sqrt(dx * dx + dy * dy + dz * dz) * WIDER;
	}
}
