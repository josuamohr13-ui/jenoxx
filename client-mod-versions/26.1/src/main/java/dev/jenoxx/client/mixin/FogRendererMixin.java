package dev.jenoxx.client.mixin;

import dev.jenoxx.client.NoFog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No Fog, Clear Water und Clear Lava: die berechneten Nebel-Abstaende anpassen.
 * Niedrige Prioritaet = wir sind vor Sodium dran, das sich die Werte an derselben Stelle merkt.
 */
@Mixin(value = FogRenderer.class, priority = 500)
public abstract class FogRendererMixin {
	@Inject(method = "setupFog", at = @At("RETURN"), require = 0)
	private void jenoxx$noFog(CallbackInfoReturnable<FogData> cir) {
		if (cir.getReturnValue() != null) {
			NoFog.apply(Minecraft.getInstance().gameRenderer.getMainCamera(), cir.getReturnValue());
		}
	}
}
