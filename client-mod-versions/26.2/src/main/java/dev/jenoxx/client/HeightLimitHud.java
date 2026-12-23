package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Sky Limit (JenoXx): kleine Hoehen-Anzeige im eigenen Stil - links ein senkrechter Hoehenmesser, der sich
 * zur Bau-Grenze hin fuellt (gruen, dann gelb, dann rot und pulsierend), rechts gross die Bloecke bis oben.
 */
public final class HeightLimitHud {
	private static final int H = 30;

	private static int lastDist;

	private HeightLimitHud() {}

	/** Hoechste Bauhoehe der Welt (erste Y, auf der man nicht mehr bauen darf). */
	static int worldLimit(ClientLevel level) {
		return level.getMaxY() + 1;
	}

	/** Unterste Hoehe der Welt. */
	static int worldBottom(ClientLevel level) {
		return level.getMinY();
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null || mc.player == null) {
			return;
		}
		int limit = Settings.HL_MODE.get() == 1 ? Settings.HL_CUSTOM.get() : worldLimit(level);
		int y = (int) Math.floor(mc.player.getY());
		int dist = limit - y;
		if (dist <= 0 && lastDist > 0 && Settings.HL_SOUND.bool()) {
			mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING, 0.8F));
		}
		lastDist = dist;
		boolean editing = mc.gui.screen() instanceof HudEditorScreen;
		if (Settings.HL_NEAR.bool() && dist > Settings.HL_NEAR_AT.get() && !editing) {
			return;
		}
		HudSettings h = Settings.HL_HUD;
		Font font = mc.font;
		boolean shadow = h.shadow.bool();
		int red = Settings.HL_RED.get();
		boolean danger = dist <= red;
		int accent = danger ? 0xFF4D6A : dist <= red * 3 + 2 ? 0xFFC24D : 0x4DE38F;
		float t = (System.currentTimeMillis() % 100_000L) / 1000f;
		boolean title = Settings.HL_TITLE.bool();
		int top = title ? 9 : 0;

		String big = dist <= 0 ? "MAX" : String.valueOf(dist);
		String unit = dist <= 0 ? "" : dist == 1 ? "block" : "blocks";
		String sub = (Settings.HL_Y.bool() ? "Y " + y + "  " : "") + "\u2191 " + limit;
		boolean meter = Settings.HL_METER.bool();
		int tx = meter ? 16 : 5;
		int bigW = Math.round(font.width(big) * 1.5f);
		int W = Math.max(Math.max(tx + 2 + bigW + 2 + font.width(unit), tx + font.width(sub)) + 6, title ? font.width("SKY LIMIT") + 2 : 0);
		HudRenderer.begin(g, h, W, H + top);
		if (title) {
			Txt.drawString(g, font, "SKY LIMIT", 1, 0, 0xFF000000 | 0x9FB4D8, shadow);
		}
		HudRenderer.box(g, h, 0, top, W, H);
		// Hoehenmesser: Schiene von unten (Weltboden) bis oben (Grenze)
		int bx = 6, by = top + 4, bh = H - 8;
		if (meter) {
			g.fill(bx, by, bx + 4, by + bh, 0x40FFFFFF);
		}
		int bottom = worldBottom(level);
		float frac = limit <= bottom ? 1f : Math.max(0f, Math.min(1f, (y - bottom) / (float) (limit - bottom)));
		int fh = Math.max(1, Math.round(bh * frac));
		int alpha = danger ? (int) (170 + 85 * (0.5f + 0.5f * Math.sin(t * 9))) : 255;
		if (meter) {
			g.fill(bx, by + bh - fh, bx + 4, by + bh, (alpha << 24) | accent);
			// Kerbe ganz oben = die Grenze
			g.fill(bx - 2, by - 1, bx + 6, by, 0xFFFFFFFF);
		}

		// grosse Zahl: Bloecke bis zur Grenze
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(tx, top + 5);
		pose.scale(1.5f, 1.5f);
		Txt.drawString(g, font, big, 0, 0, 0xFF000000 | accent, shadow);
		pose.popMatrix();
		Txt.drawString(g, font, unit, tx + 2 + bigW, top + 9, 0xFF8C97AB, shadow);
		Txt.drawString(g, font, sub, tx, top + 19, h.color.argb(), shadow);
		HudRenderer.end(g);
	}
}
