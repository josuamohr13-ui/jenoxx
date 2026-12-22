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
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;

/**
 * Motion Blur per Bildmischung: das letzte Bild wird halbtransparent ueber das aktuelle gelegt
 * und das Ergebnis wieder gemerkt. Die Staerke ist von der Bildrate unabhaengig.
 */
public final class MotionBlur {
	private static final int GL_READ = 36008;
	private static final int GL_DRAW = 36009;
	private static final int GL_COLOR_BUFFER_BIT = 16384;
	private static final int GL_NEAREST = 9728;

	private static TextureTarget previous;
	private static boolean havePrevious;
	private static long lastNs;
	private static float lastYaw;
	private static float lastPitch;
	private static boolean failed;

	private MotionBlur() {}

	public static void reset() {
		havePrevious = false;
	}

	public static void render(GuiGraphics g, Minecraft mc) {
		if (failed) {
			return;
		}
		try {
			run(g, mc);
		} catch (Throwable t) {
			failed = true; // lieber aus als jeden Frame einen Fehler
			JenoXxClient.LOGGER.error("Motion Blur wurde wegen eines Fehlers abgeschaltet", t);
			havePrevious = false;
		}
	}

	private static void run(GuiGraphics g, Minecraft mc) {
		long now = System.nanoTime();
		double dt = lastNs == 0 ? 0.016 : (now - lastNs) / 1_000_000_000.0;
		lastNs = now;
		if (mc.player == null || mc.level == null || mc.screen != null || mc.isPaused()) {
			havePrevious = false;
			return;
		}
		int minFps = Settings.MB_MIN_FPS.get();
		if (minFps > 0 && mc.getFps() < minFps) {
			havePrevious = false;
			return;
		}
		if (Settings.MB_ZOOM.bool() && Features.zooming() || Settings.MB_FIRST.bool() && !mc.options.getCameraType().isFirstPerson()) {
			havePrevious = false;
			return;
		}

		RenderTarget main = mc.getMainRenderTarget();
		int w = main.width;
		int h = main.height;
		if (w <= 0 || h <= 0) {
			return;
		}
		if (previous == null) {
			previous = new TextureTarget(w, h, false, net.minecraft.client.Minecraft.ON_OSX);
			previous.setFilterMode(9729);
			havePrevious = false;
		} else if (previous.width != w || previous.height != h) {
			previous.resize(w, h, net.minecraft.client.Minecraft.ON_OSX);
			havePrevious = false;
		}

		// Kamerabewegung (fuer "nur beim Drehen")
		float yaw = mc.player.getYRot();
		float pitch = mc.player.getXRot();
		if (Features.freelookOn) {
			yaw = Features.freelookYaw;
			pitch = Features.freelookPitch;
		}
		double turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - lastYaw)) + Math.abs(pitch - lastPitch);
		lastYaw = yaw;
		lastPitch = pitch;

		float strength = Settings.MB_STRENGTH.get() / 100f;
		// Anteil des alten Bildes pro Frame: bei 60 FPS = Staerke, bei anderen Bildraten gleiche Spurlaenge
		double weight = Math.pow(strength, Math.min(dt, 0.1) * 60.0);
		if (Settings.MB_TURN_ONLY.bool()) {
			weight *= Math.min(1.0, turn / 4.0);
		}
		weight = Math.min(weight, 0.93);

		g.flush();
		Hooks.motionBlur = true;

		if (havePrevious && weight >= 0.1) {
			int gw = g.guiWidth();
			int gh = g.guiHeight();
			RenderSystem.disableDepthTest();
			RenderSystem.enableBlend();
			RenderSystem.defaultBlendFunc();
			RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
			RenderSystem.setShaderTexture(0, previous.getColorTextureId());
			int a = Math.max(26, Math.min(255, (int) Math.round(weight * 255)));
			BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			bb.addVertex(0f, gh, 0f).setUv(0f, 0f).setColor(255, 255, 255, a);
			bb.addVertex(gw, gh, 0f).setUv(1f, 0f).setColor(255, 255, 255, a);
			bb.addVertex(gw, 0f, 0f).setUv(1f, 1f).setColor(255, 255, 255, a);
			bb.addVertex(0f, 0f, 0f).setUv(0f, 1f).setColor(255, 255, 255, a);
			BufferUploader.drawWithShader(bb.buildOrThrow());
			RenderSystem.enableDepthTest();
		}

		// Ergebnis fuer das naechste Bild merken (Alpha-Kanal wird auf 1 gesetzt)
		GlStateManager._glBindFramebuffer(GL_READ, main.frameBufferId);
		GlStateManager._glBindFramebuffer(GL_DRAW, previous.frameBufferId);
		GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
		previous.bindWrite(false);
		RenderSystem.colorMask(false, false, false, true);
		RenderSystem.clearColor(0f, 0f, 0f, 1f);
		RenderSystem.clear(GL_COLOR_BUFFER_BIT, net.minecraft.client.Minecraft.ON_OSX);
		RenderSystem.colorMask(true, true, true, true);
		main.bindWrite(false);
		havePrevious = true;
	}
}
