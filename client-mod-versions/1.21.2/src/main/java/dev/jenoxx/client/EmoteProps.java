package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;

/** Requisiten der Emotes aus {@link EmotesNew}. Einheit: Modell-Pixel, y zeigt nach unten, der Boden liegt bei 24. */
final class EmoteProps {
	private static final float PX = 1f / 16f;

	private EmoteProps() {}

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

	private static float lerp(float a, float b, float k) {
		return a + (b - a) * k;
	}

	/** Punkt am Arm (Arm-Koordinaten) im Modell-Raum. */
	private static org.joml.Vector3f at(ModelPart arm, float x, float y, float z) {
		org.joml.Vector3f h = new org.joml.Vector3f(x, y, z);
		new org.joml.Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(h);
		return h.add(arm.x, arm.y, arm.z);
	}

	/** @return true, wenn das Emote hierher gehoert */
	static boolean draw(int entityId, String id, float t, float w, PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, int light) {
		if (Bench.isBench(id)) {
			Bench.draw(pose, sink, t, w, light, EmotePreview.isPreview(entityId));
			return true;
		}
		if (EmotesMore.draw(entityId, id, t, w, pose, sink, rightArm, leftArm, light)) {
			return true;
		}
		switch (id) {
			case "anvil" -> anvil(pose, sink, t, w, light);
			case "campfire" -> campfire(pose, sink, rightArm, t, w, light, EmotePreview.isPreview(entityId));
			case "magic" -> magic(pose, sink, rightArm, leftArm, t, w, light);
			case "light_blade" -> blade(pose, sink, rightArm, t, w);
			case "basketball" -> basketball(pose, sink, rightArm, t, w, light);
			case "tornado" -> tornado(pose, sink, t, w, light);
			case "throne" -> throne(pose, sink, t, w, light);
			case "juggle" -> juggle(pose, sink, rightArm, leftArm, t, w, light);
			case "fishing" -> fishing(pose, sink, rightArm, t, w, light);
			case "book" -> book(pose, sink, rightArm, leftArm, t, w, light);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Weiche Scheibe am Boden (Schatten, Lichtschein): innen Farbe col, aussen durchsichtig. */
	private static void disc(Soft m, float x, float z, float r, float y, int col, boolean glow) {
		int n = 24, out = col & 0xFFFFFF;
		float[] mid = {x, y, z};
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / n, b = (i + 1) * Math.PI * 2 / n;
			m.quad(mid, new float[]{x + c(a) * r, y, z + s(a) * r}, new float[]{x + c(b) * r, y, z + s(b) * r}, mid, col, out, out, col, glow);
		}
	}

	// ---------- Amboss ----------

	private static void anvil(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		float hit = EmotesNew.ANVIL_HIT, pop = EmotesNew.ANVIL_POP;
		Soft soft = new Soft(light);
		float x = 0, y, z = 0, roll = 0, pitch = 0, yaw = 0, size = 1;
		if (t < 4) {
			return;
		}
		if (t < hit) {
			float f = (t - 4) / (hit - 4);
			y = lerp(-150, -8, f * f);
			roll = 10 * s(t * 0.5) * (1 - f);
			// Schatten waechst
			disc(soft, 0, 0, 3 + 9 * f * f, 23.85f, Cosmetics.alpha(0xFF000000, 0.55f * f), false);
		} else if (t < pop) {
			float h = EmotesNew.squash(t)[0], step = t * 0.42f;
			float k = EmotesNew.ramp(t, hit + 8, hit + 18) * (1 - EmotesNew.ramp(t, pop - 8, pop));
			y = 24 - 32 * h;
			// rutscht beim Watscheln hin und her
			roll = 9 * s(step - 0.5) * k + 5 * s(t * 2.6) * EmotesNew.ramp(t, pop - 14, pop - 2);
			x = -3.4f * s(step) * k * h;
			yaw = 50 * s(t * 0.07) * k;
		} else {
			// springt im Bogen nach hinten weg
			float f = t - pop;
			y = -8 - 5.4f * f + 0.34f * f * f;
			z = 2.6f * f;
			pitch = -19 * f;
			if (y > 18.5f) {
				float d = f - 19.6f;
				y = 18.5f - 3.4f * Math.abs(s(d * 0.42)) * (float) Math.exp(-Math.max(0, d) * 0.4f);
				pitch = -360;
				z = Math.min(z, 58);
			}
			size = 1 - EmotesNew.ramp(t, pop + 20, pop + 27);
		}
		soft.submit(sink, pose);
		pose.pushPose();
		pose.translate(x * PX, y * PX, z * PX);
		pose.mulPose(Axis.YP.rotationDegrees(yaw));
		pose.mulPose(Axis.ZP.rotationDegrees(roll));
		pose.mulPose(Axis.XP.rotationDegrees(pitch));
		pose.scale(size, size, size);
		RigDraw.prop("anvil", pose, sink, t, light);
		pose.popPose();
		// Aufschlag: Druckwelle, Staub, Funken
		Soft fx = new Soft(Cosmetics.FULL_BRIGHT);
		float d = t - hit;
		if (d >= 0 && d < 16) {
			float f = d / 16f, e = 1 - (1 - f) * (1 - f);
			for (int i = 0; i < 18; i++) {
				double an = i * Math.PI / 9 + rnd(i) * 0.3;
				float r = 5 + e * (11 + rnd(i + 3) * 11), yy = 22.6f - s(f * Math.PI) * (2 + rnd(i + 8) * 4), sz = (1.7f + rnd(i + 5)) * (1 - f) * w;
				fx.ball(c(an) * r, yy, s(an) * r, sz, sz, sz, 6, 4, false, (u, q) -> Cosmetics.alpha(0xFFCFCBC4, 0.75f));
			}
			for (int i = 0; i < 10 && d < 9; i++) {
				double an = rnd(i + 60) * 6.28;
				float r = 5 + d * (1 + rnd(i + 20)), yy = 24 - 32 * 0.38f - d * (1.4f + rnd(i + 30)) + d * d * 0.18f, sz = 0.45f * (1 - d / 9f);
				fx.ball(c(an) * r, yy, s(an) * r, sz, sz, sz, 5, 4, true, (u, q) -> 0xFFFFD76A);
			}
		}
		// Sterne kreisen, solange man platt ist
		float k = EmotesNew.ramp(t, hit + 6, hit + 14) * (1 - EmotesNew.ramp(t, pop - 8, pop)) * w;
		for (int i = 0; i < 5 && k > 0.02f; i++) {
			double an = t * 0.16 + i * Math.PI * 2 / 5;
			EmoteFx.star(fx, c(an) * 12, -3 + 1.2f * s(t * 0.2 + i * 2), s(an) * 12, 1.9f * k, i % 2 == 0 ? 0xFFFFE27A : 0xFFFFFFFF);
		}
		fx.submit(sink, pose);
	}

	// ---------- Lagerfeuer ----------

	private static void campfire(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, float t, float w, int light, boolean menu) {
		// im Menue schraeg daneben, damit man die Figur sieht
		float fz = menu ? -22 : -25, side = menu ? -11 : 0, on = EmotesNew.ramp(t, 4, 26) * w;
		pose.pushPose();
		pose.translate(side * PX, 0, 0);
		RigDraw.prop("fire", pose, sink, t, light, 0, 24, fz, (0.5f + 0.5f * on) * w);
		Soft f = new Soft(Cosmetics.FULL_BRIGHT);
		float fl = 0.85f + 0.1f * s(t * 0.7) + 0.06f * s(t * 1.9);
		disc(f, 0, fz, 21 * fl, 23.8f, Cosmetics.alpha(0xFFFFA23A, 0.34f * on), true);
		for (int i = 0; i < 5; i++) { // Rauch
			float life = (t * 0.011f + i / 5f) % 1f, sz = (1 + life * 3) * on, a = 0.11f * s(life * Math.PI);
			f.ball(s(t * 0.03 + i * 2) * 3 * life, 8 - life * 32, fz - life * 3, sz, sz * 1.5f, sz, 8, 6, true, (u, q) -> Cosmetics.alpha(0xFFD5D8DE, a * s(q * Math.PI)));
		}
		f.submit(sink, pose);
		pose.popPose();
		// Stock mit Marshmallow: wird langsam braun
		org.joml.Vector3f h = at(rightArm, -1, 9.6f, 0);
		float ex = h.x + (0.6f + side * 0.8f - h.x) * 0.9f, ey = Math.min(h.y + 0.4f, 14), ez = Math.max(fz + 5.5f, h.z - 13);
		Soft st = new Soft(light);
		st.tube(new float[]{h.x, h.y + 1, h.z + 2.5f, (h.x + ex) / 2, (h.y + ey) / 2 + 0.3f, (h.z + ez) / 2, ex, ey, ez}, new float[]{0.42f * w, 0.36f * w, 0.24f * w},
				new int[]{0xFF6B4A2C, 0xFF6B4A2C, 0xFF8A6540}, 6, false);
		float brown = EmotesNew.in01((t % 440) / 420f);
		st.submit(sink, pose);
		RigDraw.prop("marsh:" + Math.min(4, (int) (brown * 5)), pose, sink, t, light, ex, ey, ez - 0.8f, w);
	}

	// ---------- Zaubertrick ----------

	private static void magic(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, float t, float w, int light) {
		org.joml.Vector3f h = at(leftArm, 1, 10.5f, -1);
		float hx = h.x - 2.4f, hy = h.y - 1.2f, hz = h.z - 2.2f;
		// Zylinder mit der Oeffnung nach oben
		RigDraw.prop("hat", pose, sink, t, light, hx, hy - 6.2f, hz, w);
		// Stab in der rechten Hand
		pose.pushPose();
		rightArm.translateAndRotate(pose);
		RigDraw.prop("wand", pose, sink, t, light, -1, 9.65f, 0, w);
		pose.popPose();
		Soft fx = new Soft(Cosmetics.FULL_BRIGHT);
		float d = t - EmotesNew.MAGIC_POOF, d2 = t - EmotesNew.MAGIC_HIDE;
		if (t > 12 && t < EmotesNew.MAGIC_POOF) { // Sterne rieseln vom Stab
			org.joml.Vector3f tip = at(rightArm, -1, 9.6f, -8.5f);
			for (int i = 0; i < 7; i++) {
				float life = (t * 0.07f + i / 7f) % 1f;
				EmoteFx.star(fx, tip.x + (rnd(i) - 0.5f) * 5 * life, tip.y + life * 7, tip.z + (rnd(i + 5) - 0.5f) * 5 * life, 1.2f * s(life * Math.PI) * w, i % 2 == 0 ? 0xFFFFE27A : 0xFFFFFFFF);
			}
		}
		for (float q : new float[]{d, d2}) { // Rauchwoelkchen beim Auftauchen und Verschwinden
			if (q >= 0 && q < 18) {
				float f = q / 18f, e = 1 - (1 - f) * (1 - f);
				for (int i = 0; i < 12; i++) {
					double an = i * Math.PI / 6 + rnd(i);
					float r = 2 + e * (4 + rnd(i + 2) * 4), sz = (1.8f + rnd(i + 6)) * (1 - f) * w, al = 0.85f * (1 - f);
					int col = i % 3 == 0 ? 0xFFD9C6FF : 0xFFF4F2FF;
					fx.ball(hx + c(an) * r, hy - 6 - e * 6 * rnd(i + 11), hz + s(an) * r, sz, sz, sz, 7, 5, true, (u, v) -> Cosmetics.alpha(col, al));
				}
			}
		}
		fx.submit(sink, pose);
		// Hase
		float up = EmotesNew.ramp(t, EmotesNew.MAGIC_POOF + 2, EmotesNew.MAGIC_POOF + 14) * (1 - EmotesNew.ramp(t, EmotesNew.MAGIC_HIDE - 6, EmotesNew.MAGIC_HIDE + 2));
		if (up > 0.02f) {
			float bounce = 1.1f * EmotesNew.bell(t, EmotesNew.MAGIC_POOF + 10, EmotesNew.MAGIC_POOF + 20);
			pose.pushPose();
			pose.translate(hx * PX, (hy - 1.5f - 5.6f * up - bounce) * PX, hz * PX);
			pose.mulPose(Axis.YP.rotationDegrees(24 * s(t * 0.12)));
			RigDraw.prop("rabbit", pose, sink, t, light);
			pose.popPose();
		}
	}

	// ---------- Lichtklinge ----------

	private static void blade(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, float t, float w) {
		float x = t % 120, len = 23 * EmotesNew.ramp(t, 2, 12) * w;
		pose.pushPose();
		rightArm.translateAndRotate(pose);
		pose.translate(-1 * PX, 9.8f * PX, 0);
		float spin = x < 64 ? -(float) Math.toDegrees(x / 64 * Math.PI * 12) * 1f : 0;
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		// Nachleuchten: Faecher hinter der Klinge
		float fast = EmotesNew.ramp(x, 1, 8) * (1 - EmotesNew.ramp(x, 56, 64));
		if (fast > 0.02f) {
			int n = 18;
			for (int i = 0; i < n; i++) {
				double a = Math.toRadians(spin) + i * 0.105, b = a + 0.105;
				float k0 = 1 - i / (float) n, k1 = 1 - (i + 1) / (float) n;
				int c0 = Cosmetics.alpha(0xFF9CD2FF, 0.42f * k0 * k0 * fast), c1 = Cosmetics.alpha(0xFF9CD2FF, 0.42f * k1 * k1 * fast);
				float in = 4, out = len + 3;
				m.quad(new float[]{0, -s(a) * in, -c(a) * in}, new float[]{0, -s(a) * out, -c(a) * out}, new float[]{0, -s(b) * out, -c(b) * out},
						new float[]{0, -s(b) * in, -c(b) * in}, c0 & 0x40FFFFFF, c0, c1, c1 & 0x40FFFFFF, true);
			}
		}
		m.submit(sink, pose);
		pose.mulPose(Axis.XP.rotationDegrees(spin));
		RigDraw.prop("hilt", pose, sink, t, Cosmetics.FULL_BRIGHT);
		if (len > 0.5f) {
			pose.translate(0, 0, -3.2f * PX);
			pose.scale(1 + 0.05f * s(t * 2.4), 1 + 0.05f * s(t * 2.4), len / 24);
			RigDraw.prop("beam", pose, sink, t, Cosmetics.FULL_BRIGHT);
		}
		pose.popPose();
	}

	// ---------- Basketball ----------

	private static void basketball(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, float t, float w, int light) {
		float x = t % EmotesNew.BALL_LOOP, r = 3.5f, bx, by, bz, sq = 1, spin;
		org.joml.Vector3f h = at(rightArm, -1, 10.5f, 0);
		float spinAt = EmotesNew.BALL_SPIN, thr = EmotesNew.BALL_THROW;
		if (x < spinAt - 4) {
			float q = EmotesNew.dribble(x);
			bx = h.x;
			bz = h.z - 1;
			by = lerp(24 - r, h.y + r, q);
			sq = q < 0.06f ? 0.78f + q * 3.6f : 1;
			spin = x * 9;
		} else if (x < thr) {
			float k = EmotesNew.ramp(x, spinAt - 4, spinAt + 5);
			bx = lerp(h.x, h.x, k);
			by = lerp(h.y + r, h.y - r - 0.8f, k);
			bz = h.z;
			spin = x * 34;
		} else {
			// hochwerfen und wieder fangen
			float f = (x - thr) / (EmotesNew.BALL_LOOP - thr);
			float y0 = -8 - r, arc = 4 * f * (1 - f);
			bx = lerp(-6, h.x, f);
			bz = lerp(-1, h.z - 1, f);
			by = lerp(y0, h.y + r, f * f) - 36 * arc;
			spin = x * 14;
		}
		Soft sh = new Soft(light);
		float hgt = Math.max(0, 24 - r - by);
		disc(sh, bx, bz, 3.4f + hgt * 0.05f, 23.85f, Cosmetics.alpha(0xFF000000, 0.45f * w / (1 + hgt * 0.06f)), false);
		sh.submit(sink, pose);
		pose.pushPose();
		pose.translate(bx * PX, (by + r * (1 - sq)) * PX, bz * PX);
		boolean finger = x >= spinAt - 4 && x < thr;
		pose.mulPose(finger ? Axis.YP.rotationDegrees(spin) : Axis.XP.rotationDegrees(-spin));
		pose.scale(w / (float) Math.sqrt(sq), w * sq, w / (float) Math.sqrt(sq));
		RigDraw.prop("ball", pose, sink, t, light);
		pose.popPose();
	}

	// ---------- Tornado ----------

	private static void tornado(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		float k = EmotesNew.ramp(t, 8, 34) * (1 - EmotesNew.ramp(t, 72, 90)) * w;
		if (k < 0.01f) {
			return;
		}
		Soft m = new Soft(Cosmetics.FULL_BRIGHT);
		// Trichter aus Windbaendern: unten schmal, oben breit
		for (int b = 0; b < 20; b++) {
			int n = 20;
			float[] p = new float[n * 3], r = new float[n];
			int[] col = new int[n];
			float base = b / 20f;
			for (int i = 0; i < n; i++) {
				float f = i / (float) (n - 1), h = (base + f * 0.24f + t * 0.006f) % 1f;
				double a = -t * 0.55 * (1.3 - h * 0.6) + b * 2.4 - f * 3.4;
				float rad = (4 + 17 * h * h + 5 * h) * (0.35f + 0.65f * k), fade = s(Math.PI * f) * Math.min(1, Math.min(h, 1 - h) * 7);
				p[i * 3] = c(a) * rad + s(t * 0.12 + h * 5) * 2 * h;
				p[i * 3 + 1] = 23.5f - h * 48 * k;
				p[i * 3 + 2] = s(a) * rad + c(t * 0.1 + h * 5) * 2 * h;
				r[i] = (0.5f + 1.5f * h) * fade * k + 0.01f;
				col[i] = Cosmetics.alpha(b % 3 == 0 ? 0xFFFFFFFF : 0xFFC9D4E6, 0.5f * fade * k);
			}
			m.tube(p, r, col, 5, true);
		}
		m.submit(sink, pose);
		// Bloecke und Blaetter fliegen mit
		int[] junk = {0xFF6B8F3A, 0xFF7A5A3A, 0xFF8A8D94, 0xFF9DBB54, 0xFFB4753C};
		for (int i = 0; i < 12; i++) {
			float h = (rnd(i) + t * 0.008f) % 1f;
			double a = -t * (0.34 + 0.1 * rnd(i + 3)) + i * 1.9;
			float rad = (8 + 17 * h) * k, sz = (0.6f + rnd(i + 6) * 0.8f) * k * Math.min(1, Math.min(h, 1 - h) * 6);
			pose.pushPose();
			pose.translate(c(a) * rad * PX, (23 - h * 42) * PX, s(a) * rad * PX);
			pose.mulPose(Axis.YP.rotationDegrees(t * 21 + i * 50));
			pose.mulPose(Axis.XP.rotationDegrees(t * 17 + i * 80));
			new Cosmetics.Mesh(light).add(-sz, -sz, i % 2 == 0 ? -0.1f : -sz, sz, sz, i % 2 == 0 ? 0.1f : sz, junk[i % junk.length]).submit(sink, pose);
			pose.popPose();
		}
		Soft d = new Soft(light);
		for (int i = 0; i < 12; i++) { // Staub am Boden
			float life = (t * 0.05f + rnd(i + 40)) % 1f;
			double a = i * 0.7 - t * 0.2;
			float rad = 5 + life * 14, sz = (1 + life * 1.8f) * k, al = 0.4f * (1 - life);
			d.ball(c(a) * rad, 22.8f - life * 3, s(a) * rad, sz, sz * 0.7f, sz, 7, 5, false, (u, q) -> Cosmetics.alpha(0xFFB8AF9F, al));
		}
		d.submit(sink, pose);
	}

	// ---------- Thron ----------

	private static void throne(PoseStack pose, Cosmetics.Sink sink, float t, float w, int light) {
		float grow = EmotesNew.in01(t / 8f), k = grow * w * (1 + 0.2f * EmotesNew.bell(t, 4, 14));
		pose.pushPose();
		pose.translate(0, 24 * PX, 0);
		pose.scale(0.4f + 0.6f * k, k, 0.4f + 0.6f * k);
		pose.translate(0, -24 * PX, 0);
		RigDraw.prop("throne", pose, sink, t, light);
		pose.popPose();
		// Funkeln auf dem Gold
		Soft f = new Soft(Cosmetics.FULL_BRIGHT);
		for (int i = 0; i < 6; i++) {
			float p = t * 0.03f + i / 6f, life = p % 1f;
			int g = (int) p * 11 + i;
			EmoteFx.star(f, (rnd(g) - 0.5f) * 19, -12 + rnd(g + 4) * 26, 2.2f - rnd(g + 8) * 1.2f, 1.7f * s(life * Math.PI) * w, 0xFFFFF3C4);
		}
		f.submit(sink, pose);
	}

	// ---------- Jonglieren ----------

	private static void juggle(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, float t, float w, int light) {
		org.joml.Vector3f r = at(rightArm, -1, 9.5f, -2.6f), l = at(leftArm, 1, 9.5f, -2.6f);
		for (int i = 0; i < 3; i++) {
			float p = (t * EmotesNew.JUGGLE * 1.5f + i / 3f) % 1f; // ein Umlauf: rechts hoch, links fangen, links hoch, rechts fangen
			boolean toLeft = p < 0.5f;
			float f = (p % 0.5f) * 2, x, y, z;
			org.joml.Vector3f a = toLeft ? r : l, b = toLeft ? l : r;
			if (f < 0.16f) {
				x = a.x;
				y = a.y - 1;
				z = a.z;
			} else {
				float q = (f - 0.16f) / 0.84f;
				x = lerp(a.x, b.x, q) * (1 - 0.35f * s(q * Math.PI));
				y = lerp(a.y, b.y, q) - 1 - 21 * 4 * q * (1 - q);
				z = lerp(a.z, b.z, q);
			}
			pose.pushPose();
			pose.translate(x * PX, y * PX, z * PX);
			pose.mulPose(Axis.XP.rotationDegrees(t * 14 + i * 60));
			pose.mulPose(Axis.ZP.rotationDegrees(t * 9 + i * 40));
			pose.scale(w, w, w);
			RigDraw.prop("toy:" + i, pose, sink, t, light);
			pose.popPose();
		}
	}

	// ---------- Angeln ----------

	private static void fishing(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, float t, float w, int light) {
		float x = t % EmotesNew.FISH_LOOP, bite = EmotesNew.bell(x, EmotesNew.FISH_BITE, EmotesNew.FISH_PULL + 2), pull = x - EmotesNew.FISH_PULL;
		float wz = -38;
		// Teich
		Soft pond = new Soft(light);
		RigDraw.prop("pond", pose, sink, t, light, 0, 23.7f, wz, w);
		boolean wet = pull < 0;
		float by = 23.2f + 0.3f * s(t * 0.15) + 1.5f * Math.abs(s(x * 0.9)) * bite;
		for (int k = 0; k < 2; k++) { // Wellenringe am Schwimmer
			float life = ((t * (bite > 0 ? 0.09f : 0.025f)) + k * 0.5f) % 1f;
			int q = 20;
			for (int i = 0; i < q && wet; i++) {
				double a = i * Math.PI * 2 / q, b = (i + 1) * Math.PI * 2 / q;
				float r0 = 1.4f + life * 6, r1 = r0 + 0.5f;
				int col = Cosmetics.alpha(0xFFFFFFFF, 0.55f * (1 - life) * w);
				pond.quad(new float[]{c(a) * r0, 23.62f, wz + s(a) * r0}, new float[]{c(b) * r0, 23.62f, wz + s(b) * r0}, new float[]{c(b) * r1, 23.62f, wz + s(b) * r1},
						new float[]{c(a) * r1, 23.62f, wz + s(a) * r1}, col, col, col, col, true);
			}
		}
		// Rute: biegt sich beim Biss
		org.joml.Vector3f h = at(rightArm, -1, 10, 0), dir = at(rightArm, -1, 12, -19).sub(h);
		dir.normalize();
		float bend = 0.35f * bite + 0.5f * EmotesNew.bell(pull, 0, 14);
		int rn = 8;
		float[] p = new float[rn * 3], rad = new float[rn];
		int[] col = new int[rn];
		for (int i = 0; i < rn; i++) {
			float f = i / (float) (rn - 1), len = 27 * f * w - 3;
			p[i * 3] = h.x + dir.x * len;
			p[i * 3 + 1] = h.y + dir.y * len + bend * f * f * 12;
			p[i * 3 + 2] = h.z + dir.z * len - bend * f * f * 5;
			rad[i] = lerp(0.62f, 0.16f, f);
			col[i] = f < 0.2f ? 0xFF2B2B30 : 0xFF8C5B33;
		}
		pond.tube(p, rad, col, 6, false);
		// Schnur zum Schwimmer bzw. zum Fisch
		float tx = p[rn * 3 - 3], ty = p[rn * 3 - 2], tz = p[rn * 3 - 1], ex = 0, ey = by, ez = wz;
		if (!wet) {
			float f = EmotesNew.in01(pull / 16f), hang = EmotesNew.in01((pull - 16) / 6f);
			ex = lerp(0, tx, f);
			ez = lerp(wz, tz - 1, f);
			ey = lerp(23, ty + 9, f) - 13 * 4 * f * (1 - f);
			ex += 1.6f * s(pull * 0.5) * hang;
		}
		int ln = 9;
		float[] q = new float[ln * 3], lr = new float[ln];
		int[] lc = new int[ln];
		for (int i = 0; i < ln; i++) {
			float f = i / (float) (ln - 1);
			q[i * 3] = lerp(tx, ex, f);
			q[i * 3 + 1] = lerp(ty, ey, f) + (wet ? 4 * (1 - bite) * f * (1 - f) * 2.4f : 0);
			q[i * 3 + 2] = lerp(tz, ez, f);
			lr[i] = 0.07f;
			lc[i] = 0xFFF2F4F8;
		}
		pond.tube(q, lr, lc, 4, false);
		pond.submit(sink, pose);
		if (wet) {
			RigDraw.prop("bobber", pose, sink, t, light, ex, by - 0.4f, ez, w);
		}
		if (!wet && x < EmotesNew.FISH_LOOP - 6) {
			pose.pushPose();
			pose.translate(ex * PX, (ey + 0.4f) * PX, ez * PX);
			pose.mulPose(Axis.XP.rotationDegrees(-82));
			pose.mulPose(Axis.YP.rotationDegrees(26 * s(pull * 1.3)));
			RigDraw.prop("fish", pose, sink, pull, light);
			pose.popPose();
		}
	}

	// ---------- Buch ----------

	private static void book(PoseStack pose, Cosmetics.Sink sink, ModelPart rightArm, ModelPart leftArm, float t, float w, int light) {
		org.joml.Vector3f r = at(rightArm, 0.4f, 10.2f, -1), l = at(leftArm, -0.4f, 10.2f, -1);
		float bx = (float) (l.x - 3.6), by = l.y - 1.2f, bz = l.z - 0.6f;
		pose.pushPose();
		pose.translate(bx * PX, by * PX, bz * PX);
		pose.mulPose(Axis.XP.rotationDegrees(48)); // zum Gesicht geneigt
		pose.scale(w, w, w);
		RigDraw.prop("book", pose, sink, t, light);
		float turn = EmotesNew.ramp(t % 70, 50, 66);
		if (turn > 0 && turn < 1) { // Seite blaettert um
			pose.pushPose();
			pose.translate(0, -0.3f * PX, 0);
			pose.mulPose(Axis.ZP.rotationDegrees(-11 - 158 * turn));
			RigDraw.prop("page", pose, sink, t, light);
			pose.popPose();
		}
		pose.popPose();
	}
}
