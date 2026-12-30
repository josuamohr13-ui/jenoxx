package dev.jenoxx.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;

/** No Fog: Nebel entfernen oder abschwaechen (Land, Himmel, Wasser, Lava, Pulverschnee, Blindheit). */
public final class NoFog {
	private NoFog() {}

	public static FogParameters apply(Camera camera, FogRenderer.FogMode mode, FogParameters p) {
		Hooks.fog = true;
		int view = p == null ? -1 : ClearFluids.view(camera);
		if (view >= 0 && view < ClearFluids.FREE) {
			return mode == FogRenderer.FogMode.FOG_SKY ? p : new FogParameters(view * 0.25f, view, p.shape(), p.red(), p.green(), p.blue(), p.alpha());
		}
		if (!Settings.NO_FOG.enabled || p == null || p == FogParameters.NO_FOG) {
			return p;
		}
		boolean effect = camera.getEntity() instanceof LivingEntity le
				&& (le.hasEffect(MobEffects.BLINDNESS) || le.hasEffect(MobEffects.DARKNESS));
		if (effect) {
			return Settings.NF_EFFECTS.bool() ? FogParameters.NO_FOG : p;
		}
		FogType type = camera.getFluidInCamera();
		if (type == FogType.LAVA) {
			return Settings.NF_LAVA.bool() ? FogParameters.NO_FOG : p;
		}
		if (type == FogType.WATER) {
			return Settings.NF_WATER.bool() ? FogParameters.NO_FOG : p;
		}
		if (type == FogType.POWDER_SNOW) {
			return Settings.NF_SNOW.bool() ? FogParameters.NO_FOG : p;
		}
		if (mode == FogRenderer.FogMode.FOG_SKY) {
			return Settings.NF_SKY.bool() ? FogParameters.NO_FOG : p;
		}
		int amount = Settings.NF_AMOUNT.get();
		if (amount <= 0) {
			return FogParameters.NO_FOG;
		}
		if (amount >= 100) {
			return p;
		}
		float a = amount / 100f;
		float start = p.end() - (p.end() - p.start()) * a;
		return new FogParameters(start, p.end(), p.shape(), p.red(), p.green(), p.blue(), p.alpha());
	}
}
