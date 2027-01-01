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
 * und die echte Zeit je Bild verglichen, immer zwei Abschnitte direkt nacheinander (so stoert es nicht, wenn der PC zwischendurch
 * etwas anderes tut). Gerechnet wird auf die FPS, die gerade eben im Spiel standen.
 */
public final class FpsCheck {
	/** Dieses Bild wird nur gemessen: ohne Menue und nicht angezeigt (das letzte mit Menue bleibt stehen). */
	private static volatile boolean still;
	private static boolean before, hooked;
	private static long drawnAt;
	private static final java.util.ArrayDeque<Long> FENCES = new java.util.ArrayDeque<>();
	private static final int LEAST = 4, MOST = 14;
	private static final long PHASE = 380_000_000L, SETTLE = 130_000_000L;
	/** Hier wuerde Umschalten etwas neu laden, das Fenster aendern oder etwas beenden. */
	private static final Set<String> NOT = Set.of("watch_together", "clear_lava", "clear_water", "borderless", "clips", "cloud_sync", "custom_inventory", "textures", "live_preview", "motion_blur",
			"host_world", "streamer", "voice_overlay", "zoom", "freelook", "cosmetics", "client");

	/** Unterschiede in ms je Bild (mit der Mod minus ohne), ein Wert je Paar; dazu die Zeit je Bild im Menue. */
	private static final class Found {
		final java.util.List<Double> diff = new java.util.ArrayList<>();
		double menu;
	}

	/** Sieht man nur an der eigenen Figur: beim Messen schaut die Kamera kurz von hinten darauf, sonst waere der Unterschied immer 0. */
	private static final Set<String> BODY = Set.of("wavy_capes", "skin_layers", "nametags", "tier_tagger", "nick", "glint", "hitbox", "plus", "shield_status");
	private static net.minecraft.client.CameraType view;

	private static final Map<String, Found> DONE = new HashMap<>();
	private static ClientModule module;
	private static boolean was, vsync;
	private static int phase;
	private static long phaseAt, frameAt;
	private static final double[] TIMES = new double[4096];
	private static int n, pairs;
	private static double first;
	/** Bild-Zeit im Spiel ohne Menue (Mittel der letzten Sekunden, ms) - dieselbe Zahl wie auf der FPS-Anzeige. */
	private static double game, lastFrames, lastMs;
	/** Fuer die Zeile im Log: Bilder, Zeit und langsame Bilder seit dem Beitritt. */
	private static long all;
	private static double allMs;
	private static int slow;

	private FpsCheck() {}

	/**
	 * Beim Messen: das Glas-Menue braucht selbst so viel Grafikleistung, dass man die Mod darin nicht mehr sieht.
	 * Darum wird es dann nur 30-mal je Sekunde gezeichnet und gezeigt, die Bilder dazwischen sind genau wie im Spiel.
	 */
	public static boolean still() {
		return still;
	}

	/** Vor dem Anzeigen des fertigen Bilds: soll es auf den Bildschirm? */
	public static boolean present() {
		hooked = true;
		if (!still) {
			if (!FENCES.isEmpty()) {
				FENCES.forEach(org.lwjgl.opengl.GL32::glDeleteSync);
				FENCES.clear();
			}
			return true;
		}
		// Ohne Anzeigen wuerde nichts mehr auf die Grafikkarte warten: hoechstens zwei Bilder Vorsprung
		FENCES.add(org.lwjgl.opengl.GL32.glFenceSync(org.lwjgl.opengl.GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0));
		if (FENCES.size() > 2) {
			long f = FENCES.poll();
			org.lwjgl.opengl.GL32.glClientWaitSync(f, org.lwjgl.opengl.GL32.GL_SYNC_FLUSH_COMMANDS_BIT, 100_000_000L);
			org.lwjgl.opengl.GL32.glDeleteSync(f);
		}
		return false;
	}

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
		if (mc.gui.screen() == null && mc.level != null && ms < 100 && (mc.isWindowActive() || test)) {
			double old = Math.exp(-ms / 3000); // Bilder durch Zeit, sonst zaehlen einzelne Ruckler viel zu stark
			lastFrames = lastFrames * old + 1;
			lastMs = lastMs * old + ms;
			game = lastMs / lastFrames;
			all++;
			allMs += ms;
			if (ms > 16.7) {
				slow++;
			}
		}
		if (module == null) {
			return;
		}
		if (!(mc.gui.screen() instanceof ModSettingsScreen) || !mc.isWindowActive() && !test) {
			cancel();
			return;
		}
		boolean clean = !hooked || still && before;
		before = still;
		still = hooked && now - drawnAt < 33_000_000L;
		if (!still) {
			drawnAt = now;
		}
		if (clean && now - phaseAt > SETTLE && ms < 100 && n < TIMES.length) {
			TIMES[n++] = ms;
		}
		if (now - phaseAt > PHASE) {
			double t = middle();
			n = 0;
			boolean on = module.enabled;
			if ((phase & 1) == 0) {
				first = t;
				module.enabled = !on;
			} else { // zweiter Teil vom Paar; das naechste faengt so an, wie dieses aufhoert
				Found f = DONE.computeIfAbsent(module.id, k -> new Found());
				if (first > 0 && t > 0) {
					f.diff.add(on ? t - first : first - t);
					if (f.diff.size() > 24) {
						f.diff.remove(0);
					}
					double m = on == was ? t : first;
					f.menu = f.menu == 0 ? m : f.menu + (m - f.menu) * 0.3;
				}
				pairs++;
				if (pairs >= MOST || pairs >= LEAST && f.diff.size() >= LEAST && error(f) < 0.012 * Math.max(0.5, base(f))) {
					cancel();
					return;
				}
			}
			phase++;
			phaseAt = now;
		}
	}

	private static double base(Found f) {
		return game > 0 ? game : f.menu;
	}

	private static double median(java.util.List<Double> l) {
		double[] d = l.stream().mapToDouble(x -> x).sorted().toArray();
		return d.length == 0 ? 0 : (d[(d.length - 1) / 2] + d[d.length / 2]) / 2;
	}

	/** Wie unsicher ist der Unterschied noch (ms)? */
	private static double error(Found f) {
		double m = median(f.diff);
		return 1.48 * median(f.diff.stream().map(x -> Math.abs(x - m)).toList()) * 1.25 / Math.sqrt(f.diff.size());
	}

	/** Einmal je Tick: nach dem Verlassen der Welt steht im Log, wie schnell das Spiel lief (nur auf diesem PC). */
	static void tick(Minecraft mc) {
		if (mc.level == null && all > 2000) {
			JenoXxClient.LOGGER.info("FPS: Mittel {}, {} von {} Bildern unter 60 FPS, Fenster {}x{}, Grenze {}, Treiber-Grenze {}, Rahmenlos {}", Math.round(1000 * all / allMs), slow, all, mc.getWindow().getWidth(), mc.getWindow().getHeight(),
					mc.options.framerateLimit().get(), Integer.getInteger("jenoxx.fpscap", 0), Borderless.info());
			all = 0;
			allMs = 0;
			slow = 0;
		}
	}

	static boolean test; // Messung auch ohne Fokus (nur fuer Tests)

	/** Mittlere Zeit ohne die langsamsten und schnellsten Bilder. */
	private static double middle() {
		if (n < 8) {
			return 0;
		}
		double[] t = Arrays.copyOf(TIMES, n);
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
		still = before = false;
		if (module != null) {
			module.enabled = was;
			module = null;
			if (view != null) {
				Minecraft.getInstance().options.setCameraType(view);
				view = null;
			}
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
		if (BODY.contains(m.id) && mc.options.getCameraType().isFirstPerson()) {
			view = mc.options.getCameraType();
			mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
		}
		was = m.enabled;
		phase = 0;
		pairs = 0;
		n = 0;
		phaseAt = System.nanoTime() + 250_000_000L; // erst das Menue aufgehen lassen
	}

	static void forget(ClientModule m) {
		DONE.remove(m.id);
	}

	/** FPS mit und ohne die Mod: {mit, ohne}; zweimal dieselbe Zahl = kein messbarer Unterschied. */
	static int[] fps(ClientModule m) {
		Found f = DONE.get(m.id);
		if (f == null || f.diff.size() < LEAST) {
			return null;
		}
		double base = base(f), d = median(f.diff);
		if (Math.abs(d) < 1.8 * error(f) || Math.abs(d) < base * 0.005) {
			d = 0;
		}
		// Unterschied im Menue gemessen, auf das Spiel ohne Menue umgerechnet
		double on = on(m) ? base : base + d, off = on(m) ? base - d : base, least = base * 0.3;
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
		int[] v = module == m && pairs < LEAST ? null : fps(m);
		if (v == null) {
			String s = module == m ? "Measuring FPS ..." : "Measure FPS";
			Ui.textScaled(g, font, s, Ui.REG, x + (w - Ui.width(font, s) * 0.85f) / 2, y + 6.5f, Ui.DIM, 0.85f);
			if (module == m) {
				Ui.fill(g, x + 8, y + 17, Math.round((w - 16) * Math.min(1f, (phase + 0.5f) / (LEAST * 2))), 1, 0, Ui.BLUE);
			}
			return;
		}
		int d = v[0] - v[1];
		boolean same = d == 0;
		if (same) { // zwei gleiche Zahlen sagen niemandem etwas
			String a = v[0] + " FPS", s = "with and without";
			int all = Ui.width(font, a, Ui.BOLD) + 6 + Ui.width(font, s);
			float k = Math.min(0.85f, (w - 12f) / all), at = x + (w - all * k) / 2;
			Ui.textScaled(g, font, a, Ui.BOLD, at, y + 6.5f, 0xFF34C759, k);
			Ui.textScaled(g, font, s, Ui.REG, at + (Ui.width(font, a, Ui.BOLD) + 6) * k, y + 6.5f, Ui.DIM, k);
			return;
		}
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
