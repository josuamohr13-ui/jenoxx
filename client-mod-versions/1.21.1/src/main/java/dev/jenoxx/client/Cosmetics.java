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
		WINGS("Wings"), CAPE("Capes"), HAT("Hats"), HEADBAND("Head"), ARMBAND("Armbands"), AURA("Auras"), PET("Pets");

		public final String title;

		Slot(String title) {
			this.title = title;
		}
	}

	public record Item(String id, Slot slot, String name, String desc) {}

	public static final List<Item> ITEMS = List.of(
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
			new Item("ocean", Slot.CAPE, "Ocean Cape", "Rolling waves"),
			new Item("jenoxx", Slot.CAPE, "JenoXx Cape", "Blue with a shine"),
			new Item("sunset", Slot.CAPE, "Sunset Cape", "Orange to purple"),
			new Item("matrix", Slot.CAPE, "Matrix Cape", "Falling green code"),
			new Item("sakura", Slot.CAPE, "Sakura Cape", "Drifting petals"),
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
			new Item("ufo", Slot.PET, "Mini UFO", "Spinning lights"));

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
		return encode(local());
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
				Item it = item(part.substring(c + 1).trim());
				if (it != null && it.slot() == s) {
					m.put(s, it.id());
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

	/** Auswahl fuer ein Spieler-Entity (eigener Spieler: lokale Auswahl, andere: vom Server). */
	public static Map<Slot, String> loadoutFor(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && entityId == mc.player.getId()) {
			return local();
		}
		if (!Settings.CO_OTHERS.bool() || mc.level == null) {
			return Map.of();
		}
		Entity e = mc.level.getEntity(entityId);
		if (!(e instanceof Player)) {
			return Map.of();
		}
		Map<Slot, String> m = REMOTE.get(e.getName().getString().toLowerCase(Locale.ROOT));
		return m != null ? m : Map.of();
	}

	/** Traegt der Spieler einen JenoXx-Umhang? Dann entfaellt der normale Minecraft-Umhang (CapeLayer-Mixin). */
	public static boolean hidesVanillaCape(int entityId) {
		return loadoutFor(entityId).containsKey(Slot.CAPE);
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
	record Cube(float x0, float y0, float z0, float x1, float y1, float z1, int argb, int light) {}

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
			sink.submit(pose, (p, vc) -> {
				for (Cube c : list) {
					float[][] corners = BoxMesh.corners(c.x0(), c.y0(), c.z0(), c.x1(), c.y1(), c.z1());
					for (int side = 0; side < 6; side++) {
						BoxMesh.flatFace(vc, p, corners, side, 0.5f, 0.5f, c.argb(), c.light(), OverlayTexture.NO_OVERLAY);
					}
				}
			});
		}
	}

	/** Umhang-Physik von Minecraft (wie beim normalen Umhang): Neigung beim Laufen, Flattern, Seitenneigung. */
	public record CapeMotion(float lean, float flap, float lean2) {
		public static final CapeMotion NONE = new CapeMotion(0, 0, 0);
	}

	/**
	 * Einstieg aus CosmeticsLayer: Koerperteile in Modell-Lage (root darf null sein, bei 1.21/1.21.1 gibt es keinen).
	 * @param age   Alter in Ticks (fuer Animationen)
	 * @param walk  Laufgeschwindigkeit 0..1
	 */
	public static void render(int entityId, PoseStack pose, Sink sink, ModelPart root, ModelPart head, ModelPart body,
							  ModelPart rightArm, ModelPart leftArm, float age, float walk, CapeMotion cape, int light) {
		Map<Slot, String> lo = loadoutFor(entityId);
		if (lo.isEmpty()) {
			return;
		}
		Hooks.cosmetics = true;
		float t = age + entityId * 7.3f; // jeder Spieler etwas versetzt
		boolean hasCape = lo.containsKey(Slot.CAPE);
		for (Map.Entry<Slot, String> e : lo.entrySet()) {
			ModelPart part = switch (e.getKey()) {
				case HEADBAND, HAT -> head;
				case ARMBAND -> rightArm;
				default -> body;
			};
			if (part == null || !part.visible) {
				continue;
			}
			pose.pushPose();
			if (root != null) {
				root.translateAndRotate(pose);
			}
			part.translateAndRotate(pose);
			String id = e.getValue();
			switch (e.getKey()) {
				case WINGS -> wings(id, pose, sink, t, walk, hasCape, light);
				case CAPE -> cape(id, pose, sink, t, walk, cape == null ? CapeMotion.NONE : cape, light);
				case HAT -> hat(id, pose, sink, t, light);
				case HEADBAND -> headband(id, pose, sink, t, light);
				case ARMBAND -> armband(id, pose, sink, t, light);
				case AURA -> aura(id, pose, sink, t);
				case PET -> pet(id, pose, sink, t, walk, light);
			}
			pose.popPose();
		}
	}

	private static final float PX = 1f / 16f;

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
	private static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	private static float sq(float v) {
		return v * v;
	}

	// ---- Fluegel ----

	private static void wings(String id, PoseStack pose, Sink sink, float t, float walk, boolean hasCape, int light) {
		boolean butterfly = id.equals("butterfly");
		boolean small = id.equals("bat");
		float speed = butterfly ? 0.32f : 0.15f + walk * 0.12f;
		// Fluegelschlag: schneller Abschlag, langsames Ausholen (wirkt natuerlicher als ein reiner Sinus)
		float ph = (t * speed) % ((float) Math.PI * 2);
		float flap = (float) Math.sin(ph + 0.35f * Math.sin(ph));
		float open = butterfly ? 22 + 26 * flap : 18 + 18 * flap; // Grad nach hinten
		float lift = butterfly ? 4 * flap : 6 + 8 * flap;         // Spitzen nach oben
		float z = hasCape ? 3.6f : 2.4f;                            // hinter einem Umhang
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.0f * PX, 2.0f * PX, z * PX);
			// negative Drehung um Y fuer die rechte Seite (s=+1 zeigt nach +x) dreht die Spitze nach HINTEN
			pose.mulPose(Axis.YP.rotationDegrees(-s * open));
			pose.mulPose(Axis.ZP.rotationDegrees(-s * lift));
			pose.mulPose(Axis.XP.rotationDegrees(8)); // leicht nach hinten gekippt
			pose.scale(s, 1f, 1f);
			if (small) {
				pose.scale(0.7f, 0.7f, 0.7f);
			}
			if (butterfly) {
				// Schmetterlingsfluegel sitzen um ihre Mitte - nach unten schieben, sonst ragen sie ueber die Schultern
				pose.translate(0, 5.5f * PX, 0);
				pose.scale(0.85f, 0.85f, 0.85f);
			}
			switch (id) {
				case "dragon", "bat" -> membraneWing(pose, sink, light, id.equals("bat") ? 0xFF1E1A22 : 0xFF2B1B2E,
						id.equals("bat") ? 0xC03A3046 : 0xD08E1D30, t, flap);
				case "butterfly" -> butterflyWing(pose, sink, light, t);
				case "crystal" -> crystalWing(pose, sink, t);
				case "mecha" -> mechaWing(pose, sink, light, t);
				default -> featherWing(pose, sink, light, t, flap, id.equals("phoenix"));
			}
			pose.popPose();
		}
	}

	private static final int[] FEATHER_LEN = {6, 9, 11, 12, 11, 8};

	/** Federn haengen am Knochen und schwingen verzoegert nach (jede Feder ein bisschen spaeter). */
	private static void featherWing(PoseStack pose, Sink sink, int light, float t, float flap, boolean fire) {
		Mesh bone = new Mesh(light);
		if (fire) {
			bone.glow(0, -1, 0, 14, 0.6f, 0.9f, 0xFFFF8A1E);
		} else {
			bone.add(0, -1, 0, 14, 0.6f, 0.9f, 0xFFF7F9FF);
		}
		bone.submit(sink, pose);
		for (int k = 0; k < FEATHER_LEN.length; k++) {
			float x0 = 0.6f + k * 2.3f;
			float len = FEATHER_LEN[k];
			pose.pushPose();
			pose.translate((x0 + 1.2f) * PX, 0, 0.4f * PX);
			pose.mulPose(Axis.XP.rotationDegrees(-6 * flap - 4 * wave(t * 0.15f - k * 0.5f, 1f)));
			Mesh m = new Mesh(light);
			if (fire) {
				float f = 0.5f + 0.5f * wave(t * 0.3f + k, 1f);
				m.glow(-1.2f, 0.3f, -0.3f, 1.2f, len - 3, 0.3f, mix(0xFFFF4A12, 0xFFFFC21E, f));
				m.glow(-1.0f, len - 3, -0.3f, 1.0f, len, 0.3f, mix(0xFFFFE45C, 0xFFFF7A1A, f));
				if (rnd(k + (int) (t / 6)) > 0.6f) { // Funken
					m.glow(-0.3f, len + 0.5f + (t % 6) * 0.6f, -0.3f, 0.3f, len + 1.1f + (t % 6) * 0.6f, 0.3f, 0xFFFFD43A);
				}
			} else {
				m.add(-1.2f, 0.3f, -0.3f, 1.2f, len - 2, 0.3f, k % 2 == 0 ? 0xFFF4F7FF : 0xFFE6EBF5);
				m.add(-1.0f, len - 2, -0.3f, 1.0f, len, 0.3f, 0xFFD3DCEC);
			}
			m.submit(sink, pose);
			pose.popPose();
		}
	}

	private static void membraneWing(PoseStack pose, Sink sink, int light, int bone, int skin, float t, float flap) {
		Mesh m = new Mesh(light);
		m.add(0, -1, 0, 15, 0.6f, 1f, bone);
		m.add(14.5f, -2.2f, 0.2f, 15.5f, -0.8f, 0.8f, bone); // Kralle
		float[] spoke = {4.5f, 9f, 13.5f};
		float[] len = {10, 12, 8};
		for (int i = 0; i < spoke.length; i++) {
			m.add(spoke[i], 0, 0.1f, spoke[i] + 0.7f, len[i], 0.9f, bone);
		}
		// Haut zwischen den Knochen, beult sich im Fluegelschlag leicht nach hinten
		for (float x = 0; x < 15; x += 1f) {
			float l = x < 4.5f ? 6 + x * 0.9f : x < 9 ? 10 + (x - 4.5f) * 0.45f : 12 - (x - 9) * 0.8f;
			float bulge = (float) Math.sin(x / 15f * Math.PI) * 0.6f * flap;
			m.add(x, 0.4f, 0.3f + bulge, x + 1f, Math.max(2, l - 0.5f), 0.6f + bulge, skin);
		}
		m.submit(sink, pose);
	}

	private static void butterflyWing(PoseStack pose, Sink sink, int light, float t) {
		Mesh m = new Mesh(light);
		float cell = 1.5f;
		for (float x = 0; x < 13; x += cell) {
			for (float y = -9; y < 9; y += cell) {
				float cx = x + cell / 2;
				float cy = y + cell / 2;
				float up = sq((cx - 6.5f) / 6.5f) + sq((cy + 3) / 6f);
				float lo = sq((cx - 4.5f) / 4.5f) + sq((cy - 4.5f) / 4.5f);
				if (up > 1f && lo > 1f) {
					continue;
				}
				float d = (float) Math.sqrt(sq(cx - 2) + sq(cy));
				boolean edge = up <= 1f ? up > 0.72f : lo > 0.66f;
				boolean spot = up <= 1f && sq(cx - 8) + sq(cy + 4) < 3.5f;
				int c = edge ? 0xF0202028 : spot ? 0xF0FFFFFF : hsv(0.55f + d * 0.035f + t * 0.004f, 0.75f, 1f, 0xE0);
				m.add(x, y, 0.2f, x + cell, y + cell, 0.6f, c);
			}
		}
		m.add(0, -2, 0, 1, 6, 1, 0xFF202028);
		m.submit(sink, pose);
	}

	private static void crystalWing(PoseStack pose, Sink sink, float t) {
		Mesh m = new Mesh(FULL_BRIGHT);
		float[][] shards = {{1, 0, 8}, {3.5f, -1, 12}, {6, -2, 14}, {8.5f, -2.5f, 12}, {11, -2, 9}, {13, -1.5f, 6}};
		for (int i = 0; i < shards.length; i++) {
			float x = shards[i][0], y = shards[i][1], len = shards[i][2];
			float shine = 0.5f + 0.5f * wave(t * 0.12f - i * 0.8f, 1f);
			int c = mix(0xA060D8FF, 0xE0E8FBFF, shine);
			// Spitzer Splitter: nach unten schmaler werdend
			for (int seg = 0; seg < 4; seg++) {
				float w = 1.2f - seg * 0.25f;
				float y0 = y + seg * len / 4, y1 = y + (seg + 1) * len / 4;
				m.glow(x - w, y0, 0.1f, x + w, y1, 0.7f, c);
			}
		}
		m.glow(0, -1.5f, 0, 14, -0.7f, 0.8f, 0xE0B8F0FF);
		m.submit(sink, pose);
	}

	private static void mechaWing(PoseStack pose, Sink sink, int light, float t) {
		Mesh m = new Mesh(light);
		int metal = 0xFF5A6273, dark = 0xFF2E333D;
		m.add(0, -1.2f, 0, 13, 0.8f, 1.2f, dark);
		for (int i = 0; i < 4; i++) {
			float x = 1 + i * 3.2f;
			float len = 11 - i * 1.6f;
			m.add(x, 0.8f, 0.2f, x + 2.6f, len, 0.9f, metal);
			float pulse = 0.5f + 0.5f * wave(t * 0.25f - i * 0.9f, 1f);
			m.glow(x + 1.1f, 1.5f, -0.05f, x + 1.5f, len - 0.8f, 0.25f, mix(0xFF1F6FFF, 0xFF7FE8FF, pulse));
		}
		m.glow(12.4f, -1.6f, 0.2f, 13.6f, -0.6f, 1, 0xFFFF4A4A); // Lampe
		m.submit(sink, pose);
	}

	// ---- Umhaenge ----

	private static final String[] J_LOGO = {"11111", "00010", "00010", "00010", "00010", "10010", "01100", "00000"};
	private static final int ROWS = 8;

	/**
	 * Umhang wie der normale Minecraft-Umhang (gleiche Physik: Neigung beim Laufen, Flattern), zusaetzlich in
	 * 8 Streifen, die leicht wellenfoermig nachschwingen. Der normale Umhang wird dafuer ausgeblendet.
	 */
	private static void cape(String id, PoseStack pose, Sink sink, float t, float walk, CapeMotion cm, int light) {
		pose.translate(0, 0, 2.05f * PX);
		pose.mulPose(Axis.XP.rotationDegrees(6 + cm.lean() / 2f + cm.flap()));
		pose.mulPose(Axis.ZP.rotationDegrees(cm.lean2() / 2f));
		pose.mulPose(Axis.YP.rotationDegrees(-cm.lean2() / 2f));
		float amp = 1.2f + Math.min(1f, cm.lean() / 60f + walk) * 3.5f;
		for (int cy = 0; cy < ROWS; cy++) {
			if (cy > 0) {
				pose.mulPose(Axis.XP.rotationDegrees(amp * wave(t * 0.22f - cy * 0.7f, 1f) * cy / ROWS));
			}
			Mesh m = new Mesh(light);
			for (int cx = 0; cx < 5; cx++) {
				float x0 = 3 - cx * 2; // Spalte 0 links, von hinten gesehen (Modell-x zeigt nach links)
				int[] c = capeColor(id, cx, cy, t);
				if (c[1] == 1) {
					m.glow(x0, 0, 0, x0 + 2, 2, 1, c[0]);
				} else {
					m.add(x0, 0, 0, x0 + 2, 2, 1, c[0]);
				}
			}
			m.submit(sink, pose);
			pose.translate(0, 2 * PX, 0);
		}
	}

	/** {Farbe, leuchtet(1/0)} einer Zelle (cx 0..4, cy 0..7). */
	private static int[] capeColor(String id, int cx, int cy, float t) {
		switch (id) {
			case "galaxy" -> {
				int c = mix(0xFF1B1140, 0xFF35166A, cy / 7f);
				if ((cx * 7 + cy * 13) % 9 == 0) {
					return new int[]{mix(c, 0xFFFFFFFF, 0.5f + 0.5f * wave(t * 0.2f + cx * 3 + cy, 1f)), 1};
				}
				return new int[]{c, 0};
			}
			case "flame" -> {
				float heat = cy / 7f + wave(t * 0.4f + cx * 1.7f + cy, 1f) * 0.15f;
				return new int[]{heat < 0.5f ? mix(0xFF7A0E0E, 0xFFFF5A1A, heat * 2) : mix(0xFFFF5A1A, 0xFFFFD43A, (heat - 0.5f) * 2), 1};
			}
			case "rainbow" -> {
				return new int[]{hsv(cy / 8f - t * 0.01f, 0.8f, 1f, 0xFF), 0};
			}
			case "ocean" -> {
				return new int[]{hsv(0.56f + 0.03f * wave(cx + t * 0.05f, 1f), 0.8f,
						0.55f + 0.25f * wave(cx * 0.9f + cy * 0.6f - t * 0.15f, 1f), 0xFF), 0};
			}
			case "sunset" -> {
				float f = cy / 7f + 0.08f * wave(t * 0.05f + cx, 1f);
				return new int[]{f < 0.5f ? mix(0xFFFFB13A, 0xFFFF5A5A, f * 2) : mix(0xFFFF5A5A, 0xFF5A2A8C, (f - 0.5f) * 2), 0};
			}
			case "matrix" -> {
				float head = (t * 0.18f + rnd(cx) * 8) % 11; // fallender "Tropfen" je Spalte
				float d = head - cy;
				int c = d >= 0 && d < 1 ? 0xFFB8FFB8 : d >= 0 && d < 4 ? mix(0xFF22C24A, 0xFF0A3A14, d / 4) : 0xFF07140A;
				return new int[]{c, d >= 0 && d < 4 ? 1 : 0};
			}
			case "sakura" -> {
				int base = mix(0xFFFFD6E4, 0xFFF5A3C0, cy / 7f);
				float petal = (t * 0.08f + rnd(cx * 31) * 8) % 9;
				return new int[]{Math.abs(petal - cy) < 0.6f ? 0xFFFFFFFF : base, 0};
			}
			case "lava" -> {
				boolean crack = (cx + cy * 2) % 5 == 0 || (cx * 3 + cy) % 7 == 0;
				if (crack) {
					return new int[]{mix(0xFFFF4A12, 0xFFFFC43A, 0.5f + 0.5f * wave(t * 0.12f + cx + cy, 1f)), 1};
				}
				return new int[]{mix(0xFF2A1410, 0xFF3A1C14, (cx + cy) % 2), 0};
			}
			case "checker" -> {
				int c = (cx + cy) % 2 == 0 ? 0xFF15151A : 0xFFF4F4F8;
				if (Math.floorMod(cx - cy + (int) (t * 0.2f), 10) == 0) {
					c = mix(c, 0xFF8CBBFF, 0.5f);
				}
				return new int[]{c, 0};
			}
			default -> { // jenoxx
				int c = J_LOGO[cy].charAt(cx) == '1' ? 0xFFFFFFFF : 0xFF2F7FE0;
				if (Math.floorMod(cx + cy - (int) (t * 0.25f), 12) == 0) {
					c = mix(c, 0xFFFFFFFF, 0.45f);
				}
				return new int[]{c, 0};
			}
		}
	}

	// ---- Huete (Kopf: x -4..4, y -8..0, z -4..4) ----

	private static void hat(String id, PoseStack pose, Sink sink, float t, int light) {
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
					int c = i % 2 == 0 ? 0xFF3D8BFF : 0xFFFFD54A;
					m.add(-w, -9 - (i + 1) * 1.1f, -w, w, -9 - i * 1.1f, w, c);
				}
				m.add(-3.6f, -9f, -3.6f, 3.6f, -8f, 3.6f, 0xFFFF5A8C);
				float bob = wave(t, 0.3f) * 0.3f;
				m.dot(0, -16.4f + bob, 0, 0.9f, 0xFFFFFFFF, false);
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
				pose.mulPose(Axis.XP.rotationDegrees(25 + 8 * wave(t, 0.12f)));
				pose.mulPose(Axis.ZP.rotationDegrees(6 * wave(t, 0.09f)));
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
					pose.mulPose(Axis.ZP.rotationDegrees(s * (8 + 25 * tw)));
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
					pose.mulPose(Axis.XP.rotationDegrees(-12 - 6 * wave(t * 0.08f + s, 1f)));
					pose.mulPose(Axis.ZP.rotationDegrees(s * 10));
					Mesh lower = new Mesh(light);
					lower.add(-0.9f, -4f, -0.5f, 0.9f, 0, 0.5f, 0xFFF4F4F8);
					lower.add(-0.5f, -3.6f, -0.6f, 0.5f, -0.4f, -0.5f, 0xFFF2A0B8);
					lower.submit(sink, pose);
					pose.translate(0, -4f * PX, 0);
					// ein Ohr knickt weich nach hinten um
					pose.mulPose(Axis.XP.rotationDegrees(s > 0 ? 55 + 10 * wave(t, 0.1f) : 8 * wave(t, 0.13f)));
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

	// ---- Stirnbaender ----

	private static void headband(String id, PoseStack pose, Sink sink, float t, int light) {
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
		ring(m, -4.45f, 4.45f, -4.45f, 4.45f, 0.45f, -6.2f, -4.8f, c, false);
		if (id.equals("sport")) {
			m.add(-4.5f, -5.65f, -4.5f, 4.5f, -5.35f, -4.4f, 0xFF2F7FE0);
		}
		m.submit(sink, pose);
		if (id.equals("ninja")) {
			new Mesh(light).add(-0.8f, -6.3f, 4.4f, 0.8f, -4.7f, 5.3f, 0xFF8E1820).submit(sink, pose); // Knoten
			for (int tail = -1; tail <= 1; tail += 2) {
				pose.pushPose();
				pose.translate(tail * 0.4f * PX, -5.5f * PX, 5.2f * PX);
				for (int i = 0; i < 5; i++) {
					// jedes Glied dreht sich ein wenig weiter - wirkt wie ein flatterndes Band
					pose.mulPose(Axis.XP.rotationDegrees(14 + 10 * wave(t * 0.35f - i * 0.8f + tail, 1f)));
					pose.mulPose(Axis.YP.rotationDegrees(tail * (8 + 6 * wave(t * 0.27f - i * 0.6f, 1f))));
					new Mesh(light).add(-0.5f, 0, 0, 0.5f, 0.6f, 1.6f, i % 2 == 0 ? 0xFFB3202A : 0xFFA21C25).submit(sink, pose);
					pose.translate(0, 0, 1.5f * PX);
				}
				pose.popPose();
			}
		}
	}

	// ---- Armbaender (rechter Arm) ----

	private static void armband(String id, PoseStack pose, Sink sink, float t, int light) {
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

	// ---- Haustiere (schweben neben dir) ----

	private static void pet(String id, PoseStack pose, Sink sink, float t, float walk, int light) {
		float bob = wave(t, 0.12f) * 1.2f;
		// beim Laufen etwas zurueckbleiben und nach vorn neigen
		pose.translate(-11 * PX, (-5 + bob) * PX, (2 + walk * 4) * PX);
		pose.mulPose(Axis.XP.rotationDegrees(-walk * 15));
		pose.mulPose(Axis.YP.rotationDegrees(wave(t, 0.05f) * 15));
		switch (id) {
			case "ghost" -> ghost(pose, sink, t, light);
			case "dragonling" -> dragonling(pose, sink, t, light);
			case "bee" -> bee(pose, sink, t, light);
			case "spirit" -> spirit(pose, sink, t);
			case "penguin" -> penguin(pose, sink, t, light);
			case "owl" -> owl(pose, sink, t, light);
			case "jellyfish" -> jellyfish(pose, sink, t);
			case "ufo" -> ufo(pose, sink, t, light);
			default -> cube(pose, sink, t, light);
		}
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
		float hop = Math.abs(wave(t, 0.2f));
		float squash = 0.82f + 0.3f * hop;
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
		pose.mulPose(Axis.ZP.rotationDegrees(8 * wave(t, 0.2f))); // watscheln
		Mesh m = new Mesh(light);
		m.add(-1.8f, -5.5f, -1.5f, 1.8f, -0.5f, 1.5f, 0xFF1C1E26);
		m.add(-1.3f, -4.6f, -1.6f, 1.3f, -0.8f, -1.5f, 0xFFF2F4F8);
		m.add(-0.4f, -4.4f, -2.4f, 0.4f, -3.9f, -1.5f, 0xFFF2A030);
		m.add(-1.2f, -0.5f, -1.6f, -0.2f, 0, -0.2f, 0xFFF2A030);
		m.add(0.2f, -0.5f, -1.6f, 1.2f, 0, -0.2f, 0xFFF2A030);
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
		m.add(-0.9f, -0.3f, -0.8f, -0.3f, 0.2f, 0.2f, 0xFFE0A030);
		m.add(0.3f, -0.3f, -0.8f, 0.9f, 0.2f, 0.2f, 0xFFE0A030);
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
}
