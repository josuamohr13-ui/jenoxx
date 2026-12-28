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

	public static boolean hide(Entity e, double camX, double camY, double camZ) {
		if (!Settings.FPS_BOOST.enabled) {
			return false;
		}
		int max;
		if (e instanceof ItemEntity) {
			max = Settings.FB_FAR_ITEMS.get();
		} else if (e instanceof ExperienceOrb) {
			max = Settings.FB_FAR_ORBS.get();
		} else if (e instanceof HangingEntity) {
			max = Settings.FB_FAR_FRAMES.get();
		} else if (e instanceof ArmorStand) {
			// Schrift in der Luft (unsichtbar mit Namen) bleibt immer stehen
			max = e.isInvisible() || e.hasCustomName() ? 0 : Settings.FB_FAR_STANDS.get();
		} else if (e instanceof net.minecraft.world.entity.Mob && !e.hasCustomName() && !e.isVehicle()) {
			max = Settings.FB_FAR_MOBS.get();
		} else {
			return false;
		}
		if (max <= 0) {
			return false;
		}
		double dx = e.getX() - camX, dy = e.getY() - camY, dz = e.getZ() - camZ;
		return dx * dx + dy * dy + dz * dz > (double) max * max;
	}
}
