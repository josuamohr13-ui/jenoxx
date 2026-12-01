package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/** Markierungen in der Welt: gefundene Kisten (Chest Item Search) und Bereiche des Sound Mufflers. */
final class WorldBoxes {
	private WorldBoxes() {}

	static void render(PoseStack pose, MultiBufferSource src, Vec3 cam) {
		boolean chests = ChestSearch.hasBoxes();
		boolean zones = SoundMuffler.hasBoxes();
		if (!chests && !zones) {
			return;
		}
		pose.pushPose();
		pose.translate(-cam.x, -cam.y, -cam.z);
		// erst alle Flaechen, dann alle Linien (ein Puffer nach dem anderen)
		if (chests) {
			ChestSearch.drawFill(pose, src);
		}
		if (zones) {
			SoundMuffler.drawFill(pose, src);
		}
		LightOverlay.flush(src);
		VertexConsumer lines = LightOverlay.lines(src);
		if (chests) {
			ChestSearch.drawLines(pose, lines);
		}
		if (zones) {
			SoundMuffler.drawLines(pose, lines);
		}
		pose.popPose();
		LightOverlay.flush(src);
	}

	/** Die 12 Kanten eines Quaders. */
	static void edges(PoseStack pose, VertexConsumer vc, double x1, double y1, double z1, double x2, double y2, double z2,
					  float[] c, float a) {
		double[] ys = {y1, y2};
		for (double y : ys) {
			LightOverlay.line(pose, vc, x1, y, z1, x2, y, z1, c, a);
			LightOverlay.line(pose, vc, x2, y, z1, x2, y, z2, c, a);
			LightOverlay.line(pose, vc, x2, y, z2, x1, y, z2, c, a);
			LightOverlay.line(pose, vc, x1, y, z2, x1, y, z1, c, a);
		}
		LightOverlay.line(pose, vc, x1, y1, z1, x1, y2, z1, c, a);
		LightOverlay.line(pose, vc, x2, y1, z1, x2, y2, z1, c, a);
		LightOverlay.line(pose, vc, x2, y1, z2, x2, y2, z2, c, a);
		LightOverlay.line(pose, vc, x1, y1, z2, x1, y2, z2, c, a);
	}
}
