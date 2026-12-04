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
	@Inject(method = "getSkyColor(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$sky(Vec3 pos, float partialTick, CallbackInfoReturnable<Vec3> cir) {
		if (CustomSky.active()) {
			Vec3 v = cir.getReturnValue();
			int rgb = CustomSky.sky(((int) (Math.min(1, v.x) * 255) << 16) | ((int) (Math.min(1, v.y) * 255) << 8) | (int) (Math.min(1, v.z) * 255));
			cir.setReturnValue(new Vec3(((rgb >> 16) & 255) / 255.0, ((rgb >> 8) & 255) / 255.0, (rgb & 255) / 255.0));
		}
	}

	@Inject(method = "getStarBrightness(F)F", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$stars(float partialTick, CallbackInfoReturnable<Float> cir) {
		if (CustomSky.active()) {
			cir.setReturnValue(CustomSky.stars(cir.getReturnValue()));
		}
	}
}
