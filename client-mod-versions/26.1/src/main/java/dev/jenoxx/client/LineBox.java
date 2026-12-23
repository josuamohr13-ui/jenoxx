package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/**
 * Kanten einer Box als Linien - die schnelle Fassung fuer viele Boxen je Bild (Hitboxen): die 8 Ecken und 3 Richtungen
 * werden einmal umgerechnet statt fuer jede der 24 Linien-Ecken neu, die Farbe geht als fertige Zahl hinein.
 */
final class LineBox {
	/** Je Kante: Ecke a, Ecke b, Richtung (0 = x, 1 = y, 2 = z). Ecke = Bits x, y, z. */
	private static final int[] EDGES = {
			0, 1, 0, 2, 3, 0, 4, 5, 0, 6, 7, 0,
			0, 2, 1, 1, 3, 1, 4, 6, 1, 5, 7, 1,
			0, 4, 2, 1, 5, 2, 2, 6, 2, 3, 7, 2};
	private static final float[] C = new float[24], N = new float[9];
	private static final Vector3f V = new Vector3f();

	private LineBox() {}

	/** Nur im Render-Thread aufrufen. Koordinaten relativ zur Matrix. */
	static void draw(PoseStack.Pose pose, VertexConsumer vc, double x0, double y0, double z0, double x1, double y1, double z1, int argb) {
		float w = Shapes.width();
		for (int i = 0; i < 8; i++) {
			pose.pose().transformPosition((float) ((i & 1) == 0 ? x0 : x1), (float) ((i & 2) == 0 ? y0 : y1), (float) ((i & 4) == 0 ? z0 : z1), V);
			C[i * 3] = V.x;
			C[i * 3 + 1] = V.y;
			C[i * 3 + 2] = V.z;
		}
		for (int i = 0; i < 3; i++) {
			pose.normal().transform(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0, V);
			N[i * 3] = V.x;
			N[i * 3 + 1] = V.y;
			N[i * 3 + 2] = V.z;
		}
		for (int e = 0; e < EDGES.length; e += 3) {
			int n = EDGES[e + 2] * 3;
			for (int k = 0; k < 2; k++) {
				int c = EDGES[e + k] * 3;
				vc.addVertex(C[c], C[c + 1], C[c + 2]).setColor(argb).setNormal(N[n], N[n + 1], N[n + 2]).setLineWidth(w);
			}
		}
	}

	static int argb(float r, float g, float b, float a) {
		return Math.round(a * 255) << 24 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
	}
}
