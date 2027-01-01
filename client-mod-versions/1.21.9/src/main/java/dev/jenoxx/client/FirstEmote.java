package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Das eigene Emote aus der Ich-Ansicht: der eigene Koerper wird mitgezeichnet (ohne Kopf und ohne das, was am Ruecken haengt),
 * die normale Hand verschwindet so lange, und die Kamera geht mit dem Kopf mit. Sie sitzt dabei etwas hinter dem Hals, damit
 * man Arme und Requisiten sieht, ohne nach unten schauen zu muessen.
 */
public final class FirstEmote {
	/** Bloecke je Modell-Pixel (Spieler sind auf 15/16 verkleinert). */
	private static final float PX = 0.9375f / 16;
	/** Die Kamera sitzt an den Augen; nur wenn etwas ueber den Kopf gehalten wird, tritt sie etwas zurueck. */
	private static final float BACK = 0.03f, UP = 0.05f;

	private static boolean world;
	private static ModelPart hidden;
	private static float headX, headY, headZ;
	/** Wie weit das Emote den ganzen Koerper kippt (Salto, Handstand): die Kamera bleibt dabei hinter dem Hals. */
	private static float pitch, roll, yaw;
	private static long seen;

	private FirstEmote() {}

	/** Spielt man gerade ein Emote und schaut aus den eigenen Augen? */
	public static boolean on() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		return p != null && Emotes.ownWeight() > 0 && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == p && !p.isSleeping()
				&& !p.isSpectator();
	}

	/** GameRenderer.renderLevel: nur in der Welt fehlt der Kopf, im Inventar und in den Menues nicht. */
	public static void world(boolean drawing) {
		world = drawing;
	}

	/** Ist das die eigene Figur, die man gerade von innen sieht? */
	public static boolean hides(int entityId) {
		if (!world) {
			return false;
		}
		LocalPlayer p = Minecraft.getInstance().player;
		return p != null && p.getId() == entityId && on();
	}

	/** Nach jeder Pose: Kopf weg oder (nur wenn wir es waren) wieder da. */
	static void head(int entityId, ModelPart head) {
		if (hides(entityId)) {
			head.visible = false;
			hidden = head;
			headX = head.x;
			headY = head.y;
			headZ = head.z;
			seen = System.nanoTime();
		} else if (hidden == head) {
			head.visible = true;
			hidden = null;
		}
	}

	/** Vom Emote: ganzer Koerper nach vorn, zur Seite und um sich selbst gedreht. */
	static void turn(float p, float r, float y) {
		pitch = p;
		roll = r;
		yaw = y;
	}

	/**
	 * Der eigene Koerper zeigt immer dahin, wohin man schaut (nur auf dem eigenen Bildschirm): sonst sieht man beim Umsehen
	 * die eigene Schulter von hinten. Auf einer Bank bleibt er sitzen, dafuer rueckt die Kamera dann bis an die Augen vor.
	 */
	private static float follow(LocalPlayer p, float partialTick) {
		float view = Features.freelookOn ? Features.freelookYaw : p.getViewYRot(partialTick);
		Emotes.Emote e = Emotes.current();
		if (e == null || !Bench.isBench(e.id()) && !Bench.isSeat(e.id())) {
			// Maler und Klavier drehen sich fuer Zuschauer zur Seite: hier steht das Bild oder die Tastatur gerade vor einem
			float aside = Emotes.own("painter") || Emotes.own("piano") ? yaw * Mth.RAD_TO_DEG : 0;
			p.yBodyRot = view - aside;
			p.yBodyRotO = view - aside;
			return 1;
		}
		return Math.max(0, Mth.cos((view - p.yBodyRot) * Mth.DEG_TO_RAD));
	}

	/** Platz der Kamera, pos = Augen. */
	public static Vec3 camera(Vec3 pos, float partialTick) {
		if (!on()) {
			return pos;
		}
		LocalPlayer p = Minecraft.getInstance().player;
		float off1 = follow(p, partialTick);
		boolean known = System.nanoTime() - seen < 300_000_000L;
		float w = Emotes.ownWeight();
		// Abstand zum Hals, mitgekippt mit dem Koerper (y zeigt im Modell nach unten, z nach hinten)
		// je weiter der Koerper kippt (Rad, Salto), desto mehr nach vorn und ueber den Kopf: sonst steckt die Kamera im Ruecken
		float tilt = known ? Mth.clamp((1 - Mth.cos(pitch) * Mth.cos(roll)) * 1.3f, 0, 1) : 0;
		org.joml.Vector3f off = new org.joml.Vector3f(0, -Mth.lerp(tilt, UP, 0.42f) * w, Mth.lerp(tilt, (Emotes.own("trophy") ? 0.5f : BACK) * off1, -0.28f) * w);
		if (known && (pitch != 0 || roll != 0)) {
			new org.joml.Matrix3f().rotationZYX(roll, yaw, pitch).rotateY(-yaw).transform(off);
		}
		float up = (known ? Mth.clamp(-headY * PX, -1.2f, 0.5f) : 0) - off.y;
		float ahead = known ? Mth.clamp(-headZ * PX, -0.6f, 0.6f) : 0, left = known ? Mth.clamp(headX * PX, -0.6f, 0.6f) : 0;
		double turn = Math.toRadians(Mth.rotLerp(partialTick, p.yBodyRotO, p.yBodyRot)), s = Math.sin(turn), c = Math.cos(turn);
		double look = Emotes.own("painter") || Emotes.own("piano") ? turn + yaw : turn, ls = Math.sin(look), lc = Math.cos(look);
		Vec3 move = new Vec3(-s * ahead + c * left + ls * off.z + lc * off.x, up, c * ahead + s * left - lc * off.z + ls * off.x);
		double far = move.length();
		if (far < 1e-4) {
			return pos;
		}
		// nicht durch Waende schauen: wie die Kamera von hinten an acht Ecken pruefen
		double free = far;
		for (int i = 0; i < 8; i++) {
			Vec3 from = pos.add(((i & 1) * 2 - 1) * 0.1, ((i >> 1 & 1) * 2 - 1) * 0.1, ((i >> 2 & 1) * 2 - 1) * 0.1);
			HitResult hit = p.level().clip(new ClipContext(from, from.add(move), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
			if (hit.getType() != HitResult.Type.MISS) {
				free = Math.min(free, hit.getLocation().distanceTo(from));
			}
		}
		return pos.add(move.scale(free / far));
	}
}
