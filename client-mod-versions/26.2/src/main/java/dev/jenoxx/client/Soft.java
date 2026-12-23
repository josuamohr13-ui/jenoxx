package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Glatte Formen fuer Cosmetics (Stoff, Glas, Schweife): Vierecke mit eigener Farbe und Normale je Ecke. */
final class Soft {
	private float[] v = new float[1536];
	private int[] c = new int[512];
	private int n;
	private final int light;
	/** Feinheit runder Formen: 1 = alle Flaechen, kleiner = weniger (fuer Figuren, die weiter weg stehen). */
	static float detail = 1;

	private static int fine(int parts, int least) {
		return detail == 1 || parts <= least ? parts : Math.max(least, Math.round(parts * detail));
	}

	Soft(int light) {
		this.light = light;
	}

	private void vert(float x, float y, float z, float nx, float ny, float nz, int argb, boolean glow) {
		if (n * 6 + 6 > v.length) {
			v = java.util.Arrays.copyOf(v, v.length * 2);
			c = java.util.Arrays.copyOf(c, c.length * 2);
		}
		int o = n * 6;
		v[o] = x;
		v[o + 1] = y;
		v[o + 2] = z;
		v[o + 3] = nx;
		v[o + 4] = ny;
		v[o + 5] = nz;
		c[n * 2] = argb;
		c[n * 2 + 1] = glow ? 1 : 0;
		n++;
		if ((n & 3) == 0) {
			orient(n - 4);
		}
	}

	/** Reihenfolge der vier Ecken passend zur Normale: neuere Versionen beleuchten Vorder- und Rueckseite danach. */
	private void orient(int first) {
		int a = first * 6, b = a + 6, d = a + 12, e = a + 18;
		float ux = v[d] - v[a], uy = v[d + 1] - v[a + 1], uz = v[d + 2] - v[a + 2];
		float wx = v[e] - v[b], wy = v[e + 1] - v[b + 1], wz = v[e + 2] - v[b + 2];
		float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
		float dot = nx * (v[a + 3] + v[d + 3]) + ny * (v[a + 4] + v[d + 4]) + nz * (v[a + 5] + v[d + 5]);
		if (dot > -0.4f * (float) Math.sqrt(nx * nx + ny * ny + nz * nz)) {
			return; // passt schon (oder schmale Kante quer zur Normale)
		}
		for (int i = 0; i < 6; i++) {
			float x = v[b + i];
			v[b + i] = v[e + i];
			v[e + i] = x;
		}
		for (int i = 0; i < 2; i++) {
			int x = c[first * 2 + 2 + i];
			c[first * 2 + 2 + i] = c[first * 2 + 6 + i];
			c[first * 2 + 6 + i] = x;
		}
	}

	/** Einzelne Ecke mit eigener Normale (immer vier hintereinander). */
	Soft corner(float x, float y, float z, float nx, float ny, float nz, int argb, boolean glow) {
		vert(x, y, z, nx, ny, nz, argb, glow);
		return this;
	}

	/** Ecke aus einem Gitter von {@link Cloth#surface}, um off entlang der Normale verschoben; flip = Rueckseite. */
	Soft at(float[] s, int index, float off, boolean flip, int argb, boolean glow) {
		int o = index * 6;
		float f = flip ? -1 : 1;
		vert(s[o] + s[o + 3] * off, s[o + 1] + s[o + 4] * off, s[o + 2] + s[o + 5] * off, s[o + 3] * f, s[o + 4] * f, s[o + 5] * f, argb, glow);
		return this;
	}

	/** Ebenes Viereck (a, b, c, d im Kreis) mit einer Farbe je Ecke. */
	Soft quad(float[] a, float[] b, float[] c1, float[] d, int ca, int cb, int cc, int cd, boolean glow) {
		float ux = c1[0] - a[0], uy = c1[1] - a[1], uz = c1[2] - a[2], wx = d[0] - b[0], wy = d[1] - b[1], wz = d[2] - b[2];
		float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
		float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (l < 1e-6f) {
			return this;
		}
		nx /= l;
		ny /= l;
		nz /= l;
		vert(a[0], a[1], a[2], nx, ny, nz, ca, glow);
		vert(b[0], b[1], b[2], nx, ny, nz, cb, glow);
		vert(c1[0], c1[1], c1[2], nx, ny, nz, cc, glow);
		vert(d[0], d[1], d[2], nx, ny, nz, cd, glow);
		return this;
	}

	Soft tri(float[] a, float[] b, float[] c1, int argb, boolean glow) {
		return quad(a, b, c1, c1, argb, argb, argb, argb, glow);
	}

	interface Colour {
		/** u rundherum 0..1, w von oben nach unten 0..1. */
		int at(float u, float w);
	}

	/** Ellipsoid. */
	Soft ball(float x, float y, float z, float rx, float ry, float rz, int around, int rings, boolean glow, Colour col) {
		return dome(x, y, z, rx, ry, rz, around, rings, 1, glow, col);
	}

	/** Kuppel: Ellipsoid nur bis zum Anteil part (0..1) von oben. */
	Soft dome(float x, float y, float z, float rx, float ry, float rz, int around, int rings, float part, boolean glow, Colour col) {
		around = fine(around, 6);
		rings = fine(rings, 4);
		float[] ca = new float[around + 1], sa = new float[around + 1], cb = new float[rings + 1], sb = new float[rings + 1];
		for (int i = 0; i <= around; i++) {
			ca[i] = (float) Math.cos(i * Math.PI * 2 / around);
			sa[i] = (float) Math.sin(i * Math.PI * 2 / around);
		}
		for (int j = 0; j <= rings; j++) {
			cb[j] = (float) Math.cos(j * Math.PI * part / rings);
			sb[j] = (float) Math.sin(j * Math.PI * part / rings);
		}
		for (int j = 0; j < rings; j++) {
			for (int i = 0; i < around; i++) {
				for (int k = 0; k < 4; k++) {
					int iu = i + (k == 1 || k == 2 ? 1 : 0), iw = j + (k >= 2 ? 1 : 0);
					float u = iu / (float) around, w = iw / (float) rings;
					float sx = sb[iw] * ca[iu], sy = -cb[iw], sz = sb[iw] * sa[iu];
					vert(x + sx * rx, y + sy * ry, z + sz * rz, sx, sy, sz, col.at(u, w), glow);
				}
			}
		}
		return this;
	}

	/** Schlauch entlang der Punkte (x, y, z je Punkt) mit eigenem Radius und eigener Farbe je Punkt. */
	Soft tube(float[] pts, float[] radius, int[] col, int sides, boolean glow) {
		sides = fine(sides, 6);
		int m = radius.length;
		float[] ring = new float[m * (sides + 1) * 6];
		float[] cos = new float[sides + 1], sin = new float[sides + 1];
		for (int i = 0; i <= sides; i++) {
			cos[i] = (float) Math.cos(i * Math.PI * 2 / sides);
			sin[i] = (float) Math.sin(i * Math.PI * 2 / sides);
		}
		int e = (m - 1) * 3;
		boolean closed = m > 3 && Math.abs(pts[0] - pts[e]) + Math.abs(pts[1] - pts[e + 1]) + Math.abs(pts[2] - pts[e + 2]) < 0.01f;
		for (int j = 0; j < m; j++) {
			int a = (j > 0 ? j - 1 : closed ? m - 2 : 0) * 3, b = (j < m - 1 ? j + 1 : closed ? 1 : m - 1) * 3;
			float tx = pts[b] - pts[a], ty = pts[b + 1] - pts[a + 1], tz = pts[b + 2] - pts[a + 2];
			float l = Math.max(1e-4f, (float) Math.sqrt(tx * tx + ty * ty + tz * tz));
			tx /= l;
			ty /= l;
			tz /= l;
			// zwei Achsen quer zur Richtung
			boolean along = Math.abs(tx) > 0.9f;
			float hx = along ? 0 : 1, hy = along ? 1 : 0;
			float sx = -tz * hy, sy = tz * hx, sz = tx * hy - ty * hx;
			float sl = Math.max(1e-4f, (float) Math.sqrt(sx * sx + sy * sy + sz * sz));
			sx /= sl;
			sy /= sl;
			sz /= sl;
			float qx = ty * sz - tz * sy, qy = tz * sx - tx * sz, qz = tx * sy - ty * sx;
			for (int i = 0; i <= sides; i++) {
				float ca = cos[i], sa = sin[i];
				int o = (j * (sides + 1) + i) * 6;
				float nx = sx * ca + qx * sa, ny = sy * ca + qy * sa, nz = sz * ca + qz * sa;
				ring[o] = pts[j * 3] + nx * radius[j];
				ring[o + 1] = pts[j * 3 + 1] + ny * radius[j];
				ring[o + 2] = pts[j * 3 + 2] + nz * radius[j];
				ring[o + 3] = nx;
				ring[o + 4] = ny;
				ring[o + 5] = nz;
			}
		}
		for (int j = 0; j + 1 < m; j++) {
			for (int i = 0; i < sides; i++) {
				int a = j * (sides + 1) + i, b = a + sides + 1;
				at(ring, a, 0, false, col[j], glow);
				at(ring, a + 1, 0, false, col[j], glow);
				at(ring, b + 1, 0, false, col[j + 1], glow);
				at(ring, b, 0, false, col[j + 1], glow);
			}
		}
		return this;
	}

	void submit(Cosmetics.Sink sink, PoseStack pose) {
		submit(sink, pose, light);
	}

	/** Mit dem Licht von jetzt: fertige Formen lassen sich so ueber mehrere Bilder wiederverwenden. */
	void submit(Cosmetics.Sink sink, PoseStack pose, int light) {
		if (n == 0) {
			return;
		}
		float[] vv = v;
		int[] cc = c;
		int count = n;
		int turn = Cosmetics.mirrored(pose) ? 3 : 0; // gespiegelte Seite: Ecken andersherum
		float[] up = Cosmetics.glowUp();
		sink.submit(pose, (p, vc) -> {
			float[] shine = Cosmetics.local(p, up);
			Emit to = new Emit(vc, p);
			for (int k = 0; k < count; k++) {
				int i = k ^ turn, o = i * 6;
				boolean glow = cc[i * 2 + 1] != 0, up1 = glow && shine != null;
				to.put(vv[o] / 16f, vv[o + 1] / 16f, vv[o + 2] / 16f, cc[i * 2], 0.5f, 0.5f, OverlayTexture.NO_OVERLAY, glow ? Cosmetics.FULL_BRIGHT : light,
						up1 ? shine[0] : vv[o + 3], up1 ? shine[1] : vv[o + 4], up1 ? shine[2] : vv[o + 5]);
			}
		});
	}
}
