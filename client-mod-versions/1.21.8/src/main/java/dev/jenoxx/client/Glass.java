package dev.jenoxx.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3x2f;

import java.util.OptionalInt;

/**
 * Grafik-Teil des Fluessig-Glas-Effekts (je Minecraft-Version anders): merkt sich das Bild der Welt, bevor das GUI
 * dazukommt - einmal klar, einmal weich - und zeichnet daraus Netze. Die Formen rechnet {@link Liquid} aus.
 */
public final class Glass {
	static final int NONE = 0;
	static final int CLEAR = 1;
	static final int SOFT = 2;

	/** Wie das normale GUI, aber beide Seiten der Vierecke sind sichtbar. */
	private static final RenderPipeline COLOR = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
			.withLocation(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pipeline/glass_color"))
			.withCull(false)
			.build();
	private static final RenderPipeline PICTURE = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
			.withLocation(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pipeline/glass_picture"))
			.withCull(false)
			.build();

	/** Versatz je Durchgang; der erste Schritt dient auch zum Verkleinern. */
	private static final float[] STEPS = {0.5f, 1.5f, 2.5f, 4.5f, 6.5f, 8.5f};
	private static final RenderPipeline[] BLUR = new RenderPipeline[STEPS.length];

	private static RenderPipeline blur(int i) {
		if (BLUR[i] == null) {
			BLUR[i] = RenderPipeline.builder()
				.withLocation(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pipeline/glass_blur_" + i))
				.withVertexShader("core/blit_screen")
				.withFragmentShader(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "core/glass_blur"))
				.withShaderDefine("STEP", STEPS[i])
				.withSampler("InSampler")
				.withDepthWrite(false)
				.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
				.withCull(false)
				.withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS)
				.build();
		}
		return BLUR[i];
	}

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

	private static TextureTarget size(TextureTarget t, String name, int w, int h) {
		if (t == null) {
			t = new TextureTarget("JenoXx Glass " + name, w, h, false);
		} else if (t.width != w || t.height != h) {
			t.resize(w, h);
		}
		t.setFilterMode(FilterMode.LINEAR);
		return t;
	}

	/** Zeichnet from weichgezeichnet (vier versetzte Kopien gemittelt) in to. */
	private static void pass(RenderTarget from, RenderTarget to, int step) {
		RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		var indexBuffer = indices.getBuffer(6);
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
				.createRenderPass(() -> "JenoXx Glass", to.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(blur(step));
			RenderSystem.bindDefaultUniforms(pass);
			pass.setVertexBuffer(0, RenderSystem.getQuadVertexBuffer());
			pass.setIndexBuffer(indexBuffer, indices.type());
			pass.bindSampler("InSampler", from.getColorTextureView());
			pass.drawIndexed(0, 0, 6, 1);
		}
	}

	private static void capture(RenderTarget main) {
		int w = Math.max(8, main.width), h = Math.max(8, main.height);
		half = size(half, "clear", w / 2, h / 2);
		soft = size(soft, "soft", w / 4, h / 4);
		temp = size(temp, "temp", w / 4, h / 4);
		pass(main, half, 0);
		pass(half, soft, 0);
		// weich: sechs Durchgaenge, jeder mischt vier versetzte Kopien (danach liegt das Bild wieder in soft)
		for (int i = 0; i < STEPS.length; i++) {
			pass(i % 2 == 0 ? soft : temp, i % 2 == 0 ? temp : soft, i);
		}
	}

	/** Lage im Bild: {Skalierung x, Skalierung y, Verschiebung x, Verschiebung y}. */
	static float[] pose(GuiGraphics g) {
		var m = g.pose();
		return new float[] {m.m00(), m.m11(), m.m20(), m.m21()};
	}

	/** Zeichnet n Ecken (je 4 = ein Viereck). v: x, y, u, v je Ecke; u/v = Anteil am Bildschirm, (0,0) oben links. */
	static void mesh(GuiGraphics g, int tex, float[] v, int[] c, int n) {
		if (n == 0) {
			return;
		}
		// Gezeichnet wird erst spaeter: Ecken jetzt schon umrechnen und kopieren
		Matrix3x2f m = new Matrix3x2f(g.pose());
		float[] p = new float[n * 4];
		float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
		for (int i = 0; i < n * 4; i += 4) {
			float x = m.m00() * v[i] + m.m10() * v[i + 1] + m.m20();
			float y = m.m01() * v[i] + m.m11() * v[i + 1] + m.m21();
			p[i] = x;
			p[i + 1] = y;
			p[i + 2] = v[i + 2];
			p[i + 3] = 1f - v[i + 3];
			x0 = Math.min(x0, x);
			y0 = Math.min(y0, y);
			x1 = Math.max(x1, x);
			y1 = Math.max(y1, y);
		}
		int bx = (int) Math.floor(x0), by = (int) Math.floor(y0);
		ScreenRectangle bounds = new ScreenRectangle(bx, by, (int) Math.ceil(x1) - bx, (int) Math.ceil(y1) - by);
		ScreenRectangle scissor = g.scissorStack.peek();
		if (scissor != null) {
			bounds = scissor.intersection(bounds);
			if (bounds == null) {
				return; // ganz ausserhalb des sichtbaren Bereichs
			}
		}
		TextureSetup setup = tex == NONE ? TextureSetup.noTexture()
				: TextureSetup.singleTexture((tex == CLEAR ? half : soft).getColorTextureView());
		g.guiRenderState.submitGuiElement(new Mesh(p, java.util.Arrays.copyOf(c, n), tex != NONE, setup, scissor, bounds));
	}

	private record Mesh(float[] p, int[] c, boolean picture, TextureSetup textureSetup, ScreenRectangle scissorArea,
						ScreenRectangle bounds) implements GuiElementRenderState {
		@Override
		public RenderPipeline pipeline() {
			return picture ? PICTURE : COLOR;
		}

		@Override
		public void buildVertices(VertexConsumer vc, float z) {
			for (int i = 0; i < c.length; i++) {
				vc.addVertex(p[i * 4], p[i * 4 + 1], z);
				if (picture) {
					vc.setUv(p[i * 4 + 2], p[i * 4 + 3]);
				}
				vc.setColor(c[i]);
			}
		}
	}
}
