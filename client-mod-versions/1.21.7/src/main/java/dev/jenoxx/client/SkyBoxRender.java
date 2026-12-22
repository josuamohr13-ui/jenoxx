package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;

/** Zeichnet den Nachthimmel (SkyBox) dort, wo Vanilla die Sterne zeichnet - gleiche Drehung, gleiche Mischung. */
public final class SkyBoxRender {
	private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath("jenoxx", "skybox");
	private static float[] quads;

	private SkyBoxRender() {}

	/** Textur hochladen, sobald die Pixel fertig sind (einmal). */
	private static boolean ready() {
		if (quads != null && SkyBox.current()) {
			return true;
		}
		SkyBox.prepare();
		int[] px = SkyBox.pixels();
		if (px == null) {
			return false;
		}
		NativeImage img = new NativeImage(SkyBox.WIDTH, SkyBox.HEIGHT, false);
		for (int y = 0; y < SkyBox.HEIGHT; y++) {
			for (int x = 0; x < SkyBox.WIDTH; x++) {
				img.setPixel(x, y, px[y * SkyBox.WIDTH + x]);
			}
		}
		// immer weich filtern (RenderType.celestial stellt sonst "scharf" ein)
		DynamicTexture tex = new DynamicTexture(() -> "JenoXx sky", img) {
			@Override
			public void setFilter(boolean blur, boolean mipmap) {
				super.setFilter(true, false);
			}
		};
		Minecraft.getInstance().getTextureManager().register(TEX, tex);
		SkyBox.release();
		quads = SkyBox.quads(100f);
		return true;
	}

	/** pose: schon mit der Sternen-Drehung; brightness: Helligkeit der Sterne (0..1). */
	public static void render(PoseStack pose, float brightness) {
		if (!ready()) {
			return;
		}
		float[] c = SkyBox.color(brightness);
		if (c[3] <= 0.004f) {
			return;
		}
		MultiBufferSource.BufferSource bs = Minecraft.getInstance().renderBuffers().bufferSource();
		RenderType rt = RenderType.celestial(TEX);
		VertexConsumer vc = bs.getBuffer(rt);
		Matrix4f m = SkyBox.matrix(pose.last().pose());
		int col = ARGB.colorFromFloat(c[3], c[0], c[1], c[2]);
		for (int i = 0; i < quads.length; i += 5) {
			vc.addVertex(m, quads[i], quads[i + 1], quads[i + 2]).setUv(quads[i + 3], quads[i + 4]).setColor(col);
		}
		bs.endBatch(rt);
	}
}
