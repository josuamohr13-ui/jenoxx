package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Quader wie Minecrafts ModelPart.Cube (gleiche Ecken-Reihenfolge = gleiche Seiten-Ausrichtung),
 * fuer Wavy Capes und 3D Skin Layers. Koordinaten in Modell-Pixeln (1/16 Block).
 */
public final class BoxMesh {
	public static final int DOWN = 0, UP = 1, WEST = 2, NORTH = 3, EAST = 4, SOUTH = 5;
	/** Normale je Seite. */
	public static final float[][] NORMALS = {{0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {0, 0, -1}, {1, 0, 0}, {0, 0, 1}};
	/** Ecken-Indizes je Seite (wie Vanilla: v0..v7). */
	private static final int[][] FACE = {
			{5, 4, 0, 1}, // DOWN  (minY)
			{2, 3, 7, 6}, // UP    (maxY)
			{0, 4, 7, 3}, // WEST  (minX)
			{1, 0, 3, 2}, // NORTH (minZ)
			{5, 1, 2, 6}, // EAST  (maxX)
			{4, 5, 6, 7}  // SOUTH (maxZ)
	};

	/** Gespiegelte Matrix: Ecken andersherum ausgeben, damit Vorder- und Rueckseite stimmen (nur im Render-Thread). */
	static boolean mirror;
	/** Feste Normale fuer Leuchtendes (null = die der Seite). */
	static float[] normal;

	private BoxMesh() {}

	/** Die 8 Ecken: v0=(minX,minY,minZ) ... wie in ModelPart.Cube. */
	public static float[][] corners(float x0, float y0, float z0, float x1, float y1, float z1) {
		return new float[][]{
				{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0},
				{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}
		};
	}

	/**
	 * Eine Seite mit Textur-Rechteck (u1,v1)-(u2,v2) in Texel; Vanilla: Ecke0=(u2,v1), Ecke1=(u1,v1), Ecke2=(u1,v2), Ecke3=(u2,v2).
	 */
	public static void face(VertexConsumer vc, PoseStack.Pose pose, float[][] c, int side, float u1, float v1, float u2, float v2,
							float texW, float texH, int color, int light, int overlay) {
		int[] f = FACE[side];
		float[] n = NORMALS[side];
		float[][] uv = {{u2, v1}, {u1, v1}, {u1, v2}, {u2, v2}};
		for (int i = 0; i < 4; i++) {
			float[] p = c[f[i]];
			vc.addVertex(pose, p[0] / 16f, p[1] / 16f, p[2] / 16f)
					.setColor(color)
					.setUv(uv[i][0] / texW, uv[i][1] / texH)
					.setOverlay(overlay)
					.setLight(light)
					.setNormal(pose, n[0], n[1], n[2]);
		}
	}

	/**
	 * Wie flatFace, aber die Helligkeit verlaeuft mit der Hoehe: Ecken bei yTop bekommen kTop, bei yBottom kBottom
	 * (Modell-Raum: y nach unten).
	 */
	public static void flatFaceShaded(VertexConsumer vc, PoseStack.Pose pose, float[][] c, int side, float u, float v,
									  int color, int light, int overlay, float yTop, float yBottom, float kTop, float kBottom) {
		int[] f = FACE[side];
		float[] n = NORMALS[side];
		float span = yBottom - yTop;
		for (int i = 0; i < 4; i++) {
			float[] p = c[f[mirror ? 3 - i : i]];
			float k = kTop + (kBottom - kTop) * (span <= 0 ? 0 : (p[1] - yTop) / span);
			int r = Math.min(255, Math.round(((color >> 16) & 255) * k)), g = Math.min(255, Math.round(((color >> 8) & 255) * k));
			int b = Math.min(255, Math.round((color & 255) * k));
			vc.addVertex(pose, p[0] / 16f, p[1] / 16f, p[2] / 16f)
					.setColor((color & 0xFF000000) | (r << 16) | (g << 8) | b)
					.setUv(u, v)
					.setOverlay(overlay)
					.setLight(light)
					.setNormal(pose, n[0], n[1], n[2]);
		}
	}

	/** Seite mit einer einzigen Farbe aus der Textur (fuer Voxel): alle Ecken bekommen dieselbe UV. */
	public static void flatFace(VertexConsumer vc, PoseStack.Pose pose, float[][] c, int side, float u, float v,
								int color, int light, int overlay) {
		int[] f = FACE[side];
		float[] n = normal != null ? normal : NORMALS[side];
		for (int i = 0; i < 4; i++) {
			float[] p = c[f[mirror ? 3 - i : i]];
			vc.addVertex(pose, p[0] / 16f, p[1] / 16f, p[2] / 16f)
					.setColor(color)
					.setUv(u, v)
					.setOverlay(overlay)
					.setLight(light)
					.setNormal(pose, n[0], n[1], n[2]);
		}
	}

	/**
	 * Textur-Rechtecke der 6 Seiten eines Vanilla-Quaders (texOffs u,v; Groesse dx,dy,dz): {u1,v1,u2,v2} je Seite.
	 */
	public static float[][] uvs(float u, float v, float dx, float dy, float dz) {
		float f4 = u, f5 = u + dz, f6 = u + dz + dx, f7 = u + dz + dx + dx, f8 = u + dz + dx + dz, f9 = u + dz + dx + dz + dx;
		float f10 = v, f11 = v + dz, f12 = v + dz + dy;
		return new float[][]{
				{f5, f10, f6, f11}, // DOWN
				{f6, f11, f7, f10}, // UP
				{f4, f11, f5, f12}, // WEST
				{f5, f11, f6, f12}, // NORTH
				{f6, f11, f8, f12}, // EAST
				{f8, f11, f9, f12}  // SOUTH
		};
	}
}
