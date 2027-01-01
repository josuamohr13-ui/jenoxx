package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Zeichnet die eigene Spielfigur fuer Player Preview. Bewusst ohne InventoryScreen: andere Mods (z.B. OverflowAnimations)
 * haengen sich dort ein und verschieben oder verstecken die Figur dann auf dem HUD.
 */
final class PreviewDraw {
	private PreviewDraw() {}

	static void draw(GuiGraphics g, int x1, int y1, int x2, int y2, int scale, float yOff, float mx, float my, LivingEntity e) {
		float cx = (x1 + x2) / 2f;
		float cy = (y1 + y2) / 2f;
		float ax = (float) Math.atan((cx - mx) / 40f);
		float ay = (float) Math.atan((cy - my) / 40f);
		Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI);
		Quaternionf cam = new Quaternionf().rotateX(ay * 20f * ((float) Math.PI / 180f));
		rot.mul(cam);
		EntityRenderState st = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e).createRenderState(e, 1f);
		st.lightCoords = 15728880;
		st.shadowPieces.clear();
		st.outlineColor = 0;
		if (st instanceof LivingEntityRenderState l) {
			l.bodyRot = 180f + ax * 20f;
			l.yRot = ax * 20f;
			l.xRot = l.pose != Pose.FALL_FLYING ? -ay * 20f : 0f;
			l.boundingBoxWidth /= l.scale;
			l.boundingBoxHeight /= l.scale;
			l.scale = 1f;
		}
		Vector3f t = new Vector3f(0f, st.boundingBoxHeight / 2f + yOff, 0f);
		g.submitEntityRenderState(st, scale, t, rot, cam, x1, y1, x2, y2);
	}

	/** Figur, die der Maus folgt. Die Koordinaten sind schon fertig umgerechnet: Die Groesse des Menues darf den Ausschnitt nicht noch einmal verschieben. */
	static void mouse(net.minecraft.client.gui.GuiGraphics g, int x1, int y1, int x2, int y2, int scale, float yOff, float mx, float my, net.minecraft.world.entity.LivingEntity e) {
		g.pose().pushMatrix();
		g.pose().identity();
		net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, scale, yOff, mx, my, e);
		g.pose().popMatrix();
	}
}
