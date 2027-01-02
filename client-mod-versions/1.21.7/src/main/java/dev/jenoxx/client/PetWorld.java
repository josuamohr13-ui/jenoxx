package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Haustiere in der Welt. Sie haengen nicht am Spieler, sondern bewegen sich wie ein Minecraft-Tier: eigene Position, Schwerkraft,
 * Zusammenstoesse mit Bloecken, laufen dem Besitzer hinterher, springen Bloecke hoch, schwimmen oder fliegen mit Schwung.
 * Gerechnet wird je Tick (wie bei echten Tieren), gezeichnet dazwischen weich. Nur auf der Schulter und in den Menues
 * zeichnet sie weiter {@link Cosmetics}.
 */
public final class PetWorld {
	/** Huepfen statt laufen. */
	private static final Set<String> HOPPERS = Set.of("slime_pet", "cube");
	private static final double HALF = 0.22, TALL = 0.4;

	private static final Map<Integer, Pet> ALL = new HashMap<>();
	private static Level level;

	private PetWorld() {}

	private static final class Pet {
		final Motion mo;
		String id;
		boolean flies, low;
		double x, y, z, ox, oy, oz, vx, vy, vz;
		float yaw, oyaw, roll, oroll, pitch, opitch, gait, ogait, move, omove, squash, osquash, show, oshow;
		boolean ground, bumped, following, hidden, climbs;
		int stuck, ownerAir, wait, age;
		double base, wx, wz, floor;
		/** Fertig geformte Figur und Schatten, werden hoechstens 60-mal je Sekunde neu gerechnet. */
		final Take body = new Take(), shade = new Take();
		/** Teile mit eigener Textur. */
		final Map<net.minecraft.resources.ResourceLocation, Take> pics = new HashMap<>();
		String shaped, pictured;
		long shapedAt;
		double detailAt = -9;

		Pet(int owner) {
			mo = Motion.forPet(owner);
		}

		AABB box() {
			return new AABB(x - HALF, y, z - HALF, x + HALF, y + TALL, z + HALF);
		}

		void put(Vec3 p) {
			x = ox = p.x;
			y = oy = p.y;
			z = oz = p.z;
			vx = vy = vz = 0;
			show = oshow = 0;
			stuck = 0;
			following = false;
			wait = 60;
		}
	}

	/** Nur fuer Tests: Lage des eigenen Tiers. */
	static String debug(int owner) {
		Pet p = ALL.get(owner);
		return p == null ? "none" : String.format(java.util.Locale.ROOT, "%.2f %.2f %.2f ground=%b bump=%b stuck=%d", p.x, p.y, p.z, p.ground, p.bumped, p.stuck);
	}

	static void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			ALL.clear();
		}
		if (mc.level == null || mc.level.getGameTime() % 40 == 0) {
			Art.sweep();
		}
		if (level == null || mc.isPaused()) {
			return;
		}
		Set<Integer> keep = new HashSet<>();
		for (Player owner : mc.level.players()) {
			String id = Cosmetics.loadoutFor(owner.getId()).get(Cosmetics.Slot.PET);
			if (id == null || owner.isSpectator()) {
				continue;
			}
			int at = id.indexOf('@');
			int mode = at > 0 ? "fws".indexOf(id.charAt(at + 1)) : owner == mc.player ? Cosmetics.petMode(id) : Cosmetics.defaultPetMode(id);
			if (mode == Cosmetics.PET_SHOULDER) {
				continue;
			}
			id = at > 0 ? id.substring(0, at) : id;
			Pet p = ALL.get(owner.getId());
			if (p == null) {
				ALL.put(owner.getId(), p = new Pet(owner.getId()));
				p.base = owner.getY();
				p.yaw = p.oyaw = owner.getYRot();
				p.put(spot(owner));
			}
			p.id = id;
			p.low = mode == Cosmetics.PET_WALK;
			p.flies = !p.low || Cosmetics.FLOATERS.contains(id);
			keep.add(owner.getId());
			step(p, owner);
		}
		ALL.keySet().retainAll(keep);
	}

	// ---------- Bewegung ----------

	private static void step(Pet p, Player o) {
		p.age++;
		p.ox = p.x;
		p.oy = p.y;
		p.oz = p.z;
		p.oyaw = p.yaw;
		p.oroll = p.roll;
		p.opitch = p.pitch;
		p.ogait = p.gait;
		p.omove = p.move;
		p.osquash = p.squash;
		p.oshow = p.show;
		double ovx = o.getX() - o.xo, ovz = o.getZ() - o.zo;
		if (ovx * ovx + ovz * ovz > 9) {
			ovx = ovz = 0;
		}
		p.ownerAir = o.onGround() || o.isInWater() || o.isPassenger() ? 0 : p.ownerAir + 1;
		if (p.flies) {
			fly(p, o, ovx, ovz);
		} else {
			walk(p, o, Math.sqrt(ovx * ovx + ovz * ovz));
		}
		p.show = Mth.clamp(p.show + (p.hidden ? -0.2f : 0.16f), 0, 1);

		double dx = p.x - p.ox, dy = p.y - p.oy, dz = p.z - p.oz, sp = Math.sqrt(dx * dx + dz * dz);
		if (sp > 2) {
			dx = dy = dz = sp = 0; // gerade versetzt worden
		}
		boolean stands = p.flies || p.ground;
		p.gait += (float) Math.min(1.15, sp * 3.4) * (stands ? 1 : 0.25f);
		p.move += ((float) Math.min(1, sp * 6.5) - p.move) * 0.4f;
		float r = p.yaw * Mth.DEG_TO_RAD, sin = Mth.sin(r), cos = Mth.cos(r);
		p.mo.drive((float) -(dx * cos + dz * sin) * 16, (float) dy * 16, (float) (-dx * sin + dz * cos) * 16);
		Vec3 down = Entity.collideBoundingBox(o, new Vec3(0, -4, 0), p.box(), level, List.of());
		p.floor = -down.y;
	}

	private static void turn(Pet p, float to, float max) {
		p.yaw += Mth.clamp(Mth.wrapDegrees(to - p.yaw), -max, max);
	}

	private static float angle(double dx, double dz) {
		return (float) (Math.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
	}

	/** Platz neben dem Besitzer: side nach rechts, back nach hinten (Bloecke). */
	private static double[] beside(Player o, double side, double back) {
		double r = o.yBodyRot * Mth.DEG_TO_RAD, sin = Math.sin(r), cos = Math.cos(r);
		return new double[]{o.getX() - cos * side + sin * back, o.getZ() - sin * side - cos * back};
	}

	/** Verschieben mit Zusammenstoessen; kleine Stufen (Platten, Treppen) laeuft es einfach hoch. */
	private static void slide(Pet p, Player o, boolean steps) {
		Vec3 want = new Vec3(p.vx, p.vy, p.vz);
		Vec3 got = Entity.collideBoundingBox(o, want, p.box(), level, List.of());
		boolean side = Math.abs(got.x - want.x) > 1e-5 || Math.abs(got.z - want.z) > 1e-5;
		if (side && steps && p.ground) {
			double up = Entity.collideBoundingBox(o, new Vec3(0, 0.6, 0), p.box(), level, List.of()).y;
			AABB high = p.box().move(0, up, 0);
			Vec3 flat = Entity.collideBoundingBox(o, new Vec3(want.x, 0, want.z), high, level, List.of());
			if (flat.x * flat.x + flat.z * flat.z > got.x * got.x + got.z * got.z + 1e-6) {
				double fall = Entity.collideBoundingBox(o, new Vec3(0, -up, 0), high.move(flat.x, 0, flat.z), level, List.of()).y;
				got = new Vec3(flat.x, up + fall, flat.z);
				side = false;
				p.vy = 0;
				want = new Vec3(want.x, got.y, want.z);
			}
		}
		p.x += got.x;
		p.y += got.y;
		p.z += got.z;
		boolean was = p.ground;
		p.ground = want.y < 0 && got.y > want.y + 1e-7 || want.y >= 0 && was && got.y >= 0 && p.vy == 0;
		if (p.ground && !was && p.vy < -0.15) {
			p.squash = (float) Math.min(1, -p.vy * 2.2); // aufgekommen
		}
		if (Math.abs(got.y - want.y) > 1e-7) {
			p.vy = 0;
		}
		if (Math.abs(got.x - want.x) > 1e-5) {
			p.vx = 0;
		}
		if (Math.abs(got.z - want.z) > 1e-5) {
			p.vz = 0;
		}
		p.bumped = side;
	}

	private static void walk(Pet p, Player o, double ownerSpeed) {
		p.squash *= 0.72f;
		double fx = o.getX() - p.x, fy = o.getY() - p.y, fz = o.getZ() - p.z;
		double away = Math.sqrt(fx * fx + fz * fz);
		boolean flying = p.ownerAir > 30; // Elytra, Kreativ-Flug, langer Sturz: unten kann es nicht mithalten
		if (flying && (Math.abs(fy) > 3 || away > 10)) {
			p.hidden = true;
			return;
		}
		if (p.hidden && flying) {
			return;
		}
		if (p.hidden || away > 16 || Math.abs(fy) > 10 || p.stuck > 50) {
			p.hidden = false;
			p.put(spot(o));
			return;
		}

		// Wohin? Dem Besitzer nach, oder ein wenig umherlaufen
		double[] heel = beside(o, 1.25, ownerSpeed > 0.05 ? -0.9 : -0.2);
		double tx, tz, speed;
		double hx = heel[0] - p.x, hz = heel[1] - p.z, toHeel = Math.sqrt(hx * hx + hz * hz);
		if (away > 2.8 || ownerSpeed > 0.05 && toHeel > 1.1) {
			p.following = true;
		} else if (toHeel < 0.45 && ownerSpeed < 0.03 || ownerSpeed < 0.03 && away < 1.6) {
			p.following = false;
		}
		if (p.following) {
			tx = hx;
			tz = hz;
			speed = Math.min(0.62, ownerSpeed + 0.05 + Math.max(0, toHeel - 0.3) * 0.1);
			p.wait = 50 + (int) (Math.random() * 90);
		} else {
			if (--p.wait <= 0) { // neues Ziel in der Naehe
				double a = Math.random() * Math.PI * 2, d = 1.1 + Math.random() * 1.3;
				p.wx = o.getX() + Math.cos(a) * d;
				p.wz = o.getZ() + Math.sin(a) * d;
				p.wait = 110 + (int) (Math.random() * 160);
			}
			boolean stroll = p.wait > 60 && p.wx != 0;
			tx = stroll ? p.wx - p.x : 0;
			tz = stroll ? p.wz - p.z : 0;
			speed = 0.085;
			if (tx * tx + tz * tz < 0.09) {
				tx = tz = speed = 0;
				p.wx = 0;
			}
		}
		double len = Math.sqrt(tx * tx + tz * tz);
		boolean go = len > 0.2 && speed > 0;
		double gx = go ? tx / len * speed : 0, gz = go ? tz / len * speed : 0;

		boolean wet = !level.getFluidState(BlockPos.containing(p.x, p.y + 0.18, p.z)).isEmpty();
		if (HOPPERS.contains(p.id) && !wet) {
			hop(p, o, go, gx, gz);
		} else {
			p.climbs &= !p.ground;
			double grip = p.ground || wet || p.climbs ? 0.35 : 0.07; // beim Hochspringen drueckt es sich nach vorn auf den Block
			p.vx += (gx - p.vx) * grip;
			p.vz += (gz - p.vz) * grip;
			if (p.ground && go) {
				if (p.bumped && free(p, o, gx, gz, 1.05) || gap(p, o, gx, gz, fy)) {
					p.vy = 0.42; // Block hoch oder ueber eine Luecke
					p.climbs = true;
					p.ground = false;
				}
			}
		}
		p.stuck = p.following && p.bumped && p.ground ? p.stuck + 1 : Math.max(0, p.stuck - 1);
		if (wet) {
			p.vy += (0.07 - p.vy) * 0.25; // schwimmt oben
			if (p.bumped) {
				p.vy = 0.26;
			}
		}
		slide(p, o, true);
		if (!wet) {
			p.vy = (p.vy - 0.08) * 0.98; // wie Minecraft: erst bewegen, dann Schwerkraft - so reicht ein Sprung ueber einen Block
		}

		if (go) {
			turn(p, angle(gx, gz), 24);
		} else if (Math.abs(Mth.wrapDegrees(angle(fx, fz) - p.yaw)) > 35 || p.age % 90 < 12) {
			turn(p, angle(fx, fz), 9); // schaut den Besitzer an
		}
		p.roll = 0;
		p.pitch += ((p.ground || wet ? 0 : (float) Mth.clamp(p.vy * -55, -18, 22)) - p.pitch) * 0.4f;
	}

	/** Schleim und Wuerfel: kurze Spruenge mit Pause dazwischen. */
	private static void hop(Pet p, Player o, boolean go, double gx, double gz) {
		if (!p.ground) {
			double k = p.climbs ? 0.35 : 0.12;
			p.vx += (gx * 1.5 - p.vx) * k;
			p.vz += (gz * 1.5 - p.vz) * k;
			return;
		}
		p.vx *= 0.4;
		p.vz *= 0.4;
		if (go && p.squash < 0.12f) {
			p.climbs = wall(p, o, gx, gz) && free(p, o, gx, gz, 1.05);
			p.vy = p.climbs ? 0.42 : 0.24;
			p.vx = gx * 1.5;
			p.vz = gz * 1.5;
			p.ground = false;
		}
	}

	/** Steht direkt vor ihm ein Block? */
	private static boolean wall(Pet p, Player o, double gx, double gz) {
		double l = Math.sqrt(gx * gx + gz * gz);
		Vec3 ahead = new Vec3(gx / l * 0.6, 0, gz / l * 0.6), got = Entity.collideBoundingBox(o, ahead, p.box(), level, List.of());
		return Math.abs(got.x - ahead.x) > 1e-5 || Math.abs(got.z - ahead.z) > 1e-5;
	}

	/** Ist der Weg nach vorn frei, wenn es so hoch springt? */
	private static boolean free(Pet p, Player o, double gx, double gz, double up) {
		double l = Math.sqrt(gx * gx + gz * gz);
		Vec3 ahead = new Vec3(gx / l * 0.4, 0, gz / l * 0.4);
		double rise = Entity.collideBoundingBox(o, new Vec3(0, up, 0), p.box(), level, List.of()).y;
		Vec3 got = Entity.collideBoundingBox(o, ahead, p.box().move(0, rise, 0), level, List.of());
		return got.x * got.x + got.z * got.z > 0.02;
	}

	/** Luecke vor den Fuessen und der Besitzer ist nicht unten: drueberspringen. */
	private static boolean gap(Pet p, Player o, double gx, double gz, double ownerUp) {
		double l = Math.sqrt(gx * gx + gz * gz);
		if (ownerUp < -0.8 || l < 0.1) {
			return false;
		}
		AABB next = p.box().move(gx / l * 0.55, 0.02, gz / l * 0.55);
		return Entity.collideBoundingBox(o, new Vec3(0, -1.3, 0), next, level, List.of()).y < -1.25;
	}

	private static void fly(Pet p, Player o, double ovx, double ovz) {
		p.hidden = false;
		p.squash = 0;
		// Springt der Besitzer nur kurz, bleibt die Flughoehe gleich
		double lift = o.getY() - p.base;
		if (p.ownerAir == 0 || p.ownerAir > 14 || lift < -0.1 || lift > 1.4) {
			p.base += lift * (Math.abs(lift) > 3 ? 0.5 : 0.24);
		}
		boolean calm = ovx * ovx + ovz * ovz < 0.0009;
		double sway = Math.sin(p.age * 0.021) * (calm ? 0.9 : 0.25);
		double[] at = beside(o, 1.25 * Math.cos(sway), (calm ? -0.3 : -0.9) + 1.0 * Math.sin(sway) * (calm ? 1 : 0.3));
		double ty = p.base + (p.low ? 0.4 : 1.35) + Math.sin(p.age * 0.06) * 0.09;
		double dx = at[0] - p.x, dy = ty - p.y, dz = at[1] - p.z, d2 = dx * dx + dy * dy + dz * dz;
		if (d2 > 400 || p.stuck > 40) {
			p.put(new Vec3(at[0], ty, at[1]));
			p.base = o.getY();
			return;
		}
		double catchUp = 0.12;
		p.vx += (ovx * 0.92 + dx * catchUp - p.vx) * 0.17;
		p.vy += (dy * 0.14 - p.vy) * 0.2;
		p.vz += (ovz * 0.92 + dz * catchUp - p.vz) * 0.17;
		if (p.bumped) {
			p.vy = Math.max(p.vy, 0.12); // ueber das Hindernis steigen
			p.stuck += d2 > 4 ? 1 : 0;
		} else {
			p.stuck = Math.max(0, p.stuck - 1);
		}
		slide(p, o, false);
		double sp = Math.sqrt(p.vx * p.vx + p.vz * p.vz);
		float before = p.yaw;
		if (sp > 0.05) {
			turn(p, angle(p.vx, p.vz), 14);
		} else {
			turn(p, p.age % 220 < 70 ? angle(o.getX() - p.x, o.getZ() - p.z) : o.getYRot(), 5);
		}
		p.roll += (Mth.clamp((p.yaw - before) * 2.2f, -26, 26) - p.roll) * 0.25f;
		p.pitch += ((float) Mth.clamp(sp * 55 - p.vy * 60, -24, 28) - p.pitch) * 0.25f;
	}

	/** Freier Platz auf dem Boden neben dem Besitzer. */
	private static Vec3 spot(Player o) {
		for (int i = 0; i < 8; i++) {
			double a = i * 2.4, d = 1.2;
			double[] b = beside(o, Math.cos(a) * d, Math.sin(a) * d);
			AABB box = new AABB(b[0] - HALF, o.getY() + 0.05, b[1] - HALF, b[0] + HALF, o.getY() + 0.05 + TALL, b[1] + HALF);
			if (level.noCollision(box)) {
				double fall = Entity.collideBoundingBox(o, new Vec3(0, -2, 0), box, level, List.of()).y;
				if (fall > -1.99) {
					return new Vec3(b[0], o.getY() + 0.05 + fall, b[1]);
				}
			}
		}
		return new Vec3(o.getX(), o.getY(), o.getZ());
	}

	// ---------- Zeichnen ----------

	public static void render(WorldRenderContext ctx) {
		EmoteSound.frame();
		Minecraft mc = Minecraft.getInstance();
		PoseStack pose = ctx.matrixStack();
		MultiBufferSource src = ctx.consumers();
		if (pose != null && src != null && mc.level != null) {
			Tv.world(pose, src, Gfx.camPos(mc));
		}
		if (ALL.isEmpty() || pose == null || src == null || mc.level == null || mc.level != level) {
			return;
		}
		Vec3 cam = ctx.camera().getPosition();
		float pt = ctx.tickCounter().getGameTimeDeltaPartialTick(false);
		boolean first = mc.options.getCameraType().isFirstPerson();
		Vector3f look = ctx.camera().getLookVector();
		double half = Math.toRadians(Math.min(160, mc.options.fov().get() * 1.4) / 2), asp = mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight());
		double tan = Math.tan(half) * Math.sqrt(1 + asp * asp), cos = 1 / Math.sqrt(1 + tan * tan), back = 1.2 / Math.max(0.2, Math.sqrt(1 - cos * cos));
		long now = System.nanoTime();
		VertexConsumer vc = null;
		java.util.List<PoseStack.Pose> glowAt = new java.util.ArrayList<>();
		java.util.List<Take> glow = new java.util.ArrayList<>();
		Map<net.minecraft.resources.ResourceLocation, java.util.List<Take>> pics = new HashMap<>();
		Map<net.minecraft.resources.ResourceLocation, java.util.List<PoseStack.Pose>> picAt = new HashMap<>();
		for (Map.Entry<Integer, Pet> e : ALL.entrySet()) {
			Pet p = e.getValue();
			Entity o = mc.level.getEntity(e.getKey());
			float show = Mth.lerp(pt, p.oshow, p.show);
			if (o == null || o.isInvisible() || show < 0.02f || o == mc.player && first && (!Settings.CO_PET_FP.bool() || FirstEmote.on())) {
				continue;
			}
			double x = Mth.lerp(pt, p.ox, p.x), y = Mth.lerp(pt, p.oy, p.y), z = Mth.lerp(pt, p.oz, p.z);
			// nicht im Bild: gar nicht erst zeichnen (Blickkegel, um die Groesse des Tiers nach hinten geschoben)
			double lx = x - cam.x + look.x() * back, ly = y + 0.4 - cam.y + look.y() * back, lz = z - cam.z + look.z() * back;
			if (lx * look.x() + ly * look.y() + lz * look.z() < cos * Math.sqrt(lx * lx + ly * ly + lz * lz)) {
				continue;
			}
			double far = Math.sqrt((x - cam.x) * (x - cam.x) + (y - cam.y) * (y - cam.y) + (z - cam.z) * (z - cam.z));
			if (Crowd.skipSmall(e.getKey(), far * far) || far > 3 && FarCull.covered(e.getKey())) {
				continue;
			}
			if (vc == null) {
				vc = src.getBuffer(Gfx.meshType());
			}
			if (!p.id.equals(p.shaped) || now - p.shapedAt > (far > 10 ? 33_000_000L : 16_000_000L) * Crowd.wait(e.getKey(), far * far)) {
				p.shapedAt = now;
				p.shaped = p.id;
				shape(p, e.getKey(), pt, show, far, Gfx.lightAt(mc.level, BlockPos.containing(x, y + 0.25, z)));
			}
			pose.pushPose();
			pose.translate(x - cam.x, y - cam.y, z - cam.z);
			p.shade.play(vc, pose.last());
			pose.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(pt, p.oyaw, p.yaw)));
			float s = 0.9375f * show * (p.low ? 1.12f : 1);
			pose.scale(s, s, s);
			for (int k = Take.SOLID; k <= Take.GLASS; k++) {
				if (p.body.has(k, true)) {
					p.body.play(vc, pose.last(), k);
				}
			}
			if (!p.pics.isEmpty()) {
				PoseStack.Pose at = pose.last().copy();
				p.pics.forEach((tex, take) -> {
					if (!take.empty()) {
						picAt.computeIfAbsent(tex, k -> new java.util.ArrayList<>()).add(at);
						pics.computeIfAbsent(tex, k -> new java.util.ArrayList<>()).add(take);
					}
				});
			}
			if (p.body.has(Take.GLOW, true)) { // Funken zuletzt, sonst stanzen sie Loecher in das, was dahinter ist
				glowAt.add(pose.last().copy());
				glow.add(p.body);
			}
			pose.popPose();
		}
		if (vc != null && src instanceof MultiBufferSource.BufferSource b) {
			b.endBatch(Gfx.meshType());
			pics.forEach((tex, list) -> {
				VertexConsumer to = src.getBuffer(Gfx.meshType(tex));
				for (int i = 0; i < list.size(); i++) {
					list.get(i).play(to, picAt.get(tex).get(i));
				}
				b.endBatch(Gfx.meshType(tex));
			});
			if (!glow.isEmpty()) {
				VertexConsumer soft = src.getBuffer(Gfx.glowType());
				for (int i = 0; i < glow.size(); i++) {
					glow.get(i).play(soft, glowAt.get(i), Take.GLOW);
				}
				b.endBatch(Gfx.glowType());
			}
		}
	}

	/** Figur und Schatten formen (ohne Ort, Drehung und Groesse, die kommen in jedem Bild frisch dazu). */
	private static void shape(Pet p, int owner, float pt, float show, double far, int light) {
		long began = System.nanoTime();
		PoseStack pose = new PoseStack();
		Cosmetics.world(pose, light, p.mo);
		p.shade.clear();
		shadow(p, pose, (ps, geo) -> geo.draw(ps.last(), p.shade), show, light);
		p.body.clear();
		if (!p.id.equals(p.pictured)) {
			p.pictured = p.id;
			p.pics.clear();
		}
		p.pics.values().forEach(Take::clear);
		pose.scale(-1, -1, 1);
		float gait = Mth.lerp(pt, p.ogait, p.gait), move = Mth.lerp(pt, p.omove, p.move), sq = Mth.lerp(pt, p.osquash, p.squash);
		pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(pt, p.opitch, p.pitch)));
		pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(pt, p.oroll, p.roll)));
		if (sq > 0.01f) { // Landung: kurz breiter
			float h = 1 - 0.28f * sq;
			pose.scale(1 / Mth.sqrt(h), h, 1 / Mth.sqrt(h));
		}
		if (Math.abs(far - p.detailAt) > 0.7) {
			p.detailAt = far;
		}
		Soft.detail = p.detailAt > 12 ? 0.5f : p.detailAt > 5 ? 0.62f : p.detailAt > 2.2 ? 0.8f : 1;
		Soft.detail = Math.max(0.3f, Soft.detail * Crowd.fine(owner, far * far));
		Cosmetics.look(2);
		try {
			Cosmetics.worldPet(p.id, pose, new Cosmetics.Sink() {
				@Override
				public void submit(PoseStack ps, Cosmetics.Geometry geo) {
					geo.draw(ps.last(), p.body);
				}

				@Override
				public void submit(PoseStack ps, net.minecraft.resources.ResourceLocation texture, Cosmetics.Geometry geo) {
					geo.draw(ps.last(), p.pics.computeIfAbsent(texture, k -> new Take()));
				}
			}, (float) p.mo.time + owner * 7.3f, light, gait, move);
		} finally {
			Cosmetics.look(0);
			Soft.detail = 1;
			float least = Crowd.least(owner, far * far);
			if (least > 0) {
				p.body.thin(least);
			}
			Crowd.shaped(System.nanoTime() - began);
		}
	}

	/** Runder Schatten auf dem Boden, wie bei jedem Tier. */
	private static void shadow(Pet p, PoseStack pose, Cosmetics.Sink sink, float show, int light) {
		if (p.floor > 3.5 || !Minecraft.getInstance().options.entityShadows().get()) {
			return;
		}
		int a = (int) (70 * show * (1 - p.floor / 4));
		float y = (float) -p.floor * 16 + 0.25f;
		Cosmetics.Mesh m = new Cosmetics.Mesh(light);
		float[] w = {1.6f, 2.8f, 3.2f, 2.8f, 1.6f};
		for (int i = 0; i < 5; i++) {
			float z = -3.2f + i * 1.28f;
			m.add(-w[i], y, z, w[i], y + 0.02f, z + 1.28f, a << 24);
		}
		m.submit(sink, pose);
	}
}
