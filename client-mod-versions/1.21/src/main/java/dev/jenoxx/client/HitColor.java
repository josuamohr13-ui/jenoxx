package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.jenoxx.client.mixin.OverlayTextureAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;

/**
 * Hit Colour: Farbe, in der Spieler und Mobs kurz aufleuchten, wenn sie Schaden bekommen (normal Rot).
 * Minecraft nimmt diese Farbe aus den oberen 8 Zeilen einer 16x16-Textur (OverlayTexture) - die faerben wir um.
 */
public final class HitColor {
	/** Minecraft-Standard: Rot. Die Deckkraft sagt, wie viel von der Figur uebrig bleibt (0xB2 = 70 %, also 30 % Rot). */
	private static final int VANILLA = 0xB2FF0000;
	private static int applied = VANILLA;

	private HitColor() {}

	/** Gewuenschte Farbe (ARGB). */
	public static int wanted() {
		if (!Settings.HIT_COLOR.enabled) {
			return VANILLA;
		}
		int rgb = Settings.HC_COLOR.rainbow() ? Draw.rainbowRgb(0.5f) : Settings.HC_COLOR.rgb();
		int a = 255 - Math.round(Settings.HC_STRENGTH.get() * 2.55f);
		return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
	}

	public static void tick(Minecraft mc) {
		int want = wanted();
		if (want == applied || mc.gameRenderer == null) {
			return;
		}
		try {
			DynamicTexture tex = ((OverlayTextureAccessor) mc.gameRenderer.overlayTexture()).jenoxx$texture();
			NativeImage img = tex.getPixels();
			if (img == null) {
				return;
			}
			for (int y = 0; y < 8; y++) {
				for (int x = 0; x < 16; x++) {
					setPixel(img, x, y, want);
				}
			}
			tex.upload();
			applied = want;
			Hooks.hitColor = true;
		} catch (RuntimeException e) {
			applied = want; // nicht jeden Tick erneut versuchen
			JenoXxClient.LOGGER.warn("Hit Colour konnte nicht gesetzt werden", e);
		}
	}

	/** ARGB-Pixel setzen (ab 1.21.2 ARGB; 1.21/1.21.1 erwarten ABGR - siehe Port). */
	private static void setPixel(NativeImage img, int x, int y, int argb) {
		img.setPixelRGBA(x, y, (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16));
	}
}
