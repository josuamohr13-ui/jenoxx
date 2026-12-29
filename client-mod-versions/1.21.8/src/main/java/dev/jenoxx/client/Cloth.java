package dev.jenoxx.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Stoff aus Massepunkten, die ueber feste Abstaende verbunden sind (Position Based Dynamics): haengt durch die
 * Schwerkraft, weht im Fahrtwind, schwingt beim Drehen, Springen und bei Emotes nach und liegt am Koerper auf.
 * Reihe 0 ist angeheftet. Mit cols = 1 ist es ein Seil (Schweife). Einheiten: Pixel und Ticks.
 */
final class Cloth {
	/** Koerper, der nicht durchdrungen werden darf. */
	enum Body { NONE, BACK, HEAD }

	final int cols, rows;
	/** Lage der Punkte (3 Werte je Punkt, zeilenweise). */
	final float[] p;
	private final float[] rest, vel, prev;
	private final float[] lenH, lenV, lenD;
	private final Body body;
	/** Kraft zurueck in die Ausgangsform (0 = loser Stoff). */
	float stiff;
	float gravity = 0.6f;
	float windScale = 1;
	/** Flattern: Staerke und Tempo. */
	float flutter = 1, flutterSpeed = 1;
	/** Nur echte Bewegung: haengt im Stehen ruhig, statt im Wind zu wehen (Umhaenge). */
	boolean calm;
	float drag = 0.14f;
	/** Wie stark der Stoff beim Drehen zurueckbleibt (0..1). */
	float swing = 0.85f;
	/** Beinwinkel (xRot rechts/links), damit der Umhang beim Laufen auf den Beinen liegt. */
	float legR, legL;

	/** Ruhige Stoffe: Ticks seit der letzten Bewegung; nach dem Auspendeln bleibt der Stoff ganz stehen. */
	private static final float SWING_OUT = 30, SETTLE = 20;
	private float quiet, lastLegR, lastLegL;

	private double last = -1;
	/** Zuletzt gebaute Flaeche (gilt bis zum naechsten Rechenschritt). */
	private float[] cached;
	private int cachedX, cachedY;
	private final Quaternionf lastQ = new Quaternionf();
	private float lwX, lwY, lwZ, lpX, lpY, lpZ, lastArmor;

	Cloth(int cols, int rows, float[] rest, Body body) {
		this.cols = cols;
		this.rows = rows;
		this.rest = rest;
		this.body = body;
		int n = cols * rows;
		p = rest.clone();
		vel = new float[n * 3];
		prev = new float[n * 3];
		lenH = new float[n];
		lenV = new float[n];
		lenD = new float[n];
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				int i = r * cols + c;
				lenH[i] = c + 1 < cols ? dist(rest, i, i + 1) : 0;
				lenV[i] = r + 1 < rows ? dist(rest, i, i + cols) : 0;
				lenD[i] = c + 1 < cols && r + 1 < rows ? dist(rest, i, i + cols + 1) : 0;
			}
		}
	}

	/** Rechteckiges Tuch: haengt von (x, y, z) nach unten, Breite w (mittig), Laenge len. */
	static Cloth sheet(int cols, int rows, float x, float y, float z, float w, float len, Body body) {
		float[] rest = new float[cols * rows * 3];
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				int i = (r * cols + c) * 3;
				rest[i] = x + (cols == 1 ? 0 : (c / (float) (cols - 1) - 0.5f) * w);
				rest[i + 1] = y + len * r / (rows - 1);
				rest[i + 2] = z + 0.08f * r;
			}
		}
		return new Cloth(cols, rows, rest, body);
	}

	private static float dist(float[] a, int i, int j) {
		float x = a[i * 3] - a[j * 3], y = a[i * 3 + 1] - a[j * 3 + 1], z = a[i * 3 + 2] - a[j * 3 + 2];
		return (float) Math.sqrt(x * x + y * y + z * z);
	}

	/**
	 * Bis zum aktuellen Bild weiterrechnen.
	 * @param q Drehung des Koerperteils im Modell, (ox, oy, oz) seine Lage (Emotes, Ducken)
	 */
	void update(Motion m, Quaternionf q, float ox, float oy, float oz) {
		float dt = last < 0 ? 100 : (float) (m.time - last);
		if (dt <= 0 || dt < m.refresh()) {
			return; // zwischen zwei Rechenschritten: die letzte Form gilt weiter
		}
		last = m.time;
		Quaternionf inv = new Quaternionf(q).conjugate();
		Vector3f w = m.wind(inv, calm);
		if (dt > 12) {
			// lange nicht gesehen: in Ruhelage beginnen
			System.arraycopy(rest, 0, p, 0, p.length);
			java.util.Arrays.fill(vel, 0);
			lastQ.set(q);
			lwX = w.x;
			lwY = w.y;
			lwZ = w.z;
			lpX = ox;
			lpY = oy;
			lpZ = oz;
			quiet = 0;
			dt = 0.5f;
		}
		// Koerper hat sich gedreht: der Stoff bleibt durch seine Traegheit zurueck
		Quaternionf d = new Quaternionf(inv).rotateY(-m.turn * 0.0175f * dt * swing).mul(lastQ);
		lastQ.set(q);
		if (calm) {
			boolean moved = w.lengthSquared() > 0.01f || 1 - Math.abs(d.w) > 1e-6f || Math.abs(m.armor - lastArmor) > 0.02f
					|| Math.abs(ox - lpX) + Math.abs(oy - lpY) + Math.abs(oz - lpZ) > 0.02f || Math.abs(legR - lastLegR) + Math.abs(legL - lastLegL) > 0.02f;
			quiet = moved ? 0 : quiet + dt;
			lastLegR = legR;
			lastLegL = legL;
			if (quiet > SWING_OUT + SETTLE) {
				return; // haengt still
			}
		}
		cached = null;
		Vector3f t = new Vector3f();
		for (int i = cols; i < cols * rows; i++) {
			t.set(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
			d.transform(t);
			p[i * 3] = t.x;
			p[i * 3 + 1] = t.y;
			p[i * 3 + 2] = t.z;
			t.set(vel[i * 3], vel[i * 3 + 1], vel[i * 3 + 2]);
			d.transform(t);
			vel[i * 3] = t.x;
			vel[i * 3 + 1] = t.y;
			vel[i * 3 + 2] = t.z;
		}
		// Ruck beim Anlaufen, Anhalten, Landen und bei Emote-Spruengen
		Vector3f jump = inv.transform(new Vector3f(ox - lpX, oy - lpY, oz - lpZ)).mul(-0.6f / Math.max(0.3f, dt));
		lpX = ox;
		lpY = oy;
		lpZ = oz;
		float ax = (w.x - lwX) * 0.45f, ay = (w.y - lwY) * 0.45f, az = (w.z - lwZ) * 0.45f;
		lwX = w.x;
		lwY = w.y;
		lwZ = w.z;
		for (int i = cols; i < cols * rows; i++) {
			vel[i * 3] += ax;
			vel[i * 3 + 1] += ay;
			vel[i * 3 + 2] += az;
		}
		w.add(clamp(jump.x, 5), clamp(jump.y, 5), clamp(jump.z, 5));
		Vector3f g = inv.transform(new Vector3f(0, gravity, 0));
		int steps = Math.max(1, Math.min(10, (int) Math.ceil(dt / 0.5f)));
		float h = Math.min(dt, 5) / steps;
		for (int s = 0; s < steps; s++) {
			step(h, g, w, (float) (m.time - dt + h * (s + 1)), m.armor);
		}
	}

	private static float clamp(float x, float m) {
		return Math.max(-m, Math.min(m, x));
	}

	private void step(float h, Vector3f g, Vector3f w, float time, float armor) {
		int n = cols * rows;
		float speed = w.length();
		float push = speed * 0.05f * gravity * windScale; // quadratischer Luftwiderstand
		float ft = time * 0.34f * flutterSpeed * (1 + Math.min(1.3f, speed * 0.16f));
		float amp = (0.05f + 0.065f * Math.min(5, speed)) * flutter * gravity;
		float gust = (Cosmetics.noise(time * 0.03f, 3.7f) - 0.45f) * 0.55f * flutter * gravity;
		if (calm) {
			float move = Math.min(1, speed / 1.5f);
			amp *= move;
			gust *= move;
		}
		float damp = (float) Math.exp(-drag * h);
		System.arraycopy(p, 0, prev, 0, p.length);
		for (int i = cols; i < n; i++) {
			int r = i / cols, c = i % cols;
			float f = r / (float) (rows - 1);
			float wave = (float) Math.sin(ft * 2.2f - r * 0.85f + c * 0.55f) * amp * f;
			float side = (float) Math.sin(ft * 1.3f - r * 0.5f + 1.3f) * amp * 0.45f * f;
			int k = i * 3;
			float ax = g.x + w.x * push + side;
			float ay = g.y + w.y * push;
			float az = g.z + w.z * push + wave + gust + (body == Body.BACK ? 0.1f * gravity : 0);
			if (stiff > 0) {
				ax += (rest[k] - p[k]) * stiff;
				ay += (rest[k + 1] - p[k + 1]) * stiff;
				az += (rest[k + 2] - p[k + 2]) * stiff;
			}
			vel[k] = (vel[k] + ax * h) * damp;
			vel[k + 1] = (vel[k + 1] + ay * h) * damp;
			vel[k + 2] = (vel[k + 2] + az * h) * damp;
			p[k] += vel[k] * h;
			p[k + 1] += vel[k + 1] * h;
			p[k + 2] += vel[k + 2] * h;
		}
		for (int c = 0; c < cols; c++) { // angeheftete Reihe
			p[c * 3] = rest[c * 3];
			p[c * 3 + 1] = rest[c * 3 + 1];
			p[c * 3 + 2] = rest[c * 3 + 2] + (body == Body.BACK ? armor : 0);
		}
		for (int it = 0; it < 7; it++) {
			for (int r = 0; r < rows; r++) {
				for (int c = 0; c < cols; c++) {
					int i = r * cols + c;
					if (r + 1 < rows) {
						link(i, i + cols, lenV[i], 1);
					}
					if (c + 1 < cols) {
						link(i, i + 1, lenH[i], 1);
						if (r + 1 < rows) {
							link(i, i + cols + 1, lenD[i], 0.5f);
							link(i + 1, i + cols, lenD[i], 0.5f);
						}
					}
				}
			}
			// Knick-Widerstand: Stoff faltet sich nicht flach zusammen und verdreht sich nicht
			for (int i = 0; i < n; i++) {
				if (i + 2 * cols < n) {
					apart(i, i + 2 * cols, (lenV[i] + lenV[i + cols]) * 0.8f);
				}
				if (i % cols + 2 < cols) {
					apart(i, i + 2, (lenH[i] + lenH[i + 1]) * 0.86f);
				}
			}
			collide(armor);
		}
		float free = calm ? 1 - clamp(Math.max(0, quiet - SWING_OUT) / SETTLE, 1) : 1;
		for (int i = cols * 3; i < n * 3; i++) {
			p[i] = prev[i] + (p[i] - prev[i]) * free;
			vel[i] = clamp((p[i] - prev[i]) / h, 12);
			if (Float.isNaN(p[i])) { // sollte nie passieren - dann neu anfangen statt zu verschwinden
				System.arraycopy(rest, 0, p, 0, p.length);
				java.util.Arrays.fill(vel, 0);
				return;
			}
		}
	}

	private void link(int a, int b, float len, float k) {
		int i = a * 3, j = b * 3;
		float x = p[j] - p[i], y = p[j + 1] - p[i + 1], z = p[j + 2] - p[i + 2];
		float d = (float) Math.sqrt(x * x + y * y + z * z);
		if (d < 1e-4f) {
			return;
		}
		boolean fixed = a < cols;
		if (fixed && b < cols) {
			return;
		}
		float f = (d - len) / d * k * (fixed ? 1 : 0.5f);
		if (!fixed) {
			p[i] += x * f;
			p[i + 1] += y * f;
			p[i + 2] += z * f;
		}
		p[j] -= x * f;
		p[j + 1] -= y * f;
		p[j + 2] -= z * f;
	}

	/** Haelt zwei Punkte mindestens min auseinander. */
	private void apart(int a, int b, float min) {
		int i = a * 3, j = b * 3;
		float x = p[j] - p[i], y = p[j + 1] - p[i + 1], z = p[j + 2] - p[i + 2];
		if (x * x + y * y + z * z < min * min) {
			link(a, b, min, 0.5f);
		}
	}

	private void collide(float armor) {
		if (body == Body.NONE) {
			return;
		}
		for (int i = cols; i < cols * rows; i++) {
			int k = i * 3;
			float x = p[k], y = p[k + 1];
			float min;
			if (body == Body.HEAD) {
				min = y < 0.5f ? 4.9f : 2.6f + armor; // Hinterkopf, darunter der Ruecken
			} else if (y < 0) {
				min = Math.abs(x) < 4.6f ? 4.8f : -99;
			} else {
				min = 2.5f + armor;
				if (y > 11) {
					float a = x < 0 ? legR : legL;
					min = Math.max(min, 2.5f + (float) Math.sin(Math.max(0, Math.min(1.2f, a))) * (y - 11));
				}
			}
			if (p[k + 2] < min) {
				p[k + 2] = min;
			}
		}
	}

	/**
	 * Glatte Flaeche aus dem Stoff: gx * gy Felder. Je Gitterpunkt 6 Werte: Lage und Normale (nach aussen).
	 * Laengs weich gerundet, quer gerade zwischen den Punkten.
	 */
	float[] surface(int gx, int gy) {
		if (cached == null || cachedX != gx || cachedY != gy) {
			cached = build(gx, gy);
			cachedX = gx;
			cachedY = gy;
		}
		return cached;
	}

	private float[] build(int gx, int gy) {
		int w = gx + 1, hh = gy + 1;
		float[] s = new float[w * hh * 6];
		for (int j = 0; j < hh; j++) {
			float fr = j * (rows - 1) / (float) gy;
			int r = Math.min(rows - 2, (int) fr);
			float t = fr - r;
			float t2 = t * t, t3 = t2 * t;
			float a = -0.5f * t3 + t2 - 0.5f * t, b = 1.5f * t3 - 2.5f * t2 + 1, c = -1.5f * t3 + 2 * t2 + 0.5f * t, d = 0.5f * t3 - 0.5f * t2;
			int r0 = Math.max(0, r - 1), r3 = Math.min(rows - 1, r + 2);
			for (int i = 0; i < w; i++) {
				float fc = cols == 1 ? 0 : i * (cols - 1) / (float) gx;
				int cc = cols == 1 ? 0 : Math.min(cols - 2, (int) fc);
				float u = fc - cc;
				int o = (j * w + i) * 6;
				for (int k = 0; k < 3; k++) {
					float v = 0;
					for (int side = 0; side < (cols == 1 ? 1 : 2); side++) {
						int cs = cc + side;
						float y = a * p[(r0 * cols + cs) * 3 + k] + b * p[(r * cols + cs) * 3 + k]
								+ c * p[((r + 1) * cols + cs) * 3 + k] + d * p[(r3 * cols + cs) * 3 + k];
						v += y * (cols == 1 ? 1 : side == 0 ? 1 - u : u);
					}
					s[o + k] = v;
				}
			}
		}
		for (int j = 0; j < hh; j++) {
			for (int i = 0; i < w; i++) {
				int l = (j * w + Math.max(0, i - 1)) * 6, r = (j * w + Math.min(gx, i + 1)) * 6;
				int u = (Math.max(0, j - 1) * w + i) * 6, d = (Math.min(gy, j + 1) * w + i) * 6;
				float ax = s[r] - s[l], ay = s[r + 1] - s[l + 1], az = s[r + 2] - s[l + 2];
				float bx = s[d] - s[u], by = s[d + 1] - s[u + 1], bz = s[d + 2] - s[u + 2];
				float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
				float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
				if (len < 1e-5f) {
					nx = 0;
					ny = 0;
					nz = len = 1;
				}
				int o = (j * w + i) * 6;
				s[o + 3] = nx / len;
				s[o + 4] = ny / len;
				s[o + 5] = nz / len;
			}
		}
		return s;
	}
}
