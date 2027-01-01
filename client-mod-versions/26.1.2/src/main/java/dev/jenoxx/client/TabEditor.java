package dev.jenoxx.client;

import net.minecraft.client.renderer.RenderPipelines;
import dev.jenoxx.client.mixin.PlayerTabOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Tab Editor: eigene Tab-Liste (Ping als Zahl, Hervorheben von dir und Freunden, Sortierung, Spalten). */
public final class TabEditor {
	private static final int ROW = 9;

	private TabEditor() {}

	private static Identifier pingSprite(int ms) {
		String n = ms < 0 ? "unknown" : ms < 150 ? "5" : ms < 300 ? "4" : ms < 600 ? "3" : ms < 1000 ? "2" : "1";
		return Identifier.withDefaultNamespace("icon/ping_" + n);
	}

	/** @return true = gezeichnet (Vanilla-Tab entfaellt). */
	public static boolean render(PlayerTabOverlay overlay, GuiGraphicsExtractor g, int screenW, Scoreboard sb, Objective obj) {
		Hooks.tab = true;
		if (!Settings.TAB.enabled) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null || mc.player == null) {
			return false;
		}
		Font font = mc.font;
		List<PlayerInfo> list = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
		Comparator<PlayerInfo> byName = Comparator.comparing(p -> p.getProfile().name(), String.CASE_INSENSITIVE_ORDER);
		switch (Settings.TB_SORT.get()) {
			case 1 -> list.sort(byName);
			case 2 -> list.sort(Comparator.comparingInt(PlayerInfo::getLatency).thenComparing(byName));
			default -> list.sort(Comparator.<PlayerInfo>comparingInt(p -> -p.getTabListOrder())
					.thenComparingInt(p -> p.getGameMode() == GameType.SPECTATOR ? 1 : 0)
					.thenComparing(p -> p.getTeam() != null ? p.getTeam().getName() : "")
					.thenComparing(byName));
		}
		if (list.size() > 80) {
			list = list.subList(0, 80);
		}
		int n = list.size();
		boolean plain = TabMarks.vanilla();
		int ROW = plain ? 8 : TabEditor.ROW;
		int perCol = plain ? 20 : Math.max(5, Settings.TB_ROWS.get());
		int cols = Math.max(1, (n + perCol - 1) / perCol);
		int rows = Math.max(1, (n + cols - 1) / cols);

		boolean heads = plain || Settings.TB_HEADS.bool();
		int pingMode = TabMarks.ping();
		List<Component> names = new ArrayList<>();
		int nameW = 0;
		int scoreW = 0;
		List<Component> scores = new ArrayList<>();
		for (PlayerInfo p : list) {
			Component name = overlay.getNameForDisplay(p);
			names.add(name);
			nameW = Math.max(nameW, font.width(name));
			Component score = null;
			if (obj != null) {
				ReadOnlyScoreInfo si = sb.getPlayerScoreInfo(ScoreHolder.fromGameProfile(p.getProfile()), obj);
				if (si != null) {
					score = ReadOnlyScoreInfo.safeFormatValue(si, obj.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT));
					scoreW = Math.max(scoreW, font.width(score));
				}
			}
			scores.add(score);
		}
		int pingW = pingMode == 0 ? font.width("9999") + 2 : pingMode == 1 ? 12 : 0;
		int colW = (heads ? 10 : 1) + nameW + (scoreW > 0 ? scoreW + 8 : 0) + pingW + 6;
		int gap = 2;
		int listW = cols * colW + (cols - 1) * gap;

		boolean hf = Settings.TB_HEADER.bool();
		PlayerTabOverlayAccessor acc = (PlayerTabOverlayAccessor) overlay;
		List<FormattedCharSequence> header = hf && acc.jenoxx$header() != null ? font.split(acc.jenoxx$header(), screenW - 50) : List.of();
		List<FormattedCharSequence> footer = hf && acc.jenoxx$footer() != null ? font.split(acc.jenoxx$footer(), screenW - 50) : List.of();
		int panelW = listW;
		for (FormattedCharSequence l : header) {
			panelW = Math.max(panelW, font.width(l));
		}
		for (FormattedCharSequence l : footer) {
			panelW = Math.max(panelW, font.width(l));
		}
		panelW += 8;
		int panelH = 4 + header.size() * 9 + (header.isEmpty() ? 0 : 3) + rows * (ROW + 1) + (footer.isEmpty() ? 0 : 3 + footer.size() * 9) + 3;
		int px = screenW / 2 - panelW / 2;
		int py = 10;

		float size = Settings.TB_SCALE.get() / 100f;
		Gfx.push(g);
		Gfx.translate(g, screenW / 2f * (1 - size), py * (1 - size));
		Gfx.scale(g, size);
		TabMarks.panel(g, px, py, panelW, panelH, header.size(), rows * (ROW + 1), footer.size());
		int y = py + 4;
		for (FormattedCharSequence l : header) {
			Txt.drawString(g, font, l, screenW / 2 - font.width(l) / 2, y, 0xFFFFFFFF);
			y += 9;
		}
		if (!header.isEmpty()) {
			y += 3;
		}
		int listX = screenW / 2 - listW / 2;
		TabMarks.update();
		String me = mc.player.getGameProfile().name();
		for (int i = 0; i < n; i++) {
			int c = i / rows;
			int r = i % rows;
			int x = listX + c * (colW + gap);
			int ry = y + r * (ROW + 1);
			PlayerInfo p = list.get(i);
			String real = p.getProfile().name();
			TabMarks.row(g, x, ry, colW, ROW, TabMarks.of(real, me));
			int tx = x + 1;
			if (heads) {
				PlayerFaceExtractor.extractRenderState(g, p.getSkin(), x + 1, ry, 8);
				tx += 9;
			}
			boolean spec = p.getGameMode() == GameType.SPECTATOR && Settings.TB_SPECTATORS.bool();
			Txt.drawString(g, font, names.get(i), tx, ry + 1, spec ? 0x90FFFFFF : 0xFFFFFFFF);
			int right = x + colW - 1;
			if (pingMode == 0) {
				int ms = p.getLatency();
				String t = String.valueOf(Math.max(0, ms));
				int col = Settings.TB_PING_COLOR.bool() ? InfoHuds.pingColor(ms) : 0xFFAAAAAA;
				Txt.drawString(g, font, t, right - font.width(t), ry + 1, col);
				right -= pingW;
			} else if (pingMode == 1) {
				g.blitSprite(RenderPipelines.GUI_TEXTURED, pingSprite(p.getLatency()), right - 10, ry, 10, 8);
				right -= pingW;
			}
			Component score = scores.get(i);
			if (score != null) {
				Txt.drawString(g, font, score, right - 4 - font.width(score), ry + 1, 0xFFFFFF55);
			}
		}
		y += rows * (ROW + 1);
		if (!footer.isEmpty()) {
			y += 3;
			for (FormattedCharSequence l : footer) {
				Txt.drawString(g, font, l, screenW / 2 - font.width(l) / 2, y, 0xFFFFFFFF);
				y += 9;
			}
		}
		Gfx.pop(g);
		return true;
	}
}
