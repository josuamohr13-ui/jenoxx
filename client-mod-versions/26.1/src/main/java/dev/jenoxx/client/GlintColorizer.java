package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;

/**
 * Glint Colorizer: faerbt die Verzauberungs-Glanz-Texturen neu (Items und Ruestung getrennt moeglich),
 * Staerke ueber die Glint-Deckkraft, Geschwindigkeit und Muster-Groesse per Mixin.
 */
public final class GlintColorizer {
	private static final Identifier ITEM = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png");
	private static final Identifier ENTITY = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_armor.png"); // ab 1.21.5 umbenannt

	private static final Slot ITEM_SLOT = new Slot(ITEM);
	private static final Slot ENTITY_SLOT = new Slot(ENTITY);
	private static boolean installed;
	private static boolean alphaTouched;
	/** Ab 1.21.6 geht die Glanz-Staerke ueber die globalen Shader-Werte (siehe GameRendererMixin); NaN = Vanilla. */
	private static double glintAlpha = Double.NaN;

	public static double glintAlpha(double vanilla) {
		return Double.isNaN(glintAlpha) ? vanilla : glintAlpha;
	}

	private static final class Slot {
		final Identifier loc;
		NativeImage source;
		DynamicTexture tex;
		int lastRgb = -1;

		Slot(Identifier loc) {
			this.loc = loc;
		}
	}

	private GlintColorizer() {}

	/** Jeden Client-Tick (Render-Thread). */
	public static void tick(Minecraft mc) {
		if (!Settings.GLINT.enabled) {
			if (installed) {
				uninstall(mc);
			}
			if (alphaTouched) {
				alphaTouched = false;
				glintAlpha = Double.NaN;
			}
			return;
		}
		Hooks.glint = true;
		glintAlpha = Settings.GL_STRENGTH.get() / 100.0;
		alphaTouched = true;
		int itemRgb = Settings.GL_COLOR.argb() & 0xFFFFFF;
		int armorRgb = Settings.GL_SAME.bool() ? itemRgb : Settings.GL_ARMOR.argb() & 0xFFFFFF;
		update(mc, ITEM_SLOT, itemRgb, 1.15f);
		update(mc, ENTITY_SLOT, armorRgb, 1.15f * Settings.GL_ARMOR_BOOST.get() / 100f);
		installed = true;
	}

	private static void update(Minecraft mc, Slot s, int rgb, float boost) {
		try {
			if (s.source == null) {
				try (InputStream in = mc.getResourceManager().open(s.loc)) {
					s.source = NativeImage.read(in);
				}
			}
			boolean fresh = false;
			if (s.tex == null || mc.getTextureManager().getTexture(s.loc) != s.tex) {
				s.tex = new DynamicTexture(() -> "jenoxx_glint", new NativeImage(s.source.getWidth(), s.source.getHeight(), false));
				mc.getTextureManager().register(s.loc, s.tex);
				// ab 1.21.11 legt die RenderType den Sampler fest (Filter am Texture-Objekt entfaellt)
				fresh = true;
			}
			int key = rgb ^ (Math.round(boost * 100) << 24);
			if (fresh || key != s.lastRgb) {
				s.lastRgb = key;
				recolor(s.source, s.tex.getPixels(), rgb, boost);
				s.tex.upload();
			}
		} catch (Exception e) {
			JenoXxClient.LOGGER.warn("Glint colorizer: {}", e.toString());
			Settings.GLINT.enabled = false;
		}
	}

	/** Helligkeit der Original-Textur * Wunschfarbe. */
	static void recolor(NativeImage src, NativeImage dst, int rgb, float boost) {
		if (dst == null) {
			return;
		}
		float r = ((rgb >> 16) & 255) / 255f;
		float g = ((rgb >> 8) & 255) / 255f;
		float b = (rgb & 255) / 255f;
		for (int y = 0; y < src.getHeight(); y++) {
			for (int x = 0; x < src.getWidth(); x++) {
				int p = src.getPixel(x, y);
				int a = p >>> 24;
				int l = Math.max((p >> 16) & 255, Math.max((p >> 8) & 255, p & 255));
				// Glanz wird addiert: hellere Textur = staerkerer Glanz. Bei Ruestung deutlich verstaerkt.
				float v = l / 255f * boost;
				int na = Math.min(255, Math.round(a * Math.min(boost, 2.5f)));
				dst.setPixel(x, y, (na << 24) | (clamp(r * v) << 16) | (clamp(g * v) << 8) | clamp(b * v));
			}
		}
	}

	private static int clamp(float f) {
		return Math.max(0, Math.min(255, Math.round(f * 255)));
	}

	private static void uninstall(Minecraft mc) {
		installed = false;
		for (Slot s : new Slot[]{ITEM_SLOT, ENTITY_SLOT}) {
			if (s.tex != null && mc.getTextureManager().getTexture(s.loc) == s.tex) {
				mc.getTextureManager().release(s.loc); // Vanilla-Textur wird beim naechsten Zugriff neu geladen
			}
			s.tex = null;
			s.lastRgb = -1;
		}
	}

	/** Mixin: Geschwindigkeit (Vanilla-Standard 0.5). */
	public static double speed(double vanilla) {
		if (!Settings.GLINT.enabled) {
			return vanilla;
		}
		return 0.5 * Settings.GL_SPEED.get() / 100.0;
	}

	/** Mixin: Muster-Groesse (groesser = groebere Streifen). */
	public static float scale(float vanilla) {
		if (!Settings.GLINT.enabled) {
			return vanilla;
		}
		return vanilla * 100f / Math.max(25, Settings.GL_SCALE.get());
	}
}
