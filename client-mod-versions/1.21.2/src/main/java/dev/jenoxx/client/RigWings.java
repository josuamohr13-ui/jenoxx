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

	/** Ein Bildpunkt ist halb so gross wie beim Skin: genug fuer Federkiele, Adern und Kanten, trotzdem sichtbar Pixel. */
	static final float C = 0.5f;

	/** Zwischen zwei Farben liegen noch zwei Stufen: weiche Verlaeufe, aber keine verwaschenen. */
	private static int tone(int[] c, float l) {
		int q = Math.round(Math.max(0, Math.min(1, l)) * (c.length - 1) * 3), a = q / 3, r = q % 3;
		return r == 0 ? c[a] : blend(c[a], c[a + 1], r / 3f);
	}

	static int blend(int a, int b, float f) {
		int o = 0xFF000000;
		for (int s = 0; s < 24; s += 8) {
			o |= Math.round(mix(a >> s & 255, b >> s & 255, f)) << s;
		}
		return o;
	}

	private static int glow(int c) {
		return c & 0xFFFFFF | Rig.GLOW << 24;
	}

	static int clear(int c, int alpha) {
		return c & 0xFFFFFF | alpha << 24;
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

	private static int cells(float px) {
		return Math.max(1, Math.round(px / C));
	}

	/** Weiche Wolken 0..1 fuer Nebel und Glut. */
	static float cloud(float x, float y, int s) {
		int a = (int) Math.floor(x), b = (int) Math.floor(y);
		float u = x - a, v = y - b;
		u = u * u * (3 - 2 * u);
		v = v * v * (3 - 2 * v);
		return mix(mix(rnd(a, b, s), rnd(a + 1, b, s), u), mix(rnd(a, b + 1, s), rnd(a + 1, b + 1, s), u), v);
	}

	// ---------- einzelne Teile ----------

	/** Ein Punkt auf einer Feder, Klinge oder einem Blatt. */
	static final class Px {
		/** k 0 (am Koerper) .. 1 (Fluegelspitze), f 0 (Ansatz) .. 1 (Spitze), c 0 (Hinterkante) .. 1 (Vorderkante), n -0.5..0.5 Rauschen. */
		float k, f, c, n;
		/** Punkte bis zur Hinterkante, Vorderkante und Spitze; side = Abstand vom Kiel. */
		int x, y, back, front, tip, side, i, w;
	}

	interface Look {
		int at(Px p);
	}

	static final int ROUND = 0, POINT = 1, RAGGED = 2, BLADE = 3, SHARD = 4, FLAME = 5, LEAFY = 6;

	/** Umriss an der Stelle f: linke und rechte Kante in Punkten, 0..w. */
	private static void span(int shape, float f, float w, int y, int i, float[] o) {
		float l = 0, r = w;
		if (f < 0.16f && shape != SHARD && shape != LEAFY) {
			float g = 0.26f * (1 - f / 0.16f) * w;
			l = g;
			r = w - g * 0.6f;
		}
		switch (shape) {
			case POINT, RAGGED -> {
				float q = Math.max(0, (f - 0.42f) / 0.58f);
				l = Math.max(l, w * 0.88f * (float) Math.pow(q, 1.9));
				r -= w * 0.1f * q * q * q;
				if (shape == RAGGED && f > 0.22f) {
					int g = y / 4;
					if (rnd(g, i, 5) > 0.58f) {
						l += w * (0.16f + 0.34f * rnd(g, i, 6)) * (1 - y % 4 / 4f);
					}
					if (f > 0.4f && rnd(y / 5, i, 9) > 0.72f) {
						r -= w * 0.26f * (y % 5 / 5f);
					}
				}
			}
			case BLADE -> {
				float q = Math.max(0, (f - 0.25f) / 0.75f);
				l = Math.max(l, w * 0.72f * (float) Math.pow(q, 1.4));
				r -= w * 0.26f * (float) Math.pow(q, 2.6);
			}
			case SHARD -> {
				float lean = 0.3f + 0.4f * rnd(i, 3, 8), q = Math.max(0, (f - 0.5f) / 0.5f), g = Math.max(0, 1 - f / 0.2f);
				l = w * Math.max(lean * q, 0.34f * g);
				r = w - w * Math.max((1 - lean) * q, 0.34f * g);
			}
			case FLAME -> {
				float wide = (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.2f + 0.8f * f)), 0.8), sway = w * 0.3f * f * (float) Math.sin(f * 7.5f + i * 1.7f), lick = rnd(y / 4, i, 5) > 0.55f ? w * 0.2f * (y % 4 / 4f) : 0;
				l = w * (0.5f - 0.5f * wide) + sway + lick;
				r = w * (0.5f + 0.5f * wide) + sway;
			}
			case LEAFY -> {
				float wide = f < 0.1f ? 0.08f : (float) Math.pow(Math.sin(Math.PI * Math.pow((f - 0.1f) / 0.9f, 0.72)), 0.8);
				l = w * (0.5f - 0.5f * wide);
				r = w * (0.5f + 0.5f * wide);
			}
			default -> {
				float q = Math.max(0, (f - 0.74f) / 0.26f), s = 1 - (float) Math.sqrt(Math.max(0, 1 - q * q));
				l = Math.max(l, w * 0.62f * s);
				r -= w * 0.38f * s;
			}
		}
		o[0] = l;
		o[1] = r;
	}

	/** Feder malen; curve = so viele Punkte biegt sich die Spitze zur Vorderkante (+) oder Hinterkante (-). */
	static Rig.Img quill(int w, int len, float curve, int shape, float k, int i, Look look) {
		int pad = (int) Math.ceil(Math.abs(curve));
		Rig.Img m = new Rig.Img(w + pad, len);
		Px p = new Px();
		p.k = k;
		p.i = i;
		p.w = w;
		float[] e = new float[2];
		for (int y = 0; y < len; y++) {
			float f = len == 1 ? 1 : y / (float) (len - 1), from = (curve < 0 ? pad : 0) + curve * f * f;
			span(shape, f, w, y, i, e);
			int a = Math.round(from + e[0]), b = Math.round(from + e[1]);
			if (b <= a) {
				a = Math.round(from + (e[0] + e[1]) / 2 - 0.5f);
				b = a + 1;
			}
			int shaft = Math.max(a, Math.min(b - 1, Math.round(from + w * (shape == LEAFY || shape == FLAME ? 0.5f : 0.62f) - 0.5f)));
			for (int x = a; x < b; x++) {
				p.f = f;
				p.c = w == 1 ? 1 : (x - from) / (w - 1f);
				p.x = x;
				p.y = y;
				p.back = x - a;
				p.front = b - 1 - x;
				p.tip = len - 1 - y;
				p.side = x - shaft;
				p.n = rnd(x, y, i) - 0.5f;
				m.set(x, y, look.at(p));
			}
		}
		return m;
	}

	/** Helligkeit einer Feder: Schatten unter den Deckfedern, heller Kiel, feine Strahlen, dunkle Hinterkante. */
	static float down(Px p) {
		float l = 0.5f + 0.34f * Math.min(1, p.f * 1.3f) - (p.f < 0.3f ? (0.3f - p.f) * 0.9f : 0) + p.n * 0.07f + 0.035f * (p.i % 2);
		if (p.back == 0) {
			l -= 0.3f;
		} else if (p.back == 1 && p.w > 4) {
			l -= 0.1f;
		}
		if (p.tip == 0 || p.front == 0 && p.f > 0.85f) {
			l -= 0.14f;
		} else if (p.front == 0) {
			l += 0.13f;
		}
		if (p.side == 0 && p.f < 0.9f) {
			l += 0.1f;
		} else if (p.side == 1) {
			l -= 0.07f;
		}
		return Math.floorMod(p.y + Math.abs(p.side), 4) == 0 && p.side != 0 ? l - 0.08f : l;
	}

	static Look soft(int[] c) {
		return p -> tone(c, down(p));
	}

	/** Zwei Farben: ab from (0..1) geht die Feder mit feinem Uebergang in die Farbe der Spitze ueber. */
	static Look soft(int[] in, int[] tip, float from) {
		return p -> {
			float l = down(p), q = (p.f - from) / 0.22f + 0.5f + p.n * 0.7f;
			return q <= 0 ? tone(in, l) : q >= 1 ? tone(tip, l) : blend(tone(in, l), tone(tip, l), Math.round(q * 3) / 3f);
		};
	}

	/** Platte mit Biegung: die Spitze haengt an einem eigenen Knochen und kommt spaeter nach. */
	private static Rig.Bone[] bendy(Wing w, Rig.Bone b, Rig.Img m, float left, float top, float thick, float at) {
		int cut = Math.max(1, Math.min(m.h - 1, Math.round(m.h * at)));
		Rig.Img a = new Rig.Img(m.w, cut), c = new Rig.Img(m.w, m.h - cut);
		System.arraycopy(m.p, 0, a.p, 0, a.p.length);
		System.arraycopy(m.p, a.p.length, c.p, 0, c.p.length);
		w.rig.plate(b, a, null, left, top, 0, thick, C);
		Rig.Bone tip = w.rig.bone(b, 0, top + cut * C, 0);
		w.rig.plate(tip, c, null, left, 0, 0, thick, C);
		return new Rig.Bone[]{b, tip};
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

	/** Runder Armknochen mit heller Oberkante. */
	private static void limb(Wing w, Rig.Bone b, float len, float h, float d, int[] c, float lo, float hi, int seed) {
		w.rig.box(b, -0.5f, -h / 2, -d / 2, len + 0.5f, h / 2, d / 2, C, (s, x, y, iw, ih) -> tone(c, s == Rig.U ? hi + 0.06f : s == Rig.D ? lo : mix(hi, lo, ih < 2 ? 0.4f : y / (ih - 1f)) + (rnd(x / 2, y, seed + s) - 0.5f) * 0.16f));
	}

	/** Eine Reihe Federn am Arm. Winkel in Grad (Welt: 0 aussen, 90 unten), Masse in Skin-Pixeln. */
	private static final class Row {
		int n = 6, shape;
		float s0, s1 = 1, a0, a1, b0, b1, len0, len1, belly, wide = 3, z, thick = 0.3f, curve, lag = 8, step = 0.06f;
		Look look;

		Row(int n, Look look) {
			this.n = n;
			this.look = look;
		}

		Row arm(float s0, float s1) {
			this.s0 = s0;
			this.s1 = s1;
			return this;
		}

		Row open(float a0, float a1) {
			this.a0 = a0;
			this.a1 = a1;
			return this;
		}

		Row shut(float b0, float b1) {
			this.b0 = b0;
			this.b1 = b1;
			return this;
		}

		Row len(float len0, float len1, float belly) {
			this.len0 = len0;
			this.len1 = len1;
			this.belly = belly;
			return this;
		}

		Row form(int shape, float wide, float curve) {
			this.shape = shape;
			this.wide = wide;
			this.curve = curve;
			return this;
		}

		Row lay(float z, float thick, float lag) {
			this.z = z;
			this.thick = thick;
			this.lag = lag;
			return this;
		}
	}

	private static void row(Wing w, Arm a, Row r) {
		for (int j = 0; j < r.n; j++) {
			float k = r.n == 1 ? 1 : j / (r.n - 1f), s = Math.min(0.999f, mix(r.s0, r.s1, k));
			Rig.Bone on = a.at(s);
			int len = Math.max(3, cells(mix(r.len0, r.len1, k) + r.belly * (float) Math.sin(Math.PI * k) + (rnd(j, r.n, 3) - 0.5f) * 0.9f)), wide = cells(r.wide);
			float curve = r.curve / C * (0.5f + 0.5f * k);
			Rig.Img m = quill(wide, len, curve, r.shape, k, j, r.look);
			Rig.Bone b = w.rig.bone(on, a.along(s), 0, r.z + j * r.step), tip = null;
			float left = -wide * C / 2 - (curve < 0 ? (float) Math.ceil(-curve) * C : 0);
			if (len > 16) {
				tip = bendy(w, b, m, left, -0.5f, r.thick, 0.5f)[1];
			} else {
				w.rig.plate(b, m, null, left, -0.5f, 0, r.thick, C);
			}
			float open = mix(r.a0, r.a1, k), shut = mix(r.b0, r.b1, k);
			int q = j;
			Rig.Bone end = tip;
			w.moves.add(p -> {
				float turn = on == a.upper ? a.upper.rz : on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz; // Winkel gelten im Raum des Fluegels
				b.rz = mix(shut, open, Math.min(1, Math.max(0, p.fan))) - 90 - turn + (1.1f + 1.5f * k) * wave(p.t * 0.11f - k * 2.2f + q);
				b.rx = -r.lag * (0.4f + 0.7f * k) * p.lag * p.amp + 1.5f * wave(p.t * 0.09f + q * 0.7f);
				if (end != null) {
					end.rx = -r.lag * (0.5f + 0.9f * k) * p.lag * p.amp + 2.2f * wave(p.t * 0.09f - 1 + q * 0.7f);
				}
			});
		}
	}

	// ---------- Federfluegel ----------

	/** Alles, was einen Vogelfluegel ausmacht. */
	private static final class Bird {
		float size = 1, arm = 1, wide = 3.2f, curve = 1.6f, prime = 15, primeEnd = 13, belly = 2.4f, second = 11, top = -30, low = 62;
		int primes = 9, seconds = 8, shape = ROUND;
		float[] open = {-54, 34, 14}, shut = {-66, 46, 74};
		Look main, arms, cover, scale;
		int[] bone;

		Bird(int[] bone, Look main, Look arms, Look cover, Look scale) {
			this.bone = bone;
			this.main = main;
			this.arms = arms;
			this.cover = cover;
			this.scale = scale;
		}
	}

	/** Vogelfluegel: Hand- und Armschwingen, zwei Lagen Deckfedern, kleine Schuppenfedern auf dem Arm. */
	private static void bird(Wing w, Bird o) {
		float z = o.size;
		Arm a = arm(w, 5.2f * z, 5.6f * z * o.arm, 4.6f * z * o.arm, o.open, o.shut, 13);
		float sp = a.split();
		limb(w, a.upper, a.l1, 1.5f, 1.2f, o.bone, 0.45f, 0.8f, 3);
		limb(w, a.fore, a.l2, 1.5f, 1.2f, o.bone, 0.5f, 0.88f, 4);
		limb(w, a.hand, a.l3, 1, 1, o.bone, 0.5f, 0.92f, 5);
		row(w, a, new Row(o.seconds, o.arms).arm(0.02f, sp * 0.96f).open(104, o.low + 8).shut(94, 80).len((o.second - 2) * z, (o.second + 1.5f) * z, 0).form(o.shape, o.wide, 0.4f).lay(-0.35f, 0.25f, 9));
		row(w, a, new Row(o.primes, o.main).arm(sp, 1).open(o.low, o.top).shut(76, 58).len(o.prime * z, o.primeEnd * z, o.belly * z).form(o.shape, o.wide, o.curve).lay(0.15f, 0.25f, 15));
		row(w, a, new Row(9, o.cover).arm(0, sp * 1.02f).open(104, o.low).shut(94, 78).len(5.4f * z, 7.4f * z, 0).form(o.shape == RAGGED ? POINT : o.shape, 2.6f, 0.2f).lay(0, 0.9f, 4));
		row(w, a, new Row(7, o.cover).arm(sp * 1.03f, 0.98f).open(o.low - 4, o.top + 12).shut(76, 60).len(7.4f * z, 6.4f * z, 0.8f).form(o.shape == RAGGED ? POINT : o.shape, 2.6f, 0.5f).lay(0.05f, 0.9f, 7));
		row(w, a, new Row(11, o.scale).arm(0, 0.97f).open(106, o.top + 34).shut(96, 64).len(3.8f * z, 3.8f * z, 0.5f).form(ROUND, 2.2f, 0).lay(0, 1.35f, 3));
		row(w, a, new Row(13, o.scale).arm(0, 0.99f).open(108, o.top + 44).shut(98, 66).len(2, 1.9f, 0.3f).form(ROUND, 1.8f, 0).lay(-0.1f, 1.75f, 1));
		// Schulterfedern schliessen den Fluegel zum Ruecken
		for (int j = 0; j < 5; j++) {
			Rig.Bone b = w.rig.bone(a.upper, a.l1 * (0.06f + 0.22f * j), 0, -0.1f + j * 0.05f);
			w.rig.plate(b, quill(cells(2.8f), cells((4.5f + j * 0.9f) * z), 0, ROUND, 0, j + 20, o.cover), null, -1.4f, -0.5f, 0, 0.8f, C);
			int q = j;
			w.moves.add(p -> b.rz = mix(96 - q * 2, 104 - q * 4, 1 - p.fold) - 90 - a.upper.rz);
		}
		for (int j = 0; j < 5; j++) {
			Rig.Bone b = w.rig.bone(a.upper, a.l1 * (0.1f + 0.2f * j), 0, 0);
			w.rig.plate(b, quill(cells(2), cells(2.6f), 0, ROUND, 0, j + 30, o.scale), null, -1, -0.8f, 0, 1.6f, C);
			w.moves.add(p -> b.rz = 98 - 90 - a.upper.rz);
		}
	}

	/** Zweites, kleineres Paar darunter oder darueber: dasselbe Muster, eigener Takt. */
	private static void small(Wing w, float y, float z, float size, float turn, int shape, Look prime, Look cov, Look scale, int[] bone, float late) {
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
		limb(w, a.fore, a.l2, 1.2f, 1, bone, 0.5f, 0.86f, 7);
		float sp = a.split();
		row(w, a, new Row(5, prime).arm(0.02f, sp).open(turn + 88, turn + 58).shut(turn + 84, turn + 66).len(6 * size, 8 * size, 0).form(shape, 2.8f, 0.2f).lay(-0.2f, 0.25f, 8));
		row(w, a, new Row(6, prime).arm(sp, 1).open(turn + 52, turn).shut(turn + 64, turn + 44).len(8.6f * size, 9 * size, 1).form(shape, 2.8f, 1).lay(0.15f, 0.25f, 12));
		row(w, a, new Row(8, cov).arm(0.02f, 0.97f).open(turn + 88, turn + 12).shut(turn + 84, turn + 56).len(4 * size, 4.4f * size, 0.5f).form(ROUND, 2.4f, 0.1f).lay(0.05f, 0.8f, 5));
		row(w, a, new Row(9, scale).arm(0, 0.97f).open(turn + 90, turn + 20).shut(turn + 84, turn + 56).len(2, 2, 0.3f).form(ROUND, 1.8f, 0).lay(0, 1.3f, 2));
	}

	// ---------- Hautfluegel ----------

	/** Form der Haut zwischen zwei Fingern: Keil mit eingezogenem Rand; Finger liegt auf der x-Achse. Masse in Skin-Pixeln. */
	private static Rig.Img web(float len, float next, float spread, float dip, boolean torn, int seed, Skin look) {
		int h = (int) Math.ceil(len * Math.sin(Math.toRadians(Math.min(88, spread))) / C) + 3;
		Rig.Img m = new Rig.Img(cells(len) + 1, Math.max(3, h));
		for (int y = 0; y < m.h; y++) {
			for (int x = 0; x < m.w; x++) {
				float px = (x + 0.5f) * C, py = (y + 0.2f) * C, r = (float) Math.sqrt(px * px + py * py), an = (float) Math.toDegrees(Math.atan2(py, px)) / spread;
				if (an > 1.02f) {
					continue;
				}
				float q = Math.min(1, an), edge = mix(len, next, q) - dip * (float) Math.pow(Math.sin(Math.PI * q), 0.7);
				if (torn) { // ausgefranst: spitze Zacken statt glatter Rand
					float cut = an * 9 + rnd(seed, 2, 2), part = cut - (float) Math.floor(cut);
					edge -= (0.4f + 2.1f * rnd((int) cut, 1, seed)) * part * (float) Math.sin(Math.PI * q);
				}
				if (r > edge) {
					continue;
				}
				float f = r / edge;
				if (torn && f > 0.5f && f < 0.95f && cloud(px * 0.9f, py * 0.9f, seed + 3) > 0.86f) {
					continue; // Loch
				}
				m.set(x, y, look.at(an, f, (edge - r) / C, r, rnd(x, y, seed) - 0.5f, seed));
			}
		}
		return m;
	}

	private interface Skin {
		/** an 0 (am Finger) .. 1 (am naechsten), f 0 (Gelenk) .. 1 (Rand), edge = Punkte bis zum Rand, r = Abstand vom Gelenk. */
		int at(float an, float f, float edge, float r, float n, int i);
	}

	/** Haut mit Falten, Adern und hellem Saum. */
	private static Skin hide(int[] c, int[] rim, boolean lit) {
		return (an, f, edge, r, n, i) -> {
			if (edge < 1) {
				int q = tone(rim, 0.8f + n * 0.16f);
				return lit ? glow(q) : q;
			}
			if (edge < 2) {
				return lit ? glow(tone(rim, 0.34f + n * 0.2f)) : tone(c, 0.2f);
			}
			// Falten laufen vom Gelenk nach aussen, zwischen ihnen woelbt sich die Haut
			float fold = an * 4, in = fold - (float) Math.floor(fold), bulge = (float) Math.sin(Math.PI * in), side = Math.min(an, 1 - an) * r;
			float l = 0.16f + 0.34f * f + 0.24f * bulge * (0.4f + 0.6f * f) + 0.1f * (1 - an) + n * 0.08f;
			if (side < 0.5f) {
				l -= 0.14f; // Schatten neben dem Finger
			}
			if (in < 0.9f / Math.max(1.5f, r * 0.55f)) {
				l -= 0.13f;
			}
			// kleine Adern quer
			float v = r * 0.9f + 1.4f * (float) Math.sin(an * 9 + i);
			if (f > 0.25f && Math.abs(v % 3 - 1.5f) < 0.2f && in > 0.3f && in < 0.85f) {
				l += 0.11f;
			}
			return tone(c, l);
		};
	}

	/** Fingerknochen: vorne dick, hinten duenn, mit Gelenken und einer kleinen Kralle am Ende. */
	private static Rig.Img finger(float len, int[] bone, int claw, int seed) {
		int n = cells(len) + 3;
		Rig.Img m = new Rig.Img(n, 4);
		for (int x = 0; x < n; x++) {
			float f = x / (float) n;
			int thick = f < 0.14f ? 3 : f < 0.62f ? 2 : 1;
			boolean knot = Math.abs(f - 0.34f) < 0.025f || Math.abs(f - 0.62f) < 0.025f;
			if (knot) {
				thick++;
			}
			int top = 2 - (thick + 1) / 2;
			for (int y = top; y < top + thick; y++) {
				float l = 0.86f - 0.3f * f - 0.26f * (y - top) + (knot ? 0.1f : 0) + (rnd(x, y, seed) - 0.5f) * 0.1f;
				m.set(x, y, x > n - 4 ? blend(claw, 0xFFFFFFFF, x == n - 1 ? 0.35f : 0) : tone(bone, l));
			}
		}
		return m;
	}

	/** Drachen- oder Fledermausfluegel: Arm mit Schuppen, Daumenkralle, Finger; an jedem Finger haengt die Haut bis zum naechsten. */
	private static void skin(Wing w, float size, int[] bone, Skin web, float[] open, float[] shut, float[] len, float dip, boolean torn, int claw, boolean spikes) {
		Arm a = arm(w, 5.5f * size, 7 * size, 0.01f, new float[]{-62, 30, 0}, new float[]{-82, 36, 0}, 9);
		Rig.Paint scales = (s, x, y, iw, ih) -> {
			float l = s == Rig.U ? 0.84f : s == Rig.D ? 0.2f : mix(0.8f, 0.3f, y / (float) ih);
			return tone(bone, (x + y * 2) % 4 == 0 ? l - 0.2f : (x + y * 2) % 4 == 1 ? l + 0.06f : l - 0.04f);
		};
		w.rig.box(a.upper, -0.5f, -1, -1, a.l1 + 0.5f, 1, 1, C, scales);
		w.rig.box(a.fore, -0.5f, -0.75f, -0.75f, a.l2 + 0.5f, 0.75f, 0.75f, C, scales);
		w.rig.box(a.hand, -1.25f, -1.25f, -1.25f, 1.25f, 1.25f, 1.25f, C, (s, x, y, iw, ih) -> tone(bone, 0.95f - y * 0.12f - (x == 0 || x == iw - 1 ? 0.12f : 0)));
		// Daumenkralle, leicht gebogen
		Rig.Bone th = w.rig.bone(a.hand, 0, -1, 0);
		Rig.Img c = new Rig.Img(6, 9);
		for (int y = 0; y < 9; y++) {
			float f = 1 - y / 8f, mid = 1.8f + 3 * f * f;
			int from = Math.round(mid - (1 - f) * 1.6f), to = Math.round(mid + (1 - f) * 1.4f);
			for (int x = from; x <= Math.max(from, to); x++) {
				c.set(x, y, blend(claw, 0xFFFFF6E0, Math.max(0, 0.75f * f + (x == from ? 0.2f : 0)) * 0.9f));
			}
		}
		w.rig.plate(th, c, null, -1, -4, 0, 0.7f, C);
		w.moves.add(p -> th.rz = -a.upper.rz - a.fore.rz - a.hand.rz - 18);
		if (spikes) {
			for (int j = 0; j < 5; j++) {
				Rig.Img t = new Rig.Img(4, 4 - j % 2);
				for (int y = 0; y < t.h; y++) {
					for (int x = y == 0 ? 2 : y == 1 ? 1 : 0; x < Math.min(4, 2 + y); x++) {
						t.set(x, y, blend(claw, 0xFFFFF6E0, 0.7f - 0.2f * y));
					}
				}
				w.rig.plate(a.fore, t, null, a.l2 * (0.08f + 0.19f * j), -0.7f - t.h * C, 0, 0.5f, C);
			}
		}
		int n = len.length;
		Rig.Bone[] f = new Rig.Bone[n];
		for (int i = 0; i < n; i++) {
			float l = len[i] * size;
			Rig.Bone b = f[i] = w.rig.bone(a.hand, 0, 0, 0.35f - i * 0.16f);
			w.rig.plate(b, finger(l, bone, claw, i), null, 0, -1, 0.1f, 0.7f, C);
			if (i + 1 < n) {
				w.rig.plate(b, web(l, len[i + 1] * size, Math.abs(open[i + 1] - open[i]) + 3, dip * size, torn, i * 17 + 3, web), null, 0, 0, 0, 0.1f, C);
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
		w.rig.plate(f[n - 1], web(len[n - 1] * size, far, home - open[n - 1] + 2, dip * size * 0.6f, torn, 91, web), null, 0, 0, -0.1f, 0.1f, C);
	}

	// ---------- Klingen (Drachen-Sets, Kristall, Glas, Metall) ----------

	/** Klingen in zwei Lagen am Arm. set: Stelle 0..1 ueber den Arm, Winkel offen, Laenge, Lage (1 = kurze vorne). */
	private static void blades(Wing w, float size, int[] bone, Look look, Look inner, int shape, float[][] set, float wide, float curve, float thick) {
		Arm a = arm(w, 6.2f * size, 6.2f * size, 2.2f * size, new float[]{-62, 20, 8}, new float[]{-78, 44, 40}, 10);
		limb(w, a.upper, a.l1, 1.5f, 1.5f, bone, 0.2f, 0.7f, 21);
		limb(w, a.fore, a.l2, 1.5f, 1.5f, bone, 0.25f, 0.8f, 22);
		limb(w, a.hand, a.l3, 1, 1, bone, 0.35f, 0.9f, 23);
		for (int j = 0; j < set.length; j++) {
			float[] q = set[j];
			float all = a.l1 + a.l2 + a.l3, s = q[0] * all;
			Rig.Bone on = s < a.l1 ? a.upper : s < a.l1 + a.l2 ? a.fore : a.hand;
			float at = s < a.l1 ? s : s < a.l1 + a.l2 ? s - a.l1 : s - a.l1 - a.l2;
			boolean front = q[3] > 0;
			int wi = cells(front ? wide * 0.72f : wide);
			float bend = (front ? 0.4f : 1) * curve / C * (0.3f + 0.7f * q[0]);
			Rig.Bone b = w.rig.bone(on, at, 0, (front ? 0.4f : -0.3f) + j * 0.05f);
			Rig.Img m = quill(wi, cells(q[2] * size), bend, shape, q[0], j, front ? inner : look);
			float left = -wi * C / 2 - (bend < 0 ? (float) Math.ceil(-bend) * C : 0);
			Rig.Bone tip = null;
			if (shape == SHARD || front) {
				w.rig.plate(b, m, null, left, -0.6f, 0, front ? thick * 2 : thick, C);
			} else {
				tip = bendy(w, b, m, left, -0.6f, thick, 0.55f)[1];
			}
			int i = j;
			Rig.Bone end = tip;
			w.moves.add(p -> {
				float turn = on == a.upper ? a.upper.rz : on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz;
				float shut = mix(86, 6 - 40 * q[0], q[0]), fan = Math.min(1, Math.max(0, p.fan * 1.05f));
				b.rz = mix(shut, q[1], fan) - 90 - turn + 1.6f * wave(p.t * 0.1f + i);
				b.rx = -(5 + 7 * q[0]) * p.lag * p.amp + 1.5f * wave(p.t * 0.08f + i * 0.9f);
				if (end != null) {
					end.rx = -(4 + 9 * q[0]) * p.lag * p.amp + 2 * wave(p.t * 0.08f - 1 + i * 0.9f);
				}
			});
		}
	}

	private static final float[][] TORN = fan(13, 0.04f, 1, 96, -58, 11, 16, 13, 9, 7.5f);
	private static final float[][] SHARDS = fan(9, 0.06f, 0.98f, 94, -40, 9, 18, 14, 7, 7);

	/** n lange Klingen von a0 bis a1 Grad (Laenge l0 - lm - l1) und m kurze davor. */
	private static float[][] fan(int n, float s0, float s1, float a0, float a1, float l0, float lm, float l1, int m, float shortLen) {
		float[][] o = new float[n + m][];
		for (int i = 0; i < n + m; i++) {
			boolean front = i >= n;
			float k = front ? (i - n + 0.5f) / m : i / (n - 1f);
			float len = k < 0.55f ? mix(l0, lm, (float) Math.sin(Math.PI / 2 * k / 0.55f)) : mix(lm, l1, (k - 0.55f) / 0.45f);
			o[i] = new float[]{mix(s0, s1, k), mix(a0, a1, k), front ? shortLen + (i % 2) * 0.8f : len + (i % 2 == 0 ? 0.9f : -0.9f), front ? 1 : 0};
		}
		return o;
	}

	/** Geschliffen: zwei Seiten, Facetten, blanke Kante. */
	static Look gem(int[] c, float lit) {
		return p -> {
			float facet = (p.f * 4 + (p.side > 0 ? 0.35f : 0) + p.i * 0.37f) % 1;
			float l = (p.side < 0 ? 0.3f : 0.56f) + 0.24f * p.f + 0.15f * facet + p.n * 0.05f;
			if (p.side == 0) {
				l += 0.2f;
			}
			if (p.front == 0 && p.f > 0.08f) {
				l = 0.97f;
			} else if (p.back == 0) {
				l = 0.18f + 0.3f * p.f;
			} else if (p.side < 0 && facet < 0.12f || p.side > 0 && facet > 0.9f) {
				l += 0.24f;
			}
			return l > lit ? glow(tone(c, l)) : tone(c, l);
		};
	}

	/** Glut: dunkler Rand, gluehender Kern, der zur Spitze ausbrennt. */
	private static Look burn(int[] c, float heat, float lit) {
		return p -> {
			float mid = 1 - Math.min(1, Math.abs(p.c - 0.56f) * 1.9f), q = cloud(p.x * 0.55f + p.i * 7, p.y * 0.26f, 4);
			float l = heat * (0.16f + 0.62f * (float) Math.sin(Math.PI * Math.min(1, 0.1f + p.f * 0.86f))) * (0.42f + 0.78f * mid) + (q - 0.5f) * 0.34f - (p.f > 0.84f ? (p.f - 0.84f) * 2 : 0);
			if (p.back == 0 || p.front == 0) {
				l -= 0.17f;
			}
			int o = tone(c, l);
			return l > lit ? glow(o) : o;
		};
	}

	/** Maschinenfluegel: Gelenke aus Metall, gefraeste Klingen mit leuchtender Schneide. */
	private static void mecha(Wing w) {
		int[] hot = {0xFF4E0E90, 0xFF7A16C8, 0xFFB52CF0, 0xFFE75CFF, 0xFFFFC4FF};
		Arm a = arm(w, 6, 6, 3, new float[]{-50, 24, 18}, new float[]{-76, 50, 60}, 6);
		Rig.Paint plate = (s, x, y, iw, ih) -> {
			if (s != Rig.U && s != Rig.D && ih > 4 && y == ih / 2 && x > 2 && x < iw - 3) {
				return glow(hot[2 + (x / 2) % 2]);
			}
			float l = s == Rig.U ? 0.92f : s == Rig.D ? 0.2f : y == 0 ? 0.86f : y == ih - 1 ? 0.24f : 0.6f - y * 0.05f;
			return tone(STEEL, x % 6 == 5 ? l - 0.24f : x % 6 == 0 ? l + 0.1f : (y == 1 && x % 6 == 2) ? 0.3f : l);
		};
		w.rig.box(a.upper, 0, -1.25f, -1, a.l1, 1.25f, 1, C, plate);
		w.rig.box(a.fore, 0.4f, -1.25f, -1, a.l2, 1, 1, C, plate);
		w.rig.box(a.hand, 0, -0.75f, -0.75f, a.l3, 0.75f, 0.75f, C, plate);
		Rig.Paint joint = (s, x, y, iw, ih) -> {
			float d = (float) Math.hypot(x + 0.5f - iw / 2f, y + 0.5f - ih / 2f);
			return d > 3.7f ? 0 : d < 1.2f ? glow(0xFFFFC4FF) : d < 1.9f ? glow(0xFFB52CF0) : tone(STEEL, d > 2.9f ? 0.34f : x + y < iw ? 0.9f : 0.5f);
		};
		w.rig.box(a.fore, -1.5f, -1.5f, -1.5f, 1.5f, 1.5f, 1.5f, C, joint);
		w.rig.box(a.hand, -1.5f, -1.5f, -1.5f, 1.5f, 1.5f, 1.5f, C, joint);
		for (int lay = 0; lay < 2; lay++) {
			int n = lay == 0 ? 9 : 7;
			for (int j = 0; j < n; j++) {
				float k = j / (n - 1f), s = mix(0.07f, 0.98f, k) * 15, angle = mix(98, -24, k);
				Rig.Bone on = s < 6 ? a.upper : s < 12 ? a.fore : a.hand;
				Rig.Bone b = w.rig.bone(on, s % 6, 0, -0.2f + j * 0.07f + lay * 0.3f);
				int len = cells(lay == 0 ? mix(9, 15, (float) Math.sin(Math.PI / 2 * Math.min(1, k * 1.6f))) - (k > 0.8f ? (k - 0.8f) * 12 : 0) : 5);
				Look l = lay == 0 ? p -> {
					if (p.front == 0 && p.f > 0.16f) {
						return glow(tone(hot, 0.45f + 0.55f * p.f));
					}
					if (p.f > 0.72f) {
						return glow(tone(hot, 0.9f - 0.24f * (p.back == 0 ? 2 : p.front) - 0.3f * (1 - p.f)));
					}
					if (p.side == 0 && p.f > 0.3f && p.f < 0.62f && p.y % 4 != 0) {
						return glow(hot[2]);
					}
					float q = p.back == 0 ? 0.16f : p.side < 0 ? 0.4f : 0.66f;
					return tone(STEEL, (p.y % 8 == 7 ? q - 0.2f : p.y % 8 == 0 ? q + 0.14f : q) + p.n * 0.05f - (p.f < 0.25f ? 0.14f : 0));
				} : p -> tone(STEEL, p.back == 0 || p.tip == 0 ? 0.2f : p.front == 0 ? 0.98f : p.side == 0 ? 0.84f : 0.6f + 0.2f * p.f);
				Rig.Img im = quill(lay == 0 ? 6 : 5, len, lay == 0 ? 1.5f * k : 0, BLADE, k, j, l);
				w.rig.plate(b, im, null, -1.5f, lay == 0 ? 0.5f : -0.5f, 0, lay == 0 ? 0.35f : 1.3f, C);
				w.moves.add(p -> {
					float turn = on == a.upper ? a.upper.rz : on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz;
					b.rz = mix(mix(90, 26, k), angle, Math.min(1, p.fan * 1.05f)) - 90 - turn;
					b.rx = -4 * p.lag;
				});
			}
		}
	}

	// ---------- Schmetterlinge ----------

	interface Cell {
		/** r 0 (Ansatz) .. 1 (Rand), an 0 (Vorderkante) .. 1 (Hinterkante), edge = Skin-Pixel bis zum Rand, d = Skin-Pixel vom Ansatz. */
		int at(float r, float an, float edge, float d, float n, boolean low);
	}

	/** Umriss als Radius je Winkel (Grad, 0 = aussen, + = unten). Masse in Skin-Pixeln. */
	static Rig.Img petal(float[][] out, float wide, float up, float down, boolean low, int seed, float wavy, Cell cell) {
		int w = cells(wide), u = cells(up);
		Rig.Img m = new Rig.Img(w, u + cells(down));
		float a0 = out[0][0], a1 = out[out.length - 1][0];
		for (int y = 0; y < m.h; y++) {
			for (int x = 0; x < w; x++) {
				float px = (x + 0.5f) * C, py = (y - u + 0.5f) * C, r = (float) Math.sqrt(px * px + py * py), an = (float) Math.toDegrees(Math.atan2(py, px));
				if ((an < a0 || an > a1) && (r > 2.2f || an < a0 - 40 || an > a1 + 40)) {
					continue;
				}
				float q = Math.max(a0, Math.min(a1, an)), rad = 0, k = (q - a0) / (a1 - a0);
				for (int i = 0; i + 1 < out.length; i++) {
					if (q >= out[i][0] && q <= out[i + 1][0]) {
						float f = (q - out[i][0]) / (out[i + 1][0] - out[i][0]);
						rad = mix(out[i][1], out[i + 1][1], f * f * (3 - 2 * f));
						break;
					}
				}
				rad -= wavy * (0.5f + 0.5f * (float) Math.cos(k * (low ? 30 : 24)));
				if (r > rad) {
					continue;
				}
				m.set(x, y, cell.at(r / rad, k, rad - r, r, rnd(x, y, seed) - 0.5f, low));
			}
		}
		return m;
	}

	/** Oberer und unterer Fluegel, jeder aus Streifen, damit er sich beim Schlagen rund biegt. */
	private static void flutter(Wing w, float[][] top, float[][] bottom, float tw, float tUp, float tDown, float bw, float bUp, float bDown, float flex, float wavy, float thick, Cell cell) {
		sheet(w, petal(top, tw, tUp, tDown, false, 3, wavy, cell), cells(tUp) * C, 0.25f, 0, flex, thick);
		sheet(w, petal(bottom, bw, bUp, bDown, true, 9, wavy, cell), cells(bUp) * C, -0.2f, 2.2f, flex * 0.8f, thick);
	}

	private static void sheet(Wing w, Rig.Img im, float up, float z, float y0, float flex, float thick) {
		int n = 5, step = (im.w + n - 1) / n;
		Rig.Bone first = w.rig.bone(null, 0, y0 + w.drop, z), on = first;
		w.moves.add(p -> {
			first.rz = (y0 > 0 ? 1 : -1) * (2 * p.lag - 7 * p.fold);
			first.ry = y0 > 0 ? 5 * p.lag : 0;
		});
		for (int i = 0; i < n; i++) {
			Rig.Img part = new Rig.Img(Math.max(1, Math.min(step, im.w - i * step)), im.h);
			for (int y = 0; y < part.h; y++) {
				for (int x = 0; x < part.w; x++) {
					part.set(x, y, im.get(x + i * step, y));
				}
			}
			Rig.Bone b = i == 0 ? first : w.rig.bone(on, step * C, 0, 0);
			w.rig.plate(b, part, null, 0, -up, 0, thick, C);
			if (i > 0) {
				int q = i;
				w.moves.add(p -> b.ry = 0.55f * flex * p.lag * p.amp * (0.7f + 0.3f * q) + 0.9f * wave(p.t * 0.12f - q * 0.7f));
			}
			on = b;
		}
	}

	private static final float[][] MORPHO_TOP = {{-64, 14}, {-52, 20}, {-40, 23}, {-24, 21}, {-8, 18}, {8, 15}, {20, 10}}, MORPHO_LOW = {{-14, 12}, {8, 15}, {30, 16}, {52, 15.5f}, {72, 12.5f}, {92, 8}};
	private static final float[][] MONARCH_TOP = {{-60, 12}, {-48, 18}, {-36, 23.5f}, {-24, 21}, {-10, 16.5f}, {6, 14}, {20, 9}}, MONARCH_LOW = {{-14, 11}, {6, 14}, {30, 15.5f}, {54, 15}, {74, 11.5f}, {92, 7}};
	private static final float[][] SUN_TOP = {{-70, 14}, {-60, 21}, {-51, 25}, {-42, 20}, {-26, 19}, {-10, 17}, {6, 15}, {20, 9}}, SUN_LOW = {{-14, 11}, {8, 14}, {30, 14}, {46, 16.5f}, {56, 20}, {65, 15}, {80, 11}, {94, 7}};
	private static final float[][] FAIRY_TOP = {{-62, 12}, {-50, 20}, {-38, 24}, {-26, 20}, {-12, 13}, {2, 8}}, FAIRY_LOW = {{2, 10}, {18, 15}, {32, 17}, {46, 14}, {62, 9}, {78, 5}};

	/** Abstand zur naechsten Ader in Skin-Pixeln; die Adern gehen erst weiter aussen auseinander. */
	private static float vein(float an, float d, float span, float... at) {
		float best = 9;
		for (float v : at) {
			best = Math.min(best, Math.abs(an - v) * (float) Math.toRadians(span) * d);
		}
		return best;
	}

	// ---------- Pflanzen ----------

	private static final int[] ENDER = {0xFF1A0B2A, 0xFF311046, 0xFF4E1968, 0xFF70268A, 0xFF953CAB, 0xFFBD5FC9, 0xFFE592E4};
	private static final int[] AUTUMN = {0xFF5A2A10, 0xFF7E3E14, 0xFFA85A1C, 0xFFCB7E2A, 0xFFE6A342, 0xFFF6C96A, 0xFFFFE9A8};

	/** Aeste am Arm mit Blaettern, Tannenzweigen oder Blueten. kind 0 Blaetter, 1 Tanne, 2 Kirschbluete. */
	private static void plant(Wing w, int kind) {
		int[] bark = kind == 2 ? new int[]{0xFF1F1216, 0xFF311C21, 0xFF48292E, 0xFF62393C, 0xFF7E4D4E, 0xFF9A6665, 0xFFB78684} : BARK;
		Arm a = arm(w, 5.4f, 5.6f, 3.6f, new float[]{-46, 20, 20}, new float[]{-70, 42, 66}, 10);
		limb(w, a.upper, a.l1, 1.5f, 1.5f, bark, 0.25f, 0.7f, 31);
		limb(w, a.fore, a.l2, 1.2f, 1.2f, bark, 0.3f, 0.78f, 32);
		limb(w, a.hand, a.l3, 0.8f, 0.8f, bark, 0.35f, 0.85f, 33);
		int rows = kind == 1 ? 2 : 2;
		for (int lay = 0; lay < rows; lay++) {
			int n = kind == 1 ? 9 - lay * 2 : 8 - lay;
			for (int j = 0; j < n; j++) {
				float k = j / (n - 1f);
				Rig.Bone on = a.at(Math.min(0.999f, k));
				int i = j + lay * 11;
				float len = kind == 1 ? (lay == 0 ? 10 + 4 * k : 6.5f) : lay == 0 ? 10 + 2.4f * k : 6;
				Rig.Bone b = w.rig.bone(on, a.along(Math.min(0.999f, k)), 0, lay * 0.6f - 0.3f + j * 0.06f);
				if (kind == 1) {
					fir(w, b, cells(len), i, lay == 0 ? 0.3f : 0.8f);
				} else {
					// duenner Zweig, daran Blaetter oder Blueten links und rechts
					int cl = cells(len);
					Rig.Img tw = new Rig.Img(3, cl);
					for (int y = 0; y < cl; y++) {
						int x = 1 + Math.round(0.8f * wave(y * 0.35f + i));
						tw.set(x, y, tone(bark, 0.6f - 0.3f * y / cl)).set(y < cl / 3 ? x + 1 : x, y, tone(bark, 0.42f));
					}
					w.rig.plate(b, tw, null, -0.75f, 0, 0, 0.5f, C);
					if (kind == 0) {
						int m = lay == 0 ? 7 : 4;
						for (int q = 0; q <= m; q++) {
							boolean end = q == m;
							float at = 1.2f + (len - 1.4f) * q / m;
							int seed = i * 9 + q, side = q % 2 == 0 ? 1 : -1, size = Math.round(7 + 2 * rnd(seed, 1, 1) + (end ? 2 : 0));
							int[] c = rnd(seed, 2, 7) > 0.84f ? AUTUMN : LEAF;
							Rig.Img im = quill(5, size, 0, LEAFY, k, seed, p -> tone(c, p.side == 0 ? 0.84f : (p.side < 0 ? 0.34f : 0.56f) + 0.2f * p.f + p.n * 0.1f + (Math.floorMod(p.y - Math.abs(p.side), 3) == 0 ? 0.14f : 0) - (p.back == 0 || p.front == 0 ? 0.1f : 0) - 0.16f * (1 - k) * (1 - p.f)));
							Rig.Bone leaf = w.rig.bone(b, 0, at, (q % 3 - 1) * 0.28f, 0, 0, end ? 0 : -side * (54 - 3 * q));
							w.rig.plate(leaf, im, null, -1.25f, 0, 0, 0.1f, C);
							w.moves.add(p -> leaf.rx = 9 * wave(p.t * 0.13f + seed) - 10 * p.lag * p.amp);
						}
					} else {
						for (int q = 0; q * 1.9f < len; q++) {
							int seed = i * 7 + q;
							Rig.Img bl = blossom(seed);
							float off = (rnd(seed, 1, 4) - 0.5f) * 3.4f;
							w.rig.plate(b, bl, null, off - bl.w * C / 2, len - 1.2f - q * 1.9f, (q % 2 == 0 ? 0.5f : -0.5f) + seed % 3 * 0.14f, 0.1f, C);
						}
					}
				}
				int q = i;
				w.moves.add(p -> {
					float turn = on == a.fore ? a.upper.rz + a.fore.rz : a.upper.rz + a.fore.rz + a.hand.rz;
					b.rz = mix(mix(90, 60, k), mix(100, kind == 0 ? -20 : -10, k), Math.min(1, p.fan)) - 90 - turn + 2.4f * wave(p.t * 0.1f + q);
					b.rx = -(6 + 8 * k) * p.lag * p.amp + 2 * wave(p.t * 0.09f + q);
				});
			}
		}
	}

	/** Tannenzweig: Nadeln laufen schraeg nach aussen, oben Schnee, dazwischen Lichter. */
	private static void fir(Wing w, Rig.Bone b, int len, int i, float thick) {
		Rig.Img m = new Rig.Img(13, len + 3);
		int lamp = new int[]{0xFFFF5A4A, 0xFFFFD35A, 0xFF6AD8FF}[i % 3];
		for (int y = 0; y < len; y++) {
			float f = y / (float) len;
			float half = 5.6f * (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.22f + 0.78f * f)), 0.7);
			for (int s = -1; s <= 1; s += 2) {
				for (int d = 1; d <= Math.round(half); d++) {
					int yy = y + d / 2;
					if (y % 2 == 0 || d < half * 0.55f) {
						boolean end = d >= Math.round(half) - 1;
						m.set(6 + s * d, yy, s > 0 && end && rnd(y, d, i) > 0.35f ? 0xFFF2F8FF : tone(PINE, 0.22f + 0.1f * d + (s > 0 ? 0.14f : 0) + (y % 2 == 0 ? 0.12f : -0.1f)));
					}
				}
			}
			m.set(6, y, tone(BARK, 0.6f - 0.4f * f));
		}
		for (int y = 5; y < len - 3; y += 7) {
			int x = 6 + (rnd(y, i, 3) > 0.5f ? 2 : -2);
			m.set(x, y, glow(blend(lamp, 0xFFFFFFFF, 0.5f))).set(x + 1, y, glow(lamp)).set(x, y + 1, glow(lamp)).set(x + 1, y + 1, glow(blend(lamp, 0xFF000000, 0.25f)));
		}
		w.rig.plate(b, m, null, -3.25f, -0.5f, 0, thick, C);
	}

	/** Kirschbluete: fuenf runde Blaetter mit Kerbe, rosa Mitte, gelbe Staubfaeden. */
	static Rig.Img blossom(int i) {
		if (i % 5 == 4) { // Knospe
			Map<Character, Integer> m = Map.of('a', PINK[1], 'b', PINK[3], 'c', PINK[5], 'g', 0xFF5E7A34);
			return Rig.Img.of(m, ".ab.", "abcb", "abba", ".gg.");
		}
		int n = i % 3 == 0 ? 11 : 9;
		Rig.Img m = new Rig.Img(n, n);
		float mid = n / 2f, turn = rnd(i, 1, 1) * 6.3f, big = mid;
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				float dx = x + 0.5f - mid, dy = y + 0.5f - mid, r = (float) Math.sqrt(dx * dx + dy * dy), an = (float) Math.atan2(dy, dx) + turn, leaf = Math.abs((float) Math.cos(an * 2.5f));
				if (r > big * (0.5f + 0.5f * (float) Math.pow(leaf, 0.45)) - (leaf > 0.985f ? 0.9f : 0)) {
					continue;
				}
				if (r < 0.9f) {
					m.set(x, y, 0xFFFFE27A);
				} else {
					m.set(x, y, r < 2.2f && leaf > 0.9f ? 0xFFFFD0A0 : tone(PINK, 0.34f + 0.6f * Math.min(1, r / big) - (leaf < 0.35f ? 0.26f : 0) + (dy < 0 ? 0.07f : -0.05f)));
				}
			}
		}
		return m;
	}

	// ---------- die einzelnen Fluegel ----------

	private static Wing build(String id) {
		Wing w = new Wing();
		switch (id) {
			case "angel" -> bird(w, new Bird(WHITE, soft(WHITE), soft(WHITE), soft(WHITE), soft(WHITE)));
			case "seraph_wings" -> {
				w.drop = -2;
				Look gilt = p -> { // goldene Spitzen mit leuchtendem Saum
					int c = soft(IVORY, GOLD, 0.66f).at(p);
					return p.f > 0.72f && (p.tip == 0 || p.back == 0 && p.f > 0.84f) ? glow(0xFFFFE9A0) : c;
				}, scale = p -> p.tip == 0 ? tone(GOLD, 0.66f) : soft(IVORY).at(p);
				Bird b = new Bird(IVORY, gilt, gilt, soft(IVORY), scale);
				b.size = 0.96f;
				bird(w, b);
				small(w, 4.5f, -0.9f, 1, 20, ROUND, gilt, soft(IVORY), scale, IVORY, 0);
				small(w, -3.5f, -1.3f, 0.86f, -62, ROUND, gilt, soft(IVORY), scale, IVORY, 2);
			}
			case "fallen_wings" -> {
				w.drop = -1;
				Look hurt = p -> { // schwarze Federn, innen glimmt es rot
					float q = cloud(p.x * 0.4f + p.i * 5, p.y * 0.16f, 6);
					return p.f > 0.3f && p.side == 0 && q > 0.42f ? glow(tone(RED, 0.5f + 0.5f * p.f)) : p.f > 0.5f && Math.abs(p.side) == 1 && q > 0.52f ? tone(RED, 0.3f + 0.3f * p.f) : soft(BLACK, RED, 0.9f).at(p);
				};
				Bird b = new Bird(BLACK, hurt, hurt, soft(BLACK), soft(BLACK));
				b.shape = RAGGED;
				b.top = -38;
				b.primes = 8;
				bird(w, b);
				small(w, 5f, -0.9f, 0.95f, 26, RAGGED, hurt, soft(BLACK), soft(BLACK), BLACK, 1);
			}
			case "raven_wings" -> {
				int[] sheen = {0xFF141026, 0xFF241A4A, 0xFF3A2C78, 0xFF3F57A8, 0xFF3F8FB8, 0xFF7FD0D0};
				Look black = p -> { // schillert violett bis blau
					float l = down(p), q = p.side > 0 && p.f > 0.25f ? 0.5f + 0.5f * wave(p.f * 7 + p.k * 4) : 0;
					int c = tone(RAVEN, l * 0.72f);
					return q > 0.35f ? blend(c, tone(sheen, 0.3f + 0.6f * q), 0.62f) : c;
				};
				Bird b = new Bird(RAVEN, black, black, black, p -> tone(RAVEN, down(p) * 0.8f));
				b.shape = POINT;
				b.wide = 2.7f;
				b.curve = 2.2f;
				b.prime = 16;
				b.primeEnd = 15;
				b.top = -36;
				bird(w, b);
			}
			case "dark_wings" -> {
				Look mist = p -> { // loest sich an den Spitzen in violette Funken auf
					float q = cloud(p.x * 0.7f + p.i * 3, p.y * 0.5f, 8), fade = Math.max(0, (p.f - 0.5f) / 0.5f);
					if (q < fade * 0.72f && p.n < 0.3f) {
						return 0;
					}
					return fade > 0.12f && q < fade * 0.72f + 0.16f ? glow(tone(DARK, 1)) : tone(DARK, down(p) * (0.8f - 0.3f * p.f));
				};
				Bird b = new Bird(DARK, mist, mist, p -> tone(DARK, down(p) * 0.86f), p -> tone(DARK, down(p)));
				b.shape = RAGGED;
				b.wide = 3.6f;
				b.prime = 16;
				bird(w, b);
			}
			case "celestial_wings" -> {
				int[] nebula = {0xFF2A1458, 0xFF5A2490, 0xFF9A3CB4, 0xFFD868C0, 0xFFFFB0D8};
				Look stars = p -> {
					float q = cloud(p.x * 0.35f + p.i * 1.7f, p.y * 0.12f, 12), l = 0.1f + 0.5f * p.f + 0.2f * p.k + (p.back == 0 ? -0.12f : p.front == 0 ? 0.16f : 0);
					if (p.n > 0.475f && p.f > 0.2f) {
						return glow(0xFFFFFFFF);
					}
					if (p.n < -0.478f) {
						return glow(0xFF9AD0FF);
					}
					int c = tone(NIGHT, l + p.n * 0.05f);
					return q > 0.55f && p.f > 0.25f ? blend(c, tone(nebula, l + (q - 0.55f) * 1.4f), Math.min(0.8f, (q - 0.5f) * 3)) : p.side == 0 ? tone(NIGHT, l + 0.16f) : c;
				};
				Look gold = p -> p.tip == 0 || p.back == 0 && p.f > 0.7f ? tone(GOLD, 0.7f) : tone(NIGHT, down(p) * 0.8f);
				Bird b = new Bird(GOLD, stars, stars, gold, gold);
				b.curve = 2;
				bird(w, b);
			}
			case "aurora_wings" -> {
				int[] a = {0xFF0A2A3A, 0xFF0F4A55, 0xFF14756F, 0xFF23A98A, 0xFF58D9A0, 0xFF9CF2BE, 0xFFE0FFE8}, v = {0xFF2A1650, 0xFF4A257F, 0xFF7438AE, 0xFFA854D2, 0xFFD97FEA, 0xFFF4B0F4, 0xFFFFE2FC};
				Look north = p -> { // Lichtvorhaenge: senkrechte Streifen, Gruen wird Violett
					float band = 0.5f + 0.5f * wave(p.c * 5 + p.i * 1.3f + p.f * 2), m = p.f * 1.05f + 0.16f * wave(p.k * 6) + p.n * 0.16f, l = 0.26f + 0.34f * p.f + 0.26f * band + (p.back == 0 ? -0.12f : 0);
					float q = Math.max(0, Math.min(1, (m - 0.5f) / 0.24f));
					int c = blend(tone(a, l), tone(v, l), Math.round(q * 4) / 4f);
					return p.f > 0.3f && l > 0.5f ? glow(c) : c;
				};
				Bird b = new Bird(a, north, north, soft(a), soft(a));
				b.shape = POINT;
				b.curve = 2.4f;
				b.prime = 16.5f;
				b.primeEnd = 15;
				bird(w, b);
			}
			case "phoenix" -> {
				Look hot = p -> {
					float q = cloud(p.x * 0.5f + p.i * 4, p.y * 0.22f, 5), l = 0.3f + 0.56f * p.f + (q - 0.5f) * 0.3f + (p.side == 0 ? 0.14f : 0) + (p.back == 0 ? -0.16f : 0) + (p.f > 0.86f ? -0.2f : 0);
					return l > 0.62f ? glow(tone(FIRE, l)) : tone(FIRE, l);
				};
				Look ember = p -> tone(FIRE, down(p) * 0.66f + (p.tip < 2 ? 0.14f : 0));
				Bird b = new Bird(FIRE, hot, hot, ember, ember);
				b.shape = FLAME;
				b.wide = 3.8f;
				b.curve = 2.6f;
				b.prime = 17;
				b.primeEnd = 15;
				b.belly = 1.6f;
				b.top = -38;
				bird(w, b);
			}
			case "dragon" -> skin(w, 0.96f, new int[]{0xFF0D0814, 0xFF170F22, 0xFF241936, 0xFF35264C, 0xFF4A3766, 0xFF654F85, 0xFF8A74A8}, hide(ENDER, ENDER, false), new float[]{-20, 12, 44, 74, 104}, new float[]{46, 58, 70, 82, 96}, new float[]{20, 21, 20, 18, 15}, 3.6f, false, 0xFFB9A2D8, true);
			case "bat" -> skin(w, 0.86f, new int[]{0xFF0C0A0C, 0xFF171215, 0xFF241B1F, 0xFF33272B, 0xFF46363A, 0xFF5C4A4D, 0xFF7A6667}, hide(BLOOD, BLOOD, false), new float[]{-12, 24, 58, 90, 112}, new float[]{46, 58, 70, 82, 96},
					new float[]{21, 21, 19, 16, 13}, 4.8f, false, 0xFFC9B6A4, false);
			case "soul_wings" -> skin(w, 0.94f, new int[]{0xFF2A2C22, 0xFF44463A, 0xFF66685A, 0xFF8A8C7B, 0xFFACAE9B, 0xFFCCCDBB, 0xFFE9E8D8}, hide(TEAL, new int[]{0xFF12707A, 0xFF2AD3D0, 0xFF4FEAE2, 0xFF8FFBF0, 0xFFD6FFFA}, true),
					new float[]{-34, 2, 36, 68, 102}, new float[]{44, 56, 70, 82, 96}, new float[]{21, 22, 20, 18, 15}, 3, true, 0xFFD8D6C2, true);
			case "fire_wings" -> blades(w, 1.06f, new int[]{0xFF120A10, 0xFF1D0F18, 0xFF2C1420, 0xFF421A26, 0xFF5E2430, 0xFF7E343A, 0xFFA65048}, burn(EMBER, 1.25f, 0.62f), burn(EMBER, 1.4f, 0.6f), RAGGED, TORN, 4.2f, 2, 0.3f);
			case "ice_wings" -> blades(w, 1.06f, ICE, gem(ICE, 0.96f), gem(ICE, 0.88f), BLADE, TORN, 3.2f, 1.6f, 0.4f);
			case "crystal" -> blades(w, 0.94f, AMETHYST, gem(AMETHYST, 0.95f), gem(AMETHYST, 0.84f), SHARD, SHARDS, 4, 0, 0.9f);
			case "glass_wings" -> blades(w, 0.96f, GLASS, p -> {
				int c = gem(GLASS, 2).at(p);
				return p.back > 0 && p.front > 0 && p.tip > 1 && p.f > 0.06f ? clear(c, p.side == 0 ? 0xC8 : (p.x + p.y) % 9 < 2 ? 0xD0 : 0x84) : c;
			}, gem(GLASS, 2), SHARD, SHARDS, 4, 0, 0.5f);
			case "obsidian_wings" -> blades(w, 0.98f, OBSIDIAN, p -> { // Lava in feinen Rissen
				float crack = (float) Math.abs(p.c * (p.w - 1) - (p.w - 1) * (0.5f + 0.34f * (float) Math.sin(p.f * 9 + p.i * 2)));
				return p.f > 0.14f && p.f < 0.94f && crack < 0.5f ? glow(blend(0xFFD8401A, 0xFFFFC05A, p.f)) : p.f > 0.14f && p.f < 0.94f && crack < 1.3f ? 0xFF5A1A1E : gem(OBSIDIAN, 2).at(p);
			}, gem(OBSIDIAN, 2), SHARD, SHARDS, 4, 0, 0.9f);
			case "mecha" -> mecha(w);
			case "forest_wings" -> plant(w, 0);
			case "fir_wings" -> plant(w, 1);
			case "sakura_wings" -> plant(w, 2);
			case "blue_morpho" -> {
				int[] c = {0xFF0A1236, 0xFF10286A, 0xFF1550B4, 0xFF1E7BE0, 0xFF3FA8F8, 0xFF86D2FF, 0xFFD2F2FF};
				flutter(w, MORPHO_TOP, MORPHO_LOW, 21, 19, 6, 17, 4, 15, 9, 0.5f, 0.35f, (r, an, edge, d, n, low) -> {
					float rim = low ? 2.6f : 2 + 2.4f * (1 - an), v = vein(an, d, low ? 106 : 84, 0.12f, 0.3f, 0.48f, 0.66f, 0.85f);
					if (edge < rim + n * 0.7f) {
						float dot = an * (low ? 10 : 9), q = dot - (float) Math.floor(dot) - 0.5f;
						return edge > 0.7f && edge < 1.9f && Math.abs(q) < 0.22f ? 0xFFEAF7FF : low && edge > 1.9f && edge < 2.4f && Math.abs(q) < 0.3f ? 0xFFE07A4A : tone(c, edge < 0.5f ? 0.14f : 0.03f);
					}
					if (v < 0.25f || !low && an < 0.05f) {
						return tone(c, 0.12f);
					}
					float l = 0.94f - Math.abs(r - 0.46f) * 1.1f + n * 0.07f - (v < 0.8f ? 0.1f : 0) + 0.06f * wave(d * 2.4f);
					return l > 0.74f ? glow(tone(c, l)) : tone(c, l);
				});
			}
			case "butterfly" -> {
				int[] c = {0xFF6B2408, 0xFF97380A, 0xFFC4550E, 0xFFE67A18, 0xFFF79E30, 0xFFFFC35C, 0xFFFFE39C};
				flutter(w, MONARCH_TOP, MONARCH_LOW, 21, 18, 6, 16, 4, 14, 9, 0.5f, 0.35f, (r, an, edge, d, n, low) -> {
					float rim = low ? 2.7f : 2.4f + 3.4f * Math.max(0, 0.5f - an), v = vein(an, d, low ? 106 : 80, 0.14f, 0.32f, 0.5f, 0.68f, 0.86f);
					if (edge < rim + n * 0.5f) {
						float dot = an * 13, q = Math.abs(dot - (float) Math.floor(dot) - 0.5f);
						boolean one = edge > 0.5f && edge < 1.2f && q < 0.26f, two = edge > 1.7f && edge < 2.3f && q > 0.3f, big = !low && edge > 2.9f && edge < 4 && q < 0.3f && an < 0.34f;
						return one || two ? 0xFFF6EFE2 : big ? 0xFFFFC35C : 0xFF1A1114;
					}
					if (v < 0.34f || !low && an < 0.06f) {
						return 0xFF22120F;
					}
					return tone(c, 0.26f + 0.58f * r + n * 0.07f - (v < 0.9f ? 0.14f : 0));
				});
			}
			case "sun_wings" -> {
				int[] c = {0xFF7A4A24, 0xFFAE7438, 0xFFD6A25A, 0xFFEFC98A, 0xFFF9E2B8, 0xFFFFF2DA, 0xFFFFFCF2}, o = {0xFFA8481A, 0xFFCF6A22, 0xFFEC9034, 0xFFFBB354, 0xFFFFD07E};
				flutter(w, SUN_TOP, SUN_LOW, 19, 21, 6, 15, 4, 18, 8, 0.4f, 0.35f, (r, an, edge, d, n, low) -> {
					if (edge < 0.6f) {
						return tone(c, 0.12f);
					}
					if (edge < 1.1f) {
						return tone(o, 0.7f);
					}
					if (edge < 1.7f) {
						return tone(c, 0.34f + n * 0.1f);
					}
					float v = vein(an, d, low ? 108 : 90, 0.18f, 0.36f, 0.54f, 0.72f, 0.88f);
					if (v < 0.25f) {
						return tone(c, 0.3f);
					}
					// Augenflecken: gluehende Ringe zwischen den Adern
					float cell = (an + 0.0f) / 0.18f, q = cell - (float) Math.floor(cell) - 0.5f, e = (float) Math.hypot(q * 0.18f * Math.toRadians(95) * d, (r - 0.62f) * d * 0.9f);
					if (e < 0.7f) {
						return glow(0xFFFFF0B0);
					}
					if (e < 1.3f) {
						return tone(o, 0.9f);
					}
					if (e < 1.9f) {
						return tone(o, 0.2f);
					}
					return tone(c, 0.98f - 0.4f * r + n * 0.06f - (v < 0.8f ? 0.1f : 0));
				});
			}
			case "fairy_wings" -> {
				int[] c = {0xFF7C5AC8, 0xFF9C7CE6, 0xFFBE9EF6, 0xFFDDC2FF, 0xFFF2DEFF, 0xFFFFF2FF}, g = {0xFF4FB6D8, 0xFF76D2E8, 0xFFA2E8F2, 0xFFCDF6FA, 0xFFEFFFFF};
				flutter(w, FAIRY_TOP, FAIRY_LOW, 21, 19, 2, 17, 1, 13, 5, 0.25f, 0.1f, (r, an, edge, d, n, low) -> {
					if (edge < 0.5f) {
						return glow(tone(c, 0.9f + n * 0.2f));
					}
					// Zellen wie bei einer Libelle
					float v = vein(an, d, low ? 76 : 64, 0.2f, 0.4f, 0.6f, 0.8f), ring = d * 0.42f + (float) Math.floor(an * 5) * 0.5f, q = ring - (float) Math.floor(ring);
					if (v < 0.25f || q < 0.11f && r > 0.25f) {
						return glow(tone(c, 0.66f + 0.2f * r));
					}
					int k = blend(tone(g, 0.3f + 0.5f * r), tone(c, 0.3f + 0.5f * r), Math.round(Math.max(0, Math.min(1, (r - 0.35f) * 2)) * 4) / 4f);
					return n > 0.48f ? glow(0xFFFFFFFF) : clear(k, edge < 1.2f ? 0xB0 : 0x80);
				});
			}
			default -> {
				return null;
			}
		}
		w.rig.done();
		return w;
	}
}
