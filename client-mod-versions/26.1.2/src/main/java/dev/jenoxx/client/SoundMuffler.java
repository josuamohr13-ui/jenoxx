package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Quiet Zones: Bereiche (z. B. 7x7 um eine Farm), in denen bestimmte Mobs leiser oder stumm sind.
 * Die Lautstaerke wird beim Abspielen jedes Sounds angepasst (Mixin auf AbstractSoundInstance.getVolume).
 */
public final class SoundMuffler {
	/** Name im Menue und Anfaenge der Sound-IDs (leer = alle Sounds). */
	public record Target(String name, String... prefixes) {}

	public static final Target[] TARGETS = {
			new Target("All mobs", "entity."),
			new Target("Zombie", "entity.zombie.", "entity.zombie_villager.", "entity.husk.", "entity.drowned."),
			new Target("Skeleton", "entity.skeleton.", "entity.stray.", "entity.bogged."),
			new Target("Creeper", "entity.creeper."),
			new Target("Spider", "entity.spider.", "entity.cave_spider."),
			new Target("Enderman", "entity.enderman."),
			new Target("Blaze", "entity.blaze."),
			new Target("Witch", "entity.witch."),
			new Target("Slime / Magma", "entity.slime.", "entity.magma_cube."),
			new Target("Piglin", "entity.piglin.", "entity.zombified_piglin.", "entity.piglin_brute."),
			new Target("Wither Skeleton", "entity.wither_skeleton."),
			new Target("Guardian", "entity.guardian.", "entity.elder_guardian."),
			new Target("Iron Golem", "entity.iron_golem."),
			new Target("Villager", "entity.villager.", "entity.wandering_trader."),
			new Target("Cow", "entity.cow.", "entity.mooshroom."),
			new Target("Chicken", "entity.chicken."),
			new Target("Pig", "entity.pig."),
			new Target("Sheep", "entity.sheep."),
			new Target("Bee", "entity.bee.", "block.beehive."),
			new Target("Ghast", "entity.ghast."),
			new Target("Pistons & redstone", "block.piston.", "block.dispenser.", "block.comparator.", "block.lever.",
					"block.note_block.", "block.dropper."),
			new Target("Water & lava", "block.water.", "block.lava.", "block.bubble_column.", "ambient.underwater."),
			new Target("Everything", ""),
	};

	public static final class Zone {
		public int x, y, z;
		public String dim;
		public int size = 7;
		public int target = 1;
		public int volume = 0;
		/** Eigener Name (leer = "Zone N") und ob der Bereich gerade wirkt. */
		public String name = "";
		public boolean on = true;

		String encode() {
			return x + "," + y + "," + z + "," + dim + "," + size + "," + target + "," + volume + "," + (on ? 1 : 0) + "," + name.replaceAll("[,;]", " ");
		}

		static Zone decode(String s) {
			String[] p = s.split(",");
			if (p.length < 7) {
				return null;
			}
			try {
				Zone zn = new Zone();
				zn.x = Integer.parseInt(p[0]);
				zn.y = Integer.parseInt(p[1]);
				zn.z = Integer.parseInt(p[2]);
				zn.dim = p[3];
				zn.size = Integer.parseInt(p[4]);
				zn.target = Math.max(0, Math.min(TARGETS.length - 1, Integer.parseInt(p[5])));
				zn.volume = Integer.parseInt(p[6]);
				if (p.length > 7) {
					zn.on = !"0".equals(p[7]);
				}
				if (p.length > 8) {
					zn.name = p[8].trim();
				}
				return zn;
			} catch (NumberFormatException e) {
				return null;
			}
		}

		boolean contains(double px, double py, double pz) {
			double h = size / 2.0;
			return Math.abs(px - (x + 0.5)) <= h && Math.abs(py - (y + 0.5)) <= h && Math.abs(pz - (z + 0.5)) <= h;
		}
	}

	private static String cachedText;
	private static List<Zone> cached = new ArrayList<>();

	private SoundMuffler() {}

	public static List<Zone> zones() {
		String t = Settings.SM_DATA.getText();
		if (!t.equals(cachedText)) {
			List<Zone> out = new ArrayList<>();
			for (String s : t.split(";")) {
				Zone zn = Zone.decode(s.trim());
				if (zn != null) {
					out.add(zn);
				}
			}
			cached = out;
			cachedText = t;
		}
		return cached;
	}

	public static void store(List<Zone> list) {
		StringBuilder sb = new StringBuilder();
		for (Zone zn : list) {
			if (sb.length() > 0) {
				sb.append(';');
			}
			sb.append(zn.encode());
		}
		Settings.SM_DATA.setText(sb.toString());
		cachedText = null;
		Settings.save();
	}

	static String currentDim() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level == null ? "" : String.valueOf(mc.level.dimension().identifier());
	}

	public static String status() {
		int n = zones().size();
		return n == 0 ? "No areas yet" : n + (n == 1 ? " area" : " areas");
	}

	/** Lautstaerke-Faktor fuer einen Sound an dieser Stelle (1 = unveraendert). */
	public static float factor(String soundId, double x, double y, double z) {
		if (!Settings.SOUND_MUFFLER.enabled) {
			return 1f;
		}
		List<Zone> list = zones();
		if (list.isEmpty()) {
			return 1f;
		}
		String id = soundId.startsWith("minecraft:") ? soundId.substring(10) : soundId;
		String dim = currentDim();
		float f = 1f;
		for (Zone zn : list) {
			if (!zn.on || !dim.equals(zn.dim) || !zn.contains(x, y, z) || !matches(TARGETS[zn.target], id)) {
				continue;
			}
			f = Math.min(f, zn.volume / 100f);
		}
		return f;
	}

	private static boolean matches(Target t, String id) {
		if (id.startsWith("entity.player.")) {
			return t.prefixes().length == 1 && t.prefixes()[0].isEmpty(); // dich selbst nur bei "Everything"
		}
		for (String p : t.prefixes()) {
			if (id.startsWith(p)) {
				return true;
			}
		}
		return false;
	}

	public static String describe(Zone zn) {
		return zn.size + "x" + zn.size + " " + TARGETS[zn.target].name() + " "
				+ (zn.volume == 0 ? "muted" : zn.volume + "%");
	}

	static String dimName(String dim) {
		String d = dim.startsWith("minecraft:") ? dim.substring(10) : dim;
		return switch (d) {
			case "overworld" -> "Overworld";
			case "the_nether" -> "Nether";
			case "the_end" -> "End";
			default -> d.toLowerCase(Locale.ROOT);
		};
	}

	// ---------- Zeichnen ----------

	static boolean hasBoxes() {
		return Settings.SOUND_MUFFLER.enabled && Settings.SM_SHOW.bool() && !zones().isEmpty();
	}

	static void drawFill(PoseStack pose, MultiBufferSource src) {
		String dim = currentDim();
		for (Zone zn : zones()) {
			if (zn.on && dim.equals(zn.dim)) {
				double h = zn.size / 2.0;
				LightOverlay.fill(pose, src, zn.x + 0.5 - h, zn.y + 0.5 - h, zn.z + 0.5 - h,
						zn.x + 0.5 + h, zn.y + 0.5 + h, zn.z + 0.5 + h, 0.55f, 0.45f, 1f, 0.06f);
			}
		}
	}

	static void drawLines(PoseStack pose, VertexConsumer lines) {
		String dim = currentDim();
		float[] c = {0.7f, 0.6f, 1f};
		for (Zone zn : zones()) {
			if (zn.on && dim.equals(zn.dim)) {
				double h = zn.size / 2.0;
				WorldBoxes.edges(pose, lines, zn.x + 0.5 - h, zn.y + 0.5 - h, zn.z + 0.5 - h,
						zn.x + 0.5 + h, zn.y + 0.5 + h, zn.z + 0.5 + h, c, 0.9f);
			}
		}
	}
}
