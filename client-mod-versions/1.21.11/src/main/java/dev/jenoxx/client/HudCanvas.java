package dev.jenoxx.client;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.jenoxx.client.mixin.GuiRendererAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.OptionalInt;

/** Das Bild fuer {@link HudPicture} (je Minecraft-Version anders). */
public final class HudCanvas {
	static final boolean WORKS = true, DIRECT = true;
	private static TextureTarget target;
	/** Das Fadenkreuz dreht die Farben dahinter um, braucht also ein eigenes Bild. */
	private static TextureTarget cross;
	/** Wo im Bild das Fadenkreuz steht (Bildpunkte, von unten gezaehlt); null = gerade keins. */
	private static int[] crossArea;
	private static final RenderPipeline HUD = flat("hud_picture", BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA).withFragmentShader("core/blit_screen").build(),
			CROSS = flat("hud_cross", BlendFunction.INVERT).withFragmentShader("core/blit_screen").build(),
			EDGE = flat("hud_edge", BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA).withFragmentShader(Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "core/hud_edge")).withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER).build();
	private static boolean open;

	private HudCanvas() {}

	/** Ein Dreieck ueber den ganzen Schirm, ohne Eckpunkte und ohne Tiefe: billiger geht es nicht. */
	private static RenderPipeline.Builder flat(String name, BlendFunction blend) {
		return RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pipeline/" + name)).withVertexShader("core/screenquad").withSampler("InSampler")
				.withBlend(blend).withDepthWrite(false).withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withCull(false).withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES);
	}

	/** Solange gemalt wird, ist dieses Bild fuer alle der "Bildschirm". */
	public static RenderTarget redirect() {
		return open ? target : null;
	}

	static void begin(GuiGraphics g, int w, int h) {
		if (target == null) {
			target = new TextureTarget("JenoXx HUD", w, h, true);
		} else if (target.width != w || target.height != h) {
			target.resize(w, h);
		}
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
		open = true;
	}

	/** Bis hierher wurde nur gesammelt: jetzt alles ins Bild zeichnen. */
	static void finish(GuiGraphics g) {
		GuiRendererAccessor r = (GuiRendererAccessor) Minecraft.getInstance().gameRenderer;
		r.jenoxx$guiRenderer().render(r.jenoxx$fogRenderer().getBuffer(FogRenderer.FogMode.NONE));
	}

	/** Teile, die Minecraft erst nach dem HUD zeichnet (ab 1.21.9): sonst fehlen sie im Bild. */
	static void rest(net.minecraft.client.gui.Gui gui) {
		gui.renderDeferredSubtitles();
	}

	/** Dunkler Rand von Minecraft (0 bis 255) gleich mit ins Bild, unter alles andere. */
	static void edge(int dark) {
		if (dark <= 0) {
			return;
		}
		GpuBufferSlice c = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(), new Vector4f(dark / 255f, 0, 0, 1), new Vector3f(), new Matrix4f());
		GpuTextureView tex = Minecraft.getInstance().getTextureManager().getTexture(Identifier.withDefaultNamespace("textures/misc/vignette.png")).getTextureView();
		try (RenderPass pass = pass(target)) {
			pass.setPipeline(EDGE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", c);
			pass.bindTexture("InSampler", tex, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			pass.draw(0, 3);
		}
	}

	/** Fadenkreuz in sein eigenes Bild. false = es besteht nicht nur aus umgedrehten Farben und muss wie immer gezeichnet werden. */
	static boolean cross(GuiGraphics g, Runnable collect) {
		collect.run();
		GuiRenderState st = g.guiRenderState;
		float[] r = {Float.MAX_VALUE, Float.MAX_VALUE, -1, -1};
		boolean[] bad = {false};
		st.forEachElement(e -> {
			ScreenRectangle b = e.bounds();
			if (e.pipeline() != RenderPipelines.CROSSHAIR) {
				bad[0] = true;
			} else if (b != null) {
				r[0] = Math.min(r[0], b.left());
				r[1] = Math.min(r[1], b.top());
				r[2] = Math.max(r[2], b.right());
				r[3] = Math.max(r[3], b.bottom());
			}
		}, GuiRenderState.TraverseRange.ALL);
		st.forEachItem(e -> bad[0] = true);
		st.forEachText(e -> bad[0] = true);
		st.forEachPictureInPicture(e -> bad[0] = true);
		if (bad[0]) {
			st.reset();
			return false;
		}
		if (r[2] < 0) {
			crossArea = null;
			return true;
		}
		if (cross == null) {
			cross = new TextureTarget("JenoXx crosshair", target.width, target.height, true);
		} else if (cross.width != target.width || cross.height != target.height) {
			cross.resize(target.width, target.height);
		}
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(cross.getColorTexture(), 0, cross.getDepthTexture(), 1.0);
		TextureTarget hud = target;
		target = cross;
		try {
			finish(g);
		} finally {
			target = hud;
		}
		float s = (float) Minecraft.getInstance().getWindow().getGuiScale();
		int x0 = Math.max(0, (int) Math.floor(r[0] * s) - 1), x1 = Math.min(target.width, (int) Math.ceil(r[2] * s) + 1);
		int y0 = Math.max(0, target.height - (int) Math.ceil(r[3] * s) - 1), y1 = Math.min(target.height, target.height - (int) Math.floor(r[1] * s) + 1);
		crossArea = x1 > x0 && y1 > y0 ? new int[] {x0, y0, x1 - x0, y1 - y0} : null;
		return true;
	}

	/** Wurde in diesem Bild noch etwas anderes gesammelt? Dann muss Minecraft das HUD in der richtigen Reihenfolge zeichnen. */
	static boolean empty(GuiGraphics g) {
		boolean[] any = {false};
		g.guiRenderState.forEachElement(e -> any[0] = true, GuiRenderState.TraverseRange.ALL);
		g.guiRenderState.forEachItem(e -> any[0] = true);
		g.guiRenderState.forEachText(e -> any[0] = true);
		g.guiRenderState.forEachPictureInPicture(e -> any[0] = true);
		return !any[0];
	}

	private static RenderPass pass(RenderTarget to) {
		return RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "JenoXx HUD", to.getColorTextureView(), OptionalInt.empty());
	}

	/** Beide Bilder direkt auf den Schirm, am grossen HUD-Werkzeug von Minecraft vorbei. */
	static void direct() {
		var near = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		try (RenderPass pass = pass(Minecraft.getInstance().getMainRenderTarget())) {
			pass.setPipeline(HUD);
			RenderSystem.bindDefaultUniforms(pass);
			pass.bindTexture("InSampler", target.getColorTextureView(), near);
			pass.draw(0, 3);
			if (crossArea != null) {
				pass.setPipeline(CROSS);
				pass.bindTexture("InSampler", cross.getColorTextureView(), near);
				pass.enableScissor(crossArea[0], crossArea[1], crossArea[2], crossArea[3]);
				pass.draw(0, 3);
				pass.disableScissor();
			}
		}
	}

	static void leave() {
		open = false;
	}

	static void draw(GuiGraphics g) {
		var win = Minecraft.getInstance().getWindow();
		// genau auf die Bildpunkte: der Schirm ist nicht immer ein Vielfaches der GUI-Groesse
		float s = 1f / (float) win.getGuiScale();
		g.nextStratum();
		g.guiRenderState.submitGuiElement(new BlitRenderState(RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
				TextureSetup.singleTexture(target.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)),
				new Matrix3x2f(g.pose()).scale(s, s), 0, 0, target.width, target.height, 0f, 1f, 1f, 0f, -1, null));
		g.nextStratum();
	}
}
