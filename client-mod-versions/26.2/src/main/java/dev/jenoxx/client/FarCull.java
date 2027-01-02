package dev.jenoxx.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;

/** FPS Boost: ab welcher Entfernung kleine Dinge nicht mehr gezeichnet werden (0 = immer zeichnen). */
public final class FarCull {
	/** Ab 1.21.4 merkt sich Minecraft vor dem Zeichnen alles in einem Zustand - erst dort laesst sich der Inhalt weglassen. */
	static final boolean STATES = !java.util.Set.of("1.21", "1.21.1", "1.21.2", "1.21.3").contains(
			net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString());

	private FarCull() {}

	/** Auge und Blick, fuer wenige Millisekunden gemerkt. */
	private static double ex, ey, ez, lx, ly, lz;
	private static long eyeAt;

	private static void eye() {
		long now = System.nanoTime();
		if (now - eyeAt < 3_000_000L) {
			return;
		}
		Entity c = net.minecraft.client.Minecraft.getInstance().getCameraEntity();
		if (c != null) {
			eyeAt = now;
			var p = c.getEyePosition();
			var l = c.getViewVector(1f);
			ex = p.x;
			ey = p.y;
			ez = p.z;
			lx = l.x;
			ly = l.y;
			lz = l.z;
		}
	}

	private static double dist2(double x, double y, double z) {
		eye();
		x -= ex;
		y -= ey;
		z -= ez;
		return x * x + y * y + z * z;
	}

	/** Schaut der Spieler auf diesen Punkt? (Mitte trifft auf etwa einen halben Block genau) */
	private static boolean lookedAt(double x, double y, double z, double size) {
		double d2 = dist2(x, y, z);
		double along = (x - ex) * lx + (y - ey) * ly + (z - ez) * lz;
		return along > 0 && along < 64 && d2 - along * along < size * size;
	}

	/** Truhen, Koepfe, Banner, Schilder ... ab dieser Entfernung weglassen. */
	public static boolean hideBlock(net.minecraft.core.BlockPos p) {
		if (!Settings.FPS_BOOST.enabled) {
			return false;
		}
		int max = Settings.FB_FAR_BLOCKS.get();
		return max > 0 && dist2(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) > (double) max * max;
	}

	/** Schrift auf diesem Schild weglassen? */
	public static boolean hideSignText(net.minecraft.core.BlockPos p) {
		return Settings.FPS_BOOST.enabled && hideDetail(Settings.FB_SIGNS.get(), Settings.FB_SIGN_DIST.get(), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
	}

	/** Inhalt dieses Rahmens weglassen? */
	public static boolean hideFrameContent(Entity e) {
		return Settings.FPS_BOOST.enabled && hideDetail(Settings.FB_FRAMES.get(), Settings.FB_FRAME_DIST.get(), e.getX(), e.getY(), e.getZ());
	}

	private static boolean hideDetail(int mode, int near, double x, double y, double z) {
		return switch (mode) {
			case 1 -> dist2(x, y, z) > (double) near * near;
			case 2 -> !lookedAt(x, y, z, 0.75);
			default -> false;
		};
	}

	public static boolean hideName(Entity e) {
		int max = Settings.FPS_BOOST.enabled ? Settings.FB_FAR_NAMES.get() : 0;
		return max > 0 && dist2(e.getX(), e.getY(), e.getZ()) > (double) max * max;
	}

	static boolean hideParticle(double x, double y, double z) {
		int max = Settings.FPS_BOOST.enabled ? Settings.FB_FAR_PARTICLES.get() : 0;
		return max > 0 && dist2(x, y, z) > (double) max * max;
	}

	static boolean hideHitbox(Entity e) {
		if (!Settings.FPS_BOOST.enabled) {
			return false;
		}
		return switch (Settings.FB_HITBOX.get()) {
			case 1 -> dist2(e.getX(), e.getY(), e.getZ()) > 24 * 24;
			case 2 -> !lookedAt(e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 0.4 + Math.max(e.getBbWidth(), e.getBbHeight()) / 2);
			default -> false;
		};
	}

	// ---------- Tiere, Monster, Items: jeden Frame gefragt, deshalb so billig wie moeglich ----------

	private static final int OTHER = 0, ITEM = 1, ORB = 2, HANGING = 3, STAND = 4, MOB = 5, GUARDIAN = 6, PLAYER = 7;
	private static final ClassValue<Integer> KIND = new ClassValue<>() {
		@Override
		protected Integer computeValue(Class<?> c) {
			return ItemEntity.class.isAssignableFrom(c) ? ITEM : ExperienceOrb.class.isAssignableFrom(c) ? ORB : HangingEntity.class.isAssignableFrom(c) ? HANGING
					: ArmorStand.class.isAssignableFrom(c) ? STAND : net.minecraft.world.entity.monster.Guardian.class.isAssignableFrom(c) ? GUARDIAN
					: net.minecraft.world.entity.Mob.class.isAssignableFrom(c) ? MOB : net.minecraft.world.entity.player.Player.class.isAssignableFrom(c) ? PLAYER : OTHER;
		}
	};
	/** Grenzen je Art im Quadrat, einmal pro Tick aus den Einstellungen geholt; 0 = immer zeichnen. */
	private static final double[] FAR = new double[8];
	private static boolean on, behind, walls;
	private static int ticks;
	/** Hinter Waenden versteckt bis zu diesem Tick. */
	private static final it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap HIDDEN = new it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap();
	private static boolean stale = true;
	private static double cx, cy, cz;
	private static float fx, fy, fz;

	/** Nach jedem Bild: die Kamera steht im naechsten vielleicht anders. */
	public static void newFrame() {
		stale = true;
		Crowd.frame();
		MeshHold.frame();
	}

	/** Wie oft in jedem Tick nach Bloecken mit Partikeln gesucht wird (Minecraft: 667). */
	public static int ambient(int tries) {
		if (!Settings.FPS_BOOST.enabled) {
			return tries;
		}
		int how = Math.max(Settings.FB_AMBIENT.get(), Math.min(2, SteadyFps.level()));
		return how == 0 ? tries : how == 1 ? tries / 2 : tries / 5;
	}

	/** Cosmetics und Pets von Spielern, die ganz hinter Bloecken stehen (die Spieler selbst bleiben, wie sie sind). */
	static boolean covered(int entityId) {
		return walls && !HIDDEN.isEmpty() && HIDDEN.getOrDefault(entityId, -1) >= ticks;
	}

	static void tick(net.minecraft.client.Minecraft mc) {
		TerrainPace.tick();
		SteadyFps.tick(mc);
		on = Settings.FPS_BOOST.enabled;
		// Der Zeichen-Thread kommt vor den Chunk-Threads dran: weniger Ruckler, wenn viel geladen wird
		int prio = on && Settings.FB_PRIO.bool() ? Thread.NORM_PRIORITY + 3 : Thread.NORM_PRIORITY;
		if (Thread.currentThread().getPriority() != prio) {
			Thread.currentThread().setPriority(prio);
		}
		behind = on && Settings.FB_BEHIND.bool();
		walls = on && Settings.FB_WALLS.bool();
		Setting[] s = {Settings.FB_FAR_SHADOWS, Settings.FB_FAR_ITEMS, Settings.FB_FAR_ORBS, Settings.FB_FAR_FRAMES, Settings.FB_FAR_STANDS, Settings.FB_FAR_MOBS, Settings.FB_FAR_MOBS};
		for (int i = 0; i < s.length; i++) {
			double m = SteadyFps.far(s[i]);
			FAR[i] = m * m;
		}
		ticks++;
		if (!walls || mc.level == null || mc.player == null) {
			HIDDEN.clear();
			return;
		}
		if (ticks % 200 == 0) {
			HIDDEN.int2IntEntrySet().removeIf(e -> e.getIntValue() < ticks);
		}
		long end = System.nanoTime() + 200_000L;
		var v = mc.player.getDeltaMovement();
		for (Entity e : mc.level.entitiesForRendering()) {
			int kind = KIND.get(e.getClass());
			if (kind == OTHER || kind == HANGING || kind == GUARDIAN || e == mc.player) {
				continue;
			}
			int id = e.getId(), until = HIDDEN.getOrDefault(id, -1);
			if (until > ticks || until < ticks && (id + ticks & 3) != 0) {
				continue; // noch gueltig bzw. sichtbares nur jeden vierten Tick pruefen
			}
			double dx = e.getX() - cx, dy = e.getY() - cy, dz = e.getZ() - cz, d2 = dx * dx + dy * dy + dz * dz;
			if (behind && dx * fx + dy * fy + dz * fz < 0) {
				continue; // wird sowieso nicht gezeichnet
			}
			if (d2 < 36 || d2 > 128 * 128 || e.hasCustomName() || e.isCurrentlyGlowing() || !covered(mc.level, e, v, kind == PLAYER ? 1.3 : 0.4)) {
				HIDDEN.remove(id);
			} else {
				HIDDEN.put(id, ticks + 4);
			}
			if (System.nanoTime() > end) {
				break; // Rest bleibt einfach sichtbar
			}
		}
	}

	/** Verdecken Bloecke das ganze Tier? Auch von dort aus, wo man in zwei Ticks steht - sonst taucht es zu spaet auf. */
	private static boolean covered(net.minecraft.world.level.Level level, Entity e, net.minecraft.world.phys.Vec3 v, double more) {
		var b = e.getBoundingBox().inflate(more, 0.4, more);
		double mx = (b.minX + b.maxX) / 2, my = (b.minY + b.maxY) / 2, mz = (b.minZ + b.maxZ) / 2;
		if (!blocked(level, cx, cy, cz, mx, my, mz) || !blocked(level, cx, cy, cz, mx, b.maxY, mz)) {
			return false;
		}
		for (int i = 0; i < 8; i++) {
			if (!blocked(level, cx, cy, cz, (i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ)) {
				return false;
			}
		}
		if (v.lengthSqr() < 0.01) {
			return true;
		}
		double nx = cx + v.x * 3, ny = cy + Math.max(-0.5, v.y * 3), nz = cz + v.z * 3;
		for (int i = 0; i < 4; i++) {
			if (!blocked(level, nx, ny, nz, (i & 1) == 0 ? b.minX : b.maxX, b.maxY, (i & 2) == 0 ? b.minZ : b.maxZ)) {
				return false;
			}
		}
		return true;
	}

	private static final net.minecraft.core.BlockPos.MutableBlockPos AT = new net.minecraft.core.BlockPos.MutableBlockPos();

	/** Steht zwischen zwei Punkten ein ganzer, undurchsichtiger Block? */
	private static boolean blocked(net.minecraft.world.level.Level level, double x0, double y0, double z0, double x1, double y1, double z1) {
		int x = net.minecraft.util.Mth.floor(x0), y = net.minecraft.util.Mth.floor(y0), z = net.minecraft.util.Mth.floor(z0);
		int ex = net.minecraft.util.Mth.floor(x1), ey = net.minecraft.util.Mth.floor(y1), ez = net.minecraft.util.Mth.floor(z1);
		double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
		int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		double tx = dx == 0 ? 9 : 1 / Math.abs(dx), ty = dy == 0 ? 9 : 1 / Math.abs(dy), tz = dz == 0 ? 9 : 1 / Math.abs(dz);
		double nx = dx == 0 ? 9 : (sx > 0 ? x + 1 - x0 : x0 - x) * tx, ny = dy == 0 ? 9 : (sy > 0 ? y + 1 - y0 : y0 - y) * ty, nz = dz == 0 ? 9 : (sz > 0 ? z + 1 - z0 : z0 - z) * tz;
		for (int i = 0; i < 400 && !(x == ex && y == ey && z == ez); i++) {
			if (nx < ny && nx < nz) {
				if (nx > 1) {
					return false;
				}
				x += sx;
				nx += tx;
			} else if (ny < nz) {
				if (ny > 1) {
					return false;
				}
				y += sy;
				ny += ty;
			} else {
				if (nz > 1) {
					return false;
				}
				z += sz;
				nz += tz;
			}
			if (x == ex && y == ey && z == ez) {
				return false; // der Block, in dem es selbst steht, zaehlt nicht
			}
			var state = level.getBlockState(AT.set(x, y, z));
			if (state.canOcclude() && state.isCollisionShapeFullBlock(level, AT)) {
				return true;
			}
		}
		return false;
	}

	public static boolean hide(Entity e, Object frustum, double camX, double camY, double camZ) {
		if (!on) {
			return false;
		}
		int kind = KIND.get(e.getClass());
		if (kind == OTHER || kind == PLAYER) {
			return false;
		}
		double dx = e.getX() - camX, dy = e.getY() - camY, dz = e.getZ() - camZ, d2 = dx * dx + dy * dy + dz * dz;
		if (d2 < 36) {
			return false;
		}
		// Schattenbilder von Shadern schauen aus einer anderen Richtung: dort nur nach der Entfernung gehen
		boolean shadow = frustum != null && frustum.getClass() != net.minecraft.client.renderer.culling.Frustum.class;
		if (frustum != null && !shadow) {
			if (stale) {
				stale = false;
				cx = camX;
				cy = camY;
				cz = camZ;
				var f = Gfx.camTurn(net.minecraft.client.Minecraft.getInstance()).transform(new org.joml.Vector3f(0, 0, -1));
				fx = f.x;
				fy = f.y;
				fz = f.z;
			}
			if (behind && kind != GUARDIAN && dx * fx + dy * fy + dz * fz < -5 - e.getBbHeight() - e.getBbWidth()) {
				return true;
			}
			if (walls && !HIDDEN.isEmpty() && HIDDEN.getOrDefault(e.getId(), -1) >= ticks) {
				return true;
			}
		}
		double max = FAR[kind];
		if (shadow && (kind == MOB || kind == ITEM || kind == ORB || kind == STAND || kind == HANGING) && FAR[0] > 0 && d2 > FAR[0]) {
			return true; // nur sein Schatten fehlt
		}
		if (max <= 0 || d2 <= max) {
			return false;
		}
		// Schrift in der Luft (unsichtbar mit Namen) bleibt immer stehen
		return switch (kind) {
			case STAND -> !e.isInvisible() && !e.hasCustomName();
			case MOB, GUARDIAN -> !e.hasCustomName() && !e.isVehicle();
			default -> true;
		};
	}
}
