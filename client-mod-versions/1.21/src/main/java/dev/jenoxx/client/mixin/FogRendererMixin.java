package dev.jenoxx.client.mixin;

import dev.jenoxx.client.NoFog;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No Fog: Ergebnis der Nebel-Berechnung anpassen. */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	@Inject(method = "setupFog(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/FogRenderer$FogMode;FZF)V",
			at = @At("TAIL"), require = 0)
	private static void jenoxx$noFog(Camera camera, FogRenderer.FogMode mode, float renderDistance, boolean foggy,
									 float partialTick, CallbackInfo ci) {
		NoFog.apply(camera, mode);
	}
}
