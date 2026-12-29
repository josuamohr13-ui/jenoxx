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

	@Inject(method = "getSunriseOrSunsetColor(F)I", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$sunset(float timeOfDay, CallbackInfoReturnable<Integer> cir) {
		if (CustomSky.active()) {
			cir.setReturnValue(CustomSky.sunset(cir.getReturnValue()));
		}
	}
}
