package dev.jenoxx.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.PrimitiveTopology;
import java.util.OptionalDouble;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Zeichnet den Nachthimmel (SkyBox) dort, wo Vanilla die Sterne zeichnet - gleiche Drehung, gleiche Mischung. */
public final class SkyBoxRender {
	private static final Identifier TEX = Identifier.fromNamespaceAndPath("jenoxx", "skybox");
	private static DynamicTexture texture;
	private static GpuBuffer vertices;
	private static int indexCount;

	private SkyBoxRender() {}

	private static boolean ready() {
		if (vertices != null && SkyBox.current()) {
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
		texture = new DynamicTexture(() -> "JenoXx sky", img);
		Minecraft.getInstance().getTextureManager().register(TEX, texture);
		SkyBox.release();
		if (vertices != null) {
			return true; // Wuerfel gibt es schon, nur das Bild ist neu
		}
		float[] q = SkyBox.quads(100f);
		int verts = q.length / 5;
		try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(verts * DefaultVertexFormat.POSITION_TEX.getVertexSize())) {
			BufferBuilder b = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX);
			Matrix4f id = new Matrix4f();
			for (int i = 0; i < q.length; i += 5) {
				b.addVertex(id, q[i], q[i + 1], q[i + 2]).setUv(q[i + 3], q[i + 4]);
			}
			try (MeshData mesh = b.buildOrThrow()) {
				vertices = RenderSystem.getDevice().createBuffer(() -> "JenoXx sky", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
			}
		}
		indexCount = verts / 4 * 6;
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
		Matrix4fStack mv = RenderSystem.getModelViewStack();
		mv.pushMatrix();
		try {
			mv.mul(SkyBox.matrix(pose.last().pose()));
			GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(mv, new Vector4f(c[0], c[1], c[2], c[3]), new Vector3f(), new Matrix4f());
			RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
			GpuBuffer ib = indices.getBuffer(indexCount);
			var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "JenoXx sky",
					target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
				pass.setPipeline(RenderPipelines.CELESTIAL);
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("DynamicTransforms", transform);
				pass.bindTexture("Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
				pass.setVertexBuffer(0, vertices.slice());
				pass.setIndexBuffer(ib, indices.type());
				pass.drawIndexed(indexCount, 1, 0, 0, 0);
			}
		} finally {
			mv.popMatrix();
		}
	}
}
