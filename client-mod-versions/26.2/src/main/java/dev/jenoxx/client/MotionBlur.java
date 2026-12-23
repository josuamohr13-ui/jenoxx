package dev.jenoxx.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.PrimitiveTopology;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.Optional;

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
					.withLocation(Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pipeline/motion_blur_" + step))
					.withVertexShader("core/screenquad")
					.withFragmentShader(Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "core/motion_blur"))
					.withShaderDefine("BLUR_ALPHA", step / (float) STEPS)
					.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.IN_SAMPLER)
					.withColorTargetState(new com.mojang.blaze3d.pipeline.ColorTargetState(BlendFunction.TRANSLUCENT))
										.withDepthStencilState(java.util.Optional.empty())
					.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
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
	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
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
		if (mc.player == null || mc.level == null || mc.gui.screen() != null || mc.isPaused()) {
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

		RenderTarget main = mc.gameRenderer.mainRenderTarget();
		int w = main.width;
		int h = main.height;
		if (w <= 0 || h <= 0) {
			return;
		}
		if (previous == null) {
			previous = new TextureTarget("JenoXx Motion Blur", w, h, false, main.getColorTexture().getFormat());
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
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
					.createRenderPass(() -> "JenoXx Motion Blur", main.getColorTextureView(), Optional.empty())) {
				pass.setPipeline(pipeline(step));
				RenderSystem.bindDefaultUniforms(pass);
				pass.bindTexture("InSampler", previous.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
				pass.draw(3, 1, 0, 0); // Vollbild-Dreieck (core/screenquad)
			}
		}

		RenderSystem.getDevice().createCommandEncoder()
				.copyTextureToTexture(main.getColorTexture(), previous.getColorTexture(), 0, 0, 0, 0, 0, w, h);
		havePrevious = true;
	}
}
