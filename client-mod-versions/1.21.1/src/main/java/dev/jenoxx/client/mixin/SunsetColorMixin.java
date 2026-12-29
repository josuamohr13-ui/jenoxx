package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom Sky: Farbe von Sonnenauf- und -untergang. */
@Mixin(DimensionSpecialEffects.class)
public abstract class SunsetColorMixin {
	/** Server-Welten ohne normalen Himmel: Minecraft soll trotzdem einen malen, sonst fehlt auch Custom Sky. */
	@Inject(method = "skyType", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$skyEverywhere(CallbackInfoReturnable<DimensionSpecialEffects.SkyType> cir) {
		if (CustomSky.foreign()) {
			cir.setReturnValue(DimensionSpecialEffects.SkyType.values()[1]); // keiner, normal, Ende
		}
	}

	@Inject(method = "getSunriseColor(FF)[F", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$sunset(float timeOfDay, float partialTick, CallbackInfoReturnable<float[]> cir) {
		float[] c = cir.getReturnValue();
		if (c != null && c.length >= 4 && CustomSky.active()) {
			int argb = ((int) (Math.min(1, c[3]) * 255) << 24) | ((int) (Math.min(1, c[0]) * 255) << 16) | ((int) (Math.min(1, c[1]) * 255) << 8) | (int) (Math.min(1, c[2]) * 255);
			int o = CustomSky.sunset(argb);
			cir.setReturnValue(new float[]{((o >> 16) & 255) / 255f, ((o >> 8) & 255) / 255f, (o & 255) / 255f, ((o >>> 24) & 255) / 255f});
		}
	}
}
