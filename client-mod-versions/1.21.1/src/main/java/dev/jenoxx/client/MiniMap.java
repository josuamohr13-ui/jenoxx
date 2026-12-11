package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * Mini Map: kleine Live-Karte der Umgebung (wie eine Minecraft-Karte, mit Hoehen-Schattierung und Wassertiefe).
 * Dreht sich mit (oder Norden oben), rund oder eckig, mit Spielern, Mobs, Waypoints, N/O/S/W, Koordinaten und Biom.
 * Unter der Erde (und im Nether) zeigt sie die Hoehle auf deiner Hoehe statt der Oberflaeche.
 * Die Karte wird in ein eigenes Bild (128 x 128) gemalt und als Textur gezeichnet.
 */
public final class MiniMap {
	private MiniMap() {}

	private static final int TS = 128;
	private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "minimap");
	private static DynamicTexture tex;
	private static final int[] buf = new int[TS * TS];

	/** Farbe je Spalte: hohe 32 Bit = Tick der Berechnung, niedrige = ARGB. */
	private static final Long2LongOpenHashMap COLUMNS = new Long2LongOpenHashMap();
	private static long tick;
	private static boolean cave;
	private static int caveY;
	private static ClientLevel lastLevel;
	private static long lastBuildFrame = -10;

	public static void tick(Minecraft mc) {
		tick++;
		if (mc.level != lastLevel || COLUMNS.size() > 250_000) {
			COLUMNS.clear();
			lastLevel = mc.level;
		}
		if (mc.player == null || mc.level == null) {
			return;
		}
		BlockPos p = mc.player.blockPosition();
		boolean wasCave = cave;
		cave = Settings.MM_CAVES.bool() && (mc.level.dimensionType().hasCeiling()
				|| !mc.level.canSeeSky(p.above()) && mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p.above()) < 4);
		int y = p.getY();
		if (cave != wasCave || cave && Math.abs(y - caveY) > 2) {
			COLUMNS.clear(); // andere Ebene: alles neu
			caveY = y;
		}
	}

	// ---------------- Farben ----------------

	private static int shade(int rgb, int factor) {
		int r = (rgb >> 16 & 0xFF) * factor / 255;
		int g = (rgb >> 8 & 0xFF) * factor / 255;
		int b = (rgb & 0xFF) * factor / 255;
		return 0xFF000000 | Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, b);
	}

	private static int topY(ClientLevel level, int x, int z) {
		if (cave) {
			BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, caveY + 2, z);
			boolean air = false;
			for (int i = 0; i < 28; i++) {
				BlockState s = level.getBlockState(m);
				boolean empty = s.isAir() || s.getMapColor(level, m) == MapColor.NONE;
				if (!empty && air) {
					return m.getY();
				}
				air = empty;
				m.move(0, -1, 0);
			}
			return Integer.MIN_VALUE;
		}
		return level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
	}

	private static int columnColor(ClientLevel level, int x, int z) {
		if (!level.hasChunk(x >> 4, z >> 4)) {
			return 0;
		}
		int y = topY(level, x, z);
		if (y == Integer.MIN_VALUE || y < level.getMinBuildHeight()) {
			return cave ? 0xFF16181C : 0;
		}
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, y, z);
		BlockState s = level.getBlockState(m);
		MapColor mc = s.getMapColor(level, m);
		int depth = 0;
		// durchsichtige Bloecke (Glas, Blumen ohne Farbe) ueberspringen
		while (mc == MapColor.NONE && y > level.getMinBuildHeight() && depth < 8) {
			m.move(0, -1, 0);
			y--;
			depth++;
			s = level.getBlockState(m);
			mc = s.getMapColor(level, m);
		}
		if (mc == MapColor.NONE) {
			return 0;
		}
		if (mc == MapColor.WATER) {
			// Wassertiefe: flaches Wasser hell, tiefes dunkel
			int d = 0;
			BlockPos.MutableBlockPos w = m.mutable();
			while (d < 12 && level.getBlockState(w.move(0, -1, 0)).getMapColor(level, w) == MapColor.WATER) {
				d++;
			}
			return shade(mc.col, 255 - Math.min(90, d * 8));
		}
		int north = topY(level, x, z - 1);
		int factor = north == Integer.MIN_VALUE || north == y ? 220 : y > north ? 250 : 180;
		if (cave) {
			factor = Mth.clamp(factor - Math.max(0, caveY - y) * 6, 110, 255);
		}
		return shade(mc.col, factor);
	}

	private static int color(ClientLevel level, int x, int z) {
		long key = BlockPos.asLong(x, 0, z);
		long v = COLUMNS.getOrDefault(key, Long.MIN_VALUE);
		// nach ~3 Sekunden neu berechnen (Bloecke koennen sich aendern); nur ein Teil pro Bild
		if (v == Long.MIN_VALUE || tick - (v >>> 32) > 60 && ((x ^ z ^ tick) & 7) == 0) {
			int c = columnColor(level, x, z);
			COLUMNS.put(key, tick << 32 | (c & 0xFFFFFFFFL));
			return c;
		}
		return (int) v;
	}

	// ---------------- Bild bauen ----------------

	private static void put(int x, int y, int argb) {
		if (x >= 0 && y >= 0 && x < TS && y < TS) {
			buf[y * TS + x] = argb;
		}
	}

	private static void dot(int cx, int cy, int r, int argb) {
		for (int y = -r - 1; y <= r + 1; y++) {
			for (int x = -r - 1; x <= r + 1; x++) {
				int d = x * x + y * y;
				if (d <= r * r) {
					put(cx + x, cy + y, argb);
				} else if (d <= (r + 1) * (r + 1)) {
					put(cx + x, cy + y, 0xE0101010);
				}
			}
		}
	}

	private static void diamond(int cx, int cy, int r, int argb) {
		for (int y = -r - 1; y <= r + 1; y++) {
			for (int x = -r - 1; x <= r + 1; x++) {
				int d = Math.abs(x) + Math.abs(y);
				if (d <= r) {
					put(cx + x, cy + y, argb);
				} else if (d == r + 1) {
					put(cx + x, cy + y, 0xE0101010);
				}
			}
		}
	}

	/** Gefuelltes Dreieck (Spieler-Pfeil). */
	private static void triangle(float ax, float ay, float bx, float by, float cx, float cy, int argb) {
		int minX = (int) Math.floor(Math.min(ax, Math.min(bx, cx)));
		int maxX = (int) Math.ceil(Math.max(ax, Math.max(bx, cx)));
		int minY = (int) Math.floor(Math.min(ay, Math.min(by, cy)));
		int maxY = (int) Math.ceil(Math.max(ay, Math.max(by, cy)));
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {
				float px = x + 0.5f, py = y + 0.5f;
				float d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by);
				float d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy);
				float d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay);
				boolean neg = d1 < 0 || d2 < 0 || d3 < 0;
				boolean pos = d1 > 0 || d2 > 0 || d3 > 0;
				if (!(neg && pos)) {
					put(x, y, argb);
				}
			}
		}
	}

	/** Bildschirm-Richtungen der Karte: rechts (rx, rz) und oben (fx, fz) in Welt-Koordinaten. */
	private static float[] axes(Minecraft mc) {
		float yaw = Settings.MM_ROTATE.bool() ? Gfx.camYaw(mc) : 180f;
		float r = yaw * Mth.DEG_TO_RAD;
		float fx = -Mth.sin(r), fz = Mth.cos(r);
		float rx = -Mth.cos(r), rz = -Mth.sin(r);
		return new float[]{rx, rz, fx, fz};
	}

	/** Welt-Abstand -> Bildpunkt (Mitte = Spieler). */
	private static float[] toMap(float[] ax, double dx, double dz, float bpp) {
		float sx = (float) (dx * ax[0] + dz * ax[1]) / bpp;
		float sy = (float) -(dx * ax[2] + dz * ax[3]) / bpp;
		return new float[]{TS / 2f + sx, TS / 2f + sy};
	}

	private static void build(Minecraft mc, boolean circle, float bpp) {
		ClientLevel level = mc.level;
		Vec3 me = mc.player.position();
		float[] ax = axes(mc);
		float c = TS / 2f;
		float rad2 = c * c;
		for (int py = 0; py < TS; py++) {
			for (int px = 0; px < TS; px++) {
				float sx = px + 0.5f - c, sy = py + 0.5f - c;
				if (circle && sx * sx + sy * sy > rad2) {
					buf[py * TS + px] = 0;
					continue;
				}
				double wx = me.x + (sx * ax[0] - sy * ax[2]) * bpp;
				double wz = me.z + (sx * ax[1] - sy * ax[3]) * bpp;
				int col = color(level, Mth.floor(wx), Mth.floor(wz));
				buf[py * TS + px] = col == 0 ? 0xC8101216 : col;
			}
		}
		// Waypoints (am Rand festgeklebt, wenn ausserhalb)
		if (Settings.MM_WAYPOINTS.bool() && Settings.WAYPOINTS.enabled) {
			for (Waypoints.Waypoint w : Waypoints.inDim(Waypoints.currentDim(mc))) {
				if (!w.visible) {
					continue;
				}
				float[] p = toMap(ax, w.x + 0.5 - me.x, w.z + 0.5 - me.z, bpp);
				float dx = p[0] - c, dy = p[1] - c;
				float lim = c - 5;
				float k = circle ? (float) Math.sqrt(dx * dx + dy * dy) / lim : Math.max(Math.abs(dx), Math.abs(dy)) / lim;
				if (k > 1) {
					dx /= k;
					dy /= k;
				}
				diamond(Math.round(c + dx), Math.round(c + dy), 3, 0xFF000000 | Waypoints.COLORS[Math.floorMod(w.color, Waypoints.COLORS.length)]);
			}
		}
		// Spieler und Mobs
		boolean players = Settings.MM_PLAYERS.bool();
		boolean mobs = Settings.MM_MOBS.bool();
		if (players || mobs) {
			for (Entity e : level.entitiesForRendering()) {
				if (e == mc.player || !(e instanceof LivingEntity) || e.isInvisibleTo(mc.player)) {
					continue;
				}
				boolean isPlayer = e instanceof Player;
				if (isPlayer ? !players : !mobs) {
					continue;
				}
				float[] p = toMap(ax, e.getX() - me.x, e.getZ() - me.z, bpp);
				float dx = p[0] - c, dy = p[1] - c;
				if (circle ? dx * dx + dy * dy > (c - 3) * (c - 3) : Math.abs(dx) > c - 3 || Math.abs(dy) > c - 3) {
					continue;
				}
				int col = isPlayer ? 0xFFFFFFFF : e instanceof Enemy ? 0xFFFF5A5F : 0xFF5DE37A;
				dot(Math.round(p[0]), Math.round(p[1]), isPlayer ? 2 : 1, col);
			}
		}
		// eigener Pfeil
		float yaw = Gfx.camYaw(mc) * Mth.DEG_TO_RAD;
		float[] p0 = toMap(ax, -Mth.sin(yaw), Mth.cos(yaw), 1f);
		float[] tip = {p0[0] - c, p0[1] - c};
		float len = (float) Math.sqrt(tip[0] * tip[0] + tip[1] * tip[1]);
		float ux = tip[0] / len, uy = tip[1] / len;
		float sx = -uy, sy = ux;
		float s = 5.5f;
		triangle(c + ux * s * 1.25f, c + uy * s * 1.25f, c - ux * s + sx * s * 0.9f, c - uy * s + sy * s * 0.9f,
				c - ux * s - sx * s * 0.9f, c - uy * s - sy * s * 0.9f, 0xFF101010);
		triangle(c + ux * s, c + uy * s, c - ux * s * 0.75f + sx * s * 0.65f, c - uy * s * 0.75f + sy * s * 0.65f,
				c - ux * s * 0.75f - sx * s * 0.65f, c - uy * s * 0.75f - sy * s * 0.65f, 0xFFFFFFFF);
		// Rand
		if (circle) {
			for (int py = 0; py < TS; py++) {
				for (int px = 0; px < TS; px++) {
					float dx = px + 0.5f - c, dy = py + 0.5f - c;
					float d = (float) Math.sqrt(dx * dx + dy * dy);
					if (d <= c && d > c - 2f) {
						buf[py * TS + px] = 0xE8FFFFFF;
					}
				}
			}
		} else {
			for (int i = 0; i < TS; i++) {
				buf[i] = buf[(TS - 1) * TS + i] = buf[i * TS] = buf[i * TS + TS - 1] = 0xE8FFFFFF;
				buf[TS + i] = buf[(TS - 2) * TS + i] = buf[i * TS + 1] = buf[i * TS + TS - 2] = 0xE8FFFFFF;
			}
		}
		if (tex == null) {
			tex = Gfx.texture(TS, TS);
			mc.getTextureManager().register(ID, tex);
		}
		NativeImage img = tex.getPixels();
		if (img == null) {
			return;
		}
		for (int py = 0; py < TS; py++) {
			for (int px = 0; px < TS; px++) {
				Gfx.pixel(img, px, py, buf[py * TS + px]);
			}
		}
		tex.upload();
	}

	// ---------------- Zeichnen ----------------

	public static void render(GuiGraphics g, Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			return;
		}
		int size = Settings.MM_SIZE.get();
		boolean circle = Settings.MM_SHAPE.get() == 1;
		Font font = mc.font;
		String coords = Settings.MM_COORDS.bool() ? String.format(Locale.ROOT, "%d, %d, %d",
				mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()) : null;
		String biome = Settings.MM_BIOME.bool() ? biomeName(mc) : null;
		int lines = (coords != null ? 1 : 0) + (biome != null ? 1 : 0);
		int h = size + (lines > 0 ? 3 + lines * 9 : 0);
		HudSettings hud = Settings.MM_HUD;
		HudRenderer.begin(g, hud, size, h);
		HudRenderer.background(g, hud, size, h);
		float bpp = 100f / Settings.MM_ZOOM.get() * size / TS;
		if (HudRenderer.frame - lastBuildFrame >= 2 || HudRenderer.frame < lastBuildFrame) {
			build(mc, circle, bpp);
			lastBuildFrame = HudRenderer.frame;
		}
		if (tex != null) {
			Gfx.blit(g, ID, 0, 0, size, size);
		}
		if (Settings.MM_NORTH.bool()) {
			float[] ax = axes(mc);
			String[] names = {"N", "E", "S", "W"};
			double[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
			float half = size / 2f;
			for (int i = 0; i < 4; i++) {
				float sx = (float) (dirs[i][0] * ax[0] + dirs[i][1] * ax[1]);
				float sy = (float) -(dirs[i][0] * ax[2] + dirs[i][1] * ax[3]);
				float r = half - 6;
				if (!circle) {
					float k = Math.max(Math.abs(sx), Math.abs(sy));
					sx /= k;
					sy /= k;
				}
				int x = Math.round(half + sx * r);
				int y = Math.round(half + sy * r);
				int col = i == 0 ? 0xFFFF6B6B : 0xFFFFFFFF;
				Gfx.push(g);
				Gfx.translate(g, x - font.width(names[i]) * 0.4f, y - 3);
				Gfx.scale(g, 0.8f);
				Gfx.text(g, font, names[i], 0, 0, col, true);
				Gfx.pop(g);
			}
		}
		int ty = size + 3;
		if (coords != null) {
			Gfx.text(g, font, coords, (size - font.width(coords)) / 2, ty, 0xFFFFFFFF, true);
			ty += 9;
		}
		if (biome != null) {
			Gfx.push(g);
			int bw = Math.round(font.width(biome) * 0.8f);
			Gfx.translate(g, (size - bw) / 2f, ty);
			Gfx.scale(g, 0.8f);
			Gfx.text(g, font, biome, 0, 0, 0xFFB8C0CC, true);
			Gfx.pop(g);
		}
		HudRenderer.end(g);
	}

	private static String biomeName(Minecraft mc) {
		String id = mc.level.getBiome(mc.player.blockPosition()).getRegisteredName();
		int colon = id.indexOf(':');
		String path = colon >= 0 ? id.substring(colon + 1) : id;
		StringBuilder sb = new StringBuilder();
		for (String part : path.split("_")) {
			if (!part.isEmpty()) {
				sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
			}
		}
		return sb.toString().trim();
	}
}
