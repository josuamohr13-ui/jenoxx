package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;

/**
 * No Fog: Nebel entfernen oder abschwaechen (Land, Himmel, Wasser, Lava, Pulverschnee, Blindheit).
 * Ab 1.21.6 gibt es zwei Nebel-Abstaende: Umgebung (Wasser, Lava, Effekte, Regen) und Sichtweiten-Rand,
 * dazu getrennte Werte fuer Himmel und Wolken.
 */
public final class NoFog {
	private static final float OFF = Float.MAX_VALUE;

	private NoFog() {}

	/** Aendert die Nebel-Daten selbst, damit auch Sodium (das sie sich dort abholt) die neuen Werte bekommt. */
	public static void apply(Camera camera, FogData fog) {
		Hooks.fog = true;
		int view = ClearFluids.view(camera);
		if (view >= 0 && view < ClearFluids.FREE) {
			fog.environmentalStart = view * 0.25f;
			fog.environmentalEnd = view;
			return;
		}
		if (!Settings.NO_FOG.enabled) {
			return;
		}
		boolean effect = camera.getEntity() instanceof LivingEntity le
				&& (le.hasEffect(MobEffects.BLINDNESS) || le.hasEffect(MobEffects.DARKNESS));
		if (effect) {
			if (Settings.NF_EFFECTS.bool()) {
				off(fog);
			}
			return;
		}
		FogType type = camera.getFluidInCamera();
		if (type == FogType.LAVA || type == FogType.WATER || type == FogType.POWDER_SNOW) {
			boolean on = type == FogType.LAVA ? Settings.NF_LAVA.bool()
					: type == FogType.WATER ? Settings.NF_WATER.bool() : Settings.NF_SNOW.bool();
			if (on) {
				off(fog);
			}
			return;
		}
		if (Settings.NF_SKY.bool()) {
			fog.skyEnd = OFF;
		}
		int amount = Settings.NF_AMOUNT.get();
		if (amount <= 0) {
			off(fog);
		} else if (amount < 100) {
			float a = amount / 100f;
			fog.environmentalStart = fog.environmentalEnd - (fog.environmentalEnd - fog.environmentalStart) * a;
			fog.renderDistanceStart = fog.renderDistanceEnd - (fog.renderDistanceEnd - fog.renderDistanceStart) * a;
		}
	}

	private static void off(FogData fog) {
		fog.environmentalStart = OFF;
		fog.environmentalEnd = OFF;
		fog.renderDistanceStart = OFF;
		fog.renderDistanceEnd = OFF;
	}
}
