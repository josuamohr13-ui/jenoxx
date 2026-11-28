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
	/** Unter ~200 Ticks beginnt Nachtsicht zu flackern, daher rechtzeitig erneuern. */
	private static final int REFRESH_THRESHOLD = 240;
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

		if (!active && zoomCur <= 0.001f) {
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

	/** Aktueller Ziel-Zoomfaktor (1.0 = kein Zoom). */
	public static double zoomFactor() {
		return (scrollFactor > 0 ? scrollFactor : Settings.ZOOM_FACTOR.get()) / 10.0;
	}

	/** Mausrad waehrend des Zooms: veraendert den Zoom statt die Hotbar zu wechseln. true = Ereignis verbraucht. */
	public static boolean handleScroll(double dy) {
		Minecraft mc = Minecraft.getInstance();
		if (dy == 0 || mc.player == null || mc.screen != null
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
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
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
		freelookYaw += (float) (yaw * 0.15 * speed);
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

	/** Fullbright ueber einen rein clientseitigen Nachtsicht-Effekt (ohne Icon/Partikel). */
	public static void updateFullbright(Minecraft mc, boolean enabled) {
		if (mc.player == null) {
			nightVisionApplied = false;
			return;
		}
		if (enabled) {
			MobEffectInstance current = mc.player.getEffect(MobEffects.NIGHT_VISION);
			if (current == null || current.getDuration() < REFRESH_THRESHOLD) {
				mc.player.addEffect(new MobEffectInstance(
						MobEffects.NIGHT_VISION, NIGHT_VISION_TICKS, 0, false, false, false));
			}
			nightVisionApplied = true;
		} else if (nightVisionApplied) {
			mc.player.removeEffect(MobEffects.NIGHT_VISION);
			nightVisionApplied = false;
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

	/** Wird vom Mixin aufgerufen: liefert die angezeigte Tageszeit. */
	public static long visualDayTime(long real) {
		if (!Settings.TIME.enabled || !timeRunning) {
			return real;
		}
		return (long) timeClock;
	}

	// =================== Wetter ===================

	public static float visualRain(float real) {
		if (!Settings.WEATHER.enabled) {
			return real;
		}
		return Settings.WEATHER_TYPE.get() == 0 ? 0f : Settings.WEATHER_INTENSITY.get() / 100f;
	}

	public static float visualThunder(float real) {
		if (!Settings.WEATHER.enabled) {
			return real;
		}
		return Settings.WEATHER_TYPE.get() == 2 ? 1f : 0f;
	}
}
