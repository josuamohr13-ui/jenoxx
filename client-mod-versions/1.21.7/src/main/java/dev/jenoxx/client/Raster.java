package dev.jenoxx.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Kleiner eigener 3D-Zeichner fuer Vorschauen: malt Quader und Item-Bilder mit Tiefe in ein Bild. Er braucht das Spiel
 * nicht (laeuft nebenbei in einem eigenen Thread) und sieht deshalb in jeder Minecraft-Version gleich aus.
 */
final class Raster {
	private static final float NEAR = 0.05f;
	private static final int[][] FACE = {{5, 4, 0, 1}, {2, 3, 7, 6}, {0, 4, 7, 3}, {1, 0, 3, 2}, {5, 1, 2, 6}, {4, 5, 6, 7}};

	final int w, h;
	final int[] px;
	private final float[] depth;
	private final Matrix4f proj = new Matrix4f();
	/** Licht (Richtung zum Licht im Blickraum) und Grundhelligkeit. */
	final Vector3f sun = new Vector3f(-0.35f, 0.75f, 0.56f).normalize();
	float ambient = 0.66f;

	Raster(int w, int h) {
		this.w = w;
		this.h = h;
		px = new int[w * h];
		depth = new float[w * h];
	}

	/** Neues Bild; fov = senkrechter Blickwinkel in Grad. */
	Raster clear(float fov) {
		java.util.Arrays.fill(px, 0);
		java.util.Arrays.fill(depth, 0);
		proj.identity().perspective((float) Math.toRadians(fov), w / (float) h, NEAR, 200);
		return this;
	}

	/** Viereck: vier Ecken (x, y, z) mit Texel-Koordinaten (u, v), gegen den Uhrzeigersinn. tint = Farbe (ARGB) darueber. */
	void quad(Matrix4f mv, float[] xyz, float[] uv, TexturePack.Tex tex, int tint, boolean shaded, float glow) {
		Vector3f[] p = new Vector3f[4];
		for (int i = 0; i < 4; i++) {
			p[i] = mv.transformPosition(new Vector3f(xyz[i * 3], xyz[i * 3 + 1], xyz[i * 3 + 2]));
		}
		float light = 1;
		if (shaded) {
			Vector3f n = new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[3]).sub(p[0]));
			if (n.lengthSquared() < 1e-14f) {
				return;
			}
			n.normalize();
			if (n.dot(p[0]) > 0) {
				n.negate(); // von beiden Seiten sichtbar
			}
			light = Math.min(1.12f, ambient + (1.12f - ambient) * Math.max(0, n.dot(sun)));
		}
		light += glow * (1 - light);
		// an der vorderen Ebene abschneiden, dann in Dreiecke teilen
		float[][] in = new float[4][], out = new float[8][];
		for (int i = 0; i < 4; i++) {
			Vector4f c = proj.transform(new Vector4f(p[i], 1));
			in[i] = new float[] {c.x, c.y, c.w, uv[i * 2], uv[i * 2 + 1]};
		}
		int n = 0;
		for (int i = 0; i < 4; i++) {
			float[] a = in[i], b = in[(i + 1) % 4];
			if (a[2] >= NEAR) {
				out[n++] = a;
			}
			if (a[2] >= NEAR != b[2] >= NEAR) {
				float t = (NEAR - a[2]) / (b[2] - a[2]);
				float[] m = new float[5];
				for (int k = 0; k < 5; k++) {
					m[k] = a[k] + (b[k] - a[k]) * t;
				}
				out[n++] = m;
			}
		}
		for (int i = 1; i + 1 < n; i++) {
			triangle(out[0], out[i], out[i + 1], tex, tint, light);
		}
	}

	private void triangle(float[] a, float[] b, float[] c, TexturePack.Tex tex, int tint, float light) {
		float ia = 1 / a[2], ib = 1 / b[2], ic = 1 / c[2];
		float ax = (a[0] * ia + 1) * 0.5f * w, ay = (1 - a[1] * ia) * 0.5f * h;
		float bx = (b[0] * ib + 1) * 0.5f * w, by = (1 - b[1] * ib) * 0.5f * h;
		float cx = (c[0] * ic + 1) * 0.5f * w, cy = (1 - c[1] * ic) * 0.5f * h;
		float area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
		if (Math.abs(area) < 1e-6f) {
			return;
		}
		int x0 = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, cx)))), x1 = Math.min(w - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
		int y0 = Math.max(0, (int) Math.floor(Math.min(ay, Math.min(by, cy)))), y1 = Math.min(h - 1, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));
		int tr = tint >> 16 & 255, tg = tint >> 8 & 255, tb = tint & 255, ta = tint >>> 24;
		for (int y = y0; y <= y1; y++) {
			for (int x = x0; x <= x1; x++) {
				float sx = x + 0.5f, sy = y + 0.5f;
				float wb = ((sx - ax) * (cy - ay) - (sy - ay) * (cx - ax)) / area;
				float wc = ((bx - ax) * (sy - ay) - (by - ay) * (sx - ax)) / area;
				float wa = 1 - wb - wc;
				if (wa < -1e-4f || wb < -1e-4f || wc < -1e-4f) {
					continue;
				}
				float iz = wa * ia + wb * ib + wc * ic;
				int o = y * w + x;
				if (iz <= depth[o] * 1.00002f) {
					continue;
				}
				int col;
				if (tex == null) {
					col = 0xFFFFFFFF;
				} else {
					float u = (wa * a[3] * ia + wb * b[3] * ib + wc * c[3] * ic) / iz, v = (wa * a[4] * ia + wb * b[4] * ib + wc * c[4] * ic) / iz;
					int tu = Math.max(0, Math.min(tex.w() - 1, (int) Math.floor(u))), tv = Math.max(0, Math.min(tex.h() - 1, (int) Math.floor(v)));
					col = tex.argb()[tv * tex.w() + tu];
				}
				int al = (col >>> 24) * ta / 255;
				if (al < 12) {
					continue;
				}
				int r = Math.min(255, Math.round((col >> 16 & 255) * tr / 255 * light)), g = Math.min(255, Math.round((col >> 8 & 255) * tg / 255 * light)), bl = Math.min(255, Math.round((col & 255) * tb / 255 * light));
				px[o] = al >= 250 ? 0xFF000000 | r << 16 | g << 8 | bl : over(px[o], al, r, g, bl);
				if (al >= 128) {
					depth[o] = iz;
				}
			}
		}
	}

	private static int over(int under, int a, int r, int g, int b) {
		int ua = under >>> 24, out = a + ua * (255 - a) / 255;
		if (out == 0) {
			return 0;
		}
		int k = ua * (255 - a) / 255;
		return out << 24 | (r * a + (under >> 16 & 255) * k) / out << 16 | (g * a + (under >> 8 & 255) * k) / out << 8 | (b * a + (under & 255) * k) / out;
	}

	/** Quader wie in Minecraft-Modellen: Textur-Ecke (u, v), Lage und Groesse in Modell-Pixeln, grow = nach allen Seiten dicker. */
	void box(Matrix4f mv, TexturePack.Tex tex, float u, float v, float x, float y, float z, float dx, float dy, float dz, float grow, boolean mirror, int texW, int tint) {
		float x0 = x - grow, x1 = x + dx + grow;
		float[][] c = BoxMesh.corners((mirror ? x1 : x0) / 16f, (y - grow) / 16f, (z - grow) / 16f, (mirror ? x0 : x1) / 16f, (y + dy + grow) / 16f, (z + dz + grow) / 16f);
		float[][] uvs = BoxMesh.uvs(u, v, dx, dy, dz);
		float k = tex.w() / (float) texW; // feinere Texturen aus HD-Paketen
		for (int s = 0; s < 6; s++) {
			float[] q = new float[12], r = uvs[s];
			for (int i = 0; i < 4; i++) {
				System.arraycopy(c[FACE[s][i]], 0, q, i * 3, 3);
			}
			quad(mv, q, new float[] {r[2] * k, r[1] * k, r[0] * k, r[1] * k, r[0] * k, r[3] * k, r[2] * k, r[3] * k}, tex, tint, true, 0);
		}
	}

	/** Item-Bild mit Dicke, wie Minecraft es in der Hand zeigt: 0..1 breit und hoch, Mitte der Tiefe bei 0.5. */
	void item(Matrix4f mv, TexturePack.Tex t, float glow) {
		int n = t.w(), rows = Math.min(t.h(), n); // bewegte Bilder: nur das erste
		float z0 = 7.5f / 16, z1 = 8.5f / 16;
		quad(mv, new float[] {1, 1, z1, 0, 1, z1, 0, 0, z1, 1, 0, z1}, new float[] {n, 0, 0, 0, 0, rows, n, rows}, t, -1, true, glow);
		quad(mv, new float[] {0, 1, z0, 1, 1, z0, 1, 0, z0, 0, 0, z0}, new float[] {0, 0, n, 0, n, rows, 0, rows}, t, -1, true, glow);
		for (int y = 0; y < rows; y++) {
			for (int x = 0; x < n; x++) {
				if (!solid(t, x, y, rows)) {
					continue;
				}
				float a = x / (float) n, b = (x + 1) / (float) n, top = 1 - y / (float) rows, bot = 1 - (y + 1) / (float) rows;
				float cu = x + 0.5f, cv = y + 0.5f;
				float[] uv = {cu, cv, cu, cv, cu, cv, cu, cv};
				if (!solid(t, x - 1, y, rows)) {
					quad(mv, new float[] {a, top, z1, a, top, z0, a, bot, z0, a, bot, z1}, uv, t, -1, true, glow);
				}
				if (!solid(t, x + 1, y, rows)) {
					quad(mv, new float[] {b, top, z0, b, top, z1, b, bot, z1, b, bot, z0}, uv, t, -1, true, glow);
				}
				if (!solid(t, x, y - 1, rows)) {
					quad(mv, new float[] {a, top, z1, b, top, z1, b, top, z0, a, top, z0}, uv, t, -1, true, glow);
				}
				if (!solid(t, x, y + 1, rows)) {
					quad(mv, new float[] {a, bot, z0, b, bot, z0, b, bot, z1, a, bot, z1}, uv, t, -1, true, glow);
				}
			}
		}
	}

	private static boolean solid(TexturePack.Tex t, int x, int y, int rows) {
		return x >= 0 && y >= 0 && x < t.w() && y < rows && t.argb()[y * t.w() + x] >>> 24 > 25;
	}

	/** Auf halbe Groesse mitteln: glatte Kanten. */
	int[] half() {
		int ow = w / 2, oh = h / 2;
		int[] out = new int[ow * oh];
		for (int y = 0; y < oh; y++) {
			for (int x = 0; x < ow; x++) {
				int a = 0, r = 0, g = 0, b = 0;
				for (int k = 0; k < 4; k++) {
					int c = px[(y * 2 + (k >> 1)) * w + x * 2 + (k & 1)], ca = c >>> 24;
					a += ca;
					r += (c >> 16 & 255) * ca;
					g += (c >> 8 & 255) * ca;
					b += (c & 255) * ca;
				}
				out[y * ow + x] = a == 0 ? 0 : a / 4 << 24 | r / a << 16 | g / a << 8 | b / a;
			}
		}
		return out;
	}
}
