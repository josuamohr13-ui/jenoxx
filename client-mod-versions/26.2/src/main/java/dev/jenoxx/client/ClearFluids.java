package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;

/**
 * Clear Water und Clear Lava: durchsichtige Oberflaeche und freie Sicht darin.
 * Die Oberflaeche wird schon beim Laden der Texturen durchsichtig gemacht, deshalb geht es auch mit Sodium.
 */
public final class ClearFluids {
	/** Sichtweite ab hier = ganz ohne Nebel. */
	public static final int FREE = 136;

	/** Deckkraft (Prozent), mit der die Texturen gerade geladen sind. */
	private static volatile int water = 100, lava = 100;
	private static int askedWater = 100, askedLava = 100;
	private static int tint = -1;

	private ClearFluids() {}

	private static int wantWater() {
		return Settings.CLEAR_WATER.enabled ? Settings.CW_SURFACE.get() : 100;
	}

	private static int wantLava() {
		return Settings.CLEAR_LAVA.enabled ? Settings.CL_SURFACE.get() : 100;
	}

	/** Eigene Wasserfarbe, -1 = die vom Biom. */
	public static int waterColor() {
		return Settings.CLEAR_WATER.enabled && Settings.CW_TINT.bool() ? Settings.CW_COLOR.argb() & 0xFFFFFF : -1;
	}

	/** Wie {@link #waterColor}, auch wenn die Mod noch aus ist (fuer die Vorschau). */
	static int previewColor() {
		return Settings.CW_TINT.bool() ? Settings.CW_COLOR.argb() & 0xFFFFFF : -1;
	}

	/** Eine Block-Textur wird geladen. @return true, wenn das Bild durchsichtiger geworden ist */
	public static boolean loaded(String path, NativeImage img) {
		boolean w = path.equals("block/water_still") || path.equals("block/water_flow") || path.equals("block/water_overlay");
		if (!w && !path.equals("block/lava_still") && !path.equals("block/lava_flow")) {
			return false;
		}
		Hooks.fluids = true;
		int pct = w ? wantWater() : wantLava();
		if (w) {
			water = pct;
		} else {
			lava = pct;
		}
		if (pct >= 100) {
			return false;
		}
		for (int y = 0; y < img.getHeight(); y++) {
			for (int x = 0; x < img.getWidth(); x++) {
				int c = img.getPixel(x, y), a = c >>> 24;
				if (a > 0) {
					img.setPixel(x, y, Math.max(6, a * pct / 100) << 24 | c & 0xFFFFFF);
				}
			}
		}
		return true;
	}

	/** Ist die Lava-Textur gerade durchsichtig (dann muss Minecraft sie wie Wasser zeichnen)? */
	public static boolean lavaClear() {
		return lava < 100;
	}

	/** Sichtweite in der Fluessigkeit vor den Augen in Bloecken; -1 = nichts aendern, ab {@link #FREE} ohne Nebel. */
	public static int view(Camera camera) {
		if (!Settings.CLEAR_WATER.enabled && !Settings.CLEAR_LAVA.enabled) {
			return -1;
		}
		var p = Minecraft.getInstance().player;
		if (p != null && (p.hasEffect(MobEffects.BLINDNESS) || p.hasEffect(MobEffects.DARKNESS))) {
			return -1;
		}
		FogType type = camera.getFluidInCamera();
		return type == FogType.WATER && Settings.CLEAR_WATER.enabled ? Settings.CW_VIEW.get() : type == FogType.LAVA && Settings.CLEAR_LAVA.enabled ? Settings.CL_VIEW.get() : -1;
	}

	/** Kein blaues Bild vor den Augen unter Wasser? */
	public static boolean noOverlay() {
		return Settings.CLEAR_WATER.enabled && Settings.CW_OVERLAY.bool();
	}

	/** Augen gewoehnen sich sofort ans Wasser? */
	public static boolean eyes() {
		return Settings.CLEAR_WATER.enabled && Settings.CW_EYES.bool();
	}

	/** Feuer vor den Augen weglassen, solange man in Lava steht? */
	public static boolean noFire() {
		var p = Minecraft.getInstance().player;
		return p != null && Settings.CLEAR_LAVA.enabled && Settings.CL_FIRE.bool() && p.isInLava();
	}

	/** Neue Deckkraft oder Farbe: erst nach dem Schliessen der Menues neu laden, und je Aenderung nur einmal. */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.gui.screen() != null || mc.gui.overlay() != null || !Hooks.fluids) {
			return;
		}
		int w = wantWater(), l = wantLava(), t = waterColor();
		if ((w != water || l != lava) && (w != askedWater || l != askedLava)) {
			askedWater = w;
			askedLava = l;
			tint = t;
			mc.reloadResourcePacks();
			return;
		}
		if (w == water && l == lava) {
			askedWater = w;
			askedLava = l;
		}
		if (t != tint) {
			tint = t;
			redraw(mc);
		}
	}

	private static void redraw(Minecraft mc) {
		mc.level.clearTintCaches();
		mc.levelExtractor.allChanged();
	}
}
