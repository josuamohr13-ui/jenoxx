package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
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

	public static void text(GuiGraphics g, Font f, String s, int x, int y, int argb, boolean shadow) {
		g.drawString(f, s, x, y, Txt.color(argb), shadow);
	}

	public static void text(GuiGraphics g, Font f, Component c, int x, int y, int argb, boolean shadow) {
		g.drawString(f, c, x, y, Txt.color(argb), shadow);
	}

	public static void item(GuiGraphics g, ItemStack s, int x, int y) {
		g.renderItem(s, x, y);
	}

	public static void push(GuiGraphics g) {
		g.pose().pushMatrix();
	}

	public static void pop(GuiGraphics g) {
		g.pose().popMatrix();
	}

	/** Nach vorn: ueber Items, die schon gezeichnet sind. */
	public static void front(GuiGraphics g) {
		g.nextStratum();
	}

	public static void translate(GuiGraphics g, float x, float y) {
		g.pose().translate(x, y);
	}

	public static void scale(GuiGraphics g, float s) {
		g.pose().scale(s, s);
	}

	public static void rotate(GuiGraphics g, float degrees) {
		g.pose().rotate((float) Math.toRadians(degrees));
	}

	/** Ganze Textur (w x h) an (x, y). */
	public static void blit(GuiGraphics g, Identifier tex, int x, int y, int w, int h) {
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x, y, 0, 0, w, h, w, h);
	}

	public static DynamicTexture texture(int w, int h) {
		return new DynamicTexture("jenoxx_gfx", w, h, true);
	}

	/** Pixel in ARGB setzen. */
	public static void pixel(NativeImage img, int x, int y, int argb) {
		img.setPixel(x, y, argb);
	}

	/** Blickrichtung der Kamera (auch bei Freelook). */
	public static float camYaw(Minecraft mc) {
		return mc.gameRenderer.getMainCamera().yRot();
	}

	/** Drehung der Kamera im Raum. */
	public static org.joml.Quaternionf camTurn(Minecraft mc) {
		return new org.joml.Quaternionf(mc.gameRenderer.getMainCamera().rotation());
	}

	public static net.minecraft.world.phys.Vec3 camPos(Minecraft mc) {
		return mc.gameRenderer.getMainCamera().position();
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

	/** Ab 1.21.6 landen 3D-Figuren in einer eigenen Textur - hier ist nichts zu heben. */
	public static void lift(GuiGraphics g, int scale, Runnable draw) {
		draw.run();
	}

	/** Spielfigur im Bereich (Menue-Koordinaten); turn = Drehung in Grad. */
	static void figure(GuiGraphics g, int x1, int y1, int x2, int y2, int scale, float turn, net.minecraft.world.entity.LivingEntity e) {
		float cx = (x1 + x2) / 2f, mx = cx - 40f * (float) Math.tan(Math.max(-1.4f, Math.min(1.4f, turn / 20f)));
		float k = MenuFrame.scale(); // Figuren im Menue kennen hier die Vergroesserung der Oberflaeche nicht
		PreviewDraw.draw(g, Math.round(x1 * k), Math.round(y1 * k), Math.round(x2 * k), Math.round(y2 * k), Math.round(scale * k), 0.0625f, mx * k, (y1 + y2) / 2f * k, e);
	}

	/** Ueber den Chat und das HUD heben (nach push). */
	public static void raise(GuiGraphics g) {
		g.nextStratum();
	}

	/** Klick auf einen Link/Befehl in einem Text. */
	public static void clickStyle(net.minecraft.client.gui.screens.Screen s, net.minecraft.network.chat.Style st) {
		net.minecraft.network.chat.ClickEvent e = st.getClickEvent();
		if (e instanceof net.minecraft.network.chat.ClickEvent.SuggestCommand c) {
			net.minecraft.client.Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.ChatScreen(c.command(), false));
		} else if (e != null) {
			dev.jenoxx.client.mixin.ScreenClickInvoker.jenoxx$click(e, net.minecraft.client.Minecraft.getInstance(), s);
		}
	}

	/** Tooltip eines Textes unter der Maus. */
	public static void hoverStyle(GuiGraphics g, net.minecraft.client.gui.Font f, net.minecraft.network.chat.Style st, int mx, int my) {
		g.renderComponentHoverEffect(f, st, mx, my);
	}

	private static final net.minecraft.client.renderer.rendertype.RenderType MESH = net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(
			net.minecraft.resources.Identifier.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png"));

	/** Art, in der die Cosmetic-Modelle gezeichnet werden. */
	public static net.minecraft.client.renderer.rendertype.RenderType meshType() {
		return MESH;
	}

	/** Wie {@link #meshType}, mit eigenem Bild. */
	public static net.minecraft.client.renderer.rendertype.RenderType meshType(Identifier tex) {
		return net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(tex);
	}

	private static final net.minecraft.client.renderer.rendertype.RenderType GLOW = net.minecraft.client.renderer.rendertype.RenderTypes.entityNoOutline(
			Identifier.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas.png"));

	/** Wie {@link #meshType}, verdeckt aber nichts dahinter: Leuchten und Partikel. */
	public static net.minecraft.client.renderer.rendertype.RenderType glowType() {
		return GLOW;
	}

	/** Licht an einer Stelle der Welt. */
	public static int lightAt(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.core.BlockPos pos) {
		return net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos);
	}

	/** Leuchtendes Bild in der Welt (Bildschirm von Watch Together). */
	public static net.minecraft.client.renderer.rendertype.RenderType pictureType(net.minecraft.resources.Identifier tex) {
		return net.minecraft.client.renderer.rendertype.RenderTypes.text(tex);
	}

	/** Ausschnitt eines Bildes: Ecke u/v, das ganze Bild waere tw x th gross. */
	public static void blitPart(GuiGraphics g, Identifier tex, int x, int y, int w, int h, float u, float v, int tw, int th) {
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, tw, th);
	}

	/** Text ohne Schatten (bis 1.21.3 liegt der Schatten von selbst ganz unten). */
	static net.minecraft.network.chat.Style noShadow(net.minecraft.network.chat.Style s) {
		return s.withShadowColor(0);
	}

	/** Bild, das immer weich gezeichnet wird (sonst ist Schrift darin zackig). */
	public static DynamicTexture picture(int w, int h) {
		return new DynamicTexture("jenoxx_picture", w, h, true) {
			{
				sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().getClampToEdge(com.mojang.blaze3d.textures.FilterMode.LINEAR);
			}
		};
	}
}
