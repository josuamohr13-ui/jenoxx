package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Command Alias: kurzer Name -> langer Befehl. Gespeichert in config/jenoxx-chat-aliases.txt (name=befehl). */
public final class ChatAliases {
	/** Eintraege {name, befehl}; Reihenfolge wie im Editor. */
	public static final List<String[]> ENTRIES = new ArrayList<>();
	private static boolean loaded;

	private ChatAliases() {}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxx-chat-aliases.txt");
	}

	public static void load() {
		loaded = true;
		ENTRIES.clear();
		try {
			Path f = file();
			if (!Files.exists(f)) {
				return;
			}
			for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
				int eq = line.indexOf('=');
				if (eq > 0) {
					ENTRIES.add(new String[]{line.substring(0, eq).trim(), line.substring(eq + 1).trim()});
				}
			}
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Aliase konnten nicht geladen werden", e);
		}
	}

	public static void save() {
		StringBuilder sb = new StringBuilder();
		for (String[] e : ENTRIES) {
			String name = clean(e[0]);
			if (!name.isEmpty() && !e[1].isBlank()) {
				sb.append(name).append('=').append(e[1].trim()).append('\n');
			}
		}
		try {
			Files.writeString(file(), sb.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Aliase konnten nicht gespeichert werden", e);
		}
	}

	/** Name ohne "/" und Leerzeichen. */
	public static String clean(String name) {
		String n = name == null ? "" : name.trim();
		while (n.startsWith("/")) {
			n = n.substring(1);
		}
		return n.replace(" ", "");
	}

	/** Fuer Fabrics MODIFY_COMMAND: bekommt den Befehl ohne "/" und gibt ihn ggf. umgeschrieben zurueck. */
	public static String expand(String command) {
		if (!Settings.CHAT.enabled || !Settings.CHAT_ALIAS.bool() || command == null) {
			return command;
		}
		if (!loaded) {
			load();
		}
		int sp = command.indexOf(' ');
		String head = sp < 0 ? command : command.substring(0, sp);
		String rest = sp < 0 ? "" : command.substring(sp);
		for (String[] e : ENTRIES) {
			if (clean(e[0]).toLowerCase(Locale.ROOT).equals(head.toLowerCase(Locale.ROOT))) {
				String target = e[1].trim();
				while (target.startsWith("/")) {
					target = target.substring(1);
				}
				return target + rest;
			}
		}
		return command;
	}

	public static void openEditor() {
		Minecraft mc = Minecraft.getInstance();
		if (!loaded) {
			load();
		}
		mc.setScreen(new ChatAliasScreen(mc.screen));
	}
}
