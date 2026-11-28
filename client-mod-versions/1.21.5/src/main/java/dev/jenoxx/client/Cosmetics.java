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
 * JenoXx Cosmetics: Fluegel, Umhaenge, Armbaender, Stirnbaender und Haustiere - alle aus kleinen Wuerfeln gebaut
 * und animiert. Dieser Teil ist fuer alle Minecraft-Versionen gleich; nur CosmeticsLayer (das Einhaengen in den
 * Spieler-Renderer) unterscheidet sich je Version.
 * Andere JenoXx-Spieler sehen deine Auswahl ueber den Freunde-Server (COS / JXCOS).
 */
public final class Cosmetics {
	public enum Slot {
		WINGS("Wings"), CAPE("Capes"), ARMBAND("Armbands"), HEADBAND("Headbands"), PET("Pets");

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
			new Item("galaxy", Slot.CAPE, "Galaxy Cape", "Twinkling stars"),
			new Item("flame", Slot.CAPE, "Flame Cape", "Flickering fire"),
			new Item("rainbow", Slot.CAPE, "Rainbow Cape", "Scrolling colours"),
			new Item("ocean", Slot.CAPE, "Ocean Cape", "Rolling waves"),
			new Item("jenoxx", Slot.CAPE, "JenoXx Cape", "Blue with a shine"),
			new Item("red", Slot.ARMBAND, "Red Armband", "Classic red band"),
			new Item("gold", Slot.ARMBAND, "Gold Armband", "Gold with a gem"),
			new Item("rainbow_band", Slot.ARMBAND, "Rainbow Armband", "Cycling colours"),
			new Item("glow", Slot.ARMBAND, "Glow Armband", "Pulses in the dark"),
			new Item("ninja", Slot.HEADBAND, "Ninja Headband", "Tails in the wind"),
			new Item("sport", Slot.HEADBAND, "Sport Headband", "White with a stripe"),
			new Item("rainbow_head", Slot.HEADBAND, "Rainbow Headband", "Cycling colours"),
			new Item("halo", Slot.HEADBAND, "Halo", "Floating golden ring"),
			new Item("cube", Slot.PET, "Cube Buddy", "Bouncy little cube"),
			new Item("ghost", Slot.PET, "Little Ghost", "Friendly and floaty"),
			new Item("dragonling", Slot.PET, "Dragonling", "Tiny flapping dragon"),
			new Item("bee", Slot.PET, "Robo Bee", "Buzzes around you"),
			new Item("spirit", Slot.PET, "Fire Spirit", "Orbiting embers"));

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

	public static void clear(Slot slot) {
		Map<Slot, String> m = new EnumMap<>(Slot.class);
		m.putAll(local());
		m.remove(slot);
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

	/**
	 * Einstieg aus CosmeticsLayer: Koerperteile in Modell-Lage (root darf null sein, bei 1.21/1.21.1 gibt es keinen).
	 * @param age   Alter in Ticks (fuer Animationen)
	 * @param walk  Laufgeschwindigkeit 0..1
	 */
	public static void render(int entityId, PoseStack pose, Sink sink, ModelPart root, ModelPart head, ModelPart body,
							  ModelPart rightArm, ModelPart leftArm, float age, float walk, int light) {
		Map<Slot, String> lo = loadoutFor(entityId);
		if (lo.isEmpty()) {
			return;
		}
		Hooks.cosmetics = true;
		float t = age + entityId * 7.3f; // jeder Spieler etwas versetzt
		for (Map.Entry<Slot, String> e : lo.entrySet()) {
			ModelPart part = switch (e.getKey()) {
				case HEADBAND -> head;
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
			switch (e.getKey()) {
				case WINGS -> wings(e.getValue(), pose, sink, t, walk, light);
				case CAPE -> cape(e.getValue(), pose, sink, t, walk, light);
				case ARMBAND -> armband(e.getValue(), pose, sink, t, light);
				case HEADBAND -> headband(e.getValue(), pose, sink, t, light);
				case PET -> pet(e.getValue(), pose, sink, t, light);
			}
			pose.popPose();
		}
	}

	private static final float PX = 1f / 16f;

	// ---- Farben ----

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

	private static float wave(float t, float speed) {
		return (float) Math.sin(t * speed);
	}

	// ---- Fluegel ----

	private static void wings(String id, PoseStack pose, Sink sink, float t, float walk, int light) {
		boolean butterfly = id.equals("butterfly");
		float flap = wave(t, butterfly ? 0.32f : 0.16f + walk * 0.12f);
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.5f * PX, 2.5f * PX, 2.3f * PX);
			pose.mulPose(Axis.YP.rotationDegrees(s * (butterfly ? 30 + 28 * flap : 28 + 16 * flap)));
			pose.mulPose(Axis.ZP.rotationDegrees(s * -14));
			pose.scale(s, 1f, 1f);
			Mesh m = new Mesh(light);
			switch (id) {
				case "dragon" -> dragonWing(m);
				case "butterfly" -> butterflyWing(m, t);
				case "phoenix" -> featherWing(m, t, true);
				default -> featherWing(m, t, false);
			}
			m.submit(sink, pose);
			pose.popPose();
		}
	}

	private static final int[] FEATHER_LEN = {6, 9, 11, 12, 11, 8};

	private static void featherWing(Mesh m, float t, boolean fire) {
		int bone = fire ? 0xFFFF8A1E : 0xFFF7F9FF;
		if (fire) {
			m.glow(0, -1, 0, 14, 0.6f, 0.9f, bone);
		} else {
			m.add(0, -1, 0, 14, 0.6f, 0.9f, bone);
		}
		for (int k = 0; k < FEATHER_LEN.length; k++) {
			float x0 = 0.6f + k * 2.3f;
			float len = FEATHER_LEN[k];
			if (fire) {
				float f = 0.5f + 0.5f * wave(t * 0.3f + k, 1f);
				int base = mix(0xFFFF4A12, 0xFFFFC21E, f);
				int tip = mix(0xFFFFE45C, 0xFFFF7A1A, f);
				m.glow(x0, 0.3f, 0.1f, x0 + 2.4f, len - 3, 0.7f, base);
				m.glow(x0 + 0.2f, len - 3, 0.1f, x0 + 2.2f, len, 0.7f, tip);
			} else {
				int c = k % 2 == 0 ? 0xFFF4F7FF : 0xFFE6EBF5;
				m.add(x0, 0.3f, 0.1f, x0 + 2.4f, len - 2, 0.7f, c);
				m.add(x0 + 0.2f, len - 2, 0.1f, x0 + 2.2f, len, 0.7f, 0xFFD3DCEC);
			}
		}
	}

	private static void dragonWing(Mesh m) {
		int bone = 0xFF2B1B2E;
		int skin = 0xD08E1D30;
		m.add(0, -1, 0, 15, 0.6f, 1f, bone);
		float[] spoke = {4.5f, 9f, 13.5f};
		float[] len = {10, 12, 8};
		for (int i = 0; i < spoke.length; i++) {
			m.add(spoke[i], 0, 0.1f, spoke[i] + 0.7f, len[i], 0.9f, bone);
		}
		for (float x = 0; x < 15; x += 1f) {
			float l = x < 4.5f ? 6 + x * 0.9f : x < 9 ? 10 + (x - 4.5f) * 0.45f : 12 - (x - 9) * 0.8f;
			m.add(x, 0.4f, 0.3f, x + 1f, Math.max(2, l - 0.5f), 0.6f, skin);
		}
	}

	private static void butterflyWing(Mesh m, float t) {
		float cell = 1.5f;
		for (float x = 0; x < 13; x += cell) {
			for (float y = -9; y < 9; y += cell) {
				float cx = x + cell / 2;
				float cy = y + cell / 2;
				boolean upper = sq((cx - 6.5f) / 6.5f) + sq((cy + 3) / 6f) <= 1f;
				boolean lower = sq((cx - 4.5f) / 4.5f) + sq((cy - 4.5f) / 4.5f) <= 1f;
				if (!upper && !lower) {
					continue;
				}
				float d = (float) Math.sqrt(sq(cx - 2) + sq(cy));
				boolean edge = upper && sq((cx - 6.5f) / 6.5f) + sq((cy + 3) / 6f) > 0.72f
						|| !upper && sq((cx - 4.5f) / 4.5f) + sq((cy - 4.5f) / 4.5f) > 0.66f;
				int c = edge ? 0xF0202028 : hsv(0.55f + d * 0.035f + t * 0.004f, 0.75f, 1f, 0xE0);
				m.add(x, y, 0.2f, x + cell, y + cell, 0.6f, c);
			}
		}
		m.add(0, -2, 0, 1, 6, 1, 0xFF202028);
	}

	private static float sq(float v) {
		return v * v;
	}

	// ---- Umhaenge ----

	private static final String[] J_LOGO = {"11111", "00010", "00010", "00010", "00010", "10010", "01100", "00000"};

	private static void cape(String id, PoseStack pose, Sink sink, float t, float walk, int light) {
		pose.translate(0, 0, 2.35f * PX);
		float ang = 7 + Math.min(walk, 1f) * 50 + wave(t, 0.08f) * 3;
		pose.mulPose(Axis.XP.rotationDegrees(ang));
		Mesh m = new Mesh(light);
		for (int cx = 0; cx < 5; cx++) {
			for (int cy = 0; cy < 8; cy++) {
				float x0 = 3 - cx * 2; // Spalte 0 links, von hinten gesehen (Modell-x zeigt nach links)
				float y0 = cy * 2;
				int c;
				boolean glow = false;
				switch (id) {
					case "galaxy" -> {
						c = mix(0xFF1B1140, 0xFF35166A, cy / 7f);
						if ((cx * 7 + cy * 13) % 9 == 0) {
							c = mix(c, 0xFFFFFFFF, 0.5f + 0.5f * wave(t * 0.2f + cx * 3 + cy, 1f));
						}
					}
					case "flame" -> {
						float heat = cy / 7f + wave(t * 0.4f + cx * 1.7f + cy, 1f) * 0.15f;
						c = heat < 0.5f ? mix(0xFF7A0E0E, 0xFFFF5A1A, heat * 2) : mix(0xFFFF5A1A, 0xFFFFD43A, (heat - 0.5f) * 2);
						glow = true;
					}
					case "rainbow" -> c = hsv(cy / 8f - t * 0.01f, 0.8f, 1f, 0xFF);
					case "ocean" -> c = hsv(0.56f + 0.03f * wave(cx + t * 0.05f, 1f), 0.8f,
							0.55f + 0.25f * wave(cx * 0.9f + cy * 0.6f - t * 0.15f, 1f), 0xFF);
					default -> { // jenoxx
						c = J_LOGO[cy].charAt(cx) == '1' ? 0xFFFFFFFF : 0xFF2F7FE0;
						if (Math.floorMod(cx + cy - (int) (t * 0.25f), 12) == 0) {
							c = mix(c, 0xFFFFFFFF, 0.45f);
						}
					}
				}
				if (glow) {
					m.glow(x0, y0, 0, x0 + 2, y0 + 2, 1, c);
				} else {
					m.add(x0, y0, 0, x0 + 2, y0 + 2, 1, c);
				}
			}
		}
		m.submit(sink, pose);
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
				int g = mix(0xFF1FB8FF, 0xFFB8F2FF, 0.5f + 0.5f * wave(t, 0.15f));
				java.util.Arrays.fill(c, g);
				glow = true;
			}
			default -> java.util.Arrays.fill(c, 0xFFD2312F);
		}
		ring(m, -3.4f, 1.4f, -2.4f, 2.4f, 0.4f, y0, y1, c, glow);
		if (id.equals("gold")) {
			m.glow(-1.4f, y0 + 0.2f, -2.75f, -0.6f, y1 - 0.2f, -2.35f, 0xFF3FE0E8);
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

	// ---- Stirnbaender (Kopf) ----

	private static void headband(String id, PoseStack pose, Sink sink, float t, int light) {
		Mesh m = new Mesh(light);
		if (id.equals("halo")) {
			float bob = wave(t, 0.1f) * 0.4f;
			int n = 16;
			for (int i = 0; i < n; i++) {
				double a = Math.toRadians(i * 360.0 / n + t * 2);
				float x = (float) Math.cos(a) * 4.2f;
				float z = (float) Math.sin(a) * 4.2f;
				m.glow(x - 0.6f, -11.2f + bob, z - 0.6f, x + 0.6f, -10.6f + bob, z + 0.6f, 0xFFFFD54A);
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
		if (id.equals("ninja")) {
			m.add(-0.8f, -6.3f, 4.4f, 0.8f, -4.7f, 5.3f, 0xFF8E1820); // Knoten
			for (int tail = -1; tail <= 1; tail += 2) {
				for (int i = 0; i < 4; i++) {
					float sway = wave(t * 0.3f + i * 0.7f + tail, 1f) * 0.5f * i;
					float z = 5.2f + i * 1.5f;
					float y = -5.6f + i * 0.9f;
					float x = tail * (0.5f + i * 0.35f) + sway;
					m.add(x - 0.5f, y, z, x + 0.5f, y + 0.9f, z + 1.6f, 0xFFB3202A);
				}
			}
		}
		m.submit(sink, pose);
	}

	// ---- Haustiere (schweben neben dir) ----

	private static void pet(String id, PoseStack pose, Sink sink, float t, int light) {
		float bob = wave(t, 0.12f) * 1.2f;
		pose.translate(-11 * PX, (-5 + bob) * PX, 2 * PX);
		pose.mulPose(Axis.YP.rotationDegrees(wave(t, 0.05f) * 15));
		switch (id) {
			case "ghost" -> ghost(pose, sink, t, light);
			case "dragonling" -> dragonling(pose, sink, t, light);
			case "bee" -> bee(pose, sink, t, light);
			case "spirit" -> spirit(pose, sink, t);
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

	private static void cube(PoseStack pose, Sink sink, float t, int light) {
		float squash = 1f - 0.15f * Math.abs(wave(t, 0.25f));
		pose.pushPose();
		pose.scale(1f / squash, squash, 1f / squash);
		Mesh m = new Mesh(light);
		m.add(-2.5f, -5, -2.5f, 2.5f, 0, 2.5f, 0xD09B59FF);
		m.add(-1.5f, -4, -1.5f, 1.5f, -1, 1.5f, 0xFF6E2FD6);
		eyes(m, -3.6f, -2.5f, 1.2f, 0xFFFFFFFF, 0xFF15121F);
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
		m.add(-1.4f, -4.6f, -2.1f, -0.6f, -3.4f, -2f, 0xFF1A1A24);
		m.add(0.6f, -4.6f, -2.1f, 1.4f, -3.4f, -2f, 0xFF1A1A24);
		m.add(-0.4f, -2.8f, -2.1f, 0.4f, -2.2f, -2f, 0xFF1A1A24);
		m.submit(sink, pose);
	}

	private static void dragonling(PoseStack pose, Sink sink, float t, int light) {
		Mesh m = new Mesh(light);
		int green = 0xFF3FA34D;
		m.add(-1.3f, -3, -2.5f, 1.3f, -0.5f, 2.5f, green);               // Koerper
		m.add(-1.2f, -4.2f, -5, 1.2f, -1.8f, -2.5f, green);              // Kopf
		m.add(-0.7f, -3.2f, -6.2f, 0.7f, -2.1f, -5, 0xFF358C41);         // Schnauze
		m.add(-1.3f, -3.9f, -5.05f, -0.5f, -3.3f, -4.95f, 0xFFFFD54A);    // Augen
		m.add(0.5f, -3.9f, -5.05f, 1.3f, -3.3f, -4.95f, 0xFFFFD54A);
		m.add(-0.5f, -4.8f, -4, -0.1f, -4.2f, -3.4f, 0xFFE8E1C8);        // Hoerner
		m.add(0.1f, -4.8f, -4, 0.5f, -4.2f, -3.4f, 0xFFE8E1C8);
		m.add(-0.5f, -1.8f, 2.5f, 0.5f, -0.9f, 5.5f, green);              // Schwanz
		m.submit(sink, pose);
		float flap = wave(t, 0.45f) * 35;
		for (int s = -1; s <= 1; s += 2) {
			pose.pushPose();
			pose.translate(s * 1.3f * PX, -2.8f * PX, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(s * (-20 + flap)));
			pose.scale(s, 1, 1);
			new Mesh(light).add(0, -0.2f, -1.5f, 4.5f, 0.2f, 1.5f, 0xD0C8452F).submit(sink, pose);
			pose.popPose();
		}
	}

	private static void bee(PoseStack pose, Sink sink, float t, int light) {
		Mesh m = new Mesh(light);
		for (int i = 0; i < 4; i++) {
			int c = i % 2 == 0 ? 0xFFF2C12E : 0xFF2A2420;
			m.add(-1.5f, -3.5f, -2 + i, 1.5f, -0.5f, -1 + i, c);
		}
		m.add(-1.2f, -3.2f, -3, 1.2f, -0.8f, -2, 0xFF2A2420);             // Kopf
		eyes(m, -2.9f, -3, 0.6f, 0xFF7FE8FF, 0xFF0F3A4A);
		m.glow(-0.2f, -2.2f, 2, 0.2f, -1.8f, 2.8f, 0xFFFF5A3A);          // Stachel (leuchtet)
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
		m.submit(sink, pose);
	}
}
