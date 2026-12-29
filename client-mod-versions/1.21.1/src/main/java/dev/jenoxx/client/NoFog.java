package dev.jenoxx.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;

/** No Fog: Nebel entfernen oder abschwaechen (Land, Himmel, Wasser, Lava, Pulverschnee, Blindheit). */
public final class NoFog {
	private NoFog() {}

	/** Am Ende von FogRenderer.setupFog: die gerade gesetzten Nebelwerte anpassen. */
	public static void apply(Camera camera, FogRenderer.FogMode mode) {
		Hooks.fog = true;
		float start = RenderSystem.getShaderFogStart();
		float end = RenderSystem.getShaderFogEnd();
		int view = ClearFluids.view(camera);
		if (view >= 0) {
			if (view >= ClearFluids.FREE) {
				FogRenderer.setupNoFog();
			} else {
				RenderSystem.setShaderFogStart(view * 0.25f);
				RenderSystem.setShaderFogEnd(view);
			}
			return;
		}
		if (!Settings.NO_FOG.enabled || start >= Float.MAX_VALUE) {
			return;
		}
		boolean effect = camera.getEntity() instanceof LivingEntity le
				&& (le.hasEffect(MobEffects.BLINDNESS) || le.hasEffect(MobEffects.DARKNESS));
		boolean off;
		if (effect) {
			off = Settings.NF_EFFECTS.bool();
		} else {
			FogType type = camera.getFluidInCamera();
			if (type == FogType.LAVA) {
				off = Settings.NF_LAVA.bool();
			} else if (type == FogType.WATER) {
				off = Settings.NF_WATER.bool();
			} else if (type == FogType.POWDER_SNOW) {
				off = Settings.NF_SNOW.bool();
			} else if (mode == FogRenderer.FogMode.FOG_SKY) {
				off = Settings.NF_SKY.bool();
			} else {
				int amount = Settings.NF_AMOUNT.get();
				if (amount <= 0) {
					off = true;
				} else if (amount >= 100) {
					off = false;
				} else {
					float a = amount / 100f;
					RenderSystem.setShaderFogStart(end - (end - start) * a);
					return;
				}
			}
		}
		if (off) {
			FogRenderer.setupNoFog();
		}
	}
}
