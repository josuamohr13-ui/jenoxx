package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Arrays;

/** Merkt sich fertig gerechnete Ecken, damit eine Figur nicht in jedem Bild neu geformt werden muss. */
final class Take implements VertexConsumer {
	private float[] f = new float[8 * 512]; // x y z u v nx ny nz
	private int[] c = new int[3 * 512]; // Farbe, Overlay, Licht
	private int n;

	void clear() {
		n = 0;
	}

	boolean empty() {
		return n == 0;
	}

	void play(VertexConsumer to, PoseStack.Pose pose) {
		if (n == 0) {
			return;
		}
		Emit e = new Emit(to, pose);
		for (int i = 0; i < n; i++) {
			int o = i * 8, k = i * 3;
			e.put(f[o], f[o + 1], f[o + 2], c[k], f[o + 3], f[o + 4], c[k + 1], c[k + 2], f[o + 5], f[o + 6], f[o + 7]);
		}
	}

	private void room() {
		if ((n + 1) * 8 > f.length) {
			f = Arrays.copyOf(f, f.length * 2);
			c = Arrays.copyOf(c, c.length * 2);
		}
	}

	public void addVertex(float x, float y, float z, int argb, float u, float v, int overlay, int light, float nx, float ny, float nz) {
		room();
		int o = n * 8, k = n * 3;
		f[o] = x;
		f[o + 1] = y;
		f[o + 2] = z;
		f[o + 3] = u;
		f[o + 4] = v;
		f[o + 5] = nx;
		f[o + 6] = ny;
		f[o + 7] = nz;
		c[k] = argb;
		c[k + 1] = overlay;
		c[k + 2] = light;
		n++;
	}

	public VertexConsumer addVertex(float x, float y, float z) {
		addVertex(x, y, z, -1, 0, 0, 0, 0, 0, 1, 0);
		return this;
	}

	public VertexConsumer setColor(int r, int g, int b, int a) {
		return setColor(a << 24 | r << 16 | g << 8 | b);
	}

	public VertexConsumer setColor(int argb) {
		c[n * 3 - 3] = argb;
		return this;
	}

	public VertexConsumer setUv(float u, float v) {
		f[n * 8 - 5] = u;
		f[n * 8 - 4] = v;
		return this;
	}

	public VertexConsumer setUv1(int u, int v) {
		c[n * 3 - 2] = u & 0xFFFF | v << 16;
		return this;
	}

	public VertexConsumer setUv2(int u, int v) {
		c[n * 3 - 1] = u & 0xFFFF | v << 16;
		return this;
	}

	public VertexConsumer setNormal(float x, float y, float z) {
		f[n * 8 - 3] = x;
		f[n * 8 - 2] = y;
		f[n * 8 - 1] = z;
		return this;
	}

	/** Gibt es erst ab 1.21.11; hier ohne Bedeutung. */
	public VertexConsumer setLineWidth(float w) {
		return this;
	}
}
