package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Keep Chat History: der Chat bleibt nach dem Ausloggen erhalten (auch auf anderen Servern), bis das Spiel geschlossen wird. */
public final class ChatHistory {
	/** true, solange gespeicherte Nachrichten wieder in den Chat eingefuegt werden. */
	public static boolean restoring;

	private static final List<Component> LIVE = new ArrayList<>();
	private static boolean dirty;

	private ChatHistory() {}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxx-chat-history.jsonl");
	}

	private static boolean on() {
		return Settings.CHAT.enabled && Settings.CHAT_HISTORY.bool();
	}

	/** Neue Nachricht merken. */
	public static void record(Component c) {
		if (restoring || !on()) {
			return;
		}
		LIVE.add(c);
		int max = Settings.CHAT_HISTORY_LINES.get();
		while (LIVE.size() > max) {
			LIVE.remove(0);
		}
		dirty = true;
	}

	/** Eine gestapelte Nachricht ersetzt die vorherige. */
	public static void replace(Component old, Component neu) {
		if (restoring || !on()) {
			return;
		}
		for (int i = LIVE.size() - 1; i >= 0; i--) {
			if (LIVE.get(i) == old) {
				LIVE.remove(i);
				break;
			}
		}
		record(neu);
	}

	public static void tick() {
	}

	/** Nur fuer diese Spielsitzung: nach einem kompletten Neustart ist der Chat leer. */
	public static void save() {
		dirty = false;
	}

	/** Beim Spielstart: alte gespeicherte Datei (aeltere Versionen) entfernen. */
	public static void startup() {
		try {
			Files.deleteIfExists(file());
		} catch (IOException e) {
			// egal
		}
	}

	/** Beim Betreten einer Welt / eines Servers: Nachrichten dieser Sitzung wieder anzeigen. */
	public static void restore(Minecraft mc, HolderLookup.Provider reg) {
		List<Component> list = new ArrayList<>(LIVE);
		LIVE.clear();
		dirty = false;
		if (!on()) {
			return;
		}
		int max = Settings.CHAT_HISTORY_LINES.get();
		while (list.size() > max) {
			list.remove(0);
		}
		if (list.isEmpty()) {
			return;
		}
		restoring = true;
		try {
			for (Component c : list) {
				mc.gui.hud.getChat().addClientSystemMessage(c);
			}
			if (Settings.CHAT_HISTORY_MARK.bool()) {
				mc.gui.hud.getChat().addClientSystemMessage(Component.literal("---------- previous session ----------")
						.withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
			}
		} finally {
			restoring = false;
		}
		LIVE.addAll(list);
	}

	public static void clear() {
		LIVE.clear();
		dirty = false;
		try {
			Files.deleteIfExists(file());
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Chat-Verlauf konnte nicht geloescht werden", e);
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal("Saved chat history cleared."));
		}
	}
}
