package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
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

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Mini Map: kleine Live-Karte der Umgebung (wie eine Minecraft-Karte, mit Hoehen-Schattierung und Wassertiefe).
 * Dreht sich mit (oder Norden oben), rund oder eckig, mit Spielern, Mobs, Waypoints, N/O/S/W, Koordinaten und Biom.
 * Unter der Erde (und im Nether) zeigt sie die Hoehle auf deiner Hoehe statt der Oberflaeche.
 * Die Karte wird in ein eigenes Bild (256 x 256) gemalt und als Textur gezeichnet. Jeder Block bekommt das Muster
 * seiner Oberseiten-Textur (aus dem aktiven Ressourcenpaket), eingefaerbt mit der Kartenfarbe.
 */
public final class MiniMap {
	private MiniMap() {}

	private static final int TS = 256;
	/** Groessen-Faktor gegenueber der alten 128er Karte (Pfeil, Punkte, Rand). */
	private static final float K = TS / 128f;
	private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "minimap");
	private static DynamicTexture tex;
	private static final int[] buf = new int[TS * TS];

	/** Farbe je Spalte: hohe 32 Bit = Tick der Berechnung, niedrige = ARGB. */
	private static final Long2LongOpenHashMap COLUMNS = new Long2LongOpenHashMap();
	/** Muster (Index in PATTERN_LIST) je Spalte, -1 = keins. */
	private static final Long2IntOpenHashMap COLPAT = new Long2IntOpenHashMap();
	private static final Map<Block, Integer> PATTERN_OF = new HashMap<>();
	private static final List<float[]> PATTERN_LIST = new ArrayList<>();
	private static int lastPattern = -1;
	/** Licht ueber dem obersten Block: Himmel << 4 | Fackeln usw. */
	private static int lastLight = 0xF0;

	/** Spieler-Koepfe fuer render(): x, y im Bild (0..TS) und UUID. */
	private record Head(float x, float y, UUID id) {}
	private static final List<Head> HEADS = new ArrayList<>();
	private static long tick;
	private static boolean cave;
	private static int caveY;
	private static ClientLevel lastLevel;
	private static long lastBuildFrame = -10;

	public static void tick(Minecraft mc) {
		tick++;
		if (mc.level != lastLevel || COLUMNS.size() > 250_000) {
			COLUMNS.clear();
			COLPAT.clear();
			PATTERN_OF.clear(); // neue Welt: Muster neu (Ressourcenpaket kann gewechselt haben)
			PATTERN_LIST.clear();
			MobFaces.clear();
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
			COLPAT.clear();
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
		lastPattern = -1;
		lastLight = 0xF0;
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
		lastPattern = patternIndex(s);
		BlockPos up = m.above();
		lastLight = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, up) << 4 | level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, up);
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
			COLPAT.put(key, (lastPattern + 1) & 0xFFFF | lastLight << 16);
			return c;
		}
		return (int) v;
	}

	// ---------------- Block-Muster ----------------

	private static int patternIndex(BlockState s) {
		if (!Settings.MM_DETAIL.bool()) {
			return -1;
		}
		Block b = s.getBlock();
		Integer i = PATTERN_OF.get(b);
		if (i == null) {
			float[] p = loadPattern(b);
			if (p == null) {
				i = -1;
			} else {
				i = PATTERN_LIST.size();
				PATTERN_LIST.add(p);
			}
			PATTERN_OF.put(b, i);
		}
		return i;
	}

	/** Textur der Block-Oberseite suchen (z. B. grass_block_top, oak_log_top, stone) und als 16x16-Helligkeitsmuster. */
	private static float[] loadPattern(Block b) {
		ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
		String path = id.getPath();
		List<String> names = new ArrayList<>();
		switch (path) {
			case "water" -> names.add("water_still");
			case "lava" -> names.add("lava_still");
			case "dirt_path" -> names.add("dirt_path_top");
			default -> {
				names.add(path + "_top");
				names.add(path);
				String base = path.replaceAll("_(slab|stairs|wall|fence_gate|fence|pressure_plate|button)$", "");
				if (path.endsWith("_carpet")) {
					names.add(path.replace("_carpet", "_wool"));
				}
				if (!base.equals(path)) {
					names.add(base);
					names.add(base + "s");
					names.add(base + "_planks");
				}
			}
		}
		var rm = Minecraft.getInstance().getResourceManager();
		for (String n : names) {
			ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/block/" + n + ".png");
			var res = rm.getResource(loc);
			if (res.isEmpty()) {
				continue;
			}
			try (InputStream in = res.get().open()) {
				BufferedImage img = javax.imageio.ImageIO.read(in);
				if (img != null) {
					return toPattern(img);
				}
			} catch (Exception ignored) {
				// kaputtes Bild: ohne Muster
			}
		}
		return null;
	}

	private static float[] toPattern(BufferedImage img) {
		int w = img.getWidth();
		int cell = Math.max(1, w / 16);
		float[] lum = new float[256];
		boolean[] clear = new boolean[256];
		double sum = 0;
		int n = 0;
		for (int gy = 0; gy < 16; gy++) {
			for (int gx = 0; gx < 16; gx++) {
				double l = 0;
				int a = 0, cnt = 0;
				for (int yy = 0; yy < cell; yy++) {
					for (int xx = 0; xx < cell; xx++) {
						int px = Math.min(w - 1, gx * w / 16 + xx), py = Math.min(Math.min(w, img.getHeight()) - 1, gy * w / 16 + yy);
						int argb = img.getRGB(px, py);
						l += 0.299 * (argb >> 16 & 0xFF) + 0.587 * (argb >> 8 & 0xFF) + 0.114 * (argb & 0xFF);
						a += argb >>> 24;
						cnt++;
					}
				}
				int i = gy * 16 + gx;
				lum[i] = (float) (l / cnt);
				clear[i] = a / cnt < 100;
				if (!clear[i]) {
					sum += lum[i];
					n++;
				}
			}
		}
		if (n == 0 || sum <= 0) {
			return null;
		}
		float mean = (float) (sum / n);
		float[] out = new float[256];
		for (int i = 0; i < 256; i++) {
			float f = clear[i] ? 0.72f : Mth.clamp(lum[i] / mean, 0.55f, 1.45f);
			out[i] = 1f + (f - 1f) * 0.85f;
		}
		return out;
	}

	/** Ressourcenpaket gewechselt: Muster neu laden. */
	public static void clearPatterns() {
		PATTERN_OF.clear();
		PATTERN_LIST.clear();
		COLUMNS.clear();
		COLPAT.clear();
	}

	private static int mul(int argb, float f) {
		int r = Math.min(255, (int) ((argb >> 16 & 0xFF) * f));
		int g = Math.min(255, (int) ((argb >> 8 & 0xFF) * f));
		int b = Math.min(255, (int) ((argb & 0xFF) * f));
		return argb & 0xFF000000 | r << 16 | g << 8 | b;
	}

	/**
	 * Helligkeit je Licht-Wert (Himmel << 4 | Block): bei Nacht und im Schatten dunkler, Fackeln hellen auf.
	 * Insgesamt etwas gedaempft, damit die Karte nicht grell wirkt (wie bekannte Minimap-Mods).
	 */
	private static float[] lightTable(ClientLevel level) {
		float day = 1f - Mth.clamp(level.getSkyDarken() / 11f, 0f, 1f);
		boolean sky = level.dimensionType().hasSkyLight();
		float[] t = new float[256];
		for (int i = 0; i < 256; i++) {
			float s = (i >> 4) / 15f, b = (i & 15) / 15f;
			float l = sky && !cave ? Math.max(s * (0.22f + 0.78f * day), b * 0.85f) : Math.max(0.6f, b);
			t[i] = 0.84f * (0.32f + 0.68f * l);
		}
		return t;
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
		boolean detail = Settings.MM_DETAIL.bool();
		float[] lightK = lightTable(level);
		HEADS.clear();
		for (int py = 0; py < TS; py++) {
			for (int px = 0; px < TS; px++) {
				float sx = px + 0.5f - c, sy = py + 0.5f - c;
				if (circle && sx * sx + sy * sy > rad2) {
					buf[py * TS + px] = 0;
					continue;
				}
				double wx = me.x + (sx * ax[0] - sy * ax[2]) * bpp;
				double wz = me.z + (sx * ax[1] - sy * ax[3]) * bpp;
				int bx = Mth.floor(wx), bz = Mth.floor(wz);
				int col = color(level, bx, bz);
				if (col != 0) {
					int info = COLPAT.getOrDefault(BlockPos.asLong(bx, 0, bz), 0xF00000);
					int pi = (info & 0xFFFF) - 1;
					float k = lightK[(info >> 16) & 0xFF];
					if (detail && pi >= 0 && pi < PATTERN_LIST.size()) {
						int u = Mth.clamp((int) ((wx - bx) * 16), 0, 15), v = Mth.clamp((int) ((wz - bz) * 16), 0, 15);
						k *= PATTERN_LIST.get(pi)[v * 16 + u];
					}
					col = mul(col, k);
				}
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
				float lim = c - 5 * K;
				float k = circle ? (float) Math.sqrt(dx * dx + dy * dy) / lim : Math.max(Math.abs(dx), Math.abs(dy)) / lim;
				if (k > 1) {
					dx /= k;
					dy /= k;
				}
				diamond(Math.round(c + dx), Math.round(c + dy), Math.round(3 * K), 0xFF000000 | Waypoints.COLORS[Math.floorMod(w.color, Waypoints.COLORS.length)]);
			}
		}
		// Spieler und Mobs
		int playerMode = Settings.MM_PLAYERS.get(); // 0 aus, 1 Punkte, 2 Koepfe
		boolean hostile = Settings.MM_HOSTILE.bool();
		boolean friendly = Settings.MM_FRIENDLY.bool();
		boolean shots = Settings.MM_PROJECTILES.bool();
		boolean drops = Settings.MM_ITEMS.bool();
		if (playerMode > 0 || hostile || friendly || shots || drops) {
			for (Entity e : level.entitiesForRendering()) {
				if (e == mc.player || e.isInvisibleTo(mc.player)) {
					continue;
				}
				// Enderperlen, Wind Charges, Pfeile usw. (gelb) und herumliegende Items (helles Gold)
				boolean shot = e instanceof net.minecraft.world.entity.projectile.Projectile;
				boolean drop = e instanceof net.minecraft.world.entity.item.ItemEntity;
				if (shot || drop) {
					if (shot ? !shots : !drops) {
						continue;
					}
					float[] q = toMap(ax, e.getX() - me.x, e.getZ() - me.z, bpp);
					float qx = q[0] - c, qy = q[1] - c, ed = c - 3 * K;
					if (circle ? qx * qx + qy * qy > ed * ed : Math.abs(qx) > ed || Math.abs(qy) > ed) {
						continue;
					}
					dot(Math.round(q[0]), Math.round(q[1]), Math.round((shot ? 1.5f : 1f) * K), shot ? 0xFFFFE135 : 0xFFF2C46B);
					continue;
				}
				if (!(e instanceof LivingEntity)) {
					continue;
				}
				boolean isPlayer = e instanceof Player;
				boolean enemy = e instanceof Enemy;
				if (isPlayer ? playerMode == 0 : enemy ? !hostile : !friendly) {
					continue;
				}
				float[] p = toMap(ax, e.getX() - me.x, e.getZ() - me.z, bpp);
				float dx = p[0] - c, dy = p[1] - c;
				float edge = c - 3 * K;
				if (circle ? dx * dx + dy * dy > edge * edge : Math.abs(dx) > edge || Math.abs(dy) > edge) {
					continue;
				}
				if (isPlayer && playerMode == 2) {
					HEADS.add(new Head(p[0], p[1], e.getUUID()));
					continue;
				}
				if (!isPlayer && Settings.MM_MOB_FACES.bool() && MobFaces.draw(e, Math.round(p[0]), Math.round(p[1]), Math.round(7 * K), enemy, MiniMap::put)) {
					continue;
				}
				int col = isPlayer ? 0xFFFFFFFF : enemy ? 0xFFFF5A5F : 0xFF5DE37A;
				dot(Math.round(p[0]), Math.round(p[1]), Math.round((isPlayer ? 2 : 1.5f) * K), col);
			}
		}
		// eigener Pfeil
		float yaw = Gfx.camYaw(mc) * Mth.DEG_TO_RAD;
		float[] p0 = toMap(ax, -Mth.sin(yaw), Mth.cos(yaw), 1f);
		float[] tip = {p0[0] - c, p0[1] - c};
		float len = (float) Math.sqrt(tip[0] * tip[0] + tip[1] * tip[1]);
		float ux = tip[0] / len, uy = tip[1] / len;
		float sx = -uy, sy = ux;
		float s = 5.5f * K;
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
					if (d <= c && d > c - 2f * K) {
						buf[py * TS + px] = 0xE8FFFFFF;
					}
				}
			}
		} else {
			int bw = Math.round(2 * K);
			for (int i = 0; i < TS; i++) {
				for (int k = 0; k < bw; k++) {
					buf[k * TS + i] = buf[(TS - 1 - k) * TS + i] = buf[i * TS + k] = buf[i * TS + TS - 1 - k] = 0xE8FFFFFF;
				}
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
		float bpp = 200f / Settings.MM_ZOOM.get() * size / TS; // 100 % = 2 Bloecke pro Bildpunkt (weiter raus)
		if (HudRenderer.frame - lastBuildFrame >= 2 || HudRenderer.frame < lastBuildFrame) {
			build(mc, circle, bpp);
			lastBuildFrame = HudRenderer.frame;
		}
		if (tex != null) {
			Gfx.blit(g, ID, 0, 0, size, size);
		}
		int hs = Math.max(6, size / 14);
		for (Head hd : HEADS) {
			int hx = Math.round(hd.x() * size / TS - hs / 2f), hy = Math.round(hd.y() * size / TS - hs / 2f);
			g.fill(hx - 1, hy - 1, hx + hs + 1, hy + hs + 1, 0xE0101010);
			if (!Gfx.face(g, hd.id(), hx, hy, hs)) {
				g.fill(hx, hy, hx + hs, hy + hs, 0xFFFFFFFF);
			}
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
