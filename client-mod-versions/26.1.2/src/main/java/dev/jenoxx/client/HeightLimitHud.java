package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.ArrayList;
import java.util.List;

/** Height Limit: wie hoch man bauen darf und wie viele Bloecke noch fehlen (wie bei Lunar Client). */
public final class HeightLimitHud {
	private HeightLimitHud() {}

	/** Hoechste Bauhoehe der Welt (erste Y, auf der man nicht mehr bauen darf). */
	static int worldLimit(ClientLevel level) {
		return level.getMaxY() + 1;
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null || mc.player == null) {
			return;
		}
		int limit = Settings.HL_MODE.get() == 1 ? Settings.HL_CUSTOM.get() : worldLimit(level);
		int dist = limit - (int) Math.floor(mc.player.getY());
		boolean editing = mc.screen instanceof HudEditorScreen;
		if (Settings.HL_NEAR.bool() && dist > Settings.HL_NEAR_AT.get() && !editing) {
			return;
		}
		int red = Settings.HL_RED.get();
		String col = dist <= red ? "§c" : dist <= red * 3 + 2 ? "§6" : "§a";
		List<HudRenderer.Line> lines = new ArrayList<>();
		if (Settings.HL_TITLE.bool()) {
			lines.add(new HudRenderer.Line("§e§lHeight Limit"));
		}
		lines.add(new HudRenderer.Line("Height Limit: §a" + limit));
		lines.add(new HudRenderer.Line("Distance: " + col + dist));
		HudRenderer.drawLines(g, mc, Settings.HL_HUD, lines);
	}
}
