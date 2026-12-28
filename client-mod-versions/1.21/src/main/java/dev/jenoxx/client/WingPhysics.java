package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fluegel-Physik je Spieler: die Fluegel klappen auf und zu. Offen zeigen sie flach nach aussen und sitzen aussen am
 * Ruecken (der Umhang bleibt frei), dann klappen sie nach hinten und ihr Ansatz wandert zur Mitte. Der Rhythmus folgt
 * der Bewegung, der Fahrtwind drueckt nach, Springen und Landen federn, das aeussere Ende haengt beim Drehen hinterher.
 */
final class WingPhysics {
	static final class State {
		float lastT = Float.NaN;
		float phase;
		float rate;
		float amp = 0.5f;
		float speed;   // geglaettete Laufgeschwindigkeit (Bloecke/Tick)
		float sweep;   // Feder: Fahrtwind drueckt nach hinten (Grad)
		float sweepV;
		float lift;    // Feder: Springen/Fallen (Grad)
		float liftV;
		float turn;    // Feder: Drehen (Grad, + = rechter Fluegel weiter offen)
		float turnV;
		float prevYaw = Float.NaN;
		boolean air;
		float spread = 0.4f; // Feder: 0 = angelegt, 1 = weit ausgebreitet
		float spreadV;
		float glide;         // 0..1: im Fall gleiten statt schlagen

		/** 1 = ganz offen, -1 = ganz zu; die Kurve verweilt kurz an beiden Enden. */
		float beat() {
			return Math.max(-1, Math.min(1, amp * (float) Math.sin(phase + 0.4f * Math.sin(phase))));
		}

		/** 0 = offen (zeigen nach aussen), 1 = hinter dem Ruecken zusammengeklappt. */
		float fold() {
			float f = (0.5f - 0.5f * beat()) * (1 - 0.9f * glide), duck = Math.max(0, Math.min(1, (0.22f - spread) * 6));
			return f + (1 - f) * 0.5f * duck; // beim Schleichen halb angelegt
		}

		/** Drehung nach hinten in Grad: offen fast flach zur Seite, zu fast gerade nach hinten. */
		float back() {
			float f = fold();
			return Math.max(1, Math.min(84, 3 + 76 * f + sweep * 0.5f * (1 - f)));
		}

		/** Leichtes Heben beim Aufklappen, dazu Springen und Fallen. */
		float up() {
			return Math.max(-30, Math.min(40, 5 + 9 * beat() + lift * 0.8f));
		}

		/** Ansatz am Ruecken (Pixel von der Mitte): offen aussen neben dem Umhang, zu fast in der Mitte. */
		float hinge(boolean cape) {
			return 0.9f + ((cape ? 4.9f : 3.7f) - 0.9f) * (1 - Cosmetics.smooth(fold()));
		}

		/** Abstand vom Ruecken: zusammengeklappt hinter dem Umhang. */
		float depth(boolean cape) {
			return 2.3f + (cape ? 1.3f * fold() : 0);
		}

		/** Wie weit die Federn aufgefaechert sind. */
		float fan() {
			return Math.max(0, Math.min(1, 0.35f * spread + 0.75f * (1 - fold())));
		}
	}

	private static final Map<Integer, State> STATES = new ConcurrentHashMap<>();

	private WingPhysics() {}

	/** Geschwindigkeit eines Spielers (oder 0, z. B. in der Vorschau). */
	static State update(int entityId, float t, boolean butterfly, boolean membrane, boolean hover) {
		return update(entityId, t, butterfly, membrane, hover, false);
	}

	static State update(int entityId, float t, boolean butterfly, boolean membrane, boolean hover, boolean fairy) {
		State s = STATES.computeIfAbsent(entityId, k -> new State());
		if (STATES.size() > 256) {
			Minecraft client = Minecraft.getInstance();
			STATES.keySet().removeIf(k -> k != entityId && (client.level == null || client.level.getEntity(k) == null));
		}
		float dt = Float.isNaN(s.lastT) ? 0 : Math.max(0, Math.min(PreviewExport.exporting ? 9 : 3, t - s.lastT));
		s.lastT = t;
		if (dt <= 0) {
			return s;
		}
		float h = 0, vy = 0, yawRate = 0;
		boolean air = false, crouch = false;
		Minecraft mc = Minecraft.getInstance();
		Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
		if (e != null) {
			double dx = e.getX() - e.xo, dz = e.getZ() - e.zo;
			h = (float) Math.sqrt(dx * dx + dz * dz);
			vy = (float) (e.getY() - e.yo);
			air = !e.onGround();
			crouch = e.isCrouching();
			if (e instanceof LivingEntity le) {
				float yaw = le.yBodyRot;
				if (!Float.isNaN(s.prevYaw)) {
					float d = yaw - s.prevYaw;
					while (d > 180) d -= 360;
					while (d < -180) d += 360;
					yawRate = d / dt;
				}
				s.prevYaw = yaw;
			}
		}
		h = Math.min(h, 1.2f);
		s.speed += (h - s.speed) * (1 - (float) Math.exp(-dt * 0.35f));
		float move = Math.min(1, s.speed / 0.28f);

		// ---- Schlagrhythmus ----
		float rate, amp;
		boolean falling = air && vy < -0.25f;
		if (fairy) {
			// Feen-Fluegel summen schnell wie bei einer Libelle, in der Luft noch schneller
			rate = 0.62f + move * 0.35f + (air ? 0.4f : 0);
			amp = 0.6f + move * 0.2f + (air ? 0.2f : 0);
		} else if (butterfly) {
			// in Ruhe: langsam oeffnen und schliessen, ab und zu ein kurzes Flattern
			float burst = Cosmetics.noise(t * 0.012f, entityId * 0.37f);
			burst = Math.max(0, Math.min(1, (burst - 0.55f) * 4));
			rate = 0.17f + burst * 0.22f + move * 0.3f + (air ? 0.3f : 0);
			amp = 1f + burst * 0.3f + move * 0.3f + (air ? 0.35f : 0);
			if (crouch) {
				rate *= 0.6f;
				amp *= 0.6f;
			}
		} else if (membrane) {
			rate = 0.2f + move * 0.13f + (air ? 0.18f : 0);
			amp = 0.95f + move * 0.15f + (air ? 0.3f : 0);
		} else if (hover) {
			rate = 0.14f + move * 0.1f + (air ? 0.08f : 0);
			amp = 1;
		} else {
			rate = 0.22f + move * 0.15f + (air ? 0.18f : 0);
			amp = 0.95f + move * 0.15f + (air ? 0.3f : 0);
		}
		// Gleiten: beim Fallen breiten Voegel die Fluegel aus und schlagen kaum
		float glideTarget = falling && !butterfly && !fairy && !hover ? 1 : 0;
		s.glide += (glideTarget - s.glide) * (1 - (float) Math.exp(-dt * 0.12f));
		amp *= 1 - 0.75f * s.glide;
		amp = Math.min(1.3f, amp) * Settings.CO_WING.get() / 100f;
		float k = 1 - (float) Math.exp(-dt * 0.08f);
		s.rate += (rate - s.rate) * k;
		s.amp += (amp - s.amp) * k;
		if (PreviewExport.exporting) {
			// Shop-Vorschau: in 60 Ticks eine ganze Zahl von Schlaegen, damit die Schleife nicht springt
			float round = (float) Math.PI * 2 / 60;
			s.rate = Math.max(1, Math.round(rate / round)) * round;
			s.amp = amp;
		}
		s.phase = (s.phase + s.rate * dt) % ((float) Math.PI * 2);

		// ---- Federn ----
		// Fahrtwind: je schneller, desto weiter nach hinten (mit Nachschwingen beim Anhalten)
		float sweepTarget = move * (butterfly ? 22 : 18) + (air && vy < -0.2f ? -8 : 0);
		float[] sw = spring(s.sweep, s.sweepV, sweepTarget, 0.035f, 0.22f, dt);
		s.sweep = sw[0];
		s.sweepV = sw[1];
		// Springen drueckt die Fluegel nach unten, Fallen nach oben; Landen gibt einen kleinen Stoss
		float liftTarget = Math.max(-20, Math.min(26, -vy * 55));
		if (s.air && !air) {
			s.liftV -= 3.5f; // Aufprall
		}
		s.air = air;
		float[] lf = spring(s.lift, s.liftV, liftTarget, 0.05f, 0.18f, dt);
		s.lift = lf[0];
		s.liftV = lf[1];
		// angelegt in Ruhe, halb offen beim Laufen, ganz offen in der Luft
		float spreadTarget = crouch ? 0.05f : air ? 1f : 0.25f + move * 0.5f;
		float[] sp = spring(s.spread, s.spreadV, spreadTarget, 0.04f, 0.28f, dt);
		s.spread = Math.max(-0.1f, Math.min(1.15f, sp[0]));
		s.spreadV = sp[1];
		float[] tr = spring(s.turn, s.turnV, Math.max(-14, Math.min(14, yawRate * 0.9f)), 0.06f, 0.3f, dt);
		s.turn = tr[0];
		s.turnV = tr[1];
		return s;
	}

	/** Gedaempfte Feder, in kleinen Schritten gerechnet (stabil auch bei wenig FPS). */
	private static float[] spring(float x, float v, float target, float stiff, float damp, float dt) {
		int steps = Math.max(1, (int) Math.ceil(dt / 0.25f));
		float h = dt / steps;
		for (int i = 0; i < steps; i++) {
			float a = (target - x) * stiff - v * damp;
			v += a * h;
			x += v * h;
		}
		return new float[] {x, v};
	}
}
