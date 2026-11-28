package dev.jenoxx.client.mixin;

import dev.jenoxx.client.NoFog;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No Fog: Ergebnis der Nebel-Berechnung anpassen. */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	@Inject(method = "setupFog(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/FogRenderer$FogMode;Lorg/joml/Vector4f;FZF)Lnet/minecraft/client/renderer/FogParameters;",
			at = @At("RETURN"), cancellable = true, require = 0)
	private static void jenoxx$noFog(Camera camera, FogRenderer.FogMode mode, Vector4f color, float renderDistance,
									 boolean foggy, float partialTick, CallbackInfoReturnable<FogParameters> cir) {
		FogParameters p = cir.getReturnValue();
		FogParameters n = NoFog.apply(camera, mode, p);
		if (n != p) {
			cir.setReturnValue(n);
		}
	}
}
