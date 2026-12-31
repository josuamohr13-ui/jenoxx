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
		if (Settings.LYRICS.enabled) {
			LyricsHud.air(g, mc, cam, partialTick);
		}
		Bench.hint(g, mc);
		if (!Settings.TNT_TIMER.enabled) {
			return;
		}
		double range = Settings.TNT_RANGE.get();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof PrimedTnt t) {
				Vec3 pos = t.getPosition(partialTick).add(0, t.getBbHeight() + 0.4, 0);
				int fuse = t.getFuse();
				if (Settings.TNT_LAST.get() > 0 && fuse > Settings.TNT_LAST.get() * 20) {
					continue;
				}
				String text = Settings.TNT_DECIMALS.bool()
						? String.format(Locale.ROOT, "%.1fs", fuse / 20.0)
						: (int) Math.ceil(fuse / 20.0) + "s";
				if (Settings.TNT_DISTANCE.bool()) {
					text += "  " + Math.round(Math.sqrt(t.distanceToSqr(mc.player))) + "m";
				}
				int color = 0xFF000000 | Settings.TNT_COLOR.argb();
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
		return project(mc, cam, wx, wy, wz, w, h, 60);
	}

	/** Projektion des zuletzt gezeichneten Bildes: enthaelt auch den Zoom anderer Mods und das Wackeln beim Laufen. */
	private static final org.joml.Matrix4f PROJECTION = new org.joml.Matrix4f();
	private static boolean hasProjection;

	public static void projection(org.joml.Matrix4fc m) {
		if (m != null && m.m11() > 0.01f && Math.abs(m.m33()) < 0.5f) { // nur perspektivisch
			PROJECTION.set(m);
			hasProjection = true;
		}
	}

	/**
	 * Umgekehrt, nur in der ersten Person: wo trifft der Bildpunkt sx/sy (0..1) vom Auge aus die Ebene durch p mit der Richtung n?
	 * null = daneben oder dahinter.
	 */
	static Vec3 hit(Minecraft mc, Vec3 eye, double sx, double sy, Vec3 p, Vec3 n) {
		Vec3 look = mc.player.getViewVector(1f), up = mc.player.getUpVector(1f), right = look.cross(up);
		org.joml.Matrix4f m = hasProjection ? PROJECTION : new org.joml.Matrix4f().perspective((float) Math.toRadians(Features.currentFov(mc)), mc.getWindow().getWidth() / (float) Math.max(1, mc.getWindow().getHeight()), 0.05f, 500);
		double x = sx * 2 - 1, y = 1 - sy * 2;
		// drei Gleichungen fuer rechts, oben, hinten: Bild links/rechts, Bild oben/unten, Ebene
		org.joml.Matrix3d a = new org.joml.Matrix3d(
				m.m00() - x * m.m03(), m.m01() - y * m.m03(), right.dot(n),
				m.m10() - x * m.m13(), m.m11() - y * m.m13(), up.dot(n),
				m.m20() - x * m.m23(), m.m21() - y * m.m23(), -look.dot(n));
		if (Math.abs(a.determinant()) < 1e-6) {
			return null;
		}
		org.joml.Vector3d v = a.invert().transform(new org.joml.Vector3d(x * m.m33() - m.m30(), y * m.m33() - m.m31(), p.subtract(eye).dot(n)));
		return v.z > -0.05 ? null : eye.add(right.scale(v.x)).add(up.scale(v.y)).add(look.scale(-v.z));
	}

	/** Richtung vom Auge durch diesen Bildpunkt (0..1). */
	static Vec3 ray(Minecraft mc, double sx, double sy) {
		Vec3 look = mc.player.getViewVector(1f), q = hit(mc, Vec3.ZERO, sx, sy, look.scale(10), look);
		return q == null ? look : q.normalize();
	}

	/** Bildpunkte je Block in dieser Entfernung. */
	static double perBlock(Minecraft mc, double dist) {
		float m = hasProjection ? PROJECTION.m11() : 1.4f;
		return m * mc.getWindow().getHeight() / 2 / Math.max(0.3, dist);
	}

	/** Wie oben mit eigenem Rand; [3] = Bildschirm-Pixel pro Block an dieser Stelle. */
	public static float[] project(Minecraft mc, Camera cam, double wx, double wy, double wz, int w, int h, int margin) {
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
		float sx, sy, perBlock;
		if (hasProjection) {
			org.joml.Vector4f v = PROJECTION.transform(new org.joml.Vector4f((float) -l, (float) u, (float) -depth, 1f));
			if (v.w < 0.05f) {
				return null;
			}
			sx = (v.x / v.w * 0.5f + 0.5f) * w;
			sy = (0.5f - v.y / v.w * 0.5f) * h;
			perBlock = PROJECTION.m11() * h / 2f / v.w;
		} else {
			double scale = (h / 2.0) / Math.tan(Math.toRadians(Features.currentFov(mc)) / 2.0);
			sx = (float) (w / 2.0 - (l / depth) * scale);
			sy = (float) (h / 2.0 - (u / depth) * scale);
			perBlock = (float) (scale / depth);
		}
		if (sx < -margin || sx > w + margin || sy < -margin || sy > h + margin) {
			return null;
		}
		return new float[]{sx, sy, (float) dist, perBlock};
	}
}
