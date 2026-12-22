package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Zeichen-Helfer, die sich je Minecraft-Version unterscheiden. Die Mods ab beta.79 (Locator Bar, Mini Map,
 * Voice Chat Overlay, Action Bar, Shiny Pots) zeichnen nur hierueber - beim Portieren ist nur diese Datei anders.
 */
public final class Gfx {
	private Gfx() {}

	public static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int argb, boolean shadow) {
		g.text(f, s, x, y, Txt.color(argb), shadow);
	}

	public static void text(GuiGraphicsExtractor g, Font f, Component c, int x, int y, int argb, boolean shadow) {
		g.text(f, c, x, y, Txt.color(argb), shadow);
	}

	public static void item(GuiGraphicsExtractor g, ItemStack s, int x, int y) {
		g.item(s, x, y);
	}

	public static void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
	}

	public static void pop(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
	}

	public static void translate(GuiGraphicsExtractor g, float x, float y) {
		g.pose().translate(x, y);
	}

	public static void scale(GuiGraphicsExtractor g, float s) {
		g.pose().scale(s, s);
	}

	public static void rotate(GuiGraphicsExtractor g, float degrees) {
		g.pose().rotate((float) Math.toRadians(degrees));
	}

	/** Ganze Textur (w x h) an (x, y). */
	public static void blit(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h) {
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x, y, 0, 0, w, h, w, h);
	}

	public static DynamicTexture texture(int w, int h) {
		return new DynamicTexture("jenoxx_gfx", w, h, true);
	}

	/** Pixel in ARGB setzen. */
	public static void pixel(NativeImage img, int x, int y, int argb) {
		img.setPixel(x, y, argb);
	}

	/** Blickrichtung der Kamera (auch bei Freelook/Freecam). */
	public static float camYaw(Minecraft mc) {
		return mc.gameRenderer.getMainCamera().yRot();
	}

	public static net.minecraft.world.phys.Vec3 camPos(Minecraft mc) {
		return mc.gameRenderer.getMainCamera().position();
	}

	/** Kopf eines Spielers (aus der Tab-Liste); false = unbekannt. */
	public static boolean face(GuiGraphicsExtractor g, UUID id, int x, int y, int size) {
		Minecraft mc = Minecraft.getInstance();
		var conn = mc.getConnection();
		var info = conn != null ? conn.getPlayerInfo(id) : null;
		if (info == null) {
			return false;
		}
		net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
		return true;
	}

	/** Ab 1.21.6 landen 3D-Figuren in einer eigenen Textur - hier ist nichts zu heben. */
	public static void lift(GuiGraphicsExtractor g, int scale, Runnable draw) {
		draw.run();
	}
}
