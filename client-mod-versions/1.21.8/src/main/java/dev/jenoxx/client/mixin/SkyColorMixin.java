package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom Sky: Himmelsfarbe und Sterne. */
@Mixin(ClientLevel.class)
public abstract class SkyColorMixin {
	@Inject(method = "getSkyColor(Lnet/minecraft/world/phys/Vec3;F)I", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$sky(Vec3 pos, float partialTick, CallbackInfoReturnable<Integer> cir) {
		if (CustomSky.active()) {
			int v = cir.getReturnValue();
			cir.setReturnValue((v & 0xFF000000) | CustomSky.sky(v));
		}
	}

	@Inject(method = "getStarBrightness(F)F", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$stars(float partialTick, CallbackInfoReturnable<Float> cir) {
		if (CustomSky.active()) {
			cir.setReturnValue(CustomSky.stars(cir.getReturnValue()));
		}
	}
}
