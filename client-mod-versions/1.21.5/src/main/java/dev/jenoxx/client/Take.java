package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Arrays;

/** Merkt sich fertig gerechnete Ecken, damit eine Figur nicht in jedem Bild neu geformt werden muss. */
final class Take implements VertexConsumer {
	private float[] f = new float[8 * 512]; // x y z u v nx ny nz
	private int[] c = new int[3 * 512]; // Farbe, Overlay, Licht
	private int n;

	/** Reihenfolge beim Zeichnen: erst alles Deckende, dann Glas, zuletzt Leuchten und Partikel (die verdecken nichts). */
	static final int SOLID = 0, GLASS = 1, GLOW = 2;
	private byte[] kind = new byte[128];
	private final int[] count = new int[3];
	private int sorted = -1;

	void clear() {
		n = 0;
		sorted = -1;
	}

	/** Gibt es Flaechen dieser Art? atlas = gemeinsame Textur, dort sind Flaechen mit Bild immer weich. */
	boolean has(int k, boolean atlas) {
		if (sorted != n) {
			sorted = n;
			count[0] = count[1] = count[2] = 0;
			if (kind.length < n / 4) {
				kind = new byte[Math.max(n / 4, kind.length * 2)];
			}
			for (int q = 0; q < n / 4; q++) {
				int a = 255;
				boolean picture = false;
				for (int i = q * 4; i < q * 4 + 4; i++) {
					a = Math.min(a, c[i * 3] >>> 24);
					picture |= atlas && (Math.abs(f[i * 8 + 3] - 0.5f) > 0.01f || Math.abs(f[i * 8 + 4] - 0.5f) > 0.01f);
				}
				int is = picture || a < 64 ? GLOW : a < 250 ? GLASS : SOLID;
				kind[q] = (byte) is;
				count[is]++;
			}
		}
		return count[k] > 0;
	}

	/** Nur die Flaechen einer Art (vorher {@link #has} fragen). */
	void play(VertexConsumer to, PoseStack.Pose pose, int only) {
		Crowd.drawn(count[only]);
		Emit e = new Emit(to, pose);
		for (int q = 0; q < sorted / 4; q++) {
			if (kind[q] == only) {
				for (int i = q * 4; i < q * 4 + 4; i++) {
					int o = i * 8, k = i * 3;
					e.put(f[o], f[o + 1], f[o + 2], c[k], f[o + 3], f[o + 4], c[k + 1], c[k + 2], f[o + 5], f[o + 6], f[o + 7]);
				}
			}
		}
	}

	/** Flaechen weglassen, die auf die Entfernung nur noch ein paar Bildpunkte gross waeren (area in Bloecken im Quadrat). */
	void thin(float area) {
		float min = area * area * 4; // verglichen wird die doppelte Flaeche im Quadrat
		int keep = 0;
		for (int q = 0; q < n / 4; q++) {
			int a = q * 32;
			float ux = f[a + 16] - f[a], uy = f[a + 17] - f[a + 1], uz = f[a + 18] - f[a + 2], wx = f[a + 24] - f[a + 8], wy = f[a + 25] - f[a + 9], wz = f[a + 26] - f[a + 10];
			float x = uy * wz - uz * wy, y = uz * wx - ux * wz, z = ux * wy - uy * wx;
			if (x * x + y * y + z * z < min) {
				continue;
			}
			if (keep != q) {
				System.arraycopy(f, a, f, keep * 32, 32);
				System.arraycopy(c, q * 12, c, keep * 12, 12);
			}
			keep++;
		}
		n = keep * 4;
		sorted = -1;
	}

	boolean empty() {
		return n == 0;
	}

	void play(VertexConsumer to, PoseStack.Pose pose) {
		if (n == 0) {
			return;
		}
		Crowd.drawn(n / 4);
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
