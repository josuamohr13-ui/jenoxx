package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

/**
 * Linien- und Flaechen-Boxen fuer 1.21.11: ShapeRenderer.renderLineBox und DebugRenderer.renderFilledBox gibt es nicht mehr,
 * die Linienbreite steckt jetzt in jedem Vertex.
 */
public final class Shapes {
	private Shapes() {}

	/** Vanilla-Breite fuer Linien (wie der Block-Umriss). */
	public static float width() {
		return Minecraft.getInstance().getWindow().getAppropriateLineWidth();
	}

	public static void renderShape(PoseStack pose, VertexConsumer vc, VoxelShape shape, double x, double y, double z, int argb, float width) {
		float r = ((argb >> 16) & 255) / 255f, g = ((argb >> 8) & 255) / 255f, b = (argb & 255) / 255f, a = (argb >>> 24) / 255f;
		PoseStack.Pose p = pose.last();
		shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> line(p, vc, (float) (x1 + x), (float) (y1 + y), (float) (z1 + z),
				(float) (x2 + x), (float) (y2 + y), (float) (z2 + z), r, g, b, a, width));
	}

	public static void renderLineBox(PoseStack.Pose pose, VertexConsumer vc, AABB b, float r, float g, float bl, float a) {
		renderLineBox(pose, vc, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, r, g, bl, a);
	}

	public static void renderLineBox(PoseStack.Pose pose, VertexConsumer vc, double x1, double y1, double z1, double x2, double y2,
									 double z2, float r, float g, float b, float a) {
		float w = width();
		float ax = (float) x1, ay = (float) y1, az = (float) z1, bx = (float) x2, by = (float) y2, bz = (float) z2;
		// 4 Kanten unten, 4 oben, 4 senkrecht
		line(pose, vc, ax, ay, az, bx, ay, az, r, g, b, a, w);
		line(pose, vc, ax, ay, bz, bx, ay, bz, r, g, b, a, w);
		line(pose, vc, ax, ay, az, ax, ay, bz, r, g, b, a, w);
		line(pose, vc, bx, ay, az, bx, ay, bz, r, g, b, a, w);
		line(pose, vc, ax, by, az, bx, by, az, r, g, b, a, w);
		line(pose, vc, ax, by, bz, bx, by, bz, r, g, b, a, w);
		line(pose, vc, ax, by, az, ax, by, bz, r, g, b, a, w);
		line(pose, vc, bx, by, az, bx, by, bz, r, g, b, a, w);
		line(pose, vc, ax, ay, az, ax, by, az, r, g, b, a, w);
		line(pose, vc, bx, ay, az, bx, by, az, r, g, b, a, w);
		line(pose, vc, ax, ay, bz, ax, by, bz, r, g, b, a, w);
		line(pose, vc, bx, ay, bz, bx, by, bz, r, g, b, a, w);
	}

	private static void line(PoseStack.Pose pose, VertexConsumer vc, float x1, float y1, float z1, float x2, float y2, float z2,
							 float r, float g, float b, float a, float w) {
		float nx = x2 - x1, ny = y2 - y1, nz = z2 - z1;
		float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (len > 0) {
			nx /= len;
			ny /= len;
			nz /= len;
		}
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(w);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setNormal(pose, nx, ny, nz).setLineWidth(w);
	}

	public static void renderFilledBox(PoseStack pose, MultiBufferSource src, AABB b, float r, float g, float bl, float a) {
		renderFilledBox(pose, src, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, r, g, bl, a);
	}

	/** Gefuellte Box (Quads, ohne Rueckseiten-Culling). */
	public static void renderFilledBox(PoseStack pose, MultiBufferSource src, double x1, double y1, double z1, double x2, double y2,
									   double z2, float r, float g, float b, float a) {
		VertexConsumer vc = src.getBuffer(RenderTypes.debugQuads());
		Matrix4f m = pose.last().pose();
		float ax = (float) x1, ay = (float) y1, az = (float) z1, bx = (float) x2, by = (float) y2, bz = (float) z2;
		quad(vc, m, ax, ay, az, bx, ay, az, bx, ay, bz, ax, ay, bz, r, g, b, a);
		quad(vc, m, ax, by, az, ax, by, bz, bx, by, bz, bx, by, az, r, g, b, a);
		quad(vc, m, ax, ay, az, ax, by, az, bx, by, az, bx, ay, az, r, g, b, a);
		quad(vc, m, ax, ay, bz, bx, ay, bz, bx, by, bz, ax, by, bz, r, g, b, a);
		quad(vc, m, ax, ay, az, ax, ay, bz, ax, by, bz, ax, by, az, r, g, b, a);
		quad(vc, m, bx, ay, az, bx, by, az, bx, by, bz, bx, ay, bz, r, g, b, a);
	}

	private static void quad(VertexConsumer vc, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2,
							 float x3, float y3, float z3, float x4, float y4, float z4, float r, float g, float b, float a) {
		vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
		vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
		vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
		vc.addVertex(m, x4, y4, z4).setColor(r, g, b, a);
	}
}
