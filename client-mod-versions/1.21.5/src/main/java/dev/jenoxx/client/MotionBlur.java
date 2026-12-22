package dev.jenoxx.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ARGB;
import net.minecraft.util.TriState;

/**
 * Motion Blur per Bildmischung: das letzte Bild wird halbtransparent ueber das aktuelle gelegt
 * und das Ergebnis wieder gemerkt. Die Staerke ist von der Bildrate unabhaengig.
 */
public final class MotionBlur {
	private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "motion_blur_previous");
	/** Wie GUI_TEXTURED, aber das letzte Bild zaehlt immer als deckend (Alpha nur aus der Vertex-Farbe). */
	private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
			.withLocation(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pipeline/motion_blur"))
			.withFragmentShader(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "core/motion_blur"))
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withDepthWrite(false)
			.withCull(false)
			.build();
	private static RenderType type;
	private static PreviousTexture texture;

	/** Zeigt auf die Farb-Textur von {@link #previous}; gehoert dem TextureTarget, wird hier nie geschlossen. */
	private static final class PreviousTexture extends AbstractTexture {
		void set(GpuTexture t) {
			this.texture = t;
		}

		@Override
		public void close() {
			this.texture = null;
		}
	}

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
			previous = new TextureTarget("JenoXx Motion Blur", w, h, false);
			previous.setFilterMode(FilterMode.LINEAR);
			texture = new PreviousTexture();
			mc.getTextureManager().register(TEX, texture);
			type = RenderType.create("jenoxx_motion_blur", 1536, PIPELINE, RenderType.CompositeState.builder()
					.setTextureState(new RenderStateShard.TextureStateShard(TEX, TriState.TRUE, false))
					.createCompositeState(false));
			havePrevious = false;
		} else if (previous.width != w || previous.height != h) {
			previous.resize(w, h);
			havePrevious = false;
		}
		texture.set(previous.getColorTexture());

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
			int a = Math.max(26, Math.min(255, (int) Math.round(weight * 255)));
			// Framebuffer-Texturen stehen auf dem Kopf: senkrecht spiegeln
			g.pose().pushPose();
			g.pose().translate(0f, gh, 0f);
			g.pose().scale(1f, -1f, 1f);
			g.blit(t -> type, TEX, 0, 0, 0f, 0f, gw, gh, gw, gh, ARGB.color(a, 255, 255, 255));
			g.pose().popPose();
			g.flush();
		}

		RenderSystem.getDevice().createCommandEncoder()
				.copyTextureToTexture(main.getColorTexture(), previous.getColorTexture(), 0, 0, 0, 0, 0, w, h);
		havePrevious = true;
	}
}
