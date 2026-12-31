package dev.jenoxx.client.mixin;

import dev.jenoxx.client.TerrainPace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sodium: Chunks knapp neben dem Bild mitnehmen, damit die Liste ein paar Bilder lang reicht (TerrainPace). */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.viewport.frustum.SimpleFrustum", remap = false)
public abstract class SodiumFrustumMixin {
	@Shadow(remap = false)
	public abstract boolean testAab(float x0, float y0, float z0, float x1, float y1, float z1);

	@Inject(method = "testSection", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
	private void jenoxx$wider(float x, float y, float z, CallbackInfoReturnable<Boolean> cir) {
		float r = TerrainPace.reach(x, y, z);
		if (r > 0 && !cir.getReturnValueZ()) {
			cir.setReturnValue(testAab(x - r, y - r, z - r, x + r, y + r, z + r));
		}
	}
}
