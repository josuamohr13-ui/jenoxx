package dev.jenoxx.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Welche Browser gibt es auf diesem PC, und welchen nimmt Watch Together? Es wird nur nachgesehen, nie etwas installiert. */
final class TvBrowsers {
	record Browser(String id, String name, Path exe) {
		boolean fox() {
			return id.equals("firefox");
		}
	}

	/** Reihenfolge = was "Automatisch" nimmt. Auf Windows zuerst Edge: er ist immer da und achtet auf den Jugendschutz. */
	private static final String[][] WIN = {
			{"edge", "Microsoft Edge", "msedge.exe", "Microsoft/Edge/Application"},
			{"chrome", "Google Chrome", "chrome.exe", "Google/Chrome/Application"},
			{"brave", "Brave", "brave.exe", "BraveSoftware/Brave-Browser/Application"},
			{"firefox", "Firefox", "firefox.exe", "Mozilla Firefox"},
			{"vivaldi", "Vivaldi", "vivaldi.exe", "Vivaldi/Application"},
			{"opera", "Opera", "opera.exe", "Opera", "Programs/Opera"},
			{"operagx", "Opera GX", "opera.exe", "Opera GX", "Programs/Opera GX"},
			{"chromium", "Chromium", "chrome.exe", "Chromium/Application"}};
	private static final String[][] MAC = {
			{"chrome", "Google Chrome"}, {"edge", "Microsoft Edge"}, {"chromium", "Chromium"}, {"brave", "Brave Browser"}, {"firefox", "Firefox", "firefox"},
			{"vivaldi", "Vivaldi"}, {"opera", "Opera"}, {"operagx", "Opera GX"}};
	private static final String[][] LINUX = {
			{"chrome", "Google Chrome", "google-chrome-stable", "google-chrome"}, {"edge", "Microsoft Edge", "microsoft-edge-stable", "microsoft-edge"},
			{"chromium", "Chromium", "chromium", "chromium-browser"}, {"brave", "Brave", "brave-browser", "brave"}, {"firefox", "Firefox", "firefox", "firefox-esr"},
			{"vivaldi", "Vivaldi", "vivaldi-stable", "vivaldi"}, {"opera", "Opera", "opera"}};

	private TvBrowsers() {}

	private static boolean os(String s) {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains(s);
	}

	/** Alle bekannten Browser dieses Systems; exe ist null, wenn er nicht da ist. */
	static List<Browser> all() {
		List<Browser> out = new ArrayList<>();
		boolean mac = os("mac"), win = !mac && os("win");
		for (String[] b : win ? WIN : mac ? MAC : LINUX) {
			List<Path> at = new ArrayList<>();
			if (win) {
				for (int i = 3; i < b.length; i++) {
					for (String base : b[0].equals("edge") ? new String[]{"ProgramFiles(x86)", "ProgramFiles"} : new String[]{"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"}) {
						String dir = System.getenv(base);
						if (dir != null) {
							at.add(Path.of(dir).resolve(b[i]).resolve(b[2]));
						}
					}
				}
				if (!b[2].equals("chrome.exe") && !b[2].equals("opera.exe")) { // woanders installiert: Windows weiss es
					Path p = registered(b[2]);
					if (p != null) {
						at.add(p);
					}
				}
			} else if (mac) {
				for (String root : new String[]{"/Applications", System.getProperty("user.home", "") + "/Applications"}) {
					at.add(Path.of(root, b[1] + ".app", "Contents", "MacOS", b.length > 2 ? b[2] : b[1]));
				}
			} else {
				for (String dir : new String[]{"/usr/bin", "/usr/local/bin", "/snap/bin", "/opt/google/chrome"}) {
					for (int i = 2; i < b.length; i++) {
						at.add(Path.of(dir, b[i]));
					}
				}
			}
			out.add(new Browser(b[0], b[1], at.stream().filter(Files::isRegularFile).findFirst().orElse(null)));
		}
		return out;
	}

	private static Path registered(String exe) {
		try {
			return Win.path(exe);
		} catch (Throwable e) { // ohne JNA oder nicht eingetragen
			return null;
		}
	}

	private static final class Win {
		static Path path(String exe) {
			for (var root : new com.sun.jna.platform.win32.WinReg.HKEY[]{com.sun.jna.platform.win32.WinReg.HKEY_LOCAL_MACHINE, com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER}) {
				String key = "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\App Paths\\" + exe;
				if (com.sun.jna.platform.win32.Advapi32Util.registryKeyExists(root, key)) {
					return Path.of(com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(root, key, "").replace("\"", ""));
				}
			}
			return null;
		}
	}

	static Browser automatic() {
		return all().stream().filter(b -> b.exe() != null).findFirst().orElse(null);
	}

	/** Der gewaehlte Browser; gibt es ihn nicht mehr, dann der automatische. null = gar keiner da. */
	static Browser chosen() {
		String id = Settings.TV_BROWSER.getText();
		return all().stream().filter(b -> b.exe() != null && b.id().equals(id)).findFirst().orElseGet(TvBrowsers::automatic);
	}

	/** Jeder Browser braucht seinen eigenen Ordner. Der automatische behaelt den bisherigen, damit alle Anmeldungen bleiben. */
	static String folder(Browser b) {
		Browser a = automatic();
		return a != null && a.id().equals(b.id()) ? "profile" : "profile-" + b.id();
	}
}
