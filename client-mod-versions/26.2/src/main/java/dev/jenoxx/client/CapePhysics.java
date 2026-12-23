package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Umhang-Physik je Spieler (fuer Wavy Capes): das Aufwehen folgt der Bewegung mit Traegheit (schwingt beim
 * Anhalten nach), beim Drehen schwingt der Umhang seitlich hinterher, und die Wellen laufen beim Rennen
 * schneller (ohne Sprung, weil die Phase weiterlaeuft statt neu berechnet zu werden).
 */
final class CapePhysics {
	static final class State {
		float lastT = Float.NaN;
		float phase;
		float lean;   // 0..~1.2, Feder
		float leanV;
		float sway;   // Grad, + = nach rechts, Feder
		float swayV;
		float prevYaw = Float.NaN;
	}

	private static final Map<Integer, State> STATES = new ConcurrentHashMap<>();

	private CapePhysics() {}

	/** target = gewuenschtes Aufwehen (0..1.2), speed = Wellen-Tempo aus den Einstellungen. */
	static State update(int entityId, float t, float target, float speed) {
		State s = STATES.computeIfAbsent(entityId, k -> new State());
		if (STATES.size() > 256) {
			Minecraft client = Minecraft.getInstance();
			STATES.keySet().removeIf(k -> k != entityId && (client.level == null || client.level.getEntity(k) == null));
		}
		float dt = Float.isNaN(s.lastT) ? 0 : Math.max(0, Math.min(3, t - s.lastT));
		s.lastT = t;
		if (dt <= 0) {
			return s;
		}
		float yawRate = 0;
		Minecraft mc = Minecraft.getInstance();
		Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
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
		float[] l = spring(s.lean, s.leanV, target, 0.05f, 0.26f, dt);
		s.lean = Math.max(0, l[0]);
		s.leanV = l[1];
		float[] w = spring(s.sway, s.swayV, Math.max(-18, Math.min(18, -yawRate * 1.1f)), 0.045f, 0.2f, dt);
		s.sway = w[0];
		s.swayV = w[1];
		s.phase = (s.phase + dt * 0.22f * speed * (1 + Math.min(1.2f, s.lean) * 0.9f)) % 6283.185f;
		return s;
	}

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
