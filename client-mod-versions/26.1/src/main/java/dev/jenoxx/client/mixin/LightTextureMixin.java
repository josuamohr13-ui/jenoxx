package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fullbright: markiert die Lichtberechnung, damit nur dort der hohe Helligkeitswert gilt (OptionInstanceMixin). */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightTextureMixin {
	@Inject(method = "extract", at = @At("HEAD"), require = 0)
	private void jenoxx$lightStart(LightmapRenderState state, float partialTick, CallbackInfo ci) {
		Features.inLightUpdate = true;
	}

	@Inject(method = "extract", at = @At("RETURN"), require = 0)
	private void jenoxx$lightEnd(LightmapRenderState state, float partialTick, CallbackInfo ci) {
		Features.inLightUpdate = false;
	}
}
