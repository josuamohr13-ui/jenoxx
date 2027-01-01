package dev.jenoxx.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Zustand und Logik der rein visuellen Funktionen: Zoom, Fullbright, Zeit und Wetter. */
public final class Features {
	// ---- Zoom ----
	private static float zoomPrev = 0f;
	private static float zoomCur = 0f;
	private static boolean cinematicApplied = false;
	/** Zuletzt tatsaechlich verwendeter Welt-FOV in Grad (fuer die Projektion von Beschriftungen). */
	public static float lastFov = 0f;

	/** Mausrad-Zoom: aktueller Zoomfaktor in Zehnteln (&lt; 0 = Wert aus den Einstellungen). */
	private static float scrollFactor = -1f;

	// ---- Freelook ----
	public static boolean freelookOn = false;
	public static float freelookYaw = 0f;
	public static float freelookPitch = 0f;
	private static CameraType savedCamera = null;

	// ---- Fullbright ----
	private static final int NIGHT_VISION_TICKS = 400;
	private static boolean nightVisionApplied = false;

	// ---- Zeit ----
	private static double timeClock = 6000;
	private static boolean timeRunning = false;
	private static boolean lastFreeze = true;

	private Features() {}

	// =================== Zoom ===================

	public static void tickZoom(Minecraft mc, boolean active) {
		zoomPrev = zoomCur;
		float target = active ? 1f : 0f;
		if (Settings.ZOOM_SMOOTH.bool()) {
			float speed = 0.08f + Settings.ZOOM_SPEED.get() * 0.06f;
			zoomCur += (target - zoomCur) * speed;
			if (Math.abs(target - zoomCur) < 0.002f) {
				zoomCur = target;
			}
		} else {
			zoomCur = target;
			zoomPrev = target;
		}

		if (!active && zoomCur <= 0.001f && !Settings.ZOOM_KEEP.bool()) {
			scrollFactor = -1f; // beim naechsten Zoom wieder mit dem eingestellten Faktor starten
		}

		boolean wantCinematic = active && Settings.ZOOM_CINEMATIC.bool();
		if (wantCinematic && !cinematicApplied) {
			mc.options.smoothCamera = true;
			cinematicApplied = true;
		} else if (!wantCinematic && cinematicApplied) {
			mc.options.smoothCamera = false;
			cinematicApplied = false;
		}
	}

	/** Wird vom GameRenderer-Mixin aufgerufen: verkleinert den FOV passend zum Zoom. */
	public static float applyZoom(float fovDegrees, float partialTick) {
		float amount = Mth.lerp(partialTick, zoomPrev, zoomCur);
		if (amount <= 0.001f || !Settings.ZOOM.enabled) {
			return fovDegrees;
		}
		double factor = 1.0 + (zoomFactor() - 1.0) * amount;
		double half = Math.toRadians(fovDegrees) / 2.0;
		return (float) Math.toDegrees(2.0 * Math.atan(Math.tan(half) / factor));
	}

	/** Wird gerade gezoomt? */
	public static boolean zooming() {
		return Settings.ZOOM.enabled && zoomCur > 0.01f;
	}

	/** Mausgeschwindigkeit beim Zoomen (1 = normal). */
	public static double mouseFactor() {
		return zooming() ? Mth.lerp(zoomCur, 1.0, Settings.ZOOM_SENS.get() / 100.0) : 1.0;
	}

	/** Aktueller Ziel-Zoomfaktor (1.0 = kein Zoom). */
	public static double zoomFactor() {
		return (scrollFactor > 0 ? scrollFactor : Settings.ZOOM_FACTOR.get()) / 10.0;
	}

	/** Mausrad waehrend des Zooms: veraendert den Zoom statt die Hotbar zu wechseln. true = Ereignis verbraucht. */
	public static boolean handleScroll(double dy) {
		Minecraft mc = Minecraft.getInstance();
		if (dy == 0 || mc.player == null || mc.gui.screen() != null
				|| !Settings.ZOOM.enabled || !Settings.ZOOM.active || !Settings.ZOOM_SCROLL.bool()) {
			return false;
		}
		float cur = scrollFactor > 0 ? scrollFactor : Settings.ZOOM_FACTOR.get();
		float step = Settings.ZOOM_SCROLL_STEP.get();
		cur += (float) Mth.clamp(dy, -3, 3) * step;
		scrollFactor = Mth.clamp(cur, 11f, Math.max(20f, Settings.ZOOM_MAX.get()));
		return true;
	}

	/** Aktueller FOV (Grad) fuer die 3D-Projektion. */
	public static float currentFov(Minecraft mc) {
		return lastFov > 1f ? lastFov : mc.options.fov().get();
	}

	// =================== Freelook ===================

	/** Wird jeden Tick aufgerufen: schaltet Freelook ein/aus (inkl. optionaler 3rd-Person-Ansicht). */
	public static void tickFreelook(Minecraft mc, boolean want) {
		if (mc.player == null) {
			freelookOn = false;
			savedCamera = null;
			return;
		}
		if (want && !freelookOn) {
			freelookOn = true;
			freelookYaw = mc.player.getYRot();
			freelookPitch = mc.player.getXRot();
			savedCamera = null;
			if (Settings.FREELOOK_THIRD.bool() && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
				savedCamera = CameraType.FIRST_PERSON;
				mc.options.setCameraType(Settings.FREELOOK_VIEW.get() == 1 ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
			}
		} else if (!want && freelookOn) {
			freelookOn = false;
			if (savedCamera != null) {
				mc.options.setCameraType(savedCamera);
				savedCamera = null;
			}
		}
	}

	/** Mausbewegung: dreht nur die Kamera (Entity.turn des Spielers wird dafuer abgefangen). */
	public static void freelookTurn(double yaw, double pitch) {
		float speed = Settings.FREELOOK_SPEED.get() / 100f;
		freelookYaw += (float) (yaw * 0.15 * speed) * (Settings.FREELOOK_INVERT_X.bool() ? -1 : 1);
		float dp = (float) (pitch * 0.15 * speed);
		freelookPitch = Mth.clamp(freelookPitch + (Settings.FREELOOK_INVERT.bool() ? -dp : dp), -90f, 90f);
	}

	public static void reset(Minecraft mc) {
		if (freelookOn) {
			freelookOn = false;
			if (savedCamera != null) {
				mc.options.setCameraType(savedCamera);
				savedCamera = null;
			}
		}
		if (cinematicApplied) {
			mc.options.smoothCamera = false;
			cinematicApplied = false;
		}
		zoomPrev = 0f;
		zoomCur = 0f;
	}

	// =================== Fullbright ===================

	/** true, solange Minecraft gerade die Lichttabelle berechnet (LightTextureMixin). */
	public static boolean inLightUpdate = false;
	/** Helligkeit wurde geaendert: die Lichttabelle im naechsten Bild neu rechnen. */
	public static boolean lightChanged = false;
	private static int lastStrength;

	/**
	 * Fullbright: Minecraft bekommt bei der Lichtberechnung einen sehr hohen Helligkeitswert (Gamma)
	 * statt des eingestellten - die gespeicherte Helligkeits-Option bleibt unveraendert (OptionInstanceMixin).
	 */
	public static Double fullbrightGamma() {
		double v = Settings.FB_STRENGTH.get() / 100.0 * brightCur;
		return v > 1.0 ? v : null;
	}

	/** Fullbright 0..1 (weich ein- und ausgeblendet). */
	private static float brightCur;

	/** Soll es hier gerade hell sein? (immer / nur im Dunkeln / nur unter der Erde) */
	private static boolean brightHere(Minecraft mc) {
		int where = Settings.FB_WHERE.get();
		if (where == 0) {
			return true;
		}
		var pos = net.minecraft.core.BlockPos.containing(mc.player.getEyePosition());
		int sky = mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos);
		if (where == 2) {
			return sky == 0 || (sky < 5 && mc.player.getY() < mc.level.getSeaLevel());
		}
		long t = Math.floorMod(mc.level.getOverworldClockTime(), 24000L);
		int sun = t > 12800 && t < 23200 ? Math.min(sky, 4) : sky;
		// etwas Spielraum, damit es an der Grenze nicht flackert
		return Math.max(sun, mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos)) < (brightCur > 0.5f ? 10 : 7);
	}

	/** Entfernt den Nachtsicht-Effekt aelterer Versionen (Fullbright lief frueher darueber). */
	public static void updateFullbright(Minecraft mc, boolean enabled) {
		float want = enabled && mc.player != null && mc.level != null && brightHere(mc) ? 1f : 0f;
		float before = brightCur * Settings.FB_STRENGTH.get();
		brightCur = Settings.FB_FADE.bool() && mc.player != null ? Mth.clamp(want, brightCur - 0.1f, brightCur + 0.1f) : want;
		lightChanged |= before != brightCur * Settings.FB_STRENGTH.get() || lastStrength != Settings.FB_STRENGTH.get();
		lastStrength = Settings.FB_STRENGTH.get();
		if (mc.player == null) {
			nightVisionApplied = false;
			return;
		}
		if (!nightVisionApplied) {
			MobEffectInstance current = mc.player.getEffect(MobEffects.NIGHT_VISION);
			// unser alter Effekt: unsichtbar, ohne Partikel, kurze Dauer
			if (current != null && !current.isVisible() && !current.showIcon() && current.getDuration() <= NIGHT_VISION_TICKS) {
				mc.player.removeEffect(MobEffects.NIGHT_VISION);
			}
			nightVisionApplied = true; // nur einmal pro Welt pruefen
		}
	}

	// =================== Zeit ===================

	public static void tickTime() {
		if (!Settings.TIME.enabled) {
			timeRunning = false;
			return;
		}
		boolean freeze = Settings.TIME_FREEZE.bool();
		double base = Settings.selectedDayTime();
		if (freeze) {
			timeClock = base;
		} else {
			if (!timeRunning || lastFreeze) {
				timeClock = base;
			}
			timeClock += Settings.TIME_SPEED.get() / 10.0;
		}
		lastFreeze = freeze;
		timeRunning = true;
	}

	/** Tasten: Uhrzeit um eine Stunde weiter oder zurueck. */
	public static void shiftTime(int ticks) {
		int t = Math.floorMod(Settings.TIME_FREEZE.bool() ? Settings.selectedDayTime() + ticks : (int) (timeClock + ticks), 24000);
		if (Settings.TIME_FREEZE.bool()) {
			Settings.TIME_PRESET.set(0);
			Settings.TIME_VALUE.set(Math.min(23900, t));
			Settings.save();
		} else {
			timeClock = t;
		}
		tell("Time: " + Settings.formatDayTime(t));
	}

	/** Taste: naechstes Wetter. */
	public static void nextWeather() {
		Settings.WEATHER_TYPE.set((Settings.WEATHER_TYPE.get() + 1) % 3);
		Settings.save();
		tell("Weather: " + new String[] {"Clear", "Rain", "Thunderstorm"}[Settings.WEATHER_TYPE.get()]);
	}

	private static void tell(String s) {
		Minecraft.getInstance().gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal(s), false);
	}

	/** Wird vom Mixin aufgerufen: liefert die angezeigte Tageszeit. */
	public static long visualDayTime(long real) {
		if (!Settings.TIME.enabled || !timeRunning) {
			return real;
		}
		return (long) timeClock;
	}

	// =================== Wetter ===================

	private static float rainCur = -1, thunderCur;
	private static long weatherAt;

	/** Wetter weich angleichen (etwa 3 Sekunden fuer den ganzen Weg). */
	private static void moveWeather(float rain, float thunder) {
		long now = System.nanoTime();
		float step = weatherAt == 0 ? 1f : Math.min(1f, (now - weatherAt) / 3e9f);
		weatherAt = now;
		float wantRain = Settings.WEATHER_TYPE.get() == 0 ? 0f : Settings.WEATHER_INTENSITY.get() / 100f;
		float wantThunder = Settings.WEATHER_TYPE.get() == 2 ? Settings.WEATHER_THUNDER.get() / 100f : 0f;
		if (rainCur < 0) {
			rainCur = rain;
			thunderCur = thunder;
		}
		boolean smooth = Settings.WEATHER_SMOOTH.bool();
		rainCur = smooth ? Mth.clamp(wantRain, rainCur - step, rainCur + step) : wantRain;
		thunderCur = smooth ? Mth.clamp(wantThunder, thunderCur - step, thunderCur + step) : wantThunder;
	}

	public static float visualRain(float real) {
		if (!Settings.WEATHER.enabled) {
			rainCur = -1;
			weatherAt = System.nanoTime();
			return real;
		}
		moveWeather(real, 0f);
		return rainCur;
	}

	public static float visualThunder(float real) {
		if (!Settings.WEATHER.enabled) {
			return real;
		}
		return rainCur < 0 ? (Settings.WEATHER_TYPE.get() == 2 ? 1f : 0f) : thunderCur;
	}
}
