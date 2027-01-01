package dev.jenoxx.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;
import org.joml.Matrix4f;

/** Das Bild fuer {@link HudPicture} (je Minecraft-Version anders). */
public final class HudCanvas {
	static final boolean WORKS = true, DIRECT = false;
	private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "hud_picture");
	/** Das Bild hat seine Deckkraft schon eingerechnet. */
	private static final RenderPipeline PICTURE = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
			.withLocation(ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "pipeline/hud_picture"))
			.withBlend(new BlendFunction(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA))
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withDepthWrite(false)
			.withCull(false)
			.build();
	private static TextureTarget target;
	private static Picture picture;
	private static RenderType type;
	private static boolean open;

	/** Zeigt auf die Farb-Textur des Bildes; gehoert diesem, wird hier nie geschlossen. */
	private static final class Picture extends AbstractTexture {
		void set(GpuTexture t) {
			this.texture = t;
		}

		@Override
		public void close() {
			this.texture = null;
		}
	}

	private HudCanvas() {}

	/** Solange gemalt wird, ist dieses Bild fuer alle der "Bildschirm". */
	public static RenderTarget redirect() {
		return open ? target : null;
	}

	static void begin(GuiGraphics g, int w, int h) {
		g.flush();
		if (target == null) {
			target = new TextureTarget("JenoXx HUD", w, h, true);
			picture = new Picture();
			Minecraft.getInstance().getTextureManager().register(ID, picture);
			type = RenderType.create("jenoxx_hud_picture", 1536, PICTURE, RenderType.CompositeState.builder()
					.setTextureState(new RenderStateShard.TextureStateShard(ID, TriState.FALSE, false)).createCompositeState(false));
		} else if (target.width != w || target.height != h) {
			target.resize(w, h);
		}
		picture.set(target.getColorTexture());
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
		open = true;
	}

	static void finish(GuiGraphics g) {
		g.flush();
	}

	/** Teile, die Minecraft erst nach dem HUD zeichnet (ab 1.21.9). */
	static void rest(net.minecraft.client.gui.Gui gui) {}

	/** Den kurzen Weg am grossen HUD-Werkzeug vorbei gibt es nur in 1.21.11. */
	static void edge(int dark) {}

	static boolean cross(GuiGraphics g, Runnable collect) {
		return false;
	}

	static boolean empty(GuiGraphics g) {
		return false;
	}

	static void direct() {}

	static void leave() {
		open = false;
	}

	static void draw(GuiGraphics g) {
		g.flush();
		var win = Minecraft.getInstance().getWindow();
		// genau auf die Bildpunkte: der Schirm ist nicht immer ein Vielfaches der GUI-Groesse
		float w = (float) (win.getWidth() / win.getGuiScale());
		float h = (float) (win.getHeight() / win.getGuiScale());
		Matrix4f m = g.pose().last().pose();
		g.drawSpecial(buffers -> {
			VertexConsumer c = buffers.getBuffer(type);
			c.addVertex(m, 0, 0, 0).setUv(0, 1).setColor(-1);
			c.addVertex(m, 0, h, 0).setUv(0, 0).setColor(-1);
			c.addVertex(m, w, h, 0).setUv(1, 0).setColor(-1);
			c.addVertex(m, w, 0, 0).setUv(1, 1).setColor(-1);
		});
	}
}
