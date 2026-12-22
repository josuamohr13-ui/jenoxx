package dev.jenoxx.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;
import org.joml.Matrix4f;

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
	private static final ResourceLocation CLEAR_ID = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "glass_clear");
	private static final ResourceLocation SOFT_ID = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "glass_soft");
	private static Picture clearPicture;
	private static Picture softPicture;
	private static RenderType clearType;
	private static RenderType softType;
	private static RenderType colorType;

	/** Zeigt auf die Farb-Textur eines TextureTarget; gehoert diesem, wird hier nie geschlossen. */
	private static final class Picture extends AbstractTexture {
		void set(GpuTexture t) {
			this.texture = t;
		}

		@Override
		public void close() {
			this.texture = null;
		}
	}

	private static RenderType type(ResourceLocation id) {
		return RenderType.create("jenoxx_" + id.getPath(), 1536, PICTURE, RenderType.CompositeState.builder()
				.setTextureState(new RenderStateShard.TextureStateShard(id, TriState.TRUE, false))
				.createCompositeState(false));
	}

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
				.createRenderPass(to.getColorTexture(), OptionalInt.empty())) {
			pass.setPipeline(blur(step));
			pass.setVertexBuffer(0, RenderSystem.getQuadVertexBuffer());
			pass.setIndexBuffer(indexBuffer, indices.type());
			pass.bindSampler("InSampler", from.getColorTexture());
			pass.drawIndexed(0, 6);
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
		if (clearPicture == null) {
			clearPicture = new Picture();
			softPicture = new Picture();
			Minecraft.getInstance().getTextureManager().register(CLEAR_ID, clearPicture);
			Minecraft.getInstance().getTextureManager().register(SOFT_ID, softPicture);
			clearType = type(CLEAR_ID);
			softType = type(SOFT_ID);
			colorType = RenderType.create("jenoxx_glass_color", 1536, COLOR, RenderType.CompositeState.builder()
					.createCompositeState(false));
		}
		clearPicture.set(half.getColorTexture());
		softPicture.set(soft.getColorTexture());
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
		RenderType type = tex == NONE ? colorType : tex == CLEAR ? clearType : softType;
		Matrix4f m = g.pose().last().pose();
		g.drawSpecial(source -> {
			VertexConsumer vc = source.getBuffer(type);
			for (int i = 0; i < n; i++) {
				vc.addVertex(m, v[i * 4], v[i * 4 + 1], 0f);
				if (tex != NONE) {
					vc.setUv(v[i * 4 + 2], 1f - v[i * 4 + 3]);
				}
				vc.setColor(c[i]);
			}
		});
	}
}
