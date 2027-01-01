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
import java.util.HashMap;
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
			// ---- Angel Set und Dark Angel Set ----
			new Item("seraph_wings", Slot.WINGS, "Seraph Wings", "Six white wings with golden tips"),
			new Item("heaven_cape", Slot.CAPE, "Heaven Cape", "Ivory satin, a golden sun over the clouds"),
			new Item("seraph_halo", Slot.HEADBAND, "Seraph Halo", "Turning golden rays above your head"),
			new Item("winged_sandals", Slot.SHOES, "Winged Sandals", "Golden straps and little flapping wings"),
			new Item("feather_fall", Slot.AURA, "Feather Fall", "White feathers drift down through the light"),
			new Item("cloud_lamb", Slot.PET, "Cloud Lamb", "Fluffy as a cloud, with halo and wings"),
			new Item("fire_wings", Slot.WINGS, "Fire Dragon Wings", "Torn black wings, embers glow inside"),
			new Item("fire_cape", Slot.CAPE, "Fire Dragon Cape", "Glowing scales and an eye that looks around"),
			new Item("fire_horns", Slot.HAT, "Fire Dragon Horns", "Big horns, spikes and a fire gem"),
			new Item("fire_claws", Slot.SHOES, "Fire Dragon Claws", "Scales, claws and little flames"),
			new Item("fire_serpent", Slot.AURA, "Fire Serpent", "A long fire dragon circles around you"),
			new Item("fire_whelp", Slot.PET, "Fire Whelp", "Baby dragon with a burning tail, breathes fire"),
			new Item("ice_wings", Slot.WINGS, "Ice Dragon Wings", "Wings of sharp, shining ice"),
			new Item("ice_cape", Slot.CAPE, "Ice Dragon Cape", "Frozen scales and a cold blue eye"),
			new Item("ice_horns", Slot.HAT, "Ice Dragon Horns", "Frozen horns and growing crystals"),
			new Item("ice_claws", Slot.SHOES, "Ice Dragon Claws", "Scales, claws and frost on the ground"),
			new Item("ice_serpent", Slot.AURA, "Ice Serpent", "A long ice dragon circles around you"),
			new Item("ice_whelp", Slot.PET, "Ice Whelp", "Baby dragon with an ice star, breathes snow"),
			new Item("sun_wings", Slot.WINGS, "Sunwing Wings", "Cream butterfly wings with honey cells"),
			new Item("sun_cape", Slot.CAPE, "Sunwing Cape", "A butterfly in front of the evening sun"),
			new Item("sun_tiara", Slot.HAT, "Sunwing Tiara", "Golden rays, feelers and small wings"),
			new Item("sun_boots", Slot.SHOES, "Sunwing Boots", "Petals, gold and a little wing"),
			new Item("sun_dust", Slot.AURA, "Golden Dust", "Golden ribbons and dancing butterflies"),
			new Item("sun_moth", Slot.PET, "Fluffy Moth", "Soft, curious and a bit sleepy"),
			new Item("soul_wings", Slot.WINGS, "Soul Wings", "Bare bones, blue soul fire burns in between"),
			new Item("soul_cape", Slot.CAPE, "Soul Cape", "A horned skull over rising soul fire"),
			new Item("soul_skull", Slot.HAT, "Soul Skull", "Horned skull, its eyes never go out"),
			new Item("soul_boots", Slot.SHOES, "Soul Boots", "Ribs, claws and flames around your feet"),
			new Item("soul_wisps", Slot.AURA, "Lost Souls", "Little souls rise around you from a ring of fire"),
			new Item("soul_imp", Slot.PET, "Lantern Imp", "Lights the way with a soul lantern"),
			new Item("forest_wings", Slot.WINGS, "Forest Wings", "Big leaves with golden veins and blossoms"),
			new Item("forest_cape", Slot.CAPE, "Forest Cape", "Sun between old trees, fireflies everywhere"),
			new Item("antler_crown", Slot.HAT, "Antler Crown", "Antlers, moss, leaves and flowers"),
			new Item("moss_boots", Slot.SHOES, "Moss Boots", "Leather boots, a mushroom moved in"),
			new Item("forest_glade", Slot.AURA, "Firefly Glade", "Fireflies, falling leaves and a ring of grass"),
			new Item("forest_frog", Slot.PET, "Leaf Frog", "Hops along under its own leaf"),
			new Item("fallen_wings", Slot.WINGS, "Fallen Wings", "Six torn black wings, the edges still glow"),
			new Item("fallen_cape", Slot.CAPE, "Fallen Cape", "A blood moon, the hem burns like coal"),
			new Item("broken_halo", Slot.HEADBAND, "Broken Halo", "Black, cracked and floating in pieces"),
			new Item("fallen_boots", Slot.SHOES, "Fallen Boots", "Black plates, thorns and glowing cracks"),
			new Item("ash_fall", Slot.AURA, "Ash Circle", "Black feathers, embers and a burning circle"),
			new Item("night_raven", Slot.PET, "Night Raven", "Red eyes, watches everyone"),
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
			new Set("fire_dragon", "Fire Dragon Set", "Glowing torn wings, dragon eye cape, horns, claws, a fire serpent and a whelp", 0xFFFF7A1E,
					Map.of(Slot.WINGS, "fire_wings", Slot.CAPE, "fire_cape", Slot.HAT, "fire_horns", Slot.SHOES, "fire_claws",
							Slot.AURA, "fire_serpent", Slot.PET, "fire_whelp")),
			new Set("ice_dragon", "Ice Dragon Set", "Wings of ice, dragon eye cape, horns, claws, an ice serpent and a whelp", 0xFF5CCDF4,
					Map.of(Slot.WINGS, "ice_wings", Slot.CAPE, "ice_cape", Slot.HAT, "ice_horns", Slot.SHOES, "ice_claws",
							Slot.AURA, "ice_serpent", Slot.PET, "ice_whelp")),
			new Set("sunwing", "Sunwing Set", "Butterfly wings, sunset cape, tiara, boots, golden dust and a fluffy moth", 0xFFFFB84A,
					Map.of(Slot.WINGS, "sun_wings", Slot.CAPE, "sun_cape", Slot.HAT, "sun_tiara", Slot.SHOES, "sun_boots",
							Slot.AURA, "sun_dust", Slot.PET, "sun_moth")),
			new Set("angel", "Angel Set", "Six white wings, cape, halo, winged sandals, falling feathers and a cloud lamb", 0xFFFFE3A0,
					Map.of(Slot.WINGS, "seraph_wings", Slot.CAPE, "heaven_cape", Slot.HEADBAND, "seraph_halo", Slot.SHOES, "winged_sandals",
							Slot.AURA, "feather_fall", Slot.PET, "cloud_lamb")),
			new Set("soul", "Soul Set", "Bone wings with soul fire, skull cape, horned skull, boots, lost souls and an imp", 0xFF35D6EE,
					Map.of(Slot.WINGS, "soul_wings", Slot.CAPE, "soul_cape", Slot.HAT, "soul_skull", Slot.SHOES, "soul_boots",
							Slot.AURA, "soul_wisps", Slot.PET, "soul_imp")),
			new Set("forest", "Forest Set", "Leaf wings, forest cape, antler crown, moss boots, fireflies and a frog", 0xFF8CCB4E,
					Map.of(Slot.WINGS, "forest_wings", Slot.CAPE, "forest_cape", Slot.HAT, "antler_crown", Slot.SHOES, "moss_boots",
							Slot.AURA, "forest_glade", Slot.PET, "forest_frog")),
			new Set("dark_angel", "Dark Angel Set", "Six torn wings, blood moon cape, broken halo, boots, burning circle and a raven", 0xFFFF5A48,
					Map.of(Slot.WINGS, "fallen_wings", Slot.CAPE, "fallen_cape", Slot.HEADBAND, "broken_halo", Slot.SHOES, "fallen_boots",
							Slot.AURA, "ash_fall", Slot.PET, "night_raven")),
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
		// Pixel-Stil: "p" am Ende
		StringBuilder sb = new StringBuilder();
		for (String part : code.split(",")) {
			int c = part.indexOf(':'), at = part.indexOf('@');
			sb.append(sb.length() > 0 ? "," : "").append(part);
			int look = c > 0 && !part.startsWith("minime:") ? style(part.substring(c + 1, at > 0 ? at : part.length())) : 0;
			if (look > 0) {
				sb.append(at > 0 ? "" : "@").append("p");
			}
		}
		return sb.toString();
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
							: at > 0 && s == Slot.PET && val.substring(at + 1).matches("[fws][bp]?") ? val.substring(at + 1, at + 2) : ""; // Haustier: Position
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
		REMOTE_BLOCK.clear();
		for (String entry : data.split(";")) {
			int e = entry.indexOf('=');
			if (e > 0) {
				String name = entry.substring(0, e).toLowerCase(Locale.ROOT);
				REMOTE.put(name, decode(entry.substring(e + 1)));
				Map<Slot, Integer> block = new EnumMap<>(Slot.class);
				for (String part : entry.substring(e + 1).split(",")) {
					if (part.matches("[a-z]+:[^@]*@[fws]?[bp]") && !part.startsWith("minime:")) {
						for (Slot s : Slot.values()) {
							if (part.startsWith(s.name().toLowerCase(Locale.ROOT) + ":")) {
								block.put(s, 2); // "b" = frueherer Minecraft-Stil
							}
						}
					}
				}
				if (!block.isEmpty()) {
					REMOTE_BLOCK.put(name, block);
				}
			}
		}
	}

	// ---------- Stil: rund und fein (realistisch) oder aus Quadern (Minecraft) ----------

	/** Was gerade gezeichnet wird, soll aus Quadern und groben Pixeln bestehen (nur im Render-Thread). */
	static boolean blocky;
	/** Pixel-Stil: aus Quadern wie blocky, mit Pixel-Texturen; Fluegel sind ein Pixelbild, Fluegel und Umhaenge schwingen wie echt. */
	static boolean pixel;

	/** Stil fuer alles, was jetzt gezeichnet wird: 0 realistisch, 2 Pixel. */
	static void look(int style) {
		blocky = style > 0;
		pixel = style == 2;
	}

	static int look() {
		return pixel ? 2 : blocky ? 1 : 0;
	}

	/** Anhang fuer fertige Formen, die es je Stil einmal gibt. */
	static String tag(String key) {
		return !blocky ? key : pixel ? key + "#p" : key + "#b";
	}

	private static final Map<String, Map<Slot, Integer>> REMOTE_BLOCK = new ConcurrentHashMap<>();
	private static String styleCode;
	private static final Map<String, Integer> STYLE = new HashMap<>();

	private static Map<String, Integer> styles() {
		String code = Settings.CO_STYLE_OWN.getText();
		if (!code.equals(styleCode)) {
			styleCode = code;
			STYLE.clear();
			for (String p : code.split(",")) {
				int e = p.indexOf('=');
				if (e > 0) {
					STYLE.put(p.substring(0, e), p.endsWith("r") ? 0 : 2);
				}
			}
		}
		return STYLE;
	}

	/** Stil fuer alles, was nicht einzeln gewaehlt ist. */
	private static int base() {
		return Settings.CO_STYLE.get() > 0 ? 2 : 0;
	}

	/** In welchem Stil traegt man selbst dieses Cosmetic? 0 realistisch, 2 Pixel. */
	static int style(String id) {
		return styles().getOrDefault(id, base());
	}

	static void setStyle(String id, int style) {
		Map<String, Integer> m = new java.util.TreeMap<>(styles());
		m.remove(id);
		if (style != base()) {
			m.put(id, style);
		}
		StringBuilder sb = new StringBuilder();
		m.forEach((k, v) -> sb.append(sb.length() > 0 ? "," : "").append(k).append(v == 2 ? "=p" : "=r"));
		Settings.CO_STYLE_OWN.setText(sb.toString());
		Settings.save();
	}

	/** Mehrere auf einmal umstellen (ein ganzes Set). */
	static void setStyles(java.util.Collection<String> ids, int style) {
		for (String id : ids) {
			setStyle(id, style);
		}
	}

	/** 0 = alle realistisch, 2 = alle Pixel, -1 = gemischt. */
	static int styleOfAll(java.util.Collection<String> ids) {
		int is = -2;
		for (String id : ids) {
			int s = style(id);
			is = is == -2 || is == s ? s : -1;
		}
		return is == -2 ? 0 : is;
	}

	/** 0 = alles realistisch, 2 = alles Pixel, -1 = gemischt. */
	static int allStyle() {
		return styles().isEmpty() ? base() : -1;
	}

	static void setAllStyle(int style) {
		Settings.CO_STYLE.set(style > 0 ? 1 : 0);
		Settings.CO_STYLE_OWN.setText("");
		Settings.save();
	}

	/** Hat dieses Cosmetic ueberhaupt mehrere Stile? Der Mini Me ist immer eine Minecraft-Figur. */
	static boolean hasStyles(Item it) {
		return it.slot() != Slot.MINIME;
	}

	/** Stil fuer das, was ein Spieler an diesem Platz traegt. */
	static int styleFor(int entityId, Slot slot, String id) {
		if (PreviewExport.exporting) {
			return look();
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || entityId == mc.player.getId() || CosmeticTiles.of(entityId) != null) {
			int at = id.indexOf('@');
			return style(at > 0 ? id.substring(0, at) : id);
		}
		int how = Settings.CO_STYLE_OTHERS.get();
		if (how > 0) {
			return how == 1 ? 0 : 2;
		}
		Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
		Map<Slot, Integer> s = e == null ? null : REMOTE_BLOCK.get(e.getName().getString().toLowerCase(Locale.ROOT));
		return s == null ? 0 : s.getOrDefault(slot, 0);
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
		CosmeticTiles.Show tile = CosmeticTiles.of(entityId);
		if (tile != null) {
			return tile.wears;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && entityId == mc.player.getId()) {
			if (tryOn != null && mc.screen instanceof CosmeticsScreen) {
				Map<Slot, String> m = new EnumMap<>(Slot.class);
				m.putAll(local());
				m.put(tryOn.slot(), tryOn.id());
				return m;
			}
			return Settings.CO_MINE.bool() || mc.screen instanceof CosmeticsScreen ? local() : Map.of();
		}
		if (!Settings.CO_OTHERS.bool() || mc.level == null) {
			return Map.of();
		}
		Entity e = mc.level.getEntity(entityId);
		if (!(e instanceof Player)) {
			return Map.of();
		}
		int range = Settings.CO_RANGE.get();
		if (mc.player != null && e.distanceToSqr(mc.player) > (double) range * range) {
			return Map.of();
		}
		Map<Slot, String> m = REMOTE.get(e.getName().getString().toLowerCase(Locale.ROOT));
		return m != null ? m : Map.of();
	}

	/** Traegt der Spieler einen JenoXx-Umhang? Dann entfaellt der normale Minecraft-Umhang (CapeLayer-Mixin). */
	public static boolean hidesVanillaCape(int entityId) {
		if (FirstEmote.hides(entityId)) {
			return true;
		}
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

		/** Mit eigener Textur ({@link Art}). */
		default void submit(PoseStack pose, net.minecraft.resources.ResourceLocation texture, Geometry g) {
			submit(pose, g);
		}

		/** Eine Art von Flaechen ({@link Take#SOLID} ...); texture = null: die gemeinsame. */
		default void layer(PoseStack pose, net.minecraft.resources.ResourceLocation texture, int kind, Geometry g) {
			if (texture == null) {
				submit(pose, g);
			} else {
				submit(pose, texture, g);
			}
		}

		/** Fertige Form, nach Arten getrennt. */
		default void take(PoseStack pose, net.minecraft.resources.ResourceLocation texture, Take t) {
			for (int k = 0; k < 3; k++) {
				if (t.has(k, texture == null)) {
					int kind = k;
					layer(pose, texture, kind, (p, vc) -> t.play(vc, p, kind));
				}
			}
		}

		/** Der Spieler ist fertig: jetzt kommt, was zurueckgestellt wurde. */
		default void end() {
		}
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
			this.light = light == FULL_BRIGHT ? 0xF000EF : light; // in Menues ist alles hell: trotzdem von Leuchtteilen unterscheiden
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

		/** Kugel (leuchtend und klein: weicher Lichtpunkt). */
		Mesh dot(float x, float y, float z, float r, int argb, boolean glow) {
			if (pixel && glow && r < 0.7f) {
				return sprite(r > 0.3f ? Art.SPARK : Art.GLOW, x, y, z, r * 4, 0, 1, argb);
			}
			if (blocky || pixel) {
				cubes.add(new Cube(x - r, y - r, z - r, x + r, y + r, z + r, argb, glow ? FULL_BRIGHT : light));
				return this;
			}
			if (glow && r < 0.7f) {
				return sprite(Art.GLOW, x, y, z, r * 3, 0, 1, argb);
			}
			balls.add(new float[]{x, y, z, r * 1.12f, glow ? 1 : 0, Float.intBitsToFloat(argb)});
			return this;
		}

		private static final net.minecraft.resources.ResourceLocation ATLAS_P = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/cosmetics/atlas_p.png");
		private final List<float[]> balls = new ArrayList<>();
		private final List<float[]> sprites = new ArrayList<>();

		/** Kleines Bild aus dem Atlas, das immer zum Betrachter schaut; rot in Grad, sx staucht die Breite. */
		Mesh sprite(int kind, float x, float y, float z, float size, float rot, float sx, int argb) {
			if ((argb >>> 24) > 5 && size > 0.02f) {
				sprites.add(new float[]{kind, x, y, z, size, rot, sx, argb >>> 16, argb & 0xFFFF});
			}
			return this;
		}

		void submit(Sink sink, PoseStack pose) {
			if (cubes.isEmpty() && balls.isEmpty() && sprites.isEmpty()) {
				return;
			}
			if (blocky && !pixel && balls.isEmpty() && sprites.isEmpty()) {
				blocks(sink, pose);
				return;
			}
			Soft s = new Soft(light);
			int n = cubes.size();
			for (int i = 0; i < n; i++) {
				Cube c = cubes.get(i);
				boolean glow = c.light() == FULL_BRIGHT;
				float dx = c.x1() - c.x0(), dy = c.y1() - c.y0(), dz = c.z1() - c.z0(), least = Math.min(dx, Math.min(dy, dz));
				int free = least < 0.16f || c.sides() != 0x3F ? 0 : free(c, i, n);
				float mid = dx + dy + dz - least - Math.max(dx, Math.max(dy, dz));
				float rad = free == 0 ? 0 : Math.min(0.85f, Math.min(least * 0.36f, mid * 0.26f));
				// oben etwas heller, unten dunkler; Leuchtteile bleiben gleich
				boolean grad = !glow && dy >= 0.9f;
				int argb = c.argb();
				s.rounded(new float[]{c.x0(), c.y0(), c.z0()}, new float[]{c.x1(), c.y1(), c.z1()}, rad, free, c.sides(), glow,
						y -> grad ? shade(argb, 1.12f - 0.34f * (float) ((y - c.y0()) / dy)) : argb);
			}
			for (float[] b : balls) {
				int argb = Float.floatToRawIntBits(b[5]);
				boolean glow = b[4] > 0;
				int around = b[3] > 0.8f ? 14 : 8;
				s.ball(b[0], b[1], b[2], b[3], b[3], b[3], around, around * 3 / 4, glow, (u, v) -> glow ? mix(argb, alpha(0xFFFFFFFF, (argb >>> 24) / 255f), 0.4f * (1 - v)) : shade(argb, 1.12f - 0.34f * v));
			}
			if (!sprites.isEmpty() && pixel) { // die kleinen Bilder haben eine eigene Textur
				Soft fx = new Soft(light);
				sprites(fx, pose);
				fx.submit(sink, pose, light, ATLAS_P);
			} else if (!sprites.isEmpty()) {
				sprites(s, pose);
			}
			s.submit(sink, pose, light);
		}

		/** Minecraft-Stil: jeder Quader mit geraden Kanten. */
		private void blocks(Sink sink, PoseStack pose) {
			boolean mirror = mirrored(pose);
			float[] up = glowUp();
			sink.submit(pose, (p, vc) -> {
				BoxMesh.mirror = mirror;
				float[] shine = local(p, up);
				for (Cube c : cubes) {
					BoxMesh.normal = c.light() == FULL_BRIGHT ? shine : null;
					float[][] corners = BoxMesh.corners(c.x0(), c.y0(), c.z0(), c.x1(), c.y1(), c.z1());
					boolean grad = c.light() != FULL_BRIGHT && c.y1() - c.y0() >= 0.9f;
					for (int side = 0; side < 6; side++) {
						if ((c.sides() & (1 << side)) == 0) {
							continue;
						}
						if (grad) {
							BoxMesh.flatFaceShaded(vc, p, corners, side, 0.5f, 0.5f, c.argb(), c.light(), net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, c.y0(), c.y1(), 1.1f, 0.8f);
						} else {
							BoxMesh.flatFace(vc, p, corners, side, 0.5f, 0.5f, c.argb(), c.light(), net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
						}
					}
				}
				BoxMesh.mirror = false;
				BoxMesh.normal = null;
			});
		}

		/** Seiten, an denen kein anderer Quader anliegt: nur dort werden die Kanten rund. */
		private int free(Cube c, int self, int n) {
			if (n > 160) {
				return 0;
			}
			int bits = 0x3F;
			float x = (c.x0() + c.x1()) / 2, y = (c.y0() + c.y1()) / 2, z = (c.z0() + c.z1()) / 2, e = 0.05f;
			for (int i = 0; i < n; i++) {
				Cube o = cubes.get(i);
				if (i == self || x < o.x0() - 9 || x > o.x1() + 9) {
					continue;
				}
				if (o.x1() - o.x0() < 0.7f * (c.x1() - c.x0()) && o.y1() - o.y0() < 0.7f * (c.y1() - c.y0()) || o.z1() - o.z0() < 0.7f * (c.z1() - c.z0()) && o.y1() - o.y0() < 0.7f * (c.y1() - c.y0())
						|| o.x1() - o.x0() < 0.7f * (c.x1() - c.x0()) && o.z1() - o.z0() < 0.7f * (c.z1() - c.z0())) {
					continue; // nur etwas Kleines, das darauf sitzt
				}
				if (inside(o, x, c.y0() - e, z)) {
					bits &= ~(1 << BoxMesh.DOWN);
				}
				if (inside(o, x, c.y1() + e, z)) {
					bits &= ~(1 << BoxMesh.UP);
				}
				if (inside(o, c.x0() - e, y, z)) {
					bits &= ~(1 << BoxMesh.WEST);
				}
				if (inside(o, c.x1() + e, y, z)) {
					bits &= ~(1 << BoxMesh.EAST);
				}
				if (inside(o, x, y, c.z0() - e)) {
					bits &= ~(1 << BoxMesh.NORTH);
				}
				if (inside(o, x, y, c.z1() + e)) {
					bits &= ~(1 << BoxMesh.SOUTH);
				}
			}
			return bits;
		}

		private static boolean inside(Cube o, float x, float y, float z) {
			return x > o.x0() && x < o.x1() && y > o.y0() && y < o.y1() && z > o.z0() && z < o.z1();
		}

		private void sprites(Soft s, PoseStack pose) {
			boolean flat = !Art.textured(); // Vorschau im Launcher: nur Farben, keine Bilder
			float[] r = local(pose.last(), faceX), u = local(pose.last(), faceY);
			if (r == null || u == null) {
				r = new float[]{1, 0, 0};
				u = new float[]{0, -1, 0};
			}
			float nx = r[1] * u[2] - r[2] * u[1], ny = r[2] * u[0] - r[0] * u[2], nz = r[0] * u[1] - r[1] * u[0];
			for (float[] q : sprites) {
				int kind = (int) q[0], argb = (int) q[7] << 16 | (int) q[8];
				float half = q[4] / 2;
				if (flat) {
					if (kind == Art.GLOW && q[4] > 2.4f || kind == Art.SMOKE) {
						continue;
					}
					half *= 0.5f;
				}
				double a = Math.toRadians(q[5]);
				float c = (float) Math.cos(a) * half, d = (float) Math.sin(a) * half;
				float u0 = (kind % 4 * 64 + 6) / 256f, v0 = (kind / 4 * 64 + 6) / 256f, w = 52 / 256f;
				for (int k = 0; k < 4; k++) {
					float px = k == 0 || k == 3 ? -1 : 1, py = k < 2 ? 1 : -1;
					if (flat) { // Raute
						px = k == 0 ? -1 : k == 2 ? 1 : 0;
						py = k == 1 ? 1 : k == 3 ? -1 : 0;
					} else {
						s.uv(u0 + (px + 1) / 2 * w, v0 + (1 - py) / 2 * w);
					}
					float ex = (px * c - py * d) * q[6], ey = px * d + py * c;
					s.corner(q[1] + r[0] * ex + u[0] * ey, q[2] + r[1] * ex + u[1] * ey, q[3] + r[2] * ex + u[2] * ey, nx, ny, nz, argb, true);
				}
			}
			s.uv(0.5f, 0.5f);
		}
	}

	private static int shade(int argb, float k) {
		int r = Math.min(255, Math.round((argb >> 16 & 255) * k)), g = Math.min(255, Math.round((argb >> 8 & 255) * k)), b = Math.min(255, Math.round((argb & 255) * k));
		return argb & 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** Rechts und oben aus Sicht des Betrachters (im Raum der Figur): dorthin richten sich die kleinen Bilder aus. */
	private static float[] faceX = {1, 0, 0}, faceY = {0, -1, 0};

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
	/** Blickrichtung des Betrachters: in der Welt die der Kamera, im Menue gerade von vorn. */
	private static void face(int entityId, int light) {
		Minecraft mc = Minecraft.getInstance();
		if (PreviewExport.exporting || mc.level == null || Motion.of(entityId, light).gui()) {
			faceX = new float[]{1, 0, 0};
			faceY = new float[]{0, -1, 0};
			return;
		}
		org.joml.Quaternionf q = Gfx.camTurn(mc);
		org.joml.Vector3f x = q.transform(new org.joml.Vector3f(1, 0, 0)), y = q.transform(new org.joml.Vector3f(0, 1, 0));
		faceX = new float[]{x.x, x.y, x.z};
		faceY = new float[]{y.x, y.y, y.z};
	}

	static ModelPart partRoot, partHead, partBody, partLegR, partLegL;

	/**
	 * Einstieg aus CosmeticsLayer: Koerperteile in Modell-Lage (root darf null sein, bei 1.21/1.21.1 gibt es keinen).
	 * @param age   Alter in Ticks (fuer Animationen)
	 * @param walk  Laufgeschwindigkeit 0..1
	 */
	public static void render(int entityId, PoseStack pose, Sink sink, ModelPart root, ModelPart head, ModelPart body,
							  ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg,
							  float age, float walk, CapeMotion cape, int light) {
		CosmeticTiles.Show tile = PreviewExport.exporting ? null : CosmeticTiles.of(entityId);
		if (tile != null) {
			if (tile.fit == null) {
				return;
			}
			pose.pushPose();
			tile.place(pose);
			age = CosmeticTiles.time() - entityId * 7.3f;
			tiled = true;
		}
		try {
			draw(entityId, pose, sink, root, head, body, rightArm, leftArm, rightLeg, leftLeg, age, walk, light);
		} finally {
			if (tile != null) {
				tiled = false;
				pose.popPose();
			}
		}
	}

	/** Wird gerade eine Kachel im Menue gezeichnet oder vermessen? */
	static boolean tiled;

	private static void draw(int entityId, PoseStack pose, Sink to, ModelPart root, ModelPart head, ModelPart body,
							 ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg, float age, float walk, int light) {
		baseMirror = pose.last().pose().determinant3x3() < 0;
		org.joml.Vector3f up = pose.last().normal().transform(new org.joml.Vector3f(0, -1, 0));
		upward = new float[]{up.x, up.y, up.z};
		face(entityId, light);
		boolean export = PreviewExport.exporting;
		Sink sink = export ? to : Layers.begin(to);
		if (!export) {
			look(base()); // Requisiten der Emotes
		}
		try {
			EmoteFx.render(entityId, pose, sink, root, head, body, rightArm, leftArm, light);
			wear(entityId, pose, sink, root, head, body, rightArm, rightLeg, leftLeg, age, walk, light);
			sink.end();
		} finally {
			Soft.detail = 1;
			if (!export) {
				look(0);
			}
		}
	}

	private static void wear(int entityId, PoseStack pose, Sink sink, ModelPart root, ModelPart head, ModelPart body, ModelPart rightArm,
							 ModelPart rightLeg, ModelPart leftLeg, float age, float walk, int light) {
		Map<Slot, String> lo = loadoutFor(entityId);
		if (lo.isEmpty()) {
			return;
		}
		Hooks.cosmetics = true;
		motion = Motion.of(entityId, light);
		// je weiter weg, desto weniger Flaechen: aus der Naehe sieht man keinen Unterschied
		double far = motion.distance2();
		Soft.detail = PreviewExport.exporting || motion.gui() ? 1 : Math.max(0.3f, (far < 40 ? 0.8f : far < 200 ? 0.62f : 0.45f) * Crowd.fine(entityId, far));
		boolean big = !PreviewExport.exporting && !motion.gui() && Crowd.skipSmall(entityId, far);
		if (!PreviewExport.exporting && !motion.gui() && FarCull.covered(entityId)) {
			return; // steht ganz hinter Bloecken
		}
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
		boolean inside = FirstEmote.hides(entityId);
		for (Map.Entry<Slot, String> e : lo.entrySet()) {
			if (big && e.getKey() != Slot.WINGS && e.getKey() != Slot.CAPE && e.getKey() != Slot.BACK) {
				continue;
			}
			if (otherCape && e.getKey() == Slot.CAPE) {
				continue; // fremder Umhang bleibt sichtbar, der JenoXx-Umhang wuerde sich damit ueberschneiden
			}
			if (elytra && (e.getKey() == Slot.WINGS || e.getKey() == Slot.CAPE || e.getKey() == Slot.BACK)) {
				continue;
			}
			if (inside && (e.getKey() == Slot.WINGS || e.getKey() == Slot.CAPE || e.getKey() == Slot.BACK || e.getKey() == Slot.NECK || e.getKey() == Slot.HAT || e.getKey() == Slot.HEADBAND
					|| e.getKey() == Slot.PET || e.getKey() == Slot.MINIME)) {
				continue; // haengt in der Ich-Ansicht direkt vor der Kamera
			}
			if (hasBack && e.getKey() == Slot.CAPE) {
				continue; // der Umhang wuerde durch Rucksack/Schwert gehen
			}
			look(styleFor(entityId, e.getKey(), e.getValue()));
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
					String shoe = e.getValue();
					int side = s == 0 ? 1 : -1;
					if (keepSlot(Slot.SHOES)) {
						replay(entityId, 32 + s, shoe, pose, sink, light, (p, k) -> shoe(shoe, p, k, t, light, side));
					} else {
						shoe(shoe, pose, sink, t, light, side);
					}
					pose.popPose();
				}
				continue;
			}
			ModelPart part = switch (e.getKey()) {
				case HEADBAND, HAT -> head;
				case ARMBAND -> rightArm;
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
				String pid = id;
				int at = id.indexOf('@');
				Minecraft mc = Minecraft.getInstance();
				boolean me = PreviewExport.exporting || CosmeticTiles.of(entityId) != null || mc.player != null && entityId == mc.player.getId();
				int mode = CosmeticTiles.of(entityId) != null ? PET_FLY : at > 0 ? "fws".indexOf(id.charAt(at + 1)) : me && !PreviewExport.exporting ? petMode(id) : defaultPetMode(id);
				pid = at > 0 ? id.substring(0, at) : id;
				if (mode != PET_SHOULDER && !PreviewExport.exporting && CosmeticTiles.of(entityId) == null && Math.abs(pose.last().pose().determinant3x3()) < 8) {
					pose.popPose(); // in der Welt bewegt es sich selbst (PetWorld); hier nur noch in den Menues
					continue;
				}
				if (mode != PET_WALK) {
					part.translateAndRotate(pose); // am Koerper; wer laeuft, bleibt auf dem Boden
				}
				pet(pid, mode, pose, sink, t, walk, light);
				pose.popPose();
				continue;
			}
			part.translateAndRotate(pose);
			Slot slot = e.getKey();
			if (keepSlot(slot)) {
				replay(entityId, slot.ordinal(), id, pose, sink, light, (p, s) -> slot(slot, entityId, id, root, body, p, s, t, walk, hasCape, light));
			} else {
				slot(slot, entityId, id, root, body, pose, sink, t, walk, hasCape, light);
			}
			pose.popPose();
		}
	}

	private static void slot(Slot slot, int entityId, String id, ModelPart root, ModelPart body, PoseStack pose, Sink sink, float t, float walk, boolean hasCape, int light) {
		switch (slot) {
			case WINGS -> wings(entityId, id, pose, sink, t, walk, hasCape, light);
			case CAPE -> cape(id, pose, sink, t, light);
			case NECK -> {
				if (!rigWear(id, pose, sink, t, light) && !CosmeticsXmas.neck(id, motion, pose, sink, t, light) && !CosmeticsNova.neck(id, motion, pose, sink, t, light)) {
					CosmeticsGlass.neck(id, motion, root, body, pose, sink, t, light);
				}
			}
			case BACK -> {
				if (rigWear(id, pose, sink, t, light)) {
					return;
				}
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
				if (!CosmeticsXmas.armband(id, entityId, pose, sink, light)) {
					armband(id, pose, sink, t, light);
				}
			}
			case AURA -> aura(id, pose, sink, t);
			case MINIME -> MiniMe.render(entityId, id, pose, sink, t, walk, light);
			default -> { }
		}
	}

	// ---- Zwischenspeicher (FPS Boost): Form 60- oder 30-mal je Sekunde rechnen, in jedem Bild nur an den Koerper setzen ----

	private interface Draw {
		void draw(PoseStack pose, Sink sink);
	}

	private static final class Kept {
		/** Zwei im Wechsel: ab 1.21.9 zeichnet Minecraft erst spaeter im selben Bild. */
		final Take[] takes = {new Take(), new Take()};
		int now;
		long at;
		String id;
		int light;
		/** Teile mit eigener Textur (Umhang, Fluegel), ebenfalls im Wechsel. */
		final Map<net.minecraft.resources.ResourceLocation, Take>[] pics = newPics();

		@SuppressWarnings("unchecked")
		private static Map<net.minecraft.resources.ResourceLocation, Take>[] newPics() {
			return new Map[]{new java.util.LinkedHashMap<>(), new java.util.LinkedHashMap<>()};
		}
	}

	private static final Map<Long, Kept> KEPT = new HashMap<>();
	private static long keptSweep;

	private static boolean keepSlot(Slot slot) {
		return Settings.FPS_BOOST.enabled && Settings.FB_COS.get() > 0 && slot != Slot.MINIME && !PreviewExport.exporting && !motion.gui();
	}

	private static void replay(int entityId, int part, String id, PoseStack pose, Sink sink, int light, Draw shape) {
		long now = System.nanoTime();
		id = tag(id);
		Kept k = KEPT.computeIfAbsent((long) entityId << 8 | part, x -> new Kept());
		long wait = (long) ((Settings.FB_COS.get() == 1 ? 16_000_000L : 33_000_000L) * (motion.distance2() > 400 ? 2 : 1) * Crowd.wait(entityId, motion.distance2()));
		if (k.id == null || !k.id.equals(id) || k.light != light || now - k.at > wait) {
			k.now ^= 1;
			if (!id.equals(k.id)) { // anderes Teil: alte Texturen vergessen
				k.pics[0].clear();
				k.pics[1].clear();
			}
			k.id = id;
			k.light = light;
			k.at = now;
			Take take = k.takes[k.now];
			take.clear();
			Map<net.minecraft.resources.ResourceLocation, Take> pics = k.pics[k.now];
			pics.values().forEach(Take::clear); // Speicher behalten
			boolean mirror = baseMirror;
			float[] up = upward, fx = faceX, fy = faceY;
			baseMirror = false;
			upward = local(pose.last(), up);
			faceX = local(pose.last(), fx);
			faceY = local(pose.last(), fy);
			try {
				shape.draw(new PoseStack(), new Sink() {
					@Override
					public void submit(PoseStack p, Geometry geo) {
						geo.draw(p.last(), take);
					}

					@Override
					public void submit(PoseStack p, net.minecraft.resources.ResourceLocation texture, Geometry geo) {
						geo.draw(p.last(), pics.computeIfAbsent(texture, x -> new Take()));
					}
				});
			} finally {
				baseMirror = mirror;
				upward = up;
				faceX = fx;
				faceY = fy;
			}
			float least = Crowd.least(entityId, motion.distance2());
			if (least > 0) {
				take.thin(least);
			}
			Crowd.shaped(System.nanoTime() - now);
		}
		Take take = k.takes[k.now];
		k.pics[k.now].forEach((texture, one) -> {
			if (!one.empty()) {
				sink.take(pose, texture, one);
			}
		});
		if (!take.empty()) {
			sink.take(pose, null, take);
		}
		if (now - keptSweep > 10_000_000_000L) { // wer weg ist, braucht keinen Platz mehr
			keptSweep = now;
			KEPT.values().removeIf(v -> now - v.at > 10_000_000_000L);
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
		if (id == null || arm == null || !Settings.CO_MINE.bool() || !Settings.CO_ARM_FP.bool()) {
			return;
		}
		pose.pushPose();
		arm.translateAndRotate(pose);
		look(style(id));
		// Zeit klein halten: als float waere currentTimeMillis()/50 so gross, dass sich die Animation kaum bewegt
		if (!CosmeticsXmas.armband(id, -1, pose, sink, light)) {
			armband(id, pose, sink, (System.currentTimeMillis() % 86_400_000L) / 50f, light);
		}
		look(0);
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

	static float wave(float t, float speed) {
		return (float) Math.sin(t * speed);
	}

	/** Weiche 0..1-Kurve. */
	static float smooth(float x) {
		x = Math.max(0, Math.min(1, x));
		return x * x * (3 - 2 * x);
	}

	/** Pseudo-Zufall 0..1 je Zahl (fuer feste Positionen). */
	static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	static float sq(float v) {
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
		if (pixel && Art.textured() && rigWings(entityId, id, pose, sink, t, hasCape, light)) {
			return;
		}
		WingShapes.Sprite made = pixel ? PixelWings.sprite(id, motion) : null;
		if (made != null) {
			// als Pixelbild, schwingt wie die anderen
		} else if (id.equals("glass_wings") || id.equals("obsidian_wings")) {
			CosmeticsGlass.wings(id, motion, WingPhysics.update(entityId, t, false, false, false, false), pose, sink, t, hasCape, light);
			return;
		} else if (id.equals("fir_wings")) {
			CosmeticsXmas.wings(id, motion, WingPhysics.update(entityId, t, false, false, false, false), pose, sink, t, hasCape, light);
			return;
		} else if (id.equals("seraph_wings") || id.equals("fallen_wings")) {
			CosmeticsAngel.wings(id, motion, WingPhysics.update(entityId, t, false, false, false, false), pose, sink, t, hasCape, light);
			return;
		} else if (CosmeticsNova.wings(id, motion, WingPhysics.update(entityId, t, false, false, false, false), pose, sink, t, hasCape, light)) {
			return;
		}
		WingShapes.Sprite sp = made != null ? made : WingShapes.get(id);
		if (sp == null) {
			return;
		}
		boolean butterfly = id.equals("butterfly") || id.equals("blue_morpho") || id.equals("sun_wings");
		boolean membrane = id.equals("dragon") || id.equals("bat") || id.equals("soul_wings") || id.equals("fire_wings") || id.equals("ice_wings");
		boolean hover = id.equals("crystal") || id.equals("mecha");
		boolean fairy = id.equals("fairy_wings");
		WingPhysics.State st = WingPhysics.update(entityId, t, butterfly, membrane, hover, fairy);
		float ph = st.phase;
		float amp = st.amp;
		float lag = (float) Math.cos(ph - 0.5f);
		// alle klappen ganz auf (zeigen nach aussen) und wieder zu; die Spitzen haengen der Bewegung hinterher
		float open = st.back(), lift = st.up(), bend = (fairy ? 1.2f : hover ? 0 : membrane ? 4.2f : butterfly ? 3f : 4.6f) * amp * lag * (1 - 0.7f * st.glide);
		float scale = made != null ? 1 : switch (id) {
			case "bat" -> 0.72f;
			case "forest_wings", "soul_wings" -> 0.86f;
			case "fire_wings", "ice_wings" -> 0.94f;
			case "sun_wings" -> 0.92f;
			case "blue_morpho" -> 1.12f;
			case "celestial_wings" -> 0.84f;
			case "fairy_wings" -> 0.9f;
			case "butterfly" -> 0.98f;
			case "crystal", "mecha" -> 0.8f;
			default -> 0.78f;
		};
		float drop = made != null ? 0 : switch (id) {
			case "blue_morpho" -> 2.2f;
			case "butterfly" -> 1.6f;
			case "angel", "sakura_wings", "dark_wings", "phoenix", "celestial_wings", "forest_wings" -> 4.5f;
			case "soul_wings" -> 3.2f;
			case "fire_wings", "ice_wings" -> 4f;
			case "sun_wings" -> 2f;
			case "fairy_wings" -> 1.2f;
			case "dragon", "bat" -> 3f;
			default -> 1.5f;
		};
		int style = look();
		if (pixel) {
			blocky = false; // schwingt wie der echte Fluegel, nur das Bild ist aus Pixeln
		}
		boolean fine = Art.textured() && !blocky;
		net.minecraft.resources.ResourceLocation tex = !fine ? null : made != null ? Art.made(made) : Art.wing(id, scale);
		if (fine && tex == null) {
			look(style);
			return; // das erste Bild ist gleich fertig
		}
		Mesh mesh = fine ? null : wingMesh(pixel ? PixelWings.still(id, made != null ? made : WingShapes.fine(id), made != null, scale) : sp, t, bend, light);
		// Welle, die vom Ansatz zu den Spitzen laeuft
		float ripple = hover ? 0 : (butterfly || fairy ? 0.45f : 1.05f) * (0.45f + 0.55f * Math.min(1.3f, amp));
		Soft sheet = fine ? wingSheet(made != null ? made : WingShapes.fine(id), bend, ripple, t, light, fairy ? 0.12f : 0.42f) : null;
		// direkt auf dem Ruecken (knapp ueber der Jacken-Ebene des Skins); mit Umhang hinter dem Umhang
		float z = st.depth(hasCape), hinge = st.hinge(hasCape);
		for (int s = -1; s <= 1; s += 2) {
			float o = open - s * st.turn; // beim Drehen bleibt der aeussere Fluegel zurueck
			pose.pushPose();
			pose.translate(s * hinge * PX, 2.0f * PX, z * PX);
			// negative Drehung um Y fuer die rechte Seite (s=+1 zeigt nach +x) dreht die Spitze nach HINTEN
			pose.mulPose(Axis.YP.rotationDegrees(-s * o));
			pose.mulPose(Axis.ZP.rotationDegrees(-s * lift));
			pose.mulPose(Axis.XP.rotationDegrees(butterfly ? 8 + st.sweep * 0.3f : 3)); // leicht nach hinten gekippt
			pose.scale(s * scale, scale, scale);
			pose.translate(0, drop * PX, 0);
			if (fine) {
				sheet.submit(sink, pose, light, tex);
			} else {
				mesh.submit(sink, pose);
			}
			if (blocky) {
				BlockCosmetics.wingFx(id, pose, sink, t);
			} else {
				wingFx(id, pose, sink, t);
			}
			pose.popPose();
		}
		look(style);
	}

	/** Pixel-Stil: Modell mit Knochen ({@link RigWings}), jede Feder bewegt sich einzeln. */
	private static boolean rigWings(int entityId, String id, PoseStack pose, Sink sink, float t, boolean hasCape, int light) {
		RigWings.Wing w = RigWings.get(id);
		if (w == null) {
			return false;
		}
		boolean butterfly = id.equals("butterfly") || id.equals("blue_morpho") || id.equals("sun_wings"), fairy = id.equals("fairy_wings");
		boolean membrane = id.equals("dragon") || id.equals("bat") || id.equals("soul_wings") || id.equals("fire_wings") || id.equals("ice_wings");
		WingPhysics.State st = WingPhysics.update(entityId, t, butterfly, membrane, id.equals("crystal") || id.equals("mecha"), fairy);
		float fold = st.fold(), lag = (float) Math.cos(st.phase - 0.5f) * (1 - 0.7f * st.glide), fan = 0.06f + 0.94f * (1 - fold) + 0.1f * st.spread;
		Runnable act = () -> w.pose(new RigWings.Pose(fold, fan, lag, st.amp, t));
		float open = st.back(), lift = st.up(), z = st.depth(hasCape), hinge = st.hinge(hasCape);
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * hinge * PX, 2.0f * PX, z * PX);
			pose.mulPose(Axis.YP.rotationDegrees(-s * (open - s * st.turn)));
			pose.mulPose(Axis.ZP.rotationDegrees(-s * lift));
			pose.mulPose(Axis.XP.rotationDegrees(butterfly ? 6 + st.sweep * 0.3f : 2));
			pose.scale(s, 1, 1);
			RigDraw.draw("wing/" + id, w.rig, act, pose, sink, light, 0.9f);
			wingFx(id, pose, sink, t);
			pose.popPose();
		}
		return true;
	}

	/** Fluegel als gebogene Flaeche mit feiner Textur: mehrere Lagen geben ihm Dicke, darueber die leuchtenden Teile. */
	private static Soft wingSheet(WingShapes.Sprite sp, float bend, float ripple, float t, int light, float thick) {
		Soft m = new Soft(light);
		boolean near = Soft.detail == 1;
		boolean low = Soft.detail < 0.4f;
		int gx = near ? 9 : low ? 5 : 7, gy = near ? 15 : low ? 6 : 10, w = gx + 1;
		float[] s = new float[w * (gy + 1) * 6];
		for (int j = 0; j <= gy; j++) {
			for (int i = 0; i <= gx; i++) {
				float u = sp.u0 + sp.w * sp.cell * i / gx, v = sp.v0 + sp.h * sp.cell * j / gy, b = Math.max(0, u) / sp.maxU;
				float arg = t * 0.13f - b * 4.4f + v * 0.13f, db = u > 0 ? 1 / sp.maxU : 0;
				float slope = 2 * bend * b * db + ripple * db * ((float) Math.sin(arg) - 4.4f * b * (float) Math.cos(arg)), down = ripple * b * 0.13f * (float) Math.cos(arg);
				float l = 1 / (float) Math.sqrt(1 + slope * slope + down * down);
				int o = (j * w + i) * 6;
				s[o] = u;
				s[o + 1] = v;
				s[o + 2] = bend * b * b + ripple * b * (float) Math.sin(arg) + thick / 2;
				// Normale nach oben geneigt: so bekommen die Federn das Licht von oben und wirken nicht grau
				float nx = -slope * l, ny = -down * l - 1.1f, nz = l, nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
				s[o + 3] = nx / nl;
				s[o + 4] = ny / nl;
				s[o + 5] = nz / nl;
			}
		}
		int lay = thick < 0.2f || Soft.detail < 0.7f ? 2 : near ? 4 : 3; // duenne Fluegel brauchen keine Zwischenlagen
		float[] front = s.clone(); // dieselbe Flaeche von vorn: auch dort kommt das Licht von oben
		for (int o = 0; o < front.length; o += 6) {
			front[o + 3] = -front[o + 3];
			front[o + 5] = -front[o + 5];
		}
		for (int k = 0; k < lay; k++) {
			float off = thick * (k / (lay - 1f) - 0.5f) * 1.5f;
			wingLayer(m, off < 0 ? front : s, gx, gy, Math.abs(off), 0);
		}
		wingLayer(m, s, gx, gy, -thick * 0.75f - 0.08f, 1);
		wingLayer(m, s, gx, gy, thick * 0.75f + 0.08f, 1);
		return m;
	}

	private static void wingLayer(Soft m, float[] s, int gx, int gy, float off, int layer) {
		int w = gx + 1;
		for (int j = 0; j < gy; j++) {
			for (int i = 0; i < gx; i++) {
				for (int c = 0; c < 4; c++) {
					int ci = i + (c == 1 || c == 2 ? 1 : 0), cj = j + (c >= 2 ? 1 : 0);
					m.uv((layer + ci / (float) gx) / 2, cj / (float) gy).at(s, cj * w + ci, off, false, -1, layer == 1);
				}
			}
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
				case "soul_wings" -> {
					float x = 5 + rnd(i * 5) * 16;
					fx.dot(x + wave(t * 0.1f + i, 1f), 8 - life * 22, 0.5f, 0.24f, alpha(mix(0xFFD8FFFF, 0xFF35D6EE, life), 1 - life), true);
				}
				case "fire_wings" -> {
					float x = 3 + rnd(i * 5) * 15;
					fx.dot(x + wave(t * 0.12f + i, 1f), 10 - life * 26, 0.6f, 0.24f, alpha(mix(0xFFFFE89A, 0xFFFF6A1A, life), 1 - life), true);
				}
				case "ice_wings" -> {
					float x = 3 + rnd(i * 5) * 15;
					fx.dot(x + wave(t * 0.07f + i, 1f) * 1.4f, -12 + life * 26, 0.7f, 0.22f, alpha(mix(0xFFFFFFFF, 0xFF7AD8F4, life), 1 - life), true);
				}
				case "sun_wings" -> {
					float x = 4 + rnd(i * 9) * 13, k = 0.5f + 0.5f * wave(t * 0.15f + i * 2, 1f);
					fx.dot(x + wave(t * 0.05f + i, 1f) * 1.5f, -8 + life * 18, 1f, 0.18f, alpha(0xFFFFE08A, k * (1 - life)), true);
				}
				case "forest_wings" -> {
					if (i < 5) {
						float x = 4 + rnd(i * 9) * 16, k = 0.5f + 0.5f * wave(t * 0.13f + i * 2, 1f);
						fx.dot(x + wave(t * 0.05f + i, 1f) * 2, -8 + rnd(i + 5) * 18 + wave(t * 0.04f + i * 3, 1f) * 1.5f, 1.3f, 0.22f, alpha(0xFFFFF08A, k), true);
					}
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

	/** Feld-Aufteilung mit Textur; ohne (Vorschau im Launcher) ein grobes Farbraster. */
	private static final int CGX = 9, CGY = 15, CW = 40, CH = 64;

	/** Umhang als Stoff ({@link CapeCloth}): aussen das animierte Bild aus {@link CapeArt}, innen eine dunkle Seite. */
	private static void cape(String id, PoseStack pose, Sink sink, float t, int light) {
		if (pixel && Art.textured() && PixelWings.cape(id) != null) {
			blocky = false;
			try {
				realCape(id, pose, sink, t, light);
			} finally {
				look(2);
			}
			return;
		}
		if (CosmeticsGlass.isCape(id)) {
			motion.mesh(id, () -> CosmeticsGlass.cape(id, CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, 10, 22, 1, 1, 1), 10, 22, t))
					.submit(sink, pose, light);
			return;
		}
		if (CosmeticsAngel.isCape(id)) {
			motion.mesh(id, () -> CosmeticsAngel.cape(id, CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, CosmeticsAngel.GX, CosmeticsAngel.GY, 1, 1, 1), t))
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
		if (pixel) { // Stoff wie in echt, das Bild aus feinen Pixeln
			blocky = false;
			try {
				realCape(id, pose, sink, t, light);
			} finally {
				look(2);
			}
			return;
		}
		if (blocky) {
			motion.mesh(id, () -> BlockCosmetics.pixelCape(id, t)).submit(sink, pose, light);
			return;
		}
		realCape(id, pose, sink, t, light);
	}

	private static void realCape(String id, PoseStack pose, Sink sink, float t, int light) {
		if (!Art.textured()) {
			motion.mesh(id, () -> pixelCape(id, t)).submit(sink, pose, light);
			return;
		}
		net.minecraft.resources.ResourceLocation tex = Art.cape(id);
		if (tex == null) {
			return; // das erste Bild ist gleich fertig
		}
		motion.mesh(id, () -> {
			float[] s = CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, CGX, CGY, 1, 1, 1);
			Soft m = new Soft(0);
			for (int layer = 0; layer < 2; layer++) {
				sheet(m, s, CGX, CGY, layer == 0 ? 0.36f : 0.42f, false, layer);
			}
			return m;
		}).submit(sink, pose, light, tex);
		motion.mesh(id + "/in", () -> {
			float[] s = CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, CGX, CGY, 1, 1, 1);
			Soft m = new Soft(0);
			int inner = capeInner(id), w = CGX + 1;
			for (int j = 0; j < CGY; j++) {
				for (int i = 0; i < CGX; i++) {
					int k = j * w + i, d = k + w;
					m.at(s, k, -0.36f, true, inner, false).at(s, k + 1, -0.36f, true, inner, false).at(s, d + 1, -0.36f, true, inner, false).at(s, d, -0.36f, true, inner, false);
				}
			}
			CosmeticsGlass.borders(m, s, CGX, CGY, 0.36f, inner, false);
			return m;
		}).submit(sink, pose, light);
	}

	/** Flaeche mit einem Bild aus {@link Art}; layer 0 = Bild, 1 = seine leuchtenden Teile. Spalte 0 liegt links, von hinten gesehen. */
	private static void sheet(Soft m, float[] s, int gx, int gy, float off, boolean flip, int layer) {
		int w = gx + 1;
		for (int j = 0; j < gy; j++) {
			for (int i = 0; i < gx; i++) {
				for (int c = 0; c < 4; c++) {
					int ci = i + (c == 0 || c == 3 ? 1 : 0), cj = j + (c >= 2 ? 1 : 0);
					m.uv((layer + 1 - ci / (float) gx) / 2, cj / (float) gy).at(s, cj * w + ci, off, flip, -1, layer == 1);
				}
			}
		}
	}

	/** Nur Farben: das Bild als feines Raster auf dem Stoff. */
	private static Soft pixelCape(String id, float t) {
		float[] s = CapeCloth.surface(motion, partRoot, partBody, partLegR, partLegL, CW, CH, 1, 1, 1);
		int[] base = new int[CW * CH], light = new int[CW * CH];
		CapeArt.paint(id, t, CW, CH, base, light);
		Soft m = new Soft(0);
		int w = CW + 1, inner = capeInner(id);
		for (int cy = 0; cy < CH; cy++) {
			for (int cx = 0; cx < CW; cx++) {
				int i = cy * CW + cx, k = cy * w + CW - cx, d = k + w;
				boolean glow = light[i] >>> 24 > 128;
				m.at(s, k, 0.36f, false, base[i], glow).at(s, k - 1, 0.36f, false, base[i], glow).at(s, d - 1, 0.36f, false, base[i], glow).at(s, d, 0.36f, false, base[i], glow);
			}
		}
		for (int j = 0; j < CH; j += 4) {
			for (int i = 0; i < CW; i += 4) {
				int k = j * w + i, d = k + 4 * w;
				m.at(s, k, -0.36f, true, inner, false).at(s, k + 4, -0.36f, true, inner, false).at(s, d + 4, -0.36f, true, inner, false).at(s, d, -0.36f, true, inner, false);
			}
		}
		CosmeticsGlass.borders(m, s, CW, CH, 0.36f, inner, false);
		return m;
	}

	static int capeInner(String id) {
		return switch (id) {
			case "soul_cape" -> 0xFF0A0D14;
			case "fire_cape" -> 0xFF1E0B10;
			case "ice_cape" -> 0xFF0E1E46;
			case "sun_cape" -> 0xFF7A3040;
			case "forest_cape" -> 0xFF17331F;
			case "heaven_cape" -> 0xFFE8E2D4;
			case "fallen_cape" -> 0xFF17131B;
			case "santa_cape" -> 0xFF8E1420;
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

	// ---- Huete (Kopf: x -4..4, y -8..0, z -4..4) ----

	/** Pixel-Stil: Modell mit Knochen ({@link RigWear}), falls es eins gibt. */
	private static boolean rigWear(String id, PoseStack pose, Sink sink, float t, int light) {
		RigWear.Wear w = pixel && Art.textured() ? RigWear.get(id) : null;
		if (w == null) {
			return false;
		}
		RigDraw.draw("wear/" + id, w.rig, () -> w.pose(new RigWear.Act(t, motion.tipX, motion.tipZ, motion.headX, motion.headZ)), pose, sink, light, 0.5f);
		return true;
	}

	private static void hat(String id, PoseStack pose, Sink sink, float t, int light) {
		if (rigWear(id, pose, sink, t, light)) {
			return;
		}
		if (CosmeticsWild.hat(id, motion, pose, sink, t, light) || CosmeticsMyth.hat(id, motion, pose, sink, t, light)) {
			return;
		}
		if (blocky) {
			BlockCosmetics.hat(id, pose, sink, t, light);
			return;
		}
		if (CosmeticsXmas.hat(id, motion, pose, sink, light) || CosmeticsGlass.hat(id, motion, pose, sink, t, light) || CosmeticsNova.hat(id, motion, pose, sink, t, light)
				|| CosmeticsFine.hat(id, motion, pose, sink, t, light) || CosmeticsPlus.hat(id, pose, sink, t, light)) {
			return;
		}
		Mesh m = new Mesh(light);
		switch (id) {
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
			case "cat_ears", "bunny_ears" -> {
				ears(id, pose, sink, t, light);
				return;
			}
			default -> { }
		}
		m.submit(sink, pose);
	}

	/** Spitzes Ohr mit gewoelbter Rueckseite und rosa Innenseite. */
	private static void ear(Soft m, float w, float h, float deep, int fur, int furTop, int in, int inTop) {
		int n = 10;
		for (int part = 0; part < 2; part++) {
			float k = part == 0 ? 1 : 0.66f, zf = part == 0 ? 0 : -0.12f;
			int lo = part == 0 ? fur : in, hi = part == 0 ? furTop : inTop;
			for (int face = 0; face < (part == 0 ? 2 : 1); face++) {
				for (int i = 0; i < n; i++) {
					for (int j = 0; j < 5; j++) {
						float[][] p = new float[4][];
						for (int c = 0; c < 4; c++) {
							float u = (i + (c == 1 || c == 2 ? 1 : 0)) / (float) n * 2 - 1, v = (j + (c >= 2 ? 1 : 0)) / 5f;
							float half = w * k * (1 - (float) Math.pow(v, 1.25)), bulge = (1 - u * u) * (1 - v) * deep;
							p[c] = new float[]{u * half, 0.15f - v * h * (part == 0 ? 1 : 0.8f) - (part == 0 ? 0 : 0.2f), face == 0 ? zf - (part == 0 ? 0.25f * bulge : 0.12f * bulge) : bulge};
						}
						int a = mix(lo, hi, j / 5f), b = mix(lo, hi, (j + 1) / 5f);
						m.quad(p[0], p[1], p[2], p[3], a, a, b, b, false);
					}
				}
			}
		}
	}

	/** Langes Ohr: ovaler Schlauch entlang der Punkte. */
	private static void bunny(Soft m, float[] c, int n, float w, float d, float front, int lo, int hi) {
		int around = 12;
		float[][][] p = new float[n + 1][around + 1][];
		for (int j = 0; j <= n; j++) {
			float k = j / (float) n, r = (float) Math.sqrt(Math.max(0, 1 - Math.pow(Math.abs(k * 2 - 1), 3))) * (0.86f + 0.14f * k);
			for (int i = 0; i <= around; i++) {
				double a = i * Math.PI * 2 / around;
				p[j][i] = new float[]{c[j * 3] + (float) Math.cos(a) * w * r, c[j * 3 + 1], c[j * 3 + 2] + front + (float) Math.sin(a) * d * r};
			}
		}
		for (int j = 0; j < n; j++) {
			int a = mix(lo, hi, j / (float) n), b = mix(lo, hi, (j + 1) / (float) n);
			for (int i = 0; i < around; i++) {
				m.quad(p[j][i], p[j][i + 1], p[j + 1][i + 1], p[j + 1][i], a, a, b, b, false);
			}
		}
	}

	private static void ears(String id, PoseStack pose, Sink sink, float t, int light) {
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			switch (id) {
				case "cat_ears" -> {
					pose.translate(s * 2.5f * PX, -7.9f * PX, 0);
					// Zucken: kurz und nur ab und zu, beide Ohren leicht versetzt
					float tw = Math.max(0, wave(t * 0.045f + s * 0.4f, 1f) - 0.93f) * 14;
					pose.mulPose(Axis.ZP.rotationDegrees(s * (10 + 25 * tw) + motion.headZ * 0.4f));
					pose.mulPose(Axis.XP.rotationDegrees(motion.headX * 0.55f)); // Ohren legen sich im Fahrtwind an
					Soft m = new Soft(light);
					ear(m, 1.85f, 3.9f, 0.75f, 0xFF1F1F26, 0xFF45454F, 0xFFD9708F, 0xFFFFC4D4);
					m.submit(sink, pose);
				}
				default -> { // bunny_ears
					pose.translate(s * 1.8f * PX, -7.8f * PX, 0.5f * PX);
					pose.mulPose(Axis.XP.rotationDegrees(-10 - 3 * wave(t * 0.08f + s, 1f) + motion.headX));
					pose.mulPose(Axis.ZP.rotationDegrees(s * 10 + motion.headZ * 0.8f));
					// ein Ohr knickt weich nach hinten um, die Spitzen schwingen nach
					int n = 14;
					float[] c = new float[(n + 1) * 3];
					float a = 0, b = 0, x = 0, y = 0, z = 0, fold = (s > 0 ? -62 : 5 * wave(t, 0.13f)) + motion.tipX * 1.1f, side = motion.tipZ * 0.9f;
					for (int i = 0; i <= n; i++) {
						c[i * 3] = x;
						c[i * 3 + 1] = y;
						c[i * 3 + 2] = z;
						float k = i / (float) n, h = k * k * (3 - 2 * k);
						a = (float) Math.toRadians(fold * h);
						b = (float) Math.toRadians(side * h);
						x += (float) Math.sin(b) * 0.58f;
						y -= (float) (Math.cos(a) * Math.cos(b)) * 0.58f;
						z -= (float) Math.sin(a) * 0.58f;
					}
					Soft m = new Soft(light);
					bunny(m, c, n, 1.15f, 0.42f, 0, 0xFFE3E3EA, 0xFFFFFFFF);
					bunny(m, c, n, 0.62f, 0.12f, -0.36f, 0xFFF08CA8, 0xFFFFC6D4);
					m.submit(sink, pose);
				}
			}
			pose.popPose();
		}
	}

	// ---- Schuhe (Bein: x -2..2, y 0..12, z -2..2; side +1 rechts, -1 links) ----

	private static void shoe(String id, PoseStack pose, Sink sink, float t, int light, int side) {
		if (pixel && Art.textured() && RigWear.get(id) != null) { // der linke Schuh ist gespiegelt
			pose.pushPose();
			pose.scale(side, 1, 1);
			rigWear(id, pose, sink, t, light);
			pose.popPose();
			return;
		}
		if (CosmeticsAngel.shoe(id, pose, sink, t, light, side) || CosmeticsWild.shoe(id, pose, sink, t, light, side) || CosmeticsMyth.shoe(id, pose, sink, t, light, side)) {
			return;
		}
		if (blocky) {
			BlockCosmetics.shoe(id, pose, sink, t, light, side);
			return;
		}
		if (CosmeticsXmas.shoe(id, pose, sink, light) || CosmeticsNova.shoe(id, motion, pose, sink, t, light, side)
				|| PetsFine.shoe(id, pose, sink, t, light, side)) {
			return;
		}
		Mesh m = new Mesh(light);
		CosmeticsGlass.shoe(id, m, t, side);
		m.submit(sink, pose);
	}

	// ---- Stirnbaender ----

	private static void headband(String id, PoseStack pose, Sink sink, float t, int light) {
		if (rigWear(id, pose, sink, t, light)) {
			return;
		}
		if (CosmeticsAngel.headband(id, motion, pose, sink, t)) {
			return;
		}
		if (blocky) {
			BlockCosmetics.headband(id, pose, sink, t, light);
			return;
		}
		if (CosmeticsFine.headband(id, pose, sink, t, light)) {
			return;
		}
		PetsFine.headband(id, pose, sink, t, light);
		if (id.equals("ninja")) {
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
		if (rigWear(id, pose, sink, t, light)) {
			return;
		}
		if (blocky) {
			BlockCosmetics.armband(id, pose, sink, t, light);
			return;
		}
		// etwas groesser als der Aermel des Skins (Arm-Mitte liegt bei x = -1)
		pose.translate(-1f * PX, 0, 0);
		pose.scale(1.1f, 1f, 1.1f);
		pose.translate(1f * PX, 0, 0);
		PetsFine.armband(id, pose, sink, t, light);
	}

	// ---- Auren (um den Koerper; Koerper-Mitte bei y=6) ----

	private static void aura(String id, PoseStack pose, Sink sink, float t) {
		if (CosmeticsAngel.aura(id, motion, pose, sink, t) || CosmeticsWild.aura(id, motion, pose, sink, t) || CosmeticsMyth.aura(id, motion, pose, sink, t)) {
			return;
		}
		if (blocky) {
			BlockCosmetics.aura(id, pose, sink, t);
			return;
		}
		if (CosmeticsXmas.aura(id, motion, pose, sink, t) || CosmeticsNova.aura(id, motion, pose, sink, t)) {
			return;
		}
		if (id.equals("koi")) {
			CosmeticsGlass.koi(motion, pose, sink, t);
			return;
		}
		CosmeticsFine.aura(id, pose, sink, t);
	}

	// ---- Neue Cosmetics (JenoXx+ Shop): Frost, Celestial, Comet, Slime, Ember Dragon, Bubbles ----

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
			float roam = tiled ? 0.12f : 1; // in der Kachel bleibt es in der Mitte, sonst wird es abgeschnitten
			pose.translate((-11 + motion.petX * roam) * PX, (-5 + bob + motion.petY * roam) * PX, (2 + motion.petZ * roam) * PX);
			float calm = 1 - Math.min(1, Math.abs(motion.windZ) * 0.3f);
			pose.mulPose(Axis.YP.rotationDegrees(lim(motion.windX * 12, 50) + wave(t, 0.05f) * 15 * calm));
			pose.mulPose(Axis.ZP.rotationDegrees(lim(motion.petX * 2.2f, 28)));
			pose.mulPose(Axis.XP.rotationDegrees(lim(motion.windZ * 3 + motion.windY * 2, 22)));
		}
		petModel(id, pose, sink, t, light);
	}

	/** Schrittphase und Tempo (0..1) des Haustiers, das gerade in der Welt gezeichnet wird; NaN = Vorschau im Menue. */
	static float petStep = Float.NaN, petMove;

	static float petStep(float t) {
		return Float.isNaN(petStep) ? t * 0.62f : petStep;
	}

	/** Bewegt sich das Tier gerade wirklich in der Welt (statt im Menue)? */
	static boolean petReal() {
		return !Float.isNaN(petStep);
	}

	static float petMove() {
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
	static void paw(Mesh m, float x0, float z0, float x1, float z1, float h, int color, float t, float phase) {
		float a = petStep(t) + phase, k = petMove(), up = Math.max(0, (float) Math.sin(a)) * 0.9f * k, z = (float) Math.cos(a) * 0.9f * k;
		m.add(x0, -h - up, z0 + z, x1, -up, z1 + z, color);
	}

	static void petModel(String id, PoseStack pose, Sink sink, float t, int light) {
		if (CosmeticsAngel.pet(id, motion, pose, sink, t, light) || CosmeticsWild.pet(id, motion, pose, sink, t, light) || CosmeticsMyth.pet(id, motion, pose, sink, t, light)) {
			return;
		}
		if (blocky) {
			BlockCosmetics.petModel(id, pose, sink, t, light);
			return;
		}
		if (CosmeticsNova.pet(id, motion, pose, sink, t, light)
				|| PetsFine.pet(id, pose, sink, t, light)) {
			return;
		}
		if (id.equals("reindeer")) {
			CosmeticsXmas.reindeer(pose, sink, t, light);
		} else if (id.equals("paper_crane")) {
			CosmeticsGlass.crane(pose, sink, t, light);
		}
	}

	static float lim(float x, float m) {
		return Math.max(-m, Math.min(m, x));
	}

	/** Blinzeln: kurz geschlossen (true) etwa alle 4 Sekunden. */
	static boolean blink(float t, int seed) {
		return (t + seed * 13) % 80 < 3;
	}

}