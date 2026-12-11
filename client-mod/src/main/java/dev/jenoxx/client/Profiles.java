package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Profile: mehrere Zusammenstellungen der Mods (z. B. "Bauen" mit Koordinaten und Mini Map, "PvP" mit Keystrokes,
 * CPS und Combo). Ein Profil merkt sich, welche Mods an sind, ihre Einstellungen und HUD-Positionen.
 * Allgemeine Dinge (Client-Settings, Waypoints, To-Do) gelten fuer alle Profile.
 * Gespeichert unter config/jenoxx-profiles/NAME.properties.
 */
public final class Profiles {
	private Profiles() {}

	public static final String DEFAULT = "Default";
	private static final Set<String> GLOBAL = Set.of("client", "waypoints", "todo");

	private static boolean inProfile(ClientModule m) {
		return !GLOBAL.contains(m.id) && m.action == null;
	}

	private static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxx-profiles");
	}

	private static Path file(String name) {
		return dir().resolve(safe(name) + ".properties");
	}

	private static String safe(String name) {
		return name.replaceAll("[^A-Za-z0-9 _-]", "").trim();
	}

	public static String current() {
		String c = Settings.CL_PROFILE.getText();
		return c == null || c.isBlank() ? DEFAULT : c;
	}

	/** Alle Profile (Standard zuerst, dann alphabetisch). */
	public static List<String> list() {
		List<String> out = new ArrayList<>();
		if (Files.isDirectory(dir())) {
			try (Stream<Path> s = Files.list(dir())) {
				s.map(p -> p.getFileName().toString())
						.filter(n -> n.endsWith(".properties"))
						.map(n -> n.substring(0, n.length() - ".properties".length()))
						.sorted(String.CASE_INSENSITIVE_ORDER)
						.forEach(out::add);
			} catch (IOException e) {
				JenoXxClient.LOGGER.warn("Profile konnten nicht gelesen werden", e);
			}
		}
		out.removeIf(n -> n.equalsIgnoreCase(DEFAULT));
		out.add(0, DEFAULT);
		if (out.stream().noneMatch(n -> n.equalsIgnoreCase(current()))) {
			out.add(current());
		}
		return out;
	}

	public static boolean exists(String name) {
		return list().stream().anyMatch(n -> n.equalsIgnoreCase(safe(name)));
	}

	/** Aktuellen Stand ins aktive Profil schreiben. */
	public static void saveCurrent() {
		write(current());
	}

	private static void write(String name) {
		try {
			Files.createDirectories(dir());
			try (OutputStream out = Files.newOutputStream(file(name))) {
				Settings.collect(Profiles::inProfile).store(out, "JenoXx profile " + name);
			}
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Profil {} konnte nicht gespeichert werden", name, e);
		}
	}

	/** Zu einem Profil wechseln (vorher wird das aktuelle gespeichert). */
	public static void switchTo(String name) {
		name = safe(name);
		if (name.isEmpty() || name.equalsIgnoreCase(current())) {
			return;
		}
		saveCurrent();
		Path f = file(name);
		if (Files.exists(f)) {
			Properties props = new Properties();
			try (InputStream in = Files.newInputStream(f)) {
				props.load(in);
			} catch (IOException e) {
				JenoXxClient.LOGGER.warn("Profil {} konnte nicht geladen werden", name, e);
				return;
			}
			Settings.apply(props, Profiles::inProfile);
		}
		Settings.FREECAM.enabled = false;
		Settings.CL_PROFILE.setText(name);
		Settings.save();
		write(name);
		FriendToasts.show("Profile", "Switched to " + name, "P", FriendToasts.BLUE);
	}

	/** Neues Profil als Kopie des aktuellen Stands. */
	public static void create(String name) {
		name = safe(name);
		if (name.isEmpty() || exists(name)) {
			return;
		}
		saveCurrent();
		write(name);
		Settings.CL_PROFILE.setText(name);
		Settings.save();
		FriendToasts.show("Profile", "Created " + name, "P", FriendToasts.BLUE);
	}

	public static void rename(String from, String to) {
		to = safe(to);
		if (to.isEmpty() || exists(to)) {
			return;
		}
		if (from.equalsIgnoreCase(current())) {
			saveCurrent();
			Settings.CL_PROFILE.setText(to);
			Settings.save();
		}
		try {
			Files.createDirectories(dir());
			if (Files.exists(file(from))) {
				Files.move(file(from), file(to));
			} else {
				write(to);
			}
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Profil konnte nicht umbenannt werden", e);
		}
	}

	public static void delete(String name) {
		if (name.equalsIgnoreCase(current()) || name.equalsIgnoreCase(DEFAULT)) {
			return;
		}
		try {
			Files.deleteIfExists(file(name));
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Profil konnte nicht geloescht werden", e);
		}
	}

	/** Taste "naechstes Profil". */
	public static void next() {
		List<String> l = list();
		if (l.size() < 2) {
			FriendToasts.show("Profiles", "No other profile yet - make one in the mod menu", "P", FriendToasts.BLUE);
			return;
		}
		int i = 0;
		for (int k = 0; k < l.size(); k++) {
			if (l.get(k).equalsIgnoreCase(current())) {
				i = k;
			}
		}
		switchTo(l.get((i + 1) % l.size()));
	}

	static String lower(String s) {
		return s.toLowerCase(Locale.ROOT);
	}
}
