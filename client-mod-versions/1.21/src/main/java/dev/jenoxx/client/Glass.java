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
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/**
 * Grafik-Teil des Fluessig-Glas-Effekts (je Minecraft-Version anders): merkt sich das Bild der Welt, bevor das GUI
 * dazukommt - einmal klar, einmal weich - und zeichnet daraus Netze. Die Formen rechnet {@link Liquid} aus.
 */
public final class Glass {
	static final int NONE = 0;
	static final int CLEAR = 1;
	static final int SOFT = 2;

	private static TextureTarget half;
	private static TextureTarget soft;
	private static TextureTarget temp;
	private static long capturedAt;
	private static boolean failed;

	private Glass() {}

	/** Gibt es ein frisches Bild der Welt? */
	static boolean ready() {
		return !failed && capturedAt != 0 && System.nanoTime() - capturedAt < 1_000_000_000L;
	}

	/** Direkt nach dem Zeichnen der Welt, vor dem GUI: nur wenn gerade ein JenoXx-Menue offen ist. */
	public static void afterWorld(Minecraft mc) {
		if (failed || !Liquid.wanted(mc)) {
			capturedAt = 0;
			return;
		}
		try {
			capture(mc.getMainRenderTarget());
			capturedAt = System.nanoTime();
		} catch (Throwable t) {
			failed = true; // dann eben ohne Lichtbrechung
			capturedAt = 0;
			JenoXxClient.LOGGER.error("Glas-Effekt wurde wegen eines Fehlers abgeschaltet", t);
		}
	}

	private static TextureTarget size(TextureTarget t, int w, int h) {
		if (t == null) {
			t = new TextureTarget(w, h, false, Minecraft.ON_OSX);
			t.setFilterMode(9729);
		} else if (t.width != w || t.height != h) {
			t.resize(w, h, Minecraft.ON_OSX);
			t.setFilterMode(9729);
		}
		return t;
	}

	private static void shrink(RenderTarget from, RenderTarget to) {
		GlStateManager._glBindFramebuffer(36008, from.frameBufferId);
		GlStateManager._glBindFramebuffer(36009, to.frameBufferId);
		GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height, 16384, 9729);
	}

	private static void opaque(RenderTarget t) {
		t.bindWrite(true);
		RenderSystem.colorMask(false, false, false, true);
		RenderSystem.clearColor(0f, 0f, 0f, 1f);
		RenderSystem.clear(16384, Minecraft.ON_OSX);
		RenderSystem.colorMask(true, true, true, true);
	}

	private static void capture(RenderTarget main) {
		int w = Math.max(8, main.width), h = Math.max(8, main.height);
		half = size(half, w / 2, h / 2);
		soft = size(soft, w / 4, h / 4);
		temp = size(temp, w / 4, h / 4);
		shrink(main, half);
		opaque(half);
		shrink(half, soft);
		opaque(soft);

		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
		RenderSystem.getModelViewStack().pushMatrix();
		RenderSystem.getModelViewStack().identity();
		RenderSystem.applyModelViewMatrix();
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		RenderSystem.disableDepthTest();
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		// weich: sechs Durchgaenge, jeder mischt vier versetzte Kopien
		TextureTarget a = soft, b = temp;
		float[] steps = {0.5f, 1.5f, 2.5f, 4.5f, 6.5f, 8.5f};
		for (float s : steps) {
			b.bindWrite(true);
			RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
			RenderSystem.setShaderTexture(0, a.getColorTextureId());
			float dx = s / a.width, dy = s / a.height;
			BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			for (int k = 0; k < 4; k++) {
				float ox = (k & 1) == 0 ? dx : -dx, oy = (k & 2) == 0 ? dy : -dy;
				int al = Math.round(255f / (k + 1));
				bb.addVertex(-1f, -1f, 0f).setUv(ox, oy).setColor(255, 255, 255, al);
				bb.addVertex(1f, -1f, 0f).setUv(1f + ox, oy).setColor(255, 255, 255, al);
				bb.addVertex(1f, 1f, 0f).setUv(1f + ox, 1f + oy).setColor(255, 255, 255, al);
				bb.addVertex(-1f, 1f, 0f).setUv(ox, 1f + oy).setColor(255, 255, 255, al);
			}
			BufferUploader.drawWithShader(bb.buildOrThrow());
			opaque(b); // beim Mischen geht die Deckkraft verloren
			TextureTarget t = a;
			a = b;
			b = t;
		}
		soft = a;
		temp = b;
		RenderSystem.getModelViewStack().popMatrix();
		RenderSystem.applyModelViewMatrix();
		RenderSystem.restoreProjectionMatrix();
		RenderSystem.enableCull();
		RenderSystem.enableDepthTest();
		main.bindWrite(true);
	}

	/** Lage im Bild: {Skalierung x, Skalierung y, Verschiebung x, Verschiebung y}. */
	static float[] pose(GuiGraphics g) {
		var m = g.pose().last().pose();
		return new float[] {m.m00(), m.m11(), m.m30(), m.m31()};
	}

	/** Zeichnet n Ecken (je 4 = ein Viereck). v: x, y, u, v je Ecke; u/v = Anteil am Bildschirm, (0,0) oben links. */
	static void mesh(GuiGraphics g, int tex, float[] v, int[] c, int n) {
		if (n == 0) {
			return;
		}
		g.flush();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.enableDepthTest();
		RenderSystem.depthFunc(515);
		RenderSystem.disableCull();
		RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
		Matrix4f m = g.pose().last().pose();
		BufferBuilder bb;
		if (tex == NONE) {
			RenderSystem.setShader(GameRenderer::getPositionColorShader);
			bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
			for (int i = 0; i < n; i++) {
				bb.addVertex(m, v[i * 4], v[i * 4 + 1], 0f).setColor(c[i]);
			}
		} else {
			RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
			RenderSystem.setShaderTexture(0, (tex == CLEAR ? half : soft).getColorTextureId());
			bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
			for (int i = 0; i < n; i++) {
				bb.addVertex(m, v[i * 4], v[i * 4 + 1], 0f).setUv(v[i * 4 + 2], 1f - v[i * 4 + 3]).setColor(c[i]);
			}
		}
		BufferUploader.drawWithShader(bb.buildOrThrow());
		RenderSystem.enableCull();
	}
}
