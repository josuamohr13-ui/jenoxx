package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Clear Water und Clear Lava: durchsichtig von oben, von innen oder beides.
 * Geaendert wird nur die Deckkraft der Wasser- und Lava-Bilder, die schon geladen sind. Minecraft muss nichts neu laden.
 */
public final class ClearFluids {
	/** Sichtweite ab hier = ganz ohne Nebel. */
	public static final int FREE = 136;

	/** Eine geladene Fluessigkeits-Textur (SpriteContentsMixin). */
	public interface Sprite {
		NativeImage[] jenoxx$images();

		/** Geaenderte Bilder auf die Grafikkarte bringen. */
		void jenoxx$push();
	}

	private static final class Fluid {
		final Sprite sprite;
		/** Urspruengliche Deckkraft je Mip-Stufe und Pixel. */
		byte[][] alpha;
		int now = 100;

		Fluid(Sprite sprite) {
			this.sprite = sprite;
		}
	}

	private static final Map<String, Fluid> LOADED = new ConcurrentHashMap<>();
	/** Lava wird gerade wie Wasser gezeichnet (kann also durchsichtig sein). */
	private static volatile boolean lavaLayer;
	private static int tint = -1;

	/** Gerade fragen wir selbst: die echte Antwort geben. */
	private static boolean asking;

	private ClearFluids() {}

	/** Worin die Kamera wirklich steckt. Minecraft selbst bekommt in klaren Fluessigkeiten die Antwort "in der Luft". */
	static FogType in(Camera camera) {
		asking = true;
		try {
			return camera.getFluidInCamera();
		} finally {
			asking = false;
		}
	}

	/** CameraMixin: so tun, als waere die Kamera in der Luft? Dann stimmen auch Himmel, Nebelfarbe und Shader. */
	public static boolean hides(FogType type) {
		return !asking && (type == FogType.WATER && Settings.CLEAR_WATER.enabled && Settings.CW_INSIDE.bool()
				|| type == FogType.LAVA && Settings.CLEAR_LAVA.enabled && Settings.CL_INSIDE.bool());
	}

	private static int wanted(boolean lava, FogType in) {
		boolean inside = in == (lava ? FogType.LAVA : FogType.WATER);
		if (!(lava ? Settings.CLEAR_LAVA : Settings.CLEAR_WATER).enabled) {
			return 100;
		}
		Setting where = lava ? inside ? Settings.CL_INSIDE : Settings.CL_ABOVE : inside ? Settings.CW_INSIDE : Settings.CW_ABOVE;
		return where.bool() ? (lava ? Settings.CL_SURFACE : Settings.CW_SURFACE).get() : 100;
	}

	/** Eigene Wasserfarbe, -1 = die vom Biom. */
	public static int waterColor() {
		return Settings.CLEAR_WATER.enabled && Settings.CW_TINT.bool() ? Settings.CW_COLOR.argb() & 0xFFFFFF : -1;
	}

	/** Wie {@link #waterColor}, auch wenn die Mod noch aus ist (fuer die Vorschau). */
	static int previewColor() {
		return Settings.CW_TINT.bool() ? Settings.CW_COLOR.argb() & 0xFFFFFF : -1;
	}

	/** Eine Block-Textur wird geladen. */
	public static void loaded(String path, Sprite sprite) {
		if (path.equals("block/water_still") || path.equals("block/water_flow") || path.equals("block/lava_still") || path.equals("block/lava_flow")) {
			Hooks.fluids = true;
			lavaLayer = Settings.CLEAR_LAVA.enabled;
			LOADED.put(path, new Fluid(sprite));
		}
	}

	private static void set(Fluid f, int pct) {
		NativeImage[] imgs = f.sprite.jenoxx$images();
		if (f.alpha == null) {
			f.alpha = new byte[imgs.length][];
			for (int i = 0; i < imgs.length; i++) {
				int w = imgs[i].getWidth(), h = imgs[i].getHeight();
				f.alpha[i] = new byte[w * h];
				for (int k = 0; k < w * h; k++) {
					f.alpha[i][k] = (byte) (imgs[i].getPixel(k % w, k / w) >>> 24);
				}
			}
		}
		for (int i = 0; i < imgs.length; i++) {
			int w = imgs[i].getWidth();
			for (int k = 0; k < f.alpha[i].length; k++) {
				int a = f.alpha[i][k] & 255;
				if (a > 0) {
					imgs[i].setPixel(k % w, k / w, Math.max(6, a * pct / 100) << 24 | imgs[i].getPixel(k % w, k / w) & 0xFFFFFF);
				}
			}
		}
		f.now = pct;
		f.sprite.jenoxx$push();
	}

	/** Muss Minecraft Lava gerade wie Wasser zeichnen? */
	public static boolean lavaClear() {
		return lavaLayer;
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
		FogType type = in(camera);
		return type == FogType.WATER && Settings.CLEAR_WATER.enabled && Settings.CW_INSIDE.bool() ? Settings.CW_VIEW.get() : type == FogType.LAVA && Settings.CLEAR_LAVA.enabled && Settings.CL_INSIDE.bool() ? Settings.CL_VIEW.get() : -1;
	}

	/** Kein blaues Bild vor den Augen unter Wasser? */
	public static boolean noOverlay() {
		return Settings.CLEAR_WATER.enabled && Settings.CW_INSIDE.bool() && Settings.CW_OVERLAY.bool();
	}

	/** Augen gewoehnen sich sofort ans Wasser? */
	public static boolean eyes() {
		return Settings.CLEAR_WATER.enabled && Settings.CW_INSIDE.bool() && Settings.CW_EYES.bool();
	}

	/** Feuer vor den Augen weglassen, solange man in Lava steht? */
	public static boolean noFire() {
		var p = Minecraft.getInstance().player;
		return p != null && Settings.CLEAR_LAVA.enabled && Settings.CL_INSIDE.bool() && Settings.CL_FIRE.bool() && p.isInLava();
	}

	/** Deckkraft an das anpassen, worin die Kamera gerade ist. */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.gui.overlay() != null || LOADED.isEmpty()) {
			return;
		}
		FogType in = in(mc.gameRenderer.mainCamera());
		LOADED.forEach((path, f) -> {
			int pct = wanted(path.startsWith("block/lava"), in);
			if (pct != f.now) {
				set(f, pct);
			}
		});
		int t = waterColor();
		if (t != tint || lavaLayer != Settings.CLEAR_LAVA.enabled) {
			tint = t;
			lavaLayer = Settings.CLEAR_LAVA.enabled;
			redraw(mc);
		}
	}

	private static void redraw(Minecraft mc) {
		mc.level.clearTintCaches();
		mc.levelExtractor.allChanged();
	}
}
