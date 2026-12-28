package dev.jenoxx.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/**
 * Custom Sky: weicher Uebergang vom Himmel zum Horizont. Die Himmelsscheibe von Minecraft endet knapp ueber dem Horizont,
 * und ohne Nebel ist diese Kante hart zu sehen. Ein flacher Kegel in der Farbe des Horizonts (unten deckend, nach oben
 * durchsichtig) liegt darueber.
 */
public final class SkyHorizon {
	private static final int SEG = 48;
	private static final float R = 100, RIM = 2.4f, TOP = 16;

	private SkyHorizon() {}

	/** m: Blickrichtung der Kamera (Himmel ohne Drehung). */
	public static void render(Matrix4f m) {
		if (!CustomSky.active()) {
			return;
		}
		int rgb = CustomSky.horizon();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableCull();
		RenderSystem.setShader(GameRenderer::getPositionColorShader);
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
		b.addVertex(m, 0, TOP, 0).setColor(rgb);
		for (int i = 0; i <= SEG; i++) {
			double a = Math.PI * 2 * i / SEG;
			b.addVertex(m, (float) Math.sin(a) * R, RIM, (float) Math.cos(a) * R).setColor(0xFF000000 | rgb);
		}
		BufferUploader.drawWithShader(b.buildOrThrow());
		RenderSystem.enableCull();
	}
}
