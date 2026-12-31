package dev.jenoxx.client.mixin;

import dev.jenoxx.client.TerrainPace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sodium: Liste der sichtbaren Chunks nicht in jedem Bild neu suchen (TerrainPace). */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public abstract class SodiumTerrainMixin {
	@Inject(method = "tickVisibleRenders", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private void jenoxx$sprites(CallbackInfo ci) {
		if (TerrainPace.spritesDone()) {
			ci.cancel();
		}
	}

	@Inject(method = "needsUpdate", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
	private void jenoxx$keep(CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && TerrainPace.keep()) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "update", at = @At("HEAD"), require = 0, remap = false)
	private void jenoxx$begin(CallbackInfo ci) {
		TerrainPace.begin();
	}

	@Inject(method = "update", at = @At("RETURN"), require = 0, remap = false)
	private void jenoxx$end(CallbackInfo ci) {
		TerrainPace.end();
	}

	@Inject(method = "onSectionRemoved", at = @At("HEAD"), require = 0, remap = false)
	private void jenoxx$gone(CallbackInfo ci) {
		TerrainPace.gone();
	}
}
