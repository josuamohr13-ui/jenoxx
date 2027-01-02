package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Modelle fuer den Pixel-Stil, wie im Modell-Editor gebaut: Knochen mit Gelenk, daran Quader und ausgeschnittene Pixelbilder. Ein
 * Pixel ist so gross wie beim Skin. Alle Bilder eines Modells liegen zusammen auf einer Textur, jede Flaeche ist nur ein Viereck.
 * Reines Java ohne Minecraft-Klassen. Einheiten: Modell-Pixel, y nach unten, +z vom Ruecken weg.
 */
final class Rig {
	/** Deckkraft, mit der ein Pixel als leuchtend gilt. */
	static final int GLOW = 0xFE;

	/** Kleines Pixelbild; 0 = durchsichtig. */
	static final class Img {
		final int w, h;
		final int[] p;
		private int ax = -1, ay;

		Img(int w, int h) {
			this.w = w;
			this.h = h;
			p = new int[w * h];
		}

		Img set(int x, int y, int c) {
			if (x >= 0 && y >= 0 && x < w && y < h) {
				p[y * w + x] = c;
			}
			return this;
		}

		int get(int x, int y) {
			return x < 0 || y < 0 || x >= w || y >= h ? 0 : p[y * w + x];
		}

		boolean on(int x, int y) {
			return get(x, y) >>> 24 > 8;
		}

		boolean glows() {
			for (int c : p) {
				if (c >>> 24 == GLOW) {
					return true;
				}
			}
			return false;
		}

		Img flipX() {
			Img o = new Img(w, h);
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					o.set(w - 1 - x, y, get(x, y));
				}
			}
			return o;
		}

		/** Zeilen aus Zeichen, jedes Zeichen eine Farbe; unbekannte sind durchsichtig. */
		static Img of(java.util.Map<Character, Integer> colors, String... rows) {
			Img o = new Img(rows[0].length(), rows.length);
			for (int y = 0; y < rows.length; y++) {
				for (int x = 0; x < rows[y].length(); x++) {
					o.set(x, y, colors.getOrDefault(rows[y].charAt(x), 0));
				}
			}
			return o;
		}
	}

	interface Paint {
		/** Farbe an dieser Stelle der Seite; side wie N, S, W, E, U, D. */
		int at(int side, int x, int y, int w, int h);
	}

	static final int N = 0, S = 1, W = 2, E = 3, U = 4, D = 5;

	/** Knochen: sitzt an (x, y, z) des Elternteils, gedreht um rest (rx, ry, rz) plus Bewegung (ax, ay, az) in Grad. */
	static final class Bone {
		final Bone up;
		float x, y, z, rx, ry, rz, ax, ay, az, scale = 1;
		boolean hidden;
		/** Je Flaeche: 4 Ecken, Normale, Textur u0 v0 u1 v1 (Ecken im Kreis ab oben links), leuchtet. */
		final List<float[]> faces = new ArrayList<>();
		private final float[] m = new float[12];
		/** Frei benutzbar von der Bewegung. */
		float k, r0;
		int i;

		Bone(Bone up, float x, float y, float z, float rx, float ry, float rz) {
			this.up = up;
			this.x = x;
			this.y = y;
			this.z = z;
			this.rx = rx;
			this.ry = ry;
			this.rz = rz;
		}
	}

	interface Out {
		void put(float x, float y, float z, float nx, float ny, float nz, float u, float v, boolean glow);
	}

	final List<Bone> bones = new ArrayList<>();
	private final List<Img> imgs = new ArrayList<>();
	private final List<Object[]> late = new ArrayList<>();
	int tw, th;
	int[] base, light;

	Bone bone(Bone up, float x, float y, float z) {
		return bone(up, x, y, z, 0, 0, 0);
	}

	Bone bone(Bone up, float x, float y, float z, float rx, float ry, float rz) {
		Bone b = new Bone(up, x, y, z, rx, ry, rz);
		bones.add(b);
		return b;
	}

	private Img keep(Img i) {
		for (Img o : imgs) {
			if (o.w == i.w && o.h == i.h && java.util.Arrays.equals(o.p, i.p)) {
				return o;
			}
		}
		imgs.add(i);
		return i;
	}

	/** Ausgeschnittenes Bild mit Dicke: linke obere Ecke bei (x0, y0), Mitte der Dicke bei z. back = Bild auf der Vorderseite (-z) oder null. */
	Rig plate(Bone b, Img im, float x0, float y0, float z, float thick) {
		return plate(b, im, null, x0, y0, z, thick, 1);
	}

	Rig plate(Bone b, Img im, Img front, float x0, float y0, float z, float thick) {
		return plate(b, im, front, x0, y0, z, thick, 1);
	}

	Rig plate(Bone b, Img im, Img front, float x0, float y0, float z, float thick, float cell) {
		Img a = keep(im), f = front == null ? a : keep(front);
		float x1 = x0 + im.w * cell, y1 = y0 + im.h * cell, h = thick / 2;
		face(b, a, new float[]{x0, y0, z + h, x1, y0, z + h, x1, y1, z + h, x0, y1, z + h, 0, 0, 1}, 0, 0, a.w, a.h);
		face(b, f, new float[]{x0, y0, z - h, x1, y0, z - h, x1, y1, z - h, x0, y1, z - h, 0, 0, -1}, 0, 0, f.w, f.h);
		if (thick < 0.05f) {
			return this;
		}
		// Raender: gleiche Kanten zusammengefasst, Farbe vom Pixel daneben
		for (int s = -1; s <= 1; s += 2) {
			for (int x = 0; x < im.w; x++) {
				for (int y = 0; y < im.h; y++) {
					int from = y;
					while (y < im.h && im.on(x, y) && !im.on(x + s, y)) {
						y++;
					}
					if (y > from) {
						float px = x0 + (s < 0 ? x : x + 1) * cell, a0 = y0 + from * cell, a1 = y0 + y * cell;
						face(b, a, new float[]{px, a0, z - h, px, a0, z + h, px, a1, z + h, px, a1, z - h, s, 0, 0}, x + 0.5f, from, x + 0.5f, y);
					}
				}
			}
			for (int y = 0; y < im.h; y++) {
				for (int x = 0; x < im.w; x++) {
					int from = x;
					while (x < im.w && im.on(x, y) && !im.on(x, y + s)) {
						x++;
					}
					if (x > from) {
						float py = y0 + (s < 0 ? y : y + 1) * cell, a0 = x0 + from * cell, a1 = x0 + x * cell;
						face(b, a, new float[]{a0, py, z - h, a1, py, z - h, a1, py, z + h, a0, py, z + h, 0, s, 0}, from, y + 0.5f, x, y + 0.5f);
					}
				}
			}
		}
		return this;
	}

	/** Quader, jede Seite mit eigenem Bild im Raster von cell. */
	Rig box(Bone b, float x0, float y0, float z0, float x1, float y1, float z1, Paint paint) {
		return box(b, x0, y0, z0, x1, y1, z1, 1, paint);
	}

	Rig box(Bone b, float x0, float y0, float z0, float x1, float y1, float z1, float cell, Paint paint) {
		int dx = n((x1 - x0) / cell), dy = n((y1 - y0) / cell), dz = n((z1 - z0) / cell);
		side(b, paint, N, dx, dy, new float[]{x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1});
		side(b, paint, S, dx, dy, new float[]{x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1});
		side(b, paint, W, dz, dy, new float[]{x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0});
		side(b, paint, E, dz, dy, new float[]{x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0});
		side(b, paint, U, dx, dz, new float[]{x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0});
		side(b, paint, D, dx, dz, new float[]{x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0});
		return this;
	}

	private static int n(float f) {
		return Math.max(1, Math.round(f));
	}

	private void side(Bone b, Paint paint, int side, int w, int h, float[] q) {
		Img i = new Img(w, h);
		boolean any = false;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int c = paint.at(side, x, y, w, h);
				i.set(x, y, c);
				any |= c != 0;
			}
		}
		if (any) {
			face(b, keep(i), q, 0, 0, w, h);
		}
	}

	private void face(Bone b, Img im, float[] q, float u0, float v0, float u1, float v1) {
		late.add(new Object[]{b, im, q, new float[]{u0, v0, u1, v1}});
	}

	/** Alle Bilder auf eine Textur legen. */
	Rig done() {
		List<Img> order = new ArrayList<>(imgs);
		order.sort((a, b) -> b.h - a.h);
		for (tw = 32; ; tw *= 2) {
			int x = 0, y = 0, row = 0;
			for (Img i : order) {
				if (x + i.w > tw) {
					x = 0;
					y += row;
					row = 0;
				}
				i.ax = x;
				i.ay = y;
				x += i.w;
				row = Math.max(row, i.h);
			}
			th = y + row;
			if (th <= tw || tw >= 512) {
				break;
			}
		}
		base = new int[tw * th];
		light = new int[tw * th];
		for (Img i : order) {
			for (int y = 0; y < i.h; y++) {
				for (int x = 0; x < i.w; x++) {
					int c = i.get(x, y), at = (i.ay + y) * tw + i.ax + x;
					base[at] = c >>> 24 == GLOW ? c | 0xFF000000 : c;
					light[at] = c >>> 24 == GLOW ? c | 0xFF000000 : 0;
				}
			}
		}
		for (Object[] o : late) {
			Img im = (Img) o[1];
			float[] q = (float[]) o[2], uv = (float[]) o[3], e = new float[22];
			float in = 0.02f; // nie in das Nachbarbild greifen
			System.arraycopy(q, 0, e, 0, 15);
			e[15] = (im.ax + uv[0] + (uv[2] > uv[0] ? in : 0)) / tw;
			e[16] = (im.ay + uv[1] + (uv[3] > uv[1] ? in : 0)) / th;
			e[17] = (im.ax + uv[2] - (uv[2] > uv[0] ? in : 0)) / tw;
			e[18] = (im.ay + uv[3] - (uv[3] > uv[1] ? in : 0)) / th;
			e[19] = im.glows() ? 1 : 0;
			e[20] = Math.abs(q[12]) > 0.5f && uv[0] == uv[2] ? 1 : Math.abs(q[13]) > 0.5f && uv[1] == uv[3] ? 2 : 0;
			// von aussen gesehen gegen den Uhrzeigersinn, sonst beleuchtet Minecraft die Flaeche von hinten
			float ax = q[3] - q[0], ay = q[4] - q[1], az = q[5] - q[2], bx = q[6] - q[3], by = q[7] - q[4], bz = q[8] - q[5];
			e[21] = (ay * bz - az * by) * q[12] + (az * bx - ax * bz) * q[13] + (ax * by - ay * bx) * q[14] < 0 ? 3 : 0;
			((Bone) o[0]).faces.add(e);
		}
		late.clear();
		imgs.clear();
		return this;
	}

	/** Alle Flaechen in der jetzigen Haltung ausgeben. up = wie weit die Normalen nach oben gezogen werden (weniger grau). */
	void bake(Out out, float up, boolean edges) {
		for (Bone b : bones) {
			place(b);
		}
		for (Bone b : bones) {
			if (gone(b)) {
				continue;
			}
			float[] m = b.m;
			float inv = 1 / (float) Math.sqrt(m[0] * m[0] + m[4] * m[4] + m[8] * m[8]);
			for (float[] f : b.faces) {
				if (!edges && f[20] != 0) {
					continue; // von weitem sieht man die Dicke nicht
				}
				float nx = (m[0] * f[12] + m[1] * f[13] + m[2] * f[14]) * inv, ny = (m[4] * f[12] + m[5] * f[13] + m[6] * f[14]) * inv - up, nz = (m[8] * f[12] + m[9] * f[13] + m[10] * f[14]) * inv;
				float l = 1 / Math.max(1e-4f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
				for (int lay = 0; lay < (f[19] > 0 ? 2 : 1); lay++) {
					float off = lay * 0.03f;
					for (int i = 0; i < 4; i++) {
						int c = i ^ (int) f[21];
						float x = f[c * 3] + f[12] * off, y = f[c * 3 + 1] + f[13] * off, z = f[c * 3 + 2] + f[14] * off;
						boolean r = c == 1 || c == 2, d = c >= 2;
						out.put(m[0] * x + m[1] * y + m[2] * z + m[3], m[4] * x + m[5] * y + m[6] * z + m[7], m[8] * x + m[9] * y + m[10] * z + m[11],
								nx * l, ny * l, nz * l, r ? f[17] : f[15], d ? f[18] : f[16], lay == 1);
					}
				}
			}
		}
	}

	private static boolean gone(Bone b) {
		for (Bone o = b; o != null; o = o.up) {
			if (o.hidden) {
				return true;
			}
		}
		return false;
	}

	/** Lage des Knochens im Modell: Eltern * Ort * Rz * Ry * Rx * Groesse. Eltern stehen in der Liste immer davor. */
	private static void place(Bone b) {
		double a = Math.toRadians(b.rx + b.ax), e = Math.toRadians(b.ry + b.ay), g = Math.toRadians(b.rz + b.az);
		float sa = (float) Math.sin(a), ca = (float) Math.cos(a), se = (float) Math.sin(e), ce = (float) Math.cos(e), sg = (float) Math.sin(g), cg = (float) Math.cos(g), s = b.scale;
		float r0 = cg * ce * s, r1 = (cg * se * sa - sg * ca) * s, r2 = (cg * se * ca + sg * sa) * s, r4 = sg * ce * s, r5 = (sg * se * sa + cg * ca) * s, r6 = (sg * se * ca - cg * sa) * s, r8 = -se * s, r9 = ce * sa * s, r10 = ce * ca * s;
		float[] m = b.m;
		if (b.up == null) {
			m[0] = r0;
			m[1] = r1;
			m[2] = r2;
			m[3] = b.x;
			m[4] = r4;
			m[5] = r5;
			m[6] = r6;
			m[7] = b.y;
			m[8] = r8;
			m[9] = r9;
			m[10] = r10;
			m[11] = b.z;
			return;
		}
		float[] p = b.up.m;
		for (int i = 0; i < 12; i += 4) {
			float x = p[i], y = p[i + 1], z = p[i + 2];
			m[i] = x * r0 + y * r4 + z * r8;
			m[i + 1] = x * r1 + y * r5 + z * r9;
			m[i + 2] = x * r2 + y * r6 + z * r10;
			m[i + 3] = x * b.x + y * b.y + z * b.z + p[i + 3];
		}
	}
}
