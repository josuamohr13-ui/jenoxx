package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Locale;

/**
 * Zeichnet den TNT-Timer ueber gezuendetem TNT.
 * Die 3D-Position wird selbst auf den Bildschirm projiziert.
 */
public final class WorldLabels {
	private WorldLabels() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc, float partialTick) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		Camera cam = mc.gameRenderer.getMainCamera();
		if (!cam.isInitialized()) {
			return;
		}
		Waypoints.renderWorld(g, mc, cam);
		Pings.render(g, mc, cam, partialTick);
		PlusLabels.render(g, mc, cam, partialTick);
		Bench.hint(g, mc);
		if (!Settings.TNT_TIMER.enabled) {
			return;
		}
		double range = Settings.TNT_RANGE.get();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof PrimedTnt t) {
				Vec3 pos = t.getPosition(partialTick).add(0, t.getBbHeight() + 0.4, 0);
				int fuse = t.getFuse();
				String text = Settings.TNT_DECIMALS.bool()
						? String.format(Locale.ROOT, "%.1fs", fuse / 20.0)
						: (int) Math.ceil(fuse / 20.0) + "s";
				int color = 0xFFFFFFFF;
				if (Settings.TNT_COLOR_MODE.get() == 0) {
					color = fuse <= 20 ? 0xFFFF5555 : fuse <= 50 ? 0xFFFFAA00 : 0xFFFFFF55;
				}
				label(g, mc, cam, pos, text, color, range);
			}
		}
	}

	private static void label(GuiGraphicsExtractor g, Minecraft mc, Camera cam, Vec3 world,
							  String text, int color, double range) {
		float[] pr = project(mc, cam, world.x, world.y, world.z, g.guiWidth(), g.guiHeight());
		if (pr == null || pr[2] > range) {
			return;
		}
		float sx = pr[0];
		float sy = pr[1];
		double dist = pr[2];

		float s = (float) Mth.clamp(1.6 - dist * 0.03, 0.7, 1.2) * (Settings.TNT_SCALE.get() / 100f);
		int tw = mc.font.width(text);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(sx, sy);
		pose.scale(s, s);
		if (Settings.TNT_BG.bool()) {
			g.fill(-tw / 2 - 2, -2, tw / 2 + 2, 10, 0x70000000);
		}
		Txt.drawString(g, mc.font, text, -tw / 2, 0, color, Settings.TNT_SHADOW.bool());
		pose.popMatrix();
	}

	/**
	 * Projiziert einen Weltpunkt auf den Bildschirm. Ergebnis {x, y, Entfernung} oder null, wenn der Punkt
	 * hinter der Kamera oder weit ausserhalb des Bildes liegt.
	 */
	public static float[] project(Minecraft mc, Camera cam, double wx, double wy, double wz, int w, int h) {
		Vec3 c = cam.position();
		double dx = wx - c.x;
		double dy = wy - c.y;
		double dz = wz - c.z;
		double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
		Vector3f look = new Vector3f(cam.forwardVector());
		Vector3f up = new Vector3f(cam.upVector());
		Vector3f left = new Vector3f(cam.leftVector());
		double depth = dx * look.x + dy * look.y + dz * look.z;
		if (depth < 0.1) {
			return null; // hinter der Kamera
		}
		double l = dx * left.x + dy * left.y + dz * left.z;
		double u = dx * up.x + dy * up.y + dz * up.z;
		double fov = Math.toRadians(Features.currentFov(mc));
		double scale = (h / 2.0) / Math.tan(fov / 2.0);
		float sx = (float) (w / 2.0 - (l / depth) * scale);
		float sy = (float) (h / 2.0 - (u / depth) * scale);
		if (sx < -60 || sx > w + 60 || sy < -40 || sy > h + 40) {
			return null;
		}
		return new float[]{sx, sy, (float) dist};
	}
}
