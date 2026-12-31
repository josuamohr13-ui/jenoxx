package dev.jenoxx.client;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Was ausser Log und Mods noch in einen Fehlerbericht darf. Alles ist aus, bis der Spieler es selbst anschaltet
 * (Einstellungen oder "Report a bug"), und steht vorher unter "See what is sent". Der Launcher liest dieselben Schalter.
 */
final class ReportExtra {
	static final Setting[] ALL = {Settings.REP_PC, Settings.REP_GAME, Settings.REP_JENOXX, Settings.REP_FPS};
	static final String[] NAMES = {"Computer parts", "Game settings", "JenoXx mods", "FPS"};
	/** Aus options.txt, nur diese Zeilen. */
	private static final List<String> OPTIONS = List.of("renderDistance", "simulationDistance", "maxFps", "enableVsync", "graphicsMode", "graphicsPreset", "fullscreen", "guiScale",
			"particles", "renderClouds", "ao", "mipmapLevels", "entityDistanceScaling", "biomeBlendRadius", "lang");
	private static final int[] FPS = new int[600];
	private static int seen, wait;
	private static volatile String parts;

	private ReportExtra() {}

	/** Jeden Tick: einmal je Sekunde die FPS merken, solange man spielt. */
	static void tick(Minecraft mc) {
		if (++wait < 20) {
			return;
		}
		wait = 0;
		if (mc.level != null && mc.gui.screen() == null && mc.getFps() > 0) {
			FPS[seen++ % FPS.length] = mc.getFps();
		}
		if (parts == null && Settings.REP_PC.bool()) {
			parts = "";
			Thread t = new Thread(ReportExtra::parts, "JenoXx-Hardware"); // die Abfrage dauert etwas
			t.setDaemon(true);
			t.start();
		}
	}

	/** Prozessor, Grafikkarten mit Treiber, Arbeitsspeicher, Bildschirm. Keine Seriennummern und keine Namen. */
	private static String parts() {
		List<String> out = new ArrayList<>();
		try {
			var hw = new oshi.SystemInfo().getHardware();
			var cpu = hw.getProcessor();
			out.add("CPU=" + cpu.getProcessorIdentifier().getName().trim() + " (" + cpu.getPhysicalProcessorCount() + " cores, " + cpu.getLogicalProcessorCount() + " threads)");
			out.add("GPU=" + hw.getGraphicsCards().stream().map(c -> c.getName().trim() + " (" + c.getVersionInfo().replace("DriverVersion=", "driver ").trim() + ")").collect(Collectors.joining(", ")));
			out.add("PC memory=" + Math.round(hw.getMemory().getTotal() / 1073741824.0) + " GB, free " + Math.round(hw.getMemory().getAvailable() / 1073741824.0) + " GB");
		} catch (Throwable e) { // auf manchen Systemen gibt es die Abfrage nicht
			out.add("Computer parts=could not be read");
		}
		parts = String.join("\n", out);
		return parts;
	}

	static void add(JsonObject o) {
		Minecraft mc = Minecraft.getInstance();
		if (Settings.REP_PC.bool()) {
			String p = parts;
			for (String l : (p == null || p.isEmpty() ? parts() : p).split("\n")) {
				int e = l.indexOf('=');
				o.addProperty(l.substring(0, e), l.substring(e + 1));
			}
			o.addProperty("Screen", mc.getWindow().getScreenWidth() + " x " + mc.getWindow().getScreenHeight() + ", " + mc.getWindow().getRefreshRate() + " Hz");
		}
		if (Settings.REP_GAME.bool()) {
			try {
				Path f = mc.gameDirectory.toPath().resolve("options.txt");
				o.addProperty("Game settings", Files.readAllLines(f, StandardCharsets.UTF_8).stream().filter(l -> l.indexOf(':') > 0 && OPTIONS.contains(l.substring(0, l.indexOf(':')))).map(l -> l.replace("\"", "").replaceFirst(":", " "))
						.collect(Collectors.joining(", ")));
			} catch (IOException | RuntimeException e) {
				o.addProperty("Game settings", "could not be read");
			}
		}
		if (Settings.REP_JENOXX.bool()) {
			o.addProperty("JenoXx mods on", ClientModule.ALL.stream().filter(m -> m.enabled && !m.menuHidden && !m.pageOnly).map(m -> m.id).collect(Collectors.joining(", ")));
		}
		if (Settings.REP_FPS.bool()) {
			int n = Math.min(seen, FPS.length);
			if (n > 0) {
				int[] f = java.util.Arrays.copyOf(FPS, n);
				java.util.Arrays.sort(f);
				o.addProperty("FPS", "usual " + f[n / 2] + ", lowest " + f[0] + ", highest " + f[n - 1] + " (last " + (n < 60 ? n + " s" : n / 60 + " min") + ")");
			} else {
				o.addProperty("FPS", "not played yet");
			}
		}
	}
}
