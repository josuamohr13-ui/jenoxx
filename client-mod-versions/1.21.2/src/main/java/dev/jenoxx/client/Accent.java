package dev.jenoxx.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Akzentfarbe der Menues: eigene Farbe (Settings.CL_ACCENT) oder dieselbe wie im JenoXx-Launcher
 * (accent in %LOCALAPPDATA%\JenoXxClient\settings.json). Setzt die Farbfelder in Ui und Theme.
 */
public final class Accent {
	public static final int DEFAULT = 0x3D8BFF;
	private static final Pattern ACCENT = Pattern.compile("\"accent\"\\s*:\\s*\"#([0-9a-fA-F]{6})\"");

	private static int applied = -1;
	private static int launcher = DEFAULT;
	private static long launcherChecked;
	private static long launcherModified = Long.MIN_VALUE;

	private Accent() {}

	/** Jeden Tick (auch im Titelbildschirm): Farbe ermitteln und bei Aenderung uebernehmen. */
	public static void tick() {
		// Mono-Design: ohne "Accent colour in menus" ist der Akzent ein neutrales Grau (kein Blau)
		if (!Settings.CL_ACCENT_MENUS.bool()) {
			if (applied != -2) {
				apply(0x3F3F46);
				applied = -2;
				Ui.BLUE_TEXT = 0xFFD4D4D8;
				Ui.ACCENT = 0xFFE8E8EA;
			}
			return;
		}
		int rgb = Settings.CL_ACCENT_LAUNCHER.bool() ? launcherAccent() : Settings.CL_ACCENT.argb() & 0xFFFFFF;
		if (rgb != applied) {
			apply(rgb);
		}
	}

	/** Akzentfarbe des Launchers (liest die Datei hoechstens alle 2 Sekunden und nur bei Aenderung). */
	public static int launcherAccent() {
		long now = System.currentTimeMillis();
		if (now - launcherChecked < 2000) {
			return launcher;
		}
		launcherChecked = now;
		try {
			Path f = launcherSettings();
			if (f == null || !Files.isRegularFile(f)) {
				launcher = DEFAULT;
				return launcher;
			}
			long mod = Files.getLastModifiedTime(f).toMillis();
			if (mod == launcherModified) {
				return launcher;
			}
			launcherModified = mod;
			Matcher m = ACCENT.matcher(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
			launcher = m.find() ? Integer.parseInt(m.group(1), 16) : DEFAULT;
		} catch (Exception e) {
			launcher = DEFAULT;
		}
		return launcher;
	}

	private static Path launcherSettings() {
		String base = System.getenv("LOCALAPPDATA");
		if (base == null || base.isBlank()) {
			return null;
		}
		return Path.of(base, "JenoXxClient", "settings.json");
	}

	/** Uebernimmt die Farbe zu sofort (z. B. nach dem Druecken von "Like the launcher"). */
	public static void copyLauncher() {
		launcherChecked = 0;
		launcherModified = Long.MIN_VALUE;
		Settings.CL_ACCENT.set(launcherAccent());
		Settings.save();
	}

	private static void apply(int a) {
		applied = a;
		int base = 0xFF000000 | a;
		Ui.BLUE = base;
		Ui.BLUE_HI = mix(base, 0xFFFFFFFF, 0.18f);
		Ui.BLUE_TEXT = mix(base, 0xFFFFFFFF, 0.45f);
		Ui.BLUE_SOFT = 0x33000000 | a;
		Ui.ACCENT = mix(base, 0xFFFFFFFF, 0.25f);
		Ui.ACCENT_DEEP = mix(base, 0xFF000000, 0.12f);
		Theme.ACCENT = Ui.ACCENT;
		Theme.ACCENT_DIM = mix(base, 0xFF000000, 0.3f);
		Theme.ACCENT_SOFT = mix(base, 0xFFFFFFFF, 0.6f);
		Theme.CARD_ON_BORDER = mix(base, 0xFFFFFFFF, 0.2f);
		Theme.CARD_ON_TOP = 0xD2000000 | (mix(base, 0xFF000000, 0.42f) & 0xFFFFFF);
		Theme.CARD_ON_BOTTOM = 0xD2000000 | (mix(base, 0xFF000000, 0.68f) & 0xFFFFFF);
	}

	private static int mix(int a, int b, float t) {
		int r = 0;
		for (int sh = 0; sh <= 24; sh += 8) {
			int ca = (a >>> sh) & 255;
			int cb = (b >>> sh) & 255;
			r |= (Math.round(ca + (cb - ca) * t) & 255) << sh;
		}
		return r;
	}
}
