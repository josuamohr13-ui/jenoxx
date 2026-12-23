package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JenoXx Cosmetics: Fluegel, Umhaenge, Huete, Stirnbaender, Armbaender, Auren und Haustiere - alle aus kleinen
 * Wuerfeln gebaut und animiert. Dieser Teil ist fuer alle Minecraft-Versionen gleich; nur CosmeticsLayer (das
 * Einhaengen in den Spieler-Renderer) unterscheidet sich je Version.
 * Andere JenoXx-Spieler sehen deine Auswahl ueber den Freunde-Server (COS / JXCOS).
 */
public final class Cosmetics {
	public enum Slot {
		WINGS("Wings"), CAPE("Capes"), BACK("Back"), HAT("Hats"), NECK("Neck"), HEADBAND("Head"), SHOES("Shoes"), ARMBAND("Armbands"), AURA("Auras"), PET("Pets"), MINIME("Mini Me");

		public final String title;

		Slot(String title) {
			this.title = title;
		}
	}

	public record Item(String id, Slot slot, String name, String desc) {}

	public static final List<Item> ITEMS = List.of(
			// ---- Welten-Sets: Overworld, Nether, End ----
			new Item("overworld_wings", Slot.WINGS, "Overworld Wings", "Sky-blue butterfly wings in a copper frame"),
			new Item("overworld_cape", Slot.CAPE, "Overworld Cape", "A swirling sky portal with runes"),
			new Item("overworld_shield", Slot.ARMBAND, "Overworld Shield", "Copper diamond with a sky portal"),
			new Item("overworld_runes", Slot.AURA, "Overworld Runes", "Sky runes rise around you"),
			new Item("nether_wings", Slot.WINGS, "Nether Wings", "Portal wings framed in obsidian"),
			new Item("nether_cape", Slot.CAPE, "Nether Cape", "The Nether portal on your back"),
			new Item("nether_shield", Slot.ARMBAND, "Nether Shield", "Obsidian diamond with a living portal"),
			new Item("nether_runes", Slot.AURA, "Nether Runes", "Portal runes rise around you"),
			new Item("end_wings", Slot.WINGS, "End Wings", "Teal wings with ender eyes"),
			new Item("end_cape", Slot.CAPE, "End Cape", "The void of the End, full of runes"),
			new Item("end_shield", Slot.ARMBAND, "End Shield", "End frame with ender eyes"),
			new Item("end_runes", Slot.AURA, "End Runes", "Ender runes rise around you"),
			// ---- Christmas Set ----
			// ---- Space, Storm und Rubber Duck Set, Ballons, neue Haustiere ----
			new Item("aurora_wings", Slot.WINGS, "Aurora Wings", "Curtains of northern light"),
			new Item("aurora_cape", Slot.CAPE, "Aurora Cape", "Northern lights dance over snowy peaks"),
			new Item("rocket_boots", Slot.SHOES, "Rocket Boots", "The faster you are, the bigger the flames"),
			new Item("solar_system", Slot.AURA, "Solar System", "Four planets orbit you, one with rings"),
			new Item("planet_pet", Slot.PET, "Little Earth", "A smiling planet with its own moon"),
			new Item("raven_wings", Slot.WINGS, "Raven Wings", "Three layers of black feathers with a blue sheen"),
			new Item("chrome_cape", Slot.CAPE, "Liquid Chrome Cape", "Flowing metal that mirrors every fold"),
			new Item("rain_cloud", Slot.HAT, "Rain Cloud", "Your own cloud with rain and lightning"),
			new Item("storm_aura", Slot.AURA, "Thunderstorm", "Lightning strikes around you"),
			new Item("duck_hat", Slot.HAT, "Rubber Duck", "Wobbles on your head"),
			new Item("duck_ring", Slot.BACK, "Duck Swim Ring", "Never sink again"),
			new Item("duck_slippers", Slot.SHOES, "Duck Slippers", "One duck on each foot"),
			new Item("duckling", Slot.PET, "Duckling", "Waddles after you and quacks"),
			new Item("balloons", Slot.BACK, "Balloon Bunch", "Five balloons on real strings"),
			new Item("teddy", Slot.BACK, "Teddy Backpack", "Holds on tight, legs dangling"),
			new Item("music_aura", Slot.AURA, "Equalizer", "Bars dance around you to the beat"),
			new Item("propeller_cap", Slot.HAT, "Propeller Cap", "Ready for take-off"),
			new Item("star_chain", Slot.NECK, "Star Chain", "Golden chain with a swinging star"),
			new Item("corgi", Slot.PET, "Corgi", "Short legs, big smile, wagging tail"),
			new Item("balloon_pet", Slot.PET, "Balloon Dog", "Shiny, squeaky and very light"),
			new Item("drone_pet", Slot.PET, "Mini Drone", "Four rotors and a curious eye"),
			new Item("fir_wings", Slot.WINGS, "Fir Wings", "Snowy pine branches with blinking lights"),
			new Item("santa_cape", Slot.CAPE, "Santa Cape", "Red velvet, thick fur, golden snowflake"),
			new Item("santa_hat", Slot.HAT, "Santa Hat", "The tip and pom-pom really swing"),
			new Item("jingle_bell", Slot.NECK, "Jingle Bell", "Golden bell on a red bow"),
			new Item("candy_cane", Slot.ARMBAND, "Candy Cane", "In your hand, or on your arm when you hold something"),
			new Item("santa_boots", Slot.SHOES, "Santa Boots", "Black leather, fur and a gold buckle"),
			new Item("christmas_lights", Slot.AURA, "Christmas Lights", "Fairy lights, snow and flying gifts"),
			new Item("reindeer", Slot.PET, "Rudi the Reindeer", "Gallops beside you, his nose glows"),
			// ---- Mono Set: Glas, Seide und Tusche ----
			new Item("glass_wings", Slot.WINGS, "Glass Wings", "Cut glass feathers that catch the light"),
			new Item("glass_cape", Slot.CAPE, "Glass Cape", "Flowing glass with a bright edge"),
			new Item("kitsune_mask", Slot.HAT, "Kitsune Mask", "Worn on the side, like at a festival"),
			new Item("glass_medallion", Slot.NECK, "Glass Medallion", "Swings when you move"),
			new Item("glass_sneakers", Slot.SHOES, "Glass Sneakers", "White with a glowing glass sole"),
			new Item("koi", Slot.AURA, "Koi Duo", "A white and a black koi circle you"),
			new Item("paper_crane", Slot.PET, "Paper Crane", "Folded paper that really flies"),
			new Item("obsidian_wings", Slot.WINGS, "Obsidian Wings", "Black glass with silver edges"),
			new Item("silk_cape", Slot.CAPE, "Silk Cape", "Pearl silk with real folds"),
			new Item("ink_cape", Slot.CAPE, "Ink Cape", "Black ink flows through white"),
			new Item("scarf", Slot.NECK, "Long Scarf", "Two long ends that fly behind you"),
			new Item("crimson_scarf", Slot.NECK, "Crimson Scarf", "Deep red, flies in the wind"),
			new Item("kitsune_tails", Slot.BACK, "Kitsune Tails", "Five fluffy tails with black tips"),
			new Item("astro_helmet", Slot.HAT, "Astro Helmet", "Glass bubble with an antenna"),
			// ---- Sets ----
			new Item("blue_morpho", Slot.WINGS, "Blue Morpho Wings", "Shimmering butterfly blue"),
			new Item("butterfly_cape", Slot.CAPE, "Blue Butterfly Cape", "Butterflies in the night"),
			new Item("butterfly_clip", Slot.HAT, "Butterfly Antennae", "Glowing tips that bob"),
			new Item("butterfly_sneakers", Slot.SHOES, "Butterfly Sneakers", "Blue with a butterfly"),
			new Item("butterflies", Slot.AURA, "Butterfly Swarm", "Little butterflies around you"),
			new Item("morpho", Slot.PET, "Morpho", "A big blue butterfly buddy"),
			new Item("sakura_wings", Slot.WINGS, "Sakura Wings", "Blossom feathers, falling petals"),
			new Item("sakura", Slot.CAPE, "Sakura Cape", "Cherry tree under the moon"),
			new Item("flower_crown", Slot.HAT, "Flower Crown", "Pink blossoms and leaves"),
			new Item("sakura_slippers", Slot.SHOES, "Sakura Slippers", "Fluffy with a flower"),
			new Item("petals", Slot.AURA, "Petal Storm", "Petals swirl around you"),
			new Item("sakura_fox", Slot.PET, "Sakura Fox", "Fluffy tail with pink tips"),
			new Item("dark_wings", Slot.WINGS, "Dark Wings", "Black feathers, purple glow"),
			new Item("void_cape", Slot.CAPE, "Void Cape", "A swirling vortex with lightning"),
			new Item("dark_crown", Slot.HAT, "Dark Crown", "Black spikes, glowing gems"),
			new Item("dark_boots", Slot.SHOES, "Dark Boots", "Glowing purple soles"),
			new Item("shadow", Slot.AURA, "Shadow Aura", "Smoke and purple embers"),
			new Item("void_cat", Slot.PET, "Void Cat", "Black cat with glowing eyes"),
			// ---- Shop: Frost Set (4,50 EUR), Celestial Set (9,50 EUR) und Einzelteile (2 / 6 EUR) ----
			new Item("frost_crown", Slot.HAT, "Frost Crown", "Ice spikes that shimmer"),
			new Item("frost_cape", Slot.CAPE, "Frost Cape", "Northern lights over the pines"),
			new Item("frost_aura", Slot.AURA, "Snowfall", "Spinning snowflakes, cold mist"),
			new Item("frost_boots", Slot.SHOES, "Frost Boots", "Fur, ice spikes, glowing soles"),
			new Item("celestial_wings", Slot.WINGS, "Celestial Wings", "Feathers made of night sky"),
			new Item("celestial_cape", Slot.CAPE, "Celestial Cape", "Moon and glowing constellations"),
			new Item("celestial_halo", Slot.HEADBAND, "Orbit Halo", "Little planets circle your head"),
			new Item("celestial_aura", Slot.AURA, "Starfall", "Shooting stars and two moons"),
			new Item("moon_pet", Slot.PET, "Little Moon", "A sleepy crescent moon"),
			new Item("fairy_wings", Slot.WINGS, "Fairy Wings", "See-through, buzzing, shimmering"),
			new Item("comet_cape", Slot.CAPE, "Comet Cape", "A comet streaks across the sky"),
			new Item("ember_dragon", Slot.PET, "Ember Dragon", "Circles you and breathes fire"),
			new Item("slime_pet", Slot.PET, "Slime Buddy", "Bouncy and squishy"),
			new Item("bubble_aura", Slot.AURA, "Bubble Aura", "Bubbles rise and pop"),
			// ---- Einzelteile ----
			new Item("angel", Slot.WINGS, "Angel Wings", "Soft white feathers"),
			new Item("dragon", Slot.WINGS, "Dragon Wings", "Dark bones, red skin"),
			new Item("butterfly", Slot.WINGS, "Butterfly Wings", "Colours that drift"),
			new Item("phoenix", Slot.WINGS, "Phoenix Wings", "Glowing fire feathers"),
			new Item("crystal", Slot.WINGS, "Crystal Wings", "Shimmering ice shards"),
			new Item("bat", Slot.WINGS, "Bat Wings", "Small and spooky"),
			new Item("mecha", Slot.WINGS, "Mecha Wings", "Metal with glowing lines"),
			new Item("galaxy", Slot.CAPE, "Galaxy Cape", "Twinkling stars"),
			new Item("flame", Slot.CAPE, "Flame Cape", "Flickering fire"),
			new Item("rainbow", Slot.CAPE, "Rainbow Cape", "Scrolling colours"),
			new Item("ocean", Slot.CAPE, "Ocean Cape", "Sunset over the sea"),
			new Item("jenoxx", Slot.CAPE, "JenoXx Cape", "Blue with a shine"),
			new Item("sunset", Slot.CAPE, "Sunset Cape", "Orange to purple"),
			new Item("matrix", Slot.CAPE, "Matrix Cape", "Falling green code"),
			new Item("lava", Slot.CAPE, "Lava Cape", "Glowing cracks"),
			new Item("checker", Slot.CAPE, "Checker Cape", "Racing flag shimmer"),
			new Item("crown", Slot.HAT, "Crown", "Gold with glowing gems"),
			new Item("cat_ears", Slot.HAT, "Cat Ears", "They twitch"),
			new Item("bunny_ears", Slot.HAT, "Bunny Ears", "Floppy and soft"),
			new Item("top_hat", Slot.HAT, "Top Hat", "Very fancy"),
			new Item("witch_hat", Slot.HAT, "Witch Hat", "Bendy tip with a star"),
			new Item("party_hat", Slot.HAT, "Party Hat", "Stripes and a pom-pom"),
			new Item("horns", Slot.HAT, "Devil Horns", "Little red horns"),
			new Item("ninja", Slot.HEADBAND, "Ninja Headband", "Tails in the wind"),
			new Item("sport", Slot.HEADBAND, "Sport Headband", "White with a stripe"),
			new Item("rainbow_head", Slot.HEADBAND, "Rainbow Headband", "Cycling colours"),
			new Item("halo", Slot.HEADBAND, "Halo", "Floating golden ring"),
			new Item("red", Slot.ARMBAND, "Red Armband", "Classic red band"),
			new Item("gold", Slot.ARMBAND, "Gold Armband", "Gold with a gem"),
			new Item("rainbow_band", Slot.ARMBAND, "Rainbow Armband", "Cycling colours"),
			new Item("glow", Slot.ARMBAND, "Glow Armband", "Pulses in the dark"),
			new Item("spikes", Slot.ARMBAND, "Spiked Band", "Black with silver spikes"),
			new Item("hearts", Slot.AURA, "Heart Aura", "Hearts circle around you"),
			new Item("sparkles", Slot.AURA, "Sparkle Aura", "Twinkling stars"),
			new Item("snow", Slot.AURA, "Snow Aura", "Your own little snowfall"),
			new Item("fireflies", Slot.AURA, "Fireflies", "Glowing dots drift around"),
			new Item("rings", Slot.AURA, "Orbit Rings", "Two spinning rings"),
			new Item("cube", Slot.PET, "Cube Buddy", "Bouncy little cube"),
			new Item("ghost", Slot.PET, "Little Ghost", "Friendly and floaty"),
			new Item("dragonling", Slot.PET, "Dragonling", "Tiny flapping dragon"),
			new Item("bee", Slot.PET, "Robo Bee", "Buzzes around you"),
			new Item("spirit", Slot.PET, "Fire Spirit", "Orbiting embers"),
			new Item("penguin", Slot.PET, "Penguin", "Waddles in the air"),
			new Item("owl", Slot.PET, "Owl", "Blinks and looks around"),
			new Item("jellyfish", Slot.PET, "Jellyfish", "Glows and floats"),
			new Item("ufo", Slot.PET, "Mini UFO", "Spinning lights"),
			new Item("panda", Slot.PET, "Panda", "Little panda munching bamboo"),
			// ---- Update 66: detaillierte Modelle ----
			new Item("explorer_pack", Slot.BACK, "Explorer Backpack", "Leather, buckles and a sleeping bag"),
			new Item("katana", Slot.BACK, "Katana", "Lacquered sheath, wrapped grip"),
			new Item("rune_blade", Slot.BACK, "Rune Greatsword", "Netherite with glowing runes"),
			new Item("jetpack", Slot.BACK, "Jetpack", "Twin tanks, real flames"),
			new Item("guitar", Slot.BACK, "Acoustic Guitar", "Strings, frets and a strap"),
			new Item("headphones", Slot.HAT, "Headphones", "Glow ring pulses to the beat"),
			new Item("straw_hat", Slot.HAT, "Straw Hat", "Woven brim with a red band"),
			new Item("beanie", Slot.HAT, "Knit Beanie", "Ribbed with a bouncy pom-pom"),
			new Item("viking", Slot.HAT, "Viking Helmet", "Iron, rivets and curved horns"),
			new Item("parrot", Slot.PET, "Shoulder Parrot", "Sits on your shoulder and looks around"),
			new Item("axolotl", Slot.PET, "Shoulder Axolotl", "Wiggly gills, wagging tail"),
			// ---- Mini Me: kleiner Spieler mit dem Skin eines beliebigen Namens ----
			new Item("minime_shoulder", Slot.MINIME, "Mini Me Shoulder", "Sits on your shoulder"),
			new Item("minime_hand", Slot.MINIME, "Mini Me Hand", "Hangs on your hand"),
			new Item("minime_head", Slot.MINIME, "Mini Me Head", "Sits on your head"));

	/** Komplett-Sets: alle Teile mit einem Klick. color = Akzentfarbe fuer das Menue. */
	public record Set(String id, String name, String desc, int color, Map<Slot, String> pieces) {}

	public static final List<Set> SETS = List.of(
			new Set("overworld", "Overworld Set", "Wings, cape, shield and runes in blue sky and copper", 0xFF2F8AE6,
					Map.of(Slot.WINGS, "overworld_wings", Slot.CAPE, "overworld_cape", Slot.ARMBAND, "overworld_shield", Slot.AURA, "overworld_runes")),
			new Set("nether", "Nether Set", "Wings, cape, shield and runes in obsidian and portal purple", 0xFF8A3CFF,
					Map.of(Slot.WINGS, "nether_wings", Slot.CAPE, "nether_cape", Slot.ARMBAND, "nether_shield", Slot.AURA, "nether_runes")),
			new Set("end", "End Set", "Wings, cape, shield and runes in dark stone and ender teal", 0xFF2FB59E,
					Map.of(Slot.WINGS, "end_wings", Slot.CAPE, "end_cape", Slot.ARMBAND, "end_shield", Slot.AURA, "end_runes")),
			new Set("space", "Space Set", "Aurora wings and cape, helmet, rocket boots, planets and Little Earth", 0xFF6C8CFF,
					Map.of(Slot.WINGS, "aurora_wings", Slot.CAPE, "aurora_cape", Slot.HAT, "astro_helmet", Slot.SHOES, "rocket_boots",
							Slot.AURA, "solar_system", Slot.PET, "planet_pet")),
			new Set("storm", "Storm Set", "Raven wings, chrome cape, rain cloud and lightning", 0xFF7F8FB8,
					Map.of(Slot.WINGS, "raven_wings", Slot.CAPE, "chrome_cape", Slot.HAT, "rain_cloud", Slot.AURA, "storm_aura")),
			new Set("duck", "Rubber Duck Set", "Duck on your head, swim ring, slippers and a duckling", 0xFFFFD43B,
					Map.of(Slot.HAT, "duck_hat", Slot.BACK, "duck_ring", Slot.SHOES, "duck_slippers", Slot.PET, "duckling")),
			new Set("christmas", "Christmas Set", "Santa hat, cape, fir wings, candy cane, bell, boots, lights and Rudi", 0xFFE5394A,
					Map.of(Slot.WINGS, "fir_wings", Slot.CAPE, "santa_cape", Slot.HAT, "santa_hat", Slot.NECK, "jingle_bell",
							Slot.ARMBAND, "candy_cane", Slot.SHOES, "santa_boots", Slot.AURA, "christmas_lights", Slot.PET, "reindeer")),
			new Set("mono", "Mono Set", "Glass wings and cape, mask, medallion, koi and crane", 0xFFE8EDF6,
					Map.of(Slot.WINGS, "glass_wings", Slot.CAPE, "glass_cape", Slot.HAT, "kitsune_mask", Slot.NECK, "glass_medallion",
							Slot.SHOES, "glass_sneakers", Slot.AURA, "koi", Slot.PET, "paper_crane")),
			new Set("frost", "Frost Set", "Crown, cape, snowfall and boots", 0xFF8FD0FF,
					Map.of(Slot.HAT, "frost_crown", Slot.CAPE, "frost_cape", Slot.AURA, "frost_aura", Slot.SHOES, "frost_boots")),
			new Set("celestial", "Celestial Set", "Wings, cape, orbit halo, starfall and a little moon", 0xFF9FB4FF,
					Map.of(Slot.WINGS, "celestial_wings", Slot.CAPE, "celestial_cape", Slot.HEADBAND, "celestial_halo",
							Slot.AURA, "celestial_aura", Slot.PET, "moon_pet")),
			new Set("blue_butterfly", "Blue Butterfly Set", "Wings, cape, antennae, sneakers, swarm and Morpho", Ui.blue(0xFF),
					Map.of(Slot.WINGS, "blue_morpho", Slot.CAPE, "butterfly_cape", Slot.HAT, "butterfly_clip",
							Slot.SHOES, "butterfly_sneakers", Slot.AURA, "butterflies", Slot.PET, "morpho")),
			new Set("sakura", "Sakura Set", "Wings, cape, flower crown, slippers, petals and fox", 0xFFF28AB4,
					Map.of(Slot.WINGS, "sakura_wings", Slot.CAPE, "sakura", Slot.HAT, "flower_crown",
							Slot.SHOES, "sakura_slippers", Slot.AURA, "petals", Slot.PET, "sakura_fox")),
			new Set("dark", "Dark Set", "Wings, void cape, crown, boots, shadow aura and cat", 0xFF9A4DFF,
					Map.of(Slot.WINGS, "dark_wings", Slot.CAPE, "void_cape", Slot.HAT, "dark_crown",
							Slot.SHOES, "dark_boots", Slot.AURA, "shadow", Slot.PET, "void_cat")));

	/** Traegt der Spieler das ganze Set? */
	public static boolean wearing(Set set) {
		Map<Slot, String> lo = local();
		for (Map.Entry<Slot, String> e : set.pieces().entrySet()) {
			if (!e.getValue().equals(lo.get(e.getKey()))) {
				return false;
			}
		}
		return true;
	}

	/** Set anlegen (ersetzt die Teile auf diesen Plaetzen) bzw. ablegen, wenn es schon komplett getragen wird. */
	public static void toggle(Set set) {
		if (!owns(set)) {
			return;
		}
		Map<Slot, String> m = new EnumMap<>(Slot.class);
		m.putAll(local());
		boolean all = wearing(set);
		for (Map.Entry<Slot, String> e : set.pieces().entrySet()) {
			if (all) {
				m.remove(e.getKey());
			} else {
				m.put(e.getKey(), e.getValue());
			}
		}
		Settings.CO_LOADOUT.setText(encode(m));
		Settings.save();
	}

	// ---------- Eigene Outfits ----------

	/** Eigenes Outfit: selbst zusammengestellte Teile unter einem Namen (gespeichert in den Client-Einstellungen). */
	public record Outfit(String name, Map<Slot, String> pieces) {}

	/** Outfit-Plaetze: 10, mit JenoXx+ 50. */
	public static int maxOutfits() {
		return Plus.active() ? 50 : 10;
	}

	/** Bezahlte Cosmetics, die man (nicht mehr) besitzt, ablegen. */
	public static void dropUnowned() {
		Map<Slot, String> m = new EnumMap<>(Slot.class);
		m.putAll(local());
		if (m.values().removeIf(id -> !Plus.owns(id))) {
			Settings.CO_LOADOUT.setText(encode(m));
			Settings.save();
		}
	}

	public static boolean owns(Set set) {
		return set.pieces().values().stream().allMatch(Plus::owns);
	}

	/** Gespeicherte Outfits; Format "Name=Code|Name=Code" (Code wie bei der Auswahl). */
	public static List<Outfit> outfits() {
		List<Outfit> out = new ArrayList<>();
		for (String part : Settings.CO_OUTFITS.getText().split("\\|")) {
			int eq = part.indexOf('=');
			if (eq <= 0) {
				continue;
			}
			Map<Slot, String> m = decode(part.substring(eq + 1));
			if (!m.isEmpty() && out.size() < 50) {
				out.add(new Outfit(part.substring(0, eq), m));
			}
		}
		return out;
	}

	private static void storeOutfits(List<Outfit> list) {
		StringBuilder sb = new StringBuilder();
		for (Outfit o : list) {
			if (sb.length() > 0) {
				sb.append('|');
			}
			sb.append(o.name().replaceAll("[|=]", "")).append('=').append(encode(o.pieces()));
		}
		Settings.CO_OUTFITS.setText(sb.toString());
		Settings.save();
	}

	/** Aktuelle Auswahl als neues Outfit speichern. @return false, wenn nichts angezogen ist oder kein Platz mehr frei ist. */
	public static boolean saveOutfit() {
		List<Outfit> list = outfits();
		Map<Slot, String> cur = local();
		if (cur.isEmpty() || list.size() >= maxOutfits()) {
			return false;
		}
		int n = 1;
		while (true) {
			String name = "Outfit " + n;
			if (list.stream().noneMatch(o -> o.name().equals(name))) {
				list.add(new Outfit(name, new EnumMap<>(cur)));
				break;
			}
			n++;
		}
		storeOutfits(list);
		return true;
	}

	/** Outfit mit der aktuellen Auswahl ueberschreiben. */
	public static void updateOutfit(int index) {
		List<Outfit> list = outfits();
		if (index >= 0 && index < list.size() && !local().isEmpty()) {
			list.set(index, new Outfit(list.get(index).name(), new EnumMap<>(local())));
			storeOutfits(list);
		}
	}

	public static void deleteOutfit(int index) {
		List<Outfit> list = outfits();
		if (index >= 0 && index < list.size()) {
			list.remove(index);
			storeOutfits(list);
		}
	}

	public static boolean wearing(Outfit o) {
		return local().equals(o.pieces());
	}

	/** Outfit anziehen (ersetzt die ganze Auswahl) bzw. ausziehen, wenn es schon getragen wird. */
	public static void toggle(Outfit o) {
		Map<Slot, String> owned = new EnumMap<>(Slot.class);
		owned.putAll(o.pieces());
		owned.values().removeIf(id -> !Plus.owns(id));
		Settings.CO_LOADOUT.setText(wearing(o) ? "" : encode(owned));
		Settings.save();
	}

	/** Auswahl anderer JenoXx-Spieler (Name klein geschrieben -> Auswahl), vom Freunde-Server. */
	private static final Map<String, Map<Slot, String>> REMOTE = new ConcurrentHashMap<>();
	private static String localCode;
	private static Map<Slot, String> localCache = new EnumMap<>(Slot.class);

	private Cosmetics() {}

	public static Item item(String id) {
		for (Item it : ITEMS) {
			if (it.id().equals(id)) {
				return it;
			}
		}
		return null;
	}

	public static List<Item> items(Slot slot) {
		List<Item> out = new ArrayList<>();
		for (Item it : ITEMS) {
			if (it.slot() == slot) {
				out.add(it);
			}
		}
		return out;
	}

	// ---------- Auswahl ----------

	public static Map<Slot, String> local() {
		String code = Settings.CO_LOADOUT.getText();
		if (!code.equals(localCode)) {
			localCode = code;
			localCache = decode(code);
		}
		return localCache;
	}

	public static boolean equipped(Item it) {
		return it.id().equals(local().get(it.slot()));
	}

	/** An- bzw. ablegen (pro Platz eines). */
	public static void toggle(Item it) {
		if (!Plus.owns(it.id())) {
			return;
		}
		Map<Slot, String> m = new EnumMap<>(Slot.class);
		m.putAll(local());
		if (it.id().equals(m.get(it.slot()))) {
			m.remove(it.slot());
		} else {
			m.put(it.slot(), it.id());
		}
		Settings.CO_LOADOUT.setText(encode(m));
		Settings.save();
	}

	public static String localCode() {
		String code = encode(local());
		String mini = local().get(Slot.MINIME);
		if (mini != null) {
			code = code.replace("minime:" + mini, "minime:" + mini + "@" + MiniMe.localName());
		}
		String pet = local().get(Slot.PET);
		if (pet != null && Settings.CO_PET_MODE.get() > 0) {
			code = code.replace("pet:" + pet, "pet:" + pet + "@" + "fws".charAt(petMode(pet)));
		}
		return code;
	}

	public static String encode(Map<Slot, String> m) {
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<Slot, String> e : m.entrySet()) {
			if (item(e.getValue()) == null) {
				continue;
			}
			if (sb.length() > 0) {
				sb.append(',');
			}
			sb.append(e.getKey().name().toLowerCase(Locale.ROOT)).append(':').append(e.getValue());
		}
		return sb.toString();
	}

	public static Map<Slot, String> decode(String code) {
		Map<Slot, String> m = new EnumMap<>(Slot.class);
		if (code == null) {
			return m;
		}
		for (String part : code.split(",")) {
			int c = part.indexOf(':');
			if (c <= 0) {
				continue;
			}
			try {
				Slot s = Slot.valueOf(part.substring(0, c).trim().toUpperCase(Locale.ROOT));
				String val = part.substring(c + 1).trim();
				int at = val.indexOf('@');
				Item it = item(at > 0 ? val.substring(0, at) : val);
				if (it != null && it.slot() == s) {
					// Mini Me: "id@Spielername" (welcher Skin)
					String who = at > 0 && s == Slot.MINIME ? MiniMe.cleanName(val.substring(at + 1))
							: at > 0 && s == Slot.PET && val.substring(at + 1).matches("[fws]") ? val.substring(at + 1) : ""; // Haustier: Position
					m.put(s, who.isEmpty() ? it.id() : it.id() + "@" + who);
				}
			} catch (IllegalArgumentException ignored) {
				// unbekannter Platz (neuere Version)
			}
		}
		return m;
	}

	/** Antwort des Freunde-Servers: "name=code;name2=code2" fuer die Spieler in der Naehe. */
	public static void setRemote(String data) {
		REMOTE.clear();
		for (String entry : data.split(";")) {
			int e = entry.indexOf('=');
			if (e > 0) {
				REMOTE.put(entry.substring(0, e).toLowerCase(Locale.ROOT), decode(entry.substring(e + 1)));
			}
		}
	}

	/** Was die Maus im Cosmetics-Menue gerade zeigt: der eigene Spieler probiert es an (nur fuer einen selbst sichtbar). */
	static Item tryOn;
	/** Haustier: 0 fliegt, 1 laeuft, 2 sitzt auf der Schulter. */
	static final int PET_FLY = 0, PET_WALK = 1, PET_SHOULDER = 2;

	/** Wo sitzt das eigene Haustier? Ohne Wahl: Papagei und Axolotl auf der Schulter, alle anderen fliegen. */
	static int petMode(String id) {
		int m = Settings.CO_PET_MODE.get();
		return m > 0 ? m - 1 : defaultPetMode(id);
	}

	static int defaultPetMode(String id) {
		return "parrot".equals(id) || "axolotl".equals(id) ? PET_SHOULDER : PET_FLY;
	}

	/** Auswahl fuer ein Spieler-Entity (eigener Spieler: lokale Auswahl, andere: vom Server). */
	public static Map<Slot, String> loadoutFor(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && entityId == mc.player.getId()) {
			if (tryOn != null && mc.gui.screen() instanceof CosmeticsScreen) {
				Map<Slot, String> m = new EnumMap<>(Slot.class);
				m.putAll(local());
				m.put(tryOn.slot(), tryOn.id());
				return m;
			}
			return Settings.CO_MINE.bool() || mc.gui.screen() instanceof CosmeticsScreen ? local() : Map.of();
		}
		if (!Settings.CO_OTHERS.bool() || mc.level == null) {
			return Map.of();
		}
		Entity e = mc.level.getEntity(entityId);
		if (!(e instanceof Player)) {
			return Map.of();
		}
		int range = Settings.CO_RANGE.get();
		if (range < 128 && mc.player != null && e.distanceToSqr(mc.player) > (double) range * range) {
			return Map.of();
		}
		Map<Slot, String> m = REMOTE.get(e.getName().getString().toLowerCase(Locale.ROOT));
		return m != null ? m : Map.of();
	}

	/** Traegt der Spieler einen JenoXx-Umhang? Dann entfaellt der normale Minecraft-Umhang (CapeLayer-Mixin). */
	public static boolean hidesVanillaCape(int entityId) {
		return Settings.CO_CAPE_FIRST.get() == 0 && loadoutFor(entityId).containsKey(Slot.CAPE);
	}

	/** Hat der Spieler schon einen Umhang von woanders (Minecraft, NoRisk, OptiFine) und der soll bleiben? */
	static boolean keepsOtherCape(int entityId) {
		return Settings.CO_CAPE_FIRST.get() == 1 && SkinSync.hasCape(entityId);
	}

	/** Das eigene Community-Cape (Launcher) steht fest: ist es neu gewaehlt, gilt ab jetzt dieses statt des Cosmetic-Umhangs. */
	static void communityCape(String id) {
		String last = Settings.CO_COMMUNITY_LAST.getText();
		if (id.equals(last)) {
			return;
		}
		Settings.CO_COMMUNITY_LAST.setText(id);
		if (!id.isEmpty() && !last.equals("?") && local().containsKey(Slot.CAPE)) {
			Map<Slot, String> m = new EnumMap<>(Slot.class);
			m.putAll(local());
			m.remove(Slot.CAPE);
			Settings.CO_LOADOUT.setText(encode(m));
		}
		Settings.save();
	}

	// ---------- Zeichnen ----------

	/** Zeichnet Wuerfel mit der aktuellen Matrix (sofort oder spaeter - je nach Minecraft-Version). */
	public interface Geometry {
		void draw(PoseStack.Pose pose, VertexConsumer vc);
	}

	/** Nimmt Geometrie mit der aktuellen Matrix entgegen (CosmeticsLayer je Version). */
	public interface Sink {
		void submit(PoseStack pose, Geometry g);
	}

	public static final int FULL_BRIGHT = 0xF000F0;

	/** Ein Wuerfel in Modell-Pixeln (1/16 Block, y nach unten). */
	record Cube(float x0, float y0, float z0, float x1, float y1, float z1, int argb, int light, int sides) {
		Cube(float x0, float y0, float z0, float x1, float y1, float z1, int argb, int light) {
			this(x0, y0, z0, x1, y1, z1, argb, light, 0x3F);
		}
	}

	/** Nur die Seite nach hinten (+z, vom Koerper weg) - fuer die Pixel eines Umhangs. */
	static final int SIDE_SOUTH = 1 << BoxMesh.SOUTH;

	/** Wuerfel-Liste, die mit einer Matrix zusammen gezeichnet wird. */
	static final class Mesh {
		final List<Cube> cubes = new ArrayList<>();
		final int light;

		Mesh(int light) {
			this.light = light;
		}

		Mesh add(float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
			cubes.add(new Cube(x0, y0, z0, x1, y1, z1, argb, light));
			return this;
		}

		Mesh glow(float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
			cubes.add(new Cube(x0, y0, z0, x1, y1, z1, argb, FULL_BRIGHT));
			return this;
		}

		/** Flaches Pixel (nur eine Seite) - z. B. das Bild auf einem Umhang. */
		Mesh pixel(float x0, float y0, float x1, float y1, float z, int argb, boolean glow, int sides) {
			cubes.add(new Cube(x0, y0, z, x1, y1, z, argb, glow ? FULL_BRIGHT : light, sides));
			return this;
		}

		/** Quader mit gewaehlten Seiten (Bit je BoxMesh-Seite), z. B. fuer Pixel-Art. */
		Mesh box(float x0, float y0, float z0, float x1, float y1, float z1, int argb, boolean glow, int sides) {
			cubes.add(new Cube(x0, y0, z0, x1, y1, z1, argb, glow ? FULL_BRIGHT : light, sides));
			return this;
		}

		/** Wuerfel mit Mittelpunkt und halber Kantenlaenge. */
		Mesh dot(float x, float y, float z, float r, int argb, boolean glow) {
			cubes.add(new Cube(x - r, y - r, z - r, x + r, y + r, z + r, argb, glow ? FULL_BRIGHT : light));
			return this;
		}

		void submit(Sink sink, PoseStack pose) {
			if (cubes.isEmpty()) {
				return;
			}
			List<Cube> list = cubes;
			boolean mirror = mirrored(pose);
			float[] up = glowUp();
			sink.submit(pose, (p, vc) -> {
				BoxMesh.mirror = mirror;
				float[] shine = local(p, up);
				for (Cube c : list) {
					BoxMesh.normal = c.light() == FULL_BRIGHT ? shine : null;
					float[][] corners = BoxMesh.corners(c.x0(), c.y0(), c.z0(), c.x1(), c.y1(), c.z1());
					// Verlauf: oben etwas heller, unten dunkler (wirkt wie gemalt statt einfarbig); Leuchtteile bleiben gleich
					boolean grad = c.light() != FULL_BRIGHT && c.y1() - c.y0() >= 0.9f;
					for (int side = 0; side < 6; side++) {
						if ((c.sides() & (1 << side)) != 0) {
							if (grad) {
								BoxMesh.flatFaceShaded(vc, p, corners, side, 0.5f, 0.5f, c.argb(), c.light(), OverlayTexture.NO_OVERLAY,
										c.y0(), c.y1(), 1.1f, 0.8f);
							} else {
								BoxMesh.flatFace(vc, p, corners, side, 0.5f, 0.5f, c.argb(), c.light(), OverlayTexture.NO_OVERLAY);
							}
						}
					}
				}
				BoxMesh.mirror = false;
				BoxMesh.normal = null;
			});
		}
	}

	/** Umhang-Physik von Minecraft (wie beim normalen Umhang): Neigung beim Laufen, Flattern, Seitenneigung. */
	public record CapeMotion(float lean, float flap, float lean2) {
		public static final CapeMotion NONE = new CapeMotion(0, 0, 0);
	}

	/** War die Matrix der Figur selbst schon gespiegelt (Menue-Vorschau)? */
	private static boolean baseMirror;

	/** "Oben" der Figur im Raum: Leuchtendes bekommt diese Normale, sonst faerbt Minecraft die Seiten dunkel. null = Menue. */
	private static float[] upward;

	static float[] glowUp() {
		return PreviewExport.exporting ? null : upward;
	}

	/** Diese Richtung in die Koordinaten der Matrix umgerechnet (nur gedreht und gespiegelt, also reicht die Transponierte). */
	static float[] local(PoseStack.Pose p, float[] up) {
		if (up == null) {
			return null;
		}
		org.joml.Vector3f v = new org.joml.Matrix3f(p.normal()).transpose().transform(new org.joml.Vector3f(up[0], up[1], up[2]));
		float l = v.length();
		return l < 1e-5f ? null : new float[]{v.x / l, v.y / l, v.z / l};
	}

	/** Ist diese Matrix gegenueber der Figur gespiegelt (linker Fluegel, linker Schuh)? */
	static boolean mirrored(PoseStack pose) {
		return pose.last().pose().determinant3x3() < 0 != baseMirror;
	}

	/** Spieler, der gerade gezeichnet wird (nur waehrend render, immer im Render-Thread). */
	static Motion motion;
	private static ModelPart partRoot, partHead, partBody, partLegR, partLegL;

	/**
	 * Einstieg aus CosmeticsLayer: Koerperteile in Modell-Lage (root darf null sein, bei 1.21/1.21.1 gibt es keinen).
	 * @param age   Alter in Ticks (fuer Animationen)
	 * @param walk  Laufgeschwindigkeit 0..1
	 */
	public static void render(int entityId, PoseStack pose, Sink sink, ModelPart root, ModelPart head, ModelPart body,
							  ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg,
							  float age, float walk, CapeMotion cape, int light) {
		baseMirror = pose.last().pose().determinant3x3() < 0;
		org.joml.Vector3f up = pose.last().normal().transform(new org.joml.Vector3f(0, -1, 0));
		upward = new float[]{up.x, up.y, up.z};
		EmoteFx.render(entityId, pose, sink, root, head, body, rightArm, leftArm, light);
		Map<Slot, String> lo = loadoutFor(entityId);
		if (lo.isEmpty()) {
			return;
		}
		Hooks.cosmetics = true;
		motion = Motion.of(entityId, light);
		partRoot = root;
		partHead = head;
		partBody = body;
		partLegR = rightLeg;
		partLegL = leftLeg;
		float t = age + entityId * 7.3f; // jeder Spieler etwas versetzt
		boolean elytra = Settings.CO_ELYTRA.bool() && wearsElytra(entityId);
		boolean hasBack = lo.containsKey(Slot.BACK) && !elytra;
		boolean otherCape = lo.containsKey(Slot.CAPE) && keepsOtherCape(entityId);
		boolean hasCape = lo.containsKey(Slot.CAPE) && !elytra && !hasBack && !otherCape;
		for (Map.Entry<Slot, String> e : lo.entrySet()) {
			if (otherCape && e.getKey() == Slot.CAPE) {
				continue; // fremder Umhang bleibt sichtbar, der JenoXx-Umhang wuerde sich damit ueberschneiden
			}
			if (elytra && (e.getKey() == Slot.WINGS || e.getKey() == Slot.CAPE || e.getKey() == Slot.BACK)) {
				continue;
			}
			if (hasBack && e.getKey() == Slot.CAPE) {
				continue; // der Umhang wuerde durch Rucksack/Schwert gehen
			}
			if (e.getKey() == Slot.SHOES) {
				// Schuhe: an jedem Bein einer (linker Schuh gespiegelt)
				for (int s = 0; s < 2; s++) {
					ModelPart leg = s == 0 ? rightLeg : leftLeg;
					if (leg == null || !leg.visible) {
						continue;
					}
					pose.pushPose();
					if (root != null) {
						root.translateAndRotate(pose);
					}
					leg.translateAndRotate(pose);
					pose.scale(1.12f, 1f, 1.12f); // ueber der Hosen-Ebene des Skins (sonst flackert es)
					shoe(e.getValue(), pose, sink, t, light, s == 0 ? 1 : -1);
					pose.popPose();
				}
				continue;
			}
			ModelPart part = switch (e.getKey()) {
				case HEADBAND, HAT -> head;
				case ARMBAND -> CosmeticsRealm.isShield(e.getValue()) ? leftArm : rightArm;
				case MINIME -> MiniMe.part(e.getValue(), head, rightArm, body);
				default -> body;
			};
			if (part == null || !part.visible) {
				continue;
			}
			pose.pushPose();
			if (root != null) {
				root.translateAndRotate(pose);
			}
			String id = e.getValue();
			if (e.getKey() == Slot.PET) {
				int at = id.indexOf('@');
				Minecraft mc = Minecraft.getInstance();
				boolean me = PreviewExport.exporting || mc.player != null && entityId == mc.player.getId();
				int mode = at > 0 ? "fws".indexOf(id.charAt(at + 1)) : me && !PreviewExport.exporting ? petMode(id) : defaultPetMode(id);
				id = at > 0 ? id.substring(0, at) : id;
				if (mode != PET_SHOULDER && Math.abs(pose.last().pose().determinant3x3()) < 8) {
					pose.popPose(); // in der Welt bewegt es sich selbst (PetWorld); hier nur noch in den Menues
					continue;
				}
				if (mode != PET_WALK) {
					part.translateAndRotate(pose); // am Koerper; wer laeuft, bleibt auf dem Boden
				}
				pet(id, mode, pose, sink, t, walk, light);
				pose.popPose();
				continue;
			}
			part.translateAndRotate(pose);
			switch (e.getKey()) {
				case WINGS -> wings(entityId, id, pose, sink, t, walk, hasCape, light);
				case CAPE -> cape(id, pose, sink, t, light);
				case NECK -> {
					if (!CosmeticsXmas.neck(id, motion, pose, sink, t, light) && !CosmeticsNova.neck(id, motion, pose, sink, t, light)) {
						CosmeticsGlass.neck(id, motion, root, body, pose, sink, t, light);
					}
				}
				case BACK -> {
					if (id.equals("kitsune_tails")) {
						CosmeticsGlass.tails(motion, root, body, pose, sink, t, light);
					} else if (!CosmeticsNova.back(id, motion, root, body, pose, sink, t, light)) {
						CosmeticsPlus.back(id, pose, sink, t, walk, light);
					}
				}
				case HAT -> {
					// ueber der Hut-Ebene des Skins (die steht 0,5 px ueber dem Kopf)
					pose.translate(0, -0.5f * PX, 0);
					pose.scale(1.08f, 1f, 1.08f);
					hat(id, pose, sink, t, light);
				}
				case HEADBAND -> headband(id, pose, sink, t, light);
				case ARMBAND -> {
					if (CosmeticsRealm.isShield(id)) {
						CosmeticsRealm.shield(CosmeticsRealm.realm(id), pose, sink, t, light);
					} else if (!CosmeticsXmas.armband(id, entityId, pose, sink, light)) {
						armband(id, pose, sink, t, light);
					}
				}
				case AURA -> aura(id, pose, sink, t);
				case MINIME -> MiniMe.render(entityId, id, pose, sink, t, walk, light);
				default -> { }
			}
			pose.popPose();
		}
	}

	private static final float PX = 1f / 16f;

	/** Elytra an? Dann Fluegel und Umhang weglassen (sie wuerden sich ueberlagern). */
	private static boolean wearsElytra(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
		return e instanceof net.minecraft.world.entity.LivingEntity le
				&& le.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.ELYTRA);
	}

	/** Erste Person: Armband am rechten Arm (vom Hand-Renderer aufgerufen, Pose des Arms ist schon gesetzt). */
	public static void firstPersonArm(PoseStack pose, Sink sink, ModelPart arm, int light) {
		String id = local().get(Slot.ARMBAND);
		if (id == null || arm == null || CosmeticsRealm.isShield(id) || !Settings.CO_MINE.bool() || !Settings.CO_ARM_FP.bool()) {
			return;
		}
		pose.pushPose();
		arm.translateAndRotate(pose);
		// Zeit klein halten: als float waere currentTimeMillis()/50 so gross, dass sich die Animation kaum bewegt
		if (!CosmeticsXmas.armband(id, -1, pose, sink, light)) {
			armband(id, pose, sink, (System.currentTimeMillis() % 86_400_000L) / 50f, light);
		}
		pose.popPose();
	}

	// ---- Farben / Hilfen ----

	static int hsv(float h, float s, float v, int alpha) {
		h = (h - (float) Math.floor(h)) * 6f;
		int i = (int) h;
		float f = h - i;
		float p = v * (1 - s), q = v * (1 - s * f), u = v * (1 - s * (1 - f));
		float r, g, b;
		switch (i % 6) {
			case 0 -> { r = v; g = u; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = u; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = u; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		return (alpha << 24) | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
	}

	static int mix(int a, int b, float f) {
		f = Math.max(0f, Math.min(1f, f));
		int r = 0;
		for (int sh = 0; sh <= 24; sh += 8) {
			int ca = (a >>> sh) & 0xFF;
			int cb = (b >>> sh) & 0xFF;
			r |= (Math.round(ca + (cb - ca) * f) & 0xFF) << sh;
		}
		return r;
	}

	static int alpha(int argb, float a) {
		return (Math.round(Math.max(0, Math.min(1, a)) * ((argb >>> 24) & 0xFF)) << 24) | (argb & 0xFFFFFF);
	}

	private static float wave(float t, float speed) {
		return (float) Math.sin(t * speed);
	}

	/** Weiche 0..1-Kurve. */
	private static float smooth(float x) {
		x = Math.max(0, Math.min(1, x));
		return x * x * (3 - 2 * x);
	}

	/** Pseudo-Zufall 0..1 je Zahl (fuer feste Positionen). */
	static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	private static float sq(float v) {
		return v * v;
	}

	/** Weiches Rauschen 0..1 (fuer Feuer, Rauch, Nebel). */
	static float noise(float x, float y) {
		int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
		float fx = smooth(x - x0), fy = smooth(y - y0);
		float a = rnd2(x0, y0), b = rnd2(x0 + 1, y0), c = rnd2(x0, y0 + 1), d = rnd2(x0 + 1, y0 + 1);
		return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
	}

	/** Mehrere Rausch-Lagen uebereinander (natuerlichere Strukturen). */
	static float fbm(float x, float y) {
		return noise(x, y) * 0.55f + noise(x * 2.1f, y * 2.1f) * 0.3f + noise(x * 4.3f, y * 4.3f) * 0.15f;
	}

	private static float rnd2(int x, int y) {
		return rnd(x * 73856093 ^ y * 19349663);
	}

	// ---- Fluegel ----

	private static final int SIDES_FB = (1 << BoxMesh.NORTH) | (1 << BoxMesh.SOUTH);

	/**
	 * Fluegel aus feinen Pixeln (Form aus WingShapes). Jede Art bewegt sich anders: Federn schlagen und die Spitzen
	 * schwingen nach, Haut schlaegt langsam und kraeftig, Schmetterlinge flattern schnell, Kristall/Metall schweben.
	 */
	private static void wings(int entityId, String id, PoseStack pose, Sink sink, float t, float walk, boolean hasCape, int light) {
		if (id.equals("glass_wings") || id.equals("obsidian_wings")) {
			CosmeticsGlass.wings(id, motion, WingPhysics.update(entityId, t, false, false, false, false), pose, sink, t, hasCape, light);
			return;
		}
		if (id.equals("fir_wings")) {
			CosmeticsXmas.wings(id, motion, WingPhysics.update(entityId, t, false, false, false, false), pose, sink, t, hasCape, light);
			return;
		}
		if (CosmeticsNova.wings(id, motion, WingPhysics.update(entityId, t, false, false, false, false), pose, sink, t, hasCape, light)) {
			return;
		}
		WingShapes.Sprite sp = WingShapes.get(id);
		if (sp == null) {
			return;
		}
		boolean butterfly = id.equals("butterfly") || id.equals("blue_morpho") || CosmeticsRealm.realm(id) >= 0;
		boolean membrane = id.equals("dragon") || id.equals("bat");
		boolean hover = id.equals("crystal") || id.equals("mecha");
		boolean fairy = id.equals("fairy_wings");
		WingPhysics.State st = WingPhysics.update(entityId, t, butterfly, membrane, hover, fairy);
		float ph = st.phase;
		float amp = st.amp;
		// schneller Schlag, langsames Ausholen; die Spitzen haengen der Bewegung hinterher
		float flap = (float) Math.sin(ph + 0.4f * Math.sin(ph));
		float lag = (float) Math.cos(ph - 0.5f);
		float open, lift, bend;
		if (fairy) {
			// schnelles Summen, Fluegel bleiben halb offen und zittern
			open = 28 + st.sweep * 0.5f + 12 * amp * flap;
			lift = 6 + 3 * amp * flap + st.lift * 0.5f;
			bend = 0.5f * amp * lag;
		} else if (butterfly) {
			// 0 Grad = ganz offen (flach zur Seite), ~88 Grad = zu, die Fluegel beruehren sich hinter dem Ruecken
			float center = 40 + st.sweep * 0.5f;
			open = center + 40 * amp * flap;
			open = Math.max(2, Math.min(88, open));
			lift = 4 * amp * flap + st.lift * 0.6f;
			bend = 1.6f * amp * lag;
		} else if (membrane) {
			open = 24 + st.sweep + 20 * amp * flap;
			lift = 4 + 9 * amp * flap + st.lift;
			bend = 1.6f - 2.4f * amp * lag;
		} else if (hover) {
			open = 30 + st.sweep * 0.5f + 5 * flap;
			lift = 4 + 2 * flap + st.lift * 0.5f;
			bend = 0;
		} else {
			// Federfluegel: in Ruhe an den Koerper gelegt, beim Laufen halb, in der Luft weit offen; die Spitzen
			// schwingen dem Schlag hinterher, beim Gleiten liegen sie fast still
			float folded = 64 - 44 * st.spread;
			open = folded + st.sweep + 17 * amp * flap;
			lift = 2 + 8 * st.spread + 7 * amp * flap + st.lift;
			bend = 1.4f - 2.6f * amp * lag - st.glide * 0.8f;
		}
		float scale = switch (id) {
			case "bat" -> 0.72f;
			case "blue_morpho" -> 1.12f;
			case "overworld_wings", "nether_wings", "end_wings" -> 0.94f;
			case "celestial_wings" -> 0.84f;
			case "fairy_wings" -> 0.9f;
			case "butterfly" -> 0.98f;
			case "crystal", "mecha" -> 0.8f;
			default -> 0.78f;
		};
		float drop = switch (id) {
			case "blue_morpho" -> 2.2f;
			case "overworld_wings", "nether_wings", "end_wings" -> 3.4f;
			case "butterfly" -> 1.6f;
			case "angel", "sakura_wings", "dark_wings", "phoenix", "celestial_wings" -> 4.5f;
			case "fairy_wings" -> 1.2f;
			case "dragon", "bat" -> 3f;
			default -> 1.5f;
		};
		Mesh mesh = wingMesh(sp, t, bend, light);
		// direkt auf dem Ruecken (knapp ueber der Jacken-Ebene des Skins); mit Umhang hinter dem Umhang
		float z = butterfly && hasCape ? 3.3f : 2.3f;
		for (int s = -1; s <= 1; s += 2) {
			float o = open - s * st.turn; // beim Drehen bleibt der aeussere Fluegel zurueck
			float hinge;
			if (butterfly) {
				// offen: etwas nach aussen, damit man den Umhang dazwischen sieht; zu: in der Mitte, damit sie sich treffen
				float spread = 1 - Math.max(0, Math.min(1, o / 88f));
				hinge = 0.3f + spread * (hasCape ? 4.2f : 1.1f);
				o = Math.max(2, Math.min(89, o));
			} else {
				hinge = hasCape ? 4.6f : 1.2f;
				o += hasCape ? 6 : 0;
			}
			pose.pushPose();
			pose.translate(s * hinge * PX, 2.0f * PX, z * PX);
			// negative Drehung um Y fuer die rechte Seite (s=+1 zeigt nach +x) dreht die Spitze nach HINTEN
			pose.mulPose(Axis.YP.rotationDegrees(-s * o));
			pose.mulPose(Axis.ZP.rotationDegrees(-s * lift));
			pose.mulPose(Axis.XP.rotationDegrees(butterfly ? 8 + st.sweep * 0.3f : 3)); // leicht nach hinten gekippt
			pose.scale(s * scale, scale, scale);
			pose.translate(0, drop * PX, 0);
			mesh.submit(sink, pose);
			wingFx(id, pose, sink, t);
			pose.popPose();
		}
	}

	/**
	 * Baut das Pixelbild als flache Wuerfel: gleiche Pixel einer Zeile werden zusammengefasst, Seitenflaechen nur am
	 * Rand. bend biegt die aeusseren Teile nach hinten (quadratisch nach aussen, in 1/4-Pixel-Stufen).
	 */
	private static Mesh wingMesh(WingShapes.Sprite sp, float t, float bend, int light) {
		Mesh m = new Mesh(light);
		float c = sp.cell, thick = 0.45f;
		int w = sp.w;
		for (int j = 0; j < sp.h; j++) {
			float v = sp.v0 + j * c;
			int start = 0, runCol = 0;
			boolean runGlow = false;
			float runZ = 0;
			for (int i = 0; i <= w; i++) {
				int col = 0;
				boolean glow = false;
				float z = 0;
				if (i < w) {
					int idx = j * w + i;
					int base = sp.argb[idx];
					if ((base >>> 24) != 0) {
						float u = sp.u0 + i * c;
						int kind = sp.kind(idx);
						WingShapes.glow = sp.glow(idx);
						col = kind == WingShapes.K_STATIC ? base : WingShapes.animate(kind, base, u, v, t);
						glow = WingShapes.glow;
						if ((col >>> 24) <= 8) {
							col = 0;
						}
						float b = Math.max(0, u) / sp.maxU;
						z = Math.round((sp.layer(idx) * 0.3f + bend * b * b) * 4) / 4f;
					}
				}
				if (i == w || col != runCol || glow != runGlow || z != runZ) {
					if (runCol != 0 && i > start) {
						int sides = SIDES_FB;
						if (!sp.filled(start - 1, j)) {
							sides |= 1 << BoxMesh.WEST;
						}
						if (!sp.filled(i, j)) {
							sides |= 1 << BoxMesh.EAST;
						}
						for (int q = start; q < i; q++) {
							if (!sp.filled(q, j - 1)) {
								sides |= 1 << BoxMesh.DOWN;
							}
							if (!sp.filled(q, j + 1)) {
								sides |= 1 << BoxMesh.UP;
							}
						}
						m.cubes.add(new Cube(sp.u0 + start * c, v, runZ, sp.u0 + i * c, v + c, runZ + thick, runCol,
								runGlow ? FULL_BRIGHT : light, sides));
					}
					start = i;
					runCol = col;
					runGlow = glow;
					runZ = z;
				}
			}
		}
		return m;
	}

	/** Teilchen im Fluegel-Raum: Blueten, Rauch, Funken, schwebende Splitter, Lichtpunkte. */
	private static void wingFx(String id, PoseStack pose, Sink sink, float t) {
		if (!Settings.CO_PARTICLES.bool()) {
			return;
		}
		Mesh fx = new Mesh(FULL_BRIGHT);
		for (int i = 0; i < 7; i++) {
			float life = (t * 0.035f + rnd(i + 3)) % 1f;
			switch (id) {
				case "overworld_wings", "nether_wings", "end_wings" -> CosmeticsRealm.spark(CosmeticsRealm.realm(id), fx, i, life);
				case "sakura_wings" -> {
					float x = 3 + rnd(i * 7) * 16;
					fx.dot(x + wave(t * 0.08f + i, 1f) * 1.5f, -4 + life * 20, 0.6f + (i % 3) * 0.3f, 0.32f,
							alpha(i % 2 == 0 ? 0xFFFFC2D8 : 0xFFF28AB4, 1 - life * 0.7f), false);
				}
				case "dark_wings" -> {
					float x = 4 + rnd(i * 7) * 16, y = 12 - life * 20;
					fx.dot(x + wave(t * 0.1f + i, 1f), y, 1.2f, 0.35f + life * 0.5f, alpha(0x90302040, 1 - life), false);
					if (i % 2 == 0) {
						fx.dot(x, y + 2, 0.5f, 0.2f, alpha(0xFFB87AFF, 1 - life), true);
					}
				}
				case "phoenix" -> {
					float x = 4 + rnd(i * 5) * 18;
					fx.dot(x + wave(t * 0.12f + i, 1f), 10 - life * 24, 0.4f, 0.22f,
							alpha(mix(0xFFFFE070, 0xFFFF5A1A, life), 1 - life), true);
				}
				case "angel" -> {
					float x = 3 + rnd(i * 11) * 16;
					fx.dot(x, -2 + life * 16, 0.8f, 0.18f, alpha(0xFFFFF6D8, 1 - life), true);
				}
				case "celestial_wings" -> {
					float x = 4 + rnd(i * 13) * 18, y = 12 - life * 26;
					float tw = 0.5f + 0.5f * wave(t * 0.3f + i * 2, 1f);
					fx.dot(x, y, 0.9f, 0.18f + tw * 0.12f, alpha(i % 2 == 0 ? 0xFFFFFFFF : 0xFFB8C6FF, 1 - life), true);
				}
				case "fairy_wings" -> {
					if (i < 5) {
						float x = 2 + rnd(i * 17) * 12, y = 6 + life * 10;
						fx.dot(x + wave(t * 0.2f + i, 1f), y, 0.5f, 0.15f, alpha(hsv(rnd(i) + t * 0.004f, 0.4f, 1f, 0xFF), 1 - life), true);
					}
				}
				case "crystal" -> {
					if (i < 4) {
						float x = 7 + i * 3.5f, y = -8 + i * 3 + wave(t * 0.05f + i * 1.7f, 1f) * 1.5f;
						fx.dot(x, y, 1.6f + wave(t * 0.07f + i, 1f) * 0.5f, 0.35f, 0xD0A8B8FF, true);
					}
				}
				default -> { }
			}
		}
		fx.submit(sink, pose);
	}

	// ---- Umhaenge (feine Pixelbilder, 20 x 32) ----

	private static final int CW = 20, CH = 32;      // Aufloesung des Umhang-Bildes (doppelt so fein wie Vanilla)
	private static final String[] J_BIG = {
			"..XXXXXX..", "......XX..", "......XX..", "......XX..", "......XX..", "......XX..", "XX....XX..", ".XXXXXX...", "..XXXX...."};

	/** Bild eines Umhangs, 20 mal pro Sekunde neu berechnet und von allen Spielern geteilt. */
	private static final class CapeImage {
		long at = -1;
		final int[] argb = new int[CW * CH];
		final boolean[] glow = new boolean[CW * CH];
	}

	private static final Map<String, CapeImage> IMAGES = new ConcurrentHashMap<>();

	private static CapeImage image(String id, float t) {
		CapeImage img = IMAGES.computeIfAbsent(id, k -> new CapeImage());
		long now = System.currentTimeMillis() / 50;
		if (img.at == now && !PreviewExport.exporting) {
			return img;
		}
		img.at = now;
		float time = PreviewExport.exporting ? t : now % 1_728_000L;
		for (int i = 0; i < CW * CH; i++) {
			img.argb[i] = capePixel(id, i % CW, i / CW, time);
			img.glow[i] = lastGlow;
		}
		return img;
	}

	/** Umhang als Stoff ({@link CapeCloth}): aussen das animierte Pixelbild (20 x 32), innen eine dunkle Seite. */
	private static void cape(String id, PoseStack pose, Sink sink, float t, int light) {
		if (CosmeticsGlass.isCape(id)) {
			motion.mesh(id, () -> CosmeticsGlass.cape(id, CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, 10, 22, 1, 1, 1), 10, 22, t))
					.submit(sink, pose, light);
			return;
		}
		if (CosmeticsNova.isCape(id)) {
			motion.mesh(id, () -> CosmeticsNova.cape(id, CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, CosmeticsNova.GX, CosmeticsNova.GY, 1, 1, 1), t))
					.submit(sink, pose, light);
			return;
		}
		if (CosmeticsXmas.isCape(id)) {
			motion.mesh(id, () -> CosmeticsXmas.cape(CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, 10, 22, 1, 1, 1), 10, 22, t))
					.submit(sink, pose, light);
			return;
		}
		motion.mesh(id, () -> pixelCape(id, t)).submit(sink, pose, light);
	}

	/** Umhang mit bewegtem Pixel-Bild auf dem Stoff. */
	private static Soft pixelCape(String id, float t) {
		float[] s = CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, CW, CH, 1, 1, 1);
		CapeImage img = image(id, t);
		Soft m = new Soft(0);
		int w = CW + 1;
		float th = 0.38f;
		for (int cy = 0; cy < CH; cy++) {
			for (int cx = 0; cx < CW; ) {
				int col = img.argb[cy * CW + cx];
				boolean glow = img.glow[cy * CW + cx];
				int end = cx + 1;
				// gleiche Farben zusammenfassen, aber nie ueber eine Falte (4 Pixel je Stoff-Feld)
				while (end < CW && end % 4 != 0 && img.argb[cy * CW + end] == col && img.glow[cy * CW + end] == glow) {
					end++;
				}
				if ((col >>> 24) > 8) {
					// Spalte 0 links, von hinten gesehen (Modell-x zeigt nach links)
					int i0 = CW - cx, i1 = CW - end, k = cy * w;
					m.at(s, k + i0, th, false, col, glow).at(s, k + i1, th, false, col, glow)
							.at(s, k + w + i1, th, false, col, glow).at(s, k + w + i0, th, false, col, glow);
				}
				cx = end;
			}
		}
		int inner = capeInner(id);
		for (int j = 0; j < CH; j += 2) {
			for (int i = 0; i < CW; i += 4) {
				int k = j * w + i, d = k + 2 * w;
				m.at(s, k, -th, true, inner, false).at(s, k + 4, -th, true, inner, false).at(s, d + 4, -th, true, inner, false).at(s, d, -th, true, inner, false);
			}
		}
		CosmeticsGlass.borders(m, s, CW, CH, th, inner, false);
		return m;
	}

	private static int capeInner(String id) {
		return switch (id) {
			case "sakura" -> 0xFF3A1E36;
			case "butterfly_cape" -> 0xFF0E1A3A;
			case "frost_cape" -> 0xFF0A1A2A;
			case "comet_cape", "celestial_cape" -> 0xFF080A1A;
			case "void_cape", "matrix" -> 0xFF0B0812;
			case "flame", "lava" -> 0xFF2A0E08;
			case "rainbow", "checker" -> 0xFF202028;
			case "jenoxx", "ocean" -> 0xFF13233F;
			default -> 0xFF1A1530;
		};
	}

	/** Leuchtet das zuletzt berechnete Pixel (ohne Licht/Schatten)? */
	private static boolean lastGlow;

	/** Farbe eines Pixels des Umhang-Bildes (cx 0..19 von links, cy 0..31 von oben, von hinten gesehen). */
	private static int capePixel(String id, int cx, int cy, float t) {
		int realm = CosmeticsRealm.realm(id);
		if (realm >= 0) {
			int c = CosmeticsRealm.cape(realm, cx, cy, t);
			lastGlow = CosmeticsRealm.glow;
			return c;
		}
		lastGlow = false;
		float u = cx / (float) (CW - 1), v = cy / (float) (CH - 1);
		switch (id) {
			case "sakura" -> {
				return sakuraScene(cx, cy, u, v, t);
			}
			case "butterfly_cape" -> {
				return butterflyScene(cx, cy, u, v, t);
			}
			case "void_cape" -> {
				return voidScene(cx, cy, u, v, t);
			}
			case "frost_cape" -> {
				return frostScene(cx, cy, u, v, t);
			}
			case "comet_cape" -> {
				return cometScene(cx, cy, u, v, t);
			}
			case "celestial_cape" -> {
				return celestialScene(cx, cy, u, v, t);
			}
			case "galaxy" -> {
				float n = fbm(cx * 0.18f + t * 0.004f, cy * 0.18f - t * 0.003f);
				int c = mix(0xFF0A0820, mix(0xFF3A1A78, 0xFF1A6ACF, n), smooth((n - 0.35f) * 2.2f));
				if (rnd(cx * 97 + cy * 31) > 0.95f) { // Sterne funkeln
					float tw = 0.5f + 0.5f * wave(t * 0.25f + cx * 3 + cy, 1f);
					c = mix(c, 0xFFFFFFFF, tw);
					lastGlow = tw > 0.6f;
				}
				float sx = ((t * 0.6f) % 90) - 20; // Sternschnuppe
				if (Math.abs(cx - sx) < 1.2f && Math.abs(cy - (sx * 0.55f + 2)) < 0.8f) {
					c = 0xFFFFFFFF;
					lastGlow = true;
				}
				return c;
			}
			case "flame" -> {
				float heat = v * 1.25f - 0.28f + (fbm(cx * 0.32f, cy * 0.22f + t * 0.12f) - 0.5f) * 0.9f;
				lastGlow = heat > 0.3f;
				return firePalette(heat);
			}
			case "lava" -> {
				float n = fbm(cx * 0.16f + 3, cy * 0.16f);
				float crack = Math.abs(n - 0.5f);
				if (crack < 0.028f) {
					lastGlow = true;
					float pulse = 0.5f + 0.5f * wave(t * 0.1f + cy * 0.3f, 1f);
					return mix(0xFFFF4A12, 0xFFFFD43A, pulse);
				}
				float ember = (t * 0.08f + rnd(cx) * 32) % 40;
				if (rnd(cx * 13) > 0.8f && Math.abs((CH - ember) - cy) < 0.6f) {
					lastGlow = true;
					return 0xFFFFA23A;
				}
				return mix(0xFF1E0E0A, 0xFF3A1C14, n);
			}
			case "rainbow" -> {
				int c = hsv(u * 0.3f + v * 0.5f - t * 0.006f, 0.75f, 1f, 0xFF);
				if (rnd(cx * 7 + cy * 131 + (int) (t / 4)) > 0.985f) {
					lastGlow = true;
					return 0xFFFFFFFF;
				}
				return c;
			}
			case "ocean" -> {
				int horizon = 14;
				if (cy < horizon) { // Abendhimmel mit Sonne
					int sky = mix(0xFF2A2A6A, 0xFFFF8A5A, v * 2.2f);
					float d = (float) Math.hypot(cx - 10, cy - (horizon - 3 + 1.5f * wave(t * 0.01f, 1f)));
					if (d < 3.2f) {
						lastGlow = true;
						return mix(0xFFFFE08A, 0xFFFFB04A, d / 3.2f);
					}
					return sky;
				}
				int row = cy - horizon;
				int sea = mix(0xFF1A4A7A, 0xFF07203F, row / 18f);
				// Glitzerpfad der Sonne: senkrecht unter der Sonne, nach unten breiter, flimmert
				float halfW = 0.8f + row * 0.18f;
				if (Math.abs(cx - 9.5f) < halfW && wave(cy * 1.9f + cx * 0.7f - t * 0.25f, 1f) > -0.1f) {
					lastGlow = true;
					return mix(0xFFFFE08A, 0xFFFF9A4A, row / 18f);
				}
				// waagerechte Wellenkaemme, die langsam seitwaerts wandern
				float crest = wave(cx * 0.55f + row * 2.7f + t * 0.06f, 1f);
				if (row % 3 == 1 && crest > 0.75f) {
					return mix(0xFFBFE6FF, sea, row / 24f);
				}
				return sea;
			}
			case "sunset" -> {
				int c = mix(mix(0xFFFFC24A, 0xFFFF6A5A, v * 1.6f), 0xFF4A2A7A, (v - 0.55f) * 2.2f);
				float d = (float) Math.hypot(cx - 10, cy - 13 - 2 * wave(t * 0.01f, 1f));
				if (d < 4) {
					lastGlow = true;
					return mix(0xFFFFF0B0, 0xFFFFC24A, d / 4);
				}
				return c;
			}
			case "matrix" -> {
				float speed = 0.12f + rnd(cx * 7) * 0.18f;
				float head = (t * speed + rnd(cx) * 50) % 44;
				float d = head - cy;
				if (d >= 0 && d < 1) {
					lastGlow = true;
					return 0xFFD8FFD8;
				}
				if (d >= 0 && d < 9) {
					lastGlow = true;
					boolean on = rnd(cx * 17 + cy * 3 + (int) (t / 5)) > 0.25f; // "Zeichen" flackern
					return on ? mix(0xFF3AE85A, 0xFF0A3A14, d / 9) : 0xFF061209;
				}
				return 0xFF050C07;
			}
			case "checker" -> {
				float shift = wave(v * 6 + t * 0.15f, 1f) * 1.2f; // Fahne weht
				int c = (((int) Math.floor(cx / 2.5f + shift) + cy / 3) % 2 == 0) ? 0xFF15151A : 0xFFF4F4F8;
				float sweep = (t * 0.6f) % 70 - 15;
				if (Math.abs(cx + cy * 0.5f - sweep) < 1.5f) {
					c = mix(c, 0xFF8CBBFF, 0.55f);
				}
				return c;
			}
			default -> { // jenoxx: Logo mit Neon-Rand und Glanz
				int c = mix(Ui.deep(0xFF), 0xFF163A7A, v);
				int jx = cx - 5, jy = cy - 8;
				if (jx >= 0 && jy >= 0 && jy / 2 < J_BIG.length && jx / 1 < 10 && J_BIG[jy / 2].charAt(Math.min(9, jx)) == 'X') {
					lastGlow = true;
					c = 0xFFFFFFFF;
				}
				boolean border = cx == 0 || cx == CW - 1 || cy == 0 || cy == CH - 1;
				if (border) {
					lastGlow = true;
					c = mix(0xFF5CB8FF, 0xFFFFFFFF, 0.5f + 0.5f * wave(t * 0.15f + (cx + cy) * 0.3f, 1f));
				}
				float sweep = (t * 0.5f) % 80 - 20;
				if (Math.abs(cx - cy * 0.6f - sweep) < 1.2f) {
					c = mix(c, 0xFFFFFFFF, 0.4f);
				}
				return c;
			}
		}
	}

	private static int firePalette(float heat) {
		if (heat < 0.15f) {
			return mix(0xFF120404, 0xFF5A0E06, heat / 0.15f);
		}
		if (heat < 0.45f) {
			return mix(0xFF5A0E06, 0xFFFF5A12, (heat - 0.15f) / 0.3f);
		}
		if (heat < 0.75f) {
			return mix(0xFFFF5A12, 0xFFFFC43A, (heat - 0.45f) / 0.3f);
		}
		return mix(0xFFFFC43A, 0xFFFFF4C8, (heat - 0.75f) / 0.3f);
	}

	/** Sakura: Kirschbaum unter dem Mond, Blueten fallen. */
	private static int sakuraScene(int cx, int cy, float u, float v, float t) {
		int c = mix(0xFF231236, 0xFF8A4A7A, v * 1.1f); // Daemmerung
		float moon = (float) Math.hypot(cx - 14.5f, cy - 5.5f);
		if (moon < 3) {
			lastGlow = true;
			c = mix(0xFFFFF4E0, 0xFFFFD8E8, moon / 3);
		} else if (moon < 4.5f) {
			c = mix(c, 0xFFFFE0F0, (4.5f - moon) / 1.5f * 0.35f);
		}
		if (cy >= 28) { // Boden
			c = mix(0xFF3A1E3A, 0xFF241228, (cy - 28) / 3f);
		}
		boolean trunk = (cx >= 7 && cx <= 8 && cy >= 17 && cy < 29)
				|| (cy == 18 && cx >= 4 && cx <= 7) || (cy == 16 && cx >= 9 && cx <= 12) || (cy == 19 && cx == 9);
		if (trunk) {
			c = cy > 24 ? 0xFF3A2218 : 0xFF4E2E20;
		}
		// Bluetenkrone aus drei Kreisen mit Rauschen (Licht von oben rechts)
		float n = fbm(cx * 0.45f, cy * 0.45f);
		float crown = Math.max(Math.max(blob(cx, cy, 7, 12, 6.5f), blob(cx, cy, 12, 11, 5)), blob(cx, cy, 4, 15, 4));
		if (crown > 0 && crown + (n - 0.5f) * 0.5f > 0.05f) {
			float shade = 0.5f + (12 - cy) * 0.04f + (cx - 6) * 0.03f + (n - 0.5f);
			c = mix(0xFFC2507E, 0xFFFFC8DE, shade);
		}
		// fallende Blueten
		for (int i = 0; i < 9; i++) {
			float life = (t * (0.07f + rnd(i) * 0.05f) + rnd(i + 40) * 36) % 36;
			float py = life - 3;
			float px = 3 + rnd(i + 80) * 14 + wave(t * 0.06f + i, 1f) * 2 - life * 0.15f;
			if (Math.abs(cx - px) < 0.6f && Math.abs(cy - py) < 0.6f) {
				return rnd(i) > 0.5f ? 0xFFFFD6E6 : 0xFFF28AB4;
			}
		}
		return c;
	}

	private static float blob(int cx, int cy, float x, float y, float r) {
		return 1 - (float) Math.hypot(cx - x, (cy - y) * 1.2f) / r;
	}

	/** Blue Butterfly: Nachthimmel, leuchtende Schmetterlinge fliegen Schleifen. */
	private static int butterflyScene(int cx, int cy, float u, float v, float t) {
		int c = mix(0xFF06122E, 0xFF12306A, v);
		if (rnd(cx * 53 + cy * 7) > 0.96f) {
			float tw = 0.5f + 0.5f * wave(t * 0.2f + cx + cy * 2, 1f);
			c = mix(c, 0xFFBFE6FF, tw * 0.8f);
		}
		for (int b = 0; b < 3; b++) {
			float bx = 10 + (float) Math.sin(t * 0.03f + b * 2.1f) * 6;
			float by = 7 + b * 9 + (float) Math.sin(t * 0.05f + b) * 3;
			boolean open = ((int) (t / 4) + b) % 2 == 0;
			float dx = cx - bx, dy = cy - by;
			float ax = Math.abs(dx);
			boolean body = ax < 0.5f && Math.abs(dy) < 1.6f;
			boolean wing = open ? (ax >= 0.5f && ax < 3 && dy > -2 && dy < 1.5f && !(ax > 2.2f && dy > 0.5f))
					: (ax >= 0.5f && ax < 1.6f && dy > -2 && dy < 1);
			if (body) {
				return 0xFF101830;
			}
			if (wing) {
				lastGlow = true;
				return ax > 2 || dy < -1.4f ? 0xFF0A1A40 : mix(0xFF2FA8FF, 0xFF8CE8FF, (dy + 2) / 3.5f);
			}
			// leuchtende Spur
			float tx = 10 + (float) Math.sin(t * 0.03f - 0.25f + b * 2.1f) * 6;
			float ty = 7 + b * 9 + (float) Math.sin(t * 0.05f - 0.4f + b) * 3;
			if (Math.hypot(cx - tx, cy - ty) < 0.7f) {
				lastGlow = true;
				return 0xFF5CB8FF;
			}
		}
		return c;
	}

	/** Void: dunkler Strudel, der sich dreht, mit violetten Blitzen. */
	private static int voidScene(int cx, int cy, float u, float v, float t) {
		float dx = cx - 9.5f, dy = (cy - 14f) * 0.75f;
		float r = (float) Math.sqrt(dx * dx + dy * dy);
		float a = (float) Math.atan2(dy, dx);
		float swirl = (float) Math.sin(a * 2 + r * 0.7f - t * 0.12f);
		float fall = Math.max(0, 1 - r / 13);
		int c = mix(0xFF050308, mix(0xFF2A0F4A, 0xFF9A4DFF, (swirl + 1) / 2), fall * (0.4f + 0.6f * (swirl + 1) / 2));
		if (r < 2.2f) {
			c = 0xFF000000; // Kern
		} else if (r < 3) {
			lastGlow = true;
			c = 0xFFB87AFF; // Rand des Kerns
		}
		// Sterne werden hineingezogen
		for (int i = 0; i < 6; i++) {
			float life = 1 - ((t * 0.01f + rnd(i)) % 1f);
			float sa = rnd(i + 9) * 6.28f + (1 - life) * 4;
			float sr = 3 + life * 11;
			if (Math.abs(cx - (9.5f + (float) Math.cos(sa) * sr)) < 0.6f && Math.abs(cy - (14 + (float) Math.sin(sa) * sr / 0.75f)) < 0.6f) {
				lastGlow = true;
				return 0xFFE8D8FF;
			}
		}
		// Blitz alle ~5 Sekunden
		float cyc = t % 100;
		if (cyc < 6) {
			int seed = (int) (t / 100);
			float lx = 3 + rnd(seed) * 14;
			for (int y = 0; y <= cy; y++) {
				lx += (rnd(seed * 31 + y) - 0.5f) * 2.4f;
			}
			if (Math.abs(cx - lx) < 0.7f && cy < 22) {
				lastGlow = true;
				return cyc < 3 ? 0xFFFFFFFF : 0xFFC89AFF;
			}
		}
		return c;
	}

	// ---- Huete (Kopf: x -4..4, y -8..0, z -4..4) ----

	private static void hat(String id, PoseStack pose, Sink sink, float t, int light) {
		if (CosmeticsXmas.hat(id, motion, pose, sink, light) || CosmeticsGlass.hat(id, motion, pose, sink, t, light) || CosmeticsNova.hat(id, motion, pose, sink, t, light)
				|| CosmeticsPlus.hat(id, pose, sink, t, light)) {
			return;
		}
		Mesh m = new Mesh(light);
		switch (id) {
			case "crown" -> {
				int gold = 0xFFF2C230;
				ring(m, -4.3f, 4.3f, -4.3f, 4.3f, 0.5f, -9.8f, -8f, new int[]{gold, gold, gold, gold}, false);
				for (int i = 0; i < 5; i++) {
					float p = -3.8f + i * 1.9f;
					float h = i % 2 == 0 ? 2.2f : 1.4f;
					m.add(p - 0.45f, -9.8f - h, -4.3f, p + 0.45f, -9.8f, -3.8f, gold);
					m.add(p - 0.45f, -9.8f - h, 3.8f, p + 0.45f, -9.8f, 4.3f, gold);
					m.add(-4.3f, -9.8f - h, p - 0.45f, -3.8f, -9.8f, p + 0.45f, gold);
					m.add(3.8f, -9.8f - h, p - 0.45f, 4.3f, -9.8f, p + 0.45f, gold);
				}
				float sh = 0.5f + 0.5f * wave(t, 0.1f);
				m.glow(-0.6f, -9.4f, -4.55f, 0.6f, -8.4f, -4.25f, mix(0xFFE02040, 0xFFFF8090, sh));
				m.glow(-0.6f, -9.4f, 4.25f, 0.6f, -8.4f, 4.55f, mix(0xFF2050E0, 0xFF80A0FF, sh));
				m.glow(-4.55f, -9.4f, -0.6f, -4.25f, -8.4f, 0.6f, mix(0xFF20C060, 0xFF90FFB0, sh));
				m.glow(4.25f, -9.4f, -0.6f, 4.55f, -8.4f, 0.6f, mix(0xFFB020E0, 0xFFE090FF, sh));
			}
			case "butterfly_clip" -> {
				// Fuehler mit leuchtenden Kugeln, die nachwippen
				for (int s = -1; s <= 1; s += 2) {
					pose.pushPose();
					pose.translate(s * 1.6f * PX, -8f * PX, -1.5f * PX);
					for (int i = 0; i < 4; i++) {
						pose.mulPose(Axis.ZP.rotationDegrees(s * (6 + 5 * wave(t * 0.18f - i * 0.6f + s, 1f))));
						pose.mulPose(Axis.XP.rotationDegrees(-8 + motion.tipX * 0.4f));
						pose.mulPose(Axis.ZP.rotationDegrees(motion.tipZ * 0.4f));
						new Mesh(light).add(-0.25f, -1.3f, -0.25f, 0.25f, 0, 0.25f, 0xFF101626).submit(sink, pose);
						pose.translate(0, -1.25f * PX, 0);
					}
					float pulse = 0.5f + 0.5f * wave(t, 0.15f);
					new Mesh(light).dot(0, -0.4f, 0, 0.55f, mix(0xFF2FA8FF, 0xFFBFF0FF, pulse), true).submit(sink, pose);
					pose.popPose();
				}
				return;
			}
			case "flower_crown" -> {
				// Kranz aus Blaettern mit fuenf Bluetenblaettern je Bluete
				for (int i = 0; i < 16; i++) {
					double a = i * Math.PI * 2 / 16;
					float x = (float) Math.cos(a) * 4.35f, z = (float) Math.sin(a) * 4.35f;
					m.add(x - 0.7f, -8.6f, z - 0.7f, x + 0.7f, -7.7f, z + 0.7f, i % 2 == 0 ? 0xFF5FA84A : 0xFF4A8C3A);
				}
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI * 2 / 8 + 0.2;
					float x = (float) Math.cos(a) * 4.5f, z = (float) Math.sin(a) * 4.5f;
					int petal = i % 3 == 0 ? 0xFFFFFFFF : i % 3 == 1 ? 0xFFFFC2D8 : 0xFFF28AB4;
					m.add(x - 1.1f, -9.1f, z - 0.4f, x + 1.1f, -8.5f, z + 0.4f, petal);
					m.add(x - 0.4f, -9.1f, z - 1.1f, x + 0.4f, -8.5f, z + 1.1f, petal);
					m.add(x - 0.35f, -9.3f, z - 0.35f, x + 0.35f, -8.9f, z + 0.35f, 0xFFFFD54A);
				}
			}
			case "dark_crown" -> {
				int black = 0xFF1A1620;
				ring(m, -4.3f, 4.3f, -4.3f, 4.3f, 0.5f, -9.8f, -8f, new int[]{black, black, black, black}, false);
				for (int i = 0; i < 5; i++) {
					float p = -3.8f + i * 1.9f;
					float h = i % 2 == 0 ? 3.2f : 1.8f;
					m.add(p - 0.45f, -9.8f - h, -4.3f, p + 0.45f, -9.8f, -3.8f, black);
					m.add(p - 0.45f, -9.8f - h, 3.8f, p + 0.45f, -9.8f, 4.3f, black);
					m.add(-4.3f, -9.8f - h, p - 0.45f, -3.8f, -9.8f, p + 0.45f, black);
					m.add(3.8f, -9.8f - h, p - 0.45f, 4.3f, -9.8f, p + 0.45f, black);
				}
				float pulse = 0.5f + 0.5f * wave(t, 0.12f);
				int gem = mix(0xFF6A2ACF, 0xFFD0A0FF, pulse);
				m.glow(-0.6f, -9.4f, -4.6f, 0.6f, -8.4f, -4.25f, gem);
				m.glow(-4.6f, -9.4f, -0.6f, -4.25f, -8.4f, 0.6f, gem);
				m.glow(4.25f, -9.4f, -0.6f, 4.6f, -8.4f, 0.6f, gem);
				for (int i = 0; i < 4; i++) { // aufsteigende violette Funken
					float life = (t * 0.03f + i * 0.25f) % 1f;
					double a = i * 1.7 + t * 0.02;
					m.glow((float) Math.cos(a) * 3 - 0.2f, -11 - life * 5, (float) Math.sin(a) * 3 - 0.2f,
							(float) Math.cos(a) * 3 + 0.2f, -10.6f - life * 5, (float) Math.sin(a) * 3 + 0.2f, alpha(0xFFC08AFF, 1 - life));
				}
			}
			case "frost_crown" -> frostCrown(m, t);
			case "cat_ears", "bunny_ears", "horns" -> {
				ears(id, pose, sink, t, light);
				return;
			}
			case "top_hat" -> {
				m.add(-5.2f, -8.7f, -5.2f, 5.2f, -8f, 5.2f, 0xFF16161C);
				m.add(-3.3f, -15.5f, -3.3f, 3.3f, -8.7f, 3.3f, 0xFF1C1C24);
				m.add(-3.4f, -10.1f, -3.4f, 3.4f, -8.7f, 3.4f, 0xFFB3202A);
			}
			case "party_hat" -> {
				for (int i = 0; i < 6; i++) {
					float w = 3.4f - i * 0.55f;
					int c = i % 2 == 0 ? Ui.blue(0xFF) : 0xFFFFD54A;
					m.add(-w, -9 - (i + 1) * 1.1f, -w, w, -9 - i * 1.1f, w, c);
				}
				m.add(-3.6f, -9f, -3.6f, 3.6f, -8f, 3.6f, 0xFFFF5A8C);
				m.dot(motion.tipZ * 0.03f, -16.3f + Math.abs(motion.tipX) * 0.01f, -motion.tipX * 0.03f, 0.9f, 0xFFFFFFFF, false);
			}
			case "witch_hat" -> {
				int purple = 0xFF4A2A6E;
				m.add(-5.8f, -8.7f, -5.8f, 5.8f, -8f, 5.8f, purple);
				m.add(-3.6f, -10.4f, -3.6f, 3.6f, -8.7f, 3.6f, 0xFF3FA34D);
				for (int i = 0; i < 3; i++) {
					float w = 3.4f - i * 0.9f;
					m.add(-w, -10.4f - (i + 1) * 1.6f, -w, w, -10.4f - i * 1.6f, w, purple);
				}
				m.submit(sink, pose);
				// biegsame Spitze
				pose.pushPose();
				pose.translate(0, -15.2f * PX, 0);
				pose.mulPose(Axis.XP.rotationDegrees(-22 + 3 * wave(t, 0.12f) + motion.tipX * 1.2f));
				pose.mulPose(Axis.ZP.rotationDegrees(3 * wave(t, 0.09f) + motion.tipZ * 1.3f));
				Mesh tip = new Mesh(light);
				tip.add(-0.8f, -2.2f, -0.8f, 0.8f, 0, 0.8f, purple);
				tip.add(-0.5f, -3.8f, -0.5f, 0.5f, -2.2f, 0.5f, purple);
				tip.dot(0, -4.4f, 0, 0.55f, 0xFFFFE45C, true);
				tip.submit(sink, pose);
				pose.popPose();
				return;
			}
			default -> { }
		}
		m.submit(sink, pose);
	}

	private static void ears(String id, PoseStack pose, Sink sink, float t, int light) {
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			switch (id) {
				case "cat_ears" -> {
					pose.translate(s * 2.4f * PX, -8f * PX, 0);
					// Zucken: kurz und nur ab und zu, beide Ohren leicht versetzt
					float tw = Math.max(0, wave(t * 0.045f + s * 0.4f, 1f) - 0.93f) * 14;
					pose.mulPose(Axis.ZP.rotationDegrees(s * (8 + 25 * tw) + motion.headZ * 0.4f));
					pose.mulPose(Axis.XP.rotationDegrees(motion.headX * 0.55f)); // Ohren legen sich im Fahrtwind an
					Mesh m = new Mesh(light);
					int fur = 0xFF2A2A30, inner = 0xFFF2A0B8;
					m.add(-1.6f, -1f, -0.5f, 1.6f, 0, 0.5f, fur);
					m.add(-1.1f, -2f, -0.5f, 1.1f, -1f, 0.5f, fur);
					m.add(-0.6f, -3f, -0.5f, 0.6f, -2f, 0.5f, fur);
					m.add(-0.8f, -1.8f, -0.6f, 0.8f, -0.2f, -0.5f, inner);
					m.submit(sink, pose);
				}
				case "bunny_ears" -> {
					pose.translate(s * 1.8f * PX, -8f * PX, 0.5f * PX);
					pose.mulPose(Axis.XP.rotationDegrees(-10 - 3 * wave(t * 0.08f + s, 1f) + motion.headX));
					pose.mulPose(Axis.ZP.rotationDegrees(s * 10 + motion.headZ * 0.8f));
					Mesh lower = new Mesh(light);
					lower.add(-0.9f, -4f, -0.5f, 0.9f, 0, 0.5f, 0xFFF4F4F8);
					lower.add(-0.5f, -3.6f, -0.6f, 0.5f, -0.4f, -0.5f, 0xFFF2A0B8);
					lower.submit(sink, pose);
					pose.translate(0, -4f * PX, 0);
					// ein Ohr knickt weich nach hinten um
					pose.mulPose(Axis.XP.rotationDegrees((s > 0 ? -52 : 4 * wave(t, 0.13f)) + motion.tipX * 1.1f));
					pose.mulPose(Axis.ZP.rotationDegrees(motion.tipZ * 0.9f));
					Mesh upper = new Mesh(light);
					upper.add(-0.9f, -3.4f, -0.5f, 0.9f, 0, 0.5f, 0xFFF4F4F8);
					upper.add(-0.5f, -3f, -0.6f, 0.5f, 0, -0.5f, 0xFFF2A0B8);
					upper.submit(sink, pose);
				}
				default -> { // horns
					pose.translate(s * 2.6f * PX, -8f * PX, -1.5f * PX);
					pose.mulPose(Axis.ZP.rotationDegrees(s * 20));
					Mesh m = new Mesh(light);
					m.add(-0.8f, -1.4f, -0.8f, 0.8f, 0, 0.8f, 0xFFC0202A);
					m.add(-0.6f + s * 0.3f, -2.6f, -0.6f, 0.6f + s * 0.3f, -1.4f, 0.6f, 0xFFD8303A);
					m.add(-0.35f + s * 0.8f, -3.6f, -0.35f, 0.35f + s * 0.8f, -2.6f, 0.35f, 0xFFE84850);
					m.submit(sink, pose);
				}
			}
			pose.popPose();
		}
	}

	// ---- Schuhe (Bein: x -2..2, y 0..12, z -2..2; side +1 rechts, -1 links) ----

	private static void shoe(String id, PoseStack pose, Sink sink, float t, int light, int side) {
		if (CosmeticsXmas.shoe(id, pose, sink, light) || CosmeticsNova.shoe(id, motion, pose, sink, t, light, side)) {
			return;
		}
		Mesh m = new Mesh(light);
		switch (id) {
			case "butterfly_sneakers" -> {
				m.add(-2.25f, 9.2f, -2.9f, 2.25f, 12.1f, 2.25f, 0xFF2F6FE0);
				m.add(-2.3f, 12.1f, -3f, 2.3f, 12.6f, 2.3f, 0xFFF4F7FC);         // Sohle
				m.add(-2.3f, 9.6f, -3f, 2.3f, 10.2f, 2.3f, 0xFFF4F7FC);          // Streifen
				m.add(-0.4f, 10.6f, -3.05f, 0.4f, 11.6f, -2.9f, 0xFF101626);     // Fluegel-Mitte
				float f = 0.6f + 0.4f * Math.abs(wave(t, 0.4f));
				m.glow(-1.6f * f, 10.4f, -3.1f, -0.4f, 11.8f, -3f, 0xFF6AD8FF);
				m.glow(0.4f, 10.4f, -3.1f, 1.6f * f, 11.8f, -3f, 0xFF6AD8FF);
			}
			case "sakura_slippers" -> {
				m.add(-2.5f, 9.6f, -3.3f, 2.5f, 12.2f, 2.4f, 0xFFF9D4E3);
				m.add(-2.55f, 12.2f, -3.35f, 2.55f, 12.6f, 2.45f, 0xFFFFFFFF);
				m.add(-2.6f, 9.4f, -3.4f, 2.6f, 9.9f, 2.5f, 0xFFFFE6EF);          // flauschiger Rand
				m.add(-1.1f, 9.9f, -3.45f, 1.1f, 11.1f, -3.3f, 0xFFF28AB4);       // Bluete
				m.add(-0.5f, 9.4f, -3.5f, 0.5f, 11.6f, -3.3f, 0xFFF28AB4);
				m.add(-0.35f, 10.2f, -3.55f, 0.35f, 10.8f, -3.45f, 0xFFFFD54A);
			}
			case "glass_sneakers" -> CosmeticsGlass.shoe(id, m, t, side);
			case "frost_boots" -> frostBoots(m, t, side);
			default -> { // dark_boots
				m.add(-2.2f, 6.8f, -2.4f, 2.2f, 12.1f, 2.2f, 0xFF15111C);
				m.add(-2.25f, 10.2f, -3f, 2.25f, 12.1f, 2.25f, 0xFF1D1726);       // Kappe
				m.add(-2.3f, 7.6f, -2.45f, 2.3f, 8.2f, 2.3f, 0xFF3A2A4A);         // Riemen
				m.add(-0.5f, 7.5f, -2.55f, 0.5f, 8.3f, -2.4f, 0xFFB8B0C8);         // Schnalle
				float pulse = 0.5f + 0.5f * wave(t * 0.2f + side, 1f);
				m.glow(-2.3f, 12.1f, -3.05f, 2.3f, 12.5f, 2.3f, mix(0xFF6A2ACF, 0xFFC08AFF, pulse)); // leuchtende Sohle
			}
		}
		m.submit(sink, pose);
	}

	// ---- Stirnbaender ----

	private static void headband(String id, PoseStack pose, Sink sink, float t, int light) {
		if (id.equals("celestial_halo")) {
			orbitHalo(pose, sink, t);
			return;
		}
		Mesh m = new Mesh(light);
		if (id.equals("halo")) {
			float bob = wave(t, 0.1f) * 0.4f;
			int n = 18;
			for (int i = 0; i < n; i++) {
				double a = Math.toRadians(i * 360.0 / n + t * 2);
				float x = (float) Math.cos(a) * 4.2f;
				float z = (float) Math.sin(a) * 4.2f;
				float shine = 0.6f + 0.4f * wave(t * 0.2f + i * 0.7f, 1f);
				m.glow(x - 0.6f, -11.4f + bob, z - 0.6f, x + 0.6f, -10.8f + bob, z + 0.6f, mix(0xFFE8B030, 0xFFFFF0A0, shine));
			}
			m.submit(sink, pose);
			return;
		}
		int[] c = new int[4];
		switch (id) {
			case "sport" -> java.util.Arrays.fill(c, 0xFFF4F7FC);
			case "rainbow_head" -> {
				for (int i = 0; i < 4; i++) {
					c[i] = hsv(i * 0.25f + t * 0.01f, 0.8f, 1f, 0xFF);
				}
			}
			default -> java.util.Arrays.fill(c, 0xFFB3202A);
		}
		ring(m, -4.8f, 4.8f, -4.8f, 4.8f, 0.45f, -6.2f, -4.8f, c, false);
		if (id.equals("sport")) {
			m.add(-4.85f, -5.65f, -4.85f, 4.85f, -5.35f, -4.75f, Ui.deep(0xFF));
		}
		m.submit(sink, pose);
		if (id.equals("ninja")) {
			new Mesh(light).add(-0.8f, -6.3f, 4.75f, 0.8f, -4.7f, 5.65f, 0xFF8E1820).submit(sink, pose); // Knoten
			// zwei Baender aus Stoff, die am Hinterkopf im Wind flattern
			org.joml.Quaternionf q = Motion.rotation(partRoot, partHead);
			for (int tail = 0; tail < 2; tail++) {
				float x = tail == 0 ? 0.7f : -0.7f, len = tail == 0 ? 10 : 8;
				Cloth c2 = motion.cloth("ninja" + tail, () -> Cloth.sheet(2, 9, x, -5.5f, 5.5f, 1.3f, len, Cloth.Body.HEAD));
				c2.gravity = 0.42f;
				c2.windScale = 2;
				c2.flutter = 2;
				c2.flutterSpeed = 1.2f + 0.25f * tail;
				c2.update(motion, q, partHead.x, partHead.y, partHead.z);
				float[] srf = c2.surface(1, 16);
				Soft band = new Soft(light);
				for (int j = 0; j < 16; j++) {
					int col = mix(0xFFB3202A, 0xFF7E141D, j / 20f);
					band.at(srf, j * 2, 0.1f, false, col, false).at(srf, j * 2 + 2, 0.1f, false, col, false)
							.at(srf, j * 2 + 3, 0.1f, false, col, false).at(srf, j * 2 + 1, 0.1f, false, col, false);
				}
				band.submit(sink, pose);
			}
		}
	}

	// ---- Armbaender (rechter Arm) ----

	private static void armband(String id, PoseStack pose, Sink sink, float t, int light) {
		// etwas groesser als der Aermel des Skins (Arm-Mitte liegt bei x = -1)
		pose.translate(-1f * PX, 0, 0);
		pose.scale(1.1f, 1f, 1.1f);
		pose.translate(1f * PX, 0, 0);
		Mesh m = new Mesh(light);
		float y0 = 5f, y1 = 6.4f;
		int[] c = new int[4];
		boolean glow = false;
		switch (id) {
			case "gold" -> java.util.Arrays.fill(c, 0xFFE8B931);
			case "rainbow_band" -> {
				for (int i = 0; i < 4; i++) {
					c[i] = hsv(i * 0.25f + t * 0.01f, 0.8f, 1f, 0xFF);
				}
			}
			case "glow" -> {
				java.util.Arrays.fill(c, mix(0xFF1FB8FF, 0xFFB8F2FF, 0.5f + 0.5f * wave(t, 0.15f)));
				glow = true;
			}
			case "spikes" -> java.util.Arrays.fill(c, 0xFF1A1A20);
			default -> java.util.Arrays.fill(c, 0xFFD2312F);
		}
		ring(m, -3.4f, 1.4f, -2.4f, 2.4f, 0.4f, y0, y1, c, glow);
		if (id.equals("gold")) {
			m.glow(-1.4f, y0 + 0.2f, -2.75f, -0.6f, y1 - 0.2f, -2.35f, mix(0xFF20C8E0, 0xFFB0F8FF, 0.5f + 0.5f * wave(t, 0.1f)));
		}
		if (id.equals("spikes")) {
			int silver = 0xFFD0D6E0;
			m.add(-1.3f, y0 + 0.3f, -3.3f, -0.7f, y1 - 0.3f, -2.4f, silver);
			m.add(-1.3f, y0 + 0.3f, 2.4f, -0.7f, y1 - 0.3f, 3.3f, silver);
			m.add(-4.3f, y0 + 0.3f, -0.3f, -3.4f, y1 - 0.3f, 0.3f, silver);
			m.add(1.4f, y0 + 0.3f, -0.3f, 2.3f, y1 - 0.3f, 0.3f, silver);
		}
		m.submit(sink, pose);
	}

	/** Ring aus vier Leisten um einen Quader (x0..x1, z0..z1), Dicke d, Hoehe y0..y1; Farben vorn/rechts/hinten/links. */
	private static void ring(Mesh m, float x0, float x1, float z0, float z1, float d, float y0, float y1, int[] c, boolean glow) {
		float[][] parts = {
				{x0, y0, z0, x1, y1, z0 + d},
				{x1 - d, y0, z0, x1, y1, z1},
				{x0, y0, z1 - d, x1, y1, z1},
				{x0, y0, z0, x0 + d, y1, z1}};
		for (int i = 0; i < 4; i++) {
			float[] p = parts[i];
			if (glow) {
				m.glow(p[0], p[1], p[2], p[3], p[4], p[5], c[i]);
			} else {
				m.add(p[0], p[1], p[2], p[3], p[4], p[5], c[i]);
			}
		}
	}

	// ---- Auren (um den Koerper; Koerper-Mitte bei y=6) ----

	private static void aura(String id, PoseStack pose, Sink sink, float t) {
		if (CosmeticsXmas.aura(id, motion, pose, sink, t) || CosmeticsNova.aura(id, motion, pose, sink, t)) {
			return;
		}
		if (CosmeticsRealm.realm(id) >= 0) {
			CosmeticsRealm.runes(CosmeticsRealm.realm(id), motion, pose, sink, t);
			return;
		}
		if (id.equals("koi")) {
			CosmeticsGlass.koi(motion, pose, sink, t);
			return;
		}
		Mesh m = new Mesh(FULL_BRIGHT);
		switch (id) {
			case "hearts" -> {
				for (int i = 0; i < 6; i++) {
					double a = t * 0.04 + i * Math.PI / 3;
					float x = (float) Math.cos(a) * 10, z = (float) Math.sin(a) * 10;
					float y = 4 + (float) Math.sin(t * 0.08 + i) * 3;
					float s = 0.45f * (0.85f + 0.15f * wave(t * 0.3f + i, 1f));
					int c = 0xE0FF4A7A;
					m.add(x - 3 * s, y - 2 * s, z - s, x - s, y, z + s, c);
					m.add(x + s, y - 2 * s, z - s, x + 3 * s, y, z + s, c);
					m.add(x - 3 * s, y, z - s, x + 3 * s, y + 2 * s, z + s, c);
					m.add(x - s, y + 2 * s, z - s, x + s, y + 4 * s, z + s, c);
				}
			}
			case "sparkles" -> {
				for (int i = 0; i < 12; i++) {
					float life = (t * 0.06f + rnd(i) * 7) % 1f;
					int gen = (int) (t * 0.06f + rnd(i) * 7);
					float x = (rnd(i * 7 + gen) - 0.5f) * 22, y = rnd(i * 13 + gen) * 22 - 8, z = (rnd(i * 17 + gen) - 0.5f) * 22;
					float s = (float) Math.sin(life * Math.PI) * 0.7f;
					if (s > 0.05f) {
						m.dot(x, y, z, s, i % 3 == 0 ? 0xFFFFE89A : 0xFFFFFFFF, true);
						m.add(x - s * 2.2f, y - s * 0.3f, z - s * 0.3f, x + s * 2.2f, y + s * 0.3f, z + s * 0.3f, 0xC0FFFFFF);
					}
				}
			}
			case "snow" -> {
				for (int i = 0; i < 16; i++) {
					double a = rnd(i) * Math.PI * 2;
					float r = 7 + rnd(i + 50) * 5;
					float fall = (t * 0.12f + rnd(i + 99) * 26) % 26;
					float x = (float) Math.cos(a) * r + wave(t * 0.05f + i, 1f) * 1.2f;
					float z = (float) Math.sin(a) * r;
					m.dot(x, -12 + fall, z, 0.35f + rnd(i + 7) * 0.2f, 0xF0FFFFFF, true);
				}
			}
			case "fireflies" -> {
				for (int i = 0; i < 9; i++) {
					float x = (float) (Math.sin(t * 0.021 * (1 + rnd(i)) + i * 1.7) * 11);
					float z = (float) (Math.cos(t * 0.017 * (1 + rnd(i + 3)) + i * 2.3) * 11);
					float y = 2 + (float) Math.sin(t * 0.03 + i) * 7;
					float glowA = 0.4f + 0.6f * (0.5f + 0.5f * wave(t * 0.15f + i * 2, 1f));
					m.dot(x, y, z, 0.4f, alpha(0xFFE8FF6A, glowA), true);
				}
			}
			case "butterflies" -> {
				for (int i = 0; i < 6; i++) {
					double a = t * (0.025 + i * 0.004) + i * Math.PI / 3;
					float x = (float) Math.cos(a) * (9 + i % 2 * 2), z = (float) Math.sin(a) * (9 + i % 2 * 2);
					float y = 2 + (float) Math.sin(t * 0.07 + i * 1.3) * 5;
					float open = Math.abs(wave(t * 0.6f + i, 1f));
					int c = i % 2 == 0 ? 0xF02FA8FF : 0xF06AD8FF;
					m.add(x - 0.2f, y - 0.6f, z - 0.2f, x + 0.2f, y + 0.6f, z + 0.2f, 0xFF101626);
					m.glow(x - 0.2f - 1.4f * open, y - 0.8f, z - 0.1f, x - 0.2f, y + 0.4f, z + 0.1f, c);
					m.glow(x + 0.2f, y - 0.8f, z - 0.1f, x + 0.2f + 1.4f * open, y + 0.4f, z + 0.1f, c);
				}
			}
			case "petals" -> {
				for (int i = 0; i < 18; i++) {
					float life = (t * (0.006f + rnd(i) * 0.004f) + rnd(i + 5)) % 1f;
					double a = rnd(i + 11) * Math.PI * 2 + life * 5;
					float r = 7 + rnd(i + 17) * 5;
					float x = (float) Math.cos(a) * r, z = (float) Math.sin(a) * r;
					float y = -14 + life * 30;
					int c = i % 3 == 0 ? 0xF0FFFFFF : i % 3 == 1 ? 0xF0FFC2D8 : 0xF0F28AB4;
					float tilt = wave(t * 0.2f + i, 1f) * 0.25f;
					m.add(x - 0.6f, y - 0.15f + tilt, z - 0.4f, x + 0.6f, y + 0.15f - tilt, z + 0.4f, alpha(c, Math.min(1, (1 - life) * 3)));
				}
			}
			case "shadow" -> {
				for (int i = 0; i < 10; i++) { // Rauch steigt auf
					float life = (t * 0.012f + rnd(i)) % 1f;
					double a = rnd(i + 3) * Math.PI * 2;
					float x = (float) Math.cos(a) * (5 + rnd(i + 7) * 4), z = (float) Math.sin(a) * (5 + rnd(i + 7) * 4);
					float y = 14 - life * 22;
					m.add(x - 0.5f - life, y - 0.5f - life, z - 0.5f - life, x + 0.5f + life, y + 0.5f + life, z + 0.5f + life,
							alpha(0x701A1424, 1 - life));
				}
				for (int i = 0; i < 8; i++) { // violette Glut
					float life = (t * 0.02f + rnd(i + 30)) % 1f;
					double a = rnd(i + 33) * Math.PI * 2 + life;
					float x = (float) Math.cos(a) * 7, z = (float) Math.sin(a) * 7;
					m.dot(x, 13 - life * 24, z, 0.25f, alpha(0xFFB87AFF, 1 - life), true);
				}
			}
			case "bubble_aura" -> bubbleAura(m, t);
			case "frost_aura" -> frostAura(m, t);
			case "celestial_aura" -> starfallAura(m, t);
			default -> { // rings
				for (int ringI = 0; ringI < 2; ringI++) {
					double tilt = Math.toRadians(ringI == 0 ? 25 : -25);
					int col = ringI == 0 ? 0xE040E0FF : 0xE0FF60E0;
					for (int i = 0; i < 22; i++) {
						double a = i * Math.PI * 2 / 22 + t * (ringI == 0 ? 0.05 : -0.04);
						double x = Math.cos(a) * 11, z = Math.sin(a) * 11;
						double y = z * Math.sin(tilt);
						z = z * Math.cos(tilt);
						m.dot((float) x, 6 + (float) y, (float) z, 0.4f, col, true);
					}
				}
			}
		}
		m.submit(sink, pose);
	}

	// ---- Neue Cosmetics (JenoXx+ Shop): Frost, Celestial, Comet, Slime, Ember Dragon, Bubbles ----

	/** Frost-Umhang: Polarlicht ueber verschneiten Tannen, Schnee faellt. */
	private static int frostScene(int cx, int cy, float u, float v, float t) {
		int c = mix(0xFF061226, 0xFF0E2E4A, v);
		// Polarlicht: weiche Baender, die sich langsam bewegen
		float band = (float) Math.sin(u * 5 + t * 0.03f + (float) Math.sin(v * 7 + t * 0.02f) * 1.4f);
		float aur = Math.max(0, 1 - Math.abs(v * 3.2f - 0.9f - band * 0.35f)) * (v < 0.6f ? 1 : 0);
		if (aur > 0) {
			c = mix(c, mix(0xFF3AF0B0, 0xFF8A6AFF, u + 0.3f * (float) Math.sin(t * 0.01f)), aur * 0.75f);
			lastGlow = aur > 0.6f;
		}
		// Tannen-Silhouetten unten
		float tree = (cx % 7) - 3;
		float top = 22 - (rnd(cx / 7 + 3) * 4) + Math.abs(tree) * 1.6f;
		if (cy > top) {
			c = cy > 28 ? 0xFFE4F0FF : 0xFF0A1A24;
			lastGlow = false;
		}
		// fallender Schnee
		float fall = (t * (0.15f + rnd(cx) * 0.1f) + rnd(cx + 40) * 40) % 40;
		if (rnd(cx * 7) > 0.55f && Math.abs(fall - cy) < 0.6f) {
			lastGlow = true;
			return 0xFFFFFFFF;
		}
		return c;
	}

	/** Kometen-Umhang: dunkler Himmel, ein Komet mit langem Schweif zieht schraeg vorbei. */
	private static int cometScene(int cx, int cy, float u, float v, float t) {
		int c = mix(0xFF05040C, 0xFF14102A, v);
		if (rnd(cx * 131 + cy * 17) > 0.96f) {
			float tw = 0.5f + 0.5f * wave(t * 0.2f + cx + cy * 3, 1f);
			c = mix(c, 0xFFFFFFFF, tw * 0.8f);
		}
		float cycle = (t * 0.35f) % 70; // Komet fliegt immer wieder durch
		float hx = 24 - cycle * 0.55f, hy = -6 + cycle * 0.75f;
		float dx = cx - hx, dy = cy - hy;
		// entlang des Schweifs (nach oben rechts) messen
		float along = dx * 0.59f - dy * 0.81f, across = dx * 0.81f + dy * 0.59f;
		if (along >= -0.8f && along < 14) {
			float w = 0.7f + along * 0.18f;
			if (Math.abs(across) < w) {
				float f = 1 - along / 14f;
				lastGlow = true;
				int tail = mix(0xFF3A6AFF, 0xFFBFE4FF, f);
				return along < 1.2f ? 0xFFFFFFFF : mix(c, tail, f * (1 - Math.abs(across) / w));
			}
		}
		return c;
	}

	/** Celestial-Umhang: Nebel, Mond und Sternbilder, deren Linien nacheinander aufleuchten. */
	private static final int[][] CONSTELLATION = {{3, 6}, {6, 4}, {9, 7}, {13, 5}, {16, 9}, {12, 13}, {7, 12}, {4, 18}, {9, 21}, {15, 19}, {11, 26}, {5, 28}};

	private static int celestialScene(int cx, int cy, float u, float v, float t) {
		float n = fbm(cx * 0.14f + t * 0.003f, cy * 0.14f);
		int c = mix(0xFF070A20, mix(0xFF2A1868, 0xFF0F3A7A, n), smooth((n - 0.4f) * 2.5f));
		// Mond oben rechts
		float md = (float) Math.hypot(cx - 15.5f, cy - 4.5f);
		if (md < 2.6f) {
			float shade = (float) Math.hypot(cx - 14.4f, cy - 3.8f);
			lastGlow = true;
			return shade < 2.2f ? 0xFF0A0E26 : 0xFFF4F0D8;
		}
		// Linien zwischen den Sternen (leuchten der Reihe nach)
		int lit = (int) (t * 0.05f) % CONSTELLATION.length;
		for (int i = 0; i + 1 < CONSTELLATION.length; i++) {
			int[] a = CONSTELLATION[i], b = CONSTELLATION[i + 1];
			float ex = b[0] - a[0], ey = b[1] - a[1];
			float l2 = ex * ex + ey * ey;
			float s = Math.max(0, Math.min(1, ((cx - a[0]) * ex + (cy - a[1]) * ey) / l2));
			float d = (float) Math.hypot(a[0] + ex * s - cx, a[1] + ey * s - cy);
			if (d < 0.45f) {
				boolean on = i <= lit;
				lastGlow = on;
				return mix(c, 0xFF9FB4FF, on ? 0.75f : 0.25f);
			}
		}
		for (int[] st : CONSTELLATION) {
			if (st[0] == cx && st[1] == cy) {
				lastGlow = true;
				return mix(0xFFB8C6FF, 0xFFFFFFFF, 0.5f + 0.5f * wave(t * 0.25f + cx, 1f));
			}
		}
		if (rnd(cx * 61 + cy * 7) > 0.97f) {
			return mix(c, 0xFFFFFFFF, 0.4f + 0.4f * wave(t * 0.18f + cx * 2 + cy, 1f));
		}
		return c;
	}

	/** Frostkrone: Eiszacken, die schimmern, und Schneeflocken, die herabrieseln. */
	private static void frostCrown(Mesh m, float t) {
		int ice = 0xC8BFE8FF;
		ring(m, -4.3f, 4.3f, -4.3f, 4.3f, 0.5f, -9.6f, -8f, new int[]{0xE0D8F2FF, 0xE0D8F2FF, 0xE0D8F2FF, 0xE0D8F2FF}, false);
		for (int i = 0; i < 12; i++) {
			double a = i * Math.PI * 2 / 12;
			float x = (float) Math.cos(a) * 4.1f, z = (float) Math.sin(a) * 4.1f;
			float h = (i % 3 == 0 ? 4.2f : i % 3 == 1 ? 2.4f : 3.1f);
			float sh = 0.5f + 0.5f * wave(t * 0.12f + i * 0.8f, 1f);
			int col = mix(ice, 0xF0FFFFFF, sh);
			m.glow(x - 0.4f, -9.6f - h, z - 0.4f, x + 0.4f, -9.6f, z + 0.4f, col);
			m.glow(x - 0.22f, -9.6f - h - 0.9f, z - 0.22f, x + 0.22f, -9.6f - h, z + 0.22f, col);
		}
		m.glow(-0.7f, -10.4f, -4.6f, 0.7f, -9f, -4.3f, mix(0xFF6AD8FF, 0xFFE0FAFF, 0.5f + 0.5f * wave(t, 0.1f)));
		for (int i = 0; i < 5; i++) {
			float life = (t * 0.02f + i * 0.2f) % 1f;
			double a = i * 1.3 + t * 0.01;
			m.glow((float) Math.cos(a) * 5 - 0.15f, -14 + life * 10, (float) Math.sin(a) * 5 - 0.15f,
					(float) Math.cos(a) * 5 + 0.15f, -13.7f + life * 10, (float) Math.sin(a) * 5 + 0.15f, alpha(0xFFFFFFFF, 1 - life));
		}
	}

	/** Orbit-Halo: schraeger Ring mit kleinen Planeten, die um den Kopf kreisen. */
	private static void orbitHalo(PoseStack pose, Sink sink, float t) {
		pose.pushPose();
		pose.translate(0, -10.6f * PX, 0);
		pose.mulPose(Axis.ZP.rotationDegrees(14));
		pose.mulPose(Axis.XP.rotationDegrees(10 * wave(t, 0.03f)));
		Mesh m = new Mesh(FULL_BRIGHT);
		for (int i = 0; i < 28; i++) {
			double a = i * Math.PI * 2 / 28;
			float x = (float) Math.cos(a) * 5.6f, z = (float) Math.sin(a) * 5.6f;
			m.add(x - 0.18f, -0.12f, z - 0.18f, x + 0.18f, 0.12f, z + 0.18f, 0x909FB4FF);
		}
		int[] planets = {0xFFFFC46A, 0xFF6AD8FF, 0xFFE07AFF};
		float[] size = {0.75f, 0.55f, 0.45f};
		for (int i = 0; i < 3; i++) {
			double a = t * (0.05 - i * 0.012) + i * 2.1;
			float x = (float) Math.cos(a) * 5.6f, z = (float) Math.sin(a) * 5.6f;
			m.dot(x, 0, z, size[i], planets[i], true);
			if (i == 0) { // Saturn-Ring
				m.add(x - 1.3f, -0.08f, z - 0.25f, x + 1.3f, 0.08f, z + 0.25f, 0xC0FFE0A0);
			}
		}
		m.submit(sink, pose);
		pose.popPose();
	}

	private static void frostBoots(Mesh m, float t, int side) {
		m.add(-2.25f, 7.4f, -2.5f, 2.25f, 12.1f, 2.25f, 0xFFD8ECFF);
		m.add(-2.3f, 10.4f, -3.05f, 2.3f, 12.1f, 2.3f, 0xFFBFDFFF);       // Kappe
		m.add(-2.35f, 7f, -2.6f, 2.35f, 7.8f, 2.35f, 0xFFFFFFFF);          // Fellrand
		for (int i = 0; i < 3; i++) {                                       // Eiszacken an der Seite
			float y = 8.2f + i * 1.2f;
			m.glow(2.25f, y, -0.3f + i * 0.4f, 2.9f, y + 0.5f, 0.2f + i * 0.4f, 0xD0A8D8FF);
			m.glow(-2.9f, y, -0.3f + i * 0.4f, -2.25f, y + 0.5f, 0.2f + i * 0.4f, 0xD0A8D8FF);
		}
		float pulse = 0.5f + 0.5f * wave(t * 0.15f + side, 1f);
		m.glow(-2.35f, 12.1f, -3.1f, 2.35f, 12.5f, 2.35f, mix(0xFF4AA8FF, 0xFFCFF0FF, pulse)); // Eis-Sohle
	}

	private static void bubbleAura(Mesh m, float t) {
		for (int i = 0; i < 12; i++) {
			float speed = 0.008f + rnd(i) * 0.006f;
			float life = (t * speed + rnd(i + 9)) % 1f;
			double a = rnd(i + 21) * Math.PI * 2;
			float r = 7 + rnd(i + 33) * 5;
			float x = (float) Math.cos(a) * r + wave(t * 0.06f + i, 1f) * 1.2f;
			float z = (float) Math.sin(a) * r;
			float y = 14 - life * 28;
			float s = 0.5f + rnd(i + 5) * 0.6f;
			if (life > 0.93f) { // Blase platzt: kleiner Ring
				float k = (life - 0.93f) / 0.07f;
				float rr = s * (1 + k * 1.5f);
				int col = alpha(0xFFDFF6FF, 1 - k);
				m.add(x - rr, y - 0.08f, z - 0.08f, x + rr, y + 0.08f, z + 0.08f, col);
				m.add(x - 0.08f, y - rr, z - 0.08f, x + 0.08f, y + rr, z + 0.08f, col);
				continue;
			}
			// durchsichtige Blase mit hellem Glanzpunkt, wackelt beim Steigen
			float sq = 1 + 0.12f * wave(t * 0.4f + i, 1f);
			m.add(x - s * sq, y - s / sq, z - s, x + s * sq, y + s / sq, z + s, 0x55A8E0FF);
			m.dot(x - s * 0.45f, y - s * 0.45f, z - s, 0.14f, 0xE0FFFFFF, true);
		}
	}

	private static void frostAura(Mesh m, float t) {
		for (int i = 0; i < 14; i++) {
			double a = rnd(i) * Math.PI * 2 + t * 0.004;
			float r = 6 + rnd(i + 50) * 7;
			float fall = (t * (0.05f + rnd(i + 3) * 0.04f) + rnd(i + 99) * 26) % 26;
			float x = (float) Math.cos(a) * r + wave(t * 0.04f + i, 1f) * 1.5f;
			float z = (float) Math.sin(a) * r;
			float y = -12 + fall;
			float s = 0.5f + rnd(i + 7) * 0.4f;
			// Schneeflocke: Kreuz + Diagonale, dreht sich
			boolean diag = ((int) (t * 0.05f + i) % 2) == 0;
			int col = 0xF0E8F6FF;
			m.add(x - s, y - 0.08f, z - 0.08f, x + s, y + 0.08f, z + 0.08f, col);
			m.add(x - 0.08f, y - s, z - 0.08f, x + 0.08f, y + s, z + 0.08f, col);
			if (diag) {
				m.add(x - 0.08f, y - 0.08f, z - s, x + 0.08f, y + 0.08f, z + s, col);
			}
			m.dot(x, y, z, 0.12f, 0xFFFFFFFF, true);
		}
		// kalter Nebel am Boden
		for (int i = 0; i < 6; i++) {
			double a = i * Math.PI / 3 + t * 0.01;
			float x = (float) Math.cos(a) * 6, z = (float) Math.sin(a) * 6;
			float puff = 1.2f + 0.4f * wave(t * 0.05f + i, 1f);
			m.add(x - puff * 2, 22.5f, z - puff, x + puff * 2, 23.5f, z + puff, 0x30DDEEFF);
		}
	}

	private static void starfallAura(Mesh m, float t) {
		// Sternschnuppen fallen schraeg herab und ziehen einen Schweif
		for (int i = 0; i < 5; i++) {
			float life = (t * 0.018f + rnd(i) ) % 1f;
			double a = rnd(i + 13) * Math.PI * 2;
			float r = 6 + rnd(i + 7) * 6;
			float x = (float) Math.cos(a) * r + (1 - life) * 6, z = (float) Math.sin(a) * r;
			float y = -18 + life * 34;
			for (int k = 0; k < 6; k++) {
				float f = 1 - k / 6f;
				m.dot(x + k * 0.7f, y - k * 1.1f, z, 0.32f * f, alpha(k == 0 ? 0xFFFFFFFF : 0xFFB8C6FF, f * (1 - life * 0.5f)), true);
			}
		}
		// zwei kleine Monde kreisen
		for (int i = 0; i < 2; i++) {
			double a = t * (i == 0 ? 0.03 : -0.022) + i * Math.PI;
			float x = (float) Math.cos(a) * 11, z = (float) Math.sin(a) * 11;
			m.dot(x, 2 + i * 6, z, 0.9f - i * 0.25f, i == 0 ? 0xFFF4F0D8 : 0xFF9FB4FF, true);
		}
	}

	/** Schleim-Freund: huepft, wird beim Landen platt, hat einen dunklen Kern und blinzelt. */
	private static void slimePet(PoseStack pose, Sink sink, float t, int light) {
		float ph = (t * 0.09f) % 1f;
		boolean real = !Float.isNaN(petStep);
		float jump = real ? 0 : ph < 0.6f ? (float) Math.sin(ph / 0.6f * Math.PI) : 0;
		float land = real ? 0.12f * (0.5f + 0.5f * wave(t, 0.1f)) : ph >= 0.6f ? (float) Math.sin((ph - 0.6f) / 0.4f * Math.PI) : 0;
		float squash = 1 - land * 0.28f + jump * 0.12f;
		pose.pushPose();
		pose.translate(0, -jump * 3.2f * PX, 0);
		pose.scale(1f / (float) Math.sqrt(squash), squash, 1f / (float) Math.sqrt(squash));
		Mesh m = new Mesh(light);
		m.add(-2.6f, -5.2f, -2.6f, 2.6f, 0, 2.6f, 0x9A62D84A);              // durchsichtige Huelle
		m.add(-1.4f, -3.4f, -1.4f, 1.4f, -1f, 1.4f, 0xFF2F8A24);            // Kern
		if (blink(t, 4)) {
			m.add(-1.6f, -3.6f, -2.65f, -0.5f, -3.3f, -2.6f, 0xFF143A10);
			m.add(0.5f, -3.6f, -2.65f, 1.6f, -3.3f, -2.6f, 0xFF143A10);
		} else {
			m.add(-1.6f, -4.1f, -2.65f, -0.6f, -3f, -2.6f, 0xFF143A10);
			m.add(0.6f, -4.1f, -2.65f, 1.6f, -3f, -2.6f, 0xFF143A10);
		}
		m.add(-0.5f, -1.9f, -2.65f, 0.5f, -1.5f, -2.6f, 0xFF143A10);          // Mund
		m.submit(sink, pose);
		pose.popPose();
	}

	/** Glutdrache: kreist um dich, schlaegt kraeftig mit den Fluegeln, Glut faellt herab, ab und zu Feuer. */
	private static void emberDragon(PoseStack pose, Sink sink, float t, int light) {
		double a = t * 0.035;
		pose.pushPose();
		pose.translate((float) Math.cos(a) * 9 * PX, (float) Math.sin(t * 0.07f) * 1.5f * PX, (float) Math.sin(a) * 9 * PX);
		pose.mulPose(Axis.YP.rotation((float) (-a)));
		pose.mulPose(Axis.ZP.rotationDegrees(-18)); // in die Kurve legen
		Mesh m = new Mesh(light);
		int red = 0xFFB0281E, dark = 0xFF6A1410, belly = 0xFFFFB04A;
		m.add(-1.2f, -2.4f, -2.8f, 1.2f, -0.2f, 2.4f, red);
		m.add(-0.9f, -0.6f, -2.4f, 0.9f, 0, 2f, belly);
		m.add(-1f, -3.6f, -5.2f, 1f, -1.6f, -2.8f, red);                    // Kopf
		m.add(-0.6f, -2.7f, -6.4f, 0.6f, -1.8f, -5.2f, dark);               // Schnauze
		m.add(-0.9f, -4.6f, -3.6f, -0.5f, -3.6f, -3f, 0xFF2A0C08);           // Hoerner
		m.add(0.5f, -4.6f, -3.6f, 0.9f, -3.6f, -3f, 0xFF2A0C08);
		m.glow(-1.05f, -3.2f, -5.25f, -0.55f, -2.8f, -5.15f, 0xFFFFE070);    // Augen
		m.glow(0.55f, -3.2f, -5.25f, 1.05f, -2.8f, -5.15f, 0xFFFFE070);
		for (int i = 0; i < 4; i++) {                                         // Rueckenzacken
			m.add(-0.25f, -3.1f, -2 + i * 1.2f, 0.25f, -2.4f, -1.4f + i * 1.2f, dark);
		}
		float puff = (t % 80) / 80f;
		if (puff < 0.22f) {
			for (int k = 0; k < 4; k++) {
				float d = puff * 18 + k * 0.9f;
				m.glow(-0.35f - k * 0.15f, -2.6f - k * 0.1f, -6.6f - d, 0.35f + k * 0.15f, -1.9f + k * 0.1f, -6f - d,
						mix(0xFFFFF0A0, 0xFFFF3A0A, k / 3f + puff * 2));
			}
		}
		for (int i = 0; i < 3; i++) {                                         // Glut faellt herab
			float life = (t * 0.03f + i / 3f) % 1f;
			m.dot((rnd(i + (int) (t * 0.03f)) - 0.5f) * 3, life * 7, 1 + (rnd(i * 5) - 0.5f) * 2, 0.15f, alpha(0xFFFF8A2A, 1 - life), true);
		}
		m.submit(sink, pose);
		// Schwanz
		pose.pushPose();
		pose.translate(0, -1.3f * PX, 2.4f * PX);
		for (int i = 0; i < 4; i++) {
			pose.mulPose(Axis.YP.rotationDegrees(16 * wave(t * 0.15f - i * 0.6f, 1f)));
			pose.mulPose(Axis.XP.rotationDegrees(6));
			new Mesh(light).add(-0.45f + i * 0.08f, -0.4f, 0, 0.45f - i * 0.08f, 0.4f, 1.3f, i == 3 ? dark : red).submit(sink, pose);
			pose.translate(0, 0, 1.2f * PX);
		}
		pose.popPose();
		// Fluegel: kraeftiger Abschlag, langsames Hochziehen
		float ph = t * 0.32f;
		float flap = (float) Math.sin(ph + 0.45f * Math.sin(ph));
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.2f * PX, -2.2f * PX, -0.6f * PX);
			pose.mulPose(Axis.ZP.rotationDegrees(s * (-10 + flap * 40)));
			pose.scale(s, 1, 1);
			Mesh w = new Mesh(light);
			w.add(0, -0.25f, -0.3f, 5.5f, 0.15f, 0.3f, dark);               // Knochen
			w.add(0, -0.15f, 0.3f, 5f, 0.1f, 2.6f, 0xD8D0402A);              // Haut
			w.add(5f, -0.15f, 0.3f, 6.2f, 0.1f, 1.4f, 0xD8D0402A);
			w.submit(sink, pose);
			pose.popPose();
		}
		pose.popPose();
	}

	/** Kleiner Mond: Sichel mit schlaefrigem Gesicht, dreht sich langsam, Sterne kreisen. */
	private static void moonPet(PoseStack pose, Sink sink, float t) {
		pose.pushPose();
		pose.mulPose(Axis.ZP.rotationDegrees(12 * wave(t, 0.03f)));
		Mesh m = new Mesh(FULL_BRIGHT);
		int moon = 0xFFF4EFCF, shade = 0xFFD8D0A8;
		// Sichel aus Bloecken (Kreis minus versetzter Kreis)
		for (int y = -6; y <= 6; y++) {
			for (int x = -6; x <= 6; x++) {
				float d = (float) Math.hypot(x, y);
				float cut = (float) Math.hypot(x - 3.2f, y + 1.2f);
				if (d <= 6 && cut > 4.6f) {
					m.add(x * 0.5f - 0.25f, y * 0.5f - 4.25f, -0.6f, x * 0.5f + 0.25f, y * 0.5f - 3.75f, 0.6f, d > 4.8f ? shade : moon);
				}
			}
		}
		boolean sleep = (t % 160) < 120;
		if (sleep) { // geschlossene Augen + Zzz
			m.add(-1.9f, -4.6f, -0.65f, -1.1f, -4.4f, -0.6f, 0xFF6A6250);
			float z = (t % 40) / 40f;
			m.dot(1.5f + z * 2, -7 - z * 4, 0, 0.25f, alpha(0xFF9FB4FF, 1 - z), true);
		} else {
			m.add(-1.9f, -4.8f, -0.65f, -1.3f, -4.2f, -0.6f, 0xFF3A3428);
		}
		m.add(-1.6f, -3.2f, -0.65f, -0.9f, -3f, -0.6f, 0xFFE89A9A);          // Waengchen
		for (int i = 0; i < 3; i++) {
			double a = t * 0.06 + i * Math.PI * 2 / 3;
			float tw = 0.5f + 0.5f * wave(t * 0.3f + i, 1f);
			m.dot((float) Math.cos(a) * 4.5f, -4 + (float) Math.sin(a) * 1.2f, (float) Math.sin(a) * 4.5f, 0.2f + tw * 0.15f, 0xFFFFFFFF, true);
		}
		m.submit(sink, pose);
		pose.popPose();
	}

	// ---- Haustiere (fliegen neben dir, laufen mit oder sitzen auf der Schulter) ----

	/** Haustiere, die nicht laufen koennen: sie schweben im Lauf-Modus knapp ueber dem Boden. */
	static final java.util.Set<String> FLOATERS = java.util.Set.of("ghost", "bee", "spirit", "jellyfish", "ufo", "morpho",
			"paper_crane", "moon_pet", "planet_pet", "drone_pet");

	private static void pet(String id, int mode, PoseStack pose, Sink sink, float t, float walk, int light) {
		if (mode == PET_SHOULDER) {
			if (CosmeticsPlus.shoulderPet(id, pose, sink, t, walk, light)) {
				return;
			}
			// auf der rechten Schulter: kleiner, federt beim Laufen, lehnt sich gegen den Wind
			float hop = Math.max(0, (float) Math.sin(t * 0.66f)) * walk * 0.6f;
			boolean floats = FLOATERS.contains(id);
			pose.translate((floats ? -7.6f : -6f) * PX, (floats ? -1.2f + wave(t, 0.12f) * 0.4f : -0.1f - hop) * PX, 0.2f * PX);
			pose.mulPose(Axis.ZP.rotationDegrees(lim(motion.petX * 0.8f, 12)));
			pose.mulPose(Axis.XP.rotationDegrees(lim(motion.windZ * 2f, 14)));
			pose.scale(0.72f, 0.72f, 0.72f);
		} else if (mode == PET_WALK) {
			// laeuft neben dir auf dem Boden, zieht nach und schaut in die Laufrichtung
			float speed = Math.min(1, walk * 1.4f);
			boolean floats = FLOATERS.contains(id);
			float step = t * 0.62f;
			float hop = floats ? 1.5f + wave(t, 0.12f) * 0.6f : Math.abs((float) Math.sin(step)) * 2.2f * speed;
			// steht: setzt sich und huepft ab und zu vor Freude
			float idle = t % 170;
			if (!floats && speed < 0.05f && idle < 24) {
				hop += (float) Math.abs(Math.sin(idle / 24f * Math.PI * 2)) * 2.4f;
			}
			pose.translate((-13 + motion.petX * 0.9f) * PX, (24 - hop + Math.max(0, motion.petY) * 0.8f) * PX, (3 + motion.petZ * 1.1f) * PX);
			pose.mulPose(Axis.YP.rotationDegrees(lim(motion.windX * 14, 60) + wave(t, 0.035f) * 28 * (1 - speed)));
			if (!floats) {
				pose.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(step) * 7 * speed)); // watschelt
				pose.mulPose(Axis.XP.rotationDegrees((float) Math.cos(step * 2) * 5 * speed));
				// beim Aufkommen kurz breiter
				float sq = 1 - 0.10f * speed * Math.max(0, 1 - hop);
				pose.scale(1.12f / (float) Math.sqrt(sq), 1.12f * sq, 1.12f / (float) Math.sqrt(sq));
			}
		} else {
			float bob = wave(t, 0.12f) * 1.2f;
			// fliegt mit Traegheit hinterher, schaut in die Flugrichtung und legt sich in die Kurve
			pose.translate((-11 + motion.petX) * PX, (-5 + bob + motion.petY) * PX, (2 + motion.petZ) * PX);
			float calm = 1 - Math.min(1, Math.abs(motion.windZ) * 0.3f);
			pose.mulPose(Axis.YP.rotationDegrees(lim(motion.windX * 12, 50) + wave(t, 0.05f) * 15 * calm));
			pose.mulPose(Axis.ZP.rotationDegrees(lim(motion.petX * 2.2f, 28)));
			pose.mulPose(Axis.XP.rotationDegrees(lim(motion.windZ * 3 + motion.windY * 2, 22)));
		}
		petModel(id, pose, sink, t, light);
	}

	/** Schrittphase und Tempo (0..1) des Haustiers, das gerade in der Welt gezeichnet wird; NaN = Vorschau im Menue. */
	private static float petStep = Float.NaN, petMove;

	static float petStep(float t) {
		return Float.isNaN(petStep) ? t * 0.62f : petStep;
	}

	private static float petMove() {
		return Float.isNaN(petStep) ? 0.35f : petMove;
	}

	/** Licht und Ausrichtung fuer alles, was frei in der Welt steht. */
	static void world(PoseStack pose, int light, Motion mo) {
		baseMirror = false;
		org.joml.Vector3f up = pose.last().normal().transform(new org.joml.Vector3f(0, 1, 0));
		upward = new float[]{up.x, up.y, up.z};
		motion = mo;
		mo.advance();
	}

	static void worldPet(String id, PoseStack pose, Sink sink, float t, int light, float step, float move) {
		petStep = step;
		petMove = move;
		try {
			petModel(id, pose, sink, t, light);
		} finally {
			petStep = Float.NaN;
		}
	}

	/** Pfote oder Fuss: hebt sich im Schritt und setzt vorn wieder auf. */
	private static void paw(Mesh m, float x0, float z0, float x1, float z1, float h, int color, float t, float phase) {
		float a = petStep(t) + phase, k = petMove(), up = Math.max(0, (float) Math.sin(a)) * 0.9f * k, z = (float) Math.cos(a) * 0.9f * k;
		m.add(x0, -h - up, z0 + z, x1, -up, z1 + z, color);
	}

	private static void petModel(String id, PoseStack pose, Sink sink, float t, int light) {
		if (CosmeticsPlus.standingPet(id, pose, sink, t, light) || CosmeticsNova.pet(id, motion, pose, sink, t, light)) {
			return;
		}
		switch (id) {
			case "ghost" -> ghost(pose, sink, t, light);
			case "dragonling" -> dragonling(pose, sink, t, light);
			case "bee" -> bee(pose, sink, t, light);
			case "spirit" -> spirit(pose, sink, t);
			case "penguin" -> penguin(pose, sink, t, light);
			case "owl" -> owl(pose, sink, t, light);
			case "jellyfish" -> jellyfish(pose, sink, t);
			case "ufo" -> ufo(pose, sink, t, light);
			case "morpho" -> morphoPet(pose, sink, t, light);
			case "sakura_fox" -> fox(pose, sink, t, light);
			case "void_cat" -> voidCat(pose, sink, t, light);
			case "panda" -> panda(pose, sink, t, light);
			case "reindeer" -> CosmeticsXmas.reindeer(pose, sink, t, light);
			case "paper_crane" -> CosmeticsGlass.crane(pose, sink, t, light);
			case "slime_pet" -> slimePet(pose, sink, t, light);
			case "ember_dragon" -> emberDragon(pose, sink, t, light);
			case "moon_pet" -> moonPet(pose, sink, t);
			default -> cube(pose, sink, t, light);
		}
	}

	private static float lim(float x, float m) {
		return Math.max(-m, Math.min(m, x));
	}

	private static void eyes(Mesh m, float y, float z, float spread, int white, int pupil) {
		for (int s = -1; s <= 1; s += 2) {
			float x = s * spread;
			m.add(x - 0.6f, y, z - 0.1f, x + 0.6f, y + 1.2f, z, white);
			m.add(x - 0.3f + s * 0.1f, y + 0.4f, z - 0.2f, x + 0.3f + s * 0.1f, y + 1.1f, z - 0.1f, pupil);
		}
	}

	/** Blinzeln: kurz geschlossen (true) etwa alle 4 Sekunden. */
	private static boolean blink(float t, int seed) {
		return (t + seed * 13) % 80 < 3;
	}

	private static void cube(PoseStack pose, Sink sink, float t, int light) {
		// huepft: beim Landen breit gedrueckt, in der Luft gestreckt
		boolean real = !Float.isNaN(petStep);
		float hop = real ? 0 : Math.abs(wave(t, 0.2f));
		float squash = real ? 1 + 0.03f * wave(t, 0.1f) : 0.82f + 0.3f * hop;
		pose.pushPose();
		pose.translate(0, -hop * 2.5f * PX, 0);
		pose.scale(1f / (float) Math.sqrt(squash), squash, 1f / (float) Math.sqrt(squash));
		Mesh m = new Mesh(light);
		m.add(-2.5f, -5, -2.5f, 2.5f, 0, 2.5f, 0xD09B59FF);
		m.add(-1.5f, -4, -1.5f, 1.5f, -1, 1.5f, 0xFF6E2FD6);
		if (blink(t, 1)) {
			m.add(-1.8f, -3.2f, -2.6f, -0.6f, -2.9f, -2.5f, 0xFF15121F);
			m.add(0.6f, -3.2f, -2.6f, 1.8f, -2.9f, -2.5f, 0xFF15121F);
		} else {
			eyes(m, -3.6f, -2.5f, 1.2f, 0xFFFFFFFF, 0xFF15121F);
		}
		m.submit(sink, pose);
		pose.popPose();
	}

	private static void ghost(PoseStack pose, Sink sink, float t, int light) {
		Mesh m = new Mesh(light);
		int body = 0xD8F2F6FF;
		m.add(-2, -6, -2, 2, -1, 2, body);
		m.add(-1.6f, -6.6f, -1.6f, 1.6f, -6, 1.6f, body);
		for (int i = 0; i < 4; i++) {
			float x = -2 + i;
			float len = 1 + 0.8f * (0.5f + 0.5f * wave(t * 0.25f + i * 1.3f, 1f));
			m.add(x, -1, -2, x + 1, -1 + len, 2, body);
		}
		boolean closed = blink(t, 2);
		m.add(-1.4f, closed ? -4f : -4.6f, -2.1f, -0.6f, -3.4f, -2f, 0xFF1A1A24);
		m.add(0.6f, closed ? -4f : -4.6f, -2.1f, 1.4f, -3.4f, -2f, 0xFF1A1A24);
		float mouth = 0.3f + 0.3f * Math.abs(wave(t, 0.07f));
		m.add(-0.4f, -2.8f, -2.1f, 0.4f, -2.8f + mouth * 1.2f, -2f, 0xFF1A1A24);
		m.submit(sink, pose);
	}

	private static void dragonling(PoseStack pose, Sink sink, float t, int light) {
		Mesh m = new Mesh(light);
		int green = 0xFF3FA34D;
		m.add(-1.3f, -3, -2.5f, 1.3f, -0.5f, 2.5f, green);
		m.add(-1.2f, -4.2f, -5, 1.2f, -1.8f, -2.5f, green);
		m.add(-0.7f, -3.2f, -6.2f, 0.7f, -2.1f, -5, 0xFF358C41);
		m.add(-1.3f, -3.9f, -5.05f, -0.5f, -3.3f, -4.95f, 0xFFFFD54A);
		m.add(0.5f, -3.9f, -5.05f, 1.3f, -3.3f, -4.95f, 0xFFFFD54A);
		m.add(-0.5f, -4.8f, -4, -0.1f, -4.2f, -3.4f, 0xFFE8E1C8);
		m.add(0.1f, -4.8f, -4, 0.5f, -4.2f, -3.4f, 0xFFE8E1C8);
		m.add(-0.6f, -3.4f, -1.5f, 0.6f, -3, 1.5f, 0xFF2F7F3A); // Rueckenkamm
		// ab und zu ein kleiner Feuerhauch
		float puff = (t % 60) / 60f;
		if (puff < 0.25f) {
			float d = puff * 16;
			m.glow(-0.4f, -2.9f, -6.6f - d, 0.4f, -2.3f, -6.0f - d, mix(0xFFFFD43A, 0xFFFF5A1A, puff * 4));
		}
		m.submit(sink, pose);
		// Schwanz schwingt
		pose.pushPose();
		pose.translate(0, -1.4f * PX, 2.5f * PX);
		pose.mulPose(Axis.YP.rotationDegrees(20 * wave(t, 0.15f)));
		new Mesh(light).add(-0.5f, -0.4f, 0, 0.5f, 0.4f, 3, green).add(-0.3f, -0.6f, 3, 0.3f, 0.2f, 4, 0xFF2F7F3A).submit(sink, pose);
		pose.popPose();
		float flap = wave(t, 0.45f) * 35;
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.3f * PX, -2.8f * PX, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(s * (-20 + flap)));
			pose.scale(s, 1, 1);
			new Mesh(light).add(0, -0.2f, -1.5f, 4.5f, 0.2f, 1.5f, 0xD0C8452F).add(4.5f, -0.2f, -1, 5.5f, 0.2f, 0.5f, 0xD0C8452F)
					.submit(sink, pose);
			pose.popPose();
		}
	}

	private static void bee(PoseStack pose, Sink sink, float t, int light) {
		pose.pushPose();
		pose.translate(wave(t, 0.37f) * 0.8f * PX, wave(t, 0.53f) * 0.5f * PX, 0); // brummt hin und her
		Mesh m = new Mesh(light);
		for (int i = 0; i < 4; i++) {
			m.add(-1.5f, -3.5f, -2 + i, 1.5f, -0.5f, -1 + i, i % 2 == 0 ? 0xFFF2C12E : 0xFF2A2420);
		}
		m.add(-1.2f, -3.2f, -3, 1.2f, -0.8f, -2, 0xFF2A2420);
		eyes(m, -2.9f, -3, 0.6f, 0xFF7FE8FF, 0xFF0F3A4A);
		m.add(-0.6f, -4.6f, -2.8f, -0.4f, -3.2f, -2.6f, 0xFF2A2420); // Fuehler
		m.add(0.4f, -4.6f, -2.8f, 0.6f, -3.2f, -2.6f, 0xFF2A2420);
		m.glow(-0.2f, -2.2f, 2, 0.2f, -1.8f, 2.8f, 0xFFFF5A3A);
		m.submit(sink, pose);
		float flap = wave(t, 1.6f) * 40;
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 0.6f * PX, -3.5f * PX, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(s * (-30 + flap)));
			pose.scale(s, 1, 1);
			new Mesh(light).add(0, -0.1f, -0.8f, 3, 0.1f, 1.2f, 0xA0E8F4FF).submit(sink, pose);
			pose.popPose();
		}
		pose.popPose();
	}

	private static void spirit(PoseStack pose, Sink sink, float t) {
		Mesh m = new Mesh(FULL_BRIGHT);
		float pulse = 0.5f + 0.5f * wave(t, 0.2f);
		float r = 1.2f + 0.3f * pulse;
		m.glow(-r, -3 - r, -r, r, -3 + r, r, mix(0xFFFF6A1A, 0xFFFFC43A, pulse));
		m.glow(-0.6f, -3.6f, -0.6f, 0.6f, -2.4f, 0.6f, 0xFFFFF4C8);
		for (int i = 0; i < 6; i++) {
			double a = t * 0.15 + i * Math.PI / 3;
			float x = (float) Math.cos(a) * 3.2f;
			float z = (float) Math.sin(a) * 3.2f;
			float y = -3 + (float) Math.sin(a * 2) * 1.2f;
			m.glow(x - 0.4f, y - 0.4f, z - 0.4f, x + 0.4f, y + 0.4f, z + 0.4f, 0xFFFFB13A);
		}
		for (int i = 0; i < 3; i++) { // aufsteigende Funken
			float life = (t * 0.05f + i / 3f) % 1f;
			m.glow(-0.25f + (rnd(i + (int) (t * 0.05f)) - 0.5f) * 2, -5 - life * 5, -0.25f, 0.25f, -4.5f - life * 5, 0.25f,
					alpha(0xFFFFD43A, 1 - life));
		}
		m.submit(sink, pose);
	}

	private static void penguin(PoseStack pose, Sink sink, float t, int light) {
		pose.pushPose();
		pose.mulPose(Axis.ZP.rotationDegrees(3 + 7 * petMove() * (float) Math.sin(petStep(t)))); // watscheln
		Mesh m = new Mesh(light);
		m.add(-1.8f, -5.5f, -1.5f, 1.8f, -0.5f, 1.5f, 0xFF1C1E26);
		m.add(-1.3f, -4.6f, -1.6f, 1.3f, -0.8f, -1.5f, 0xFFF2F4F8);
		m.add(-0.4f, -4.4f, -2.4f, 0.4f, -3.9f, -1.5f, 0xFFF2A030);
		paw(m, -1.2f, -1.6f, -0.2f, -0.2f, 0.5f, 0xFFF2A030, t, 0);
		paw(m, 0.2f, -1.6f, 1.2f, -0.2f, 0.5f, 0xFFF2A030, t, (float) Math.PI);
		boolean closed = blink(t, 3);
		m.add(-1.1f, closed ? -4.9f : -5.2f, -1.6f, -0.5f, -4.7f, -1.55f, 0xFF0A0A10);
		m.add(0.5f, closed ? -4.9f : -5.2f, -1.6f, 1.1f, -4.7f, -1.55f, 0xFF0A0A10);
		m.submit(sink, pose);
		float flap = 20 + 15 * wave(t, 0.4f);
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.8f * PX, -4.5f * PX, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(s * -flap));
			pose.scale(s, 1, 1);
			new Mesh(light).add(0, 0, -0.8f, 0.4f, 3.2f, 0.8f, 0xFF1C1E26).submit(sink, pose);
			pose.popPose();
		}
		pose.popPose();
	}

	private static void owl(PoseStack pose, Sink sink, float t, int light) {
		Mesh m = new Mesh(light);
		int brown = 0xFF7A5434;
		m.add(-1.8f, -4.5f, -1.5f, 1.8f, -0.3f, 1.5f, brown);
		m.add(-1.3f, -3.4f, -1.6f, 1.3f, -0.6f, -1.5f, 0xFFD8C098);
		paw(m, -0.9f, -0.8f, -0.3f, 0.2f, 0.3f, 0xFFE0A030, t, 0);
		paw(m, 0.3f, -0.8f, 0.9f, 0.2f, 0.3f, 0xFFE0A030, t, (float) Math.PI);
		m.submit(sink, pose);
		// Kopf dreht sich ab und zu zur Seite
		pose.pushPose();
		pose.translate(0, -4.5f * PX, 0);
		float look = smooth(Math.max(0, wave(t * 0.03f, 1f) - 0.3f) * 1.6f) * 70 * Math.signum(wave(t * 0.011f, 1f));
		pose.mulPose(Axis.YP.rotationDegrees(look));
		Mesh h = new Mesh(light);
		h.add(-2, -3.2f, -1.8f, 2, 0, 1.8f, brown);
		h.add(-2, -4, -0.6f, -1.2f, -3.2f, 0.6f, brown); // Federohren
		h.add(1.2f, -4, -0.6f, 2, -3.2f, 0.6f, brown);
		boolean closed = blink(t, 4);
		for (int s = -1; s <= 1; s += 2) {
			float x = s * 0.95f;
			h.add(x - 0.8f, -2.6f, -1.9f, x + 0.8f, -1, -1.8f, closed ? brown : 0xFFFFD54A);
			if (!closed) {
				h.add(x - 0.35f, -2.2f, -2f, x + 0.35f, -1.4f, -1.9f, 0xFF101014);
			}
		}
		h.add(-0.3f, -1.4f, -2.1f, 0.3f, -0.6f, -1.8f, 0xFFE0A030);
		h.submit(sink, pose);
		pose.popPose();
	}

	private static void jellyfish(PoseStack pose, Sink sink, float t) {
		float pulse = 0.5f + 0.5f * wave(t, 0.18f);
		pose.pushPose();
		pose.translate(0, -pulse * 0.8f * PX, 0);
		Mesh m = new Mesh(FULL_BRIGHT);
		float w = 2.2f + 0.4f * pulse;
		int dome = mix(0xA0E070FF, 0xC0FF9AE8, pulse);
		m.glow(-w, -6, -w, w, -4, w, dome);
		m.glow(-w + 0.7f, -6.8f, -w + 0.7f, w - 0.7f, -6, w - 0.7f, dome);
		m.glow(-0.8f, -5.6f, -0.8f, 0.8f, -4.4f, 0.8f, 0xE0FFFFFF);
		for (int i = 0; i < 5; i++) { // Tentakel
			double a = i * Math.PI * 2 / 5;
			float tx = (float) Math.cos(a) * 1.3f, tz = (float) Math.sin(a) * 1.3f;
			for (int seg = 0; seg < 5; seg++) {
				float sway = wave(t * 0.2f - seg * 0.6f + i, 1f) * 0.25f * seg;
				m.glow(tx - 0.2f + sway, -4 + seg * 1.1f, tz - 0.2f, tx + 0.2f + sway, -3 + seg * 1.1f, tz + 0.2f,
						alpha(dome, 1f - seg * 0.15f));
			}
		}
		m.submit(sink, pose);
		pose.popPose();
	}

	private static void ufo(PoseStack pose, Sink sink, float t, int light) {
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(t * 4));
		pose.mulPose(Axis.ZP.rotationDegrees(5 * wave(t, 0.1f)));
		Mesh m = new Mesh(light);
		m.add(-3.5f, -2.2f, -3.5f, 3.5f, -1.4f, 3.5f, 0xFFA8B0C0);
		m.add(-2.6f, -1.4f, -2.6f, 2.6f, -0.8f, 2.6f, 0xFF7A8292);
		m.glow(-1.5f, -3.6f, -1.5f, 1.5f, -2.2f, 1.5f, 0xB060E8FF);
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4;
			float x = (float) Math.cos(a) * 3.2f, z = (float) Math.sin(a) * 3.2f;
			boolean on = ((int) (t / 4) + i) % 4 == 0;
			m.dot(x, -1.8f, z, 0.35f, on ? 0xFFFFE45C : 0xFF505868, on);
		}
		// Traktorstrahl ab und zu
		if ((t % 100) < 30) {
			float k = (float) Math.sin((t % 100) / 30f * Math.PI);
			m.glow(-1.2f * k, -0.8f, -1.2f * k, 1.2f * k, 5f, 1.2f * k, alpha(0x60FFF0A0, k));
		}
		m.submit(sink, pose);
		pose.popPose();
	}
	/** Morpho: grosser blauer Schmetterling, der neben dir flattert. */
	private static void morphoPet(PoseStack pose, Sink sink, float t, int light) {
		new Mesh(light).add(-0.4f, -4.5f, -1.8f, 0.4f, -3.7f, 2.2f, 0xFF101626).submit(sink, pose);
		float flap = 15 + 50 * Math.abs(wave(t, 0.35f));
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 0.4f * PX, -4.1f * PX, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(s * -flap));
			pose.scale(s, 1, 1);
			Mesh m = new Mesh(light);
			for (float x = 0; x < 4.5f; x += 0.5f) {
				for (float z = -2.5f; z < 3.5f; z += 0.5f) {
					float up = sq((x - 2.2f) / 2.3f) + sq((z + 0.6f) / 2f);
					float lo = sq((x - 1.6f) / 1.6f) + sq((z - 2f) / 1.4f);
					if (up > 1 && lo > 1) {
						continue;
					}
					float e = Math.min(up, lo);
					int c = e > 0.75f ? 0xF0101626 : mix(0xF02FA8FF, 0xF08CE8FF, 1 - e);
					m.glow(x, -0.12f, z, x + 0.5f, 0.12f, z + 0.5f, c);
				}
			}
			m.submit(sink, pose);
			pose.popPose();
		}
	}

	/** Sakura-Fuchs: kleiner sitzender Fuchs mit wedelndem, rosa beschwanzten Schweif. */
	private static void fox(PoseStack pose, Sink sink, float t, int light) {
		Mesh m = new Mesh(light);
		int fur = 0xFFFBD9E6, pink = 0xFFF06A9E;
		m.add(-1.4f, -3.2f, -1.2f, 1.4f, -0.4f, 2f, fur);                  // Koerper
		m.add(-1.5f, -5.6f, -2.6f, 1.5f, -3f, 0f, fur);                    // Kopf
		m.add(-0.7f, -4.4f, -3.6f, 0.7f, -3.4f, -2.6f, 0xFFFFFFFF);        // Schnauze
		m.add(-0.25f, -4.3f, -3.7f, 0.25f, -3.9f, -3.55f, 0xFF2A1A20);     // Nase
		m.add(-1.5f, -6.8f, -1.6f, -0.6f, -5.6f, -0.8f, fur);               // Ohren
		m.add(0.6f, -6.8f, -1.6f, 1.5f, -5.6f, -0.8f, fur);
		m.add(-1.3f, -6.6f, -1.65f, -0.8f, -5.8f, -1.55f, pink);
		m.add(0.8f, -6.6f, -1.65f, 1.3f, -5.8f, -1.55f, pink);
		boolean closed = blink(t, 6);
		m.add(-1.1f, closed ? -4.7f : -4.9f, -2.65f, -0.5f, -4.5f, -2.6f, 0xFF2A1A20);
		m.add(0.5f, closed ? -4.7f : -4.9f, -2.65f, 1.1f, -4.5f, -2.6f, 0xFF2A1A20);
		for (int i = 0; i < 4; i++) { // Pfoten, ueber Kreuz
			float x = i % 2 == 0 ? -1.2f : 0.3f, z = i < 2 ? -1f : 0.9f;
			paw(m, x, z, x + 0.9f, z + 0.9f, 0.7f, fur, t, i == 0 || i == 3 ? 0 : (float) Math.PI);
		}
		m.add(-0.5f, -6f, -2.65f, 0.5f, -5.7f, -2.6f, pink);               // kleine Bluete auf der Stirn
		m.submit(sink, pose);
		pose.pushPose();
		pose.translate(0, -1f * PX, 2f * PX);
		for (int i = 0; i < 4; i++) {
			pose.mulPose(Axis.YP.rotationDegrees(12 * wave(t * 0.15f - i * 0.5f, 1f)));
			pose.mulPose(Axis.XP.rotationDegrees(-14));
			float w = 0.9f + (i == 2 ? 0.3f : 0);
			new Mesh(light).add(-w, -w, 0, w, w, 1.4f, i == 3 ? pink : fur).submit(sink, pose);
			pose.translate(0, 0, 1.3f * PX);
		}
		pose.popPose();
	}

	/** Panda: sitzt auf dem Po, Beine nach vorn gestreckt, und knabbert an einem Bambus. */
	private static void panda(PoseStack pose, Sink sink, float t, int light) {
		int white = 0xFFF2F2EE, black = 0xFF1E1E22, green = 0xFF6FBF3A, pad = 0xFF3A3436;
		Mesh m = new Mesh(light);
		if (!Float.isNaN(petStep) && petMove > 0.08f) {
			float bob = 0.3f * Math.abs((float) Math.sin(petStep)) * petMove;
			for (int i = 0; i < 4; i++) {
				float x = i % 2 == 0 ? -2f : 0.5f, z = i < 2 ? -1.8f : 1.6f;
				paw(m, x, z, x + 1.5f, z + 1.5f, 2.2f, black, t, i == 0 || i == 3 ? 0 : (float) Math.PI);
			}
			m.add(-2.1f, -4.8f - bob, -2.2f, 2.1f, -1.8f - bob, 3.4f, white);
			m.add(-2.2f, -4.9f - bob, -2.0f, 2.2f, -1.7f - bob, -0.4f, black);
			m.add(-2.1f, -7.2f - bob, -5.2f, 2.1f, -3.8f - bob, -2.0f, white);
			m.add(-2.4f, -8.0f - bob, -3.9f, -1.3f, -6.9f - bob, -3.0f, black);
			m.add(1.3f, -8.0f - bob, -3.9f, 2.4f, -6.9f - bob, -3.0f, black);
			m.add(-1.6f, -6.2f - bob, -5.25f, -0.5f, -5.1f - bob, -5.2f, black);
			m.add(0.5f, -6.2f - bob, -5.25f, 1.6f, -5.1f - bob, -5.2f, black);
			if (!blink(t, 9)) {
				m.add(-1.2f, -5.9f - bob, -5.3f, -0.8f, -5.5f - bob, -5.25f, 0xFFFFFFFF);
				m.add(0.8f, -5.9f - bob, -5.3f, 1.2f, -5.5f - bob, -5.25f, 0xFFFFFFFF);
			}
			m.add(-0.9f, -4.9f - bob, -5.8f, 0.9f, -3.9f - bob, -5.2f, white);
			m.add(-0.35f, -4.9f - bob, -5.9f, 0.35f, -4.5f - bob, -5.75f, black);
			m.submit(sink, pose);
			return;
		}
		m.add(-2.3f, -1.8f, -1.2f, 2.3f, 0f, 2.4f, white);                 // Po (breit auf dem Boden)
		m.add(-2.0f, -4.6f, -0.6f, 2.0f, -1.6f, 2.2f, white);              // Bauch, aufrecht
		m.add(-2.1f, -4.8f, -0.7f, 2.1f, -3.7f, 2.3f, black);              // schwarzes Band ueber den Schultern
		m.add(-2.1f, -1.3f, -3.4f, -0.7f, 0f, -1.1f, black);               // Beine nach vorn gestreckt
		m.add(0.7f, -1.3f, -3.4f, 2.1f, 0f, -1.1f, black);
		m.add(-1.9f, -1.1f, -3.45f, -0.9f, -0.2f, -3.4f, pad);             // Fusssohlen
		m.add(0.9f, -1.1f, -3.45f, 1.9f, -0.2f, -3.4f, pad);
		m.add(-2.2f, -8.2f, -1.9f, 2.2f, -4.6f, 1.5f, white);              // Kopf
		m.add(-2.4f, -9.0f, -0.6f, -1.3f, -7.9f, 0.4f, black);             // Ohren
		m.add(1.3f, -9.0f, -0.6f, 2.4f, -7.9f, 0.4f, black);
		m.add(-1.7f, -7.0f, -1.95f, -0.5f, -5.8f, -1.9f, black);           // Augenflecken
		m.add(0.5f, -7.0f, -1.95f, 1.7f, -5.8f, -1.9f, black);
		if (!blink(t, 9)) {
			m.add(-1.2f, -6.7f, -2.0f, -0.8f, -6.3f, -1.95f, 0xFFFFFFFF);  // Augen
			m.add(0.8f, -6.7f, -2.0f, 1.2f, -6.3f, -1.95f, 0xFFFFFFFF);
		}
		m.add(-0.9f, -5.7f, -2.5f, 0.9f, -4.7f, -1.9f, white);             // Schnauze
		m.add(-0.35f, -5.7f, -2.6f, 0.35f, -5.3f, -2.45f, black);          // Nase
		m.submit(sink, pose);
		// Arme halten den Bambus vor den Mund, kauen = auf und ab
		float chew = Math.max(0, wave(t, 0.25f)) * 0.6f;
		pose.pushPose();
		pose.translate(0, -chew * PX, 0);
		Mesh b = new Mesh(light);
		b.add(-2.2f, -4.4f, -2.0f, -1.0f, -3.2f, 0.2f, black);             // Arme
		b.add(1.0f, -4.4f, -2.0f, 2.2f, -3.2f, 0.2f, black);
		b.add(-1.0f, -4.0f, -3.0f, -0.3f, -3.1f, -1.9f, black);             // Pfoten am Bambus
		b.add(0.3f, -4.0f, -3.0f, 1.0f, -3.1f, -1.9f, black);
		b.add(-0.3f, -6.6f, -2.9f, 0.3f, -1.4f, -2.3f, green);             // Bambus
		b.add(-0.35f, -3.9f, -2.95f, 0.35f, -3.7f, -2.25f, 0xFF4E9A28);     // Knoten
		b.add(0.3f, -6.8f, -2.8f, 1.6f, -6.4f, -2.6f, 0xFF8FDA50);         // Blatt
		b.submit(sink, pose);
		pose.popPose();
	}

	/** Void-Katze: schwarze Katze mit leuchtend violetten Augen und schwingendem Schwanz. */
	private static void voidCat(PoseStack pose, Sink sink, float t, int light) {
		Mesh m = new Mesh(light);
		int black = 0xFF14111A;
		m.add(-1.3f, -3f, -1.5f, 1.3f, -0.4f, 2.2f, black);
		m.add(-1.5f, -5.4f, -2.7f, 1.5f, -2.8f, -0.2f, black);
		m.add(-1.5f, -6.4f, -1.4f, -0.7f, -5.4f, -0.7f, black);
		m.add(0.7f, -6.4f, -1.4f, 1.5f, -5.4f, -0.7f, black);
		for (int i = 0; i < 4; i++) {
			float x = i % 2 == 0 ? -1.1f : 0.3f, z = i < 2 ? -1.3f : 1.1f;
			paw(m, x, z, x + 0.8f, z + 0.9f, 0.7f, black, t, i == 0 || i == 3 ? 0 : (float) Math.PI);
		}
		boolean closed = blink(t, 7);
		float pulse = 0.5f + 0.5f * wave(t, 0.15f);
		int eye = mix(0xFF9A4DFF, 0xFFE0C0FF, pulse);
		if (closed) {
			m.add(-1.1f, -4.3f, -2.75f, -0.4f, -4.1f, -2.7f, eye);
			m.add(0.4f, -4.3f, -2.75f, 1.1f, -4.1f, -2.7f, eye);
		} else {
			m.glow(-1.1f, -4.6f, -2.75f, -0.4f, -3.9f, -2.7f, eye);
			m.glow(0.4f, -4.6f, -2.75f, 1.1f, -3.9f, -2.7f, eye);
		}
		for (int i = 0; i < 3; i++) { // violette Teilchen
			float life = (t * 0.025f + i / 3f) % 1f;
			m.dot((rnd(i + (int) (t * 0.025f)) - 0.5f) * 4, -2 - life * 5, (rnd(i + 50) - 0.5f) * 4, 0.18f, alpha(0xFFB87AFF, 1 - life), true);
		}
		m.submit(sink, pose);
		pose.pushPose();
		pose.translate(0, -1.2f * PX, 2.2f * PX);
		for (int i = 0; i < 5; i++) {
			pose.mulPose(Axis.ZP.rotationDegrees(14 * wave(t * 0.12f - i * 0.6f, 1f)));
			pose.mulPose(Axis.XP.rotationDegrees(-20));
			new Mesh(light).add(-0.3f, -0.3f, 0, 0.3f, 0.3f, 1.2f, black).submit(sink, pose);
			pose.translate(0, 0, 1.1f * PX);
		}
		pose.popPose();
	}
}