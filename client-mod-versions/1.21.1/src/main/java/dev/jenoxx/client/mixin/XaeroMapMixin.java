package dev.jenoxx.client.mixin;

import dev.jenoxx.client.TerrainPace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Xaero's World Map: beim Spielen nicht in jedem einzelnen Bild an der Karte schreiben (TerrainPace). */
@Pseudo
@Mixin(targets = "xaero.map.MapProcessor", remap = false)
public abstract class XaeroMapMixin {
	@Inject(method = "onRenderProcess", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private void jenoxx$pace(CallbackInfo ci) {
		if (TerrainPace.mapDone()) {
			ci.cancel();
		}
	}
}
