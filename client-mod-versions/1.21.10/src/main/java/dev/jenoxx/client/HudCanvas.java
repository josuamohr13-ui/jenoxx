package dev.jenoxx.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.jenoxx.client.mixin.GuiRendererAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Matrix3x2f;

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
		if (target == null) {
			target = new TextureTarget("JenoXx HUD", w, h, true);
		} else if (target.width != w || target.height != h) {
			target.resize(w, h);
		}
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
		open = true;
	}

	/** Bis hierher wurde nur gesammelt: jetzt alles ins Bild zeichnen. */
	static void finish(GuiGraphics g) {
		GuiRendererAccessor r = (GuiRendererAccessor) Minecraft.getInstance().gameRenderer;
		r.jenoxx$guiRenderer().render(r.jenoxx$fogRenderer().getBuffer(FogRenderer.FogMode.NONE));
	}

	/** Teile, die Minecraft erst nach dem HUD zeichnet (ab 1.21.9): sonst fehlen sie im Bild. */
	static void rest(net.minecraft.client.gui.Gui gui) {
		gui.renderDeferredSubtitles();
	}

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
	}

	static void draw(GuiGraphics g) {
		var win = Minecraft.getInstance().getWindow();
		// genau auf die Bildpunkte: der Schirm ist nicht immer ein Vielfaches der GUI-Groesse
		float s = 1f / (float) win.getGuiScale();
		g.nextStratum();
		g.guiRenderState.submitGuiElement(new BlitRenderState(RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
				TextureSetup.singleTexture(target.getColorTextureView()),
				new Matrix3x2f(g.pose()).scale(s, s), 0, 0, target.width, target.height, 0f, 1f, 1f, 0f, -1, null));
		g.nextStratum();
	}
}
