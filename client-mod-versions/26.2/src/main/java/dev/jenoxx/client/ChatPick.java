package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Bei offenem Chat: Spieler in der Welt mit der Maus auswaehlen. Der Spieler unter der Maus leuchtet weiss,
 * ein Klick oeffnet das kleine Menue daneben (Freund hinzufuegen, schreiben, Name kopieren).
 */
public final class ChatPick {
	private static final double RANGE = 64;
	private static int hovered = -1;

	private ChatPick() {}

	/** Fuer den Leucht-Umriss (EntityMixin). */
	public static boolean glowing(Entity e) {
		return hovered != -1 && e.getId() == hovered && Minecraft.getInstance().gui.screen() instanceof ChatScreen;
	}

	/** Jedes Bild bei offenem Chat: welcher Spieler ist unter der Maus? */
	public static void update(int mx, int my) {
		hovered = -1;
		Minecraft mc = Minecraft.getInstance();
		if (!Settings.FR_PICK.bool() || mc.level == null || mc.player == null || ChatMenu.isOpen()) {
			return;
		}
		if (((ChatAccess) mc.gui.hud.getChat()).jenoxx$lineAt(mx, my) >= 0) {
			return; // ueber einer Chat-Zeile: die hat Vorrang
		}
		Camera cam = mc.gameRenderer.mainCamera();
		int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
		double best = Double.MAX_VALUE;
		for (Player p : mc.level.players()) {
			if (p == mc.player || p.isInvisible() || p.distanceTo(mc.player) > RANGE) {
				continue;
			}
			AABB b = p.getBoundingBox().inflate(0.15);
			float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
			int seen = 0;
			float dist = 0;
			for (int i = 0; i < 8; i++) {
				float[] s = WorldLabels.project(mc, cam, (i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY,
						(i & 4) == 0 ? b.minZ : b.maxZ, w, h);
				if (s == null) {
					continue;
				}
				seen++;
				x0 = Math.min(x0, s[0]);
				y0 = Math.min(y0, s[1]);
				x1 = Math.max(x1, s[0]);
				y1 = Math.max(y1, s[1]);
				dist = s[2];
			}
			if (seen < 4 || mx < x0 || mx > x1 || my < y0 || my > y1 || !mc.player.hasLineOfSight(p)) {
				continue;
			}
			if (dist < best) {
				best = dist;
				hovered = p.getId();
			}
		}
	}

	/** Klick bei offenem Chat (nicht auf eine Zeile): Menue fuer den Spieler unter der Maus. */
	public static boolean click(double mx, double my) {
		Minecraft mc = Minecraft.getInstance();
		if (hovered == -1 || mc.level == null) {
			return false;
		}
		Entity e = mc.level.getEntity(hovered);
		if (!(e instanceof Player p)) {
			return false;
		}
		return ChatMenu.openPlayer(p.getName().getString(), mx, my);
	}
}
