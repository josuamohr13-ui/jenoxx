package dev.jenoxx.client;

import java.util.Random;
import java.util.stream.IntStream;

/**
 * Himmel-Welten fuer Custom Sky: fertige Rundum-Himmel (Galaxie, Polarlicht, Planeten, Schwarzes Loch ...), die auch
 * am Tag zu sehen sind. Alles wird berechnet, es gibt keine Bilddateien. Diese Klasse kennt kein Minecraft: sie liefert
 * die Pixel fuer den Wuerfel aus {@link SkyBox} (gleiches Format, wird auf die Grundfarben addiert).
 */
public final class SkyScenes {
	/** Grundfarben oben und am Horizont, Wolkenfarbe; day = wird nachts dunkler (helle Himmel). */
	public record Scene(String name, int zenith, int horizon, int cloud, boolean day, int stars) {}

	public static final Scene[] ALL = {
			new Scene("Colours + starry night", 0, 0, 0xFFFFFF, false, 0),
			new Scene("Galaxy", 0x080616, 0x24183F, 0x6A5C94, false, 9000),
			new Scene("Aurora", 0x04101A, 0x0D3136, 0x5F9A97, false, 6000),
			new Scene("Planets", 0x05070F, 0x17264A, 0x5E74A8, false, 8000),
			new Scene("Black Hole", 0x030307, 0x1A1420, 0x7A6A6A, false, 9000),
			new Scene("Neon Nebula", 0x07041A, 0x1E1245, 0x7F5FB5, false, 7000),
			new Scene("Sunset Clouds", 0x3A2F6E, 0xF08A5A, 0xFFC0A8, true, 900),
			new Scene("Cotton Clouds", 0x5E9CF2, 0xF7CDE2, 0xFFEAF4, true, 0),
	};

	/**
	 * Selbst bearbeiteter Himmel: color/strength = einfaerben, hue = Farben verschieben (Grad), sat/bright/contrast/stars in
	 * Prozent; top/horizon/cloud = eigene Grundfarben, -1 = passend zum Rest.
	 */
	public record Edit(int color, int strength, int hue, int sat, int bright, int contrast, int stars, int top, int horizon, int cloud) {
		public static final Edit NONE = new Edit(0xFF3B30, 0, 0, 100, 100, 100, 100, -1, -1, -1);

		boolean plain() {
			return strength == 0 && hue == 0 && sat == 100 && bright == 100 && contrast == 100;
		}
	}

	/** Dieser Himmel mit den geaenderten Grundfarben. */
	static Scene scene(String name, int base, Edit e) {
		Scene s = ALL[base];
		return new Scene(name, e.top() >= 0 ? e.top() : tone(s.zenith(), e), e.horizon() >= 0 ? e.horizon() : tone(s.horizon(), e),
				e.cloud() >= 0 ? e.cloud() : tone(s.cloud(), e), s.day(), s.stars());
	}

	/** Grundfarbe umfaerben (Helligkeit und Kontrast gelten nur fuer das Leuchten). */
	private static int tone(int rgb, Edit e) {
		float[] v = {((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f};
		new Tone(new Edit(e.color(), e.strength(), e.hue(), e.sat(), 100, 100, 100, -1, -1, -1)).apply(v);
		return ch(v[0]) << 16 | ch(v[1]) << 8 | ch(v[2]);
	}

	/** Farb-Rechnung einer Bearbeitung, einmal vorbereitet. */
	private static final class Tone {
		private final boolean plain;
		private final float a, b, c, sat, k, bright, contrast, tr, tg, tb;

		Tone(Edit e) {
			plain = e.plain();
			double h = Math.toRadians(e.hue()), cos = Math.cos(h), sin = Math.sin(h) / Math.sqrt(3);
			a = (float) (cos + (1 - cos) / 3); // Drehung um die Grauachse
			b = (float) ((1 - cos) / 3 - sin);
			c = (float) ((1 - cos) / 3 + sin);
			sat = e.sat() / 100f;
			k = e.strength() / 100f;
			bright = e.bright() / 100f;
			contrast = e.contrast() / 100f;
			tr = ((e.color() >> 16) & 255) / 255f;
			tg = ((e.color() >> 8) & 255) / 255f;
			tb = (e.color() & 255) / 255f;
		}

		void apply(float[] v) {
			if (plain) {
				return;
			}
			float r = Math.max(0, a * v[0] + b * v[1] + c * v[2]), g = Math.max(0, c * v[0] + a * v[1] + b * v[2]), l = Math.max(0, b * v[0] + c * v[1] + a * v[2]);
			float grey = 0.3f * r + 0.59f * g + 0.11f * l;
			r = Math.max(0, grey + (r - grey) * sat);
			g = Math.max(0, grey + (g - grey) * sat);
			l = Math.max(0, grey + (l - grey) * sat);
			float m = Math.max(r, Math.max(g, l));
			if (k > 0) {
				float w = SkyBox.smooth(0.4f, 1f, m) * 0.55f; // helle Stellen gehen ins Weisse, sonst wirkt es flach
				r += (m * (tr + (1 - tr) * w) - r) * k;
				g += (m * (tg + (1 - tg) * w) - g) * k;
				l += (m * (tb + (1 - tb) * w) - l) * k;
			}
			float f = bright;
			if (contrast != 1 && m > 0.0001f) {
				f *= (float) Math.pow(m, contrast - 1);
			}
			v[0] = Math.min(1, r * f);
			v[1] = Math.min(1, g * f);
			v[2] = Math.min(1, l * f);
		}
	}

	public static String[] names() {
		String[] n = new String[ALL.length];
		for (int i = 0; i < n.length; i++) {
			n[i] = ALL[i].name();
		}
		return n;
	}

	private SkyScenes() {}

	private interface Painter {
		/** d = Richtung, out = {r, g, b, Sterne sichtbar 0..1}. */
		void paint(float[] d, float[] out);
	}

	private static Painter painter(int scene) {
		if (scene == 0) { // der Nachthimmel von "Colours + starry night"
			SkyBox.Night night = new SkyBox.Night(SkyBox.NIGHT);
			return (d, o) -> {
				float cloud = night.paint(d, o, 0), keep = 1 - 0.9f * cloud;
				o[0] = o[0] * keep + cloud * 0.082f;
				o[1] = o[1] * keep + cloud * 0.088f;
				o[2] = o[2] * keep + cloud * 0.1f;
				o[3] = keep;
			};
		}
		SkyBox.Noise n = new SkyBox.Noise(4711L + scene * 97L);
		return switch (scene) {
			case 1 -> galaxy(n);
			case 2 -> aurora(n);
			case 3 -> planets(n);
			case 4 -> blackHole(n);
			case 5 -> nebula(n);
			case 6 -> clouds(n, true);
			default -> clouds(n, false);
		};
	}

	/** Blickrichtung der Vorschau (Grad), bei der man das Schoenste von diesem Himmel sieht. */
	private static final int[] LOOK = {30, 200, 200, 150, 142, 200, 200, 200};
	private static final double PITCH = Math.toRadians(20);

	/**
	 * Gemaltes Licht ohne Farben: light = {r, g, b, Sterne sichtbar} je Pixel, up = Hoehe ueber dem Horizont, land = Boden davor.
	 * turn = Himmel gedreht (Grad), look = man selbst schaut woanders hin (dann dreht sich auch der Boden).
	 */
	record Raw(int scene, int w, int h, float[] light, float[] stars, float[] up, SkyGround.Land land) {}

	static Raw raw(int scene, int w, int h, int turn, int look) {
		Painter p = painter(scene);
		double yaw = Math.toRadians(LOOK[scene] + turn + look), cy = Math.cos(yaw), sy = Math.sin(yaw), cp = Math.cos(PITCH), sp = Math.sin(PITCH);
		float[] light = new float[w * h * 3];
		double f = Math.min(w * 0.58, h * 0.86);
		SkyGround.Land land = SkyGround.paint(w, h, Math.toRadians(look), PITCH, f);
		// Sterne so gross wie im Spiel (dort hat eine Wuerfelseite SkyBox.FACE Bildpunkte)
		double zoom = f / (SkyBox.FACE / 2.0);
		SkyBox.Star[] stars = scene == 0 ? new SkyBox.Night(SkyBox.NIGHT).stars : stars(new Random(99L + scene), ALL[scene].stars());
		for (SkyBox.Star s : stars) {
			double x = s.x() * cy + s.z() * sy, z = -s.x() * sy + s.z() * cy, y = s.y() * cp - z * sp, d = s.y() * sp + z * cp;
			if (d < 0.1) {
				continue;
			}
			double px = w / 2.0 - x / d * f - 0.5, py = h / 2.0 - y / d * f - 0.5;
			double real = (0.55 + 0.35 * Math.min(1.5, s.size())) * zoom, sigma = Math.max(0.42, real);
			float k = (float) Math.min(1, real / sigma * 1.15);
			boolean halo = s.size() > 1;
			int r = halo ? (int) Math.ceil(9 * zoom) + 1 : 2;
			for (int j = Math.max(0, (int) py - r); j <= Math.min(h - 1, (int) py + r + 1); j++) {
				for (int i = Math.max(0, (int) px - r); i <= Math.min(w - 1, (int) px + r + 1); i++) {
					double d2 = (i - px) * (i - px) + (j - py) * (j - py);
					float v = (float) Math.exp(-d2 / (2 * sigma * sigma)) * k;
					if (halo) {
						v += 0.05f * (float) Math.exp(-d2 / (18 * zoom * zoom)) + 0.012f * (float) Math.exp(-d2 / (60 * zoom * zoom));
					}
					int at = (j * w + i) * 3;
					light[at] += s.r() * v;
					light[at + 1] += s.g() * v;
					light[at + 2] += s.b() * v;
				}
			}
		}
		float[] paint = new float[w * h * 4], up = new float[w * h];
		IntStream.range(0, h).parallel().forEach(j -> {
			float[] c = new float[4];
			for (int i = 0; i < w; i++) {
				if (land.color()[j * w + i] != 0) {
					continue; // hier steht ein Block davor
				}
				double x = (w / 2.0 - i - 0.5) / f, y = (h / 2.0 - j - 0.5) / f, ry = y * cp + sp, rz = -y * sp + cp;
				float[] d = SkyBox.norm((float) (x * cy - rz * sy), (float) ry, (float) (x * sy + rz * cy));
				c[0] = c[1] = c[2] = 0;
				c[3] = 1;
				if (d[1] > -0.03f) {
					p.paint(d, c);
				}
				System.arraycopy(c, 0, paint, (j * w + i) * 4, 4);
				up[j * w + i] = d[1];
			}
		});
		return new Raw(scene, w, h, paint, light, up, land);
	}

	/** Farben und Licht fuer ein Bild: glow/tint = Staerke und Farbton des Leuchtens, day = Tageslicht auf dem Boden (0..1). */
	record Mood(int zenith, int horizon, float glow, int tint, float day) {}

	/** Fertiges Bild mit den Farben der Bearbeitung (schnell, fuer die Live-Vorschau). corner = runde Ecken in Pixeln. */
	static int[] compose(Raw raw, Edit e, Mood m, float corner) {
		int w = raw.w(), h = raw.h();
		Tone tone = new Tone(e);
		float more = e.stars() / 100f;
		float[] tint = {((m.tint() >> 16) & 255) / 255f, ((m.tint() >> 8) & 255) / 255f, (m.tint() & 255) / 255f};
		// nachts ist der Boden dunkel und etwas blau
		float[] ground = {0.13f + 0.87f * m.day(), 0.16f + 0.84f * m.day(), 0.25f + 0.75f * m.day()};
		int[] out = new int[w * h];
		IntStream.range(0, h).parallel().forEach(j -> {
			float[] v = new float[3];
			for (int i = 0; i < w; i++) {
				int at = j * w + i, argb = 0, block = raw.land().color()[at];
				if (block != 0) {
					float haze = raw.land().haze()[at];
					for (int q = 0; q < 3; q++) {
						int sh = 16 - 8 * q;
						float c = ((block >> sh) & 255) / 255f * ground[q];
						argb = argb << 8 | ch(c + (((m.horizon() >> sh) & 255) / 255f - c) * haze);
					}
				} else {
					float up = raw.up()[at], fade = SkyBox.smooth(-0.03f, 0.17f, up);
					for (int q = 0; q < 3; q++) {
						v[q] = 1 - (float) Math.exp(-Math.max(0, raw.light()[at * 4 + q]) * 1.6f);
					}
					tone.apply(v);
					// wie SkyHorizon: ein flacher Kegel in der Farbe des Horizonts
					float tan = up / (float) Math.sqrt(Math.max(0.0001f, 1 - up * up));
					int base = CustomSky.mix(m.horizon(), m.zenith(), SkyBox.clamp((tan * 100 - 2.4f) / (13.6f + tan * 100), 0, 1));
					for (int q = 0; q < 3; q++) {
						float star = (float) Math.exp(-raw.stars()[at * 3 + q] * raw.light()[at * 4 + 3] * more * 1.6f);
						argb = argb << 8 | ch((1 - (1 - v[q]) * star) * fade * m.glow() * tint[q] + ((base >> (16 - 8 * q)) & 255) / 255f);
					}
				}
				out[at] = Math.round(255 * PreviewScene.cover(i + 0.5f, j + 0.5f, w, h, corner)) << 24 | argb;
			}
		});
		return out;
	}

	/** Dieser Himmel, wie er im Spiel ueber dem Boden steht. */
	static Mood mood(int scene, Edit e, float bright, float day) {
		Scene s = scene("", scene, e);
		return new Mood(s.zenith(), s.horizon(), bright, 0xFFFFFF, day);
	}

	static int[] generate(int scene, Edit e) {
		Tone tone = new Tone(e);
		float more = e.stars() / 100f;
		Painter p = painter(scene);
		int div = scene == 3 || scene == 4 ? 1 : 2; // weiche Himmel in halber Aufloesung, Sterne immer scharf
		SkyBox.Star[] stars = stars(new Random(99L + scene), ALL[scene].stars());
		int cell = SkyBox.CELL, pad = SkyBox.PAD, face = SkyBox.FACE;
		int[] out = new int[SkyBox.WIDTH * SkyBox.HEIGHT];
		int gn = (cell + div - 1) / div + 2;
		for (int f = 0; f < 6; f++) {
			if (f == 3) {
				continue; // unten ist nur Boden
			}
			final int ff = f;
			float[] grid = new float[gn * gn * 4];
			IntStream.range(0, gn).parallel().forEach(j -> {
				float[] d = new float[3], c = new float[4];
				for (int i = 0; i < gn; i++) {
					float s = ((i * div - pad + 0.5f) / face) * 2 - 1, t = ((j * div - pad + 0.5f) / face) * 2 - 1;
					SkyBox.dir(ff, s, t, d);
					int k = (j * gn + i) * 4;
					if (d[1] < -0.06f) {
						continue;
					}
					c[0] = c[1] = c[2] = 0;
					c[3] = 1;
					p.paint(d, c);
					System.arraycopy(c, 0, grid, k, 4);
				}
			});
			float[] light = new float[cell * cell * 3];
			for (SkyBox.Star st : stars) {
				SkyBox.splat(f, st, light);
			}
			int ox = (f % 3) * cell, oy = (f / 3) * cell;
			IntStream.range(0, cell).parallel().forEach(j -> {
				float[] d = new float[3];
				float gy = j / (float) div;
				int y0 = (int) gy;
				float fy = gy - y0;
				for (int i = 0; i < cell; i++) {
					SkyBox.dir(ff, ((i - pad + 0.5f) / face) * 2 - 1, ((j - pad + 0.5f) / face) * 2 - 1, d);
					float fade = SkyBox.smooth(-0.03f, 0.17f, d[1]); // am Horizont in den Dunst uebergehen
					if (fade <= 0) {
						continue;
					}
					float gx = i / (float) div;
					int x0 = (int) gx, a = (y0 * gn + x0) * 4, b = a + 4, c = a + gn * 4, n = c + 4;
					float fx = gx - x0, w0 = (1 - fx) * (1 - fy), w1 = fx * (1 - fy), w2 = (1 - fx) * fy, w3 = fx * fy;
					float mask = grid[a + 3] * w0 + grid[b + 3] * w1 + grid[c + 3] * w2 + grid[n + 3] * w3;
					int k = (j * cell + i) * 3;
					float[] v = new float[3];
					float max = 0;
					for (int q = 0; q < 3; q++) {
						float l = grid[a + q] * w0 + grid[b + q] * w1 + grid[c + q] * w2 + grid[n + q] * w3;
						v[q] = 1 - (float) Math.exp(-Math.max(0, l) * 1.6f);
					}
					tone.apply(v);
					for (int q = 0; q < 3; q++) { // Sterne behalten ihre eigene Farbe
						v[q] = (1 - (1 - v[q]) * (float) Math.exp(-light[k + q] * mask * more * 1.6f)) * fade;
						max = Math.max(max, v[q]);
					}
					if (max < 0.5f / 255f) {
						continue;
					}
					int A = Math.min(255, Math.round(max * 255));
					out[(oy + j) * SkyBox.WIDTH + ox + i] = A << 24 | ch(v[0] / max) << 16 | ch(v[1] / max) << 8 | ch(v[2] / max);
				}
			});
		}
		return out;
	}

	private static int ch(float v) {
		return Math.max(0, Math.min(255, Math.round(v * 255)));
	}

	private static SkyBox.Star[] stars(Random rnd, int count) {
		SkyBox.Star[] out = new SkyBox.Star[count];
		for (int i = 0; i < count; i++) {
			float[] d = SkyBox.norm((float) rnd.nextGaussian(), (float) rnd.nextGaussian(), (float) rnd.nextGaussian());
			float mag = i < count / 140 ? 1.3f + rnd.nextFloat() * 1.5f : 0.1f + 0.75f * (float) Math.pow(rnd.nextFloat(), 3.4);
			float t = rnd.nextFloat();
			float r = t < 0.25f ? 0.68f : t < 0.7f ? 0.95f : 1f, g = t < 0.25f ? 0.8f : t < 0.7f ? 0.96f : 0.86f, b = t < 0.7f ? 1f : 0.7f;
			out[i] = new SkyBox.Star(d[0], d[1], d[2], r * mag, g * mag, b * mag, mag);
		}
		return out;
	}

	private static void add(float[] out, int rgb, float k) {
		out[0] += ((rgb >> 16) & 255) / 255f * k;
		out[1] += ((rgb >> 8) & 255) / 255f * k;
		out[2] += (rgb & 255) / 255f * k;
	}

	private static float sq(float v) {
		return v * v;
	}

	private static float exp(float v) {
		return (float) Math.exp(v);
	}

	// ---------- Galaxie ----------

	private static Painter galaxy(SkyBox.Noise n) {
		float[] c = SkyBox.norm(-0.35f, 0.62f, -0.7f);           // Kern
		float[] u = SkyBox.norm(SkyBox.cross(c, new float[]{0, 1, 0}));
		float[] v = SkyBox.cross(u, c);
		float[] b = SkyBox.norm(u[0] * 0.75f + v[0] * 0.66f, u[1] * 0.75f + v[1] * 0.66f, u[2] * 0.75f + v[2] * 0.66f); // Richtung des Bands
		float[] nn = SkyBox.cross(c, b);
		return (d, o) -> {
			float wx = n.fbm(d[0] * 2f + 9, d[1] * 2f, d[2] * 2f, 4), wy = n.fbm(d[0] * 2f, d[1] * 2f - 4, d[2] * 2f + 3, 4);
			float lat = SkyBox.dot(d, nn) + wx * 0.09f, lon = (float) Math.atan2(SkyBox.dot(d, b), SkyBox.dot(d, c));
			float wide = exp(-sq(lat / 0.38f)), band = exp(-sq(lat / 0.16f)), core = exp(-sq(lat / 0.15f) - sq(lon / 0.34f));
			float cloud = SkyBox.clamp(0.5f + 1.5f * n.fbm(d[0] * 3.4f + wx, d[1] * 3.4f + wy, d[2] * 3.4f, 6), 0, 2);
			float fine = SkyBox.clamp(0.5f + 1.3f * n.fbm(d[0] * 9f + wy * 2, d[1] * 9f, d[2] * 9f + wx * 2, 5), 0, 2);
			float dust = SkyBox.smooth(0.0f, 0.3f, n.fbm(d[0] * 5f + 13 + wx, d[1] * 5f + wy, d[2] * 5f, 6)) * exp(-sq((lat + 0.015f) / 0.085f));
			float keep = 1 - 0.9f * dust;
			float far = SkyBox.smooth(0.2f, 1.6f, Math.abs(lon));
			add(o, 0x5A2BD8, wide * cloud * 0.24f);
			add(o, lon > 0 ? 0x2F6BFF : 0xC43BC0, wide * cloud * fine * 0.3f * far);
			add(o, CustomColors.mix(0xB48CFF, 0xFF9A8A, core), band * cloud * fine * 0.42f * keep);
			add(o, 0xFF7FC4, band * cloud * 0.24f * keep * (1 - far));
			add(o, 0xFFC48A, core * (0.35f + 0.65f * fine) * 1.05f * keep);
			add(o, 0xFF3F6E, dust * band * 0.09f);
			o[3] = 1 - 0.75f * dust;
		};
	}

	// ---------- Polarlicht ----------

	private static Painter aurora(SkyBox.Noise n) {
		int steps = 30;
		return (d, o) -> {
			float sky = SkyBox.clamp(0.5f + n.fbm(d[0] * 1.7f, d[1] * 1.7f, d[2] * 1.7f, 4), 0, 1);
			add(o, 0x0F4F63, sky * 0.12f);
			if (d[1] < 0.03f) {
				return;
			}
			float iy = 1 / (d[1] + 0.09f), sum = 0;
			for (int i = 0; i < steps; i++) {
				float a = i / (float) (steps - 1), h = 1f + a * 0.75f; // Hoehe im Vorhang
				float x = d[0] * iy * h, z = d[2] * iy * h;
				float w = n.noise(x * 0.35f + 3, 1.5f, z * 0.35f) * 1.7f, w2 = n.noise(x * 0.9f, 7.5f, z * 0.9f + 5) * 0.45f;
				float q = n.noise(x * 0.28f + w * 0.5f, 3.3f, z * 0.42f + w * 0.7f + w2);
				float curtain = exp(-sq(q / 0.045f)) + 0.3f * exp(-sq(q / 0.14f));
				float ray = 0.45f + 0.9f * SkyBox.clamp(0.5f + n.noise(x * 4.5f + w * 5, 9.1f, z * 4.5f - w * 4), 0, 1);
				float patch = SkyBox.smooth(-0.25f, 0.3f, n.noise(x * 0.22f - 8, 5.2f, z * 0.22f + 2));
				float e = SkyBox.smooth(0.05f, 0.2f, d[1]) * curtain * ray * patch * exp(-a * 1.9f) * SkyBox.smooth(0f, 0.07f, a);
				int col = a < 0.3f ? CustomColors.mix(0x22FF7A, 0x20D8B0, a / 0.3f) : CustomColors.mix(0x20D8B0, 0xB03DFF, Math.min(1, (a - 0.3f) / 0.35f));
				add(o, col, e * 0.125f);
				sum += e;
			}
			o[3] = 1 - Math.min(0.7f, sum * 0.12f);
		};
	}

	// ---------- Planeten ----------

	private static Painter planets(SkyBox.Noise n) {
		float[] big = SkyBox.norm(-0.62f, 0.5f, -0.66f), moon = SkyBox.norm(0.12f, 0.72f, -0.62f), red = SkyBox.norm(0.66f, 0.42f, 0.55f);
		float[] sun = SkyBox.norm(0.85f, 0.35f, 0.25f);
		float[] axis = SkyBox.norm(0.32f, 0.86f, -0.3f); // Achse des grossen Planeten (Ringe stehen senkrecht darauf)
		return (d, o) -> {
			float f = n.fbm(d[0] * 2.1f + 4, d[1] * 2.1f, d[2] * 2.1f, 5), f2 = n.fbm(d[0] * 5f, d[1] * 5f + 8, d[2] * 5f, 5);
			add(o, 0x2A4BC8, SkyBox.clamp(f + 0.15f, 0, 1) * 0.28f);
			add(o, 0x8A3FD0, SkyBox.clamp(f2 * 0.8f - f * 0.6f, 0, 1) * 0.3f);
			// Ringe (Teil hinter dem Planeten zuerst)
			float R = 0.27f;
			float da = SkyBox.dot(d, axis), t = Math.abs(da) < 1e-4f ? -1 : SkyBox.dot(big, axis) / da;
			float ring = 0, rd = 0;
			float[] q = null;
			if (t > 0) {
				q = new float[]{d[0] * t - big[0], d[1] * t - big[1], d[2] * t - big[2]};
				rd = (float) Math.sqrt(SkyBox.dot(q, q)) / R;
				if (rd > 1.3f && rd < 2.35f) {
					float g = 0.55f + 0.45f * n.noise(rd * 21f, 0.5f, 0.5f) + 0.3f * n.noise(rd * 58f, 3.5f, 0.5f);
					ring = SkyBox.clamp(g, 0.08f, 1) * SkyBox.smooth(1.3f, 1.42f, rd) * (1 - SkyBox.smooth(2.2f, 2.35f, rd));
					ring *= 1 - 0.88f * exp(-sq((rd - 1.92f) / 0.035f)); // Luecke
					float along = SkyBox.dot(q, sun); // Schatten des Planeten auf dem Ring
					float side = (float) Math.sqrt(Math.max(0, SkyBox.dot(q, q) - along * along));
					if (along < 0) {
						ring *= SkyBox.smooth(R * 0.93f, R * 1.05f, side) * 0.94f + 0.06f;
					}
				}
			}
			float dc = SkyBox.dot(d, big), disc = dc * dc - 1 + R * R;
			boolean hit = dc > 0 && disc > 0;
			float near = hit ? dc - (float) Math.sqrt(disc) : 9;
			if (ring > 0 && !(hit && near < t)) {
				add(o, CustomColors.mix(0xE8CFA6, 0xA9B8E8, SkyBox.clamp((rd - 1.3f), 0, 1)), ring * 0.75f);
				o[3] *= 1 - 0.8f * ring;
			}
			if (hit) {
				float[] nr = {(d[0] * near - big[0]) / R, (d[1] * near - big[1]) / R, (d[2] * near - big[2]) / R};
				float lit = SkyBox.dot(nr, sun), la = SkyBox.dot(nr, axis);
				float turb = n.fbm(nr[0] * 3f, la * 7f, nr[2] * 3f, 5);
				float bands = 0.5f + 0.5f * (float) Math.sin(la * 17 + turb * 3.6f);
				int col = CustomColors.mix(CustomColors.mix(0xC8895A, 0xF3DDB8, bands), 0x8FA6D8, SkyBox.smooth(0.55f, 0.95f, Math.abs(la)) * 0.7f);
				float l = SkyBox.smooth(-0.12f, 0.75f, lit);
				float ringShade = ring > 0 && near < t ? 1 - 0.6f * ring : 1;
				float edge = SkyBox.smooth(0, 0.02f, disc);
				if (ring > 0 && t < near) {
					edge *= 1 - 0.75f * ring; // Ring vor dem Planeten
				}
				o[0] *= 1 - edge;
				o[1] *= 1 - edge;
				o[2] *= 1 - edge;
				add(o, col, l * 0.95f * edge * ringShade);
				if (ring > 0 && t < near) {
					add(o, 0xE8CFA6, ring * 0.7f * edge);
				}
				float rim = (float) Math.pow(1 - Math.max(0, -SkyBox.dot(nr, d)), 3);
				add(o, 0x6FA8FF, rim * SkyBox.smooth(-0.35f, 0.5f, lit) * 0.55f * edge);
				o[3] *= 1 - SkyBox.smooth(0, 0.004f, disc);
			} else if (dc > 0) { // duenne Lufthuelle
				float off = (float) Math.sqrt(Math.max(0, 1 - dc * dc)) - R;
				add(o, 0x5F97FF, exp(-off / 0.022f) * 0.2f * SkyBox.smooth(-0.2f, 0.5f, SkyBox.dot(d, sun)));
			}
			small(n, d, o, moon, 0.07f, SkyBox.norm(0.9f, -0.3f, 0.75f), 0xD9DDE8, 0x7C8396, 7f);
			small(n, d, o, red, 0.13f, SkyBox.norm(-0.95f, 0.15f, 0.1f), 0xF08A5C, 0x7E2F2A, 3.4f);
		};
	}

	private static void small(SkyBox.Noise n, float[] d, float[] o, float[] at, float r, float[] sun, int light, int dark, float freq) {
		float dc = SkyBox.dot(d, at), disc = dc * dc - 1 + r * r;
		if (dc <= 0 || disc <= 0) {
			return;
		}
		float near = dc - (float) Math.sqrt(disc);
		float[] nr = {(d[0] * near - at[0]) / r, (d[1] * near - at[1]) / r, (d[2] * near - at[2]) / r};
		float tex = SkyBox.clamp(0.5f + 1.3f * n.fbm(nr[0] * freq * 0.5f + 5, nr[1] * freq * 0.5f, nr[2] * freq * 0.5f, 6), 0, 1);
		float edge = SkyBox.smooth(0, 0.0012f, disc);
		for (int i = 0; i < 3; i++) {
			o[i] *= 1 - edge;
		}
		add(o, CustomColors.mix(dark, light, tex), SkyBox.smooth(-0.1f, 0.7f, SkyBox.dot(nr, sun)) * 0.9f * edge);
		o[3] *= 1 - edge;
	}

	// ---------- Schwarzes Loch ----------

	private static Painter blackHole(SkyBox.Noise n) {
		float[] at = SkyBox.norm(-0.5f, 0.6f, -0.65f);
		float[] right = SkyBox.norm(SkyBox.cross(at, new float[]{0, 1, 0})), up = SkyBox.cross(right, at);
		float dist = 15, tilt = 0.17f, roll = 0.32f;
		// Achse der Scheibe: fast senkrecht zur Blickrichtung, etwas gerollt
		float[] ax = new float[3];
		for (int i = 0; i < 3; i++) {
			ax[i] = (up[i] * (float) Math.cos(roll) + right[i] * (float) Math.sin(roll)) * (float) Math.cos(tilt) - at[i] * (float) Math.sin(tilt);
		}
		float[] ex = SkyBox.norm(SkyBox.cross(ax, at)), ey = SkyBox.cross(ax, ex);
		return (d, o) -> {
			float f = n.fbm(d[0] * 1.9f + 4, d[1] * 1.9f, d[2] * 1.9f, 5), f2 = n.fbm(d[0] * 4.4f, d[1] * 4.4f + 8, d[2] * 4.4f, 5);
			float back = 1;
			float cos = SkyBox.dot(d, at);
			if (cos > 0.7f) {
				float px = -at[0] * dist, py = -at[1] * dist, pz = -at[2] * dist, vx = d[0], vy = d[1], vz = d[2];
				float hx = py * vz - pz * vy, hy = pz * vx - px * vz, hz = px * vy - py * vx, h2 = hx * hx + hy * hy + hz * hz;
				float seen = 1, r = dist, side = px * ax[0] + py * ax[1] + pz * ax[2];
				for (int i = 0; i < 420 && seen > 0.02f; i++) {
					float step = Math.max(0.03f, Math.min(0.9f, (r - 0.9f) * 0.1f));
					float acc = -1.5f * h2 / (r * r * r * r * r);
					vx += px * acc * step;
					vy += py * acc * step;
					vz += pz * acc * step;
					float qx = px + vx * step, qy = py + vy * step, qz = pz + vz * step;
					float s2 = qx * ax[0] + qy * ax[1] + qz * ax[2];
					if (s2 * side < 0) { // durch die Scheibe
						float k = side / (side - s2), x = px + (qx - px) * k, y = py + (qy - py) * k, z = pz + (qz - pz) * k;
						float rr = (float) Math.sqrt(x * x + y * y + z * z);
						if (rr > 2.5f && rr < 9f) {
							float a = x * ex[0] + y * ex[1] + z * ex[2], b = x * ey[0] + y * ey[1] + z * ey[2];
							float ang = (float) Math.atan2(b, a) + 5f / (float) Math.sqrt(rr); // Spirale
							float swirl = n.fbm(rr * 2.6f, (float) Math.cos(ang) * 1.6f, (float) Math.sin(ang) * 1.6f, 5);
							float dens = SkyBox.smooth(2.5f, 3.1f, rr) * (1 - SkyBox.smooth(5f, 9f, rr)) * SkyBox.clamp(0.62f + 1.3f * swirl, 0.05f, 1.3f);
							float beam = 1 + 0.6f * a / rr; // eine Seite heller (kommt auf uns zu)
							float hot = SkyBox.clamp(1.25f - (rr - 2.5f) / 4.6f, 0, 1);
							int col = hot > 0.55f ? CustomColors.mix(0xFFA24A, 0xFFF1D8, (hot - 0.55f) / 0.45f) : CustomColors.mix(0xB8321C, 0xFFA24A, hot / 0.55f);
							add(o, col, seen * dens * beam * beam * (0.35f + 1.15f * hot));
							seen *= 1 - Math.min(0.92f, dens * 0.85f);
						}
					}
					px = qx;
					py = qy;
					pz = qz;
					side = s2;
					r = (float) Math.sqrt(px * px + py * py + pz * pz);
					if (r < 1.02f) {
						seen = 0;
					} else if (r > dist + 2 && i > 20) {
						break;
					}
				}
				back = seen;
				add(o, 0xFF8A3C, 0.05f * SkyBox.smooth(0.7f, 1f, cos) * seen);
			}
			add(o, 0x7A2F3E, SkyBox.clamp(f + 0.12f, 0, 1) * 0.26f * back);
			add(o, 0x2E4C9A, SkyBox.clamp(f2 * 0.8f - f * 0.5f, 0, 1) * 0.34f * back);
			o[3] = back;
		};
	}

	// ---------- Neon-Nebel ----------

	private static Painter nebula(SkyBox.Noise n) {
		return (d, o) -> {
			float wx = n.fbm(d[0] * 1.5f + 9, d[1] * 1.5f, d[2] * 1.5f, 5) * 1.5f, wy = n.fbm(d[0] * 1.5f, d[1] * 1.5f - 4, d[2] * 1.5f + 3, 5) * 1.5f;
			float a = n.fbm(d[0] * 1.8f + wx, d[1] * 1.8f + wy, d[2] * 1.8f, 7), b = n.fbm(d[0] * 1.6f - wy + 20, d[1] * 1.6f, d[2] * 1.6f + wx, 6);
			float ridge = 1 - Math.min(1, Math.abs(n.fbm(d[0] * 2.6f + wx * 1.3f, d[1] * 2.6f, d[2] * 2.6f + wy * 1.3f, 6)) * 5f);
			float va = SkyBox.smooth(-0.08f, 0.42f, a), vb = SkyBox.smooth(-0.05f, 0.4f, b);
			add(o, 0x6A1FE0, SkyBox.clamp(0.5f + a, 0, 1) * 0.16f);
			add(o, 0xFF2FA0, va * 0.5f);
			add(o, 0x18D6E8, vb * 0.46f);
			add(o, 0xFFD0F0, va * vb * 0.5f);
			add(o, 0x9A6BFF, ridge * ridge * ridge * (0.12f + 0.45f * va + 0.3f * vb));
			o[3] = 1 - 0.55f * Math.max(va, vb);
		};
	}

	// ---------- Wolkenhimmel ----------

	private static Painter clouds(SkyBox.Noise n, boolean sunset) {
		float[] sun = sunset ? SkyBox.norm(-1f, 0.1f, 0.12f) : SkyBox.norm(0.3f, 0.8f, -0.4f);
		return (d, o) -> {
			float s = SkyBox.clamp(SkyBox.dot(d, sun), 0, 1);
			if (sunset) {
				add(o, 0xFF7A3C, (float) Math.pow(s, 5) * 0.5f);
				add(o, 0xFFE0A0, (float) Math.pow(s, 90) * 0.9f);
				add(o, 0xE0487A, exp(-sq((d[1] - 0.12f) / 0.22f)) * 0.2f);
			} else {
				add(o, 0xFFFFFF, (float) Math.pow(s, 16) * 0.16f);
			}
			if (d[1] < 0.02f) {
				return;
			}
			float iy = 1 / (d[1] + 0.13f), x = d[0] * iy, z = d[2] * iy;
			float dens = cloud(n, x, z, sunset);
			if (dens <= 0.01f) {
				o[3] = 1;
				return;
			}
			// Licht: etwas Richtung Sonne weiterschauen - wird es dort dichter, liegt die Stelle im Schatten
			float lx = sun[0] * 0.16f, lz = sun[2] * 0.16f;
			float ahead = cloud(n, x + lx, z + lz, sunset) * 0.6f + cloud(n, x + lx * 2.4f, z + lz * 2.4f, sunset) * 0.4f;
			float lit = SkyBox.clamp(0.62f + (dens - ahead) * (sunset ? 1.5f : 2.2f), 0.08f, 1.25f);
			if (sunset) {
				int col = CustomColors.mix(0x7A3F8C, CustomColors.mix(0xFF6F6A, 0xFFC27A, s), SkyBox.clamp(lit, 0, 1));
				add(o, col, dens * (0.22f + 0.75f * lit));
			} else {
				// auf die Grundfarbe genau so viel addieren, dass die Wolkenfarbe herauskommt
				int col = CustomColors.mix(0xA9B4EE, CustomColors.mix(0xFFC4DF, 0xFFFFFF, SkyBox.clamp(lit * 1.6f - 0.75f, 0, 1)), SkyBox.clamp(lit * 1.5f - 0.2f, 0, 1));
				int base = CustomColors.mix(ALL[7].horizon(), ALL[7].zenith(), SkyBox.smooth(0, 0.4f, d[1]));
				for (int i = 0; i < 3; i++) {
					float want = ((col >> (16 - 8 * i)) & 255) / 255f - ((base >> (16 - 8 * i)) & 255) / 255f;
					o[i] += -(float) Math.log(1 - SkyBox.clamp(want * dens, 0, 0.98f)) / 1.6f;
				}
			}
			o[3] = 1 - Math.min(1, dens * 1.2f);
		};
	}

	private static float cloud(SkyBox.Noise n, float x, float z, boolean thin) {
		float k = thin ? 0.55f : 0.62f;
		float wx = n.fbm(x * k * 0.9f + 11, 2.5f, z * k * 0.9f, 3) * 0.7f, wz = n.fbm(x * k * 0.9f, 6.5f, z * k * 0.9f - 7, 3) * 0.7f;
		float big = n.fbm(x * k * 0.55f + 3, 0.5f, z * k * 0.55f, 3);
		float f = n.fbm((x + wx) * k * (thin ? 1.1f : 1.9f), 1.5f, (z + wz) * k * (thin ? 2.1f : 1.9f), 6);
		return thin ? SkyBox.smooth(-0.08f, 0.45f, f + big * 0.7f) : SkyBox.smooth(0.02f, 0.42f, f + big * 0.75f);
	}

	/** Farben mischen (eigene Kopie, damit diese Klasse ohne Minecraft laeuft). */
	private static final class CustomColors {
		static int mix(int a, int b, float t) {
			t = Math.max(0, Math.min(1, t));
			int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
			int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
			int c = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
			return (r << 16) | (g << 8) | c;
		}
	}
}
