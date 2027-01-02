package dev.jenoxx.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;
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

	public static void text(GuiGraphics g, Font f, String s, int x, int y, int argb, boolean shadow) {
		g.drawString(f, s, x, y, argb, shadow);
	}

	public static void text(GuiGraphics g, Font f, Component c, int x, int y, int argb, boolean shadow) {
		g.drawString(f, c, x, y, argb, shadow);
	}

	public static void item(GuiGraphics g, ItemStack s, int x, int y) {
		g.renderItem(s, x, y);
	}

	public static void push(GuiGraphics g) {
		g.pose().pushPose();
	}

	public static void pop(GuiGraphics g) {
		g.pose().popPose();
	}

	/** Nach vorn: ueber Items, die schon gezeichnet sind. */
	public static void front(GuiGraphics g) {
		g.pose().translate(0, 0, 200);
	}

	public static void translate(GuiGraphics g, float x, float y) {
		g.pose().translate(x, y, 0);
	}

	public static void scale(GuiGraphics g, float s) {
		g.pose().scale(s, s, 1f);
	}

	public static void rotate(GuiGraphics g, float degrees) {
		g.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
	}

	/** Ganze Textur (w x h) an (x, y). */
	public static void blit(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h) {
		RenderSystem.enableBlend();
		g.blit(tex, x, y, 0, 0, w, h, w, h);
	}

	public static DynamicTexture texture(int w, int h) {
		return new DynamicTexture(w, h, true);
	}

	/** Pixel in ARGB setzen. */
	public static void pixel(NativeImage img, int x, int y, int argb) {
		img.setPixelRGBA(x, y, (argb & 0xFF00FF00) | (argb >> 16 & 0xFF) | (argb & 0xFF) << 16);
	}

	/** Blickrichtung der Kamera (auch bei Freelook). */
	public static float camYaw(Minecraft mc) {
		return mc.gameRenderer.getMainCamera().getYRot();
	}

	/** Drehung der Kamera im Raum. */
	public static org.joml.Quaternionf camTurn(Minecraft mc) {
		return new org.joml.Quaternionf(mc.gameRenderer.getMainCamera().rotation());
	}

	public static net.minecraft.world.phys.Vec3 camPos(Minecraft mc) {
		return mc.gameRenderer.getMainCamera().getPosition();
	}

	/** Kopf eines Spielers (aus der Tab-Liste); false = unbekannt. */
	public static boolean face(GuiGraphics g, UUID id, int x, int y, int size) {
		Minecraft mc = Minecraft.getInstance();
		var conn = mc.getConnection();
		var info = conn != null ? conn.getPlayerInfo(id) : null;
		if (info == null) {
			return false;
		}
		net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, info.getSkin(), x, y, size);
		return true;
	}

	/** 3D-Figur nach vorn heben, damit der Hintergrund sie beim Zuruecklehnen nicht abschneidet (nur bis 1.21.5 noetig). */
	public static void lift(GuiGraphics g, int scale, Runnable draw) {
		g.pose().pushPose();
		g.pose().translate(0, 0, Math.min(250, scale * 1.4f));
		draw.run();
		g.pose().popPose();
	}

	/** Spielfigur im Bereich (Menue-Koordinaten); turn = Drehung in Grad. */
	static void figure(GuiGraphics g, int x1, int y1, int x2, int y2, int scale, float turn, net.minecraft.world.entity.LivingEntity e) {
		float cx = (x1 + x2) / 2f, mx = cx - 40f * (float) Math.tan(Math.max(-1.4f, Math.min(1.4f, turn / 20f)));
		lift(g, scale, () -> PreviewDraw.draw(g, x1, y1, x2, y2, scale, 0.0625f, mx, (y1 + y2) / 2f, e));
	}

	/** Ueber den Chat und das HUD heben (nach push). */
	public static void raise(GuiGraphics g) {
		g.pose().translate(0, 0, 350);
	}

	/** Klick auf einen Link/Befehl in einem Text. */
	public static void clickStyle(net.minecraft.client.gui.screens.Screen s, net.minecraft.network.chat.Style st) {
		s.handleComponentClicked(st);
	}

	/** Tooltip eines Textes unter der Maus. */
	public static void hoverStyle(GuiGraphics g, net.minecraft.client.gui.Font f, net.minecraft.network.chat.Style st, int mx, int my) {
		g.renderComponentHoverEffect(f, st, mx, my);
	}

	private static final net.minecraft.client.renderer.RenderType MESH = net.minecraft.client.renderer.RenderType.entityTranslucent(
			net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png"));

	/** Art, in der die Cosmetic-Modelle gezeichnet werden. */
	public static net.minecraft.client.renderer.RenderType meshType() {
		return MESH;
	}

	/** Wie {@link #meshType}, mit eigenem Bild. */
	public static net.minecraft.client.renderer.RenderType meshType(ResourceLocation tex) {
		return net.minecraft.client.renderer.RenderType.entityTranslucent(tex);
	}

	private static final net.minecraft.client.renderer.RenderType GLOW = net.minecraft.client.renderer.RenderType.entityNoOutline(
			ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png"));

	/** Wie {@link #meshType}, verdeckt aber nichts dahinter: Leuchten und Partikel. */
	public static net.minecraft.client.renderer.RenderType glowType() {
		return GLOW;
	}

	/** Licht an einer Stelle der Welt. */
	public static int lightAt(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.core.BlockPos pos) {
		return net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos);
	}

	/** Ausschnitt eines Bildes: Ecke u/v, das ganze Bild waere tw x th gross. */
	public static void blitPart(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, float u, float v, int tw, int th) {
		g.blit(tex, x, y, u, v, w, h, tw, th);
	}

	/** Leuchtendes Bild in der Welt (Bildschirm von Watch Together). */
	public static net.minecraft.client.renderer.RenderType pictureType(net.minecraft.resources.ResourceLocation tex) {
		return net.minecraft.client.renderer.RenderType.text(tex);
	}

	/** Text ohne Schatten (bis 1.21.3 liegt der Schatten von selbst ganz unten). */
	static net.minecraft.network.chat.Style noShadow(net.minecraft.network.chat.Style s) {
		return s;
	}

	/** Bild, das immer weich gezeichnet wird (sonst ist Schrift darin zackig). */
	public static DynamicTexture picture(int w, int h) {
		DynamicTexture t = new DynamicTexture(w, h, true) {
			@Override
			public void setFilter(boolean blur, boolean mipmap) {
				super.setFilter(true, false);
			}
		};
		t.setFilter(true, false);
		return t;
	}
}
