package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fullbright: markiert die Lichtberechnung, damit nur dort der hohe Helligkeitswert gilt (OptionInstanceMixin). */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
	@Inject(method = "updateLightTexture", at = @At("HEAD"), require = 0)
	private void jenoxx$lightStart(float partialTick, CallbackInfo ci) {
		Features.inLightUpdate = true;
	}

	@Inject(method = "updateLightTexture", at = @At("RETURN"), require = 0)
	private void jenoxx$lightEnd(float partialTick, CallbackInfo ci) {
		Features.inLightUpdate = false;
	}
}
