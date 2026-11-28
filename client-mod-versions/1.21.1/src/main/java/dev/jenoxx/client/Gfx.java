package dev.jenoxx.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * GUI-Zeichnen mit Farbe/Transparenz fuer Minecraft 1.21 / 1.21.1
 * (ab 1.21.2 nimmt GuiGraphics.blit die Farbe direkt entgegen).
 */
public final class Gfx {
	private Gfx() {}

	private static void color(int argb) {
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.setShaderColor((argb >> 16 & 0xFF) / 255f, (argb >> 8 & 0xFF) / 255f, (argb & 0xFF) / 255f, (argb >>> 24) / 255f);
	}

	private static void reset() {
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
	}

	/** Wie 1.21.4: blit(type, tex, x, y, u, v, w, h, uW, vH, texW, texH, argb). */
	public static void blit(GuiGraphics g, ResourceLocation tex, int x, int y, float u, float v, int w, int h,
							int uw, int vh, int tw, int th, int argb) {
		color(argb);
		g.blit(tex, x, y, w, h, u, v, uw, vh, tw, th);
		reset();
	}

	public static void blit(GuiGraphics g, ResourceLocation tex, int x, int y, float u, float v, int w, int h,
							int uw, int vh, int tw, int th) {
		RenderSystem.enableBlend();
		g.blit(tex, x, y, w, h, u, v, uw, vh, tw, th);
	}

	/** Fadenkreuz-Mischung (invertiert den Hintergrund wie Vanilla). */
	public static void blitCrosshair(GuiGraphics g, ResourceLocation tex, int x, int y, float u, float v, int w, int h,
									 int uw, int vh, int tw, int th, int argb) {
		RenderSystem.enableBlend();
		RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
				GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
		RenderSystem.setShaderColor((argb >> 16 & 0xFF) / 255f, (argb >> 8 & 0xFF) / 255f, (argb & 0xFF) / 255f, (argb >>> 24) / 255f);
		g.blit(tex, x, y, w, h, u, v, uw, vh, tw, th);
		reset();
		RenderSystem.defaultBlendFunc();
	}

	public static void blitSprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h, int argb) {
		color(argb);
		g.blitSprite(sprite, x, y, w, h);
		reset();
	}

	public static void blitSprite(GuiGraphics g, net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, int x, int y, int w, int h, int argb) {
		color(argb);
		g.blit(x, y, 0, w, h, sprite);
		reset();
	}

	public static void face(GuiGraphics g, net.minecraft.client.resources.PlayerSkin skin, int x, int y, int size, int argb) {
		color(argb);
		net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, skin, x, y, size);
		reset();
	}

	public static void blitSprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
		RenderSystem.enableBlend();
		g.blitSprite(sprite, x, y, w, h);
	}
}
