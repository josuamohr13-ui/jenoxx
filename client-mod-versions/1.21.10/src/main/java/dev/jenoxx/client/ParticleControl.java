package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Particles: jede Partikel-Art einzeln an/aus, Menge (0-500 %) und Groesse; dazu Treffer-Effekte.
 * Gespeichert als "id=an,menge,groesse;..." (nur Arten, die vom Standard abweichen).
 */
public final class ParticleControl {
	public static final String BLOCK_BREAK = "jenoxx:block_break";
	public static final String BLOCK_CRACK = "jenoxx:block_crack";

	/** {an (0/1), Menge %, Groesse %} */
	private static final Map<String, int[]> TYPES = new HashMap<>();
	private static String loadedFrom = null;
	private static final ThreadLocal<Boolean> INSIDE = ThreadLocal.withInitial(() -> false);

	private ParticleControl() {}

	// ---- Daten ----

	private static void ensure() {
		String d = Settings.PT_DATA.getText();
		if (d.equals(loadedFrom)) {
			return;
		}
		loadedFrom = d;
		TYPES.clear();
		for (String part : d.split(";")) {
			int eq = part.indexOf('=');
			if (eq <= 0) {
				continue;
			}
			String[] v = part.substring(eq + 1).split(",");
			if (v.length < 3) {
				continue;
			}
			try {
				TYPES.put(part.substring(0, eq), new int[]{Integer.parseInt(v[0]), Integer.parseInt(v[1]), Integer.parseInt(v[2])});
			} catch (NumberFormatException ignored) {
				// kaputter Eintrag
			}
		}
	}

	public static int[] get(String id) {
		ensure();
		int[] v = TYPES.get(id);
		return v != null ? v : new int[]{1, 100, 100};
	}

	public static void set(String id, int on, int amount, int size) {
		ensure();
		if (on == 1 && amount == 100 && size == 100) {
			TYPES.remove(id);
		} else {
			TYPES.put(id, new int[]{on, amount, size});
		}
		StringBuilder sb = new StringBuilder();
		for (Map.Entry<String, int[]> e : TYPES.entrySet()) {
			int[] v = e.getValue();
			sb.append(e.getKey()).append('=').append(v[0]).append(',').append(v[1]).append(',').append(v[2]).append(';');
		}
		loadedFrom = sb.toString();
		Settings.PT_DATA.setText(loadedFrom);
	}

	public static void resetAll() {
		TYPES.clear();
		loadedFrom = "";
		Settings.PT_DATA.setText("");
		Settings.save();
	}

	/** Alle Partikel-Arten (Spiel + Block-Partikel), alphabetisch. */
	public static List<String> allIds() {
		List<String> out = new ArrayList<>();
		for (ResourceLocation k : BuiltInRegistries.PARTICLE_TYPE.keySet()) {
			out.add(k.toString());
		}
		out.add(BLOCK_BREAK);
		out.add(BLOCK_CRACK);
		out.sort((a, b) -> nice(a).compareToIgnoreCase(nice(b)));
		return out;
	}

	/** "minecraft:soul_fire_flame" -> "Soul Fire Flame". */
	public static String nice(String id) {
		if (id.equals(BLOCK_BREAK)) {
			return "Block breaking";
		}
		if (id.equals(BLOCK_CRACK)) {
			return "Block hitting (cracks)";
		}
		String p = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		StringBuilder sb = new StringBuilder();
		for (String w : p.split("_")) {
			if (w.isEmpty()) {
				continue;
			}
			if (sb.length() > 0) {
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		String ns = id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft";
		return ns.equals("minecraft") || ns.equals("jenoxx") ? sb.toString() : sb + " (" + ns + ")";
	}

	// ---- Hooks ----

	/** Wie oft soll eine Partikel erscheinen? 0 = gar nicht, 1 = normal, 2+ = mehrfach. */
	private static int copies(String id) {
		int[] v = get(id);
		if (v[0] == 0) {
			return 0;
		}
		double total = Settings.PT_AMOUNT.get() / 100.0 * v[1] / 100.0;
		int whole = (int) Math.floor(total);
		double frac = total - whole;
		return whole + (ThreadLocalRandom.current().nextDouble() < frac ? 1 : 0);
	}

	/** Vor ParticleEngine.createParticle: -1 = normal weiter, 0 = verwerfen, n = so oft erzeugen. */
	public static int before(ParticleOptions options, double x, double y, double z) {
		Hooks.particles = true;
		if (FarCull.hideParticle(x, y, z)) {
			return 0;
		}
		if (!Settings.PARTICLES.enabled || INSIDE.get()) {
			return -1;
		}
		ResourceLocation key = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
		String id = key == null ? "" : key.toString();
		if (Settings.PT_OWN_POTION.bool() && options.getType() == ParticleTypes.ENTITY_EFFECT) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null && mc.options.getCameraType().isFirstPerson()) {
				double dx = x - mc.player.getX();
				double dz = z - mc.player.getZ();
				double dy = y - mc.player.getY();
				if (dx * dx + dz * dz < 1.2 && dy > -0.5 && dy < 2.5) {
					return 0;
				}
			}
		}
		return copies(id);
	}

	/** Groesse fuer eine neu erzeugte Partikel. */
	public static float size(ParticleOptions options) {
		if (!Settings.PARTICLES.enabled) {
			return 1f;
		}
		ResourceLocation key = BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
		int[] v = get(key == null ? "" : key.toString());
		return Settings.PT_SIZE.get() / 100f * v[2] / 100f;
	}

	/** Fuer Block-Partikel (Abbauen / Anschlagen). */
	public static int blockCopies(boolean breaking) {
		Hooks.particles = true;
		if (!Settings.PARTICLES.enabled || INSIDE.get()) {
			return -1;
		}
		return copies(breaking ? BLOCK_BREAK : BLOCK_CRACK);
	}

	public static void runInside(Runnable r) {
		INSIDE.set(true);
		try {
			r.run();
		} finally {
			INSIDE.set(false);
		}
	}

	/** Fabric AttackEntityCallback (auch im Client): Treffer-Partikel bei jedem Schlag. */
	public static InteractionResult onAttack(Player player, Entity target) {
		Minecraft mc = Minecraft.getInstance();
		if (!Settings.PARTICLES.enabled || player != mc.player || target == null || !player.level().isClientSide()) {
			return InteractionResult.PASS;
		}
		int n = Settings.PT_HIT_MULT.get();
		for (int i = 0; i < n; i++) {
			if (Settings.PT_CRIT.bool()) {
				mc.particleEngine.createTrackingEmitter(target, ParticleTypes.CRIT);
			}
			if (Settings.PT_SHARP.bool()) {
				mc.particleEngine.createTrackingEmitter(target, ParticleTypes.ENCHANTED_HIT);
			}
		}
		return InteractionResult.PASS;
	}
}
