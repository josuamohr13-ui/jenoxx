package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ab 26.2 gibt es keine Vertex-Puffer mehr, in die man direkt zeichnen kann: alles wird erst angemeldet und spaeter gezeichnet.
 * Diese Klasse merkt sich die Punkte je RenderType und meldet sie am Ende auf einmal an; die Overlays bleiben so wie in den anderen Versionen.
 */
public interface MultiBufferSource {
	Recorder WORLD = new Recorder();
	Recorder OUTLINE = new Recorder();

	VertexConsumer getBuffer(RenderType type);

	interface BufferSource extends MultiBufferSource {
		void endBatch(RenderType type);
	}

	/** Die Listen werden jedes Bild wiederverwendet (kein neuer Speicher pro Bild). */
	final class Recorder implements BufferSource {
		private final Map<RenderType, Points> all = new LinkedHashMap<>();
		private SubmitNodeCollector nodes;

		public Recorder begin(SubmitNodeCollector nodes) {
			this.nodes = nodes;
			for (Points p : all.values()) {
				p.n = 0;
			}
			return this;
		}

		@Override
		public VertexConsumer getBuffer(RenderType type) {
			return all.computeIfAbsent(type, t -> new Points());
		}

		@Override
		public void endBatch(RenderType type) {
			// gezeichnet wird erst nach submit()
		}

		public void submit() {
			for (Map.Entry<RenderType, Points> e : all.entrySet()) {
				Points p = e.getValue();
				if (p.n > 0) {
					nodes.submitCustomGeometry(new PoseStack(), e.getKey(), (pose, out) -> p.replay(out));
				}
			}
			nodes = null;
		}
	}

	/** Punkte zum spaeteren Zeichnen: je Punkt 9 Kommazahlen und 4 ganze Zahlen. */
	final class Points implements VertexConsumer {
		private static final int F = 9, I = 4;
		private static final int COLOR = 1, UV = 2, OVERLAY = 4, LIGHT = 8, NORMAL = 16, WIDTH = 32;
		private float[] f = new float[F * 256];
		private int[] i = new int[I * 256];
		private int n;

		private void has(int bit) {
			i[(n - 1) * I + 3] |= bit;
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			if ((n + 1) * F > f.length) {
				f = Arrays.copyOf(f, f.length * 2);
				i = Arrays.copyOf(i, i.length * 2);
			}
			f[n * F] = x;
			f[n * F + 1] = y;
			f[n * F + 2] = z;
			i[n * I + 3] = 0;
			n++;
			return this;
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			return setColor((a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255));
		}

		@Override
		public VertexConsumer setColor(int argb) {
			i[(n - 1) * I] = argb;
			has(COLOR);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			f[(n - 1) * F + 3] = u;
			f[(n - 1) * F + 4] = v;
			has(UV);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			i[(n - 1) * I + 1] = (u & 0xFFFF) | v << 16;
			has(OVERLAY);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			i[(n - 1) * I + 2] = (u & 0xFFFF) | v << 16;
			has(LIGHT);
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			f[(n - 1) * F + 5] = x;
			f[(n - 1) * F + 6] = y;
			f[(n - 1) * F + 7] = z;
			has(NORMAL);
			return this;
		}

		@Override
		public VertexConsumer setLineWidth(float width) {
			f[(n - 1) * F + 8] = width;
			has(WIDTH);
			return this;
		}

		private void replay(VertexConsumer out) {
			for (int k = 0; k < n; k++) {
				int a = k * F, b = k * I, bits = i[b + 3];
				out.addVertex(f[a], f[a + 1], f[a + 2]);
				if ((bits & COLOR) != 0) {
					out.setColor(i[b]);
				}
				if ((bits & UV) != 0) {
					out.setUv(f[a + 3], f[a + 4]);
				}
				if ((bits & OVERLAY) != 0) {
					out.setUv1(i[b + 1] & 0xFFFF, i[b + 1] >>> 16);
				}
				if ((bits & LIGHT) != 0) {
					out.setUv2(i[b + 2] & 0xFFFF, i[b + 2] >>> 16);
				}
				if ((bits & NORMAL) != 0) {
					out.setNormal(f[a + 5], f[a + 6], f[a + 7]);
				}
				if ((bits & WIDTH) != 0) {
					out.setLineWidth(f[a + 8]);
				}
			}
		}
	}
}
