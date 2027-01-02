package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;

import java.util.List;

import static dev.jenoxx.client.EmotesNew.bell;
import static dev.jenoxx.client.EmotesNew.in01;
import static dev.jenoxx.client.EmotesNew.ramp;
import static dev.jenoxx.client.EmotesNew.s;

/** Grosse Emotes: 6 7, UFO, Power Up, Hoverboard, Klavier, Ballons, Pokal, Maler. Haltung und Requisiten zusammen. */
final class EmotesMore {
	private static final float PI = (float) Math.PI, PX = 1f / 16f;
	/** UFO: hebt an, laesst runter. */
	private static final float LIFT = 30, DROP = 96, UFO_END = 150;
	private static final float BURST = 62, POWER_END = 128;
	/** Maler: so lange dauert ein Bild, danach kurz anschauen. */
	private static final float PAINT = 210, PAINT_LOOP = 270;

	private EmotesMore() {}

	static final List<Emotes.Emote> LIST = List.of(
			new Emotes.Emote("six_seven", "6 7", 0, EmotesMore::sixSeven),
			new Emotes.Emote("ufo", "UFO", (int) UFO_END, EmotesMore::ufo),
			new Emotes.Emote("power_up", "Power Up", (int) POWER_END, EmotesMore::power),
			new Emotes.Emote("hoverboard", "Hoverboard", 0, EmotesMore::board),
			new Emotes.Emote("piano", "Grand Piano", 0, EmotesMore::piano),
			new Emotes.Emote("balloon_ride", "Balloon Ride", 0, EmotesMore::balloons),
			new Emotes.Emote("trophy", "Champion", 0, EmotesMore::trophy),
			new Emotes.Emote("painter", "Painter", 0, EmotesMore::painter));

	static String describe(String id) {
		return switch (id) {
			case "six_seven" -> "Six... seven! The numbers bounce above your hands.";
			case "ufo" -> "A UFO beams you up, looks at you and puts you back.";
			case "power_up" -> "Charge your aura until the ground shakes.";
			case "hoverboard" -> "Ride a glowing board and spin a trick now and then.";
			case "piano" -> "A real concert on your own grand piano.";
			case "balloon_ride" -> "Hold on tight and float away.";
			case "trophy" -> "Lift the cup, the crowd goes wild.";
			case "painter" -> "Paint a starry night, stroke by stroke.";
			default -> null;
		};
	}

	private static float c(double x) {
		return (float) Math.cos(x);
	}

	private static float rnd(int i) {
		int x = i * 374761393 + 668265263;
		x = (x ^ (x >>> 13)) * 1274126177;
		return ((x ^ (x >>> 16)) & 0xFFFF) / 65535f;
	}

	private static org.joml.Vector3f at(ModelPart arm, float x, float y, float z) {
		org.joml.Vector3f h = new org.joml.Vector3f(x, y, z);
		new org.joml.Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(h);
		return h.add(arm.x, arm.y, arm.z);
	}

	// ---------- Haltung ----------

	private static void sixSeven(Emotes.Parts p, float t) {
		float in = ramp(t, 0, 7), a = s(t * 0.4);
		a = Math.signum(a) * (float) Math.pow(Math.abs(a), 0.7); // oben und unten kurz halten
		p.rightArm().xRot = (-1.12f + 0.4f * a) * in;
		p.leftArm().xRot = (-1.12f - 0.4f * a) * in;
		p.rightArm().zRot = 0.2f * in;
		p.leftArm().zRot = -0.2f * in;
		p.rightArm().yRot = 0.24f * in;
		p.leftArm().yRot = -0.24f * in;
		p.body().zRot = 0.05f * a * in;
		p.root()[1] = 0.05f * a * in;
		p.root()[2] = 0.7f * Math.abs(s(t * 0.4)) * in;
		p.head().zRot = -0.13f * a * in;
		p.head().xRot = -0.06f * in;
		p.head().yRot = 0.16f * s(t * 0.1) * in;
		p.rightLeg().zRot = 0.07f * in;
		p.leftLeg().zRot = -0.07f * in;
	}

	/** Hoehe ueber dem Boden im UFO-Strahl. */
	private static float lifted(float t) {
		return 28 * ramp(t, LIFT, LIFT + 34) * (1 - ramp(t, DROP, DROP + 22));
	}

	private static void ufo(Emotes.Parts p, float t) {
		float k = lifted(t) / 28, look = ramp(t, 8, 20) * (1 - ramp(t, LIFT + 4, LIFT + 14));
		p.head().xRot = -0.75f * look + 0.25f * k * s(t * 0.13);
		p.head().yRot = 0.3f * s(t * 0.12) * k;
		p.rightArm().xRot = -0.5f * look * bell(t, 8, LIFT + 10) - 0.5f * k * s(t * 0.45);
		p.leftArm().xRot = 0.5f * k * s(t * 0.45 + 0.6);
		p.rightArm().zRot = (1.5f + 0.3f * s(t * 0.38)) * k;
		p.leftArm().zRot = (-1.5f - 0.3f * s(t * 0.38 + 1)) * k;
		p.rightLeg().xRot = 0.5f * s(t * 0.34) * k;
		p.leftLeg().xRot = -0.5f * s(t * 0.34) * k;
		p.rightLeg().zRot = 0.16f * k;
		p.leftLeg().zRot = -0.16f * k;
		p.root()[2] = lifted(t) + 1.2f * s(t * 0.2) * k - 1.4f * bell(t, DROP + 21, DROP + 29);
		p.root()[3] = 2 * PI * ramp(t, LIFT + 6, DROP + 18);
		p.root()[1] = 0.12f * s(t * 0.17) * k;
		// danach: verdattert den Kopf schuetteln
		p.head().yRot += 0.45f * s((t - DROP) * 0.75) * bell(t, DROP + 26, UFO_END - 6);
	}

	private static void power(Emotes.Parts p, float t) {
		float ch = ramp(t, 0, 12) * (1 - ramp(t, BURST - 3, BURST + 3)), go = ramp(t, BURST - 2, BURST + 4) * (1 - ramp(t, POWER_END - 14, POWER_END));
		float sh = s(t * 3.1) * ch * ramp(t, 10, BURST);
		p.rightArm().xRot = 0.35f * ch - 0.25f * go;
		p.leftArm().xRot = 0.35f * ch - 0.25f * go;
		p.rightArm().zRot = 0.55f * ch + 0.75f * go + 0.05f * sh;
		p.leftArm().zRot = -0.55f * ch - 0.75f * go + 0.05f * sh;
		p.body().xRot = 0.24f * ch - 0.14f * go;
		p.head().xRot = 0.3f * ch - 0.55f * go;
		p.head().zRot = 0.03f * sh;
		p.rightLeg().zRot = 0.22f * ch + 0.2f * go;
		p.leftLeg().zRot = -0.22f * ch - 0.2f * go;
		p.rightLeg().xRot = -0.2f * ch;
		p.leftLeg().xRot = 0.12f * ch;
		p.root()[2] = -0.9f * ch + (6 + s(t * 0.22)) * go;
		p.root()[1] = 0.02f * sh;
	}

	/** Trick auf dem Brett: 0..1 waehrend der Drehung. */
	private static float trick(float t) {
		float x = t % 150;
		return x > 110 && x < 138 ? (x - 110) / 28 : 0;
	}

	private static void board(Emotes.Parts p, float t) {
		float in = ramp(t, 0, 9), tr = trick(t), jump = s(PI * tr), carve = s(t * 0.09);
		p.root()[2] = (5.5f + 0.8f * s(t * 0.17)) * in + 11 * jump;
		p.root()[3] = 1.15f * in + 0.35f * carve * in + 2 * PI * ramp(tr, 0.05f, 0.95f);
		p.root()[1] = 0.13f * carve * in;
		p.rightLeg().zRot = 0.3f * in;
		p.leftLeg().zRot = -0.3f * in;
		p.rightLeg().xRot = -0.35f * jump;
		p.leftLeg().xRot = -0.35f * jump;
		p.rightArm().zRot = (1.05f + 0.22f * s(t * 0.13)) * in + 0.5f * jump;
		p.leftArm().zRot = (-1.05f + 0.22f * s(t * 0.13 + 0.8)) * in - 0.5f * jump;
		p.rightArm().xRot = -0.2f * carve * in;
		p.leftArm().xRot = 0.2f * carve * in;
		p.body().yRot = -0.28f * in;
		p.body().xRot = 0.1f * in;
		p.head().yRot = -0.85f * in * (1 - jump); // schaut in Fahrtrichtung
	}

	private static void piano(Emotes.Parts p, float t) {
		float in = ramp(t, 0, 10), big = ramp(s(t * 0.035), 0.4f, 0.9f); // ab und zu mit viel Gefuehl
		p.rightLeg().xRot = -1.42f * in;
		p.leftLeg().xRot = -1.42f * in + 0.05f * Math.max(0, s(t * 0.4));
		p.rightLeg().yRot = 0.1f;
		p.leftLeg().yRot = -0.1f;
		float r = Math.max(0, s(t * 0.75)), l = Math.max(0, s(t * 0.5 + 1.4));
		p.rightArm().xRot = (-1.02f - (0.16f + 0.35f * big) * r) * in;
		p.leftArm().xRot = (-1.02f - (0.13f + 0.3f * big) * l) * in;
		p.rightArm().yRot = (-0.1f + 0.3f * s(t * 0.11)) * in;
		p.leftArm().yRot = (0.1f + 0.22f * s(t * 0.083 + 1)) * in;
		p.body().xRot = (0.1f + 0.07f * s(t * 0.125) + 0.08f * big) * in;
		p.body().zRot = 0.04f * s(t * 0.0625) * in;
		p.head().xRot = (0.2f + 0.12f * s(t * 0.25) - 0.4f * big) * in;
		p.head().zRot = 0.1f * s(t * 0.0625) * in;
		p.root()[2] = -2.4f * in;
		p.root()[3] = -1.3f * in; // seitlich, wie auf einer Buehne
	}

	private static void balloons(Emotes.Parts p, float t) {
		float in = ramp(t, 3, 40);
		p.rightArm().xRot = -2.95f * ramp(t, 0, 8) + 0.05f * s(t * 0.11);
		p.rightArm().zRot = 0.1f * s(t * 0.09);
		p.leftArm().zRot = (-0.4f - 0.25f * s(t * 0.16)) * in;
		p.leftArm().xRot = 0.25f * s(t * 0.13) * in;
		p.rightLeg().xRot = (0.12f + 0.42f * s(t * 0.18)) * in;
		p.leftLeg().xRot = (0.12f - 0.42f * s(t * 0.18)) * in;
		p.root()[2] = (15 + 3.2f * s(t * 0.07)) * in;
		p.root()[1] = 0.11f * s(t * 0.08) * in;
		p.root()[0] = 0.05f * s(t * 0.061) * in;
		p.root()[3] = 0.4f * s(t * 0.024) * in;
		p.head().xRot = (-0.2f + 0.45f * ramp(s(t * 0.05), 0.1f, 0.8f)) * in; // staunt nach oben, schaut nach unten
		p.head().yRot = 0.35f * s(t * 0.045) * in;
	}

	private static void trophy(Emotes.Parts p, float t) {
		float in = ramp(t, 4, 16), pump = Math.abs(s(t * 0.22)) * ramp(t, 16, 24);
		p.rightArm().xRot = -2.85f * in + 0.16f * pump;
		p.leftArm().xRot = -2.85f * in + 0.16f * pump;
		p.rightArm().zRot = -0.24f * in;
		p.leftArm().zRot = 0.24f * in;
		p.rightArm().yRot = -0.1f * in;
		p.leftArm().yRot = 0.1f * in;
		p.head().xRot = -0.3f * in - 0.08f * pump;
		p.head().zRot = 0.09f * s(t * 0.11) * in;
		p.body().xRot = -0.07f * in;
		p.rightLeg().zRot = 0.1f * in;
		p.leftLeg().zRot = -0.1f * in;
		p.root()[2] = 3.4f * pump;
		p.root()[1] = 0.07f * s(t * 0.11) * in;
	}

	private static void painter(Emotes.Parts p, float t) {
		float x = t % PAINT_LOOP, in = ramp(t, 0, 10), work = in * (1 - ramp(x, PAINT, PAINT + 8)) * (t > PAINT_LOOP ? ramp(x, 0, 8) : 1), done = bell(x, PAINT + 4, PAINT_LOOP);
		float[] b = brush(x);
		p.rightArm().xRot = (-1.35f - 0.32f * (0.5f - b[1])) * work - 0.75f * done;
		p.rightArm().yRot = (-0.1f + 0.45f * (b[0] - 0.5f)) * work;
		p.rightArm().zRot = 0.55f * done;
		p.leftArm().xRot = -0.95f * in; // Palette
		p.leftArm().yRot = 0.3f * in;
		p.head().xRot = 0.05f * work;
		p.head().yRot = 0.14f * (b[0] - 0.5f) * work;
		p.head().zRot = 0.24f * done; // schaut sich das Werk an
		p.body().xRot = 0.04f * work - 0.08f * done;
		p.rightLeg().xRot = -0.1f * in;
		p.leftLeg().xRot = 0.12f * in;
		p.root()[3] = -1.8f * in; // von vorn sieht man Maler und Bild
	}

	/** Wo der Pinsel auf der Leinwand ist (0..1). */
	private static float[] brush(float x) {
		float rows = Math.min(0.999f, x / PAINT) * 6, row = (float) Math.floor(rows), f = rows - row;
		return new float[]{((int) row & 1) == 0 ? f : 1 - f, (row + 0.5f) / 6 + 0.05f * s(x * 1.1)};
	}

	// ---------- Requisiten ----------

	/** @return true, wenn das Emote hierher gehoert */
	static boolean draw(int entityId, String id, float t, float w, PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, int light) {
		switch (id) {
			case "six_seven" -> numbers(entityId, pose, sink, rightArm, leftArm, t, w);
			case "ufo" -> ship(pose, sink, t, w, light);
			case "power_up" -> aura(pose, sink, t, w, light);
			case "hoverboard" -> hover(pose, sink, t, w, light);
			case "piano" -> grand(pose, sink, t, w, light);
			case "balloon_ride" -> bunch(pose, sink, rightArm, t, w, light);
			case "trophy" -> cup(pose, sink, rightArm, leftArm, t, w, light);
			case "painter" -> easel(pose, sink, rightArm, leftArm, t, w, light);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Schaut die Kamera auf den Ruecken? Dann muessen die Zahlen andersherum stehen, sonst liest man 76. */
	private static boolean fromBehind(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		if (EmotePreview.isPreview(entityId) || mc.level == null || !(mc.level.getEntity(entityId) instanceof net.minecraft.world.entity.LivingEntity e)) {
			return false;
		}
		var cam = Gfx.camPos(mc);
		double yaw = Math.toRadians(e.yBodyRot);
		return (cam.x - e.getX()) * -Math.sin(yaw) + (cam.z - e.getZ()) * Math.cos(yaw) < 0;
	}

	private static final float[] SIX = {0.75f, -2.6f, 0.1f, -2.95f, -0.75f, -2.75f, -1.35f, -2f, -1.7f, -1f, -1.8f, 0.2f, -1.75f, 1.3f, -1.3f, 2.3f, -0.4f, 2.85f, 0.6f, 2.8f,
			1.4f, 2.2f, 1.7f, 1.3f, 1.5f, 0.35f, 0.8f, -0.3f, -0.1f, -0.4f, -1f, 0f, -1.6f, 0.75f};
	private static final float[] SEVEN = {-1.75f, -2.75f, -0.6f, -2.8f, 0.6f, -2.8f, 1.75f, -2.75f, 1.35f, -1.6f, 0.75f, -0.2f, 0.2f, 1.2f, -0.2f, 2.7f};

	private static void numbers(int entityId, PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, float t, float w) {
		boolean back = fromBehind(entityId);
		float grow = ramp(t, 4, 12);
		grow = (grow + 0.25f * bell(t, 6, 16)) * w;
		if (grow < 0.02f) {
			return;
		}
		for (int k = 0; k < 2; k++) {
			org.joml.Vector3f h = k == 0 ? at(rightArm, -1, 10, -2) : at(leftArm, 1, 10, -2);
			boolean six = k == 0 != back;
			int c0 = six ? 0xFF7FE0FF : 0xFFFFE27A;
			float up = k == 0 ? -s(t * 0.4) : s(t * 0.4), size = (1.15f + 0.16f * Math.max(0, up)) * grow;
			pose.pushPose();
			pose.translate((h.x + (k == 0 ? -0.6f : 0.6f)) * PX, (h.y - 7.4f + 0.5f * s(t * 0.21 + k)) * PX, h.z * PX);
			pose.mulPose(Axis.YP.rotationDegrees((back ? 180 : 0) + 12 * s(t * 0.13 + k * 2)));
			pose.mulPose(Axis.ZP.rotationDegrees(9 * s(t * 0.4 + 0.5) * (k == 0 ? 1 : -1)));
			pose.scale(size, size, size);
			RigDraw.prop(six ? "six" : "seven", pose, sink, t, Cosmetics.FULL_BRIGHT);
			pose.popPose();
			Soft f = new Soft(Cosmetics.FULL_BRIGHT);
			for (int i = 0; i < 4; i++) { // Funken, wenn die Hand oben ist
				float life = (t * 0.05f + i / 4f + k * 0.13f) % 1f;
				int g = (int) (t * 0.05f + i / 4f) * 7 + i + k * 50;
				EmoteFx.star(f, h.x + (rnd(g) - 0.5f) * 9, h.y - 3 - rnd(g + 3) * 9, h.z - 0.8f, 1.25f * s(life * PI) * grow, i % 2 == 0 ? 0xFFFFFFFF : c0);
			}
			f.submit(sink, pose);
		}
	}

	private static void ship(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		float come = ramp(t, 0, 22), leave = ramp(t, DROP + 30, UFO_END - 3), beam = ramp(t, 20, 28) * (1 - ramp(t, DROP + 20, DROP + 27)) * w;
		float y = -64 - 90 * (1 - come) * (1 - come) - 120 * leave * leave + 1.5f * s(t * 0.09), x = 40 * (1 - come) * (1 - come) - 130 * leave * leave, z = 30 * leave;
		float k = in01(t / 6f) * (1 - ramp(t, UFO_END - 7, UFO_END - 1));
		if (k < 0.02f) {
			return;
		}
		if (beam > 0.01f) {
			Soft b = new Soft(Cosmetics.FULL_BRIGHT);
			int n = 28;
			float top = y + 6, bottom = 23.8f;
			for (int layer = 0; layer < 2; layer++) {
				float r0 = layer == 0 ? 5 : 3, r1 = layer == 0 ? 15 : 9;
				for (int i = 0; i < n; i++) {
					double a = i * Math.PI * 2 / n, e = (i + 1) * Math.PI * 2 / n;
					float wob = 0.85f + 0.15f * s(t * 0.5 + i * 1.7);
					int c0 = Cosmetics.alpha(0xFFB8FFD9, 0.42f * beam * wob), c1 = Cosmetics.alpha(0xFF6BFFB0, 0.1f * beam * wob);
					b.quad(new float[]{c(a) * r0, top, s(a) * r0}, new float[]{c(e) * r0, top, s(e) * r0}, new float[]{c(e) * r1, bottom, s(e) * r1}, new float[]{c(a) * r1, bottom, s(a) * r1}, c0, c0, c1, c1, true);
				}
			}
			for (int i = 0; i < 4; i++) { // Ringe laufen nach oben
				float f = (t * 0.022f + i / 4f) % 1f, yy = bottom + (top - bottom) * f, r = 15 - 10 * f;
				ring(b, 0, yy, 0, r, 0.3f, Cosmetics.alpha(0xFFE4FFF1, 0.75f * s(f * PI) * beam));
			}
			for (int i = 0; i < 16; i++) {
				float f = (t * 0.018f + rnd(i)) % 1f, r = (15 - 10 * f) * rnd(i + 5) * 0.9f, sz = 0.45f * s(f * PI) * beam;
				double a = i * 2.4 + t * 0.05;
				b.ball(c(a) * r, bottom + (top - bottom) * f, s(a) * r, sz, sz, sz, 5, 4, true, (u, q) -> 0xFFE8FFF4);
			}
			b.submit(sink, pose);
		}
		pose.pushPose();
		pose.translate(x * PX, y * PX, z * PX);
		pose.mulPose(Axis.ZP.rotationDegrees(5 * s(t * 0.11) - 24 * leave + 16 * (1 - come)));
		pose.mulPose(Axis.YP.rotationDegrees(t * 3));
		pose.scale(k, k, k);
		RigDraw.prop("ufo", pose, sink, t, light);
		pose.popPose();
	}

	private static void ring(Soft m, float x, float y, float z, float r, float thick, int col) {
		int n = 30;
		float[] p = new float[(n + 1) * 3], rad = new float[n + 1];
		int[] cc = new int[n + 1];
		for (int i = 0; i <= n; i++) {
			double a = i * Math.PI * 2 / n;
			p[i * 3] = x + c(a) * r;
			p[i * 3 + 1] = y;
			p[i * 3 + 2] = z + s(a) * r;
			rad[i] = thick;
			cc[i] = col;
		}
		m.tube(p, rad, cc, 5, true);
	}

	private static void aura(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		float on = ramp(t, 6, 40) * (1 - ramp(t, POWER_END - 20, POWER_END - 3)) * w, full = ramp(t, BURST - 2, BURST + 5) * (1 - ramp(t, POWER_END - 20, POWER_END - 3)) * w;
		float ground = 23.8f;
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		int flames = 16;
		for (int i = 0; i < flames; i++) {
			double a = i * Math.PI * 2 / flames + 0.3 * s(t * 0.1 + i);
			float h = (13 + 25 * rnd(i) + 22 * full) * on * (0.72f + 0.28f * s(t * (0.6 + rnd(i + 4) * 0.4) + i * 2.1)), r = 9 + 2.4f * full;
			int n = 7;
			float[] p = new float[n * 3], rad = new float[n];
			int[] col = new int[n];
			for (int j = 0; j < n; j++) {
				float q = j / (float) (n - 1), rr = r * (1 + 0.35f * s(q * PI)) * (1 - 0.72f * q * q);
				p[j * 3] = c(a) * rr + s(t * 0.7 - j + i) * 0.8f * q;
				p[j * 3 + 1] = ground - h * q;
				p[j * 3 + 2] = s(a) * rr + c(t * 0.6 - j + i) * 0.8f * q;
				rad[j] = 2.2f * s(PI * Math.min(1, 0.22f + q * 0.78f)) * on + 0.02f;
				col[j] = Cosmetics.alpha(Cosmetics.mix(0xFFFFF6C2, 0xFFFFB31F, q), (0.36f - 0.22f * q) * on);
			}
			m.tube(p, rad, col, 6, true);
		}
		// Blitze zucken um den Koerper
		for (int b = 0; b < 5; b++) {
			int slot = (int) (t * 0.4f) * 5 + b;
			if (rnd(slot) > 0.35f + 0.5f * on || on < 0.3f) {
				continue;
			}
			int n = 7;
			float[] p = new float[n * 3], rad = new float[n];
			int[] col = new int[n];
			double a = rnd(slot + 7) * 6.28;
			float y0 = -6 + rnd(slot + 9) * 24;
			for (int j = 0; j < n; j++) {
				double e = a + j * 0.22;
				p[j * 3] = c(e) * 9 + (rnd(slot * 9 + j) - 0.5f) * 3;
				p[j * 3 + 1] = y0 - j * 1.6f + (rnd(slot * 5 + j) - 0.5f) * 3.4f;
				p[j * 3 + 2] = s(e) * 9 + (rnd(slot * 3 + j) - 0.5f) * 3;
				rad[j] = 0.24f * s(PI * (j + 0.6f) / n) + 0.02f;
				col[j] = Cosmetics.alpha(0xFFDDF3FF, w);
			}
			m.tube(p, rad, col, 5, true);
		}
		float burst = (t - BURST) / 14f;
		if (burst > 0 && burst < 1) {
			float e = 1 - (1 - burst) * (1 - burst);
			ring(m, 0, ground - 0.6f, 0, 8 + 44 * e, 1.5f * (1 - burst), Cosmetics.alpha(0xFFFFF1B8, (1 - burst) * w));
			ring(m, 0, ground - 0.6f, 0, 5 + 30 * e, (1 - burst), Cosmetics.alpha(0xFFFFFFFF, (1 - burst) * w));
		}
		m.submit(sink, pose);
		for (int i = 0; i < 14; i++) { // Steine loesen sich vom Boden
			double a = i * 2.4;
			float life = (t * 0.02f + rnd(i)) % 1f, r = 10 + rnd(i + 5) * 9, sz = (0.6f + rnd(i + 2) * 0.9f) * on * Math.min(1, Math.min(life, 1 - life) * 6);
			if (sz < 0.05f) {
				continue;
			}
			pose.pushPose();
			pose.translate(c(a) * r * PX, (ground - 1 - life * (14 + 16 * full)) * PX, s(a) * r * PX);
			pose.mulPose(Axis.YP.rotationDegrees(t * 9 + i * 40));
			pose.mulPose(Axis.XP.rotationDegrees(t * 7 + i * 70));
			new Cosmetics.Mesh(light).add(-sz, -sz, -sz, sz, sz, sz, i % 3 == 0 ? 0xFF6E6A64 : 0xFF85817A).submit(sink, pose);
			pose.popPose();
		}
	}

	/** Requisiten drehen sich nicht von selbst mit dem Koerper (root[3]): hier von Hand. */
	private static void turn(PoseStack pose, float yaw) {
		pose.mulPose(Axis.YP.rotation(yaw));
	}

	private static void hover(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		float k = ramp(t, 0, 7) * w, tr = trick(t);
		if (k < 0.02f) {
			return;
		}
		pose.pushPose();
		float in = ramp(t, 0, 9) * w, jump = s(PI * tr), carve = s(t * 0.09);
		pose.translate(0, (24.9f - ((5.5f + 0.8f * s(t * 0.17)) + 11 * jump) * in) * PX, 0);
		pose.mulPose(Axis.ZP.rotation(0.13f * carve * in));
		turn(pose, 1.15f * in + 0.35f * carve * in + 2 * PI * ramp(tr, 0.05f, 0.95f));
		pose.mulPose(Axis.XP.rotationDegrees(360 * ramp(tr, 0.15f, 0.8f))); // Kickflip
		pose.scale(k, k, k);
		RigDraw.prop("board", pose, sink, t, light);
		pose.popPose();
		pose.pushPose();
		pose.translate(0, -(5.5f + 11 * jump) * in * PX, 0);
		turn(pose, 1.15f * in + 0.35f * carve * in);
		Soft f = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 4; i++) { // Lichtspur und Fahrtwind
			int n = 9;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			float life = (t * 0.035f + i / 4f) % 1f;
			for (int j = 0; j < n; j++) {
				float q = j / (float) (n - 1);
				p[j * 3] = 13 + q * 26 + life * 8;
				p[j * 3 + 1] = (i < 2 ? 25 : 6 + i * 3) + s(t * 0.2 + q * 4 + i * 2) * 1.6f * q;
				p[j * 3 + 2] = (i % 2 == 0 ? -1 : 1) * (i < 2 ? 3.2f : 7) + c(t * 0.17 + q * 3 + i) * 1.2f * q;
				r[j] = (i < 2 ? 0.75f : 0.2f) * (1 - q) * k + 0.01f;
				col[j] = Cosmetics.alpha(i < 2 ? Cosmetics.mix(0xFF9BE9FF, 0xFFB06BFF, q) : 0xFFFFFFFF, (i < 2 ? 0.7f : 0.5f * s(life * PI)) * (1 - q) * k);
			}
			f.tube(p, r, col, 6, true);
		}
		f.submit(sink, pose);
		pose.popPose();
	}

	private static void grand(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		float k = in01(t / 8f) * w * (1 + 0.12f * bell(t, 4, 14));
		if (k < 0.02f) {
			return;
		}
		float base = 24;
		pose.pushPose();
		turn(pose, -1.3f * ramp(t, 0, 10) * w);
		pose.translate(0, base * PX, 0);
		pose.scale(k, k, k);
		RigDraw.prop("piano", pose, sink, t, light);
		pose.pushPose(); // offener Deckel, haengt links
		pose.translate(-13 * PX, -18.8f * PX, 0);
		pose.mulPose(Axis.ZP.rotationDegrees(-42 * ramp(t, 6, 18)));
		RigDraw.prop("lid", pose, sink, t, light);
		pose.popPose();
		pose.popPose();
		pose.pushPose();
		turn(pose, -1.3f * ramp(t, 0, 10) * w);
		for (int i = 0; i < 7; i++) { // Noten steigen aus dem Klavier
			float pr = t * 0.017f + i / 7f, life = pr % 1f;
			int g = (int) pr * 9 + i;
			float a = in01((1 - life) * 2.6f) * w * ramp(t, 8, 20);
			EmoteFx.glyph(pose, sink, EmoteFx.note(g), -6 + rnd(g) * 16 + s(t * 0.08 + i) * 2, base - 21 - life * 24, -24 - rnd(g + 5) * 10, 0.62f * in01(life * 5), 25 * s(t * 0.05 + i) - 60, 12 * s(t * 0.09 + i),
					Cosmetics.alpha(i % 3 == 0 ? 0xFFFFD87A : 0xFFFFFFFF, a));
		}
		pose.popPose();
	}

	private static void bunch(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, float t, float w, int light) {
		org.joml.Vector3f h = at(rightArm, -1, 10.4f, 0);
		float[][] at = {{0, -27, 0}, {-6.6f, -22, 1.5f}, {6.6f, -22, -1.5f}, {-2.6f, -20, -6.6f}, {3, -20, 6.4f}, {-7.6f, -14.6f, -4.6f}, {7.6f, -14.6f, 4.4f}, {5.8f, -15, -6.4f}, {-5.8f, -15, 6.6f}};
		float grow = ramp(t, 0, 10) * w;
		if (grow < 0.02f) {
			return;
		}
		Soft l = new Soft(light);
		for (int i = 0; i < at.length; i++) {
			float x = h.x + at[i][0] * grow + 1.1f * s(t * 0.07 + i * 1.3), y = h.y + (at[i][1] - 4) * grow + 0.7f * s(t * 0.11 + i * 2), z = h.z + at[i][2] * grow + 1.1f * c(t * 0.06 + i);
			float r = 4.6f * grow;
			pose.pushPose();
			pose.translate(x * PX, y * PX, z * PX);
			pose.mulPose(Axis.YP.rotationDegrees(i * 40 + 8 * s(t * 0.05 + i)));
			pose.mulPose(Axis.ZP.rotationDegrees(5 * s(t * 0.08 + i * 1.7)));
			pose.scale(grow, grow, grow);
			RigDraw.prop("balloon:" + i, pose, sink, t, light);
			pose.popPose();
			l.tube(new float[]{x, y + r * 1.25f, z, (x + h.x) / 2 + 0.7f * s(t * 0.1 + i), (y + r + h.y) / 2 + 1.2f, (z + h.z) / 2, h.x, h.y, h.z, h.x + 0.6f * s(t * 0.12 + i), h.y + 4.5f, h.z + 0.5f * c(t * 0.1 + i)},
					new float[]{0.09f, 0.09f, 0.1f, 0.05f}, new int[]{0xFFE8E8EE, 0xFFE8E8EE, 0xFFE8E8EE, 0xFFE8E8EE}, 4, false);
		}
		l.submit(sink, pose);
	}

	private static void cup(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, float t, float w, int light) {
		org.joml.Vector3f a = at(rightArm, -1, 10, 0), b = at(leftArm, 1, 10, 0);
		float x = (a.x + b.x) / 2, y = (a.y + b.y) / 2, z = (a.z + b.z) / 2, k = in01(t / 6f) * w, up = ramp(t, 8, 18) * w;
		if (k < 0.02f) {
			return;
		}
		if (up > 0.02f) { // Strahlen hinter dem Pokal
			Soft r = new Soft(Cosmetics.FULL_BRIGHT);
			for (int i = 0; i < 12; i++) {
				double an = i * Math.PI / 6 + t * 0.025;
				float len = (i % 2 == 0 ? 25 : 18) * up, half = 0.13f;
				float[] m = {x, y - 8, z + 3};
				int c0 = Cosmetics.alpha(0xFFFFE7A0, 0.5f * up), c1 = Cosmetics.alpha(0xFFFFE7A0, 0);
				r.quad(m, new float[]{x + c(an - half) * len, y - 8 + s(an - half) * len, z + 3}, new float[]{x + c(an + half) * len, y - 8 + s(an + half) * len, z + 3}, m, c0, c1, c1, c0, true);
			}
			r.submit(sink, pose);
		}
		pose.pushPose();
		pose.translate(x * PX, y * PX, z * PX);
		pose.mulPose(Axis.YP.rotationDegrees(14 * s(t * 0.1)));
		pose.scale(k, k, k);
		RigDraw.prop("cup", pose, sink, t, light);
		Soft f = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 5; i++) {
			float pr = t * 0.04f + i / 5f, life = pr % 1f;
			int g = (int) pr * 11 + i;
			EmoteFx.star(f, (rnd(g) - 0.5f) * 15, -14 + rnd(g + 4) * 13, -6.4f, 2 * s(life * PI) * up, 0xFFFFFBE6);
		}
		f.submit(sink, pose);
		pose.popPose();
		if (t > 14) {
			EmoteFx.confetti(pose, sink, (t - 14) % 64, w, 40, 0);
		}
	}

	/** Das Bild: Sternennacht mit Bergen, 16 x 12. */
	private static final String[] NIGHT = {"NNNNNNNNNNNNNNNN", "NwNNNNNwNNNNMMNN", "NNNNwNNNNNNMMMMN", "NNNNNNNNNwNMMMMN", "PPNwPPPNNNNNMMPP", "PPPPPPPPPPwPPPPP",
			"VVVVVBVVVVVVVVVV", "RRRRBWBRRRRBRRRR", "RRRBBBBBRRBWBRRR", "RGBBBBBBBBBBBBRG", "GGGBBBBBBBBBBBGG", "GgGGgGGGGgGGGgGG"};

	private static int paint(char ch) {
		return switch (ch) {
			case 'N' -> 0xFF1B2352;
			case 'P' -> 0xFF3A2F78;
			case 'V' -> 0xFF7A3F8E;
			case 'R' -> 0xFFE0705E;
			case 'M' -> 0xFFFFF0B8;
			case 'B' -> 0xFF2C3350;
			case 'W' -> 0xFFF2F5FA;
			case 'G' -> 0xFF244B3A;
			case 'g' -> 0xFF3B7A4E;
			default -> 0xFFFFFFFF;
		};
	}

	private static void easel(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, float t, float w, int light) {
		float k = in01(t / 8f) * w * (1 + 0.12f * bell(t, 4, 14)), x = t % PAINT_LOOP, part = Math.min(1, x / PAINT) * (1 - ramp(x, PAINT_LOOP - 8, PAINT_LOOP));
		if (k < 0.02f) {
			return;
		}
		pose.pushPose();
		turn(pose, -1.8f * ramp(t, 0, 10) * w);
		pose.translate(1 * PX, 24 * PX, -16.5f * PX);
		turn(pose, -0.55f);
		pose.mulPose(Axis.XP.rotationDegrees(-7));
		pose.scale(k, k, k);
		RigDraw.prop("easel", pose, sink, t, light);
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		float px = 20 / 16f, py = 14.6f / 12f, ox = -10, oy = -25.4f;
		int cells = Math.round(part * 6 * 16);
		for (int r = 0; r < 12; r++) {
			for (int q = 0; q < 16; q++) { // zwei Reihen je Pinselstrich
				int row = r / 2, order = row * 16 + (row % 2 == 0 ? q : 15 - q);
				if (order < cells) {
					int col = paint(NIGHT[r].charAt(q));
					m.add(ox + q * px, oy + r * py, 0.35f, ox + (q + 1) * px, oy + (r + 1) * py, 0.5f, col);
					m.add(ox + q * px, oy + r * py, -0.62f, ox + (q + 1) * px, oy + (r + 1) * py, -0.48f, col); // auch von hinten zu sehen
				}
			}
		}
		m.submit(sink, pose);
		pose.popPose();
		pose.pushPose(); // Pinsel
		rightArm.translateAndRotate(pose);
		int wet = paint(NIGHT[Math.min(11, (int) (Math.min(0.999f, x / PAINT) * 12))].charAt(((int) (t / 9) * 5) % 16));
		RigDraw.prop("brush", pose, sink, t, light, -1, 9.6f, 0, w);
		new Cosmetics.Mesh(light).add(-1.4f, 9.2f, -7.2f * w, -0.6f, 10, -5.6f * w, wet).submit(sink, pose);
		pose.popPose();
		org.joml.Vector3f h = at(leftArm, 1, 10.4f, -1);
		pose.pushPose(); // Palette
		pose.translate(h.x * PX, (h.y - 0.6f) * PX, (h.z - 1.5f) * PX);
		pose.mulPose(Axis.XP.rotationDegrees(14));
		pose.scale(w, w, w);
		RigDraw.prop("palette", pose, sink, t, light);
		pose.popPose();
	}
}
