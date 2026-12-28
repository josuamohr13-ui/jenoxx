package dev.jenoxx.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Custom Sky: weicher Uebergang vom Himmel zum Horizont. Die Himmelsscheibe von Minecraft endet knapp ueber dem Horizont,
 * und ohne Nebel ist diese Kante hart zu sehen. Ein flacher Kegel in der Farbe des Horizonts (unten deckend, nach oben
 * durchsichtig) liegt darueber.
 */
public final class SkyHorizon {
	private static final int SEG = 48;
	private static final float R = 100, RIM = 2.4f, TOP = 16;

	private static GpuBuffer vertices;

	private SkyHorizon() {}

	private static void build() {
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized((SEG + 2) * DefaultVertexFormat.POSITION_COLOR.getVertexSize())) {
			BufferBuilder b = new BufferBuilder(bytes, VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
			b.addVertex(0, TOP, 0).setColor(0x00FFFFFF);
			for (int i = 0; i <= SEG; i++) {
				double a = Math.PI * 2 * i / SEG;
				b.addVertex((float) Math.sin(-a) * R, RIM, (float) Math.cos(-a) * R).setColor(0xFFFFFFFF);
			}
			try (MeshData mesh = b.buildOrThrow()) {
				vertices = RenderSystem.getDevice().createBuffer(() -> "JenoXx horizon", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
			}
		}
	}

	public static void render() {
		if (!CustomSky.active()) {
			return;
		}
		if (vertices == null) {
			build();
		}
		int rgb = CustomSky.horizon();
		Vector4f color = new Vector4f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, 1f);
		GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), color, new Vector3f(), new Matrix4f(), 0f);
		var target = Minecraft.getInstance().getMainRenderTarget();
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "JenoXx horizon",
				target.getColorTextureView(), OptionalInt.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
			pass.setPipeline(RenderPipelines.SUNRISE_SUNSET);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transform);
			pass.setVertexBuffer(0, vertices);
			pass.draw(0, SEG + 2);
		}
	}
}
