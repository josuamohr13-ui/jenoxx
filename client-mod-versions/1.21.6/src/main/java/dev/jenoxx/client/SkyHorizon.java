package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/**
 * Custom Sky: weicher Uebergang vom Himmel zum Horizont. Die Himmelsscheibe von Minecraft endet knapp ueber dem Horizont,
 * und ohne Nebel ist diese Kante hart zu sehen. Ein flacher Kegel in der Farbe des Horizonts (unten deckend, nach oben
 * durchsichtig) liegt darueber.
 */
public final class SkyHorizon {
	private static final int SEG = 48;
	private static final float R = 100, RIM = 2.4f, TOP = 16;

	private SkyHorizon() {}

	public static void render() {
		if (!CustomSky.active()) {
			return;
		}
		int rgb = CustomSky.horizon();
		MultiBufferSource.BufferSource bs = Minecraft.getInstance().renderBuffers().bufferSource();
		RenderType rt = RenderType.sunriseSunset();
		VertexConsumer vc = bs.getBuffer(rt);
		vc.addVertex(0, TOP, 0).setColor(rgb);
		for (int i = 0; i <= SEG; i++) {
			double a = Math.PI * 2 * i / SEG;
			vc.addVertex((float) Math.sin(-a) * R, RIM, (float) Math.cos(-a) * R).setColor(0xFF000000 | rgb);
		}
		bs.endBatch(rt);
	}
}
