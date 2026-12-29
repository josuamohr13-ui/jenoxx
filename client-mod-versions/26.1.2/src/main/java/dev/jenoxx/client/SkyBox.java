package dev.jenoxx.client;

import java.util.Random;
import java.util.stream.IntStream;

/**
 * Nachthimmel fuer Custom Sky: eine Cubemap (6 Seiten in einem 3x2-Atlas) mit tausenden Sternen in echten Farben,
 * der Milchstrasse samt Staubbaendern, schwachen Nebeln und mondbeschienenen Schleierwolken, die die Sterne dahinter
 * verdecken. Wird einmal im Hintergrund erzeugt (ohne Minecraft-Klassen) und dann wie die Vanilla-Sterne additiv
 * gezeichnet - sie dreht sich mit der Tageszeit und blendet zum Tag hin aus.
 * <p>
 * Pixel: ARGB, Alpha = Helligkeit, RGB = Farbe (fuer SRC_ALPHA/ONE-Mischung wie bei Sonne und Sternen).
 */
public final class SkyBox {
	/** Kantenlaenge einer Wuerfelseite und Rand gegen Naehte beim Filtern. */
	public static final int FACE = 1280, PAD = 3, CELL = FACE + 2 * PAD, WIDTH = CELL * 3, HEIGHT = CELL * 2;

	private static volatile int[] pixels;
	/** Welcher Himmel (0 = Nachthimmel, sonst MySkies.key) gerade entsteht, fertig ist und auf der Grafikkarte liegt. */
	private static volatile int loading = -1, ready = -1, shown = -1;
	private static long shownAt;

	private static int wanted() {
		return CustomSky.scene() == null ? 0 : MySkies.key(Settings.SKY_SCENE.get());
	}

	/** Liegt der gewaehlte Himmel schon auf der Grafikkarte? */
	public static boolean current() {
		return shown == wanted();
	}

	/** Drehung: der Nachthimmel folgt den Sternen, die Himmel-Welten stehen gerade und drehen sich nur langsam. */
	public static org.joml.Matrix4f matrix(org.joml.Matrix4f stars) {
		return CustomSky.scene() == null ? stars : new org.joml.Matrix4f().rotateY(turn());
	}

	public static float turn() {
		double spin = System.currentTimeMillis() % 86_400_000L / 60000.0 * Settings.SKY_SPIN.get() * 2;
		return (float) Math.toRadians((Settings.SKY_TURN.get() + spin) % 360);
	}

	private SkyBox() {}

	/** Erzeugung starten (einmal, im Hintergrund). */
	public static void prepare() {
		int want = wanted();
		if (loading == want || ready == want && pixels != null) {
			return;
		}
		if (loading >= 0) {
			return; // erst den laufenden fertig werden lassen
		}
		loading = want;
		MySkies.Sky sky = want == 0 ? null : MySkies.at(Settings.SKY_SCENE.get());
		Thread t = new Thread(() -> {
			try {
				long t0 = System.nanoTime();
				int[] px = sky == null ? generate(NIGHT) : SkyScenes.generate(sky.base(), sky.edit());
				ready = want;
				pixels = px;
				loading = -1;
				JenoXxClient.LOGGER.info("Custom Sky: Himmel {} erzeugt ({} ms)", want, (System.nanoTime() - t0) / 1_000_000);
			} catch (Throwable e) {
				JenoXxClient.LOGGER.warn("Custom Sky: Himmel fehlgeschlagen", e); // bleibt auf "loading": nicht endlos neu versuchen
			}
		}, "JenoXx-SkyBox");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
	}

	/** Fertige Pixel (oder null, solange noch erzeugt wird). Nach dem Hochladen mit {@link #release()} freigeben. */
	public static int[] pixels() {
		return ready == wanted() ? pixels : null;
	}

	public static void release() {
		pixels = null;
		shown = ready;
		shownAt = System.currentTimeMillis();
	}

	/** Soll der Nachthimmel gezeichnet werden? (Custom Sky an, Oberwelt, Schalter an) */
	public static boolean active() {
		return CustomSky.active() && (CustomSky.scene() != null || Settings.SKY_BOX.bool());
	}

	/** Farbe (RGB 0..1) und Deckkraft fuer die aktuelle Sternen-Helligkeit (0..1). */
	public static float[] color(float starBrightness) {
		float a = Math.max(0, Math.min(1, starBrightness)) * Settings.SKY_BOX_BRIGHTNESS.get() / 100f;
		a *= Math.min(1, (System.currentTimeMillis() - shownAt) / 900f); // neuer Himmel blendet weich ein
		if (CustomSky.scene() != null) {
			a *= CustomSky.sceneLight();
			return new float[]{1, 1, 1, Math.min(1, a)};
		}
		int tint = CustomSky.nightTint();
		return new float[]{((tint >> 16) & 255) / 255f, ((tint >> 8) & 255) / 255f, (tint & 255) / 255f, Math.min(1, a)};
	}

	// ---------- Geometrie ----------

	/** Richtung (Einheitsvektor) fuer Seite f und Seitenkoordinaten s,t (-1..1, darueber hinaus fuer den Rand). */
	public static void dir(int f, float s, float t, float[] out) {
		float x, y, z;
		switch (f) {
			case 0 -> { x = 1; y = -t; z = -s; }
			case 1 -> { x = -1; y = -t; z = s; }
			case 2 -> { x = s; y = 1; z = t; }
			case 3 -> { x = s; y = -1; z = -t; }
			case 4 -> { x = s; y = -t; z = 1; }
			default -> { x = -s; y = -t; z = -1; }
		}
		float l = (float) Math.sqrt(x * x + y * y + z * z);
		out[0] = x / l;
		out[1] = y / l;
		out[2] = z / l;
	}

	/**
	 * Die 6 Seiten als Vierecke: je 4 Ecken (x, y, z, u, v) - Wuerfel mit "Radius" r um die Kamera.
	 * Reihenfolge der Ecken: (s,t) = (-1,-1), (1,-1), (1,1), (-1,1) - von innen gesehen die Vorderseite.
	 */
	public static float[] quads(float r) {
		float[] out = new float[6 * 4 * 5];
		float[] d = new float[3];
		int[][] st = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}; // gegen den Uhrzeigersinn von innen gesehen
		int o = 0;
		for (int f = 0; f < 6; f++) {
			int cx = (f % 3) * CELL, cy = (f / 3) * CELL;
			for (int[] c : st) {
				// Ecke des Wuerfels (nicht normiert, damit die Seite eben bleibt)
				float s = c[0], t = c[1];
				float x, y, z;
				switch (f) {
					case 0 -> { x = 1; y = -t; z = -s; }
					case 1 -> { x = -1; y = -t; z = s; }
					case 2 -> { x = s; y = 1; z = t; }
					case 3 -> { x = s; y = -1; z = -t; }
					case 4 -> { x = s; y = -t; z = 1; }
					default -> { x = -s; y = -t; z = -1; }
				}
				out[o++] = x * r;
				out[o++] = y * r;
				out[o++] = z * r;
				out[o++] = (cx + PAD + (s + 1) * 0.5f * FACE) / WIDTH;
				out[o++] = (cy + PAD + (t + 1) * 0.5f * FACE) / HEIGHT;
			}
		}
		return out;
	}

	// ---------- Erzeugung ----------

	record Star(float x, float y, float z, float r, float g, float b, float size) {}

	/** Der Nachthimmel mit seinen festen Teilen (Milchstrasse, Nebel, Sterne). */
	static final class Night {
		private static final int[] NEBULA = {0x6A3CFF, 0x2FB8C8, 0xD04A9A, 0x3F6BFF};
		final Star[] stars;
		private final Noise noise;
		// Milchstrasse: Ebene (Normale) und Zentrum der Galaxis
		private final float[] n = norm(0.35f, 0.42f, 0.84f), c = norm(cross(n, new float[]{0, 1, 0})), c2 = cross(n, c);
		private final float[][] neb = new float[4][]; // ein paar farbige Wolken

		Night(long seed) {
			Random rnd = new Random(seed);
			noise = new Noise(seed);
			stars = stars(rnd, n);
			for (int i = 0; i < neb.length; i++) {
				neb[i] = norm((float) rnd.nextGaussian(), (float) rnd.nextGaussian() * 0.6f + 0.3f, (float) rnd.nextGaussian());
			}
		}

		/** Licht (r, g, b) in dieser Richtung ohne Sterne, wird zu light[k..] addiert; Ergebnis = Schleierwolke davor (0..1). */
		float paint(float[] d, float[] light, int k) {
			// Milchstrasse
			float lat = dot(d, n);
			float lon = (float) Math.atan2(dot(d, c2), dot(d, c));
			float band = (float) Math.exp(-(lat * lat) / (0.17f * 0.17f));
			float bulge = (float) (Math.exp(-(lat * lat) / (0.27f * 0.27f)) * Math.exp(-(lon * lon) / (0.55f * 0.55f)));
			if (band + bulge > 0.004f) {
				float f1 = noise.fbm(d[0] * 3.2f, d[1] * 3.2f, d[2] * 3.2f, 6);
				float f2 = noise.fbm(d[0] * 9f + 7, d[1] * 9f, d[2] * 9f - 3, 4);
				float dust = smooth(0.02f, 0.32f, noise.fbm(d[0] * 5.5f + 13, d[1] * 5.5f, d[2] * 5.5f, 5) + 0.12f * f2)
						* (float) Math.exp(-(lat - 0.02f) * (lat - 0.02f) / (0.07f * 0.07f));
				float glow = (band * 0.55f + bulge * 1.1f) * clamp(0.35f + 1.1f * f1 + 0.35f * f2, 0, 2) * (1 - 0.88f * dust);
				glow *= 0.16f;
				float warm = clamp(bulge * 1.4f, 0, 1);
				light[k] += glow * (0.72f + 0.3f * warm);
				light[k + 1] += glow * (0.78f + 0.1f * warm);
				light[k + 2] += glow * (1.0f - 0.3f * warm);
			}
			// Nebel
			for (int q = 0; q < neb.length; q++) {
				float cosA = dot(d, neb[q]);
				if (cosA > 0.86f) {
					float w = smooth(0.86f, 1f, cosA);
					float v = noise.fbm(d[0] * 6 + q * 3, d[1] * 6, d[2] * 6 - q, 5);
					float g = w * w * clamp(v + 0.15f, 0, 1) * 0.06f;
					int col = NEBULA[q];
					light[k] += g * ((col >> 16) & 255) / 255f;
					light[k + 1] += g * ((col >> 8) & 255) / 255f;
					light[k + 2] += g * (col & 255) / 255f;
				}
			}
			// Schleierwolken: grosse Felder, darin feine Struktur (Domain Warping)
			float wx = noise.fbm(d[0] * 1.6f + 31, d[1] * 1.6f, d[2] * 1.6f, 3) * 0.9f;
			float wz = noise.fbm(d[0] * 1.6f, d[1] * 1.6f - 17, d[2] * 1.6f, 3) * 0.9f;
			float big = noise.fbm(d[0] * 1.3f - 5, d[1] * 1.3f + 9, d[2] * 1.3f, 3);
			float detail = noise.fbm(d[0] * 4.2f + wx, d[1] * 4.2f, d[2] * 4.2f + wz, 6);
			return smooth(-0.05f, 0.25f, big) * smooth(0.0f, 0.38f, detail + 0.25f * big);
		}
	}

	static final long NIGHT = 20260205L;

	static int[] generate(long seed) {
		Night night = new Night(seed);

		int[] out = new int[WIDTH * HEIGHT];
		for (int f = 0; f < 6; f++) {
			final int face = f;
			float[] light = new float[CELL * CELL * 3];
			// 1) Milchstrasse, Nebel, Wolken (pro Zeile parallel)
			float[] cloud = new float[CELL * CELL];
			IntStream.range(0, CELL).parallel().forEach(j -> {
				float[] d = new float[3];
				for (int i = 0; i < CELL; i++) {
					float s = ((i - PAD + 0.5f) / FACE) * 2 - 1, t = ((j - PAD + 0.5f) / FACE) * 2 - 1;
					dir(face, s, t, d);
					cloud[j * CELL + i] = night.paint(d, light, (j * CELL + i) * 3);
				}
			});
			// 2) Sterne
			for (Star st : night.stars) {
				splat(face, st, light);
			}
			// 3) Wolken verdecken Sterne und leuchten selbst schwach (Mondlicht)
			int ox = (f % 3) * CELL, oy = (f / 3) * CELL;
			for (int j = 0; j < CELL; j++) {
				for (int i = 0; i < CELL; i++) {
					int k = (j * CELL + i) * 3;
					float cov = cloud[j * CELL + i];
					float keep = 1 - 0.9f * cov;
					float lr = light[k] * keep + cov * 0.1f * 0.82f;
					float lg = light[k + 1] * keep + cov * 0.1f * 0.88f;
					float lb = light[k + 2] * keep + cov * 0.1f * 1.0f;
					// weiches Abrollen statt hartem Abschneiden
					lr = 1 - (float) Math.exp(-lr * 1.6f);
					lg = 1 - (float) Math.exp(-lg * 1.6f);
					lb = 1 - (float) Math.exp(-lb * 1.6f);
					float a = Math.max(lr, Math.max(lg, lb));
					int argb = 0;
					if (a > 0.5f / 255f) {
						int A = Math.min(255, Math.round(a * 255));
						int R = Math.min(255, Math.round(lr / a * 255)), G = Math.min(255, Math.round(lg / a * 255)), B = Math.min(255, Math.round(lb / a * 255));
						argb = A << 24 | R << 16 | G << 8 | B;
					}
					out[(oy + j) * WIDTH + ox + i] = argb;
				}
			}
		}
		return out;
	}

	private static Star[] stars(Random rnd, float[] n) {
		int bright = 2600, faint = 9000, band = 14000;
		Star[] out = new Star[bright + faint + band];
		int o = 0;
		for (int i = 0; i < out.length; i++) {
			float[] d;
			if (i < bright + faint) {
				d = norm((float) rnd.nextGaussian(), (float) rnd.nextGaussian(), (float) rnd.nextGaussian());
			} else { // zusaetzliche schwache Sterne in der Milchstrasse
				float[] r = norm((float) rnd.nextGaussian(), (float) rnd.nextGaussian(), (float) rnd.nextGaussian());
				float lat = dot(r, n), target = (float) rnd.nextGaussian() * 0.12f;
				d = norm(r[0] + n[0] * (target - lat), r[1] + n[1] * (target - lat), r[2] + n[2] * (target - lat));
			}
			// Helligkeit: wenige helle, viele schwache (Potenzgesetz)
			float u = rnd.nextFloat();
			float mag;
			if (i < bright) {
				mag = 0.35f + 0.65f * (float) Math.pow(u, 3.2);
			} else if (i < bright + faint) {
				mag = 0.12f + 0.3f * (float) Math.pow(u, 2.2);
			} else {
				mag = 0.07f + 0.2f * (float) Math.pow(u, 2.5);
			}
			if (i < 70) {
				mag = 1.4f + rnd.nextFloat() * 1.6f; // die hellsten
			}
			// Farbe nach Temperatur: blau-weiss .. weiss .. gelb .. orange
			float temp = rnd.nextFloat();
			float r, g, b;
			if (temp < 0.18f) { r = 0.68f; g = 0.78f; b = 1.0f; }
			else if (temp < 0.62f) { r = 0.92f; g = 0.95f; b = 1.0f; }
			else if (temp < 0.85f) { r = 1.0f; g = 0.93f; b = 0.8f; }
			else { r = 1.0f; g = 0.78f; b = 0.58f; }
			out[o++] = new Star(d[0], d[1], d[2], r * mag, g * mag, b * mag, mag);
		}
		return out;
	}

	/** Stern als weicher Punkt (Gauss) auf Seite f, mit Lichthof bei hellen Sternen. */
	static void splat(int f, Star st, float[] light) {
		float x = st.x(), y = st.y(), z = st.z();
		// Seitenkoordinaten (Umkehrung von dir())
		float s, t, m;
		switch (f) {
			case 0 -> { m = x; s = -z; t = -y; }
			case 1 -> { m = -x; s = z; t = -y; }
			case 2 -> { m = y; s = x; t = z; }
			case 3 -> { m = -y; s = x; t = -z; }
			case 4 -> { m = z; s = x; t = -y; }
			default -> { m = -z; s = -x; t = -y; }
		}
		if (m <= 0.2f) {
			return;
		}
		s /= m;
		t /= m;
		float px = (s + 1) * 0.5f * FACE + PAD - 0.5f, py = (t + 1) * 0.5f * FACE + PAD - 0.5f;
		boolean halo = st.size() > 1.0f;
		float sigma = 0.55f + 0.35f * Math.min(1.5f, st.size());
		int rad = halo ? 9 : 3;
		if (px < -rad || py < -rad || px > CELL + rad || py > CELL + rad) {
			return;
		}
		int x0 = Math.max(0, (int) Math.floor(px - rad)), x1 = Math.min(CELL - 1, (int) Math.ceil(px + rad));
		int y0 = Math.max(0, (int) Math.floor(py - rad)), y1 = Math.min(CELL - 1, (int) Math.ceil(py + rad));
		float inv = 1 / (2 * sigma * sigma);
		for (int j = y0; j <= y1; j++) {
			for (int i = x0; i <= x1; i++) {
				float dx = i - px, dy = j - py, d2 = dx * dx + dy * dy;
				float w = (float) Math.exp(-d2 * inv);
				if (halo) {
					w += 0.05f * (float) Math.exp(-d2 / 18f) + 0.012f * (float) Math.exp(-d2 / 60f);
				}
				if (w < 0.002f) {
					continue;
				}
				int k = (j * CELL + i) * 3;
				light[k] += st.r() * w;
				light[k + 1] += st.g() * w;
				light[k + 2] += st.b() * w;
			}
		}
	}

	// ---------- Mathe ----------

	static float dot(float[] a, float[] b) {
		return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
	}

	static float[] cross(float[] a, float[] b) {
		return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
	}

	static float[] norm(float... v) {
		float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
		return new float[]{v[0] / l, v[1] / l, v[2] / l};
	}

	static float clamp(float v, float lo, float hi) {
		return v < lo ? lo : v > hi ? hi : v;
	}

	static float smooth(float a, float b, float v) {
		float t = clamp((v - a) / (b - a), 0, 1);
		return t * t * (3 - 2 * t);
	}

	/** Gradient-Rauschen (verbessertes Perlin) mit fbm. */
	static final class Noise {
		private final int[] p = new int[512];

		Noise(long seed) {
			int[] perm = new int[256];
			for (int i = 0; i < 256; i++) {
				perm[i] = i;
			}
			Random r = new Random(seed ^ 0x5DEECE66DL);
			for (int i = 255; i > 0; i--) {
				int j = r.nextInt(i + 1), t = perm[i];
				perm[i] = perm[j];
				perm[j] = t;
			}
			for (int i = 0; i < 512; i++) {
				p[i] = perm[i & 255];
			}
		}

		float fbm(float x, float y, float z, int oct) {
			float sum = 0, amp = 0.5f, norm = 0;
			for (int o = 0; o < oct; o++) {
				sum += amp * noise(x, y, z);
				norm += amp;
				x = x * 2.03f + 1.7f;
				y = y * 2.03f - 0.9f;
				z = z * 2.03f + 2.3f;
				amp *= 0.5f;
			}
			return sum / norm;
		}

		float noise(float x, float y, float z) {
			int X = (int) Math.floor(x) & 255, Y = (int) Math.floor(y) & 255, Z = (int) Math.floor(z) & 255;
			x -= (float) Math.floor(x);
			y -= (float) Math.floor(y);
			z -= (float) Math.floor(z);
			float u = fade(x), v = fade(y), w = fade(z);
			int A = p[X] + Y, AA = p[A] + Z, AB = p[A + 1] + Z, B = p[X + 1] + Y, BA = p[B] + Z, BB = p[B + 1] + Z;
			return lerp(w, lerp(v, lerp(u, grad(p[AA], x, y, z), grad(p[BA], x - 1, y, z)),
							lerp(u, grad(p[AB], x, y - 1, z), grad(p[BB], x - 1, y - 1, z))),
					lerp(v, lerp(u, grad(p[AA + 1], x, y, z - 1), grad(p[BA + 1], x - 1, y, z - 1)),
							lerp(u, grad(p[AB + 1], x, y - 1, z - 1), grad(p[BB + 1], x - 1, y - 1, z - 1))));
		}

		private static float fade(float t) {
			return t * t * t * (t * (t * 6 - 15) + 10);
		}

		private static float lerp(float t, float a, float b) {
			return a + t * (b - a);
		}

		private static float grad(int hash, float x, float y, float z) {
			int h = hash & 15;
			float u = h < 8 ? x : y, v = h < 4 ? y : h == 12 || h == 14 ? x : z;
			return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
		}
	}
}
