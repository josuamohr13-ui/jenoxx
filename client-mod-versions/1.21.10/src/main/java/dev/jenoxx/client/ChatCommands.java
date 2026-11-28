package dev.jenoxx.client;

import net.minecraft.client.Minecraft;

/** Chat: Befehle oder Nachrichten per Hotkey senden (ohne zu tippen). */
public final class ChatCommands {
	private ChatCommands() {}

	public static void run(int i) {
		Minecraft mc = Minecraft.getInstance();
		String text = Settings.CHAT_CMDS[i].getText().trim();
		if (text.isEmpty() || mc.getConnection() == null || mc.player == null) {
			return;
		}
		if (text.startsWith("/")) {
			mc.getConnection().sendCommand(text.substring(1));
		} else {
			mc.getConnection().sendChat(text);
		}
	}
}
