package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.stream.IntStream;

/**
 * Der Boden unter der Himmel-Vorschau: eine kleine Landschaft aus Minecraft-Bloecken (Bilder aus dem aktiven Texture
 * Pack), Strahl fuer Strahl durch die Bloecke gerechnet - so sieht die Vorschau aus wie der Blick im Spiel.
 */
final class SkyGround {
	/** color = Farbe des Blocks (0 = hier ist Himmel), haze = wie weit er schon im Dunst liegt (0..1). */
	record Land(int[] color, float[] haze) {}

	private static final int AIR = 0, GRASS = 1, DIRT = 2, LOG = 3, LEAVES = 4;
	private static final float FAR = 150;
	private static final int TOP = 12;

	/** Bilder je Block, jeweils auch verkleinert (fuer weit weg). */
	private static volatile int[][][] tex;
	private static String packs = "";

	private SkyGround() {}

	/** Im Spiel-Thread aufrufen, bevor gerechnet wird: laedt die Block-Bilder (neu, wenn sich die Packs geaendert haben). */
	static void prepare() {
		Minecraft mc = Minecraft.getInstance();
		String now = String.valueOf(mc.getResourcePackRepository().getSelectedIds());
		if (tex != null && now.equals(packs)) {
			return;
		}
		packs = now;
		tex = new int[][][] {
				load("grass_block_top", 0x91BD59, 0xFF9A9A9A), load("grass_block_side", 0, 0xFF866043), load("dirt", 0, 0xFF866043),
				load("oak_log", 0, 0xFF6B5433), load("oak_leaves", 0x77AB2F, 0xFF8E8E8E), load("oak_log_top", 0, 0xFF9A7B4C)};
	}

	private static int[][] load(String name, int tint, int plain) {
		int[] px = null;
		int n = 16;
		try (var in = Minecraft.getInstance().getResourceManager()
				.open(ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png"))) {
			BufferedImage img = ImageIO.read(in);
			n = Integer.highestOneBit(Math.max(1, Math.min(128, img.getWidth())));
			px = new int[n * n];
			for (int i = 0; i < px.length; i++) {
				px[i] = img.getRGB(i % n * img.getWidth() / n, i / n * img.getWidth() / n);
			}
		} catch (Exception | LinkageError e) {
			px = new int[n * n];
			for (int i = 0; i < px.length; i++) {
				px[i] = plain;
			}
		}
		if (tint != 0) {
			for (int i = 0; i < px.length; i++) {
				int c = px[i];
				px[i] = c & 0xFF000000 | ((c >> 16) & 255) * ((tint >> 16) & 255) / 255 << 16 | ((c >> 8) & 255) * ((tint >> 8) & 255) / 255 << 8 | (c & 255) * (tint & 255) / 255;
			}
		}
		int levels = Integer.numberOfTrailingZeros(n) + 1;
		int[][] out = new int[levels][];
		out[0] = px;
		for (int l = 1; l < levels; l++) {
			int m = n >> l;
			out[l] = new int[m * m];
			for (int i = 0; i < m * m; i++) {
				int x = i % m * 2, y = i / m * 2, a = 0, r = 0, g = 0, b = 0;
				for (int k = 0; k < 4; k++) {
					int c = out[l - 1][(y + k / 2) * m * 2 + x + k % 2], w = c >>> 24;
					a += w;
					r += ((c >> 16) & 255) * w;
					g += ((c >> 8) & 255) * w;
					b += (c & 255) * w;
				}
				out[l][i] = a == 0 ? 0 : Math.min(255, a / 4 + (a > 300 ? 60 : 0)) << 24 | r / a << 16 | g / a << 8 | b / a;
			}
		}
		return out;
	}

	private static int height(int x, int z) {
		float flat = SkyBox.smooth(18, 60, (float) Math.sqrt(x * x + z * z));
		return (int) Math.floor(flat * (4.4f * Cosmetics.noise(x / 33f + 40, z / 33f + 40) - 1.3f));
	}

	/** Baum in dieser 9er-Zelle: {x, z, Hoehe des Bodens} oder null. */
	private static int[] tree(int cx, int cz) {
		int seed = cx * 7919 + cz * 104729;
		if (Cosmetics.rnd(seed) > 0.3f) {
			return null;
		}
		int x = cx * 9 + 2 + (int) (Cosmetics.rnd(seed + 1) * 5), z = cz * 9 + 2 + (int) (Cosmetics.rnd(seed + 2) * 5);
		return x * x + z * z < 420 ? null : new int[]{x, z, height(x, z)};
	}

	/** Bloecke nur einmal ausrechnen: das Land ist ueberall gleich. */
	private static final int R = (int) FAR + 4, W = 2 * R + 1, LOW = -5;
	private static byte[] blocks;

	private static synchronized byte[] blocks() {
		if (blocks != null) {
			return blocks;
		}
		int tall = TOP - LOW + 1;
		byte[] b = new byte[W * W * tall];
		for (int x = -R; x <= R; x++) {
			for (int z = -R; z <= R; z++) {
				int h = height(x, z);
				for (int y = LOW; y <= Math.min(TOP, h); y++) {
					b[at(x, y, z)] = (byte) (y == h ? GRASS : DIRT);
				}
			}
		}
		for (int cx = -R / 9 + 1; cx < R / 9 - 1; cx++) {
			for (int cz = -R / 9 + 1; cz < R / 9 - 1; cz++) {
				int[] t = tree(cx, cz);
				if (t == null) {
					continue;
				}
				int tallness = 4 + (int) (Cosmetics.rnd(cx * 31 + cz * 17) * 3);
				for (int dy = -2; dy <= 1; dy++) {
					int r = dy < 0 ? 2 : 1;
					for (int dx = -r; dx <= r; dx++) {
						for (int dz = -r; dz <= r; dz++) {
							int y = t[2] + tallness + dy;
							boolean corner = Math.abs(dx) == r && Math.abs(dz) == r;
							if (y <= TOP && !(corner && (dy == 1 || Cosmetics.rnd(t[0] + dx * 5 + dz * 11 + dy * 3) > 0.5f))) {
								b[at(t[0] + dx, y, t[1] + dz)] = LEAVES;
							}
						}
					}
				}
				for (int y = t[2] + 1; y < t[2] + tallness && y <= TOP; y++) {
					b[at(t[0], y, t[1])] = LOG;
				}
				b[at(t[0], t[2], t[1])] = DIRT;
			}
		}
		return blocks = b;
	}

	private static int at(int x, int y, int z) {
		return ((y - LOW) * W + z + R) * W + x + R;
	}

	/** Landschaft fuer eine Kamera: yaw (Bogenmass), pitch nach oben, f = Brennweite in Bildpunkten. */
	static Land paint(int w, int h, double yaw, double pitch, double f) {
		int[][][] tx = tex;
		int[] color = new int[w * h];
		float[] haze = new float[w * h];
		if (tx == null) {
			return new Land(color, haze);
		}
		byte[] b = blocks();
		double cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(pitch), sp = Math.sin(pitch);
		double eye = height(0, 0) + 1 + 1.62;
		IntStream.range(0, h).parallel().forEach(j -> {
			for (int i = 0; i < w; i++) {
				double x = (w / 2.0 - i - 0.5) / f, y = (h / 2.0 - j - 0.5) / f, ry = y * cp + sp, rz = -y * sp + cp;
				double dx = x * cy - rz * sy, dz = x * sy + rz * cy, l = Math.sqrt(dx * dx + ry * ry + dz * dz);
				ray(tx, b, eye, dx / l, ry / l, dz / l, f, j * w + i, color, haze);
			}
		});
		return new Land(color, haze);
	}

	private static void ray(int[][][] tx, byte[] b, double eye, double dx, double dy, double dz, double f, int at, int[] color, float[] haze) {
		double ox = 0.5, oz = 0.5;
		int x = 0, y = (int) Math.floor(eye), z = 0;
		int sx = dx < 0 ? -1 : 1, sy = dy < 0 ? -1 : 1, sz = dz < 0 ? -1 : 1;
		double ix = dx == 0 ? 1e9 : Math.abs(1 / dx), iy = dy == 0 ? 1e9 : Math.abs(1 / dy), iz = dz == 0 ? 1e9 : Math.abs(1 / dz);
		double nx = (dx < 0 ? ox : 1 - ox) * ix, nz = (dz < 0 ? oz : 1 - oz) * iz, ny = (dy < 0 ? eye - y : y + 1 - eye) * iy;
		while (true) {
			int face; // 0 = Seite in x, 1 = oben/unten, 2 = Seite in z
			double t;
			if (nx < ny && nx < nz) {
				x += sx;
				t = nx;
				nx += ix;
				face = 0;
			} else if (ny < nz) {
				y += sy;
				t = ny;
				ny += iy;
				face = 1;
			} else {
				z += sz;
				t = nz;
				nz += iz;
				face = 2;
			}
			if (t > FAR || y < LOW || y > TOP && dy >= 0) {
				return;
			}
			if (y > TOP) {
				continue;
			}
			int block = b[at(x, y, z)];
			if (block == AIR) {
				continue;
			}
			double px = ox + dx * t, py = eye + dy * t, pz = oz + dz * t;
			double u = face == 0 ? pz : px, v = face == 1 ? pz : -py;
			int[][] mip = tx[block == GRASS ? face == 1 ? 0 : 1 : block == DIRT ? 2 : block == LOG ? face == 1 ? 5 : 3 : 4];
			int n = Integer.highestOneBit((int) Math.round(Math.sqrt(mip[0].length)));
			// weit weg oder flach gesehen: kleineres Bild, sonst flimmert es
			double slant = Math.max(0.12, Math.abs(face == 0 ? dx : face == 1 ? dy : dz));
			double foot = t / f * n / Math.sqrt(slant);
			int level = foot <= 1 ? 0 : Math.min(mip.length - 1, (int) Math.round(Math.log(foot) / Math.log(2)));
			int m = n >> level;
			int c = mip[level][Math.min(m - 1, (int) ((v - Math.floor(v)) * m)) * m + Math.min(m - 1, (int) ((u - Math.floor(u)) * m))];
			if (block == LEAVES && c >>> 24 < 110) {
				continue; // Loch im Laub
			}
			float shade = face == 0 ? 0.6f : face == 2 ? 0.8f : dy < 0 ? 1f : 0.5f;
			if (block == GRASS && face == 1 && y < TOP && b[at(x, y + 1, z)] == AIR) {
				// Schatten unter Baeumen und an Kanten
				for (int up = 2; up < 8 && y + up <= TOP; up++) {
					if (b[at(x, y + up, z)] == LEAVES) {
						shade = 0.72f;
						break;
					}
				}
			}
			color[at] = 0xFF000000 | Math.round(((c >> 16) & 255) * shade) << 16 | Math.round(((c >> 8) & 255) * shade) << 8 | Math.round((c & 255) * shade);
			haze[at] = SkyBox.smooth(FAR * 0.45f, FAR * 0.98f, (float) t);
			return;
		}
	}
}
