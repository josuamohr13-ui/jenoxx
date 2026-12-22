package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;

/** Umhang als echter Stoff: gemeinsame Physik fuer die JenoXx-Umhaenge und die normalen Umhaenge (Wavy Capes). */
final class CapeCloth {
	private CapeCloth() {}

	/** Aktuelle Flaeche des Umhangs in Rumpf-Koordinaten (Gitter gx * gy, siehe {@link Cloth#surface}). */
	static float[] surface(Motion m, ModelPart root, ModelPart body, ModelPart rightLeg, ModelPart leftLeg, int gx, int gy,
						   float wind, float flutter, float speed) {
		Cloth c = m.cloth("cape", () -> Cloth.sheet(6, 12, 0, 0, 2.5f, 10, 16, Cloth.Body.BACK));
		c.windScale = wind;
		c.flutter = flutter;
		c.flutterSpeed = speed;
		c.legR = rightLeg == null ? 0 : rightLeg.xRot - body.xRot;
		c.legL = leftLeg == null ? 0 : leftLeg.xRot - body.xRot;
		Quaternionf q = Motion.rotation(root, body);
		c.update(m, q, body.x, body.y, body.z);
		return c.surface(gx, gy);
	}

	/** Normaler Umhang mit seiner Textur (64 x 32 je Einheit): aussen, innen und die Kanten. */
	static void textured(PoseStack.Pose p, VertexConsumer vc, float[] s, int gx, int gy, int light, int overlay) {
		float t = 0.5f;
		for (int j = 0; j < gy; j++) {
			float v0 = 1 + 16f * j / gy, v1 = 1 + 16f * (j + 1) / gy;
			for (int i = 0; i < gx; i++) {
				// i zaehlt von rechts (-x) nach links (+x); von hinten gesehen liegt +x links
				float a = 10f * i / gx, b = 10f * (i + 1) / gx;
				int k = j * (gx + 1) + i, d = k + gx + 1;
				v(p, vc, s, k + 1, t, 1, 11 - b, v0, light, overlay);
				v(p, vc, s, d + 1, t, 1, 11 - b, v1, light, overlay);
				v(p, vc, s, d, t, 1, 11 - a, v1, light, overlay);
				v(p, vc, s, k, t, 1, 11 - a, v0, light, overlay);
				v(p, vc, s, d, -t, -1, 12 + a, v1, light, overlay);
				v(p, vc, s, d + 1, -t, -1, 12 + b, v1, light, overlay);
				v(p, vc, s, k + 1, -t, -1, 12 + b, v0, light, overlay);
				v(p, vc, s, k, -t, -1, 12 + a, v0, light, overlay);
			}
			for (int side = 0; side < 2; side++) {
				int k = j * (gx + 1) + (side == 0 ? 0 : gx), d = k + gx + 1;
				float u = side == 0 ? 11 : 0;
				// Ecken so, dass die Flaeche nach aussen zeigt (links und rechts gespiegelt)
				int a = side == 0 ? d : k, b = side == 0 ? k : d;
				float va = side == 0 ? v1 : v0, vb = side == 0 ? v0 : v1;
				v(p, vc, s, a, t, 1, u, va, light, overlay);
				v(p, vc, s, a, -t, 1, u + 1, va, light, overlay);
				v(p, vc, s, b, -t, 1, u + 1, vb, light, overlay);
				v(p, vc, s, b, t, 1, u, vb, light, overlay);
			}
		}
		for (int i = 0; i < gx; i++) {
			float a = 10f * i / gx, b = 10f * (i + 1) / gx;
			int top = i, bot = gy * (gx + 1) + i;
			v(p, vc, s, top, -t, 1, 11 - a, 0, light, overlay);
			v(p, vc, s, top + 1, -t, 1, 11 - b, 0, light, overlay);
			v(p, vc, s, top + 1, t, 1, 11 - b, 1, light, overlay);
			v(p, vc, s, top, t, 1, 11 - a, 1, light, overlay);
			v(p, vc, s, bot + 1, t, 1, 21 - b, 1, light, overlay);
			v(p, vc, s, bot + 1, -t, 1, 21 - b, 0, light, overlay);
			v(p, vc, s, bot, -t, 1, 21 - a, 0, light, overlay);
			v(p, vc, s, bot, t, 1, 21 - a, 1, light, overlay);
		}
	}

	private static void v(PoseStack.Pose p, VertexConsumer vc, float[] s, int i, float off, int side, float u, float v, int light, int overlay) {
		int o = i * 6;
		vc.addVertex(p, (s[o] + s[o + 3] * off) / 16f, (s[o + 1] + s[o + 4] * off) / 16f, (s[o + 2] + s[o + 5] * off) / 16f)
				.setColor(-1)
				.setUv(u / 64f, v / 32f)
				.setOverlay(overlay)
				.setLight(light)
				.setNormal(p, s[o + 3] * side, s[o + 4] * side, s[o + 5] * side);
	}
}
