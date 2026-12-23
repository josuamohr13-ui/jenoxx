package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Scoreboard HUD: die Seitenleiste als frei verschiebbares HUD (Vanilla-Leiste wird dann ausgeblendet). */
public final class ScoreboardHud {
	private static final Comparator<PlayerScoreEntry> ORDER = Comparator.comparing(PlayerScoreEntry::value).reversed()
			.thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

	private ScoreboardHud() {}

	/** Gleiche Auswahl wie Vanilla: Team-Farben-Slot, sonst normale Seitenleiste. */
	public static Objective current(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return null;
		}
		Scoreboard sb = mc.level.getScoreboard();
		Objective obj = null;
		PlayerTeam team = sb.getPlayersTeam(mc.player.getScoreboardName());
		if (team != null) {
			DisplaySlot slot = team.getColor().map(net.minecraft.world.scores.TeamColor::displaySlot).orElse(null);
			if (slot != null) {
				obj = sb.getDisplayObjective(slot);
			}
		}
		return obj != null ? obj : sb.getDisplayObjective(DisplaySlot.SIDEBAR);
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		Font font = mc.font;
		Component title;
		List<Component[]> rows = new ArrayList<>();
		Objective obj = current(mc);
		if (obj != null) {
			Scoreboard sb = obj.getScoreboard();
			title = obj.getDisplayName();
			var fmt = obj.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
			List<PlayerScoreEntry> entries = new ArrayList<>();
			for (PlayerScoreEntry e : sb.listPlayerScores(obj)) {
				if (!e.isHidden()) {
					entries.add(e);
				}
			}
			entries.sort(ORDER);
			if (entries.size() > Settings.SB_MAX.get()) {
				entries = entries.subList(0, Settings.SB_MAX.get());
			}
			for (PlayerScoreEntry e : entries) {
				PlayerTeam t = sb.getPlayersTeam(e.owner());
				Component name = PlayerTeam.formatNameForTeam(t, e.ownerName());
				if (Settings.NK_SCOREBOARD.bool()) {
					name = Nick.apply(name);
				}
				rows.add(new Component[]{name, e.formatValue(fmt)});
			}
		} else if (HudEditorScreen.active) {
			title = Component.literal("Scoreboard");
			String[] names = {"Kills: 12", "Deaths: 3", "", "Map: Lobby", "play.example.net"};
			for (int i = 0; i < names.length; i++) {
				rows.add(new Component[]{Component.literal(names[i]), Component.literal(String.valueOf(names.length - i))});
			}
		} else {
			return;
		}

		boolean numbers = Settings.SB_NUMBERS.bool();
		boolean showTitle = Settings.SB_TITLE.bool();
		boolean shadow = Settings.SB_SHADOW.bool();
		int w = showTitle ? font.width(title) : 0;
		for (Component[] r : rows) {
			int rw = font.width(r[0]) + (numbers ? 9 + font.width(r[1]) : 0);
			w = Math.max(w, rw);
		}
		w += 6;
		int line = 9 + Settings.SB_LINE.get();
		int numberColor = 0xFF000000 | Settings.SB_NUM_COLOR.argb();
		int titleH = showTitle ? 11 : 0;
		int h = titleH + rows.size() * line + 3;

		HudSettings hud = Settings.SB_HUD;
		HudRenderer.begin(g, hud, w, h);
		HudRenderer.background(g, hud, w, h);
		if (showTitle) {
			if (Settings.SB_TITLE_BG.bool() && hud.background.bool()) {
				int r = hud.cornerRadius();
				Draw.roundedFill(g, 0, 0, w, titleH, Math.min(r, titleH / 2), 0x30000000);
			}
			Txt.drawString(g, font, title, (w - font.width(title)) / 2, 2, 0xFFFFFFFF, shadow);
		}
		int y = titleH + 1;
		for (Component[] r : rows) {
			Txt.drawString(g, font, r[0], 3, y, 0xFFFFFFFF, shadow);
			if (numbers) {
				Txt.drawString(g, font, r[1].getStyle().getColor() == null || r[1].getStyle().getColor().getValue() == 0xFF5555
						? Component.literal(r[1].getString()) : r[1], w - 3 - font.width(r[1]), y, numberColor, shadow); // Server-Farben bleiben
			}
			y += line;
		}
		HudRenderer.end(g);
	}
}
