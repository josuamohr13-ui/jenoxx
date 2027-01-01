package dev.jenoxx.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Alle Fluegel im Pixel-Stil als Modelle mit Knochen: Oberarm, Unterarm und Hand, daran jede Feder, Klinge oder Hautbahn einzeln.
 * Gebaut wird der rechte Fluegel (u nach aussen), der linke ist gespiegelt. Reines Java ohne Minecraft-Klassen.
 */
final class RigWings {
	/** Haltung: fold 0 offen..1 zu, fan 0..1 gefaechert, lag -1..1 Spitzen haengen nach, lift in Grad, t in Ticks. */
	record Pose(float fold, float fan, float lag, float amp, float t) {}

	private interface Move {
		void to(Pose p);
	}

	static final class Wing {
		final Rig rig = new Rig();
		final List<Move> moves = new ArrayList<>();
		/** Wie weit der ganze Fluegel nach hinten klappt (Anteil) und wie weit unter der Schulter er sitzt. */
		float back = 1, drop = 0;

		void pose(Pose p) {
			for (Move m : moves) {
				m.to(p);
			}
		}
	}

	private RigWings() {}

	private static final Map<String, Wing> DONE = new HashMap<>();

	static Wing get(String id) {
		return DONE.computeIfAbsent(id, RigWings::build);
	}

	// ---------- Farben: von dunkel nach hell, von Hand abgestimmt (Schatten kuehler, Licht waermer) ----------

	private static final int[] WHITE = {0xFF6E7488, 0xFF8F95A8, 0xFFADB2C1, 0xFFC8CCD6, 0xFFDEE0E6, 0xFFEFEFF0, 0xFFFBFAF6};
	private static final int[] IVORY = {0xFF75706F, 0xFF9C9690, 0xFFBDB6AA, 0xFFD8D1C2, 0xFFEAE4D6, 0xFFF6F2E8, 0xFFFFFDF6};
	private static final int[] GOLD = {0xFF6B3A10, 0xFF96591A, 0xFFC07F24, 0xFFE0A534, 0xFFF3C552, 0xFFFFE07E, 0xFFFFF2B8};
	private static final int[] BLACK = {0xFF0B0A10, 0xFF131219, 0xFF1C1A24, 0xFF272431, 0xFF35313F, 0xFF47424F, 0xFF5E5864};
	private static final int[] RED = {0xFF2A0710, 0xFF4A0C16, 0xFF74121C, 0xFFA11D22, 0xFFC93428, 0xFFE8563A, 0xFFFF8A5A};
	private static final int[] RAVEN = {0xFF080B14, 0xFF0E1422, 0xFF162034, 0xFF1F2F4B, 0xFF2C4465, 0xFF3D5F82, 0xFF5B86A6};
	private static final int[] DARK = {0xFF0C0714, 0xFF170D26, 0xFF24143A, 0xFF351E54, 0xFF4C2C74, 0xFF6A4199, 0xFF9468C4};
	private static final int[] NIGHT = {0xFF0A0B22, 0xFF11133A, 0xFF1B1F57, 0xFF2A2F7A, 0xFF4247A3, 0xFF6B6CCB, 0xFFA9A4EE};
	private static final int[] FIRE = {0xFF1B0A12, 0xFF3A0F19, 0xFF6B161B, 0xFFA82A1A, 0xFFDC5418, 0xFFF78B26, 0xFFFFC24E, 0xFFFFEFA4};
	private static final int[] EMBER = {0xFF120A10, 0xFF21101A, 0xFF3A1420, 0xFF5E1A22, 0xFF8E2A22, 0xFFC94A1E, 0xFFF08428, 0xFFFFC65A};
	private static final int[] ICE = {0xFF101B3C, 0xFF183060, 0xFF234C8C, 0xFF3374B8, 0xFF4FA3DA, 0xFF84CFF0, 0xFFBCECFB, 0xFFF2FDFF};
	private static final int[] TEAL = {0xFF071319, 0xFF0B2029, 0xFF0F323C, 0xFF134A52, 0xFF17696C, 0xFF1F9490, 0xFF3CCBBE, 0xFF9CF7E6};
	private static final int[] DRAGON = {0xFF120B1C, 0xFF1F122F, 0xFF301B49, 0xFF452768, 0xFF5D3889, 0xFF7A50AB, 0xFF9C74C9};
	private static final int[] BLOOD = {0xFF160609, 0xFF2A0A10, 0xFF45101A, 0xFF651824, 0xFF8A2430, 0xFFAE383F, 0xFFD15B58};
	private static final int[] LEAF = {0xFF16240F, 0xFF223A15, 0xFF32541C, 0xFF477124, 0xFF62902F, 0xFF85B042, 0xFFB0D065};
	private static final int[] PINE = {0xFF0D2019, 0xFF143026, 0xFF1C4433, 0xFF275B40, 0xFF35754E, 0xFF4C9261, 0xFF74B37D};
	private static final int[] BARK = {0xFF21140F, 0xFF352118, 0xFF4B3022, 0xFF63412E, 0xFF7D553C, 0xFF976C4E, 0xFFB38965};
	private static final int[] PINK = {0xFF7A2C4C, 0xFFA84469, 0xFFCF6488, 0xFFE889A6, 0xFFF6AEC2, 0xFFFFCFDC, 0xFFFFEAF0};
	private static final int[] STEEL = {0xFF14161B, 0xFF22252C, 0xFF343841, 0xFF4B505B, 0xFF686E7A, 0xFF8D94A0, 0xFFBCC2CC};
	private static final int[] AMETHYST = {0xFF2B1B52, 0xFF43297A, 0xFF613FA4, 0xFF855FC9, 0xFFAB8AE4, 0xFFD0B9F6, 0xFFF1E8FF};
	private static final int[] GLASS = {0xFF5B7F96, 0xFF7BA3B8, 0xFF9CC2D2, 0xFFBBD9E4, 0xFFD5E9F0, 0xFFEAF5F8, 0xFFFFFFFF};
	private static final int[] OBSIDIAN = {0xFF07060C, 0xFF0F0C18, 0xFF191427, 0xFF261D3A, 0xFF372A53, 0xFF4F3E73, 0xFF7A66A4};

	private static int tone(int[] c, float l) {
		return c[Math.max(0, Math.min(c.length - 1, Math.round(l * (c.length - 1))))];
	}

	private static int glow(int c) {
		return c & 0xFFFFFF | Rig.GLOW << 24;
	}

	private static float rnd(int x, int y, int s) {
		int h = x * 374761393 + y * 668265263 + s * 1274126177;
		h = (h ^ h >>> 15) * 0x2C1B3C6D;
		h = (h ^ h >>> 12) * 0x297A2D39;
		return ((h ^ h >>> 15) & 0xFFFF) / 65535f;
	}

	private static float mix(float a, float b, float f) {
		return a + (b - a) * f;
	}

	private static float wave(float x) {
		return (float) Math.sin(x);
	}

	// ---------- einzelne Teile ----------

	/** Malt eine Feder: k 0 (am Koerper) .. 1 (Fluegelspitze), f 0 (Kiel) .. 1 (Federspitze), e = Reihe quer, w = Breite. */
	private interface Look {
		int at(float k, float f, int e, int w, float noise, int i);
	}

	/** Umriss der Feder; Form 0 rund, 1 spitz, 2 zerfetzt, 3 Klinge, 4 Kristall. */
	private static Rig.Img feather(int w, int len, int shape, float k, int i, Look look) {
		Rig.Img m = new Rig.Img(w, len);
		for (int y = 0; y < len; y++) {
			float f = len == 1 ? 1 : y / (float) (len - 1);
			int l = 0, r = w; // l = Hinterkante, r = Vorderkante
			int end = len - 1 - y;
			switch (shape) {
				case 1 -> {
					l = end < w - 1 ? w - 1 - end : 0;
				}
				case 2 -> {
					l = end < w - 1 ? w - 1 - end : f > 0.25f && rnd(y / 2, i, 5) > 0.66f ? 1 : 0;
					r = end == 0 ? w : w - (f > 0.35f && rnd(y / 2, i, 9) > 0.78f ? 1 : 0);
				}
				case 3 -> {
					l = end < 2 * (w - 1) ? w - 1 - end / 2 : 0;
					r = y == 0 && w > 2 ? w - 1 : w;
				}
				case 4 -> {
					l = Math.max(0, end < w ? w / 2 - end : y < 1 ? w / 2 : 0);
					r = end < w ? Math.max(l + 1, (w + 1) / 2 + end) : y < 1 ? (w + 1) / 2 + 1 : w;
				}
				default -> {
					l = end == 0 ? 1 : 0;
					r = end == 0 && w > 3 ? w - 1 : w;
				}
			}
			for (int x = Math.max(0, l); x < Math.min(w, r); x++) {
				m.set(x, y, look.at(k, f, x, w, rnd(x, y, i) - 0.5f, i));
			}
		}
		return m;
	}

	/** Weiche Feder: am Ansatz dunkel (liegt unter den Deckfedern), Vorderkante hell, hinten eine Schattenlinie. */
	private static Look soft(int[] in, int[] tip, float from) {
		return (k, f, e, w, n, i) -> {
			int[] c = f > from + n * 0.16f ? tip : in;
			float l = 0.36f + 0.46f * Math.min(1, f * 1.25f) + n * 0.14f;
			if (e == 0) {
				l -= 0.3f;
			} else if (e == w - 1) {
				l += 0.13f;
			}
			return tone(c, l + 0.05f * (i % 2));
		};
	}

	private static Look burn(int[] c, float heat, float lit) {
		return (k, f, e, w, n, i) -> {
			float mid = 1 - Math.abs((e + 0.5f) / w * 2 - 1), l = heat * (0.18f + 0.85f * (float) Math.sin(Math.PI * Math.min(1, 0.16f + f * 0.84f))) * (0.62f + 0.55f * mid) + n * 0.2f - (f > 0.82f ? (f - 0.82f) * 2.4f : 0);
			int q = tone(c, l);
			return l > lit ? glow(q) : q;
		};
	}

	private static final class Arm {
		Rig.Bone upper, fore, hand;
		float l1, l2, l3;

		/** Knochen an der Stelle s (0..1 ueber Unterarm und Hand). */
		Rig.Bone at(float s) {
			return s < split() ? fore : hand;
		}

		float split() {
			return l2 / (l2 + l3);
		}

		float along(float s) {
			return s < split() ? s / split() * l2 : (s - split()) / (1 - split()) * l3;
		}
	}

	/** Arm aus drei Knochen; Winkel offen und zu, im Raum des Elternteils (0 = nach aussen, + = nach unten). */
	private static Arm arm(Wing w, float l1, float l2, float l3, float[] open, float[] shut, float flex) {
		Arm a = new Arm();
		a.l1 = l1;
		a.l2 = l2;
		a.l3 = l3;
		a.upper = w.rig.bone(null, 0, w.drop, 0);
		a.fore = w.rig.bone(a.upper, l1, 0, 0);
		a.hand = w.rig.bone(a.fore, l2, 0, 0);
		w.moves.add(p -> {
			float f = p.fold;
			a.upper.rz = mix(open[0], shut[0], f) + 2 * p.lag;
			a.fore.rz = mix(open[1], shut[1], f);
			a.hand.rz = mix(open[2], shut[2], f) - 3 * p.lag;
			a.fore.ry = flex * 0.45f * p.lag * p.amp;
			a.hand.ry = flex * p.lag * p.amp;
		});
		return a;
	}

	/** Runder Armknochen aus Pixeln mit heller Oberkante. */
	private static void limb(Wing w, Rig.Bone b, float len, float h, float d, int[] c, float lo, float hi, int seed) {
		w.rig.box(b, -0.5f, -h / 2, -d / 2, len + 0.5f, h / 2, d / 2, (s, x, y, iw, ih) -> tone(c, s == Rig.U ? hi + 0.06f : s == Rig.D ? lo : mix(hi, lo, ih < 2 ? 0.4f : y / (ih - 1f)) + (rnd(x, y, seed + s) - 0.5f) * 0.16f));
	}

	/**
	 * Eine Reihe Federn am Arm. s0..s1 = von wo bis wo am Arm, Winkel offen a0..a1 und zu b0..b1 (Grad, Welt: 0 aussen, 90 unten),
	 * len0..len1 Laenge (bauchig mit belly), z = Lage, thick = Dicke.
	 */
	private static void row(Wing w, Arm a, int n, float s0, float s1, float a0, float a1, float b0, float b1, float len0, float len1, float belly, int wide, float z, float thick, int shape, Look look, float lagK) {
		for (int j = 0; j < n; j++) {
			float k = n == 1 ? 1 : j / (n - 1f), s = mix(s0, s1, k);
			Rig.Bone on = a.at(Math.min(0.999f, s));
			int len = Math.max(2, Math.round(mix(len0, len1, k) + belly * (float) Math.sin(Math.PI * k)));
			Rig.Bone b = w.rig.bone(on, a.along(Math.min(0.999f, s)), 0, z + j * 0.06f);
			w.rig.plate(b, feather(wide, len, shape, k, j, look), -wide / 2f, -0.6f, 0, thick);
			float open = mix(a0, a1, k), shut = mix(b0, b1, k);
			int q = j;
			w.moves.add(p -> {
				float turn = on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz; // Winkel gelten im Raum des Fluegels
				float want = mix(shut, open, Math.min(1, Math.max(0, p.fan)));
				b.rz = want - 90 - turn + (1.2f + 1.6f * k) * wave(p.t * 0.11f - k * 2.2f + q);
				b.rx = -lagK * (0.5f + 0.9f * k) * p.lag * p.amp + 1.6f * wave(p.t * 0.09f + q * 0.7f);
			});
		}
	}

	// ---------- Federfluegel ----------

	private static final float[] BIRD_OPEN = {-54, 34, 14}, BIRD_SHUT = {-66, 46, 74};

	/** Grosser Vogelfluegel: Handschwingen, Armschwingen, zwei Reihen Deckfedern und Flaum auf dem Arm. */
	private static void bird(Wing w, float size, int[] main, int[] cover, Look prime, Look second, Look cov, int shape, boolean fluff) {
		Arm a = arm(w, 5.2f * size, 5.6f * size, 4.4f * size, BIRD_OPEN, BIRD_SHUT, 13);
		float sp = a.split();
		limb(w, a.upper, a.l1, 2, 1.6f, cover, 0.45f, 0.8f, 3);
		limb(w, a.fore, a.l2, 2, 1.6f, cover, 0.5f, 0.88f, 4);
		limb(w, a.hand, a.l3, 1.4f, 1.3f, cover, 0.5f, 0.92f, 5);
		row(w, a, 6, 0.02f, sp * 0.96f, 102, 70, 94, 80, 10 * size, 13 * size, 0, 3, -0.3f, 0.35f, shape, second, 9);
		row(w, a, 7, sp, 1, 62, -24, 76, 58, 14 * size, 14 * size, 2.4f * size, 3, 0.15f, 0.35f, shape, prime, 15);
		row(w, a, 7, 0.02f, sp * 1.02f, 102, 62, 94, 78, 6 * size, 7.4f * size, 0, 3, 0, 1.15f, 0, cov, 4);
		row(w, a, 5, sp * 1.05f, 0.97f, 56, -12, 76, 60, 7.4f * size, 7 * size, 0.6f, 3, 0.05f, 1.15f, 0, cov, 7);
		if (fluff) {
			Look top = (k, f, e, wi, n, i) -> tone(cover, 0.82f - f * 0.2f + n * 0.2f);
			row(w, a, 7, 0, 0.98f, 104, 30, 96, 66, 3, 3, 0.4f, 3, 0, 1.9f, 0, top, 2);
		}
		// Schulterfedern schliessen den Fluegel zum Ruecken
		for (int j = 0; j < 4; j++) {
			Rig.Bone b = w.rig.bone(a.upper, a.l1 * (0.1f + 0.28f * j), 0, -0.1f + j * 0.05f);
			w.rig.plate(b, feather(3, Math.round((4.5f + j * 1.1f) * size), 0, 0, j + 20, cov), -1.5f, -0.5f, 0, 0.9f);
			int q = j;
			w.moves.add(p -> b.rz = mix(96 - q * 2, 104 - q * 4, 1 - p.fold) - 90 - a.upper.rz);
		}
	}

	/** Zweites, kleineres Paar darunter (Seraph) oder darueber: dasselbe Muster, eigener Takt. */
	private static void small(Wing w, float y, float z, float size, float turn, int[] cover, Look prime, Look cov, float late) {
		Rig.Bone root = w.rig.bone(null, 0, y, z);
		Arm a = new Arm();
		a.l1 = 1.5f * size;
		a.l2 = 4.6f * size;
		a.l3 = 3.4f * size;
		a.upper = w.rig.bone(root, 0, 0, 0);
		a.fore = w.rig.bone(a.upper, a.l1, 0, 0);
		a.hand = w.rig.bone(a.fore, a.l2, 0, 0);
		w.moves.add(p -> {
			float b = wave(p.t * 0.1f + late);
			root.rz = 0;
			root.ry = 5 * b + 14 * p.fold;
			a.upper.rz = turn - 8 + mix(0, 16, p.fold) + 3 * b;
			a.fore.rz = mix(4, 14, p.fold);
			a.hand.rz = mix(18, 46, p.fold);
			a.hand.ry = 9 * p.lag;
		});
		limb(w, a.fore, a.l2, 1.6f, 1.4f, cover, 0.5f, 0.86f, 7);
		float sp = a.split();
		row(w, a, 4, 0.02f, sp, turn + 88, turn + 58, turn + 84, turn + 66, 6 * size, 8 * size, 0, 3, -0.2f, 0.35f, 0, prime, 8);
		row(w, a, 5, sp, 1, turn + 52, turn + 2, turn + 64, turn + 44, 8.6f * size, 9 * size, 1, 3, 0.15f, 0.35f, 0, prime, 12);
		row(w, a, 6, 0.02f, 0.97f, turn + 88, turn + 14, turn + 84, turn + 56, 4 * size, 4.4f * size, 0.5f, 3, 0.05f, 1.1f, 0, cov, 5);
	}

	// ---------- Hautfluegel ----------

	/** Form der Haut zwischen zwei Fingern: Keil mit eingezogenem Rand; Finger liegt auf der x-Achse. */
	private static Rig.Img web(int len, float next, float spread, float dip, boolean torn, int seed, Look look) {
		int h = (int) Math.ceil(len * Math.sin(Math.toRadians(Math.min(88, spread)))) + 2;
		Rig.Img m = new Rig.Img(len + 1, Math.max(3, h));
		for (int y = 0; y < m.h; y++) {
			for (int x = 0; x < m.w; x++) {
				float px = x + 0.5f, py = y + 0.2f, r = (float) Math.sqrt(px * px + py * py), an = (float) Math.toDegrees(Math.atan2(py, px)) / spread;
				if (an > 1.02f) {
					continue;
				}
				float edge = mix(len, next, Math.min(1, an)) - dip * (float) Math.pow(Math.sin(Math.PI * Math.min(1, an)), 0.75) - (torn && rnd((int) (an * 7), 0, seed) > 0.6f ? 1.6f : 0);
				if (r > edge) {
					continue;
				}
				float f = r / edge;
				if (torn && f > 0.55f && rnd(x / 2, y / 2, seed + 3) > 0.94f) {
					continue; // Loch
				}
				int ring = edge - r < 1.1f ? 0 : 1;
				m.set(x, y, look.at(an, f, ring, 3, rnd(x, y, seed) - 0.5f, seed));
			}
		}
		return m;
	}

	/** Drachen- oder Fledermausfluegel: Arm, Kralle, Finger; an jedem Finger haengt die Haut bis zum naechsten. */
	private static void skin(Wing w, float size, int[] bone, Look web, float[] open, float[] shut, float[] len, float dip, boolean torn, int claw) {
		Arm a = arm(w, 5.5f * size, 7 * size, 0.01f, new float[]{-62, 30, 0}, new float[]{-82, 36, 0}, 9);
		limb(w, a.upper, a.l1, 2, 2, bone, 0.25f, 0.75f, 11);
		limb(w, a.fore, a.l2, 2, 2, bone, 0.3f, 0.85f, 12);
		// Gelenk mit Kralle
		w.rig.box(a.hand, -1.2f, -1.4f, -1.3f, 1.4f, 1.2f, 1.3f, (s, x, y, iw, ih) -> tone(bone, 0.85f - y * 0.16f));
		Rig.Bone th = w.rig.bone(a.hand, 0, -1, 0, 0, 0, 0);
		Rig.Img c = new Rig.Img(2, 4);
		for (int i = 0; i < 4; i++) {
			c.set(i == 0 ? 1 : 0, i, i < 2 ? 0xFFF2E8D0 : claw).set(1, i, i < 2 ? i == 0 ? 0xFFFFFFFF : 0xFFE0D2B2 : claw);
		}
		w.rig.plate(th, c, -1, -4, 0, 0.9f);
		w.moves.add(p -> th.rz = -a.upper.rz - a.fore.rz - a.hand.rz - 18);
		int n = len.length;
		Rig.Bone[] f = new Rig.Bone[n];
		for (int i = 0; i < n; i++) {
			int l = Math.round(len[i] * size);
			Rig.Bone b = f[i] = w.rig.bone(a.hand, 0, 0, 0.35f - i * 0.16f);
			Rig.Img ray = new Rig.Img(l + 1, 1);
			for (int x = 0; x <= l; x++) {
				ray.set(x, 0, tone(bone, 0.8f - 0.35f * x / l + (rnd(x, i, 2) - 0.5f) * 0.14f));
			}
			w.rig.plate(b, ray, 0, -0.5f, 0.1f, 0.9f);
			if (i + 1 < n) {
				w.rig.plate(b, web(l, len[i + 1] * size, Math.abs(open[i + 1] - open[i]) + 3, dip * size, torn, i * 17 + 3, web), 0, 0, 0, 0.12f);
			}
			int q = i;
			float kk = i / (n - 1f);
			w.moves.add(p -> {
				float turn = a.upper.rz + a.fore.rz + a.hand.rz, fan = Math.min(1, Math.max(0, p.fan * 1.05f));
				b.rz = mix(shut[q], open[q], fan) - turn;
				b.ry = (8 - 3 * kk) * p.lag * p.amp;
				b.rx = 2 * wave(p.t * 0.09f - q * 0.8f);
			});
		}
		// letzte Bahn: vom letzten Finger bis zur Schulter
		float sx = a.l1 * (float) Math.cos(Math.toRadians(-62)) + a.l2 * (float) Math.cos(Math.toRadians(-32)), sy = a.l1 * (float) Math.sin(Math.toRadians(-62)) + a.l2 * (float) Math.sin(Math.toRadians(-32));
		float home = (float) Math.toDegrees(Math.atan2(-sy, -sx)), far = (float) Math.sqrt(sx * sx + sy * sy);
		w.rig.plate(f[n - 1], web(Math.round(len[n - 1] * size), far, home - open[n - 1] + 2, dip * size * 0.6f, torn, 91, web), 0, 0, -0.1f, 0.12f);
	}

	private static Look hide(int[] c, int[] rim, float lit) {
		return (an, f, ring, w, n, i) -> {
			if (ring == 0) {
				int q = tone(rim, 0.72f + n * 0.2f);
				return lit < 1 ? glow(q) : q;
			}
			float vein = Math.abs(an - 0.34f) < 0.035f || Math.abs(an - 0.68f) < 0.03f ? -0.16f : 0;
			return tone(c, 0.2f + 0.52f * f * f + 0.16f * (float) Math.sin(Math.PI * an) + vein + n * 0.14f);
		};
	}

	// ---------- Klingen (Drachen-Sets, Kristall, Glas, Metall) ----------

	/** Hoch aufgerichtete Klingen in zwei Lagen, wie eine zerrissene Schwinge. */
	private static void blades(Wing w, float size, int[] bone, Look look, Look inner, int shape, float[][] set, int wide) {
		Arm a = arm(w, 6.2f * size, 6.2f * size, 2.2f * size, new float[]{-62, 20, 8}, new float[]{-78, 44, 40}, 10);
		limb(w, a.upper, a.l1, 2, 2, bone, 0.2f, 0.7f, 21);
		limb(w, a.fore, a.l2, 2, 1.8f, bone, 0.25f, 0.8f, 22);
		limb(w, a.hand, a.l3, 1.4f, 1.4f, bone, 0.35f, 0.9f, 23);
		for (int j = 0; j < set.length; j++) {
			float[] q = set[j]; // Stelle 0..1 ueber den ganzen Arm, Winkel offen, Laenge, Lage
			float all = a.l1 + a.l2 + a.l3, s = q[0] * all;
			Rig.Bone on = s < a.l1 ? a.upper : s < a.l1 + a.l2 ? a.fore : a.hand;
			float at = s < a.l1 ? s : s < a.l1 + a.l2 ? s - a.l1 : s - a.l1 - a.l2;
			boolean front = q[3] > 0;
			int wi = front ? Math.max(2, wide - 1) : wide;
			Rig.Bone b = w.rig.bone(on, at, 0, (front ? 0.5f : -0.3f) + j * 0.05f);
			w.rig.plate(b, feather(wi, Math.round(q[2] * size), shape, q[0], j, front ? inner : look), -wi / 2f, -0.6f, 0, front ? 0.9f : 0.4f);
			int i = j;
			w.moves.add(p -> {
				float turn = on == a.upper ? a.upper.rz : on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz;
				float shut = mix(86, 6 - 40 * q[0], q[0]), fan = Math.min(1, Math.max(0, p.fan * 1.05f));
				b.rz = mix(shut, q[1], fan) - 90 - turn + 1.6f * wave(p.t * 0.1f + i);
				b.rx = -(5 + 9 * q[0]) * p.lag * p.amp + 1.5f * wave(p.t * 0.08f + i * 0.9f);
			});
		}
	}

	private static final float[][] TORN = {{0.06f, 92, 12, 0}, {0.18f, 80, 14, 0}, {0.3f, 66, 15, 0}, {0.42f, 50, 15, 0}, {0.55f, 32, 15, 0}, {0.68f, 13, 14, 0}, {0.8f, -8, 14, 0}, {0.9f, -30, 13, 0}, {1f, -54, 12, 0},
			{0.12f, 84, 7, 1}, {0.28f, 66, 8, 1}, {0.45f, 46, 8, 1}, {0.62f, 22, 8, 1}, {0.8f, -6, 7, 1}, {0.95f, -36, 6, 1}};
	private static final float[][] SHARDS = {{0.08f, 88, 9, 0}, {0.26f, 68, 12, 0}, {0.44f, 48, 14, 0}, {0.62f, 26, 15, 0}, {0.8f, 3, 15, 0}, {0.96f, -22, 13, 0}, {0.18f, 76, 5, 1}, {0.4f, 50, 6, 1}, {0.62f, 24, 7, 1}, {0.84f, -4, 6, 1}};

	private static Look gem(int[] c, float lit) {
		return (k, f, e, w, n, i) -> {
			boolean left = e < (w + (i & 1)) / 2;
			float l = (left ? 0.34f : 0.62f) + 0.26f * f + ((int) (f * 5 + i) % 3 == 0 ? 0.12f : 0) + n * 0.08f;
			if (e == w - 1 && f > 0.12f) {
				l = 0.98f;
			}
			return l > lit ? glow(tone(c, l)) : tone(c, l);
		};
	}

	/** Maschinenfluegel: Gelenke aus Metall, Klingen mit leuchtender Energie. */
	private static void mecha(Wing w) {
		Arm a = arm(w, 6, 6, 3, new float[]{-50, 24, 18}, new float[]{-76, 50, 60}, 6);
		Rig.Paint plate = (s, x, y, iw, ih) -> tone(STEEL, s == Rig.U ? 0.95f : s == Rig.D ? 0.2f : (x + y) % 4 == 0 ? 0.4f : y == 0 ? 0.85f : 0.6f - y * 0.12f);
		w.rig.box(a.upper, 0, -1.5f, -1.2f, a.l1, 1.5f, 1.2f, plate);
		w.rig.box(a.fore, 0.4f, -1.5f, -1.2f, a.l2, 1, 1.2f, plate);
		w.rig.box(a.hand, 0, -1, -1, a.l3, 1, 1, plate);
		Rig.Paint joint = (s, x, y, iw, ih) -> (x == 1 && y == 1 && (s == Rig.S || s == Rig.N)) ? glow(0xFFFF8CF6) : tone(STEEL, x == 0 || y == 0 ? 0.78f : 0.3f);
		w.rig.box(a.fore, -1.5f, -1.5f, -1.6f, 1.5f, 1.5f, 1.6f, joint);
		w.rig.box(a.hand, -1.5f, -1.5f, -1.6f, 1.5f, 1.5f, 1.6f, joint);
		float[][] set = {{0.1f, 94, 8}, {0.27f, 76, 11}, {0.44f, 56, 13}, {0.6f, 36, 14}, {0.77f, 14, 14}, {0.96f, -10, 13}};
		for (int j = 0; j < set.length; j++) {
			float[] q = set[j];
			float s = q[0] * 15;
			Rig.Bone on = s < 6 ? a.upper : s < 12 ? a.fore : a.hand;
			Rig.Bone b = w.rig.bone(on, s % 6, 0, -0.2f + j * 0.12f);
			int len = Math.round(q[2]);
			Rig.Img im = new Rig.Img(3, len), rail = new Rig.Img(2, Math.max(4, len / 2));
			for (int y = 0; y < len; y++) {
				for (int x = 0; x < 3; x++) {
					if (y >= len - 2 && x < y - len + 3) {
						continue;
					}
					float f = y / (float) len;
					im.set(x, y, glow(x == 2 ? 0xFFFFD6FF : x == 1 ? tone(new int[]{0xFF7A16C8, 0xFFB52CF0, 0xFFE75CFF}, f) : tone(new int[]{0xFF4E0E90, 0xFF7A16C8, 0xFFB52CF0}, f)));
				}
			}
			for (int y = 0; y < rail.h; y++) {
				rail.set(0, y, tone(STEEL, 0.35f + 0.1f * (y % 3))).set(1, y, tone(STEEL, 0.8f - 0.1f * (y % 3)));
			}
			w.rig.plate(b, im, -1.5f, 1.5f, 0, 0.4f);
			w.rig.plate(b, rail, -0.4f, -0.5f, 0, 1.3f);
			w.moves.add(p -> {
				float turn = on == a.upper ? a.upper.rz : on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz;
				b.rz = mix(mix(88, 20, q[0]), q[1], Math.min(1, p.fan * 1.05f)) - 90 - turn;
				b.rx = -4 * p.lag;
			});
		}
	}

	// ---------- Schmetterlinge ----------

	private interface Cell {
		/** r 0 (Ansatz) .. 1 (Rand), an 0 (Vorderkante) .. 1 (Hinterkante), edge = Pixel bis zum Rand. */
		int at(float r, float an, float edge, float n, boolean low);
	}

	/** Umriss als Radius je Winkel (Grad, 0 = aussen, + = unten). */
	private static Rig.Img petal(float[][] out, int w, int up, int down, boolean low, int seed, Cell cell) {
		Rig.Img m = new Rig.Img(w, up + down);
		float a0 = out[0][0], a1 = out[out.length - 1][0];
		for (int y = 0; y < m.h; y++) {
			for (int x = 0; x < w; x++) {
				float px = x + 0.5f, py = y - up + 0.5f, r = (float) Math.sqrt(px * px + py * py), an = (float) Math.toDegrees(Math.atan2(py, px));
				if (an < a0 || an > a1) {
					if (r > 2.2f || an < a0 - 40 || an > a1 + 40) {
						continue;
					}
				}
				float q = Math.max(a0, Math.min(a1, an)), rad = 0;
				for (int i = 0; i + 1 < out.length; i++) {
					if (q >= out[i][0] && q <= out[i + 1][0]) {
						float f = (q - out[i][0]) / (out[i + 1][0] - out[i][0]);
						rad = mix(out[i][1], out[i + 1][1], f * f * (3 - 2 * f));
						break;
					}
				}
				if (r > rad) {
					continue;
				}
				int c = cell.at(r / rad, (q - a0) / (a1 - a0), rad - r, rnd(x, y, seed) - 0.5f, low);
				m.set(x, y, c);
			}
		}
		return m;
	}

	/** Oberer und unterer Fluegel, jeder aus drei Streifen, damit er sich beim Schlagen biegt. */
	private static void flutter(Wing w, float[][] top, float[][] bottom, int tw, int tUp, int tDown, int bw, int bUp, int bDown, float flex, Cell cell, float thick) {
		w.back = 1;
		Rig.Img a = petal(top, tw, tUp, tDown, false, 3, cell), b = petal(bottom, bw, bUp, bDown, true, 9, cell);
		sheet(w, a, tUp, 0.25f, 0, flex, thick);
		sheet(w, b, bUp, -0.2f, 2.2f, flex * 0.8f, thick);
	}

	private static void sheet(Wing w, Rig.Img im, int up, float z, float y0, float flex, float thick) {
		int n = 3, step = (im.w + n - 1) / n;
		Rig.Bone first = w.rig.bone(null, 0, y0 + w.drop, z), on = first;
		w.moves.add(p -> {
			first.rz = (y0 > 0 ? 1 : -1) * (2 * p.lag - 7 * p.fold);
			first.ry = y0 > 0 ? 5 * p.lag : 0;
		});
		for (int i = 0; i < n; i++) {
			Rig.Img part = new Rig.Img(Math.min(step, im.w - i * step), im.h);
			for (int y = 0; y < part.h; y++) {
				for (int x = 0; x < part.w; x++) {
					part.set(x, y, im.get(x + i * step, y));
				}
			}
			Rig.Bone b = i == 0 ? first : w.rig.bone(on, step, 0, 0);
			w.rig.plate(b, part, 0, -up, 0, thick);
			if (i > 0) {
				int q = i;
				w.moves.add(p -> b.ry = flex * p.lag * p.amp * (0.7f + 0.4f * q) + 1.5f * wave(p.t * 0.12f - q));
			}
			on = b;
		}
	}

	private static final float[][] MORPHO_TOP = {{-64, 14}, {-52, 20}, {-40, 23}, {-24, 21}, {-8, 18}, {8, 15}, {20, 10}}, MORPHO_LOW = {{-14, 12}, {8, 15}, {30, 16}, {52, 15.5f}, {72, 12.5f}, {92, 8}};
	private static final float[][] MONARCH_TOP = {{-60, 12}, {-48, 18}, {-36, 23.5f}, {-24, 21}, {-10, 16.5f}, {6, 14}, {20, 9}}, MONARCH_LOW = {{-14, 11}, {6, 14}, {30, 15.5f}, {54, 15}, {74, 11.5f}, {92, 7}};
	private static final float[][] SUN_TOP = {{-70, 14}, {-60, 21}, {-51, 25}, {-42, 20}, {-26, 19}, {-10, 17}, {6, 15}, {20, 9}}, SUN_LOW = {{-14, 11}, {8, 14}, {30, 14}, {46, 16.5f}, {56, 20}, {65, 15}, {80, 11}, {94, 7}};
	private static final float[][] FAIRY_TOP = {{-62, 12}, {-50, 20}, {-38, 24}, {-26, 20}, {-12, 13}, {2, 8}}, FAIRY_LOW = {{2, 10}, {18, 15}, {32, 17}, {46, 14}, {62, 9}, {78, 5}};

	private static boolean vein(float an, float r, float... at) {
		for (float v : at) {
			if (Math.abs(an - v) * (4 + 15 * r) < 0.5f) {
				return true;
			}
		}
		return false;
	}

	// ---------- Pflanzen ----------

	/** Aeste am Arm mit Blaettern, Nadeln oder Bluten. kind 0 Blaetter, 1 Tanne, 2 Kirschbluete. */
	private static void plant(Wing w, int kind) {
		int[] bark = kind == 2 ? new int[]{0xFF1F1216, 0xFF311C21, 0xFF48292E, 0xFF62393C, 0xFF7E4D4E, 0xFF9A6665, 0xFFB78684} : BARK;
		Arm a = arm(w, 6, 6.4f, 4.2f, new float[]{-46, 20, 20}, new float[]{-70, 42, 66}, 10);
		limb(w, a.upper, a.l1, 2, 1.8f, bark, 0.25f, 0.7f, 31);
		limb(w, a.fore, a.l2, 1.8f, 1.6f, bark, 0.3f, 0.78f, 32);
		limb(w, a.hand, a.l3, 1.2f, 1.2f, bark, 0.35f, 0.85f, 33);
		if (kind == 1) {
			Look fir = (k, f, e, wi, n, i) -> {
				int mid = wi / 2;
				if (e == mid) {
					return tone(PINE, 0.08f);
				}
				if (f > 0.2f && f < 0.9f && Math.abs(e - mid) == 1 && n > 0.36f) {
					return new int[]{glow(0xFFFF5A4A), glow(0xFFFFD35A), glow(0xFF6AD8FF)}[i % 3];
				}
				return e > mid && Math.abs(e - mid) == 2 && n > 0.2f ? 0xFFF4FAFF : tone(PINE, 0.3f + 0.34f * f + (e > mid ? 0.2f : 0) + n * 0.16f);
			};
			for (int lay = 0; lay < 2; lay++) {
				int n = lay == 0 ? 8 : 6;
				for (int j = 0; j < n; j++) {
					float k = j / (n - 1f), s = k;
					Rig.Bone on = a.at(Math.min(0.999f, s));
					int len = Math.round(lay == 0 ? 10 + 3 * k : 6);
					Rig.Img full = new Rig.Img(5, len);
					for (int y = 0; y < len; y++) {
						int half = y > len - 2 ? 0 : y > len - 4 ? 1 : y % 3 == 2 ? 1 : 2;
						for (int x = 2 - half; x <= 2 + half; x++) {
							full.set(x, y, fir.at(k, y / (float) len, x, 5, rnd(x, y, j + lay * 50) - 0.5f, j));
						}
					}
					Rig.Bone b = w.rig.bone(on, a.along(Math.min(0.999f, s)), 0, lay * 0.6f - 0.2f + j * 0.06f);
					w.rig.plate(b, full, -2.5f, -0.5f, 0, lay == 0 ? 0.5f : 1);
					int q = j;
					w.moves.add(p -> {
						float turn = on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz;
						b.rz = mix(mix(90, 62, k), mix(98, -4, k), Math.min(1, p.fan)) - 90 - turn + 2 * wave(p.t * 0.1f + q);
						b.rx = -(6 + 6 * k) * p.lag * p.amp;
					});
				}
			}
			return;
		}
		Look leaf = (k, f, e, wi, n, i) -> {
			int mid = wi / 2;
			int[] c = kind == 2 ? PINK : i % 7 == 3 ? new int[]{0xFF5A3A10, 0xFF7E5418, 0xFFA87622, 0xFFCB9A34, 0xFFE6BC52, 0xFFF6D97A, 0xFFFFEFAC} : LEAF;
			float l = e == mid ? 0.3f : 0.36f + 0.34f * f + (e > mid ? 0.16f : 0) + n * 0.16f;
			return tone(c, l);
		};
		int rows = kind == 2 ? 2 : 3;
		for (int lay = 0; lay < rows; lay++) {
			int n = 9 - lay;
			for (int j = 0; j < n; j++) {
				float k = j / (n - 1f);
				Rig.Bone on = a.at(Math.min(0.999f, k));
				int i = j + lay * 11, len = Math.round((lay == 0 ? 11 + 2.5f * k : lay == 1 ? 8 : 5) * (kind == 2 ? 0.9f : 1));
				Rig.Bone b = w.rig.bone(on, a.along(Math.min(0.999f, k)), 0, lay * 0.5f - 0.3f + j * 0.05f);
				if (kind == 0) {
					Rig.Img im = new Rig.Img(5, len);
					for (int y = 0; y < len; y++) {
						float f = y / (len - 1f);
						int half = f < 0.12f ? 0 : f < 0.3f ? 1 : f < 0.72f ? 2 : f < 0.94f ? 1 : 0;
						for (int x = 2 - half; x <= 2 + half; x++) {
							if (half == 2 && (x == 0 && y % 3 == 0 || x == 4 && y % 3 == 1)) {
								continue; // gezackter Rand
							}
							im.set(x, y, leaf.at(k, f, x, 5, rnd(x, y, i) - 0.5f, i));
						}
					}
					w.rig.plate(b, im, -2.5f, -0.5f, 0, lay == 0 ? 0.35f : 0.9f);
				} else {
					// Zweig mit Blueten
					Rig.Img tw = new Rig.Img(1, len);
					for (int y = 0; y < len; y++) {
						tw.set(0, y, tone(bark, 0.55f - 0.3f * y / len));
					}
					w.rig.plate(b, tw, -0.5f, 0, 0, 0.8f);
					for (int q = 0; q * 3 < len; q++) {
						int seed = i * 5 + q;
						Rig.Img bl = blossom(seed);
						w.rig.plate(b, bl, (rnd(seed, 1, 4) - 0.5f) * 2.6f - bl.w / 2f, len - 2.5f - q * 3, (q % 2 == 0 ? 0.55f : -0.55f) + seed % 3 * 0.1f, 0.45f);
					}
				}
				int q = i;
				w.moves.add(p -> {
					float turn = on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz;
					b.rz = mix(mix(90, 60, k), mix(100, -8, k), Math.min(1, p.fan)) - 90 - turn + 2.6f * wave(p.t * 0.1f + q);
					b.rx = -(6 + 8 * k) * p.lag * p.amp + 2 * wave(p.t * 0.09f + q);
				});
			}
		}
	}

	private static Rig.Img blossom(int i) {
		int dark = i % 3 == 0 ? 1 : 0, a = PINK[3 - dark], b = PINK[4 - dark], c = PINK[5 - dark], d = PINK[2 - dark];
		if (i % 4 == 3) { // Knospe
			return new Rig.Img(2, 2).set(0, 0, a).set(1, 0, b).set(0, 1, d).set(1, 1, a);
		}
		Map<Character, Integer> m = Map.of('a', a, 'b', b, 'c', c, 'd', d, 'y', 0xFFFFD86A);
		return i % 4 == 1 ? Rig.Img.of(m, ".bb.", "bcyb", "ayca", ".da.") : Rig.Img.of(m, ".bcb.", "bcbcb", "ccycc", "abcba", ".a.a.");
	}

	// ---------- die einzelnen Fluegel ----------

	private static Wing build(String id) {
		Wing w = new Wing();
		switch (id) {
			case "angel" -> bird(w, 0.94f, WHITE, WHITE, soft(WHITE, WHITE, 2), soft(WHITE, WHITE, 2), soft(WHITE, WHITE, 2), 0, true);
			case "seraph_wings" -> {
				w.drop = -2;
				bird(w, 0.96f, IVORY, IVORY, soft(IVORY, GOLD, 0.68f), soft(IVORY, GOLD, 0.78f), soft(IVORY, IVORY, 2), 0, true);
				small(w, 4.5f, -0.9f, 1, 20, IVORY, soft(IVORY, GOLD, 0.7f), soft(IVORY, IVORY, 2), 0);
				small(w, -3.5f, -1.3f, 0.86f, -62, IVORY, soft(IVORY, GOLD, 0.66f), soft(IVORY, IVORY, 2), 2);
			}
			case "fallen_wings" -> {
				w.drop = -1;
				bird(w, 1, BLACK, BLACK, soft(BLACK, RED, 0.62f), soft(BLACK, RED, 0.7f), soft(BLACK, BLACK, 2), 2, true);
				small(w, 5f, -0.9f, 0.95f, 26, BLACK, soft(BLACK, RED, 0.6f), soft(BLACK, BLACK, 2), 1);
			}
			case "raven_wings" -> bird(w, 1.02f, RAVEN, RAVEN, (k, f, e, wi, n, i) -> {
				int q = soft(BLACK, RAVEN, 0.3f).at(k, f, e, wi, n, i);
				return e == wi - 1 && f > 0.3f ? tone(RAVEN, 0.9f) : q;
			}, soft(BLACK, RAVEN, 0.45f), soft(RAVEN, RAVEN, 2), 1, true);
			case "dark_wings" -> bird(w, 1.02f, DARK, DARK, (k, f, e, wi, n, i) -> f > 0.8f && n > 0 ? glow(0xFFC88CFF) : soft(DARK, DARK, 2).at(k, 0.9f - f * 0.6f, e, wi, n, i), soft(BLACK, DARK, 0.4f), soft(DARK, DARK, 2), 2, true);
			case "celestial_wings" -> {
				Look stars = (k, f, e, wi, n, i) -> n > 0.445f ? glow(0xFFFFFFFF) : n < -0.46f ? glow(0xFF9AD0FF) : tone(NIGHT, 0.12f + 0.62f * f + 0.2f * k + (e == 0 ? -0.16f : e == wi - 1 ? 0.1f : 0) + n * 0.16f);
				bird(w, 1, NIGHT, NIGHT, stars, stars, soft(NIGHT, NIGHT, 2), 0, true);
			}
			case "aurora_wings" -> {
				int[] a = {0xFF0A2A3A, 0xFF0F4A55, 0xFF14756F, 0xFF23A98A, 0xFF58D9A0, 0xFF9CF2BE, 0xFFE0FFE8}, v = {0xFF2A1650, 0xFF4A257F, 0xFF7438AE, 0xFFA854D2, 0xFFD97FEA, 0xFFF4B0F4, 0xFFFFE2FC};
				Look north = (k, f, e, wi, n, i) -> {
					float mixed = f * 0.9f + 0.25f * wave(k * 5) + n * 0.3f;
					int q = tone(mixed > 0.62f ? v : a, 0.3f + 0.5f * f + (e == 0 ? -0.18f : e == wi - 1 ? 0.14f : 0) + n * 0.12f);
					return f > 0.55f ? glow(q) : q;
				};
				bird(w, 1, a, a, north, north, soft(a, a, 2), 1, true);
			}
			case "phoenix" -> {
				Look hot = (k, f, e, wi, n, i) -> {
					float l = 0.34f + 0.56f * f + (e == 0 ? -0.15f : e == wi - 1 ? 0.08f : 0) + n * 0.16f;
					return l > 0.68f ? glow(tone(FIRE, l)) : tone(FIRE, l);
				};
				bird(w, 1.02f, FIRE, FIRE, hot, hot, (k, f, e, wi, n, i) -> tone(FIRE, 0.3f + 0.26f * f + (e == 0 ? -0.12f : 0) + n * 0.14f), 1, true);
			}
			case "dragon" -> skin(w, 1, DRAGON, hide(DRAGON, DRAGON, 1), new float[]{-20, 12, 44, 74, 104}, new float[]{46, 58, 70, 82, 96}, new float[]{20, 21, 20, 18, 15}, 3.4f, false, tone(DRAGON, 0.9f));
			case "bat" -> skin(w, 0.86f, new int[]{0xFF0C0A0C, 0xFF171215, 0xFF241B1F, 0xFF33272B, 0xFF46363A, 0xFF5C4A4D, 0xFF7A6667}, hide(BLOOD, BLOOD, 1), new float[]{-12, 24, 58, 90, 112}, new float[]{46, 58, 70, 82, 96}, new float[]{20, 20, 18, 16, 14}, 4, false, 0xFF5C4A4D);
			case "soul_wings" -> skin(w, 1.02f, new int[]{0xFF2A2C22, 0xFF44463A, 0xFF66685A, 0xFF8A8C7B, 0xFFACAE9B, 0xFFCCCDBB, 0xFFE9E8D8}, hide(TEAL, new int[]{0xFF2AD3D0, 0xFF4FEAE2, 0xFF8FFBF0, 0xFFD6FFFA}, 0.5f), new float[]{-34, 2, 36, 68, 100}, new float[]{44, 56, 68, 80, 95}, new float[]{19, 21, 20, 18, 15}, 3.4f, true, 0xFFE9E8D8);
			case "fire_wings" -> blades(w, 1.02f, new int[]{0xFF120A10, 0xFF1D0F18, 0xFF2C1420, 0xFF421A26, 0xFF5E2430, 0xFF7E343A, 0xFFA65048}, burn(EMBER, 1.02f, 0.72f), burn(EMBER, 1.25f, 0.62f), 2, TORN, 4);
			case "ice_wings" -> blades(w, 1.02f, ICE, gem(ICE, 0.97f), gem(ICE, 0.9f), 3, TORN, 3);
			case "crystal" -> blades(w, 0.94f, AMETHYST, gem(AMETHYST, 0.95f), gem(AMETHYST, 0.86f), 4, SHARDS, 4);
			case "glass_wings" -> blades(w, 0.96f, GLASS, (k, f, e, wi, n, i) -> {
				int c = gem(GLASS, 2).at(k, f, e, wi, n, i);
				return e > 0 && e < wi - 1 && f > 0.1f && f < 0.9f ? c & 0xFFFFFF | 0x9A000000 : c;
			}, gem(GLASS, 2), 4, SHARDS, 4);
			case "obsidian_wings" -> blades(w, 0.98f, OBSIDIAN, (k, f, e, wi, n, i) -> {
				int crack = 1 + (int) (rnd(Math.round(f * 7), i, 8) * (wi - 2));
				return e == crack && f > 0.18f && f < 0.93f ? glow(f > 0.6f ? 0xFFFF7A2A : 0xFFD8401A) : gem(OBSIDIAN, 2).at(k, f, e, wi, n, i);
			}, gem(OBSIDIAN, 2), 4, SHARDS, 4);
			case "mecha" -> mecha(w);
			case "forest_wings" -> plant(w, 0);
			case "fir_wings" -> plant(w, 1);
			case "sakura_wings" -> plant(w, 2);
			case "blue_morpho" -> {
				int[] c = {0xFF0B1740, 0xFF10307A, 0xFF1550B4, 0xFF1E7BE0, 0xFF3FA8F8, 0xFF86D2FF, 0xFFD2F2FF};
				flutter(w, MORPHO_TOP, MORPHO_LOW, 21, 19, 6, 17, 4, 15, 9, (r, an, edge, n, low) -> {
					if (edge < 2.6f - n) {
						return edge > 0.9f && edge < 2 && Math.abs(an * 9 % 2 - 1) < 0.34f ? 0xFFE8F6FF : tone(c, edge < 1 ? 0 : 0.05f);
					}
					if (vein(an, r, 0.14f, 0.38f, 0.62f, 0.86f)) {
						return tone(c, 0.14f);
					}
					float l = 0.9f - Math.abs(r - 0.5f) * 0.95f + n * 0.1f;
					return l > 0.78f ? glow(tone(c, l)) : tone(c, l);
				}, 0.5f);
			}
			case "butterfly" -> {
				int[] c = {0xFF6B2408, 0xFF97380A, 0xFFC4550E, 0xFFE67A18, 0xFFF79E30, 0xFFFFC35C, 0xFFFFE39C};
				flutter(w, MONARCH_TOP, MONARCH_LOW, 21, 18, 6, 16, 4, 14, 9, (r, an, edge, n, low) -> {
					if (edge < 2.8f - n) {
						return edge > 0.8f && edge < 2.1f && Math.abs(an * 11 % 2 - 1) < 0.4f ? 0xFFF6EFE2 : 0xFF1A1114;
					}
					if (!low && an < 0.1f) {
						return 0xFF1A1114;
					}
					if (vein(an, r, 0.16f, 0.36f, 0.56f, 0.76f)) {
						return 0xFF2A1614;
					}
					return tone(c, 0.3f + 0.56f * r + n * 0.12f);
				}, 0.5f);
			}
			case "sun_wings" -> {
				int[] c = {0xFF7A4A24, 0xFFAE7438, 0xFFD6A25A, 0xFFEFC98A, 0xFFF9E2B8, 0xFFFFF2DA, 0xFFFFFCF2}, o = {0xFFA8481A, 0xFFCF6A22, 0xFFEC9034, 0xFFFBB354, 0xFFFFD07E};
				flutter(w, SUN_TOP, SUN_LOW, 19, 21, 6, 15, 4, 18, 8, (r, an, edge, n, low) -> {
					if (edge < 1) {
						return tone(c, 0.16f);
					}
					if (edge < 2) {
						return tone(c, 0.48f + n * 0.14f);
					}
					if (vein(an, r, 0.2f, 0.4f, 0.6f, 0.8f)) {
						return tone(c, 0.94f);
					}
					float cell = an * 5 % 1, d = Math.abs(cell - 0.5f) * 1.1f + Math.abs(r - 0.52f) * 2.1f;
					return d < 0.3f ? tone(o, 0.25f + n * 0.3f) : d < 0.56f ? tone(o, 0.72f + n * 0.3f) : tone(c, 0.96f - 0.34f * r + n * 0.12f);
				}, 0.5f);
			}
			case "fairy_wings" -> {
				int[] c = {0xFF7C5AC8, 0xFF9C7CE6, 0xFFBE9EF6, 0xFFDDC2FF, 0xFFF2DEFF, 0xFFFFF2FF};
				int[] g = {0xFF4FB6D8, 0xFF76D2E8, 0xFFA2E8F2, 0xFFCDF6FA, 0xFFEFFFFF};
				flutter(w, FAIRY_TOP, FAIRY_LOW, 21, 19, 2, 17, 1, 13, 5, (r, an, edge, n, low) -> {
					if (edge < 1) {
						return glow(tone(c, 0.7f + n * 0.4f));
					}
					if (vein(an, r, 0.25f, 0.5f, 0.75f)) {
						return glow(tone(c, 0.9f));
					}
					return tone(r > 0.52f + n * 0.14f ? c : g, 0.34f + 0.42f * r) & 0xFFFFFF | 0xB8000000;
				}, 0.12f);
			}
			default -> {
				return null;
			}
		}
		w.rig.done();
		return w;
	}
}
