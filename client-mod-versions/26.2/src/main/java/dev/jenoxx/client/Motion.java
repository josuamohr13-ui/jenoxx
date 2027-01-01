package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Bewegung eines Spielers fuer die Cosmetics-Physik: Fahrtwind, Drehen, Nicken - einmal je Tick gemessen und je Bild
 * geglaettet. Dazu fertige Federn fuer Kleinteile (Ohren, Bommel, Hutspitze), das Nachziehen der Haustiere und alle
 * Stoffe ({@link Cloth}) des Spielers. Achsen wie im Modell: x = links, y = unten, z = hinten, in Pixeln (1/16 Block).
 */
final class Motion {
	/** Haltung der Pixel-Modelle dieses Spielers. */
	final java.util.Map<String, RigDraw.Mesh> poses = new java.util.HashMap<>();
	private static final Map<Integer, Motion> ALL = new ConcurrentHashMap<>();
	private static final int GUI = 1 << 30;

	/** Aufnahme fuer den Launcher: eigene Zeit statt der echten. */
	static double exportTime;
	private static Motion export;

	static void endExport() {
		export = null;
	}

	private final int entityId;
	private final boolean gui;
	private long last;
	private long used;
	/** Laufende Zeit in Ticks (steht still, wenn das Spiel pausiert). */
	double time;
	/** Fahrtwind: Gegenteil der Bewegung (Pixel je Tick). */
	float windX, windY, windZ;
	/** Dasselbe ohne den Wind im Stehen: nur die echte Bewegung (fuer Umhaenge). */
	private float ownX, ownZ, tOwnX, tOwnZ;
	/** Drehen des Koerpers und Kopfes (Grad je Tick), Nicken des Kopfes. */
	float turn, headTurn, headNod;
	/** Zusaetzlicher Abstand am Ruecken (Brustpanzer). */
	float armor;
	private float tX, tY, tZ, tTurn, tHead, tNod, tArmor;
	/** Kopf-Federn in Grad: x = nach vorn/hinten, z = zur Seite. tip folgt head noch etwas traeger. */
	float headX, headZ, tipX, tipZ;
	private final float[] v = new float[4];
	/** Versatz des Haustiers zu seinem Platz. */
	float petX, petY, petZ;
	private float pvX, pvY, pvZ;
	private final Map<String, Cloth> cloths = new HashMap<>();
	private final Map<String, Mesh> meshes = new HashMap<>();
	/** Abstand zur Kamera im Quadrat (Bloecke). */
	private double far;

	private record Mesh(Soft soft, double at) {}

	private Motion(int entityId, boolean gui) {
		this.entityId = entityId;
		this.gui = gui;
		if (gui) {
			tZ = windZ = tOwnZ = ownZ = 2.2f;
		}
	}

	/** Eigene Bewegung eines Haustiers in der Welt (gefuettert von PetWorld). */
	static Motion forPet(int owner) {
		return new Motion(owner, false);
	}

	boolean gui() {
		return gui;
	}

	double distance2() {
		return far;
	}

	void drive(float x, float y, float z) {
		tX = x;
		tY = y;
		tZ = z;
	}

	/** Zustand eines Spielers, auf das aktuelle Bild weitergerechnet. Menue-Vorschauen haben einen eigenen. */
	static Motion of(int entityId, int light) {
		if (PreviewExport.exporting) {
			if (export == null) {
				export = new Motion(entityId, true);
			}
			while (export.time < exportTime) {
				export.time += 0.5;
				export.sample(Minecraft.getInstance());
				export.windX = export.tX;
				export.windZ = export.tZ;
				export.ownX = export.tOwnX;
				export.ownZ = export.tOwnZ;
				export.springs(0.5f);
			}
			return export;
		}
		boolean gui = EmotePreview.isPreview(entityId)
				|| light == Cosmetics.FULL_BRIGHT && Minecraft.getInstance().gui.screen() != null;
		Motion m = ALL.computeIfAbsent(gui ? entityId | GUI : entityId, k -> {
			Motion n = new Motion(entityId, gui);
			n.sample(Minecraft.getInstance());
			return n;
		});
		m.advance();
		return m;
	}

	/** Jeden Tick: Bewegung messen, lange nicht gezeichnete Spieler vergessen. */
	static void tick(Minecraft mc) {
		if (ALL.isEmpty()) {
			return;
		}
		long now = System.nanoTime();
		ALL.values().removeIf(m -> now - m.used > 5_000_000_000L);
		for (Motion m : ALL.values()) {
			m.sample(mc);
		}
	}

	private void sample(Minecraft mc) {
		if (gui) {
			// Vorschau: leichte Brise, damit man die Physik auch im Menue sieht
			tZ = 3f + 3.4f * (float) Math.sin(time * 0.10472); // genau eine Runde in 60 Ticks (Schleife im Shop)
			tX = 2.6f * (float) Math.sin(time * 0.10472 + 1);
			tOwnX = tX;
			tOwnZ = tZ;
			return;
		}
		Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
		if (e == null) {
			tX = tY = tZ = tOwnX = tOwnZ = tTurn = tHead = tNod = 0;
			return;
		}
		Entity cam = mc.getCameraEntity();
		far = cam == null ? 0 : e.distanceToSqr(cam);
		double dx = e.getX() - e.xo, dy = e.getY() - e.yo, dz = e.getZ() - e.zo;
		if (dx * dx + dy * dy + dz * dz > 9) {
			dx = dy = dz = 0; // Teleport
		}
		float yaw = e.getYRot();
		if (e instanceof LivingEntity le) {
			yaw = le.yBodyRot;
			tTurn = clampTurn(Mth.wrapDegrees(le.yBodyRot - le.yBodyRotO));
			tHead = clampTurn(Mth.wrapDegrees(le.yHeadRot - le.yHeadRotO));
			tArmor = le.getItemBySlot(EquipmentSlot.CHEST).isEmpty() ? 0 : 0.9f;
		}
		tNod = clampTurn(e.getXRot() - e.xRotO);
		float r = yaw * Mth.DEG_TO_RAD;
		float sin = (float) Math.sin(r), cos = (float) Math.cos(r);
		tX = (float) -(dx * cos + dz * sin) * 16;
		tZ = (float) (-dx * sin + dz * cos) * 16;
		tY = (float) dy * 16;
		tOwnX = tX;
		tOwnZ = tZ;
		// auch im Stehen weht immer ein Wind: Schals, Baender und Schweife schwingen weit hin und her (Umhaenge nicht)
		float calm = 1 - Math.min(1, (Math.abs(tX) + Math.abs(tZ)) / 3);
		tZ += calm * (2.3f + 2.7f * (float) Math.sin(time * 0.115 + entityId));
		tX += calm * 2.2f * (float) Math.sin(time * 0.083 + entityId * 2);
	}

	private static float clampTurn(float d) {
		return Math.max(-40, Math.min(40, d));
	}

	void advance() {
		long now = System.nanoTime();
		used = now;
		float dt = last == 0 ? 0 : (now - last) / 5e7f;
		if (dt < 0.02f && last != 0) {
			return; // schon in diesem Bild gerechnet (z. B. Schatten-Durchgang)
		}
		last = now;
		if (Minecraft.getInstance().isPaused()) {
			return;
		}
		dt = Math.min(dt, 4);
		time += dt;
		float k = 1 - (float) Math.exp(-dt * 0.7f);
		windX += (tX - windX) * k;
		windY += (tY - windY) * k;
		windZ += (tZ - windZ) * k;
		ownX += (tOwnX - ownX) * k;
		ownZ += (tOwnZ - ownZ) * k;
		turn += (tTurn - turn) * k;
		headTurn += (tHead - headTurn) * k;
		headNod += (tNod - headNod) * k;
		armor += (tArmor - armor) * k;
		springs(dt);
	}

	private void springs(float dt) {
		int steps = Math.max(1, (int) Math.ceil(dt / 0.25f));
		float h = dt / steps;
		float goalX = lim(-windZ * 2.4f - windY * 1.4f - headNod * 2.2f, 38);
		float goalZ = lim(windX * 2.4f + headTurn * 1.1f, 32);
		float yawStep = -turn * Mth.DEG_TO_RAD * h;
		for (int i = 0; i < steps; i++) {
			v[0] += ((goalX - headX) * 0.16f - v[0] * 0.2f) * h;
			headX += v[0] * h;
			v[1] += ((goalZ - headZ) * 0.16f - v[1] * 0.2f) * h;
			headZ += v[1] * h;
			v[2] += ((headX - tipX) * 0.26f - v[2] * 0.2f) * h;
			tipX += v[2] * h;
			v[3] += ((headZ - tipZ) * 0.26f - v[3] * 0.2f) * h;
			tipZ += v[3] * h;
			// Haustier: bleibt in der Welt zurueck und fliegt hinterher
			pvX += (-petX * 0.055f + windX * 0.09f - pvX * 0.26f) * h;
			pvY += (-petY * 0.07f + windY * 0.09f - pvY * 0.26f) * h;
			pvZ += (-petZ * 0.055f + windZ * 0.09f - pvZ * 0.26f) * h;
			float hx = petX - 11, hz = petZ + 2; // Lage zum Koerper: dreht sich der Spieler, zieht das Tier nach
			petX = lim(petX + pvX * h + hz * yawStep * 0.7f, 12);
			petY = lim(petY + pvY * h, 9);
			petZ = lim(petZ + pvZ * h - hx * yawStep * 0.7f, 14);
		}
	}

	private static float lim(float x, float m) {
		return Math.max(-m, Math.min(m, x));
	}

	/** So viele Ticks gilt eine berechnete Form: nah bis zu 140-mal je Sekunde neu, weit weg seltener. */
	float refresh() {
		if (PreviewExport.exporting) {
			return 0;
		}
		if (gui && CosmeticTiles.of(entityId) != null) {
			return 0.3f; // viele Kacheln auf einmal
		}
		return far < 144 ? 0.14f : far < 576 ? 0.33f : far < 2304 ? 0.66f : 1.2f;
	}

	/** Fertige Form unter diesem Namen; neu gebaut wird sie erst nach {@link #refresh}. */
	Soft mesh(String key, Supplier<Soft> build) {
		key = Cosmetics.tag(key);
		Mesh m = meshes.get(key);
		if (m == null || time < m.at || time - m.at >= refresh()) {
			m = new Mesh(build.get(), time);
			meshes.put(key, m);
		}
		return m.soft;
	}

	/** Stoff mit diesem Namen (wird beim ersten Mal angelegt). */
	Cloth cloth(String key, Supplier<Cloth> create) {
		return cloths.computeIfAbsent(key, k -> create.get());
	}

	/** Drehung eines Koerperteils im Modell (Wurzel mal Teil). */
	static Quaternionf rotation(net.minecraft.client.model.geom.ModelPart root, net.minecraft.client.model.geom.ModelPart part) {
		Quaternionf q = new Quaternionf();
		if (root != null) {
			q.rotationZYX(root.zRot, root.yRot, root.xRot);
		}
		return q.mul(new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot));
	}

	/** Fahrtwind in den Achsen eines gedrehten Koerperteils. */
	Vector3f wind(Quaternionf inverse, boolean own) {
		Vector3f w = own ? new Vector3f(ownX, windY, ownZ) : new Vector3f(windX, windY, windZ);
		float l = w.length();
		if (l > 7.5f) {
			w.mul(7.5f / l);
		}
		return inverse.transform(w);
	}
}
