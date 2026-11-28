package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/** Linien-Formen (in Minecraft ab 1.21.2 als ShapeRenderer vorhanden). */
public final class Shapes {
	private Shapes() {}

	public static void renderShape(PoseStack poseStack, VertexConsumer vc, VoxelShape shape, double dx, double dy, double dz, int argb) {
		PoseStack.Pose pose = poseStack.last();
		float a = (argb >>> 24) / 255f, r = (argb >> 16 & 0xFF) / 255f, g = (argb >> 8 & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
		shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> {
			Vector3f n = new Vector3f((float) (x2 - x1), (float) (y2 - y1), (float) (z2 - z1)).normalize();
			vc.addVertex(pose, (float) (x1 + dx), (float) (y1 + dy), (float) (z1 + dz)).setColor(r, g, b, a).setNormal(pose, n.x, n.y, n.z);
			vc.addVertex(pose, (float) (x2 + dx), (float) (y2 + dy), (float) (z2 + dz)).setColor(r, g, b, a).setNormal(pose, n.x, n.y, n.z);
		});
	}

	public static void renderLineBox(PoseStack pose, VertexConsumer vc, AABB box, float r, float g, float b, float a) {
		LevelRenderer.renderLineBox(pose, vc, box, r, g, b, a);
	}

	public static void renderLineBox(PoseStack pose, VertexConsumer vc, double x1, double y1, double z1, double x2, double y2, double z2,
									 float r, float g, float b, float a) {
		LevelRenderer.renderLineBox(pose, vc, x1, y1, z1, x2, y2, z2, r, g, b, a);
	}
}
