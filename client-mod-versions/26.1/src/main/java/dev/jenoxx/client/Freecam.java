package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Freecam: die Kamera fliegt frei (durch Waende), der Spieler bleibt stehen. Steuerung mit den normalen Laufen-
 * Tasten, Springen = hoch, Schleichen = runter, Sprinten = schneller. Der Spieler bekommt solange keine Eingaben
 * (er bewegt sich also auch fuer den Server nicht). Schlagen/Benutzen ist standardmaessig gesperrt.
 */
public final class Freecam {
	private Freecam() {}

	public static boolean on;
	/** Mit der Taste (F6) umgeschaltet; fliegt nur, wenn die Mod an ist. */
	public static boolean flying;
	private static boolean savedSmartCull = true;
	private static long shownAt;
	private static double x, y, z, prevX, prevY, prevZ;
	private static double vx, vy, vz;
	public static float yaw, pitch;
	private static ClientInput savedInput;

	public static void tick(Minecraft mc) {
		boolean want = Settings.FREECAM.enabled && flying && mc.player != null && mc.level != null && mc.player.isAlive();
		if (!want) {
			if (on) {
				stop(mc);
			}
			if (!Settings.FREECAM.enabled || mc.player == null || mc.level == null || !mc.player.isAlive()) {
				flying = false;
			}
			return;
		}
		if (!on) {
			start(mc);
		}
		if (mc.player.input != BLANK) {
			// neuer Spieler (Dimension gewechselt): Eingaben wieder abklemmen
			savedInput = mc.player.input;
			mc.player.input = BLANK;
		}
		prevX = x;
		prevY = y;
		prevZ = z;
		var o = mc.options;
		boolean free = mc.screen == null;
		float fwd = free ? (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0) : 0;
		float side = free ? (o.keyLeft.isDown() ? 1 : 0) - (o.keyRight.isDown() ? 1 : 0) : 0;
		float up = free ? (o.keyJump.isDown() ? 1 : 0) - (o.keyShift.isDown() ? 1 : 0) : 0;
		double speed = 0.55 * Settings.FC_SPEED.get() / 100.0 * (free && o.keySprint.isDown() ? 2.5 : 1.0);
		float r = yaw * Mth.DEG_TO_RAD;
		double tx = (-Mth.sin(r) * fwd + Mth.cos(r) * side);
		double tz = (Mth.cos(r) * fwd + Mth.sin(r) * side);
		double len = Math.sqrt(tx * tx + tz * tz);
		if (len > 1) {
			tx /= len;
			tz /= len;
		}
		tx *= speed;
		tz *= speed;
		double ty = up * speed;
		if (Settings.FC_SMOOTH.bool()) {
			vx += (tx - vx) * 0.35;
			vy += (ty - vy) * 0.35;
			vz += (tz - vz) * 0.35;
		} else {
			vx = tx;
			vy = ty;
			vz = tz;
		}
		x += vx;
		y += vy;
		z += vz;
	}

	/** Leere Eingabe fuer den Spieler, solange Freecam an ist. */
	private static final ClientInput BLANK = new ClientInput();

	private static void start(Minecraft mc) {
		Features.freelookOn = false;
		Vec3 eye = mc.player.getEyePosition();
		x = prevX = eye.x;
		y = prevY = eye.y;
		z = prevZ = eye.z;
		vx = vy = vz = 0;
		yaw = mc.player.getYRot();
		pitch = mc.player.getXRot();
		savedInput = mc.player.input;
		mc.player.input = BLANK;
		// sonst sieht man unter der Erde keine Hoehlen/Tunnel (Sichtbarkeits-Pruefung geht vom Spieler aus)
		savedSmartCull = mc.smartCull;
		mc.smartCull = false;
		on = true;
		shownAt = System.currentTimeMillis();
	}

	private static void stop(Minecraft mc) {
		on = false;
		mc.smartCull = savedSmartCull;
		if (mc.player != null && mc.player.input == BLANK && savedInput != null) {
			mc.player.input = savedInput;
		}
		savedInput = null;
	}

	/** Taste F6: Fliegen an/aus (nur wenn die Mod an ist). */
	public static void toggleFly() {
		flying = !flying;
	}

	public static void turn(double dYaw, double dPitch) {
		yaw += (float) (dYaw * 0.15);
		pitch = Mth.clamp(pitch + (float) (dPitch * 0.15), -90f, 90f);
	}

	public static double lerpX(float pt) {
		return Mth.lerp(pt, prevX, x);
	}

	public static double lerpY(float pt) {
		return Mth.lerp(pt, prevY, y);
	}

	public static double lerpZ(float pt) {
		return Mth.lerp(pt, prevZ, z);
	}

	/** Schlagen/Benutzen sperren (ausser in den Einstellungen erlaubt). */
	public static boolean blocksInteraction() {
		return on && !Settings.FC_INTERACT.bool();
	}

	public static void renderHint(net.minecraft.client.gui.GuiGraphicsExtractor g, Minecraft mc) {
		if (!on || !Settings.FC_HINT.bool() || System.currentTimeMillis() - shownAt > 5000) {
			return;
		}
		String t = "Freecam";
		var key = Settings.FC_KEY.getKey();
		String k = key != null && key.getValue() != -1 ? "  -  " + key.getDisplayName().getString().toUpperCase(java.util.Locale.ROOT) + " to leave" : "";
		int w = mc.font.width(t + k) + 12;
		int x0 = (g.guiWidth() - w) / 2;
		int y0 = g.guiHeight() - 74;
		Draw.roundedFill(g, x0, y0, w, 14, 4, 0x90000000);
		Gfx.text(g, mc.font, t, x0 + 6, y0 + 3, 0xFF7CC4FF, true);
		Gfx.text(g, mc.font, k, x0 + 6 + mc.font.width(t), y0 + 3, 0xFFB8C0CC, true);
	}

	static Component name() {
		return Component.literal("Freecam");
	}
}
