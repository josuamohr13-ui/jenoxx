package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Kleine Mob-Gesichter fuer die Mini Map: das Gesicht wird direkt aus der Mob-Textur des aktiven Ressourcenpakets
 * ausgeschnitten (8x8) und mit dunklem Rand in das Kartenbild gemalt. Unbekannte Mobs bleiben ein Punkt.
 */
public final class MobFaces {
	private MobFaces() {}

	/** Wo das Gesicht in der Textur liegt (in Pixeln einer Textur der Breite texW). */
	private record Face(String[] paths, int u, int v, int w, int h, int texW) {}

	public interface Pixel {
		void put(int x, int y, int argb);
	}

	private static Face f(int u, int v, int w, int h, int texW, String... paths) {
		return new Face(paths, u, v, w, h, texW);
	}

	private static final Map<String, Face> FACES = new HashMap<>();

	static {
		FACES.put("zombie", f(8, 8, 8, 8, 64, "zombie/zombie"));
		FACES.put("husk", f(8, 8, 8, 8, 64, "zombie/husk"));
		FACES.put("drowned", f(8, 8, 8, 8, 64, "zombie/drowned"));
		FACES.put("zombie_villager", f(8, 8, 8, 8, 64, "zombie_villager/zombie_villager"));
		FACES.put("skeleton", f(8, 8, 8, 8, 64, "skeleton/skeleton"));
		FACES.put("stray", f(8, 8, 8, 8, 64, "skeleton/stray"));
		FACES.put("bogged", f(8, 8, 8, 8, 64, "skeleton/bogged"));
		FACES.put("wither_skeleton", f(8, 8, 8, 8, 64, "skeleton/wither_skeleton"));
		FACES.put("creeper", f(8, 8, 8, 8, 64, "creeper/creeper"));
		FACES.put("enderman", f(8, 8, 8, 8, 64, "enderman/enderman"));
		FACES.put("spider", f(40, 12, 8, 8, 64, "spider/spider"));
		FACES.put("cave_spider", f(40, 12, 8, 8, 64, "spider/cave_spider"));
		FACES.put("witch", f(8, 8, 8, 8, 64, "witch"));
		FACES.put("villager", f(8, 8, 8, 8, 64, "villager/villager"));
		FACES.put("wandering_trader", f(8, 8, 8, 8, 64, "wandering_trader"));
		FACES.put("pillager", f(8, 8, 8, 8, 64, "illager/pillager"));
		FACES.put("vindicator", f(8, 8, 8, 8, 64, "illager/vindicator"));
		FACES.put("evoker", f(8, 8, 8, 8, 64, "illager/evoker"));
		FACES.put("iron_golem", f(8, 8, 8, 8, 128, "iron_golem/iron_golem"));
		FACES.put("slime", f(8, 8, 8, 8, 64, "slime/slime"));
		FACES.put("magma_cube", f(8, 8, 8, 8, 64, "slime/magmacube"));
		FACES.put("blaze", f(8, 8, 8, 8, 64, "blaze"));
		FACES.put("piglin", f(9, 8, 8, 8, 64, "piglin/piglin"));
		FACES.put("piglin_brute", f(9, 8, 8, 8, 64, "piglin/piglin_brute"));
		FACES.put("zombified_piglin", f(9, 8, 8, 8, 64, "piglin/zombified_piglin"));
		FACES.put("ghast", f(16, 16, 16, 16, 64, "ghast/ghast"));
		FACES.put("cow", f(6, 6, 8, 8, 64, "cow/temperate_cow", "cow/cow"));
		FACES.put("mooshroom", f(6, 6, 8, 8, 64, "cow/red_mooshroom"));
		FACES.put("pig", f(8, 8, 8, 8, 64, "pig/temperate_pig", "pig/pig"));
		FACES.put("sheep", f(8, 8, 6, 6, 64, "sheep/sheep"));
		FACES.put("chicken", f(3, 3, 4, 4, 64, "chicken/temperate_chicken", "chicken"));
		FACES.put("wolf", f(4, 4, 6, 6, 64, "wolf/wolf"));
	}

	/** Fertige 8x8-Bilder je Mob (null = kein Gesicht gefunden). */
	private static final Map<String, int[]> CACHE = new HashMap<>();

	public static void clear() {
		CACHE.clear();
	}

	private static int[] face(String id) {
		if (CACHE.containsKey(id)) {
			return CACHE.get(id);
		}
		int[] out = null;
		Face fc = FACES.get(id);
		if (fc != null) {
			var rm = Minecraft.getInstance().getResourceManager();
			for (String p : fc.paths()) {
				var res = rm.getResource(ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/" + p + ".png"));
				if (res.isEmpty()) {
					continue;
				}
				try (InputStream in = res.get().open()) {
					BufferedImage img = javax.imageio.ImageIO.read(in);
					if (img == null) {
						continue;
					}
					float k = img.getWidth() / (float) fc.texW();
					out = new int[64];
					for (int y = 0; y < 8; y++) {
						for (int x = 0; x < 8; x++) {
							int sx = Math.min(img.getWidth() - 1, (int) ((fc.u() + (x + 0.5f) * fc.w() / 8f) * k));
							int sy = Math.min(img.getHeight() - 1, (int) ((fc.v() + (y + 0.5f) * fc.h() / 8f) * k));
							int c = img.getRGB(sx, sy);
							out[y * 8 + x] = (c >>> 24) < 40 ? 0xFF3A3F47 : c | 0xFF000000;
						}
					}
					break;
				} catch (Exception ignored) {
					out = null;
				}
			}
		}
		CACHE.put(id, out);
		return out;
	}

	/**
	 * Malt das Gesicht (Kantenlaenge size) mittig auf (cx, cy). Rand rot bei feindlichen, sonst dunkel.
	 * @return false, wenn es fuer den Mob kein Gesicht gibt (dann einen Punkt zeichnen)
	 */
	public static boolean draw(Entity e, int cx, int cy, int size, boolean hostile, Pixel px) {
		int[] f = face(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath());
		if (f == null) {
			return false;
		}
		int x0 = cx - size / 2, y0 = cy - size / 2;
		int ring = hostile ? 0xFFB3262B : 0xE0101010;
		for (int y = -1; y <= size; y++) {
			for (int x = -1; x <= size; x++) {
				if (x < 0 || y < 0 || x >= size || y >= size) {
					px.put(x0 + x, y0 + y, ring);
				} else {
					px.put(x0 + x, y0 + y, f[(y * 8 / size) * 8 + x * 8 / size]);
				}
			}
		}
		return true;
	}
}
