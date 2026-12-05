package dev.jenoxx.client.mixin;

import dev.jenoxx.client.CustomSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom Sky: Wolken in der Farbe der Himmels-Vorlage. */
@Mixin(ClientLevel.class)
public abstract class CloudColorMixin {
	@Inject(method = "getCloudColor(F)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$cloudColor(float partialTick, CallbackInfoReturnable<Vec3> cir) {
		if (CustomSky.active()) {
			Vec3 v = cir.getReturnValue();
			int rgb = (c(v.x) << 16) | (c(v.y) << 8) | c(v.z);
			int o = CustomSky.clouds(rgb);
			cir.setReturnValue(new Vec3(((o >> 16) & 255) / 255.0, ((o >> 8) & 255) / 255.0, (o & 255) / 255.0));
		}
	}

	private static int c(double d) {
		return (int) (Math.max(0, Math.min(1, d)) * 255);
	}
}
