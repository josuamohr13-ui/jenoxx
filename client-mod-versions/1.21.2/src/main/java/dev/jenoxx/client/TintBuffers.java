package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;

/** Shield Status: faerbt alles, was ueber diese Puffer gezeichnet wird, mit einer Farbe ein (Vertex-Farbe mal Faktor). */
public final class TintBuffers {
	private TintBuffers() {}

	public static MultiBufferSource wrap(MultiBufferSource src, int color) {
		int m = ShieldStatus.multiplier(color);
		float r = ((m >> 16) & 0xFF) / 255f, g = ((m >> 8) & 0xFF) / 255f, b = (m & 0xFF) / 255f;
		return type -> new Tinted(src.getBuffer(type), r, g, b);
	}

	private record Tinted(VertexConsumer d, float r, float g, float b) implements VertexConsumer {
		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			d.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			d.setColor(Math.round(red * r), Math.round(green * g), Math.round(blue * b), alpha);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			d.setUv(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			d.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			d.setUv2(0xF0, 0xF0); // leuchtet (volle Helligkeit), damit die Farbe gut zu sehen ist
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			d.setNormal(x, y, z);
			return this;
		}
	}
}
