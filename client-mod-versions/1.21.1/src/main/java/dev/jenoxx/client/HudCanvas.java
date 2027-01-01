package dev.jenoxx.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** Das Bild fuer {@link HudPicture} (je Minecraft-Version anders). */
public final class HudCanvas {
	static final boolean WORKS = true, DIRECT = false;
	private static TextureTarget target;
	private static boolean open;

	private HudCanvas() {}

	/** Solange gemalt wird, ist dieses Bild fuer alle der "Bildschirm". */
	public static RenderTarget redirect() {
		return open ? target : null;
	}

	static void begin(GuiGraphics g, int w, int h) {
		g.flush();
		if (target == null) {
			target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
			target.setClearColor(0f, 0f, 0f, 0f);
		} else if (target.width != w || target.height != h) {
			target.resize(w, h, Minecraft.ON_OSX);
		}
		target.clear(Minecraft.ON_OSX);
		target.bindWrite(true);
		open = true;
		RenderSystem.defaultBlendFunc(); // mit der Regel aus HudBlendMixin
	}

	static void finish(GuiGraphics g) {
		g.flush();
	}

	/** Teile, die Minecraft erst nach dem HUD zeichnet (ab 1.21.9). */
	static void rest(net.minecraft.client.gui.Gui gui) {}

	/** Den kurzen Weg am grossen HUD-Werkzeug vorbei gibt es nur in 1.21.11. */
	static void edge(int dark) {}

	static boolean cross(GuiGraphics g, Runnable collect) {
		return false;
	}

	static boolean empty(GuiGraphics g) {
		return false;
	}

	static void direct() {}

	static void leave() {
		open = false;
		RenderSystem.defaultBlendFunc();
		Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
	}

	static void draw(GuiGraphics g) {
		g.flush();
		RenderSystem.enableBlend();
		// das Bild hat seine Deckkraft schon eingerechnet
		RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
		RenderSystem.setShaderTexture(0, target.getColorTextureId());
		Matrix4f m = g.pose().last().pose();
		// genau auf die Bildpunkte: der Schirm ist nicht immer ein Vielfaches der GUI-Groesse
		var win = Minecraft.getInstance().getWindow();
		float w = (float) (win.getWidth() / win.getGuiScale());
		float h = (float) (win.getHeight() / win.getGuiScale());
		BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
		bb.addVertex(m, 0, 0, 0).setUv(0, 1).setColor(-1);
		bb.addVertex(m, 0, h, 0).setUv(0, 0).setColor(-1);
		bb.addVertex(m, w, h, 0).setUv(1, 0).setColor(-1);
		bb.addVertex(m, w, 0, 0).setUv(1, 1).setColor(-1);
		BufferUploader.drawWithShader(bb.buildOrThrow());
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
		RenderSystem.defaultBlendFunc();
	}
}
