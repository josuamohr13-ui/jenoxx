package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

/**
 * Custom Sky: faerbt Himmel, Horizont-Dunst (Nebel), Sonnenauf-/untergang und Sterne nach einer Vorlage um.
 * Nur Farb-Mathematik - die Mixins der einzelnen Versionen reichen die Vanilla-Farben durch.
 * Die Tageszeit wird aus der Helligkeit der Vanilla-Farbe abgelesen, Regen aus ihrer Saettigung:
 * so bleiben Tag/Nacht-Wechsel, Gewitter und Daemmerung erhalten, nur in den neuen Farben.
 */
public final class CustomSky {
	/** Vorlagen: Tag (Zenit), Horizont/Dunst am Tag, Nacht, Sonnenuntergang, Sterne-Faktor x100. */
	private record Preset(int day, int haze, int night, int sunset, int stars) {}

	private static final Preset[] PRESETS = {
			null, // 0 = Eigene Farben
			null, // 1 = Realistisch (veraendert die Vanilla-Farben statt sie zu ersetzen)
			new Preset(0x4F9BFF, 0xD3E8FF, 0x050B1E, 0xFF9447, 150),   // Clear Blue
			new Preset(0xF0935F, 0xFFD3A8, 0x1B0C26, 0xFF4A6A, 120),   // Golden Hour
			new Preset(0x9D7BFF, 0xE3D4FF, 0x110A2B, 0xFF6FD2, 170),   // Purple Dream
			new Preset(0xFF9FCB, 0xFFE3F0, 0x2A0F24, 0xFFC36E, 140),   // Cotton Candy
			new Preset(0x46CFA0, 0xD0F7E7, 0x03190F, 0xFFB65A, 150),   // Aurora Green
			new Preset(0xC23A3A, 0xEBA4A0, 0x190204, 0xFF3300, 90),    // Blood Moon
			new Preset(0x1C2648, 0x34416A, 0x020309, 0x6B5BFF, 260),   // Eternal Night
			new Preset(0x2E7FE0, 0x9FD4FF, 0x00172E, 0x3DE0FF, 130),   // Deep Ocean
	};
	public static final String[] NAMES = {"Custom", "Realistic", "Clear Blue", "Golden Hour", "Purple Dream",
			"Cotton Candy", "Aurora Green", "Blood Moon", "Eternal Night", "Deep Ocean"};

	/** Vanilla-Bezug: Ebenen-Himmel am Tag und sein Horizont. */
	private static final float SKY_REF = lum(0x78A7FF), FOG_REF = lum(0xC0D8FF);

	private CustomSky() {}

	/** Himmel dieser Welt: 0 = Oberwelt, 1 = Server-Welt mit anderem (oder ohne) Himmel, 2 = Ende, 3 = Nether. */
	private static int place;
	private static Object placeType, placeName;

	private static int place(Level level) {
		var type = level.dimensionType();
		var key = level.dimension();
		if (type == placeType && key == placeName) {
			return place;
		}
		boolean over = type.skybox() == net.minecraft.world.level.dimension.DimensionType.Skybox.OVERWORLD;
		String name = level.dimension().identifier().getPath();
		placeType = type;
		placeName = key;
		// Server nennen ihre Welten, wie sie wollen, und nehmen fuer Lobbys oft den Typ vom Ende (kein Boden, kein Wetter)
		place = Level.NETHER.equals(key) || type.hasCeiling() && !over ? 3
				: Level.END.equals(key) || !over && (name.equals("the_end") || name.endsWith("_end")) ? 2 : over ? 0 : 1;
		return place;
	}

	/** In dieser Welt malt Minecraft selbst keinen normalen Himmel - Custom Sky schon. */
	public static boolean foreign() {
		if (!Settings.CUSTOM_SKY.enabled) {
			return false;
		}
		Level level = Minecraft.getInstance().level;
		return level != null && place(level) > 0 && active();
	}

	/** Ueberall ausser im Nether; im Ende nur auf Wunsch. */
	public static boolean active() {
		if (!Settings.CUSTOM_SKY.enabled) {
			return false;
		}
		Hooks.sky = true;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return false;
		}
		int where = place(mc.level);
		return where < 2 + Settings.SKY_END.get() && (mc.player == null
				|| !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) && !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS));
	}

	/** Helligkeit des Tages (0 = Nacht, 1 = Tag), abgelesen aus der zuletzt gesehenen Himmelsfarbe. */
	private static float daylight = 1;

	/** Tageslicht auf dem Boden der Vorschau: so hell wie gerade in der Welt. */
	static float groundLight() {
		return Math.round((0.12f + 0.88f * daylight) * 12) / 12f;
	}

	/** Helligkeit der Sterne: ein Himmel, der immer zu sehen sein soll, bleibt auch bei Regen und Gewitter. */
	public static float inRain(float brightness) {
		return Settings.SKY_WHEN.get() == 0 && active() && scene() != null ? 1 : brightness;
	}

	/** Gewaehlte Himmel-Welt oder null (nur Farben). */
	static SkyScenes.Scene scene() {
		return MySkies.scene(Settings.SKY_SCENE.get());
	}

	/** Wie stark die Himmel-Welt gerade zu sehen ist (0..1). */
	static float sceneAmount() {
		return scene() == null ? 0 : Settings.SKY_WHEN.get() == 0 ? 1 : 1 - Math.min(1, daylight * 1.6f);
	}

	/** Helle Himmel (Sonnenuntergang, Wolken) werden nachts dunkler. */
	static float sceneLight() {
		SkyScenes.Scene sc = scene();
		return sc == null || !sc.day() ? 1 : 0.28f + 0.72f * daylight;
	}

	private static Preset preset() {
		int p = Settings.SKY_PRESET.get();
		if (p == 0) {
			int day = Settings.SKY_DAY.rgb();
			return new Preset(day, mix(day, 0xFFFFFF, Settings.SKY_HAZE.get() / 100f), Settings.SKY_NIGHT.rgb(),
					Settings.SKY_SUNSET.rgb(), Settings.SKY_STARS.get());
		}
		return p > 0 && p < PRESETS.length ? PRESETS[p] : null;
	}

	private static float strength() {
		return Settings.SKY_STRENGTH.get() / 100f;
	}

	/** Himmelsfarbe (RGB). */
	public static int sky(int rgb) {
		return recolor(rgb, false);
	}

	/** Horizont/Nebel (RGB). */
	public static int fog(int rgb) {
		return horizon = recolor(rgb, true);
	}

	/** Himmel, Horizont und Sonnenuntergang fuer die Vorschau - ohne die Werte der echten Welt zu veraendern. */
	static int[] preview(int sky, int fog, int sunset) {
		float light = daylight;
		int was = horizon;
		try {
			return new int[] {tint(sky, false), Settings.SKY_FOG.bool() ? tint(fog, true) : fog, scene() == null ? sunset(sunset) : sunset};
		} finally {
			daylight = light;
			horizon = was;
		}
	}

	private static int horizon = 0xC0D8FF;

	/** Zuletzt gezeichnete Farbe des Horizonts (RGB) - gleich der Farbe hinter der Welt. */
	static int horizon() {
		return horizon;
	}

	private static int recolor(int rgb, boolean fog) {
		rgb &= 0xFFFFFF;
		if (foreign()) {
			rgb = fog ? 0xC0D8FF : 0x78A7FF; // dort ist der Himmel sonst schwarz: rechnen wie am hellen Tag
		}
		if (!fog) {
			daylight = Math.min(1, lum(rgb) / SKY_REF);
		}
		if (fog && !Settings.SKY_FOG.bool()) {
			return rgb;
		}
		float k = sceneAmount();
		if (k <= 0) {
			return tint(rgb, fog);
		}
		SkyScenes.Scene sc = scene();
		int to = mix(0x04050A, fog ? sc.horizon() : sc.zenith(), sceneLight());
		return k >= 1 ? to : mix(tint(rgb, fog), to, k);
	}

	private static int tint(int rgb, boolean fog) {
		Preset p = preset();
		int out;
		if (p == null) { // Realistisch: tieferes, satteres Blau oben, heller Dunst unten, dunklere Nacht
			float[] hsb = java.awt.Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
			float day = Math.min(1, lum(rgb) / (fog ? FOG_REF : SKY_REF));
			if (fog) {
				hsb[1] = Math.min(1, hsb[1] * 1.1f);
				hsb[2] = hsb[2] * (0.8f + 0.16f * day);
			} else {
				hsb[0] = hsb[0] + (0.61f - hsb[0]) * 0.25f * day; // Richtung Himmelblau
				hsb[1] = Math.min(1, hsb[1] * 1.6f);
				hsb[2] = hsb[2] * (0.5f + 0.3f * day); // Nacht deutlich dunkler, Tag etwas tiefer
			}
			out = java.awt.Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) & 0xFFFFFF;
			// Nachts nicht schwarz, sondern tiefes Petrol-Blau (wie bei Shadern) - Sterne und Wolken heben sich so ab
			float night = 1 - Math.min(1, day * 3);
			if (night > 0 && Settings.SKY_BOX.bool()) {
				int floor = fog ? 0x122029 : 0x0B1A24;
				int r = Math.max((out >> 16) & 255, Math.round(((floor >> 16) & 255) * night));
				int g = Math.max((out >> 8) & 255, Math.round(((floor >> 8) & 255) * night));
				int b = Math.max(out & 255, Math.round((floor & 255) * night));
				out = (r << 16) | (g << 8) | b;
			}
		} else {
			float t = Math.min(1, lum(rgb) / (fog ? FOG_REF : SKY_REF));
			t = t * t * (3 - 2 * t);
			int night = fog ? mix(p.night(), p.haze(), 0.12f) : p.night();
			out = mix(night, fog ? p.haze() : p.day(), t);
			// Regen/Gewitter: Vanilla wird grau - genauso grau werden lassen
			float grey = 1 - Math.min(1, sat(rgb) / (fog ? 0.25f : 0.53f));
			if (grey > 0.05f) {
				int g = (int) (lum(out));
				out = mix(out, (g << 16) | (g << 8) | g, grey * 0.85f);
			}
		}
		return mix(rgb, out, strength());
	}

	/** Sonnenauf-/untergang (ARGB, Alpha = Staerke). */
	public static int sunset(int argb) {
		float k = sceneAmount();
		if (k > 0) {
			return (Math.round(((argb >>> 24) & 255) * (1 - k)) << 24) | (argb & 0xFFFFFF);
		}
		Preset p = preset();
		int a = (argb >>> 24) & 255;
		int out;
		if (p == null) {
			a = Math.min(255, Math.round(a * 1.3f));
			out = mix(argb & 0xFFFFFF, 0xFF6A2B, 0.35f);
		} else {
			out = mix(argb & 0xFFFFFF, p.sunset(), 0.85f);
		}
		int rgb = mix(argb & 0xFFFFFF, out, strength());
		int alpha = Math.round(((argb >>> 24) & 255) + (a - ((argb >>> 24) & 255)) * strength());
		return (alpha << 24) | rgb;
	}

	/** Wolkenfarbe (ARGB oder RGB): in den Farbton der Vorlage tauchen, Helligkeit von Vanilla behalten. */
	public static int clouds(int argb) {
		if (!Settings.SKY_CLOUDS.bool()) {
			return argb;
		}
		Preset p = preset();
		int rgb = argb & 0xFFFFFF;
		int tint;
		float k = sceneAmount();
		if (k > 0.5f) {
			tint = scene().cloud();
		} else if (p == null) {
			tint = 0xFFF6EC; // Realistisch: leicht warmes Weiss
		} else {
			tint = mix(0xFFFFFF, mix(p.haze(), p.day(), 0.35f), 0.6f);
		}
		int r = ((rgb >> 16) & 255) * ((tint >> 16) & 255) / 255;
		int g = ((rgb >> 8) & 255) * ((tint >> 8) & 255) / 255;
		int b = (rgb & 255) * (tint & 255) / 255;
		int out = mix(rgb, (r << 16) | (g << 8) | b, k > 0.5f ? 1 : strength());
		return (argb & 0xFF000000) | out;
	}

	/** Farbe, in die der Nachthimmel (SkyBox) leicht getaucht wird: Realistisch neutral, sonst Farbton der Vorlage. */
	public static int nightTint() {
		Preset p = preset();
		if (p == null) {
			return 0xFFFFFF;
		}
		return mix(0xFFFFFF, mix(p.day(), p.sunset(), 0.25f), 0.3f * strength());
	}

	/** Sterne-Helligkeit (0..1). */
	public static float stars(float v) {
		if (scene() != null) {
			return Settings.SKY_WHEN.get() == 0 ? 1 : Math.min(1, v * 2);
		}
		Preset p = preset();
		float k = p == null ? 1.9f : p.stars() / 100f;
		float out = Math.min(1, v * k);
		if (p != null && p.stars() > 200) {
			out = Math.max(out, 0.35f); // "Eternal Night": Sterne auch am Tag
		}
		return v + (out - v) * strength();
	}

	// ---------- Farb-Helfer ----------

	static float lum(int rgb) {
		return 0.2126f * ((rgb >> 16) & 255) + 0.7152f * ((rgb >> 8) & 255) + 0.0722f * (rgb & 255);
	}

	private static float sat(int rgb) {
		int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
		int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		return max == 0 ? 0 : (max - min) / (float) max;
	}

	static int mix(int a, int b, float t) {
		t = Math.max(0, Math.min(1, t));
		int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
		int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
		int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
		return (r << 16) | (g << 8) | bl;
	}
}
