package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sound Muffler: Bereiche (z. B. um eine Farm) oder die ganze Welt, in denen ausgewaehlte Mobs und Geraeusche leiser oder stumm sind.
 * Die Lautstaerke wird beim Abspielen jedes Sounds angepasst (Mixin auf AbstractSoundInstance.getVolume).
 */
public final class SoundMuffler {
	/** Name im Menue und Anfaenge der Sound-IDs (leer = alle Sounds). */
	public record Target(String name, String... prefixes) {}

	/** Nur noch zum Lesen alter Bereiche (Nummer im Text); neue merken sich die Sounds selbst. */
	private static final Target[] OLD = {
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

	/** Schnellwahl. */
	static final Target[] GROUPS = {
			new Target("Everything", ""),
			new Target("All mobs", "entity."),
			new Target("Redstone", "block.piston.", "block.dispenser.", "block.comparator.", "block.lever.", "block.dropper.", "block.crafter."),
			new Target("Note blocks", "block.note_block."),
			new Target("Water and lava", "block.water.", "block.lava.", "block.bubble_column.", "ambient.underwater."),
			new Target("Rain", "weather."),
			new Target("Portals", "block.portal.", "block.end_portal."),
			new Target("Beacons", "block.beacon."),
			new Target("Chests and doors", "block.chest.", "block.barrel.", "block.ender_chest.", "block.wooden_door.", "block.iron_door.", "block.wooden_trapdoor."),
			new Target("Minecarts", "entity.minecart."),
			new Target("Anvils", "block.anvil."),
			new Target("Explosions", "entity.generic.explode", "entity.tnt."),
	};

	/** Ein Mob mit Geraeuschen. */
	record Mob(String id, String name, net.minecraft.world.item.Item egg) {}

	private static List<Mob> mobs;

	/** Alle Mobs vom Spiel, auch aus anderen Mods. */
	static List<Mob> mobs() {
		if (mobs == null) {
			List<Mob> l = new ArrayList<>();
			java.util.Set<String> sounds = new java.util.HashSet<>();
			for (var k : net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.keySet()) {
				String p = k.getPath();
				int dot = p.startsWith("entity.") ? p.indexOf('.', 7) : -1;
				if (dot > 0) {
					sounds.add(p.substring(7, dot));
				}
			}
			for (var t : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE) {
				String id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t).getPath();
				if (sounds.contains(id) && !id.equals("player") && !id.contains("minecart") && !id.contains("item_frame") && !id.equals("painting") && !id.equals("leash_knot")) {
					l.add(new Mob(id, t.getDescription().getString(), ItemCounterHud.resolve(id + "_spawn_egg")));
				}
			}
			l.removeIf(m -> m.egg == null && !m.id.contains("dragon") && !m.id.contains("wither") && !m.id.contains("golem"));
			l.sort(java.util.Comparator.comparing(Mob::name));
			mobs = l;
		}
		return mobs;
	}

	// ---------- zuletzt gehoert ----------

	private static final java.util.LinkedHashMap<String, Long> HEARD = new java.util.LinkedHashMap<>();
	private static String last = "";

	private static void heard(String id) {
		if (id.equals(last)) {
			return;
		}
		last = id;
		synchronized (HEARD) {
			HEARD.remove(id);
			HEARD.put(id, System.currentTimeMillis());
			if (HEARD.size() > 60) {
				HEARD.remove(HEARD.keySet().iterator().next());
			}
		}
	}

	/** Neueste zuerst. */
	static List<String> recent() {
		synchronized (HEARD) {
			List<String> l = new ArrayList<>(HEARD.keySet());
			java.util.Collections.reverse(l);
			return l;
		}
	}

	/** "entity.zombie.ambient" wird zu "Zombie: ambient". */
	static String pretty(String id) {
		if (id.isEmpty()) {
			return "Everything";
		}
		for (Target t : GROUPS) {
			if (t.prefixes()[0].equals(id)) {
				return t.name();
			}
		}
		String[] p = (id.contains(":") ? id.substring(id.indexOf(':') + 1) : id).split("\\.");
		if (p.length == 2 && p[0].equals("entity")) {
			for (Mob m : mobs()) {
				if (m.id.equals(p[1])) {
					return m.name;
				}
			}
		}
		StringBuilder b = new StringBuilder();
		for (int i = p.length > 2 || p.length == 2 && p[0].matches("entity|block|item|ambient|weather") ? 1 : 0; i < p.length; i++) {
			b.append(b.isEmpty() ? "" : i == 2 ? ": " : " ").append(p[i].replace('_', ' '));
		}
		return b.isEmpty() ? id : Character.toUpperCase(b.charAt(0)) + b.substring(1);
	}

	public static final class Zone {
		public int x, y, z;
		public String dim;
		/** Kantenlaenge; 0 = ueberall. */
		public int size = 15;
		/** Anfaenge der Sound-IDs, "" = alles. */
		public final java.util.Set<String> sounds = new java.util.LinkedHashSet<>();
		public int volume = 0;
		/** Eigener Name (leer = "Zone N") und ob der Bereich gerade wirkt. */
		public String name = "";
		public boolean on = true;

		String encode() {
			return x + "," + y + "," + z + "," + dim + "," + size + ",0," + volume + "," + (on ? 1 : 0) + "," + name.replaceAll("[,;]", " ") + ",="
					+ String.join("+", sounds.stream().map(x -> x.isEmpty() ? "*" : x).toList());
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
				zn.volume = Integer.parseInt(p[6]);
				if (p.length > 7) {
					zn.on = !"0".equals(p[7]);
				}
				if (p.length > 8) {
					zn.name = p[8].trim();
				}
				if (p.length > 9 && p[9].startsWith("=")) {
					for (String x : p[9].substring(1).split("\\+")) {
						if (!x.isEmpty()) {
							zn.sounds.add(x.equals("*") ? "" : x);
						}
					}
				} else {
					zn.sounds.addAll(List.of(OLD[Math.max(0, Math.min(OLD.length - 1, Integer.parseInt(p[5])))].prefixes()));
				}
				return zn;
			} catch (NumberFormatException e) {
				return null;
			}
		}

		boolean contains(double px, double py, double pz) {
			if (size == 0) {
				return true;
			}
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
		String id = soundId.startsWith("minecraft:") ? soundId.substring(10) : soundId;
		heard(id);
		List<Zone> list = zones();
		if (list.isEmpty()) {
			return 1f;
		}
		String dim = currentDim();
		float f = 1f;
		for (Zone zn : list) {
			if (!zn.on || zn.size > 0 && !dim.equals(zn.dim) || !zn.contains(x, y, z) || !matches(zn.sounds, id)) {
				continue;
			}
			f = Math.min(f, zn.volume / 100f);
		}
		return f;
	}

	static boolean matches(java.util.Set<String> sounds, String id) {
		boolean me = id.startsWith("entity.player.");
		for (String p : sounds) {
			if (id.startsWith(p) && (!me || !p.equals("entity."))) { // "alle Mobs" meint keine Spieler
				return true;
			}
		}
		return false;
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
			if (zn.on && zn.size > 0 && dim.equals(zn.dim)) {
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
			if (zn.on && zn.size > 0 && dim.equals(zn.dim)) {
				double h = zn.size / 2.0;
				WorldBoxes.edges(pose, lines, zn.x + 0.5 - h, zn.y + 0.5 - h, zn.z + 0.5 - h,
						zn.x + 0.5 + h, zn.y + 0.5 + h, zn.z + 0.5 + h, c, 0.9f);
			}
		}
	}
}
