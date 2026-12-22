package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.ArrayList;
import java.util.List;

/** Day Counter: wie viele Minecraft-Tage du schon in dieser Welt verbracht hast. */
public final class DayCounterHud {
	private DayCounterHud() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null) {
			return;
		}
		long time = Settings.DC_MODE.get() == 0 ? level.getGameTime() : level.getOverworldClockTime();
		long day = Math.max(0, time) / 24000L + 1;
		String text = switch (Settings.DC_FORMAT.get()) {
			case 1 -> day + (day == 1 ? " day" : " days");
			case 2 -> "Day: " + day;
			default -> "Day " + day;
		};
		List<HudRenderer.Line> lines = new ArrayList<>();
		lines.add(new HudRenderer.Line(text));
		int tod = (int) (Math.max(0, level.getOverworldClockTime()) % 24000L);
		if (Settings.DC_TIME.bool() || Settings.DC_PHASE.bool()) {
			boolean night = tod >= 13000 && tod < 23000;
			String extra = "";
			if (Settings.DC_TIME.bool()) {
				extra = Settings.formatDayTime(tod);
			}
			if (Settings.DC_PHASE.bool()) {
				extra = (extra.isEmpty() ? "" : extra + "  ") + (night ? "Night" : "Day");
			}
			lines.add(new HudRenderer.Line(extra, 0xAAAAAA));
		}
		if (Settings.DC_NEXT.bool()) {
			boolean night = tod >= 13000 && tod < 23000;
			int left = night ? 23000 - tod : Math.floorMod(13000 - tod, 24000);
			int sec = left / 20;
			lines.add(new HudRenderer.Line((night ? "Light in " : "Dark in ") + sec / 60 + ":" + (sec % 60 < 10 ? "0" : "") + sec % 60, 0xAAAAAA));
		}
		if (Settings.DC_MOON.bool()) {
			String[] moon = {"Full moon", "Waning gibbous", "Last quarter", "Waning crescent", "New moon", "Waxing crescent", "First quarter", "Waxing gibbous"};
			lines.add(new HudRenderer.Line(moon[(int) Math.floorMod(level.getOverworldClockTime() / 24000L, 8L)], 0xAAAAAA));
		}
		HudRenderer.drawLines(g, mc, Settings.DC_HUD, lines);
	}
}
