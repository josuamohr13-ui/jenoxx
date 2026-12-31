package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Wie viele FPS kostet oder bringt eine Mod? In den Einstellungen wird sie im Hintergrund ein paar Mal kurz aus- und angeschaltet
 * und die echte Zeit je Bild verglichen. Das Ergebnis wird auf die FPS umgerechnet, die das Spiel ohne Menue hatte.
 */
final class FpsCheck {
	private static final int PHASES = 6;
	private static final long PHASE = 420_000_000L, SETTLE = 130_000_000L;
	/** Hier wuerde Umschalten etwas neu laden, das Fenster aendern oder etwas beenden. */
	private static final Set<String> NOT = Set.of("watch_together", "clear_lava", "clear_water", "borderless", "clips", "cloud_sync", "custom_inventory", "textures", "live_preview", "motion_blur",
			"host_world", "streamer", "voice_overlay", "zoom", "freelook", "cosmetics", "client");

	/** Zeit je Bild in ms, mit und ohne die Mod. */
	record Result(double on, double off) {}

	private static final Map<String, Result> DONE = new HashMap<>();
	private static ClientModule module;
	private static boolean was, vsync;
	private static int phase;
	private static long phaseAt, frameAt;
	private static final double[][] TIMES = new double[2][4096];
	private static final int[] N = new int[2];
	/** Bild-Zeit im Spiel ohne Menue (gleitend, ms). */
	private static double game;

	private FpsCheck() {}

	static boolean can(ClientModule m) {
		return Settings.LIVE_PREVIEW.enabled && Settings.LP_FPS.bool() && !NOT.contains(m.id) && !m.pageOnly;
	}

	/** Wird gerade gemessen? Dann ohne FPS-Grenze. */
	static boolean running() {
		return module != null;
	}

	/** Ist die Mod an? (waehrend der Messung: wie vorher) */
	static boolean on(ClientModule m) {
		return module == m ? was : m.enabled;
	}

	/** In jedem Bild. */
	static void frame() {
		long now = System.nanoTime();
		double ms = (now - frameAt) / 1e6;
		frameAt = now;
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() == null && mc.level != null && ms < 100) {
			game = game == 0 ? ms : game + (ms - game) * 0.01;
		}
		if (module == null) {
			return;
		}
		if (!(mc.gui.screen() instanceof ModSettingsScreen) || !mc.isWindowActive() && !test) {
			cancel();
			return;
		}
		if (now - phaseAt > SETTLE && ms < 100) {
			int k = phase & 1;
			if (N[k] < TIMES[k].length) {
				TIMES[k][N[k]++] = ms;
			}
		}
		if (now - phaseAt > PHASE) {
			if (++phase >= PHASES) {
				ClientModule m = module;
				cancel();
				double same = middle(0), other = middle(1);
				if (same > 0 && other > 0) {
					DONE.put(m.id, was ? new Result(same, other) : new Result(other, same));
				}
				return;
			}
			phaseAt = now;
			module.enabled = was ^ (phase & 1) == 1;
		}
	}

	static boolean test; // Messung auch ohne Fokus (nur fuer Tests)

	/** Mittlere Zeit ohne die langsamsten und schnellsten Bilder. */
	private static double middle(int k) {
		int n = N[k];
		if (n < 12) {
			return 0;
		}
		double[] t = Arrays.copyOf(TIMES[k], n);
		Arrays.sort(t);
		double sum = 0;
		int a = n / 10, b = n - n / 10;
		for (int i = a; i < b; i++) {
			sum += t[i];
		}
		return sum / (b - a);
	}

	/** Abbrechen, die Mod steht danach wieder wie vorher. */
	static void cancel() {
		if (module != null) {
			module.enabled = was;
			module = null;
			if (vsync) {
				vsync = false;
				Minecraft.getInstance().options.enableVsync().set(true);
			}
		}
	}

	static void start(ClientModule m) {
		cancel();
		Minecraft mc = Minecraft.getInstance();
		if (!can(m) || mc.level == null) {
			return;
		}
		module = m;
		if (mc.options.enableVsync().get()) { // sonst waeren alle Zahlen gleich
			vsync = true;
			mc.options.enableVsync().set(false);
		}
		was = m.enabled;
		phase = 0;
		N[0] = N[1] = 0;
		phaseAt = System.nanoTime() + 250_000_000L; // erst das Menue aufgehen lassen
	}

	static void forget(ClientModule m) {
		DONE.remove(m.id);
	}

	static Result result(ClientModule m) {
		return DONE.get(m.id);
	}

	/** FPS mit und ohne die Mod: {mit, ohne}. */
	static int[] fps(ClientModule m) {
		Result r = DONE.get(m.id);
		if (r == null) {
			return null;
		}
		double menu = on(m) ? r.on : r.off, base = game > 0 ? Math.min(game, menu) : menu, d = r.on - r.off;
		// Unterschied im Menue gemessen, auf das Spiel ohne Menue umgerechnet
		double on = on(m) ? base : base + d, off = on(m) ? base - d : base;
		double least = base * 0.15;
		return new int[] {(int) Math.round(1000 / Math.max(least, on)), (int) Math.round(1000 / Math.max(least, off))};
	}

	/** Mit der Maus angeklickt: neu messen. */
	static void again(ClientModule m) {
		forget(m);
		start(m);
	}

	/** Zeile unter der Vorschau. */
	static void draw(GuiGraphicsExtractor g, Font font, ClientModule m, int x, int y, int w, boolean hover) {
		if (module != m && !failed.equals(m.id)) { // bei jedem Oeffnen einmal
			failed = m.id;
			start(m);
		}
		Ui.fill(g, x, y, w, 20, 8, hover ? Ui.TILE_HOVER : Ui.TILE);
		int[] v = module == m ? null : fps(m);
		if (v == null) {
			String s = module == m ? "Measuring FPS ..." : "Measure FPS";
			Ui.textScaled(g, font, s, Ui.REG, x + (w - Ui.width(font, s) * 0.85f) / 2, y + 6.5f, Ui.DIM, 0.85f);
			if (module == m) {
				Ui.fill(g, x + 8, y + 17, Math.round((w - 16) * Math.min(1f, (phase + 0.5f) / PHASES)), 1, 0, Ui.BLUE);
			}
			return;
		}
		int d = v[0] - v[1];
		boolean same = Math.abs(d) < Math.max(3, v[1] * 0.03);
		int good = 0xFF34C759, bad = PanelScreen.RED;
		half(g, font, "Off", v[1], same ? Ui.DIM : d < 0 ? good : bad, x, y, w / 2);
		half(g, font, "On", v[0], same ? Ui.DIM : d < 0 ? bad : good, x + w / 2, y, w / 2);
		Ui.fill(g, x + w / 2, y + 5, 1, 10, 0, Ui.LINE);
	}

	private static String failed = "";

	/** Neues Einstellungs-Fenster: wieder von selbst messen, wenn noch nichts bekannt ist. */
	static void opened() {
		failed = "";
	}

	private static void half(GuiGraphicsExtractor g, Font font, String name, int fps, int color, int x, int y, int w) {
		String n = fps + " FPS";
		float k = Math.min(0.85f, (w - 8f) / (Ui.width(font, name) + 5 + Ui.width(font, n, Ui.BOLD)));
		float all = (Ui.width(font, name) + 5 + Ui.width(font, n, Ui.BOLD)) * k, at = x + (w - all) / 2;
		Ui.textScaled(g, font, name, Ui.REG, at, y + 6.5f, Ui.DIM, k);
		Ui.textScaled(g, font, n, Ui.BOLD, at + (Ui.width(font, name) + 5) * k, y + 6.5f, color, k);
	}
}
