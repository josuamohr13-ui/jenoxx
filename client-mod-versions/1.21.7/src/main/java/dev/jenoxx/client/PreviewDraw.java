package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;

/** Zeichnet die eigene Spielfigur fuer Player Preview (je Minecraft-Version eigene Umsetzung). */
final class PreviewDraw {
	private PreviewDraw() {}

	static void draw(GuiGraphics g, int x1, int y1, int x2, int y2, int scale, float yOff, float mx, float my, LivingEntity e) {
		// Die Koordinaten sind schon fertig umgerechnet: Die Groesse des Menues darf den Ausschnitt nicht noch einmal verschieben
		g.pose().pushMatrix();
		g.pose().identity();
		InventoryScreen.renderEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, scale, yOff, mx, my, e);
		g.pose().popMatrix();
	}
}
