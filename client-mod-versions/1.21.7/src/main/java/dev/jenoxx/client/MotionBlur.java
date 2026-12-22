package dev.jenoxx.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.OptionalInt;

/**
 * Motion Blur per Bildmischung: das letzte Bild wird halbtransparent ueber das aktuelle gelegt
 * und das Ergebnis wieder gemerkt. Die Staerke ist von der Bildrate unabhaengig.
 */
public final class MotionBlur {
	/** Stufen der Ueberblend-Staerke; je Stufe eine Pipeline (Staerke als Shader-Konstante). */
	private static final int STEPS = 20;
	private static final RenderPipeline[] PIPELINES = new RenderPipeline[STEPS + 1];

	private static RenderPipeline pipeline(int step) {
		RenderPipeline p = PIPELINES[step];
		if (p == null) {
			p = RenderPipeline.builder()
					.withLocation(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pipeline/motion_blur_" + step))
					.withVertexShader("core/blit_screen")
					.withFragmentShader(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "core/motion_blur"))
					.withShaderDefine("BLUR_ALPHA", step / (float) STEPS)
					.withSampler("InSampler")
					.withBlend(BlendFunction.TRANSLUCENT)
					.withDepthWrite(false)
					.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
					.withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS)
					.build();
			PIPELINES[step] = p;
		}
		return p;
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

	/** Vom HUD aufgerufen: ab 1.21.6 wird das GUI erst spaeter gezeichnet, darum laeuft die Arbeit in {@link #afterWorld}. */
	public static void render(GuiGraphics g, Minecraft mc) {
		Hooks.motionBlur = true;
	}

	/** Direkt nach dem Zeichnen der Welt (inkl. Hand), vor dem GUI. */
	public static void afterWorld(Minecraft mc) {
		if (!Settings.MOTION_BLUR.enabled) {
			reset();
			return;
		}
		if (failed) {
			return;
		}
		try {
			run(mc);
		} catch (Throwable t) {
			failed = true; // lieber aus als jeden Frame einen Fehler
			JenoXxClient.LOGGER.error("Motion Blur wurde wegen eines Fehlers abgeschaltet", t);
			havePrevious = false;
		}
	}

	private static void run(Minecraft mc) {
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
			havePrevious = false;
		} else if (previous.width != w || previous.height != h) {
			previous.resize(w, h);
			havePrevious = false;
		}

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

		if (havePrevious && weight >= 0.1) {
			int step = (int) Math.round(Math.min(weight, 0.93) * STEPS);
			RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
			GpuBuffer indexBuffer = indices.getBuffer(6);
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
					.createRenderPass(() -> "JenoXx Motion Blur", main.getColorTextureView(), OptionalInt.empty())) {
				pass.setPipeline(pipeline(step));
				RenderSystem.bindDefaultUniforms(pass);
				pass.setVertexBuffer(0, RenderSystem.getQuadVertexBuffer());
				pass.setIndexBuffer(indexBuffer, indices.type());
				pass.bindSampler("InSampler", previous.getColorTextureView());
				pass.drawIndexed(0, 0, 6, 1);
			}
		}

		RenderSystem.getDevice().createCommandEncoder()
				.copyTextureToTexture(main.getColorTexture(), previous.getColorTexture(), 0, 0, 0, 0, 0, w, h);
		havePrevious = true;
	}
}
