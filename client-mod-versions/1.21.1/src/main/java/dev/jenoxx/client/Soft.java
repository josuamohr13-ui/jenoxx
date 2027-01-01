package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Glatte Formen fuer Cosmetics (Stoff, Glas, Schweife): Vierecke mit eigener Farbe und Normale je Ecke. */
final class Soft {
	private float[] v = new float[1536];
	private int[] c = new int[512];
	/** Textur-Koordinaten je Ecke; null = ueberall Weiss. */
	private float[] t;
	private float tu = 0.5f, tv = 0.5f;
	private int n;
	private final int light;
	/** Minecraft-Stil: gerade Kanten, jede Flaeche eine Farbe. */
	private final boolean block = Cosmetics.blocky;
	/** Pixel-Stil: jede Flaeche bekommt ein passend grosses, gemaltes Stueck aus pixels.png. */
	private final boolean paint = Cosmetics.blocky && Cosmetics.pixel;
	private boolean own, edge;
	private static final net.minecraft.resources.ResourceLocation PIXELS = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/pixels.png");
	/** Groesstes Stueck in Pixeln, Breite und Hoehe des Bildes (links mit Kanten, rechts ohne). */
	private static final int TILE = 24, PW = 608, PH = 304;
	/** Feinheit runder Formen: 1 = alle Flaechen, kleiner = weniger (fuer Figuren, die weiter weg stehen). */
	static float detail = 1;

	static int fine(int parts, int least) {
		if (detail < 0.5f) {
			least = Math.max(3, Math.round(least * 0.67f));
		}
		return detail == 1 || parts <= least ? parts : Math.max(least, Math.round(parts * detail));
	}

	/** Formen, die sich nie aendern: einmal fein und einmal grob fuer weit weg bauen. */
	static Soft fixed(java.util.Map<String, Soft> all, String key, java.util.function.Supplier<Soft> build) {
		boolean low = detail < 0.5f;
		return all.computeIfAbsent(low ? Cosmetics.tag(key) + "~" : Cosmetics.tag(key), k -> {
			float before = detail;
			detail = low ? 0.45f : 1;
			try {
				return build.get();
			} finally {
				detail = before;
			}
		});
	}

	/** Platz fuer fertige Formen: 0 = realistisch, 1 = Minecraft-Stil. */
	static int style() {
		return Cosmetics.look();
	}

	Soft(int light) {
		this.light = light;
		if (paint) {
			t = new float[c.length];
		}
	}

	/** Textur-Koordinaten fuer die naechsten Ecken (0.5, 0.5 = weiss). */
	Soft uv(float u, float v) {
		if (t == null || paint && !own) {
			t = new float[c.length];
			java.util.Arrays.fill(t, 0.5f);
		}
		own = true;
		tu = u;
		tv = v;
		return this;
	}

	private void vert(float x, float y, float z, float nx, float ny, float nz, int argb, boolean glow) {
		if (n * 6 + 6 > v.length) {
			v = java.util.Arrays.copyOf(v, v.length * 2);
			c = java.util.Arrays.copyOf(c, c.length * 2);
			if (t != null) {
				t = java.util.Arrays.copyOf(t, c.length);
			}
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
		if (t != null) {
			t[n * 2] = tu;
			t[n * 2 + 1] = tv;
		}
		n++;
		if ((n & 3) == 0) {
			if (block) {
				flat(n - 4);
			}
			orient(n - 4);
		}
	}

	/** Alle vier Ecken bekommen dieselbe Farbe und dieselbe Normale. */
	private void flat(int first) {
		if (paint && !own) {
			tile(first);
		}
		int a = 0, r = 0, g = 0, b = 0, o = first * 6;
		float nx = 0, ny = 0, nz = 0;
		for (int i = 0; i < 4; i++) {
			int col = c[(first + i) * 2];
			a += col >>> 24;
			r += col >> 16 & 255;
			g += col >> 8 & 255;
			b += col & 255;
			nx += v[o + i * 6 + 3];
			ny += v[o + i * 6 + 4];
			nz += v[o + i * 6 + 5];
		}
		int col = a / 4 << 24 | r / 4 << 16 | g / 4 << 8 | b / 4;
		if (paint && c[first * 2 + 1] == 0) { // das Bild ist nie ganz weiss: Farbe etwas anheben
			col = a / 4 << 24 | Math.min(255, r * 29 / 100) << 16 | Math.min(255, g * 29 / 100) << 8 | Math.min(255, b * 29 / 100);
		}
		float l = Math.max(1e-4f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
		for (int i = 0; i < 4; i++) {
			c[(first + i) * 2] = col;
			v[o + i * 6 + 3] = nx / l;
			v[o + i * 6 + 4] = ny / l;
			v[o + i * 6 + 5] = nz / l;
		}
	}

	/** Passendes Stueck aus pixels.png: ein Pixel je Modell-Pixel (wie beim Skin), oben im Bild zeigt nach oben. */
	private void tile(int first) {
		int o = first * 6;
		if (c[first * 2 + 1] != 0) { // leuchtet: ohne Muster
			for (int i = 0; i < 4; i++) {
				t[(first + i) * 2] = (PW - 1.5f) / PW;
				t[(first + i) * 2 + 1] = (PH - 1.5f) / PH;
			}
			return;
		}
		float ax = v[o + 6] - v[o], ay = v[o + 7] - v[o + 1], az = v[o + 8] - v[o + 2];
		float bx = v[o + 18] - v[o], by = v[o + 19] - v[o + 1], bz = v[o + 20] - v[o + 2];
		float la = (float) Math.sqrt(ax * ax + ay * ay + az * az), lb = (float) Math.sqrt(bx * bx + by * by + bz * bz);
		boolean upA = Math.abs(ay) * lb > Math.abs(by) * la;
		int w = size(upA ? lb : la), h = size(upA ? la : lb);
		if (w == 1 && h == 1) { // einzelner Pixel: eine von 64 Koernungen
			int k = first / 4 * 37 & 63;
			for (int i = 0; i < 4; i++) {
				t[(first + i) * 2] = 301.5f / PW;
				t[(first + i) * 2 + 1] = (k + 0.5f) / PH;
			}
			return;
		}
		boolean turn = upA ? ay < 0 : by < 0;
		float u0 = w * (w - 1) / 2 + (edge && w > 2 && h > 2 ? 0 : PW / 2), v0 = h * (h - 1) / 2;
		for (int i = 0; i < 4; i++) {
			boolean p = i == 1 || i == 2, q = i >= 2;
			boolean x = upA ? q : p, y = (upA ? p : q) != turn;
			t[(first + i) * 2] = (u0 + (x ? w - 0.03f : 0.03f)) / PW;
			t[(first + i) * 2 + 1] = (v0 + (y ? h - 0.03f : 0.03f)) / PH;
		}
	}

	private static int size(float len) {
		return Math.max(1, Math.min(TILE, Math.round(len)));
	}

	/** Minecraft-Stil: statt einer Kugel ein Quader aus Bildpunkten, jeder mit der Farbe, die dort auf der Kugel waere. */
	private Soft pixels(float x, float y, float z, float rx, float ry, float rz, float part, boolean glow, Colour col) {
		float k = 0.86f, y0 = -ry * k, y1 = part >= 1 ? ry * k : -ry * (float) Math.cos(Math.PI * part), least = Math.min(rx, Math.min(ry, rz));
		if (paint && part >= 1 && least > 2.9f) { // grosse Kugel: drei Quader durcheinander, die Ecken werden zu Stufen
			float a = 0.94f, b = 0.66f;
			box(x, y, z, rx, ry, rz, part, new float[]{-rx * a, -ry * b, -rz * b}, new float[]{rx * a, ry * b, rz * b}, glow, col);
			box(x, y, z, rx, ry, rz, part, new float[]{-rx * b, -ry * a, -rz * b}, new float[]{rx * b, ry * a, rz * b}, glow, col);
			return box(x, y, z, rx, ry, rz, part, new float[]{-rx * b, -ry * b, -rz * a}, new float[]{rx * b, ry * b, rz * a}, glow, col);
		}
		if (paint && part < 1 && Math.min(rx, rz) > 2.9f && y1 + ry > 2) { // grosse Kuppel: drei Lagen, nach oben schmaler
			float[] top = {0.45f, 0.78f, 0.97f}, wide = {0.95f, 0.8f, 0.52f};
			for (int i = 0; i < 3; i++) {
				float h1 = y1 - (y1 + ry) * (i == 0 ? 0 : top[i - 1]), h0 = y1 - (y1 + ry) * top[i];
				box(x, y, z, rx, ry, rz, part, new float[]{-rx * wide[i], h0, -rz * wide[i]}, new float[]{rx * wide[i], h1, rz * wide[i]}, glow, col);
			}
			return this;
		}
		return box(x, y, z, rx, ry, rz, part, new float[]{-rx * k, y0, -rz * k}, new float[]{rx * k, Math.max(y0 + 0.05f, y1), rz * k}, glow, col);
	}

	private Soft box(float x, float y, float z, float rx, float ry, float rz, float part, float[] lo, float[] hi, boolean glow, Colour col) {
		float[] p = new float[3];
		int[] cells = new int[3];
		for (int i = 0; i < 3; i++) {
			cells[i] = Math.max(1, Math.min(paint ? 11 : 8, Math.round((hi[i] - lo[i]) * (Math.abs(rx) > 1.2f ? 1 : 1.6f) * 1)));
		}
		for (int ax = 0; ax < 3; ax++) {
			int b = (ax + 1) % 3, d = (ax + 2) % 3;
			for (int s = -1; s <= 1; s += 2) {
				for (int i = 0; i < cells[b]; i++) {
					for (int j = 0; j < cells[d]; j++) {
						float sb = (hi[b] - lo[b]) / cells[b], sd = (hi[d] - lo[d]) / cells[d];
						p[ax] = s < 0 ? lo[ax] : hi[ax];
						p[b] = lo[b] + (i + 0.5f) * sb;
						p[d] = lo[d] + (j + 0.5f) * sd;
						double ux = p[0] / rx, uy = p[1] / ry, uz = p[2] / rz, l = Math.max(1e-4, Math.sqrt(ux * ux + uy * uy + uz * uz));
						float u = (float) (Math.atan2(uz, ux) / (Math.PI * 2)), w = (float) (Math.acos(Math.max(-1, Math.min(1, -uy / l))) / Math.PI / part);
						int argb = col.at(u < 0 ? u + 1 : u, Math.min(1, w));
						if (argb >>> 24 < 4) {
							continue;
						}
						if (paint && !glow && cells[b] > 2 && cells[d] > 2) { // heller Rand oben, dunkler unten
							int row = ax == 1 ? -1 : b == 1 ? i : j, rows = b == 1 ? cells[b] : cells[d];
							argb = PixelArt.tone(argb, row == 0 ? 0.9f : row == rows - 1 ? -1.8f : row > rows * 0.62f && (i + j & 1) == 0 ? -0.9f : 0);
						}
						for (int q = 0; q < 4; q++) {
							p[b] = lo[b] + (i + (q == 1 || q == 2 ? 1 : 0)) * sb;
							p[d] = lo[d] + (j + (q >= 2 ? 1 : 0)) * sd;
							vert(x + p[0], y + p[1], z + p[2], ax == 0 ? s : 0, ax == 1 ? s : 0, ax == 2 ? s : 0, argb, glow);
						}
					}
				}
			}
		}
		return this;
	}

	private static int shade(int argb, float k) {
		int r = Math.min(255, Math.round((argb >> 16 & 255) * k)), g = Math.min(255, Math.round((argb >> 8 & 255) * k)), b = Math.min(255, Math.round((argb & 255) * k));
		return argb & 0xFF000000 | r << 16 | g << 8 | b;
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
			if (t != null) {
				float f = t[first * 2 + 2 + i];
				t[first * 2 + 2 + i] = t[first * 2 + 6 + i];
				t[first * 2 + 6 + i] = f;
			}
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

	/** Drehkoerper um die y-Achse (Huete, Kronen): Profil aus Radius und Hoehe je Punkt, mit eigener Farbe je Punkt. */
	Soft lathe(float x, float z, float[] radius, float[] y, int[] col, int around, boolean glow) {
		around = block ? 4 : fine(around, 8);
		float wide = block ? 1.24f : 1, turn = block ? 0.5f : 0; // vier Seiten: eckig statt rund, gleich breit
		for (int j = 0; j + 1 < radius.length; j++) {
			float dr = radius[j + 1] - radius[j], dy = y[j + 1] - y[j], l = (float) Math.sqrt(dr * dr + dy * dy);
			if (l < 1e-4f) {
				continue;
			}
			// Normale quer zum Profil: laeuft es nach oben (-y), zeigt sie nach aussen
			float nr = -dy / l, ny = dr / l;
			for (int i = 0; i < around; i++) {
				for (int k = 0; k < 4; k++) {
					double a = (i + turn + (k == 1 || k == 2 ? 1 : 0)) * Math.PI * 2 / around;
					float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
					int q = j + (k >= 2 ? 1 : 0);
					vert(x + radius[q] * wide * ca, y[q], z + radius[q] * wide * sa, nr * ca, ny, nr * sa, col[Math.min(q, col.length - 1)], glow);
				}
			}
		}
		return this;
	}

	/** Quader mit runden Kanten; free = Bit je BoxMesh-Seite, die frei liegt (nur dort wird gerundet), sides = gezeichnete Seiten. */
	Soft rounded(float[] lo, float[] hi, float rad, int free, int sides, boolean glow, java.util.function.DoubleToIntFunction shade) {
		// Achsen: 0 = x, 1 = y, 2 = z; Seite je Achse und Richtung
		if (block) {
			rad = 0;
		}
		edge = true;
		int[][] side = {{BoxMesh.WEST, BoxMesh.EAST}, {BoxMesh.DOWN, BoxMesh.UP}, {BoxMesh.NORTH, BoxMesh.SOUTH}};
		float[] p = new float[3], nn = new float[3];
		for (int ax = 0; ax < 3; ax++) {
			int b = (ax + 1) % 3, d = (ax + 2) % 3;
			for (int s = 0; s < 2; s++) {
				if ((sides >> side[ax][s] & 1) == 0) {
					continue;
				}
				for (int k = 0; k < 4; k++) {
					int sb = k == 1 || k == 2 ? 1 : 0, sd = k >= 2 ? 1 : 0;
					point(p, lo, hi, rad, free, side, ax, s, b, sb, d, sd);
					vert(p[0], p[1], p[2], ax == 0 ? s * 2 - 1 : 0, ax == 1 ? s * 2 - 1 : 0, ax == 2 ? s * 2 - 1 : 0, shade.applyAsInt(p[1]), glow);
				}
			}
			if (rad <= 0) {
				continue;
			}
			// Kanten zwischen Achse b und d (laufen entlang ax)
			for (int e = 0; e < 4; e++) {
				int sb = e & 1, sd = e >> 1;
				if ((free >> side[b][sb] & 1) == 0 || (free >> side[d][sd] & 1) == 0) {
					continue;
				}
				for (int k = 0; k < 4; k++) {
					int sa = k == 1 || k == 2 ? 1 : 0;
					boolean onB = k < 2;
					if (onB) {
						point(p, lo, hi, rad, free, side, b, sb, ax, sa, d, sd);
					} else {
						point(p, lo, hi, rad, free, side, d, sd, ax, sa, b, sb);
					}
					java.util.Arrays.fill(nn, 0);
					nn[onB ? b : d] = (onB ? sb : sd) * 2 - 1;
					vert(p[0], p[1], p[2], nn[0], nn[1], nn[2], shade.applyAsInt(p[1]), glow);
				}
			}
		}
		for (int e = 0; e < 8 && rad > 0; e++) { // Ecken
			int s0 = e & 1, s1 = e >> 1 & 1, s2 = e >> 2;
			if ((free >> side[0][s0] & 1) == 0 || (free >> side[1][s1] & 1) == 0 || (free >> side[2][s2] & 1) == 0) {
				continue;
			}
			for (int k = 0; k < 4; k++) {
				int q = Math.min(k, 2);
				int[] s = {s0, s1, s2};
				point(p, lo, hi, rad, free, side, q, s[q], (q + 1) % 3, s[(q + 1) % 3], (q + 2) % 3, s[(q + 2) % 3]);
				vert(p[0], p[1], p[2], q == 0 ? s0 * 2 - 1 : 0, q == 1 ? s1 * 2 - 1 : 0, q == 2 ? s2 * 2 - 1 : 0, shade.applyAsInt(p[1]), glow);
			}
		}
		edge = false;
		return this;
	}

	/** Ecke der Seite (Achse a, Richtung sa) eines gerundeten Quaders. */
	private static void point(float[] p, float[] lo, float[] hi, float rad, int free, int[][] side, int a, int sa, int b, int sb, int d, int sd) {
		boolean fa = (free >> side[a][sa] & 1) != 0;
		p[a] = sa == 0 ? lo[a] : hi[a];
		float rb = fa && (free >> side[b][sb] & 1) != 0 ? rad : 0, rd = fa && (free >> side[d][sd] & 1) != 0 ? rad : 0;
		p[b] = sb == 0 ? lo[b] + rb : hi[b] - rb;
		p[d] = sd == 0 ? lo[d] + rd : hi[d] - rd;
	}

	/** Kuppel: Ellipsoid nur bis zum Anteil part (0..1) von oben. */
	Soft dome(float x, float y, float z, float rx, float ry, float rz, int around, int rings, float part, boolean glow, Colour col) {
		if (block) {
			return pixels(x, y, z, rx, ry, rz, part, glow, col);
		}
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
		sides = block ? 4 : fine(sides, 6);
		int m = radius.length;
		if (block && m > 9 && Math.abs(pts[0] - pts[m * 3 - 3]) + Math.abs(pts[1] - pts[m * 3 - 2]) + Math.abs(pts[2] - pts[m * 3 - 1]) < 0.01f) {
			// Ring: acht gerade Stuecke
			float[] p8 = new float[27], r8 = new float[9];
			int[] c8 = new int[9];
			for (int i = 0; i < 9; i++) {
				int from = Math.round(i * (m - 1) / 8f);
				System.arraycopy(pts, from * 3, p8, i * 3, 3);
				r8[i] = radius[from];
				c8[i] = col[from];
			}
			pts = p8;
			radius = r8;
			col = c8;
			m = 9;
		}
		float thick = 0;
		for (float x : radius) {
			thick = Math.max(thick, x);
		}
		float[] ring = new float[m * (sides + 1) * 6];
		float[] cos = new float[sides + 1], sin = new float[sides + 1];
		for (int i = 0; i <= sides; i++) {
			cos[i] = (float) Math.cos((i + (block ? 0.5 : 0)) * Math.PI * 2 / sides);
			sin[i] = (float) Math.sin((i + (block ? 0.5 : 0)) * Math.PI * 2 / sides);
		}
		int e = (m - 1) * 3;
		boolean closed = m > 3 && Math.abs(pts[0] - pts[e]) + Math.abs(pts[1] - pts[e + 1]) + Math.abs(pts[2] - pts[e + 2]) < 0.01f;
		// Hilfsachse, zu der die Kurve nie parallel laeuft: sonst verdreht sich der Schlauch unterwegs
		float[] most = new float[3];
		for (int j = 0; j + 1 < m; j++) {
			float x = pts[j * 3 + 3] - pts[j * 3], y = pts[j * 3 + 4] - pts[j * 3 + 1], z = pts[j * 3 + 5] - pts[j * 3 + 2];
			float l = Math.max(1e-4f, (float) Math.sqrt(x * x + y * y + z * z));
			most[0] = Math.max(most[0], Math.abs(x) / l);
			most[1] = Math.max(most[1], Math.abs(y) / l);
			most[2] = Math.max(most[2], Math.abs(z) / l);
		}
		int axis = most[0] <= most[1] && most[0] <= most[2] ? 0 : most[1] <= most[2] ? 1 : 2;
		for (int j = 0; j < m; j++) {
			int a = (j > 0 ? j - 1 : closed ? m - 2 : 0) * 3, b = (j < m - 1 ? j + 1 : closed ? 1 : m - 1) * 3;
			float tx = pts[b] - pts[a], ty = pts[b + 1] - pts[a + 1], tz = pts[b + 2] - pts[a + 2];
			float l = Math.max(1e-4f, (float) Math.sqrt(tx * tx + ty * ty + tz * tz));
			tx /= l;
			ty /= l;
			tz /= l;
			// zwei Achsen quer zur Richtung
			int h = axis;
			if (Math.abs(axis == 0 ? tx : axis == 1 ? ty : tz) > 0.96f) {
				h = Math.abs(tx) < 0.8f ? 0 : 1;
			}
			float hx = h == 0 ? 1 : 0, hy = h == 1 ? 1 : 0, hz = h == 2 ? 1 : 0;
			float sx = ty * hz - tz * hy, sy = tz * hx - tx * hz, sz = tx * hy - ty * hx;
			float sl = Math.max(1e-4f, (float) Math.sqrt(sx * sx + sy * sy + sz * sz));
			sx /= sl;
			sy /= sl;
			sz /= sl;
			float qx = ty * sz - tz * sy, qy = tz * sx - tx * sz, qz = tx * sy - ty * sx;
			for (int i = 0; i <= sides; i++) {
				float ca = cos[i], sa = sin[i];
				int o = (j * (sides + 1) + i) * 6;
				float nx = sx * ca + qx * sa, ny = sy * ca + qy * sa, nz = sz * ca + qz * sa;
				ring[o] = pts[j * 3] + nx * radius[j] * (block ? 1.2f : 1);
				ring[o + 1] = pts[j * 3 + 1] + ny * radius[j] * (block ? 1.2f : 1);
				ring[o + 2] = pts[j * 3 + 2] + nz * radius[j] * (block ? 1.2f : 1);
				ring[o + 3] = nx;
				ring[o + 4] = ny;
				ring[o + 5] = nz;
			}
		}
		if (block && !closed && thick > 0.6f) {
			edge = true;
			stairs(ring, pts, radius, col, glow);
			edge = false;
			return this;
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

	/** Minecraft-Stil: ein Schlauch aus lauter geraden Quadern, die stufenweise duenner werden. */
	private void stairs(float[] ring, float[] pts, float[] radius, int[] col, boolean glow) {
		int m = radius.length, step = m > 8 ? 2 : 1;
		for (int j = 0; j + 1 < m; j += step) {
			int to = Math.min(m - 1, j + step);
			float r = (radius[j] + radius[to]) / 2 * 1.2f;
			float[][] p = new float[8][3];
			for (int i = 0; i < 4; i++) {
				int o = (j * 5 + i) * 6;
				for (int k = 0; k < 3; k++) {
					p[i][k] = pts[j * 3 + k] + ring[o + 3 + k] * r;
					p[i + 4][k] = pts[to * 3 + k] + ring[o + 3 + k] * r;
				}
			}
			for (int i = 0; i < 4; i++) {
				int e = (i + 1) % 4, o = (j * 5 + i) * 6, q = (j * 5 + e) * 6;
				float nx = (ring[o + 3] + ring[q + 3]) * 0.707f, ny = (ring[o + 4] + ring[q + 4]) * 0.707f, nz = (ring[o + 5] + ring[q + 5]) * 0.707f;
				for (int k : new int[]{i, e, e + 4, i + 4}) {
					vert(p[k][0], p[k][1], p[k][2], nx, ny, nz, col[j], glow);
				}
			}
			float tx = pts[to * 3] - pts[j * 3], ty = pts[to * 3 + 1] - pts[j * 3 + 1], tz = pts[to * 3 + 2] - pts[j * 3 + 2];
			float l = Math.max(1e-4f, (float) Math.sqrt(tx * tx + ty * ty + tz * tz));
			for (int s = -1; s <= 1; s += 2) {
				for (int i = 0; i < 4; i++) {
					float[] k = p[s < 0 ? i : i + 4];
					vert(k[0], k[1], k[2], tx / l * s, ty / l * s, tz / l * s, col[j], glow);
				}
			}
		}
	}

	void submit(Cosmetics.Sink sink, PoseStack pose) {
		submit(sink, pose, light);
	}

	/** Mit dem Licht von jetzt: fertige Formen lassen sich so ueber mehrere Bilder wiederverwenden. */
	void submit(Cosmetics.Sink sink, PoseStack pose, int light) {
		submit(sink, pose, light, null);
	}

	/** tex = eigene Textur; null = die gemeinsame mit Weiss und den kleinen Bildern. */
	void submit(Cosmetics.Sink sink, PoseStack pose, int light, net.minecraft.resources.ResourceLocation tex) {
		if (n == 0) {
			return;
		}
		if (paint && !own && tex == null) {
			tex = PIXELS;
		}
		float[] vv = v;
		int[] cc = c;
		float[] tt = t;
		int count = n;
		int turn = Cosmetics.mirrored(pose) ? 3 : 0; // gespiegelte Seite: Ecken andersherum
		float[] up = Cosmetics.glowUp();
		boolean lift = Cosmetics.pixel && up != null; // Pixel-Stil: Seiten etwas heller, damit die Farben leuchten
		Cosmetics.Geometry geo = (p, vc) -> {
			float[] shine = Cosmetics.local(p, up);
			float lx = lift && shine != null ? shine[0] * 0.5f : 0, ly = lift && shine != null ? shine[1] * 0.5f : 0, lz = lift && shine != null ? shine[2] * 0.5f : 0;
			Emit to = new Emit(vc, p);
			for (int k = 0; k < count; k++) {
				int i = k ^ turn, o = i * 6;
				boolean glow = cc[i * 2 + 1] != 0, up1 = glow && shine != null;
				to.put(vv[o] / 16f, vv[o + 1] / 16f, vv[o + 2] / 16f, cc[i * 2], tt == null ? 0.5f : tt[i * 2], tt == null ? 0.5f : tt[i * 2 + 1], OverlayTexture.NO_OVERLAY, glow ? Cosmetics.FULL_BRIGHT : light,
						up1 ? shine[0] : vv[o + 3] + lx, up1 ? shine[1] : vv[o + 4] + ly, up1 ? shine[2] : vv[o + 5] + lz);
			}
		};
		if (tex == null) {
			sink.submit(pose, geo);
		} else {
			sink.submit(pose, tex, geo);
		}
	}
}
