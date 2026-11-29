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

/** Keep Chat History: der Chat bleibt nach dem Ausloggen erhalten (auch auf anderen Servern). */
public final class ChatHistory {
	/** true, solange gespeicherte Nachrichten wieder in den Chat eingefuegt werden. */
	public static boolean restoring;

	private static final List<Component> LIVE = new ArrayList<>();
	private static boolean dirty;
	private static int saveTimer;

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
		if (dirty && ++saveTimer >= 600) {
			save();
		}
	}

	public static void save() {
		saveTimer = 0;
		if (!dirty || !on()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		HolderLookup.Provider reg = mc.getConnection() != null ? mc.getConnection().registryAccess() : null;
		if (reg == null) {
			return;
		}
		StringBuilder sb = new StringBuilder();
		for (Component c : LIVE) {
			try {
				sb.append(net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(reg.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), c).getOrThrow().toString()).append('\n');
			} catch (RuntimeException e) {
				// diese Nachricht laesst sich nicht speichern: ueberspringen
			}
		}
		try {
			Files.writeString(file(), sb.toString(), StandardCharsets.UTF_8);
			dirty = false;
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Chat-Verlauf konnte nicht gespeichert werden", e);
		}
	}

	/** Beim Betreten einer Welt / eines Servers: alte Nachrichten wieder anzeigen. */
	public static void restore(Minecraft mc, HolderLookup.Provider reg) {
		LIVE.clear();
		dirty = false;
		if (!on()) {
			return;
		}
		List<Component> list = new ArrayList<>();
		try {
			Path f = file();
			if (Files.exists(f)) {
				for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
					if (line.isBlank()) {
						continue;
					}
					try {
						list.add(net.minecraft.network.chat.ComponentSerialization.CODEC.parse(reg.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), com.google.gson.JsonParser.parseString(line)).getOrThrow());
					} catch (RuntimeException e) {
						// kaputte Zeile ueberspringen
					}
				}
			}
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Chat-Verlauf konnte nicht gelesen werden", e);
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
				mc.gui.getChat().addClientSystemMessage(c);
			}
			if (Settings.CHAT_HISTORY_MARK.bool()) {
				mc.gui.getChat().addClientSystemMessage(Component.literal("---------- previous session ----------")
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
