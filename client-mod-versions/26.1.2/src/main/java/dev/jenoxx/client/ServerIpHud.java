package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;

import java.util.ArrayList;
import java.util.List;

/** Server IP: zeigt Adresse (oder Name) des Servers und optional den Ping. */
public final class ServerIpHud {
	private ServerIpHud() {}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		ServerData server = mc.getCurrentServer();
		String address;
		if (server != null) {
			address = Settings.SERVER_DISPLAY.get() == 1 && server.name != null && !server.name.isEmpty()
					? server.name : server.ip;
		} else if (mc.hasSingleplayerServer() || mc.isSingleplayer()) {
			if (Settings.SERVER_HIDE_SP.bool() && !HudEditorScreen.active) {
				return;
			}
			address = HudEditorScreen.active ? "play.example.com" : "Singleplayer";
		} else {
			return;
		}

		if (!Settings.SERVER_PORT.bool()) {
			address = address.replaceFirst(":\\d+$", "");
		}
		List<HudRenderer.Line> lines = new ArrayList<>();
		boolean pic = Settings.SERVER_ICON.bool();
		lines.add(new HudRenderer.Line((Settings.SERVER_LABEL.bool() ? "Server: " : "") + address, -1, pic ? ServerIcon.get(mc) : null));
		if (Settings.SERVER_PING.bool() && mc.player != null && mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			int ping = info != null ? info.getLatency() : -1;
			if (ping >= 0) {
				int color = ping < 80 ? 0x55FF55 : ping < 200 ? 0xFFAA00 : 0xFF5555;
				lines.add(new HudRenderer.Line("Ping: " + ping + " ms", color));
			}
		}
		if (Settings.SERVER_PLAYERS.bool() && mc.getConnection() != null) {
			int n = mc.getConnection().getOnlinePlayers().size();
			lines.add(new HudRenderer.Line(n + (n == 1 ? " player" : " players")));
		}
		HudRenderer.drawLines(g, mc, Settings.SERVER_HUD, lines, pic ? Settings.SERVER_ICON_SIZE.get() : 0);
	}
}
