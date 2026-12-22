package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.FogParameters;

/** Zeichnet den Nachthimmel (SkyBox) dort, wo Vanilla die Sterne zeichnet - gleiche Drehung, gleiche Mischung. */
public final class SkyBoxRender {
	private static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath("jenoxx", "skybox");
	private static float[] quads;

	private SkyBoxRender() {}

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
		DynamicTexture tex = new DynamicTexture(img) {
			@Override
			public void setFilter(boolean blur, boolean mipmap) {
				super.setFilter(true, false);
			}
		};
		Minecraft.getInstance().getTextureManager().register(TEX, tex);
		tex.setFilter(true, false);
		SkyBox.release();
		quads = SkyBox.quads(100f);
		return true;
	}

	/** m: Matrix mit der Sternen-Drehung; brightness: Helligkeit der Sterne (0..1). Mischung wie Sonne/Sterne (additiv). */
	public static void render(Matrix4f m, float brightness) {
		if (!ready()) {
			return;
		}
		float[] c = SkyBox.color(brightness);
		if (c[3] <= 0.004f) {
			return;
		}
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.overlayBlendFunc();
		RenderSystem.setShader(CoreShaders.POSITION_TEX);
		RenderSystem.setShaderTexture(0, TEX);
		RenderSystem.setShaderColor(c[0], c[1], c[2], c[3]);
		RenderSystem.setShaderFog(FogParameters.NO_FOG);
		BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
		for (int i = 0; i < quads.length; i += 5) {
			b.addVertex(m, quads[i], quads[i + 1], quads[i + 2]).setUv(quads[i + 3], quads[i + 4]);
		}
		BufferUploader.drawWithShader(b.buildOrThrow());
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		RenderSystem.disableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.depthMask(true);
	}
}
