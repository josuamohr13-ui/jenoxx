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
	@Inject(method = "getSunriseOrSunsetColor(F)I", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$sunset(float timeOfDay, CallbackInfoReturnable<Integer> cir) {
		if (CustomSky.active()) {
			cir.setReturnValue(CustomSky.sunset(cir.getReturnValue()));
		}
	}
}
