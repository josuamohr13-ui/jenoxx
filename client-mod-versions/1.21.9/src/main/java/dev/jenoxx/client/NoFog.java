package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * No Fog: Nebel entfernen oder abschwaechen (Land, Himmel, Wasser, Lava, Pulverschnee, Blindheit).
 * Ab 1.21.6 gibt es zwei Nebel-Abstaende: Umgebung (Wasser, Lava, Effekte, Regen) und Sichtweiten-Rand,
 * dazu getrennte Werte fuer Himmel und Wolken.
 */
public final class NoFog {
	private static final int ENV_START = 3, ENV_END = 4, RD_START = 5, RD_END = 6, SKY_END = 7;
	private static final float OFF = Float.MAX_VALUE;

	private NoFog() {}

	public static void apply(Camera camera, Args args) {
		Hooks.fog = true;
		int view = ClearFluids.view(camera);
		if (view >= 0) {
			args.set(ENV_START, view >= ClearFluids.FREE ? OFF : view * 0.25f);
			args.set(ENV_END, view >= ClearFluids.FREE ? OFF : (float) view);
			return;
		}
		if (!Settings.NO_FOG.enabled) {
			return;
		}
		boolean effect = camera.getEntity() instanceof LivingEntity le
				&& (le.hasEffect(MobEffects.BLINDNESS) || le.hasEffect(MobEffects.DARKNESS));
		if (effect) {
			if (Settings.NF_EFFECTS.bool()) {
				off(args);
			}
			return;
		}
		FogType type = camera.getFluidInCamera();
		if (type == FogType.LAVA || type == FogType.WATER || type == FogType.POWDER_SNOW) {
			boolean on = type == FogType.LAVA ? Settings.NF_LAVA.bool()
					: type == FogType.WATER ? Settings.NF_WATER.bool() : Settings.NF_SNOW.bool();
			if (on) {
				off(args);
			}
			return;
		}
		if (Settings.NF_SKY.bool()) {
			args.set(SKY_END, OFF);
		}
		int amount = Settings.NF_AMOUNT.get();
		if (amount <= 0) {
			off(args);
		} else if (amount < 100) {
			float a = amount / 100f;
			scale(args, ENV_START, ENV_END, a);
			scale(args, RD_START, RD_END, a);
		}
	}

	private static void scale(Args args, int startIdx, int endIdx, float a) {
		float start = args.get(startIdx);
		float end = args.get(endIdx);
		args.set(startIdx, end - (end - start) * a);
	}

	private static void off(Args args) {
		args.set(ENV_START, OFF);
		args.set(ENV_END, OFF);
		args.set(RD_START, OFF);
		args.set(RD_END, OFF);
	}
}
