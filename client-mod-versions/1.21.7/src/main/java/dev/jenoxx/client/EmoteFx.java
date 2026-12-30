package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;

/** Requisiten und Effekte zu den Emotes (Herzen, Konfetti, Traenen, Gitarre, Springseil, Raketenflammen ...). */
final class EmoteFx {
	private static final float PX = 1f / 16f;
	private static final String[] HEART = {".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."};
	private static final String[] NOTE = {"..XX.", "..X.X", "..X..", "XXX..", "XXX.."};
	private static final String[] NOTES = {".XXXXX", ".X...X", ".X...X", "XX..XX", "XX..XX"};
	private static final String[] ZED = {"XXXX", "..X.", ".X..", "XXXX"};
	private static final int[] PARTY = {0xFFFFFFFF, 0xFFFFC24D, 0xFFFF5F7A, 0xFF5FB8FF, 0xFF6BE3A2, 0xFFB48CFF};

	private EmoteFx() {}

	private static float s(double x) {
		return (float) Math.sin(x);
	}

	private static float c(double x) {
		return (float) Math.cos(x);
	}

	private static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	private static float in01(float x) {
		return Math.max(0, Math.min(1, x));
	}

	/** Vom Cosmetics-Layer fuer jeden Spieler aufgerufen (auch ohne Cosmetics). */
	static void render(int entityId, PoseStack pose, Cosmetics.Sink sink, ModelPart root, ModelPart head, ModelPart body,
					   ModelPart rightArm, ModelPart leftArm, int light) {
		if (PreviewExport.exporting) {
			return;
		}
		Emotes.View v = Emotes.view(entityId);
		// ohne Effekte bleiben nur die Sachen, ohne die ein Emote keinen Sinn ergibt (Bank, Thron, Amboss)
		if (v == null || !Settings.CO_EMOTE_FX.bool() && !Bench.isBench(v.id()) && !v.id().equals("throne") && !v.id().equals("anvil")) {
			return;
		}
		String id = v.id();
		float t = v.ticks(), w = v.weight();
		pose.pushPose();
		if (root != null) {
			root.translateAndRotate(pose);
		}
		if (EmoteProps.draw(entityId, id, t, w, pose, sink, rightArm, leftArm, light)) {
			pose.popPose();
			return;
		}
		switch (id) {
			case "clap" -> {
				float hit = (float) Math.pow(0.5f - 0.5f * s(t * 0.9), 3);
				Cosmetics.Mesh m = new Cosmetics.Mesh(light);
				for (int i = 0; i < 6 && hit > 0.2f; i++) {
					double a = i * Math.PI / 3 + (int) (t * 0.9 / (Math.PI * 2));
					float r = 1.5f + 3.4f * (1 - hit);
					m.dot(c(a) * r, 4 + s(a) * r, -10.5f, 0.32f * hit, Cosmetics.alpha(0xFFFFE9A8, hit * w), true);
				}
				m.submit(sink, pose);
			}
			case "heart", "duo_hug_a", "duo_hug_b", "hug" -> rising(pose, sink, HEART, t, w, 5, 0xFFFF5F7A, 0xFFFF9DB0, 0.62f);
			case "sleepy" -> rising(pose, sink, ZED, t * 0.6f, w, 3, 0xFFEFF3FB, 0xFFB9C6E4, 0.72f);
			case "dance", "groove", "shuffle", "bounce", "twist", "routine", "l_dance", "hype", "floss", "moonwalk" ->
					rising(pose, sink, null, t, w, 4, 0xFFFFFFFF, 0xFFC3D2F2, 0.6f);
			case "cry" -> tears(pose, sink, head, t, w);
			case "cheer", "victory", "celebrate" -> confetti(pose, sink, t % 60, w, 26, 0);
			case "confetti" -> confetti(pose, sink, t - 13, w, 64, 1);
			case "disco" -> disco(pose, sink, t, w, light);
			case "meditate" -> meditate(pose, sink, t, w, light);
			case "rocket" -> rocket(pose, sink, body, t, w);
			case "superhero" -> shock(pose, sink, t - 17, w);
			case "backflip" -> shock(pose, sink, (t - 31) * 1.3f, w * 0.6f);
			case "frontflip" -> shock(pose, sink, (t - 30) * 1.3f, w * 0.6f);
			case "jump_rope" -> rope(pose, sink, rightArm, leftArm, t, w, light);
			case "air_guitar", "guitar_solo" -> guitar(pose, sink, body, t, w, light);
			case "dj" -> deck(pose, sink, t, w, light);
			case "conductor" -> {
				pose.pushPose();
				rightArm.translateAndRotate(pose);
				Cosmetics.Mesh m = new Cosmetics.Mesh(light);
				m.add(-1.3f, 9.4f, -5f * w, -0.8f, 9.9f, 0.6f, 0xFFF6F3EA);
				m.add(-1.45f, 9.25f, -0.3f, -0.65f, 10.05f, 1.2f, 0xFF3A2418);
				m.submit(sink, pose);
				pose.popPose();
			}
			case "windmill", "spin", "pirouette" -> swirl(pose, sink, t, w);
			case "dodge" -> dodge(pose, sink, t, w);
			case "flex" -> {
				Soft m = new Soft(light);
				for (int i = 0; i < 4; i++) {
					float life = (t * 0.045f + i * 0.25f) % 1f;
					int g = (int) (t * 0.045f + i * 0.25f);
					star(m, (i % 2 == 0 ? -1 : 1) * (9 + rnd(g * 5 + i) * 4), -5 + rnd(g * 7 + i) * 9, -2, 1.7f * s(life * Math.PI) * w, 0xFFFFFFFF);
				}
				m.submit(sink, pose);
			}
			default -> { }
		}
		pose.popPose();
	}

	/** Kleines Pixelbild, das in der Luft steht und sich leicht dreht. */
	static String[] note(int i) {
		return i % 2 == 0 ? NOTE : NOTES;
	}

	static void glyph(PoseStack pose, Cosmetics.Sink sink, String[] rows, float x, float y, float z, float px, float yaw, float roll, int col) {
		pose.pushPose();
		pose.translate(x * PX, y * PX, z * PX);
		pose.mulPose(Axis.YP.rotationDegrees(yaw));
		pose.mulPose(Axis.ZP.rotationDegrees(roll));
		Cosmetics.Mesh m = new Cosmetics.Mesh(Cosmetics.FULL_BRIGHT);
		float ox = rows[0].length() / 2f, oy = rows.length / 2f;
		for (int r = 0; r < rows.length; r++) {
			int from = -1;
			for (int i = 0; i <= rows[r].length(); i++) {
				boolean on = i < rows[r].length() && rows[r].charAt(i) == 'X';
				if (on && from < 0) {
					from = i;
				} else if (!on && from >= 0) {
					m.add((from - ox) * px, (r - oy) * px, -px * 0.6f, (i - ox) * px, (r + 1 - oy) * px, px * 0.6f, col);
					from = -1;
				}
			}
		}
		m.submit(sink, pose);
		pose.popPose();
	}

	/** Zeichen steigen neben dem Kopf auf, wachsen auf und verblassen. rows = null: Musiknoten. */
	private static void rising(PoseStack pose, Cosmetics.Sink sink, String[] rows, float t, float w, int n, int c0, int c1, float px) {
		for (int i = 0; i < n; i++) {
			float pr = t * 0.022f + i / (float) n;
			float life = pr % 1f;
			int gen = (int) pr * 7 + i;
			float side = i % 2 == 0 ? 1 : -1;
			float x = side * (5.5f + rnd(gen) * 4.5f) + s(t * 0.09 + i * 2) * 1.4f;
			float y = -5 - life * 17;
			float z = -2 + (rnd(gen + 31) - 0.5f) * 7;
			float size = px * in01(life * 5) * (0.8f + 0.4f * rnd(gen + 3));
			float a = in01((1 - life) * 2.4f) * w;
			String[] g = rows != null ? rows : gen % 2 == 0 ? NOTE : NOTES;
			glyph(pose, sink, g, x, y, z, size, 22 * s(t * 0.06 + i), 12 * s(t * 0.1 + i * 1.7), Cosmetics.alpha(i % 2 == 0 ? c0 : c1, a));
		}
	}

	private static void tears(PoseStack pose, Cosmetics.Sink sink, ModelPart head, float t, float w) {
		pose.pushPose();
		head.translateAndRotate(pose);
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 6; i++) {
			float life = (t * 0.055f + i / 6f) % 1f;
			float side = i % 2 == 0 ? 1 : -1;
			float f = life * life;
			float r = 0.42f * in01(life * 6) * in01((1 - life) * 4) * w;
			m.ball(side * (2 + life * 2.4f), -3 + f * 15 - life * 2, -4.5f - life * 1.8f, r, r * 1.5f, r, 7, 5, true, (u, q) -> Cosmetics.mix(0xD0E6F6FF, 0xD05FB8FF, q));
		}
		m.submit(sink, pose);
		pose.popPose();
	}

	/** Konfetti mit Flugbahn: hochgeschossen, dann trudelnd zu Boden. */
	static void confetti(PoseStack pose, Cosmetics.Sink sink, float t, float w, int n, int burst) {
		if (t < 0) {
			return;
		}
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < n; i++) {
			float tt = t - (burst == 1 ? 0 : rnd(i + 77) * 14);
			if (tt < 0) {
				continue;
			}
			double a = rnd(i) * Math.PI * 2;
			float v = (burst == 1 ? 1.25f : 0.7f) * (0.35f + rnd(i + 200));
			float drag = (1 - (float) Math.exp(-tt * 0.075f)) / 0.075f; // Luft bremst die Schnipsel
			float x = c(a) * v * drag + s(tt * 0.13 + i) * 1.1f, z = s(a) * v * drag + c(tt * 0.11 + i) * 1.1f;
			float y = -11 - (burst == 1 ? 3.3f : 2.2f) * (0.6f + 0.5f * rnd(i + 90)) * drag + 0.36f * tt * 1.5f + 0.012f * tt * tt;
			if (y > 23.7f) {
				y = 23.7f; // liegt am Boden
			}
			double spin = tt * (0.25 + rnd(i + 5) * 0.35) * (y >= 23.7f ? 0 : 1) + i, tilt = tt * 0.21 * (y >= 23.7f ? 0 : 1) + i * 2;
			float ux = c(spin) * 0.75f, uz = s(spin) * 0.75f, vy = y >= 23.7f ? 0 : c(tilt) * 0.5f, vx = -s(spin) * 0.5f, vz = c(spin) * 0.5f;
			int col = Cosmetics.alpha(PARTY[i % PARTY.length], w * in01((52 - tt) / 12f));
			m.quad(new float[]{x - ux - vx, y - vy, z - uz - vz}, new float[]{x + ux - vx, y - vy, z + uz - vz},
					new float[]{x + ux + vx, y + vy, z + uz + vz}, new float[]{x - ux + vx, y + vy, z - uz + vz}, col, col, col, col, true);
		}
		m.submit(sink, pose);
	}

	private static void disco(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		Soft m = new Soft(light);
		float y = -22 - 12 * (1 - w), spin = t * 0.012f;
		m.tube(new float[]{0, y - 9, 0, 0, y - 3, 0}, new float[]{0.12f, 0.12f}, new int[]{0xFFB9BEC9, 0xFFB9BEC9}, 4, false);
		m.ball(0, y, 0, 3.6f, 3.6f, 3.6f, 14, 9, true, (u, q) -> {
			int k = (int) (u * 13.99f) * 31 + (int) (q * 8.99f) * 17;
			float sh = 0.5f + 0.5f * s(t * 0.25 + k * 1.7);
			return Cosmetics.mix(0xFF6F7788, 0xFFFFFFFF, sh * sh);
		});
		for (int i = 0; i < 14; i++) { // Lichtpunkte wandern ueber den Boden
			double a = spin * 6 + i * 2.4;
			float r = 6 + (i * 5 % 17), sz = 0.9f + 0.3f * (i % 3);
			float x = c(a) * r, z = s(a) * r;
			int col = Cosmetics.alpha(PARTY[i % PARTY.length], 0.55f * w);
			m.quad(new float[]{x - sz, 23.8f, z - sz}, new float[]{x + sz, 23.8f, z - sz}, new float[]{x + sz, 23.8f, z + sz}, new float[]{x - sz, 23.8f, z + sz},
					col, col, col, col, true);
		}
		m.submit(sink, pose);
	}

	/** Ring auf dem Boden (Radius r, Breite b), aussen durchsichtig. */
	private static void floorRing(Soft m, float r, float b, float y, int col) {
		int n = 40;
		int out = col & 0xFFFFFF;
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / n, d = (i + 1) * Math.PI * 2 / n;
			m.quad(new float[]{c(a) * r, y, s(a) * r}, new float[]{c(d) * r, y, s(d) * r}, new float[]{c(d) * (r + b), y, s(d) * (r + b)},
					new float[]{c(a) * (r + b), y, s(a) * (r + b)}, col, col, out, out, true);
		}
	}

	private static void meditate(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		float up = in01((t - 10) / 30f) * w;
		Soft m = new Soft(light);
		float pulse = 0.5f + 0.5f * s(t * 0.07);
		floorRing(m, 9 + pulse, 2.2f, 23.7f, Cosmetics.alpha(0xFFFFFFFF, 0.75f * up));
		floorRing(m, 9 + pulse, -4f, 23.7f, Cosmetics.alpha(0xFFFFFFFF, 0.3f * up));
		for (int i = 0; i < 7; i++) {
			double a = t * 0.03 + i * Math.PI * 2 / 7;
			float r = 13.5f, y = 24 - up * (11 + 4 * s(t * 0.05 + i * 1.9)), sz = 0.9f + 0.5f * rnd(i);
			int g = 0x60 + (int) (rnd(i + 9) * 50);
			int col = 0xFF000000 | g << 16 | g << 8 | (g + 8);
			m.ball(c(a) * r, y, s(a) * r, sz, sz * 0.8f, sz * 1.1f, 5, 4, false, (u, q) -> Cosmetics.mix(Cosmetics.mix(col, 0xFFFFFFFF, 0.35f), col, q * 1.6f));
		}
		for (int i = 0; i < 10; i++) {
			float life = (t * 0.018f + rnd(i)) % 1f;
			double a = rnd(i + 40) * 6.28;
			float sz = 0.24f * s(life * Math.PI) * up;
			m.ball(c(a) * 9, 23 - life * 26, s(a) * 9, sz, sz, sz, 5, 3, true, (u, q) -> 0xE6FFFFFF);
		}
		m.submit(sink, pose);
	}

	private static void rocket(PoseStack pose, Cosmetics.Sink sink, ModelPart body, float t, float w) {
		if (t < 6 || t > 70) {
			return;
		}
		float burn = in01((t - 6) / 10f) * (t > 58 ? in01((70 - t) / 12f) : 1) * w;
		pose.pushPose();
		body.translateAndRotate(pose);
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int k = -1; k <= 1; k += 2) {
			int n = 7;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			float len = (9 + 3 * s(t * 1.7 + k)) * burn;
			for (int i = 0; i < n; i++) {
				float f = i / (float) (n - 1);
				p[i * 3] = k * 2f + s(t * 1.3 + i) * 0.35f * f;
				p[i * 3 + 1] = 24 + f * len;
				p[i * 3 + 2] = c(t * 1.1 + i) * 0.35f * f;
				r[i] = (1.7f * (1 - f) + 0.05f) * burn;
				col[i] = f < 0.35f ? Cosmetics.mix(0xFFFFFFFF, 0xFFFFD45A, f * 2.8f) : Cosmetics.mix(0xF0FFD45A, 0x40FF5A2A, (f - 0.35f) * 1.6f);
			}
			m.tube(p, r, col, 8, true);
		}
		for (int i = 0; i < 12; i++) { // Rauch
			float life = (t * 0.05f + rnd(i)) % 1f;
			double a = rnd(i + 11) * 6.28;
			float sz = (0.6f + life * 1.9f) * burn;
			m.ball(c(a) * (1 + life * 5), 26 + life * 15, s(a) * (1 + life * 5), sz, sz, sz, 7, 5, false,
					(u, q) -> Cosmetics.alpha(0xFFDADDE4, 0.4f * (1 - life) * burn));
		}
		m.submit(sink, pose);
		pose.popPose();
	}

	/** Druckwelle am Boden beim Landen. */
	private static void shock(PoseStack pose, Cosmetics.Sink sink, float t, float w) {
		if (t < 0 || t > 16) {
			return;
		}
		float f = t / 16f, e = 1 - (1 - f) * (1 - f), a = (1 - f) * w;
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		floorRing(m, 3 + e * 19, 3, 23.6f, Cosmetics.alpha(0xFFFFFFFF, 0.85f * a));
		floorRing(m, 1 + e * 11, 2, 23.6f, Cosmetics.alpha(0xFFDDE6F8, 0.5f * a));
		for (int i = 0; i < 14; i++) {
			double an = i * 0.449 + rnd(i);
			float r = 3 + e * (9 + rnd(i + 3) * 10), y = 23.4f - s(f * Math.PI) * (2 + rnd(i + 8) * 5), sz = 0.5f * (1 - f) * w;
			m.ball(c(an) * r, y, s(an) * r, sz, sz, sz, 5, 4, false, (u, q) -> 0xFFC9CCD6);
		}
		m.submit(sink, pose);
	}

	/** Seil zwischen den Haenden: Bogen dreht sich ueber den Kopf und unter den Fuessen durch. */
	private static void rope(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, float t, float w, int light) {
		org.joml.Vector3f a = hand(rightArm, -1), b = hand(leftArm, 1);
		double turn = t * Emotes.ROPE;
		int n = 23;
		float[] p = new float[n * 3], r = new float[n];
		int[] col = new int[n];
		for (int i = 0; i < n; i++) {
			float f = i / (float) (n - 1), bow = (float) Math.pow(s(f * Math.PI), 0.62);
			float wide = (float) (Math.sin(f * Math.PI * 2) * -2.6);
			p[i * 3] = a.x + (b.x - a.x) * f + wide * -1;
			p[i * 3 + 1] = a.y + (b.y - a.y) * f + c(turn) * 15.5f * bow * w;
			p[i * 3 + 2] = a.z + (b.z - a.z) * f - s(turn) * 14f * bow * w;
			r[i] = i < 1 || i == n - 1 ? 0.5f : 0.26f;
			col[i] = i < 2 || i > n - 3 ? 0xFF17171C : i % 4 < 2 ? 0xFFF7F8FB : 0xFFD8DBE4;
		}
		Soft m = new Soft(light);
		m.tube(p, r, col, 6, false);
		m.submit(sink, pose);
	}

	/** Lage der Hand im Modell. */
	private static org.joml.Vector3f hand(ModelPart arm, int side) {
		org.joml.Vector3f h = new org.joml.Vector3f(side, 9.5f, 0);
		new org.joml.Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(h);
		return h.add(arm.x, arm.y, arm.z);
	}

	private static void guitar(PoseStack pose, Cosmetics.Sink sink, ModelPart body, float t, float w, int light) {
		pose.pushPose();
		body.translateAndRotate(pose);
		pose.translate(-1.2f * PX, 8.6f * PX, -3.6f * PX);
		pose.mulPose(Axis.ZP.rotationDegrees(-22));
		pose.scale(w, w, w);
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		int blk = 0xFF17171C, wht = 0xFFF5F6FA, wood = 0xFF4A2F1E;
		m.add(-4.6f, -2.2f, -0.6f, 1.6f, 2.4f, 0.6f, blk);
		m.add(-5.2f, -1.4f, -0.6f, -4.6f, 1.8f, 0.6f, blk);
		m.add(1.2f, -3.2f, -0.55f, 3.2f, -1.2f, 0.55f, blk);
		m.add(1.2f, 1.2f, -0.55f, 2.8f, 2.8f, 0.55f, blk);
		m.add(-3.9f, -1.3f, -0.72f, 1.4f, 1.7f, -0.6f, wht);
		m.add(1.2f, -0.6f, -0.5f, 13f, 0.7f, 0.3f, wood);
		m.add(13f, -1.1f, -0.5f, 15.6f, 1.1f, 0.3f, blk);
		for (int i = 0; i < 7; i++) {
			m.add(3.2f + i * 1.4f, -0.6f, -0.56f, 3.35f + i * 1.4f, 0.7f, -0.5f, 0xFFC9CDD6);
		}
		m.add(-2.9f, -0.7f, -0.86f, -2.3f, 0.9f, -0.7f, blk);
		m.add(-0.9f, -0.7f, -0.86f, -0.3f, 0.9f, -0.7f, blk);
		for (int i = 0; i < 4; i++) { // Saiten zittern beim Anschlag
			float y = -0.42f + i * 0.3f + 0.06f * s(t * 5 + i * 2);
			m.glow(-3.2f, y, -0.95f, 13.2f, y + 0.07f, -0.88f, 0xFFFFFFFF);
		}
		m.submit(sink, pose);
		pose.popPose();
		rising(pose, sink, null, t * 1.3f, w, 4, 0xFFFFFFFF, 0xFFC3D2F2, 0.6f);
	}

	private static void deck(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		pose.pushPose();
		pose.translate(0, (24 - 13.4f * w) * PX, -9.5f * PX);
		Cosmetics.Mesh b = new Cosmetics.Mesh(light);
		b.add(-9.5f, 0, -3.4f, 9.5f, 1.6f, 3.4f, 0xFF17171C);
		b.add(-9.7f, -0.15f, -3.6f, 9.7f, 0.1f, 3.6f, 0xFF2A2A32);
		b.add(-8.4f, 1.6f, -2.6f, -7.6f, 13.4f, 2.6f, 0xFF24242B);
		b.add(7.6f, 1.6f, -2.6f, 8.4f, 13.4f, 2.6f, 0xFF24242B);
		for (int i = 0; i < 9; i++) { // Pegel nach vorn
			float h = 1 + 5.5f * Math.abs(s(t * (0.31 + i * 0.037) + i * 1.9));
			b.glow(-7 + i * 1.62f, 12 - h, -3.2f, -5.9f + i * 1.62f, 12, -2.9f, Cosmetics.mix(0xFF8FA6D6, 0xFFFFFFFF, h / 6.5f));
		}
		for (int i = 0; i < 3; i++) {
			float k = 1.2f * s(t * 0.11 + i * 2);
			b.add(-1.4f + i * 1.2f, -0.5f, -0.4f + k, -0.9f + i * 1.2f, -0.1f, 0.4f + k, 0xFFF1F3F7);
		}
		b.submit(sink, pose);
		Soft m = new Soft(light);
		for (int k = -1; k <= 1; k += 2) {
			double turn = k < 0 ? t * 0.2 : s(t * 0.4) * 1.6; // links laeuft, rechts wird gescratcht
			m.ball(k * 5.4f, -0.35f, 0, 2.7f, 0.25f, 2.7f, 20, 4, false, (u, q) -> {
				double a = u * Math.PI * 2 - turn;
				float sh = (float) Math.pow(Math.abs(Math.cos(a)), 14);
				return Cosmetics.mix(0xFF0E0E12, 0xFF8D93A3, sh);
			});
			m.ball(k * 5.4f, -0.55f, 0, 0.9f, 0.16f, 0.9f, 10, 3, true, (u, q) -> 0xFFFFFFFF);
		}
		m.submit(sink, pose);
		pose.popPose();
		rising(pose, sink, null, t * 1.2f, w, 5, 0xFFFFFFFF, 0xFFC3D2F2, 0.6f);
	}

	/** Windstreifen um den drehenden Spieler. */
	private static void swirl(PoseStack pose, Cosmetics.Sink sink, float t, float w) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int k = 0; k < 4; k++) {
			int n = 14;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			for (int i = 0; i < n; i++) {
				float f = i / (float) (n - 1);
				double a = -t * 0.42 + k * Math.PI / 2 + f * 1.7;
				float rad = 10 + k * 1.3f;
				p[i * 3] = c(a) * rad;
				p[i * 3 + 1] = 22.5f - k * 5 - 1.5f * f;
				p[i * 3 + 2] = s(a) * rad;
				r[i] = 0.22f * s(f * Math.PI) + 0.01f;
				col[i] = Cosmetics.alpha(0xFFFFFFFF, 0.65f * w * s(f * Math.PI));
			}
			m.tube(p, r, col, 5, true);
		}
		m.submit(sink, pose);
	}

	/** Geschosse in Zeitlupe mit Druckwellen. */
	private static void dodge(PoseStack pose, Cosmetics.Sink sink, float t, float w) {
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 3; i++) {
			float z = -26 + (t - 8 - i * 9) * 1.5f;
			if (z < -26 || z > 30) {
				continue;
			}
			float x = -3 + i * 3, y = 1 + i * 2.2f, a = w * in01((30 - Math.abs(z)) / 8f);
			m.ball(x, y, z, 0.45f, 0.45f, 1.2f, 8, 6, true, (u, q) -> Cosmetics.alpha(0xFFFFFFFF, a));
			for (int k = 1; k <= 4; k++) {
				float zz = z - k * 3.4f, r = 0.7f + k * 0.6f;
				int col = Cosmetics.alpha(0xFFDCE6FA, a * 0.5f * (1 - k / 5f));
				int n = 16;
				for (int j = 0; j < n; j++) {
					double p = j * Math.PI * 2 / n, q = (j + 1) * Math.PI * 2 / n;
					m.quad(new float[]{x + c(p) * r, y + s(p) * r, zz}, new float[]{x + c(q) * r, y + s(q) * r, zz},
							new float[]{x + c(q) * (r + 0.3f), y + s(q) * (r + 0.3f), zz}, new float[]{x + c(p) * (r + 0.3f), y + s(p) * (r + 0.3f), zz},
							col, col, col & 0xFFFFFF, col & 0xFFFFFF, true);
				}
			}
		}
		m.submit(sink, pose);
	}

	/** Vierzackiger Glitzerstern. */
	static void star(Soft m, float x, float y, float z, float r, int col) {
		if (r < 0.05f) {
			return;
		}
		float q = r * 0.2f;
		float[] mid = {x, y, z};
		float[][] p = {{x, y - r, z}, {x + q, y - q, z}, {x + r, y, z}, {x + q, y + q, z}, {x, y + r, z}, {x - q, y + q, z}, {x - r, y, z}, {x - q, y - q, z}};
		for (int i = 0; i < 8; i++) {
			m.tri(mid, p[i], p[(i + 1) % 8], col, true);
		}
	}
}
