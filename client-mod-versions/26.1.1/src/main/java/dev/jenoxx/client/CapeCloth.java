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
		if (Cosmetics.tiled) {
			return hanging((float) m.time, gx, gy);
		}
		boolean stiff = !Settings.WAVY_CAPES.enabled && !PreviewExport.exporting;
		Cloth c = m.cloth(stiff ? "cape_stiff" : "cape", () -> Cloth.sheet(6, 12, 0, 0, 2.5f, 10, 16, Cloth.Body.BACK));
		c.windScale = stiff ? 0 : wind;
		c.flutter = stiff ? 0 : flutter;
		c.flutterSpeed = speed;
		c.calm = stiff || !Settings.WC_IDLE.bool();
		c.legR = rightLeg == null ? 0 : rightLeg.xRot - body.xRot;
		c.legL = leftLeg == null ? 0 : leftLeg.xRot - body.xRot;
		Quaternionf q = Motion.rotation(root, body);
		c.update(m, q, body.x, body.y, body.z);
		return stiff ? plate(c.surface(1, 4), gx, gy) : c.surface(gx, gy);
	}

	/** Kachel im Menue: haengt gerade herunter, Wellen laufen sanft durch den Stoff. So sieht man das ganze Bild. */
	private static float[] hanging(float t, int gx, int gy) {
		int w = gx + 1;
		float[] s = new float[w * (gy + 1) * 6];
		for (int j = 0, o = 0; j <= gy; j++) {
			float f = j / (float) gy, y = 16 * f, k = f * (0.35f + 0.65f * f);
			for (int i = 0; i <= gx; i++, o += 6) {
				float a = (i / (float) gx - 0.5f) * 10;
				float p = t * 0.13f - y * 0.4f + a * 0.17f, q = t * 0.079f - y * 0.21f - a * 0.3f;
				s[o] = a + k * 0.45f * (float) Math.sin(t * 0.065f - y * 0.12f);
				s[o + 1] = y;
				s[o + 2] = 2.6f + y * 0.09f + k * (1.05f * (float) Math.sin(p) + 0.6f * (float) Math.sin(q));
				// Neigung der Wellen quer und laengs
				float dx = k * (1.05f * 0.17f * (float) Math.cos(p) - 0.6f * 0.3f * (float) Math.cos(q));
				float dy = 0.09f - k * (1.05f * 0.4f * (float) Math.cos(p) + 0.6f * 0.21f * (float) Math.cos(q));
				float l = (float) Math.sqrt(dx * dx + dy * dy + 1);
				s[o + 3] = -dx / l;
				s[o + 4] = -dy / l;
				s[o + 5] = 1 / l;
			}
		}
		return s;
	}

	/** Wavy Capes aus: eine gerade Platte wie bei Minecraft, die nur beim Laufen und Fallen nach hinten schwingt. */
	private static float[] plate(float[] c, int gx, int gy) {
		// Richtung von der Mitte oben zur Mitte unten
		float ty = (c[1] + c[7]) / 2, tz = (c[2] + c[8]) / 2;
		float dx = (c[48] + c[54]) / 2 - (c[0] + c[6]) / 2, dy = Math.max(0.5f, (c[49] + c[55]) / 2 - ty), dz = Math.max(1.6f, (c[50] + c[56]) / 2 - tz);
		dx = Math.max(-dy * 0.35f, Math.min(dy * 0.35f, dx));
		float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		dx /= l;
		dy /= l;
		dz /= l;
		float x0 = (c[0] + c[6]) / 2, side = c[6] >= c[0] ? 1 : -1, n = (float) Math.sqrt(dx * dx + dy * dy), ux = dy / n, uy = -dx / n;
		// Normale nach hinten: quer zur Breite (ux, uy, 0) und zur Laenge
		float nx = uy * dz, ny = -ux * dz, nz = ux * dy - uy * dx;
		float[] s = new float[(gx + 1) * (gy + 1) * 6];
		for (int j = 0, o = 0; j <= gy; j++) {
			for (int i = 0; i <= gx; i++, o += 6) {
				float a = (i / (float) gx - 0.5f) * 10 * side, b = j * 16f / gy;
				s[o] = x0 + ux * a + dx * b;
				s[o + 1] = ty + uy * a + dy * b;
				s[o + 2] = tz + dz * b;
				s[o + 3] = nx;
				s[o + 4] = ny;
				s[o + 5] = nz;
			}
		}
		return s;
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
