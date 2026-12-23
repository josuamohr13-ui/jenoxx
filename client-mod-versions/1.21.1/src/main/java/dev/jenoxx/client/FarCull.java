package dev.jenoxx.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;

/** FPS Boost: ab welcher Entfernung kleine Dinge nicht mehr gezeichnet werden (0 = immer zeichnen). */
public final class FarCull {
	private FarCull() {}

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
